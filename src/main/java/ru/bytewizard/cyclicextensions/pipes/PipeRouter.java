package ru.bytewizard.cyclicextensions.pipes;

import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.item.datacard.filter.FilterCardItem;
import com.lothrazar.cyclic.util.CapabilityUtil;
import java.util.Map;
import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.bytewizard.cyclicextensions.CyclicExtensions;
import ru.bytewizard.cyclicextensions.HarvesterConfig;

/** Per-tile routing scratch space. All mutations and capability queries run on the server thread. */
public final class PipeRouter {
    private static final Direction[] SIDES = Direction.values();
    private final TileCableItem tile;
    private final PipeBuffer[] buffers = new PipeBuffer[6];
    private final Link[] links = new Link[6];
    private final int[] remaining = new int[6];
    private final Consumer<ItemStack> overflow = this::drop;
    private final Predicate<ItemStack> allowed = this::allows;
    private BlockState state;
    private int extract, open, active, size, resize, delay = 1;
    private boolean running;
    private static final int UP = Direction.UP.ordinal();
    private long potRetry;
    private Plan plan;
    private int exits, internal, distance;
    private static final int MAX_COMPONENT = 4096;

    public void wake() {
        potRetry = 0;
        ((PipeAccess)tile).cyclicextensions$sleep(0);
        delay = 1;
    }

    // One small invalidation token per connected component. No global
    // references to levels, chunks, tiles or inventories.
    private static final class Plan {
        boolean valid = true;
        boolean local;
    }

    private PipeRouter across(int side) {
        return ((PipeBuffer)links[side].handler).routing();
    }

    private void invalidatePlan() {
        if (plan != null) plan.valid = false;
    }

    // Only build when something needs forwarding. Closed lanes do not count
    // as outlets. Full destinations still do: fullness must not flip a route.
    private void plan(ServerLevel level) {
        Plan token = new Plan();
        var nodes = new ArrayList<PipeRouter>();
        nodes.add(this);
        plan = token;
        int edges = 0;
        for (int n = 0; n < nodes.size(); n++) {
            PipeRouter node = nodes.get(n);
            node.internal = node.exits = 0;
            node.distance = -1;
            for (int bits = node.open & ~node.extract; bits != 0; bits &= bits - 1) {
                int i = Integer.numberOfTrailingZeros(bits);
                IItemHandler target = node.handler(level, i);
                if (target == null) continue;
                node.exits |= 1 << i;
                if (!(target instanceof PipeBuffer pipe)) continue;
                node.internal |= 1 << i;
                edges++;
                PipeRouter next = pipe.routing();
                if (next.state != next.tile.getBlockState()) next.configure(next.tile.getBlockState());
                int reverse = 1 << SIDES[i].getOpposite().ordinal();
                if ((next.extract & reverse) != 0 || (next.open & reverse) == 0) {
                    token.local = true;
                    continue;
                }
                if (next.plan == token) continue;
                if (nodes.size() == MAX_COMPONENT || (next.plan != null && next.plan.valid && next.plan.local)) {
                    token.local = true;
                    continue;
                }
                next.invalidatePlan();
                next.plan = token;
                nodes.add(next);
            }
        }
        // Keep legacy local routing for oversized or directional networks.
        if (token.local || !token.valid) return;
        var queue = new ArrayDeque<PipeRouter>();
        if (edges == 2 * (nodes.size() - 1)) {
            // Peel branches without destinations. Retain all viable outputs
            // on a tree, including multiple equally usable warehouse branches.
            for (var node : nodes)
                if (node.exits == node.internal && Integer.bitCount(node.exits) == 1) queue.add(node);
            while (!queue.isEmpty()) {
                var node = queue.removeFirst();
                if (node.exits == 0) continue;
                int side = Integer.numberOfTrailingZeros(node.exits);
                var other = node.across(side);
                other.exits &= ~(1 << SIDES[side].getOpposite().ordinal());
                if ((other.exits & ~other.internal) == 0 && Integer.bitCount(other.exits) == 1)
                    queue.addLast(other);
            }
            // No external destination anywhere. Hold items in their own buffers.
            boolean sink = false;
            for (var node : nodes) if ((node.exits & ~node.internal) != 0) { sink = true; break; }
            if (!sink) for (var node : nodes) node.exits = 0;
        } else {
            // Rings need a strictly decreasing distance to avoid circulation.
            for (var node : nodes) if ((node.exits & ~node.internal) != 0) {
                node.distance = 0;
                queue.add(node);
            }
            while (!queue.isEmpty()) {
                var node = queue.removeFirst();
                for (int bits = node.internal; bits != 0; bits &= bits - 1) {
                    var other = node.across(Integer.numberOfTrailingZeros(bits));
                    if (other.distance >= 0) continue;
                    other.distance = node.distance + 1;
                    queue.addLast(other);
                }
            }
            for (var node : nodes) {
                for (int bits = node.internal; bits != 0; bits &= bits - 1) {
                    int i = Integer.numberOfTrailingZeros(bits);
                    if (node.across(i).distance >= node.distance) node.exits &= ~(1 << i);
                }
            }
        }
    }

