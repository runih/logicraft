package net.okkara.logicraft.item.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.MaskCardItem;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;

import java.util.UUID;

/**
 * The settings of a Redstone Logic Card module. Each row pairs an input Signal Key with a {@link MaskCardItem}: the row is
 * on while the key's level is one of the levels switched on in the mask (no mask card means "any level above 0").
 * <ul>
 *   <li><b>Combine</b>: the four rows are joined by an AND / OR / XOR gate (optionally NOT) into one output key.</li>
 *   <li><b>Split</b>: the key in row 0 is the only input and every row's mask has its own output key, so one channel is sorted into four.</li>
 * </ul>
 * Everything is stored in the module stack like the other {@link ModuleConfig}s, in a single 13-slot handler.
 */
public final class LogicCardConfig {

    public static final int ROWS = 4;
    public static final int MODE_COMBINE = 0;
    public static final int MODE_SPLIT = 1;

    public static final int KEY_BASE = 0;
    public static final int MASK_BASE = KEY_BASE + ROWS;
    public static final int SPLIT_OUT_BASE = MASK_BASE + ROWS;
    public static final int COMBINE_OUT = SPLIT_OUT_BASE + ROWS;
    public static final int SLOT_COUNT = COMBINE_OUT + 1;
    /** The output channels: one per split row, then the combined one. */
    public static final int OUTPUTS = ROWS + 1;

    /** Without a mask card a row counts every level above 0. */
    public static final int NO_MASK = MaskCardItem.ALL & ~1;

    public static final String SLOTS = "Slots";
    public static final String MODE = "Mode";
    public static final String GATE = "Gate";
    public static final String INVERT_OUTPUT = "InvertOut";
    public static final String OUTPUT_LEVEL = "OutLevel";
    private static final String CHANNEL = "Channel";

    /** What the pipe needs each tick. {@code outputs[j]} is the channel of output key j, or null when that slot holds no key. */
    public record Snapshot(int mode, UUID[] inputs, int[] masks, int gate, boolean invertOutput, int outputLevel,
                           UUID[] outputs, int[] colors) {
    }

    public static Snapshot read(ItemStack module, HolderLookup.Provider registries) {
        var stacks = ModuleConfig.read(module, SLOTS, SLOT_COUNT, registries);
        UUID[] inputs = new UUID[ROWS];
        int[] masks = new int[ROWS];
        UUID[] outputs = new UUID[OUTPUTS];
        int[] colors = new int[OUTPUTS];
        for (int i = 0; i < ROWS; i++) {
            inputs[i] = SignalLink.get(stacks.get(KEY_BASE + i));
            ItemStack card = stacks.get(MASK_BASE + i);
            masks[i] = card.getItem() instanceof MaskCardItem ? MaskCardItem.mask(card) : NO_MASK;
        }
        for (int j = 0; j < OUTPUTS; j++) {
            ItemStack key = stacks.get(outputSlot(j));
            outputs[j] = key.isEmpty() ? null : ModuleConfig.getUuid(module, CHANNEL + j);
            colors[j] = SignalKeyItem.colorOf(key);
        }
        return new Snapshot(mode(module), inputs, masks, gate(module), ModuleConfig.flag(module, INVERT_OUTPUT), outputLevel(module), outputs, colors);
    }

    /** Slot of output {@code j}: the split rows first, the combined output last. */
    public static int outputSlot(int j) {
        return SPLIT_OUT_BASE + j;
    }

    /** Creates every output channel the card does not have yet. */
    public static void ensureChannels(ItemStack module) {
        for (int j = 0; j < OUTPUTS; j++) {
            if (ModuleConfig.getUuid(module, CHANNEL + j) == null) {
                ModuleConfig.setUuid(module, CHANNEL + j, UUID.randomUUID());
            }
        }
    }

    public static int mode(ItemStack module) {
        return Mth.clamp(ModuleConfig.getInt(module, MODE, MODE_COMBINE), MODE_COMBINE, MODE_SPLIT);
    }

