package ru.bytewizard.cyclicextensions.pipes;

import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.item.datacard.filter.FilterCardItem;
import com.lothrazar.cyclic.util.CapabilityUtil;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import ru.bytewizard.cyclicextensions.CyclicExtensions;
import ru.bytewizard.cyclicextensions.HarvesterConfig;

/** Per-tile routing scratch space. Only immutable geometry and local buffers survive a step. */
public final class PipeRouter {
    private static final Direction[] SIDES = Direction.values();
    private final TileCableItem tile;
    private final PipeBuffer[] buffers = new PipeBuffer[6];
    private final BlockPos[] neighbors = new BlockPos[6];
    private final IItemHandler[] adjacent = new IItemHandler[6];
    private final int[] remaining = new int[6];
    private final Consumer<ItemStack> overflow = this::drop;
    private final Predicate<ItemStack> allowed = this::allows;
    private BlockState state;
    private int extract, open;
    private boolean running;

    public PipeRouter(TileCableItem tile, Map<Direction,IItemHandler> map) {
        this.tile = tile;
        for (Direction side : SIDES) {
            buffers[side.ordinal()] = (PipeBuffer)map.get(side);
            neighbors[side.ordinal()] = tile.getBlockPos().relative(side);
        }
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
        state = current;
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
            java.util.Arrays.fill(adjacent, null);
            running = false;
            if (start != 0) PipeMetrics.finish(start);
        }
    }

    private void route(ServerLevel level) {
        if (tile.getBlockState() != state) configure(tile.getBlockState());
        int size = HarvesterConfig.BUFFER_SLOTS.get();
        int active = 0;
        for (int i = 0; i < 6; i++) {
            PipeBuffer buf = buffers[i];
            if (buf.getSlots() != size) buf.resizeSafely(size);
            if (!buf.empty()) active |= 1 << i;
        }
        if ((active | extract) == 0) return;

        int transfer = HarvesterConfig.TRANSFER_RATE.get();
        int outputs = 0;
        for (int bits = open; bits != 0; bits &= bits-1) {
            int i = Integer.numberOfTrailingZeros(bits);
            int bit = 1 << i;
            if ((extract & bit) != 0 && buffers[i].full()) continue;
            BlockPos neighbor = neighbors[i];
            // Re-query live sided handlers. Wrenches and filters can change them
            // without replacing the neighboring tile or notifying capability caches.
            if (!level.hasChunkAt(neighbor) || level.getBlockEntity(neighbor) == null) continue;
            IItemHandler handler = CapabilityUtil.item(level, neighbor, SIDES[i].getOpposite());
            if (handler == null) continue;
            adjacent[i] = handler;
            if ((extract & bit) == 0) {
                outputs |= bit;
                remaining[i] = transfer;
            }
        }

        for (int bits = extract; bits != 0; bits &= bits-1) {
            int i = Integer.numberOfTrailingZeros(bits);
            if (adjacent[i] == null) continue;
            int count = ItemTransfers.move(adjacent[i], buffers[i], HarvesterConfig.EXTRACTION_RATE.get(), allowed, overflow);
            if (count > 0) {
                active |= 1 << i;
                PipeMetrics.pulled(count);
            }
        }

        if (active == 0 || outputs == 0) return;
        int first = Math.floorMod(level.getGameTime() + tile.getBlockPos().asLong(), 6);
        // Keep physical connectivity separate from available capacity. A full
        // destination must never make this node appear to be a dead end.
        int available = outputs;
        for (int n = 0; n < 6 && available != 0; n++) {
            int from = (first+n)%6;
            if ((active & (1 << from)) == 0) continue;
            PipeBuffer source = buffers[from];
            int forward = outputs & ~(1 << from);
            int candidates = (forward == 0 ? outputs : forward) & available;
            for (int j = 0; j < 6 && candidates != 0 && !source.empty(); j++) {
                int i = (first+j)%6;
                int bit = 1 << i;
                if ((candidates & bit) == 0) continue;
                candidates &= ~bit;
                IItemHandler target = adjacent[i];
                int sent = ItemTransfers.move(source, target, remaining[i], ItemTransfers.ANY, overflow);
                remaining[i] -= sent;
                if (remaining[i] == 0 || target instanceof PipeBuffer pipe && pipe.full())
                    available &= ~bit;
                PipeMetrics.forwarded(sent, target instanceof PipeBuffer);
            }
        }
    }
}
