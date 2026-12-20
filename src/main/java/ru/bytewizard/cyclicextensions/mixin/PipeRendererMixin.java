package ru.bytewizard.cyclicextensions.mixin;

import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.block.facade.RenderCableFacade;
import com.lothrazar.library.core.IBlockFacade;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;

/** Bare pipes are baked chunk models. Do not enqueue an empty global facade render. */
@Mixin(value = BlockEntityRenderDispatcher.class, remap = false)
public abstract class PipeRendererMixin {
    @ModifyReturnValue(method = "getRenderer", at = @At("RETURN"))
    private BlockEntityRenderer<?> cyclicextensions$skipBarePipe(BlockEntityRenderer<?> renderer, BlockEntity entity) {
        if (entity instanceof TileCableItem && renderer != null
                && renderer.getClass() == RenderCableFacade.class) {
            var state = entity.getBlockState();
            if (state.hasProperty(IBlockFacade.HAS_FACADE) && !state.getValue(IBlockFacade.HAS_FACADE))
                return null;
        }
        return renderer;
    }
}
