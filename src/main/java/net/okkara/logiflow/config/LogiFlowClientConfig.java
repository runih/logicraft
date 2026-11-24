package net.okkara.logiflow.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-player interface settings; never read on a dedicated server. */
public final class LogiFlowClientConfig {

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue AUTO_TERMINAL_HEIGHT;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        AUTO_TERMINAL_HEIGHT = builder
                .comment(
                        "Let the Withdraw pipe and Improved Crafting Grid windows grow to fill the game window's",
                        "height (more grid rows). When false they stay at their smallest size. Also toggled by",
                        "the button in the window's title row.")
                .define("autoTerminalHeight", true);
        SPEC = builder.build();
    }

    public static boolean autoTerminalHeight() {
        return AUTO_TERMINAL_HEIGHT.get();
    }

    public static void setAutoTerminalHeight(boolean value) {
        AUTO_TERMINAL_HEIGHT.set(value);
        AUTO_TERMINAL_HEIGHT.save();
    }

    private LogiFlowClientConfig() {
    }
}
