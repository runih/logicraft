package net.okkara.logicraft.item.module;

import net.minecraft.core.HolderLookup;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The settings of a Redstone module, kept in its stack like the other {@link ModuleConfig}s: up to four input
 * Signal Keys (the channels to listen to) each with a threshold and a NOT flag, the AND / OR / XOR gate over them,
 * an optional NOT on the result, the level sent while the result is true, and the output channel. The output
 * channel is the module's own UUID; a blank Signal Key put in the output slot is stamped with it, which is what
 * Output Redstone Links then follow.
 */
public final class RedstoneModuleConfig {

    public static final int INPUTS = 4;
    /** The output key lives in the slot after the inputs. */
    public static final int OUTPUT_SLOT = INPUTS;
    /** The simple tab's key: whatever level it carries is handed on, unchanged, to the chosen sides of the pipe. */
    public static final int PASS_SLOT = INPUTS + 1;
    public static final int KEY_SLOTS = INPUTS + 2;
    public static final int SIDES = 6;

    public static final int GATE_AND = 0;
    public static final int GATE_OR = 1;
    public static final int GATE_XOR = 2;

    public static final String KEYS = "Keys";
    public static final String GATE = "Gate";
    public static final String OUTPUT_LEVEL = "OutLevel";
    public static final String INVERT_OUTPUT = "InvertOut";
    public static final String CHANNEL = "Channel";
    private static final String PASS_SIDES = "PassSides";
    private static final String THRESHOLD = "Threshold";
    private static final String INVERT = "Invert";

    /** Everything the pipe needs each tick, read once per change; {@code color} is that of the key in the output slot. */
    public record Snapshot(UUID[] inputs, int[] thresholds, boolean[] inverted, int gate, boolean invertOutput, int outputLevel,
                           @Nullable UUID output, int color, @Nullable UUID passInput, int passSides) {
    }

    public static Snapshot read(ItemStack module, HolderLookup.Provider registries) {
        UUID[] inputs = new UUID[INPUTS];
        int[] thresholds = new int[INPUTS];
        boolean[] inverted = new boolean[INPUTS];
        var keys = ModuleConfig.read(module, KEYS, KEY_SLOTS, registries);
        for (int i = 0; i < INPUTS; i++) {
            inputs[i] = SignalLink.get(keys.get(i));
            thresholds[i] = threshold(module, i);
            inverted[i] = isInverted(module, i);
        }
        return new Snapshot(inputs, thresholds, inverted, gate(module), ModuleConfig.flag(module, INVERT_OUTPUT), outputLevel(module),
                ModuleConfig.getUuid(module, CHANNEL), SignalKeyItem.colorOf(keys.get(OUTPUT_SLOT)), SignalLink.get(keys.get(PASS_SLOT)), passSides(module));
    }

    /** The module's own output channel, created on first use. */
    public static UUID channel(ItemStack module) {
        UUID channel = ModuleConfig.getUuid(module, CHANNEL);
        if (channel == null) {
            channel = UUID.randomUUID();
            ModuleConfig.setUuid(module, CHANNEL, channel);
        }
        return channel;
    }

    public static int gate(ItemStack module) {
        return Mth.clamp(ModuleConfig.getInt(module, GATE, GATE_AND), GATE_AND, GATE_XOR);
    }

    public static void setGate(ItemStack module, int gate) {
        ModuleConfig.setInt(module, GATE, Mth.clamp(gate, GATE_AND, GATE_XOR));
    }

    public static int outputLevel(ItemStack module) {
        return Mth.clamp(ModuleConfig.getInt(module, OUTPUT_LEVEL, 15), 1, 15);
    }

    public static void setOutputLevel(ItemStack module, int level) {
        ModuleConfig.setInt(module, OUTPUT_LEVEL, Mth.clamp(level, 1, 15));
    }

    /** Bit {@code Direction.get3DDataValue()} is set for every side of the pipe that passes the signal on. */
    public static int passSides(ItemStack module) {
        return ModuleConfig.getInt(module, PASS_SIDES, 0) & ((1 << SIDES) - 1);
    }

