package ru.bytewizard.cyclicextensions;

import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.EnumConnectType;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.registry.BlockRegistry;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Disposable GameTest world ONLY. Places a large array outside the template. */
@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public final class PipeStress {
    private static final int COUNT = 28324;
    private static final int WIDTH = 118;
    private static void step(TileCableItem[] pipes) {
        for (var pipe : pipes) TileCableItem.serverTick(pipe.getLevel(), pipe.getBlockPos(), pipe.getBlockState(), pipe);
    }

    private static void measure(String label, TileCableItem[] pipes) {
        for (int i = 0; i < 20; i++) step(pipes);
        long[] times = new long[60];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            step(pipes);
            times[i] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        System.out.printf(java.util.Locale.ROOT, "PIPE_STRESS %s %d median %.3f ms p95 %.3f ms%n",
            label, pipes.length, times[30]/1e6, times[56]/1e6);
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="stress", timeoutTicks=500)
    public static void farm(GameTestHelper h) {
        var level = h.getLevel();
        var state = BlockRegistry.ITEM_PIPE.get().defaultBlockState();
        for (var side : Direction.values())
            state = state.setValue(CableBase.FACING_TO_PROPERTY_MAP.get(side), switch (side) {
                case UP -> EnumConnectType.CABLE;
                case WEST, EAST -> EnumConnectType.INVENTORY;
                default -> EnumConnectType.NONE;
            });
        var pipes = new TileCableItem[COUNT];
        var potId = ResourceLocation.parse("botanypots:terracotta_hopper_botany_pot");
        boolean pots = BuiltInRegistries.BLOCK.containsKey(potId);
        var source = pots ? BuiltInRegistries.BLOCK.get(potId) : Blocks.BARREL;
        int offset = pots ? 3 : 0;
        var sources = new Container[COUNT];
        var outputs = new BarrelBlockEntity[(COUNT + WIDTH - 1) / WIDTH];
        var origin = h.absolutePos(new BlockPos(0, 60, 0));
        for (int i = 0; i < COUNT; i++) {
            var pos = origin.offset(i % WIDTH, 3 * (i / (WIDTH * 60)), 2 * ((i / WIDTH) % 60));
            level.setBlock(pos.above(), source.defaultBlockState(), 18);
            level.setBlock(pos, state, 18);
            pipes[i] = (TileCableItem)level.getBlockEntity(pos);
            sources[i] = (Container)level.getBlockEntity(pos.above());
            if ((i + 1) % WIDTH == 0 || i + 1 == COUNT) {
                level.setBlock(pos.east(), Blocks.BARREL.defaultBlockState(), 18);
                outputs[i / WIDTH] = (BarrelBlockEntity)level.getBlockEntity(pos.east());
            }
        }
        measure(pots ? "empty-pots" : "empty-barrels", pipes);
        for (int i = 0; i < COUNT; i += WIDTH) {
            for (int slot = 0; slot < 8; slot++)
                sources[i].setItem(offset + slot, new ItemStack(Items.OAK_LOG, 64));
        }
        step(pipes);
        for (var out : outputs) h.assertTrue(out.countItem(Items.OAK_LOG) == 512, "Line throughput");
        System.out.println("PIPE_STRESS delivered " + outputs.length * 512 + " items in one ordered step");
        for (var out : outputs) out.clearContent();
        for (int i = 0; i < COUNT; i++) sources[i].setItem(offset, new ItemStack(Items.APPLE, 1));
        for (int i = 0; i < WIDTH * 2; i++) step(pipes);
        int delivered = Arrays.stream(outputs).mapToInt(b -> b.countItem(Items.APPLE)).sum();
        System.out.println("PIPE_STRESS drained " + delivered + " of " + COUNT);
        h.assertTrue(delivered == COUNT, "Lost, duplicated or stranded items");
        // Measure the entire routing step with pre-filled real inventories.
        // Include extraction, contention, hops and insertion. Exclude only
        // generating the workload and verifying/emptying the barrels.
        long[] times = new long[21];
        for (int pass = -4; pass < times.length; pass++) {
            for (var out : outputs) out.clearContent();
            for (var src : sources) src.setItem(offset, new ItemStack(Items.APPLE, 1));
            long start = System.nanoTime();
            step(pipes);
            long elapsed = System.nanoTime() - start;
            if (pass >= 0) times[pass] = elapsed;
            int count = Arrays.stream(outputs).mapToInt(b -> b.countItem(Items.APPLE)).sum();
            h.assertTrue(count == COUNT, "Synchronous harvest delivery " + count);
        }
        Arrays.sort(times);
        System.out.printf(java.util.Locale.ROOT, "PIPE_STRESS simultaneous median %.3f ms p95 %.3f ms%n",
            times[10]/1e6, times[19]/1e6);
        for (var out : outputs) {
            for (int i = 0; i < out.getContainerSize(); i++) out.setItem(i, new ItemStack(Items.STONE, 64));
        }
        for (var src : sources) src.setItem(offset, new ItemStack(Items.APPLE, 1));
        step(pipes);
        for (var out : outputs) out.clearContent();
        for (int i = 0; i < 4; i++) step(pipes);
        int resumed = Arrays.stream(outputs).mapToInt(b -> b.countItem(Items.APPLE)).sum();
        h.assertTrue(resumed == COUNT, "Post-backpressure delivery " + resumed);
        System.out.println("PIPE_STRESS recovered " + resumed + " items after blocked outputs");
        h.succeed();
    }
}
