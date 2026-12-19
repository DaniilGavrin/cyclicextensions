package ru.bytewizard.cyclicextensions;

import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.EnumConnectType;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.Arrays;

@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class PipeBench {
    static final int N = 12;
    static void step(TileCableItem[] pipes) {
        for (var p : pipes) TileCableItem.serverTick(p.getLevel(),p.getBlockPos(),p.getBlockState(),p);
    }
    static void feed(TileCableItem p) {
        var input = p.getItemHandler(Direction.WEST);
        for (int i=0;i<8;i++)
            if (!input.insertItem(i,new ItemStack(Items.OAK_LOG,64),false).isEmpty())
                throw new AssertionError("Input stalled at slot "+i);
    }
    static void bench(String label, TileCableItem[] pipes, BarrelBlockEntity out, boolean flow) {
        long[] times = new long[7];
        for (int pass=-2;pass<times.length;pass++) {
            long sum=0;
            for(int i=0;i<700;i++) {
                if (flow) feed(pipes[0]);
                long start=System.nanoTime();
                step(pipes);
                sum+=System.nanoTime()-start;
                if(flow) {
                    if(out.countItem(Items.OAK_LOG)!=512) throw new AssertionError("Throughput changed");
                    out.clearContent();
                }
            }
            if(pass>=0) times[pass]=sum/(700*N);
        }
        Arrays.sort(times);
        System.out.println("PIPE_BENCH "+label+" ns/cable/step "+Arrays.toString(times));
    }

    @GameTest(template="ancient_city/city_center/city_center_1", timeoutTicks=100)
    public static void line(GameTestHelper h) {
        var state=BuiltInRegistries.BLOCK.get(ResourceLocation.parse("cyclic:item_pipe")).defaultBlockState();
        BlockPos first=new BlockPos(2,5,4);
        for(int i=0;i<N;i++) h.setBlock(first.east(i),state);
        h.setBlock(first.east(N),Blocks.BARREL);
        BarrelBlockEntity out=h.getBlockEntity(first.east(N));
        var pipes=new TileCableItem[N];
        for(var dir:Direction.values())
            state=state.setValue(CableBase.FACING_TO_PROPERTY_MAP.get(dir),
                dir.getAxis()==Direction.Axis.X ? EnumConnectType.INVENTORY : EnumConnectType.BLOCKED);
        for(int i=0;i<N;i++) {
            h.getLevel().setBlock(h.absolutePos(first.east(i)),state,2);
            pipes[i]=h.getBlockEntity(first.east(i));
        }
        step(pipes);
        bench("idle",pipes,out,false);
        bench("flow512",pipes,out,true);
        for(var p:pipes) {
            var buf=p.getItemHandler(Direction.WEST);
            for(int i=0;i<16;i++) buf.insertItem(i,new ItemStack(Items.OAK_LOG,64),false);
        }
        for(int i=0;i<out.getContainerSize();i++) out.setItem(i,new ItemStack(Items.STONE,64));
        bench("blocked",pipes,out,false);
        out.clearContent();
        step(pipes);
        h.assertTrue(out.countItem(Items.OAK_LOG)==512,"Didn't resume");
        h.succeed();
    }
}
