package ru.bytewizard.cyclicextensions.mixin;

import java.util.ArrayList;
import com.lothrazar.cyclic.block.crafter.TileCrafter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.bytewizard.cyclicextensions.HarvesterConfig;

@Mixin(value = TileCrafter.class, remap = false)
public abstract class TileCrafterMixin {
    @Shadow ItemStackHandler inputHandler;
    @Shadow @org.spongepowered.asm.mixin.Final ItemStackHandler gridCap;
    @Unique private boolean cyclicextensions$batch, cyclicextensions$crafted, cyclicextensions$resolved, cyclicextensions$fast;
    @Unique private RecipeHolder<CraftingRecipe> cyclicextensions$recipe;

    @Inject(method = "serverTick()V", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$batchCraft(CallbackInfo ci) {
        if (cyclicextensions$batch || !HarvesterConfig.CRAFTER_ENABLED.get()) return;
        TileCrafter self = (TileCrafter)(Object)this;
        if (self.getLevel() == null || self.getLevel().isClientSide) return;
        cyclicextensions$batch = true;
        cyclicextensions$resolved = false;
        cyclicextensions$fast = false;
        try {
            int count = HarvesterConfig.CRAFT_INTERVAL.get() == 1 ? HarvesterConfig.CRAFTS_PER_TICK.get() : 1;
            for (int i = 0; i < count; i++) {
                cyclicextensions$crafted = false;
                self.serverTick();
                if (!cyclicextensions$crafted || !cyclicextensions$fast) break;
            }
        } finally {
            cyclicextensions$batch = false;
            cyclicextensions$resolved = false;
            cyclicextensions$fast = false;
            cyclicextensions$recipe = null;
        }
        ci.cancel();
    }

    @Inject(method = "findMatchingRecipe", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$reuseRecipe(ArrayList<ItemStack> grid, CallbackInfoReturnable<RecipeHolder<CraftingRecipe>> cir) {
        if (cyclicextensions$batch && cyclicextensions$resolved) cir.setReturnValue(cyclicextensions$recipe);
    }
    @Inject(method = "findMatchingRecipe", at = @At("RETURN"), remap = false)
    private void cyclicextensions$rememberRecipe(ArrayList<ItemStack> grid, CallbackInfoReturnable<RecipeHolder<CraftingRecipe>> cir) {
        if (!cyclicextensions$batch || cyclicextensions$resolved) return;
        cyclicextensions$resolved = true;
        cyclicextensions$recipe = cir.getReturnValue();
        if (cyclicextensions$recipe == null) return;
        ArrayList<ItemStack> stacks = new ArrayList<>(9);
        for (int i=0;i<9;i++) stacks.add(gridCap.getStackInSlot(i).copy());
        // Keep recipes with container/tool remainders on original timing.
        cyclicextensions$fast = cyclicextensions$recipe.value().getRemainingItems(CraftingInput.of(3,3,stacks))
            .stream().allMatch(ItemStack::isEmpty);
    }
    @ModifyConstant(method = "serverTick()V", constant = @Constant(intValue = 40), remap = false)
    private int cyclicextensions$interval(int original) {
        return cyclicextensions$batch && cyclicextensions$fast ? HarvesterConfig.CRAFT_INTERVAL.get() : original;
    }

    @Inject(method = "doCraft", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$consumeRecipe(RecipeHolder<CraftingRecipe> recipe, CallbackInfoReturnable<Boolean> cir) {
        if (!cyclicextensions$batch || !cyclicextensions$fast) return;
        // Plan exact per-slot debits before mutating anything. Stock rollback
        // copies entire original stacks and can duplicate on a failed craft.
        int slots = inputHandler.getSlots();
        int[] debit = new int[slots];
        for (Ingredient ingredient : recipe.value().getIngredients()) {
            if (ingredient.isEmpty()) continue;
            boolean found = false;
            for (int slot=0;slot<slots;slot++) {
                ItemStack stack = inputHandler.getStackInSlot(slot);
                if (stack.getCount() > debit[slot] && ingredient.test(stack)) {
                    debit[slot]++;
                    found = true;
                    break;
                }
            }
            if (!found) { cir.setReturnValue(false); return; }
        }
        for (int i=0;i<slots;i++) {
            if (debit[i] > 0 && inputHandler.extractItem(i,debit[i],true).getCount() != debit[i]) {
                cir.setReturnValue(false); return;
            }
        }
        // This is the crafter's own ordinary ItemStackHandler on the server thread.
        for (int i=0;i<slots;i++) if (debit[i]>0) inputHandler.extractItem(i,debit[i],false);
        cyclicextensions$crafted = true;
        ((TileCrafter)(Object)this).setChanged();
        cir.setReturnValue(true);
    }
}
