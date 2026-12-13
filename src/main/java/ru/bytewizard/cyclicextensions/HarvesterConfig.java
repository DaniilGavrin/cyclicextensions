package ru.bytewizard.cyclicextensions;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class HarvesterConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue CHECKS_PER_TICK;
    public static final ModConfigSpec.IntValue HARVESTS_PER_TICK;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("harvester");
        ENABLED = builder.comment("Use the optimized scanner. False restores stock Cyclic behavior.")
                .define("enabled", true);
        CHECKS_PER_TICK = builder.comment("Maximum positions visited per active harvester per tick.")
                .defineInRange("checksPerTick", 128, 1, 512);
        HARVESTS_PER_TICK = builder.comment("Maximum successful harvests per active harvester per tick. Energy is charged separately for each.")
                .defineInRange("harvestsPerTick", 8, 1, 64);
        builder.pop();
        SPEC = builder.build();
    }

    private HarvesterConfig() {}
}
