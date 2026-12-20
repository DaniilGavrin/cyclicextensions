package ru.bytewizard.cyclicextensions.mixin;

import java.util.Map;
import com.lothrazar.cyclic.block.cable.TileCableBase;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.bytewizard.cyclicextensions.pipes.PipeMetrics;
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
    // Allocate each buffer once instead of discarding six stock handlers.
    @Redirect(method = "setIsItem", at = @At(value = "NEW",
        target = "net/neoforged/neoforge/items/ItemStackHandler"), remap = false)
    private ItemStackHandler cyclicextensions$buffer(int size) {
        return (Object)this instanceof TileCableItem tile ? new PipeBuffer(tile) : new ItemStackHandler(size);
    }

    @Unique private int cyclicextensions$remaining;
    @Unique private BlockState cyclicextensions$sleepState;

    @Override public void cyclicextensions$sleep(int ticks) {
        cyclicextensions$remaining = ticks;
        if (ticks > 0) cyclicextensions$sleepState = ((TileCableBase)(Object)this).getBlockState();
    }

    @Unique private PipeRouter cyclicextensions$router;

    @Override public PipeRouter cyclicextensions$router() {
        if (cyclicextensions$router == null)
            cyclicextensions$router = new PipeRouter((TileCableItem)(Object)this, mapItemFlow);
        return cyclicextensions$router;
    }

    @Inject(method = "tickItem", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$fastItemTick(CallbackInfo ci) {
        if ((Object)this instanceof TileCableItem tile && tile.getLevel() instanceof ServerLevel level) {
            ci.cancel();
            if (cyclicextensions$remaining > 0 && tile.getBlockState() == cyclicextensions$sleepState) {
                cyclicextensions$remaining--;
                PipeMetrics.sleeping();
                return;
            }
            cyclicextensions$remaining = 0;
            cyclicextensions$router().tick(level);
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
                ItemStack stack;
                while (!(stack = handler.extractItem(i, Integer.MAX_VALUE, false)).isEmpty()) {
                    Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
                }
            }
        }
    }
}
