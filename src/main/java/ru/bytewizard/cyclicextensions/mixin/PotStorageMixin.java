package ru.bytewizard.cyclicextensions.mixin;

import java.lang.ref.WeakReference;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.bytewizard.cyclicextensions.pipes.PipeRouter;
import ru.bytewizard.cyclicextensions.pipes.PotSource;

@Pseudo
@Mixin(targets = "net.darkhax.botanypots.common.impl.block.entity.AbstractBotanyPotBlockEntity", remap = false)
public abstract class PotStorageMixin implements PotSource {
    @Unique private WeakReference<PipeRouter> cyclicextensions$below;

    @Override public void cyclicextensions$watch(PipeRouter router) {
        cyclicextensions$below = new WeakReference<>(router);
    }

    @Override public void cyclicextensions$wake() {
        if (cyclicextensions$below == null) return;
        PipeRouter router = cyclicextensions$below.get();
        if (router != null) router.wake();
    }

    @Inject(method = "setItem(ILnet/minecraft/world/item/ItemStack;)V", at = @At("TAIL"), require = 0)
    private void cyclicextensions$storage(int slot, ItemStack stack, CallbackInfo ci) {
        if (!stack.isEmpty()) cyclicextensions$wake();
    }
}