    public PipeRouter(TileCableItem tile, Map<Direction,IItemHandler> map) {
        this.tile = tile;
        for (Direction side : SIDES) {
            buffers[side.ordinal()] = (PipeBuffer)map.get(side);
            buffers[side.ordinal()].attach(this, 1 << side.ordinal());
        }
    }

    void update(int bit, boolean empty, int slots) {
        if (empty) active &= ~bit;
        else {
            active |= bit;
            ((PipeAccess)tile).cyclicextensions$sleep(0);
        }
        // Retry shrinking only after data changes, not every stalled tick.
        if (slots != size) resize |= bit;
    }

    // NeoForge holds weak listeners. Keep one strong reference per queried face.
    // Re-check the adjacent block state even on a hit: a Cyclic wrench may
    // change a face without invalidating the sided capability.
    private final class Link implements ICapabilityInvalidationListener {
        final BlockPos pos;
        final Direction side;
        BlockEntity neighbor;
        BlockState observed;
        IItemHandler handler;
        boolean valid;

        Link(ServerLevel level, int index) {
            pos = tile.getBlockPos().relative(SIDES[index]);
            side = SIDES[index].getOpposite();
            level.registerCapabilityListener(pos, this);
        }

        @Override public boolean onInvalidate() {
            invalidatePlan();
            valid = false;
            neighbor = null;
            handler = null;
            observed = null;
            wake();
            return true;
        }

        IItemHandler get(ServerLevel level) {
            if (valid && (neighbor == null || (!neighbor.isRemoved() && observed == neighbor.getBlockState())))
                return handler;
            if (valid) invalidatePlan();
            PipeMetrics.lookup();
            valid = false;
            neighbor = null;
            observed = null;
            handler = null;
            if (!level.hasChunkAt(pos)) { valid = true; return null; }
            BlockEntity found = level.getBlockEntity(pos);
            if (found != null && found.isRemoved()) { invalidatePlan(); return null; }
            if (found instanceof PotSource pot && side == Direction.DOWN) pot.cyclicextensions$watch(PipeRouter.this);
            neighbor = found;
            observed = found == null ? null : found.getBlockState();
            valid = true;
            IItemHandler result = found == null ? null : CapabilityUtil.item(level, pos, side);
            if (!valid) return null;
            handler = result;
            return result;
        }
    }

    private IItemHandler handler(ServerLevel level, int i) {
        Link link = links[i];
        if (link == null) links[i] = link = new Link(level, i);
        return link.get(level);
    }

    private boolean allows(ItemStack item) {
        return FilterCardItem.filterAllowsExtract(tile.itemFilter.getStackInSlot(0), item);
    }

