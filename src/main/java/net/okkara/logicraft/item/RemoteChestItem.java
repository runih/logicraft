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

import java.util.List;
import java.util.UUID;

/**
 * A portable window onto Remote Vaults. It holds up to {@link #KEYS} linked {@link RemoteKeyCardItem}s (kept in the stack as a
 * container) and opens the vault of the active one, wherever it is, even in another dimension, as long as that vault is loaded.
 */
public class RemoteChestItem extends Item {

    public static final int KEYS = 5;
    /** The container slot after the cards that holds the Paired Signal Key. */
    public static final int SIGNAL_SLOT = KEYS;
    /** The level a Remote Chest sends while its signal is on. */
    public static final int SIGNAL_LEVEL = 15;
    private static final int SIGNAL_REFRESH_TICKS = 5;
    private static final String ACTIVE = "ActiveCard";
    private static final String SIGNAL_ON = "SignalOn";

    public RemoteChestItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** The cards followed by the Paired Signal Key, as kept in the stack's container. */
    public static NonNullList<ItemStack> slots(ItemStack chest) {
        NonNullList<ItemStack> slots = NonNullList.withSize(KEYS + 1, ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(slots);
        return slots;
    }

    public static NonNullList<ItemStack> keys(ItemStack chest) {
        NonNullList<ItemStack> keys = NonNullList.withSize(KEYS, ItemStack.EMPTY);
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(keys);
        return keys;
    }

    public static ItemStack signalKey(ItemStack chest) {
        return slots(chest).get(SIGNAL_SLOT);
    }

    public static boolean signalOn(ItemStack chest) {
        CustomData data = chest.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBoolean(SIGNAL_ON);
    }

    public static void setSignalOn(ItemStack chest, boolean on) {
        CustomData.update(DataComponents.CUSTOM_DATA, chest, tag -> tag.putBoolean(SIGNAL_ON, on));
    }

    /** Posts the chest's signal level on its key's channel for the Output Redstone Links holding the paired key. */
    public static void sendSignal(ItemStack chest, MinecraftServer server) {
        ItemStack key = signalKey(chest);
        UUID channel = key.getItem() instanceof PairedSignalKeyItem ? SignalLink.get(key) : null;
        if (channel != null) {
            RemoteSignals.send(server, channel, signalOn(chest) ? SIGNAL_LEVEL : 0);
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && level.getGameTime() % SIGNAL_REFRESH_TICKS == 0) {
            sendSignal(stack, level.getServer());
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
        if (signalOn(stack) && signalKey(stack).getItem() instanceof PairedSignalKeyItem) {
            tooltip.add(Component.translatable("item.logicraft.remote_chest.signal_on").withStyle(ChatFormatting.RED));
        }
    }
}
