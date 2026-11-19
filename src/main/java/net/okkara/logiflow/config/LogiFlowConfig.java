package net.okkara.logiflow.config;

import net.minecraftforge.common.ForgeConfigSpec;

import java.util.List;

/** Every tunable number in LogiFlow's logistics and power model, in one place. */
public final class LogiFlowConfig {

    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue MAX_CONNECTION_PIPE_RUN;
    public static final ForgeConfigSpec.IntValue TRANSFER_COST_RF;
    public static final ForgeConfigSpec.DoubleValue RF_PER_RPM;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> INSET_BLOCKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("pipes");
        MAX_CONNECTION_PIPE_RUN = builder
                .comment(
                        "Maximum number of consecutive plain Connection pipes that power can travel",
                        "through before a Routing pipe is needed to relay it onward.")
                .defineInRange("maxConnectionPipeRun", 8, 1, 128);
        TRANSFER_COST_RF = builder
                .comment("RF drawn from the network for each item transfer operation (a pull, a push, or a withdrawal).")
                .defineInRange("transferCostRF", 20, 0, 1_000_000);
        INSET_BLOCKS = builder
                .comment(
                        "Extra block IDs (e.g. \"modid:block_name\") that should always get the extended,",
                        "gap-bridging pipe connector on top of automatic detection — any block whose face",
                        "isn't a full square (a chest, a hopper, ...) already gets this automatically.",
                        "Use this only for a block whose visual model is smaller than a full block but",
                        "whose collision shape doesn't reflect that.")
                .defineList("insetBlocks", List.of(), o -> o instanceof String);
        builder.pop();

        builder.push("create");
        RF_PER_RPM = builder
                .comment("RF generated per RPM of rotational speed driving a Create Dynamo.")
                .defineInRange("rfPerRpm", 2.0, 0.0, 1000.0);
        builder.pop();

        SPEC = builder.build();
    }

    public static int maxConnectionPipeRun() {
        return MAX_CONNECTION_PIPE_RUN.get();
    }

    public static int transferCostRF() {
        return TRANSFER_COST_RF.get();
    }

    public static double rfPerRpm() {
        return RF_PER_RPM.get();
    }

    public static boolean isConfiguredInsetBlock(String blockId) {
        return INSET_BLOCKS.get().contains(blockId);
    }

    private LogiFlowConfig() {
    }
}
