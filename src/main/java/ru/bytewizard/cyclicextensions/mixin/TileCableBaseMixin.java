package ru.bytewizard.cyclicextensions.mixin;

import java.util.Map;
import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.EnumConnectType;
import com.lothrazar.cyclic.block.cable.TileCableBase;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.item.datacard.filter.FilterCardItem;
import com.lothrazar.cyclic.util.CapabilityUtil;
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
import ru.bytewizard.cyclicextensions.CyclicExtensions;
import ru.bytewizard.cyclicextensions.HarvesterConfig;
import ru.bytewizard.cyclicextensions.pipes.ItemTransfers;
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

    @Unique private void cyclicextensions$overflow(ServerLevel level, BlockPos pos, ItemStack stack) {
        // Only reached when a third-party capability accepts less than it simulated
        // and refuses to restore the extracted remainder. Never silently void it.
        CyclicExtensions.LOGGER.warn("Item pipe at {} could not restore {} items; dropping remainder",pos,stack.getCount());
        Containers.dropItemStack(level,pos.getX(),pos.getY(),pos.getZ(),stack);
    }

    @Inject(method = "tickItem", at = @At("HEAD"), cancellable = true, remap = false)
    private void cyclicextensions$fastItemTick(CallbackInfo ci) {
        TileCableBase self = (TileCableBase)(Object)this;
        if (!(self instanceof TileCableItem) || !(self.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = self.getBlockPos();
        int bufferSlots = HarvesterConfig.BUFFER_SLOTS.get();
        int extraction = HarvesterConfig.EXTRACTION_RATE.get();
        int transfer = HarvesterConfig.TRANSFER_RATE.get();
        IItemHandler[] adjacent = new IItemHandler[6];
        EnumConnectType[] connections = new EnumConnectType[6];
        int[] remaining = new int[6];
        for (Direction side : cyclicextensions$SIDES) {
            IItemHandler buffer = mapItemFlow.get(side);
            if (buffer instanceof PipeBuffer pipe) pipe.resizeSafely(bufferSlots);
            int i = side.ordinal();
            connections[i] = self.getBlockState().getValue(CableBase.FACING_TO_PROPERTY_MAP.get(side));
            if (connections[i].isBlocked()) continue;
            BlockPos neighbor = pos.relative(side);
            if (!level.hasChunkAt(neighbor) || level.getBlockEntity(neighbor) == null) continue;
            adjacent[i] = CapabilityUtil.item(level,neighbor,side.getOpposite());
            remaining[i] = transfer;
        }
        ItemStack filter = self.itemFilter.getStackInSlot(0);
        // Original filter applies to extraction only. Each face has an independent budget.
        for (Direction side : cyclicextensions$SIDES) {
            int i = side.ordinal();
            if (!connections[i].isExtraction() || adjacent[i] == null) continue;
            ItemTransfers.move(adjacent[i],mapItemFlow.get(side),extraction,
                stack -> FilterCardItem.filterAllowsExtract(filter,stack),
                stack -> cyclicextensions$overflow(level,pos,stack));
        }
        // Rotate both input and output order; keep a shared per-output budget.
        int first = Math.floorMod(level.getGameTime() + pos.asLong(),6);
        for (int n = 0; n < 6; n++) {
            Direction incoming = cyclicextensions$SIDES[(first+n)%6];
            IItemHandler source = mapItemFlow.get(incoming);
            boolean hasForward = false;
            for (int j = 0; j < 6; j++) {
                Direction outgoing = cyclicextensions$SIDES[(first+j)%6];
                int i = outgoing.ordinal();
                if (outgoing == incoming || connections[i].isExtraction()
                    || connections[i].isBlocked() || adjacent[i] == null) continue;
                hasForward = true;
                if (remaining[i] > 0) remaining[i] -= ItemTransfers.move(source,adjacent[i],remaining[i],
                    stack -> true,stack -> cyclicextensions$overflow(level,pos,stack));
            }
            // Only reverse at a genuine dead end, never just because the next
            // connected inventory is full. This preserves backpressure.
            int i = incoming.ordinal();
            if (!hasForward && !connections[i].isExtraction() && !connections[i].isBlocked()
                && adjacent[i] != null && remaining[i] > 0) {
                remaining[i] -= ItemTransfers.move(source,adjacent[i],remaining[i],
                    stack -> true,stack -> cyclicextensions$overflow(level,pos,stack));
            }
        }
        ci.cancel();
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