    private void drop(ItemStack stack) {
        BlockPos pos = tile.getBlockPos();
        CyclicExtensions.LOGGER.warn("Pipe at {} could not restore {} items, dropping remainder", pos, stack.getCount());
        Containers.dropItemStack(tile.getLevel(), pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    private void configure(BlockState current) {
        invalidatePlan();
        state = current;
        wake();
        extract = open = 0;
        for (Direction side : SIDES) {
            var connection = current.getValue(CableBase.FACING_TO_PROPERTY_MAP.get(side));
            int bit = 1 << side.ordinal();
            if (!connection.isBlocked()) open |= bit;
            if (connection.isExtraction()) extract |= bit;
        }
    }

    public void tick(ServerLevel level) {
        if (running || tile.isRemoved()) return;
        running = true;
        long start = PipeMetrics.start();
        try {
            route(level);
        } finally {
            running = false;
            if (start != 0) PipeMetrics.finish(start);
        }
    }

    private void route(ServerLevel level) {
        if (tile.getBlockState() != state) configure(tile.getBlockState());
        int requested = HarvesterConfig.BUFFER_SLOTS.get();
        if (requested != size) {
            size = requested;
            resize = 63;
        }
        for (int bits = resize; bits != 0; bits &= bits-1) {
            int i = Integer.numberOfTrailingZeros(bits);
            resize &= ~(1 << i);
            buffers[i].resizeSafely(size);
        }
        if (active == 0 && extract == 0) {
            PipeMetrics.idle();
            return;
        }

        // A passing batch wakes forwarding, but does not mean the pot above
        // grew a crop. A real harvest or storage write clears potRetry.
        boolean skipPot = active != 0 && potRetry > level.getGameTime();
        for (int bits = skipPot ? 0 : extract; bits != 0; bits &= bits-1) {
            int i = Integer.numberOfTrailingZeros(bits);
            if (buffers[i].full()) continue;
            IItemHandler input = handler(level, i);
            if (input == null) continue;
            int count = ItemTransfers.move(input, buffers[i], HarvesterConfig.EXTRACTION_RATE.get(),
                    tile.itemFilter.getStackInSlot(0).isEmpty() ? ItemTransfers.ANY : allowed, overflow);
            if (count > 0) {
                potRetry = 0;
                PipeMetrics.pulled(count);
            } else if (extract == (1 << UP) && links[UP].neighbor instanceof PotSource) {
                int interval = HarvesterConfig.POT_POLL.get();
                potRetry = interval == 1 ? 0 : level.getGameTime() + interval;
            }
            if (tile.isRemoved() || tile.getBlockState() != state) return;
        }
        if (active == 0) {
            boolean pot = extract == (1 << UP) && links[UP] != null && links[UP].neighbor instanceof PotSource;
            int maximum = pot ? HarvesterConfig.POT_POLL.get() : HarvesterConfig.IDLE_POLL.get();
            if (maximum > 1) {
                // Stagger idle sources so a farm loaded together does not
                // produce one large polling spike every N ticks.
                if (delay == maximum) ((PipeAccess)tile).cyclicextensions$sleep(maximum - 1);
                else {
                    delay = pot ? maximum : Math.min(maximum, delay * 2);
                    ((PipeAccess)tile).cyclicextensions$sleep(Math.floorMod(tile.getBlockPos().hashCode() - level.getGameTime(), delay));
                }
            }
            PipeMetrics.idle();
            return;
        }
        delay = 1;
        if (plan == null || !plan.valid) plan(level);
        if (!plan.valid) return;
        int directions = plan.local ? open & ~extract : exits;
        if (directions == 0) return;
        int transfer = HarvesterConfig.TRANSFER_RATE.get();
        if (!plan.local && Integer.bitCount(directions) == 1 && Integer.bitCount(active) == 1) {
            IItemHandler target = handler(level, Integer.numberOfTrailingZeros(directions));
            if (target == null || !plan.valid || target instanceof PipeBuffer pipe && pipe.full()) return;
            int sent = ItemTransfers.move(buffers[Integer.numberOfTrailingZeros(active)], target, transfer,
                    ItemTransfers.ANY, overflow);
            PipeMetrics.forwarded(sent, target instanceof PipeBuffer);
            return;
        }
        int outputs = 0;
        int available = 0;
        for (int bits = directions; bits != 0; bits &= bits-1) {
            int i = Integer.numberOfTrailingZeros(bits);
            IItemHandler target = handler(level, i);
            if (target == null) continue;
            outputs |= 1 << i;
            if (target instanceof PipeBuffer pipe && pipe.full()) continue;
            available |= 1 << i;
            remaining[i] = transfer;
        }
        if (available == 0) return;
        int first = Math.floorMod(level.getGameTime() + tile.getBlockPos().asLong(), 6);
        // Keep physical connectivity separate from available capacity. A full
        // destination must never make this node appear to be a dead end.
        int pending = active;
        for (int n = 0; n < 6 && available != 0; n++) {
            int from = (first+n)%6;
            if ((pending & (1 << from)) == 0) continue;
            PipeBuffer source = buffers[from];
            int forward = outputs & ~(1 << from);
            int candidates = (forward == 0 ? outputs : forward) & available;
            for (int j = 0; j < 6 && candidates != 0 && !source.empty(); j++) {
                int i = (first+j)%6;
                int bit = 1 << i;
                if ((candidates & bit) == 0) continue;
                candidates &= ~bit;
                IItemHandler target = links[i].get(level);
                if (!plan.valid) return;
                if (target == null) continue;
                int sent = ItemTransfers.move(source, target, remaining[i], ItemTransfers.ANY, overflow);
                remaining[i] -= sent;
                if (remaining[i] == 0 || target instanceof PipeBuffer pipe && pipe.full())
                    available &= ~bit;
                PipeMetrics.forwarded(sent, target instanceof PipeBuffer);
                if (tile.isRemoved() || tile.getBlockState() != state) return;
            }
        }
    }
}
