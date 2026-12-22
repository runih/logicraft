package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.blockentity.redstone.RemoteSignals;
import net.okkara.logicraft.menu.RemoteVaultMenu;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * A portable window onto Remote Vaults. It holds up to {@link #KEYS} linked {@link RemoteKeyCardItem}s (kept in the stack as a
 * container) and opens the vault of the active one, wherever it is, even in another dimension, as long as that vault is loaded.
 */
public class RemoteChestItem extends Item {

    public static final int KEYS = 5;
    /** How many Paired Signal Keys fit after the cards, each with its own toggle. */
    public static final int SIGNAL_KEYS = KEYS;
    /** The container slot of the first Paired Signal Key. */
    public static final int SIGNAL_FIRST = 0;
    /** Cards followed by signal keys. */
    public static final int SLOTS = KEYS;
    private static final int SIGNAL_REFRESH_TICKS = 5;
    private static final String ACTIVE = "ActiveCard";
    private static final String SIGNALS_ON = "SignalsOn";

    public RemoteChestItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** The cards followed by the Paired Signal Keys, as kept in the stack's container. */
    public static NonNullList<ItemStack> slots(ItemStack chest) {
        NonNullList<ItemStack> slots = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(slots);
        return slots;
    }

    public static NonNullList<ItemStack> keys(ItemStack chest) {
        NonNullList<ItemStack> keys = NonNullList.withSize(KEYS, ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(keys);
        return keys;
    }

    /** Bit {@code i} is set while the signal of the key stored in the tablet's {@code i}th card is on. */
    public static int signalMask(ItemStack chest) {
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(SIGNALS_ON);
    }

    private static void setSignalMask(ItemStack chest, int mask) {
        CustomData.update(DataComponents.CUSTOM_DATA, chest, tag -> tag.putInt(SIGNALS_ON, mask));
    }

    @Nullable
    private static UUID channelOf(ItemStack card) {
        return SignalLink.get(RemoteKeyCardItem.signalKey(card));
    }

    /** Flips the signal of one signal key (when it holds a stamped key) and sends it; returns the new mask. */
    public static int toggleSignal(ItemStack chest, int signal, MinecraftServer server) {
        NonNullList<ItemStack> slots = slots(chest);
        int mask = signalMask(chest);
        if (signal >= 0 && signal < SIGNAL_KEYS && channelOf(slots.get(SIGNAL_FIRST + signal)) != null) {
            mask ^= 1 << signal;
            setSignalMask(chest, mask);
            post(slots, mask, channelsOf(slots), server);
        }
        return mask;
    }

    /**
     * Call after the tablet's slots changed from {@code before}: a signal whose key was taken out or swapped switches off, and every
     * channel involved is told its new level straight away. Returns the new mask.
     */
    public static int syncSignals(ItemStack chest, List<ItemStack> before, MinecraftServer server) {
        NonNullList<ItemStack> now = slots(chest);
        int mask = signalMask(chest);
        Set<UUID> channels = channelsOf(now);
        for (int i = 0; i < SIGNAL_KEYS; i++) {
            UUID was = channelOf(before.get(SIGNAL_FIRST + i));
            if (was != null) {
                channels.add(was);
            }
            if (!Objects.equals(was, channelOf(now.get(SIGNAL_FIRST + i)))) {
                mask &= ~(1 << i);
            }
        }
        setSignalMask(chest, mask);
        post(now, mask, channels, server);
        return mask;
    }

    private static Set<UUID> channelsOf(List<ItemStack> slots) {
        Set<UUID> channels = new HashSet<>();
        for (int i = 0; i < SIGNAL_KEYS; i++) {
            UUID channel = channelOf(slots.get(SIGNAL_FIRST + i));
            if (channel != null) {
                channels.add(channel);
            }
        }
        return channels;
    }

    /** Each channel gets the strongest level among its keys that are switched on, and 0 when none is. */
    private static void post(List<ItemStack> slots, int mask, Set<UUID> channels, MinecraftServer server) {
        for (UUID channel : channels) {
            int level = 0;
            for (int i = 0; i < SIGNAL_KEYS; i++) {
                ItemStack card = slots.get(SIGNAL_FIRST + i);
                if ((mask & 1 << i) != 0 && channel.equals(channelOf(card))) {
                    level = Math.max(level, PairedSignalKeyItem.level(RemoteKeyCardItem.signalKey(card)));
                }
            }
            RemoteSignals.send(server, channel, level);
        }
    }

    public static void sendSignals(ItemStack chest, MinecraftServer server) {
        NonNullList<ItemStack> slots = slots(chest);
        post(slots, signalMask(chest), channelsOf(slots), server);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && level.getGameTime() % SIGNAL_REFRESH_TICKS == 0) {
            sendSignals(stack, level.getServer());
        }
    }

    public static void setKeys(ItemStack chest, List<ItemStack> keys) {
        chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(keys));
    }

    public static int active(ItemStack chest) {
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Mth.clamp(data.copyTag().getInt(ACTIVE), 0, KEYS - 1);
    }

    public static void setActive(ItemStack chest, int index) {
        int clamped = Mth.clamp(index, 0, KEYS - 1);
        CustomData.update(DataComponents.CUSTOM_DATA, chest, tag -> tag.putInt(ACTIVE, clamped));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            RemoteVaultMenu.openFromChest(serverPlayer, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        long linked = keys(stack).stream().filter(key -> RemoteLink.get(key) != null).count();
        tooltip.add(Component.translatable("item.logicraft.remote_chest.cards", linked, KEYS).withStyle(ChatFormatting.GRAY));
        RemoteLink.Link link = RemoteLink.get(keys(stack).get(active(stack)));
        if (link != null) {
            tooltip.add(Component.translatable("item.logicraft.remote_chest.active", RemoteLink.label(keys(stack).get(active(stack)), link)).withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("item.logicraft.remote_chest.hint").withStyle(ChatFormatting.DARK_GRAY));
        if (signalMask(stack) != 0) {
            tooltip.add(Component.translatable("item.logicraft.remote_chest.signal_on").withStyle(ChatFormatting.RED));
        }
    }
}