    public static void setMode(ItemStack module, int mode) {
        ModuleConfig.setInt(module, MODE, Mth.clamp(mode, MODE_COMBINE, MODE_SPLIT));
    }

    public static int gate(ItemStack module) {
        return Mth.clamp(ModuleConfig.getInt(module, GATE, RedstoneModuleConfig.GATE_AND), RedstoneModuleConfig.GATE_AND, RedstoneModuleConfig.GATE_XOR);
    }

    public static void setGate(ItemStack module, int gate) {
        ModuleConfig.setInt(module, GATE, Mth.clamp(gate, RedstoneModuleConfig.GATE_AND, RedstoneModuleConfig.GATE_XOR));
    }

    public static int outputLevel(ItemStack module) {
        return Mth.clamp(ModuleConfig.getInt(module, OUTPUT_LEVEL, 15), 1, 15);
    }

    public static void setOutputLevel(ItemStack module, int level) {
        ModuleConfig.setInt(module, OUTPUT_LEVEL, Mth.clamp(level, 1, 15));
    }

    /**
     * Which rows are on. Combine: a row is on when its own key's level is in its mask. Split: every row looks at the level
     * of row 0's key. A row whose key is missing is never on.
     */
    public static boolean[] rowsOn(int mode, boolean[] keyed, int[] masks, int[] levels) {
        boolean[] on = new boolean[ROWS];
        for (int i = 0; i < ROWS; i++) {
            int source = mode == MODE_SPLIT ? 0 : i;
            on[i] = keyed[source] && MaskCardItem.accepts(masks[i], levels[source]);
        }
        return on;
    }

    /** The Combine gate over the rows that have a key; see {@link RedstoneModuleConfig#evaluate}. */
    public static boolean combine(int gate, boolean invertOutput, boolean[] keyed, boolean[] rowsOn) {
        return RedstoneModuleConfig.evaluate(gate, invertOutput, keyed, rowsOn);
    }

    /** The key slots and mask card slots as a live handler; a blank key in an output slot is stamped with that output's channel (see {@link #ensureChannels}). */
    public static ItemStackHandler slots(ItemStack module, HolderLookup.Provider registries, Runnable onChange) {
        ItemStackHandler handler = new ItemStackHandler(SLOT_COUNT) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                if (slot >= MASK_BASE && slot < SPLIT_OUT_BASE) {
                    return stack.getItem() instanceof MaskCardItem;
                }
                if (!(stack.getItem() instanceof SignalKeyItem)) {
                    return false;
                }
                UUID channel = SignalLink.get(stack);
                if (slot < MASK_BASE) {
                    return channel != null && !isOwnChannel(module, channel);
                }
                return channel == null || channel.equals(ModuleConfig.getUuid(module, CHANNEL + (slot - SPLIT_OUT_BASE)));
            }

            @Override
            protected int getStackLimit(int slot, ItemStack stack) {
                return 1;
            }

            @Override
            protected void onContentsChanged(int slot) {
                ItemStack stack = getStackInSlot(slot);
                if (slot >= SPLIT_OUT_BASE && !stack.isEmpty()) {
                    UUID own = ModuleConfig.getUuid(module, CHANNEL + (slot - SPLIT_OUT_BASE));
                    if (own != null) {
                        SignalLink.stamp(stack, own);
                    }
                }
                ModuleConfig.setTag(module, SLOTS, serializeNBT(registries));
                onChange.run();
            }
        };
        var saved = ModuleConfig.getTag(module, SLOTS);
        if (!saved.isEmpty()) {
            handler.deserializeNBT(registries, saved);
        }
        return handler;
    }

    private static boolean isOwnChannel(ItemStack module, UUID channel) {
        for (int j = 0; j < OUTPUTS; j++) {
            if (channel.equals(ModuleConfig.getUuid(module, CHANNEL + j))) {
                return true;
            }
        }
        return false;
    }

    private LogicCardConfig() {
    }
}
