package ru.bytewizard.cyclicextensions.pipes;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Retains stock ItemStackHandler NBT, including saves made with the original one-slot buffer. */
public final class PipeBuffer extends ItemStackHandler {
    private final BlockEntity owner;
    public PipeBuffer(BlockEntity owner) {
        super(1);
        this.owner = owner;
    }
    public void resizeSafely(int requested) {
        int size = requested;
        for (int i = stacks.size() - 1; i >= requested; i--) {
            if (!stacks.get(i).isEmpty()) { size = i + 1; break; }
        }
        if (size == stacks.size()) return;
        NonNullList<ItemStack> replacement = NonNullList.withSize(size, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(size, stacks.size()); i++) replacement.set(i, stacks.get(i));
        stacks = replacement;
        owner.setChanged();
    }
    @Override protected void onContentsChanged(int slot) {
        owner.setChanged();
    }
}
