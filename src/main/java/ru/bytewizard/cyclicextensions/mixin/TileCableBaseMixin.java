package ru.bytewizard.cyclicextensions.mixin;

import java.util.Map;
import com.lothrazar.cyclic.block.cable.TileCableBase;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.bytewizard.cyclicextensions.pipes.PipeRouter;
import ru.bytewizard.cyclicextensions.pipes.PipeAccess;
import ru.bytewizard.cyclicextensions.pipes.PipeBuffer;

@Mixin(value = TileCableBase.class, remap = false)
public abstract class TileCableBaseMixin implements PipeAccess {
    @Shadow @Final protected Map<Direction,IItemHandler> mapItemFlow;
    @Unique private static final Direction[] cyclicextensions$SIDES = Direction.values();

    @Inject(method = "setIsItem", at = @At("TAIL"), remap = false)
    private void cyclicextensions$buffers(CallbackInfo ci) {
        TileCableBase self = (TileCableBase)(Object)this;
        if (!(self instanceof TileCableItem)) return;
        for (Direction side : cyclicextensions$SIDES) {
            mapItemFlow.put(side,new PipeBuffer(self));
        }
    }

    @Unique private PipeRouter cyclicextensions$router;

    @Inject(method = "tickItem", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$fastItemTick(CallbackInfo ci) {
        if ((Object)this instanceof TileCableItem tile && tile.getLevel() instanceof ServerLevel level) {
            if (cyclicextensions$router == null) cyclicextensions$router = new PipeRouter(tile, mapItemFlow);
            ci.cancel();
            cyclicextensions$router.tick(level);
        }
    }

    @Override public void cyclicextensions$dropBuffers() {
        TileCableBase self = (TileCableBase)(Object)this;
        if (!(self instanceof TileCableItem) || !(self.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = self.getBlockPos();
        // Stock removal cannot see buffers behind blocked faces. Empty every
        // raw buffer before the original drop routine so no slot is lost or duplicated.
        for (IItemHandler handler : mapItemFlow.values()) {
            for (int i = 0; i < handler.getSlots(); i++) {
                ItemStack stack = handler.extractItem(i,Integer.MAX_VALUE,false);
                if (!stack.isEmpty()) Containers.dropItemStack(level,pos.getX(),pos.getY(),pos.getZ(),stack);
            }
        }
    }
}
