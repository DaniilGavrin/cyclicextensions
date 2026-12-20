package ru.bytewizard.cyclicextensions.mixin;

import com.lothrazar.cyclic.block.cable.item.BlockCableItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.bytewizard.cyclicextensions.pipes.PipeAccess;

@Mixin(value = BlockCableItem.class, remap = false)
public abstract class BlockCableItemMixin {
    @Inject(method = "onRemove", at = @At("HEAD"), remap = false)
    private void cyclicextensions$dropAll(BlockState oldState, Level level, BlockPos pos,
                                          BlockState newState, boolean moving, CallbackInfo ci) {
        if (level.isClientSide) return;
        if (oldState.getBlock() == newState.getBlock()) {
            if (oldState != newState) level.invalidateCapabilities(pos);
        } else if (level.getBlockEntity(pos) instanceof PipeAccess access) {
            access.cyclicextensions$dropBuffers();
        }
    }
}
