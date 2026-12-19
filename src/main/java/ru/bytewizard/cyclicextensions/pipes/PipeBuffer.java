package ru.bytewizard.cyclicextensions.pipes;

import java.util.function.Predicate;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Standard Cyclic per-face NBT. The two masks are transient indexes, never saved. */
public final class PipeBuffer extends ItemStackHandler {
    private final BlockEntity owner;
    private long occupied, writable = 1;
    private int depth;
    private boolean changed;

    public PipeBuffer(BlockEntity owner) {
        super(1);
        this.owner = owner;
    }

    // Oversized legacy buffers retain all slots and use the generic transfer path.
    boolean indexed() { return stacks.size() <= Long.SIZE; }
    public boolean empty() { return indexed() && occupied == 0; }
    public boolean full() { return indexed() && writable == 0; }

    private void index(int slot) {
        if (slot >= Long.SIZE) return;
        long bit = 1L << slot;
        ItemStack stack = stacks.get(slot);
        if (stack.isEmpty()) {
            occupied &= ~bit;
            writable |= bit;
        } else {
            occupied |= bit;
            if (stack.getCount() < getStackLimit(slot, stack)) writable |= bit;
            else writable &= ~bit;
        }
    }

    @Override public void setSize(int size) {
        super.setSize(size);
        occupied = 0;
        writable = size == 0 ? 0 : -1L >>> (64 - Math.min(64, size));
    }

    @Override protected void onLoad() {
        occupied = writable = 0;
        for (int i = 0; i < Math.min(64, stacks.size()); i++) index(i);
    }

    public void resizeSafely(int requested) {
        if (requested == stacks.size()) return;
        int size = requested;
        for (int i = stacks.size() - 1; i >= requested; i--) {
            if (!stacks.get(i).isEmpty()) { size = i + 1; break; }
        }
        if (size == stacks.size()) return;
        NonNullList<ItemStack> replacement = NonNullList.withSize(size, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(size, stacks.size()); i++) replacement.set(i, stacks.get(i));
        stacks = replacement;
        onLoad();
        owner.setChanged();
    }

    @Override protected void onContentsChanged(int slot) {
        index(slot);
        if (depth == 0) owner.setChanged();
        else changed = true;
    }

    void begin() { depth++; }
    void end() {
        if (--depth == 0 && changed) {
            changed = false;
            owner.setChanged();
        }
    }

    int next(int start, boolean input) {
        if (!indexed()) return start;
        if (start >= 64) return getSlots();
        return Long.numberOfTrailingZeros((input ? writable : occupied) & (-1L << start));
    }

    // Only the two final, locally owned handlers use this path. No callbacks
    // between debit and credit. Preserve ascending first-accepting-slot order.
    int send(PipeBuffer target, int budget, Predicate<ItemStack> filter) {
        // A contiguous prefix of full stacks has exactly the same layout after
        // first-fit insertion into an empty buffer. Swap storage, never handlers.
        if (filter == ItemTransfers.ANY && target.occupied == 0 && stacks.size() == target.stacks.size()
                && (occupied & writable) == 0 && (occupied & (occupied + 1)) == 0) {
            int total = 0;
            int slots = Long.bitCount(occupied);
            for (int i = 0; i < slots; i++) {
                ItemStack stack = stacks.get(i);
                if (stack.getCount() != getStackLimit(i, stack) || stack.getCount() > budget - total) {
                    total = -1;
                    break;
                }
                total += stack.getCount();
            }
            if (total > 0) {
                var old = target.stacks;
                target.stacks = stacks;
                stacks = old;
                long free = target.writable;
                target.writable = writable;
                target.occupied = occupied;
                writable = free;
                occupied = 0;
                changed = target.changed = true;
                return total;
            }
        }
        int moved = 0;
        for (long sources = occupied; sources != 0 && moved < budget && target.writable != 0;
             sources &= sources - 1) {
            int from = Long.numberOfTrailingZeros(sources);
            ItemStack src = stacks.get(from);
            if (!filter.test(src)) continue;
            int limit = Math.min(src.getMaxStackSize(), target.getSlotLimit(0));
            for (long choices = target.writable; choices != 0 && moved < budget; choices &= choices - 1) {
                int to = Long.numberOfTrailingZeros(choices);
                ItemStack dst = target.stacks.get(to);
                if (!dst.isEmpty() && !ItemStack.isSameItemSameComponents(src, dst)) continue;
                int count = Math.min(Math.min(budget - moved, src.getCount()), limit - dst.getCount());
                if (count <= 0) continue;
                boolean all = count == src.getCount();
                if (dst.isEmpty()) target.stacks.set(to, all ? src : src.copyWithCount(count));
                else dst.grow(count);
                if (all) stacks.set(from, ItemStack.EMPTY);
                else src.shrink(count);
                onContentsChanged(from);
                target.onContentsChanged(to);
                moved += count;
                if (all) break;
            }
        }
        return moved;
    }
}
