package ru.bytewizard.cyclicextensions;

import com.lothrazar.cyclic.block.cable.CableBase;
import com.lothrazar.cyclic.block.cable.EnumConnectType;
import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.item.datacard.filter.FilterCardItem;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import ru.bytewizard.cyclicextensions.pipes.*;

@GameTestHolder("minecraft")
@PrefixGameTestTemplate(false)
public class PipeChecks {
    private static final BlockPos POS = new BlockPos(1,2,1);
    private static TileCableItem pipe(GameTestHelper h) {
        h.setBlock(POS, BuiltInRegistries.BLOCK.get(ResourceLocation.parse("cyclic:item_pipe")));
        return h.getBlockEntity(POS);
    }
    private static void step(TileCableItem tile) {
        TileCableItem.serverTick(tile.getLevel(), tile.getBlockPos(), tile.getBlockState(), tile);
    }
    private static ItemStack sample(Random r) {
        ItemStack s = switch (r.nextInt(7)) {
            case 0,1 -> ItemStack.EMPTY;
            case 2 -> Items.ENDER_PEARL.getDefaultInstance();
            case 3 -> Items.IRON_PICKAXE.getDefaultInstance();
            case 4 -> Items.APPLE.getDefaultInstance();
            default -> Items.OAK_LOG.getDefaultInstance();
        };
        if (!s.isEmpty()) {
            s.setCount(1+r.nextInt(s.getMaxStackSize()));
            if (r.nextBoolean()) s.set(DataComponents.CUSTOM_NAME, Component.literal("A"));
        }
        return s;
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void compare(GameTestHelper h) {
        TileCableItem owner=pipe(h);
        var r = new Random(5600);
        var a = new PipeBuffer(owner);
        var b = new PipeBuffer(owner);
        int[] sizes = {1, 2, 8, 16, 63, 64, 65};
        for(int trial=0;trial<2000;trial++) {
            int m=sizes[r.nextInt(sizes.length)], n=sizes[r.nextInt(sizes.length)];
            a.setSize(m);
            b.setSize(n);
            var refA=new ItemStackHandler(m);
            var refB=new ItemStackHandler(n);
            for (int i=0;i<m+n;i++) {
                ItemStack s=sample(r);
                (i<m ? a : b).setStackInSlot(i<m ? i : i-m,s);
                (i<m ? refA : refB).setStackInSlot(i<m ? i : i-m,s.copy());
            }
            int budget=1+r.nextInt(1024);
            Predicate<ItemStack> filter = r.nextBoolean() ? ItemTransfers.ANY : s->s.is(Items.OAK_LOG);
            int expected = ItemTransfers.move(refA,refB,budget,filter,s->{throw new AssertionError();});
            int actual = ItemTransfers.move(a,b,budget,filter,s->{throw new AssertionError();});
            h.assertTrue(expected==actual,"Budget mismatch "+trial);
            for (int i=0;i<m+n;i++) {
                int slot=i<m ? i : i-m;
                h.assertTrue(ItemStack.matches((i<m ? a : b).getStackInSlot(slot),
                    (i<m ? refA : refB).getStackInSlot(slot)),"Layout mismatch "+trial);
            }
        }
        h.succeed();
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void savedTail(GameTestHelper h) {
        var owner=pipe(h);
        var a=new PipeBuffer(owner);
        a.resizeSafely(64);
        a.setStackInSlot(63,new ItemStack(Items.OAK_LOG,37));
        var b=new PipeBuffer(owner);
        b.deserializeNBT(h.getLevel().registryAccess(),a.serializeNBT(h.getLevel().registryAccess()));
        b.resizeSafely(1);
        h.assertTrue(!b.empty() && b.getSlots()==64,"Lost occupied tail");
        var dst=new PipeBuffer(owner);
        int count=ItemTransfers.move(b,dst,512,s->true,s->{throw new AssertionError();});
        h.assertTrue(count==37 && b.empty() && dst.getStackInSlot(0).getCount()==37,"High bit transfer failed");
        b.resizeSafely(1);
        h.assertTrue(b.getSlots()==1,"Shrink failed");
        h.succeed();
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void twoInputs(GameTestHelper h) {
        h.setBlock(POS.west(),Blocks.BARREL);
        h.setBlock(POS.east(),Blocks.BARREL);
        h.setBlock(POS.north(),Blocks.BARREL);
        var tile=pipe(h);
        var state=tile.getBlockState();
        for (Direction side:Direction.values())
            state=state.setValue(CableBase.FACING_TO_PROPERTY_MAP.get(side),switch(side) {
                case WEST,NORTH -> EnumConnectType.CABLE;
                case EAST -> EnumConnectType.INVENTORY;
                default -> EnumConnectType.BLOCKED;
            });
        h.getLevel().setBlock(h.absolutePos(POS),state,2);
        BarrelBlockEntity west=h.getBlockEntity(POS.west()), north=h.getBlockEntity(POS.north()), out=h.getBlockEntity(POS.east());
        for(int i=0;i<8;i++) {
            west.setItem(i,new ItemStack(Items.OAK_LOG,64));
            north.setItem(i,new ItemStack(Items.OAK_LOG,64));
        }
        step(tile);
        h.assertTrue(west.isEmpty() && north.isEmpty() && out.countItem(Items.OAK_LOG)==512,"Shared output budget");
        step(tile);
        h.assertTrue(out.countItem(Items.OAK_LOG)==1024,"Drain remaining input");
        var card=BuiltInRegistries.ITEM.get(ResourceLocation.parse("cyclic:filter_data")).getDefaultInstance();
        var storage=card.getCapability(Capabilities.ItemHandler.ITEM);
        h.assertTrue(storage!=null,"Missing filter capability");
        storage.insertItem(0,Items.APPLE.getDefaultInstance(),false);
        if (!FilterCardItem.filterAllowsExtract(card,Items.APPLE.getDefaultInstance())) FilterCardItem.toggleFilterType(card);
        h.assertTrue(!FilterCardItem.filterAllowsExtract(card,Items.OAK_LOG.getDefaultInstance()),"Filter setup");
        tile.itemFilter.setStackInSlot(0,card);
        var push = tile.getItemHandler(Direction.WEST);
        for (boolean simulate : new boolean[]{true, false})
            h.assertTrue(push.insertItem(0,new ItemStack(Items.OAK_LOG,32),simulate).getCount() == 32,
                    "Direct push bypassed extraction filter");
        h.assertTrue(push.insertItem(0,new ItemStack(Items.APPLE,1),true).isEmpty(), "Allowed push rejected");
        west.setItem(0,new ItemStack(Items.OAK_LOG,32));
        west.setItem(1,new ItemStack(Items.APPLE,8));
        step(tile);
        h.assertTrue(west.countItem(Items.OAK_LOG)==32 && out.countItem(Items.APPLE)==8,"Extraction filter");
        h.getLevel().setBlock(h.absolutePos(POS),state.setValue(CableBase.EAST,EnumConnectType.BLOCKED),2);
        west.setItem(1,new ItemStack(Items.APPLE,12));
        step(tile);
        h.assertTrue(out.countItem(Items.APPLE)==8,"Blocked face leaked");
        h.getLevel().setBlock(h.absolutePos(POS),state,2);
        step(tile);
        h.assertTrue(out.countItem(Items.APPLE)==20,"Reconnected face failed");
        h.succeed();
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void removal(GameTestHelper h) {
        var tile = pipe(h);
        var pos = h.absolutePos(POS);
        var level = h.getLevel();
        level.setBlock(pos, tile.getBlockState().setValue(CableBase.WEST,EnumConnectType.CABLE),2);
        step(tile);
        var input = tile.getItemHandler(Direction.WEST);
        ((PipeBuffer)input).setStackInSlot(0,new ItemStack(Items.OAK_LOG,137));
        input.insertItem(15,new ItemStack(Items.OAK_LOG,12),false);
        level.setBlock(pos, tile.getBlockState().setValue(CableBase.WEST,EnumConnectType.BLOCKED),2);
        h.setBlock(POS,Blocks.AIR);
        int logs = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(0.25)).stream()
            .map(e -> e.getItem()).filter(s -> s.is(Items.OAK_LOG)).mapToInt(ItemStack::getCount).sum();
        h.assertTrue(logs == 149, "Expected 149 logs dropped, got " + logs);
        h.succeed();
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void packed(GameTestHelper h) {
        var owner = pipe(h);
        var a = new PipeBuffer(owner);
        var b = new PipeBuffer(owner);
        a.setSize(64);
        b.setSize(64);
        for (int i = 0; i < 64; i++) a.insertItem(i, new ItemStack(Items.OAK_LOG, 64), false);
        for (int i = 0; i < 25000; i++) {
            int moved = ItemTransfers.move(a, b, 4096, ItemTransfers.ANY, s -> { throw new AssertionError(); });
            h.assertTrue(moved == 4096 && a.empty() && b.full(), "64-slot prefix accounting");
            var tmp = a;
            a = b;
            b = tmp;
        }
        a.extractItem(63, 63, false);
        h.assertTrue(ItemTransfers.move(a,b,4096,ItemTransfers.ANY,s -> { throw new AssertionError(); }) == 4033,
                "Stale count after partial extraction");
        h.assertTrue(b.getStackInSlot(63).getCount() == 1 && a.empty(), "Partial tail");
        b.setStackInSlot(0, new ItemStack(Items.ENDER_PEARL, 28));
        h.assertTrue(ItemTransfers.move(b,a,27,ItemTransfers.ANY,s -> { throw new AssertionError(); }) == 27
                && a.getStackInSlot(0).getCount() == 16 && a.getStackInSlot(1).getCount() == 11
                && b.getStackInSlot(0).getCount() == 1, "Oversize legacy stack");
        h.succeed();
    }

    @GameTest(template="village/plains/plains_lamp_1", batch="checks")
    public static void ring(GameTestHelper h) {
        var level = h.getLevel();
        var p = h.absolutePos(POS);
        var state = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("cyclic:item_pipe")).defaultBlockState();
        for (var side : Direction.values())
            state = state.setValue(CableBase.FACING_TO_PROPERTY_MAP.get(side),
                    side.getAxis().isVertical() ? EnumConnectType.BLOCKED : EnumConnectType.INVENTORY);
        BlockPos[] positions = {p, p.east(), p.east().south(), p.south()};
        TileCableItem[] pipes = new TileCableItem[4];
        for (int i = 0; i < 4; i++) {
            level.setBlock(positions[i], state, 18);
            pipes[i] = (TileCableItem)level.getBlockEntity(positions[i]);
        }
        var input = pipes[0].getItemHandler(Direction.WEST);
        input.insertItem(0, new ItemStack(Items.APPLE, 13), false);
        for (int i = 0; i < 10; i++) PipeBench.step(pipes);
        h.assertTrue(input.getStackInSlot(0).getCount() == 13, "Circulation in a closed ring");
        var sink = positions[2].east();
        for (int pass = 0; pass < 2; pass++) {
            level.setBlock(sink, Blocks.BARREL.defaultBlockState(), 18);
            BarrelBlockEntity out = (BarrelBlockEntity)level.getBlockEntity(sink);
            for (int i = 0; i < 4; i++) PipeBench.step(pipes);
            h.assertTrue(out.countItem(Items.APPLE) == 13 && input.getStackInSlot(0).isEmpty(), "Replaced sink");
            out.clearContent();
            level.setBlock(sink, Blocks.AIR.defaultBlockState(), 18);
            if (pass == 0) {
                input.insertItem(0, new ItemStack(Items.APPLE, 13), false);
                PipeBench.step(pipes);
                h.assertTrue(input.getStackInSlot(0).getCount() == 13, "Invalidated sink still used");
            }
        }
        h.succeed();
    }
}
