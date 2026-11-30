package net.okkara.logicraft.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Per-player interface settings; never read on a dedicated server. */
public final class LogiCraftClientConfig {

    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue AUTO_TERMINAL_HEIGHT;
    private static final ModConfigSpec.BooleanValue SHIFT_CRAFT_TO_BUFFER;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        AUTO_TERMINAL_HEIGHT = builder
                .comment(
                        "Let the Withdraw pipe and Improved Crafting Grid windows grow to fill the game window's",
                        "height (more grid rows). When false they stay at their smallest size. Also toggled by",
                        "the button in the window's title row.")
                .define("autoTerminalHeight", true);
        SHIFT_CRAFT_TO_BUFFER = builder
                .comment(
                        "Where shift-clicking the Improved Crafting Grid's result sends the crafted items:",
                        "true = its buffer, false = your inventory. Also toggled by the button under the result.")
                .define("shiftCraftToBuffer", false);
        SPEC = builder.build();
    }

    public static boolean autoTerminalHeight() {
        return AUTO_TERMINAL_HEIGHT.get();
    }

    public static void setAutoTerminalHeight(boolean value) {
        AUTO_TERMINAL_HEIGHT.set(value);
        AUTO_TERMINAL_HEIGHT.save();
    }

    public static boolean shiftCraftToBuffer() {
        return SHIFT_CRAFT_TO_BUFFER.get();
    }

    public static void setShiftCraftToBuffer(boolean value) {
        SHIFT_CRAFT_TO_BUFFER.set(value);
        SHIFT_CRAFT_TO_BUFFER.save();
    }

    private LogiCraftClientConfig() {
    }
}
