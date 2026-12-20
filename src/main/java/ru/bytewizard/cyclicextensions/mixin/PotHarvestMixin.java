package ru.bytewizard.cyclicextensions.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.bytewizard.cyclicextensions.pipes.PotSource;

/** The hopper harvest callback writes straight to the backing list, bypassing setItem. */
@Pseudo
@Mixin(targets = "net.darkhax.botanypots.common.impl.block.entity.BotanyPotBlockEntity", remap = false)
public abstract class PotHarvestMixin {
    @Inject(method = "tickPot", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/darkhax/botanypots/common/api/data/recipes/crop/Crop;onHarvest(Lnet/darkhax/botanypots/common/api/context/BotanyPotContext;Lnet/minecraft/world/level/Level;Ljava/util/function/Consumer;)V"),
        require = 0)
    private static void cyclicextensions$harvest(Level level, BlockPos pos, BlockState state,
                                                 @Coerce Object tile, CallbackInfo ci) {
        if (tile instanceof PotSource pot) pot.cyclicextensions$wake();
    }
}
