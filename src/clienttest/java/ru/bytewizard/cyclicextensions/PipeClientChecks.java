package ru.bytewizard.cyclicextensions;

import com.lothrazar.cyclic.block.cable.item.TileCableItem;
import com.lothrazar.cyclic.block.facade.RenderCableFacade;
import com.lothrazar.cyclic.registry.BlockRegistry;
import com.lothrazar.library.core.IBlockFacade;
import java.util.Map;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Runs in NeoForge's client-side data launch, without a display or GL context. */
@EventBusSubscriber(modid = CyclicExtensions.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class PipeClientChecks {
    @SubscribeEvent
    public static void verify(GatherDataEvent event) throws ReflectiveOperationException {
        var dispatcher = new BlockEntityRenderDispatcher(null, null, null, null, null);
        var blocks = new BlockRenderDispatcher(null, null, null);
        var context = new BlockEntityRendererProvider.Context(dispatcher, blocks, null, null, null, null);
        var facade = new RenderCableFacade(context);
        var bare = BlockRegistry.ITEM_PIPE.get().defaultBlockState().setValue(IBlockFacade.HAS_FACADE, false);
        var pipe = new TileCableItem(BlockPos.ZERO, bare);
        var field = BlockEntityRenderDispatcher.class.getDeclaredField("renderers");
        field.setAccessible(true);
        field.set(dispatcher, Map.of(pipe.getType(), facade));
        for (int i = 0; i < 28324; i++) {
            if (dispatcher.getRenderer(pipe) != null) throw new AssertionError("Bare pipe enqueued");
        }
        pipe.setBlockState(bare.setValue(IBlockFacade.HAS_FACADE, true));
        if ((Object)dispatcher.getRenderer(pipe) != facade) throw new AssertionError("Facade missing");
        pipe.setBlockState(bare);
        if (dispatcher.getRenderer(pipe) != null) throw new AssertionError("Stale facade");
        BlockEntityRenderer<TileCableItem> custom = (be, partial, pose, buffers, light, overlay) -> {};
        field.set(dispatcher, Map.of(pipe.getType(), custom));
        if (dispatcher.getRenderer(pipe) != custom) throw new AssertionError("Custom renderer removed");
        System.out.println("PIPE_CLIENT_CHECKS passed: 28324 bare lookups, facade toggle, custom renderer");
    }
}
