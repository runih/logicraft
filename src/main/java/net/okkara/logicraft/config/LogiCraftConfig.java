package net.okkara.logicraft.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Every tunable number in LogiCraft's logistics and power model, in one place. */
public final class LogiCraftConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_CONNECTION_PIPE_RUN;
    public static final ModConfigSpec.IntValue TRANSFER_COST_RF;
    public static final ModConfigSpec.DoubleValue RF_PER_RPM;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> INSET_BLOCKS;
    public static final ModConfigSpec.BooleanValue TRACE_AUTOCRAFTING;
    public static final ModConfigSpec.BooleanValue CHECK_FOR_UPDATES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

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
                .comment("RF generated per RPM of rotational speed driving a LogiDynamo.")
                .defineInRange("rfPerRpm", 2.0, 0.0, 1000.0);
        builder.pop();

        builder.push("debug");
        TRACE_AUTOCRAFTING = builder
                .comment(
                        "Log every step of the auto-crafting process (build plans, ingredient orders, crafts,",
                        "what each craft consumed and produced) to the game log, each line tagged [AutoCraft].",
                        "Meant for testing; turn it off once everything behaves.")
                .define("traceAutocrafting", true);
        builder.pop();

        builder.push("updates");
        CHECK_FOR_UPDATES = builder
                .comment(
                        "Check GitHub for a newer LogiCraft release when the server starts. A found update is",
                        "written to the log and shown in chat to operators (and the single-player owner) on login.")
                .define("checkForUpdates", true);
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

    private LogiCraftConfig() {
    }
}
