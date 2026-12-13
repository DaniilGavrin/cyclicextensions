package ru.bytewizard.cyclicextensions.mixin;

import com.lothrazar.cyclic.block.harvester.TileHarvester;
import com.lothrazar.cyclic.util.HarvestUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.bytewizard.cyclicextensions.HarvesterConfig;
import ru.bytewizard.cyclicextensions.harvester.ScanArea;

@Mixin(value = TileHarvester.class, remap = false)
public abstract class TileHarvesterMixin {
    @Shadow private int radius;
    @Shadow private int height;
    @Shadow private boolean directionIsUp;
    @Shadow private int shapeIndex;
    @Shadow BlockPos targetPos;

    /**
     * Intercept only the work section, after Cyclic's original energy sync,
     * redstone, energy, lit-state and logical-side checks.
     */
    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lcom/lothrazar/cyclic/block/harvester/TileHarvester;getShape()Ljava/util/List;",
            remap = false), cancellable = true, remap = false)
    private void cyclicextensions$scan(CallbackInfo ci) {
        if (!HarvesterConfig.ENABLED.get()) {
            return;
        }
        TileHarvester self = (TileHarvester) (Object) this;
        if (!(self.getLevel() instanceof ServerLevel level)) {
            return;
        }
        Direction facing = self.getBlockState().getValue(BlockStateProperties.FACING);
        // Keep the original radius/height limits for this first release.
        if (radius < 0 || radius > TileHarvester.MAX_SIZE ||
                height < 0 || height > TileHarvester.MAX_HEIGHT) {
            return;
        }
        int sign = facing.getAxis().isVertical()
                ? (facing == Direction.UP ? 1 : -1)
                : (directionIsUp ? 1 : -1);
        ScanArea area = new ScanArea(radius, sign * height);
        BlockPos center = self.getBlockPos().relative(facing,
                facing.getAxis().isVertical() ? 1 : radius + 1);
        int checks = Math.min(area.size(), HarvesterConfig.CHECKS_PER_TICK.get());
        int maxHarvests = HarvesterConfig.HARVESTS_PER_TICK.get();
        int cost = TileHarvester.POWERCONF.get();
        IEnergyStorage energy = self.getEnergyHandler(null);
        int harvested = 0;
        // The original cursor is still stored in Cyclic's own NBT.
        for (int i = 0; i < checks && harvested < maxHarvests; i++) {
            if (cost > 0 && energy.getEnergyStored() < cost) {
                break;
            }
            int index = area.normalize(shapeIndex);
            shapeIndex = index + 1;
            targetPos = center.offset(area.xOffset(index), area.yOffset(index), area.zOffset(index));
            // No chunk loads just to inspect a target, and no scans outside build height.
            if (level.isOutsideBuildHeight(targetPos) || !level.hasChunkAt(targetPos)) {
                continue;
            }
            // Delegate crop compatibility, drops and replanting to Cyclic.
            if (HarvestUtil.tryHarvestSingle(level, targetPos)) {
                energy.extractEnergy(cost, false);
                harvested++;
            }
        }
        // Keep original cursor/energy fields and mark successful work for saving.
        if (harvested > 0) {
            self.setChanged();
        }
        ci.cancel();
    }
}
