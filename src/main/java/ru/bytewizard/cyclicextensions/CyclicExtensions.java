package ru.bytewizard.cyclicextensions;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

@Mod(CyclicExtensions.MODID)
public final class CyclicExtensions {
    public static final String MODID = "cyclicextensions";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CyclicExtensions(ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, HarvesterConfig.SPEC);
        ru.bytewizard.cyclicextensions.pipes.PipeMetrics.register();
        LOGGER.info("Cyclic Extensions loaded");
    }
}