    public static void togglePassSide(ItemStack module, int side) {
        ModuleConfig.setInt(module, PASS_SIDES, passSides(module) ^ (1 << side));
    }

    public static int threshold(ItemStack module, int input) {
        return Mth.clamp(ModuleConfig.getInt(module, THRESHOLD + input, 1), 1, 15);
    }

    public static void setThreshold(ItemStack module, int input, int threshold) {
        ModuleConfig.setInt(module, THRESHOLD + input, Mth.clamp(threshold, 1, 15));
    }

    public static boolean isInverted(ItemStack module, int input) {
        return ModuleConfig.flag(module, INVERT + input);
    }

    public static void setInverted(ItemStack module, int input, boolean inverted) {
        ModuleConfig.setFlag(module, INVERT + input, inverted);
    }

    /** Whether an input at {@code level} counts as on: at or above its threshold, or below it when inverted. */
    public static boolean isSatisfied(int level, int threshold, boolean inverted) {
        return (level >= threshold) != inverted;
    }

    /**
     * The gate over the inputs that have a key ({@code keyed}), given which of them are satisfied. With no keyed
     * input the result is always false, even with NOT on the output. XOR means exactly one is satisfied.
     */
    public static boolean evaluate(int gate, boolean invertOutput, boolean[] keyed, boolean[] satisfied) {
        int active = 0;
        int on = 0;
        for (int i = 0; i < keyed.length; i++) {
            if (keyed[i]) {
                active++;
                if (satisfied[i]) {
                    on++;
                }
            }
        }
        if (active == 0) {
            return false;
        }
        boolean result = switch (gate) {
            case GATE_OR -> on > 0;
            case GATE_XOR -> on == 1;
            default -> on == active;
        };
        return result != invertOutput;
    }

    /** The key slots as a live handler: every change is written straight back to {@code module}, and a blank key in the output slot is stamped with the channel (which must already exist, see {@link #channel}). */
    public static ItemStackHandler keys(ItemStack module, HolderLookup.Provider registries, Runnable onChange) {
        ItemStackHandler handler = new ItemStackHandler(KEY_SLOTS) {
            /** Modules saved before the simple tab have one slot fewer; keep the current size instead of the saved one. */
            @Override
            public void deserializeNBT(HolderLookup.Provider provider, net.minecraft.nbt.CompoundTag nbt) {
                ItemStackHandler saved = new ItemStackHandler();
                saved.deserializeNBT(provider, nbt);
                for (int i = 0; i < Math.min(getSlots(), saved.getSlots()); i++) {
                    stacks.set(i, saved.getStackInSlot(i));
                }
            }

            @Override
            public boolean isItemValid(int slot, ItemStack stack) {
                if (!(stack.getItem() instanceof SignalKeyItem)) {
                    return false;
                }
                UUID channel = SignalLink.get(stack);
                UUID own = ModuleConfig.getUuid(module, CHANNEL);
                return slot == OUTPUT_SLOT ? channel == null || channel.equals(own) : channel != null && !channel.equals(own);
            }

            @Override
            protected int getStackLimit(int slot, ItemStack stack) {
                return 1;
            }

            @Override
            protected void onContentsChanged(int slot) {
                ItemStack stack = getStackInSlot(OUTPUT_SLOT);
                UUID own = ModuleConfig.getUuid(module, CHANNEL);
                if (slot == OUTPUT_SLOT && !stack.isEmpty() && own != null) {
                    SignalLink.stamp(stack, own);
                }
                ModuleConfig.setTag(module, KEYS, serializeNBT(registries));
                onChange.run();
            }
        };
        var saved = ModuleConfig.getTag(module, KEYS);
        if (!saved.isEmpty()) {
            handler.deserializeNBT(registries, saved);
        }
        return handler;
    }

    private RedstoneModuleConfig() {
    }
}
