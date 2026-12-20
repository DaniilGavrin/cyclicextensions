package ru.bytewizard.cyclicextensions;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class HarvesterConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue CHECKS_PER_TICK;
    public static final ModConfigSpec.IntValue HARVESTS_PER_TICK;

    public static final ModConfigSpec.IntValue EXTRACTION_RATE;
    public static final ModConfigSpec.IntValue TRANSFER_RATE;
    public static final ModConfigSpec.IntValue BUFFER_SLOTS;
    public static final ModConfigSpec.IntValue IDLE_POLL;
    public static final ModConfigSpec.IntValue POT_POLL;
    public static final ModConfigSpec.BooleanValue CRAFTER_ENABLED;
    public static final ModConfigSpec.IntValue CRAFT_INTERVAL;
    public static final ModConfigSpec.IntValue CRAFTS_PER_TICK;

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
        builder.push("itemPipes");
        EXTRACTION_RATE = builder.comment("Maximum items pulled per extraction face per tick.")
                .defineInRange("extractionRate", 512, 1, 4096);
        TRANSFER_RATE = builder.comment("Maximum items forwarded per output face per tick, shared by all incoming buffers.")
                .defineInRange("transferRate", 512, 1, 4096);
        BUFFER_SLOTS = builder.comment("Normal-sized stack slots per face. Occupied slots are never discarded when reducing this value.")
                .defineInRange("bufferSlots", 16, 1, 64);
        IDLE_POLL = builder.comment("Maximum ticks between empty source checks. 1 checks every tick. Try 16 for large passive farms. Active flow stays at full speed.")
                .defineInRange("idlePollTicks", 1, 1, 64);
        POT_POLL = builder.comment("Safety polling interval for a single Botany Pots source above the pipe. Harvest and storage changes wake it immediately. 1 disables sleep.")
                .defineInRange("potIdlePollTicks", 64, 1, 200);
        builder.pop();
        builder.push("crafter");
        CRAFTER_ENABLED = builder.comment("Accelerate ordinary recipes with no crafting remainders. False restores stock timing.")
                .define("enabled", true);
        CRAFT_INTERVAL = builder.comment("Ticks between crafts for supported recipes; stock is 40.")
                .defineInRange("intervalTicks", 1, 1, 40);
        CRAFTS_PER_TICK = builder.comment("Maximum crafts per tick when intervalTicks is 1. Energy is charged per craft.")
                .defineInRange("craftsPerTick", 8, 1, 64);
        builder.pop();
        SPEC = builder.build();
    }

    private HarvesterConfig() {}
}
