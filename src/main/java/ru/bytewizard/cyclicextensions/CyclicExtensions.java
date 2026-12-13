package ru.bytewizard.cyclicextensions;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(CyclicExtensions.MODID)
public final class CyclicExtensions {
    public static final String MODID = "cyclicextensions";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CyclicExtensions() {
        LOGGER.info("Cyclic Extensions loaded");
    }
}
