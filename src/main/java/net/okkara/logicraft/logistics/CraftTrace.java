package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.config.LogiCraftConfig;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Tracing for the auto-crafting pipeline, switched by {@code debug.traceAutocrafting} in
 * {@code logicraft-common.toml}. Every line carries the {@value #TAG} marker, so a test session is
 * followed with {@code grep AutoCraft logs/latest.log}.
 *
 * <p>Besides plain events it keeps a per-crafter-pipe ledger of how many ingredients were ordered
 * from the network and how many were sent back, which {@link #ledger} prints next to what the
 * crafter itself consumed — the two sides of "did this order use more than it should have".
 */
public final class CraftTrace {

    public static final String TAG = "[AutoCraft]";

    private static final int MAX_TRACKED = 1024;

    private static final Map<Object, String> LAST_STATE = new HashMap<>();
    private static final Map<BlockPos, Map<Item, long[]>> LEDGERS = new HashMap<>();

    private static final int ORDERED = 0;
    private static final int RETURNED = 1;

    public static boolean enabled() {
        try {
            return LogiCraftConfig.TRACE_AUTOCRAFTING.get();
        } catch (IllegalStateException notLoaded) {
            return false;
        }
    }

    public static void log(String message, Object... args) {
        if (enabled()) {
            LogiCraftMod.LOGGER.info(TAG + " " + message, args);
        }
    }

    public static void warn(String message, Object... args) {
        if (enabled()) {
            LogiCraftMod.LOGGER.warn(TAG + " WARNING " + message, args);
        }
    }

    /**
     * Logs only when {@code state} differs from what was last logged for {@code key}, so a decision
     * that is re-evaluated every pass shows up once per change instead of once per tick.
     */
    public static void logOnChange(Object key, String state, String message, Object... args) {
        if (!enabled()) {
            return;
        }
        if (LAST_STATE.size() > MAX_TRACKED) {
            LAST_STATE.clear();
        }
        if (!state.equals(LAST_STATE.put(key, state))) {
            LogiCraftMod.LOGGER.info(TAG + " " + message, args);
        }
    }

    /** Forgets the last logged state of {@code key}, so the next {@link #logOnChange} for it always logs. */
    public static void resetState(Object key) {
        LAST_STATE.remove(key);
    }

    public static void recordOrdered(BlockPos crafterPipe, Item item, int count) {
        record(crafterPipe, item, ORDERED, count);
    }

    public static void recordReturned(BlockPos crafterPipe, Item item, int count) {
        record(crafterPipe, item, RETURNED, count);
    }

    private static void record(BlockPos crafterPipe, Item item, int column, int count) {
        if (!enabled() || count <= 0) {
            return;
        }
        if (LEDGERS.size() > MAX_TRACKED) {
            LEDGERS.clear();
        }
        LEDGERS.computeIfAbsent(crafterPipe.immutable(), pos -> new LinkedHashMap<>())
                .computeIfAbsent(item, i -> new long[2])[column] += count;
    }

    /** "item ordered=N returned=M, ..." for everything this crafter pipe has asked the network for so far. */
    public static String ledger(BlockPos crafterPipe) {
        Map<Item, long[]> entries = LEDGERS.get(crafterPipe);
        if (entries == null || entries.isEmpty()) {
            return "(nothing ordered)";
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<Item, long[]> entry : entries.entrySet()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(name(entry.getKey())).append(" ordered=").append(entry.getValue()[ORDERED])
                    .append(" returned=").append(entry.getValue()[RETURNED]);
        }
        return text.toString();
    }

    public static String name(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static String describe(ItemStack stack) {
        return stack.isEmpty() ? "nothing" : stack.getCount() + "x " + name(stack.getItem());
    }

    public static String describe(Map<Item, Integer> items) {
        if (items.isEmpty()) {
            return "nothing";
        }
        StringBuilder text = new StringBuilder();
        for (Map.Entry<Item, Integer> entry : items.entrySet()) {
            if (text.length() > 0) {
                text.append(", ");
            }
            text.append(entry.getValue()).append("x ").append(name(entry.getKey()));
        }
        return text.toString();
    }

    private CraftTrace() {
    }
}
