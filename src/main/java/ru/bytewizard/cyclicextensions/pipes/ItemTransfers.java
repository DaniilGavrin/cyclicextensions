package ru.bytewizard.cyclicextensions.pipes;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

public final class ItemTransfers {
    private ItemTransfers() {}
    private record Port(IItemHandler handler) implements SafeTransfer.Port<ItemStack> {
        public int slots() { return handler.getSlots(); }
        public ItemStack extract(int slot, int count, boolean simulate) { return handler.extractItem(slot,count,simulate); }
        public ItemStack insert(int slot, ItemStack stack, boolean simulate) { return handler.insertItem(slot,stack,simulate); }
    }
    private static final SafeTransfer.Stacks<ItemStack> OPS = new SafeTransfer.Stacks<>() {
        public int count(ItemStack stack) { return stack.getCount(); }
        public int limit(ItemStack stack) { return stack.getMaxStackSize(); }
        public ItemStack withCount(ItemStack stack, int count) { return stack.copyWithCount(count); }
        public boolean same(ItemStack a, ItemStack b) { return ItemStack.isSameItemSameComponents(a,b); }
    };
    public static int move(IItemHandler source, IItemHandler target, int budget,
                           Predicate<ItemStack> filter, Consumer<ItemStack> overflow) {
        if (source == null || target == null || source == target || budget <= 0) return 0;
        return SafeTransfer.move(new Port(source),new Port(target),budget,OPS,filter,overflow);
    }
}
