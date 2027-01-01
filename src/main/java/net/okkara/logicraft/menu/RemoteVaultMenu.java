package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.block.storage.RemoteVaultBlock;
import net.okkara.logicraft.blockentity.redstone.RemoteSignals;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.item.LogisticsTabletItem;
import net.okkara.logicraft.item.TabletPower;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.RemoteChestItem;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.network.RenameCardPacket;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The Storage Vault window with a column of Remote Key Card slots beside it, in two flavours:
 * <ul>
 *   <li>{@link Mode#BLOCK}: opened on a Remote Vault. Its single card slot links blank cards to that vault.</li>
 *   <li>{@link Mode#CHEST}: opened from a Remote Chest. The slots are the chest's cards; the active one decides which vault the
 *   window shows, wherever it is. While it is out of reach (unloaded, or the card is blank) the window is offline but the cards can still be handled.</li>
 * </ul>
 */
public class RemoteVaultMenu extends StorageVaultMenu implements TabletDockView, TabletPoweredMenu {

    public enum Mode { BLOCK, CHEST }

    /** Menu button ids from here up pick a card in a Remote Chest (the card is the offset). */
    public static final int SELECT_BUTTON_BASE = 2000;
    public static final int KEY_X = 202;
    public static final int KEY_Y = 22;
    public static final int KEY_PITCH = 26;
    /** The Paired Signal Key slots under the cards, and the menu buttons (base + signal index) that toggle the signal each sends. */
    public static final int SIGNAL_BUTTON = 3000;
    /** Menu button that swaps the key of the block the window is opened on, so every card linked so far stops working. */
    public static final int REGENERATE_BUTTON = 4000;

    private static final int RESOLVE_INTERVAL = 20;
    /** After a signal is switched on, whatever it powers (a Chunk Rod, say) may need a moment: look for the link this often, for this long. */
    private static final int BOOST_INTERVAL = 5;
    private static final int BOOST_TICKS = 300;
    private static final int VIEW_INTERVAL = 10;

    private final Mode mode;
    private final InteractionHand hand;
    private final Player player;
    private final BlockPos pos;
    private final KeyContainer cards;
    private final int firstKeySlot;
    private int activeKey;
    private int signalMask;
    private boolean clientOnline;
    /** Client side: what the server says about the block's link, which the client has no way to look up itself. */
    private boolean clientManage;
    private int clientKeyId;
    private final String ownerName;
    private int ticks;
    private int reconnectBoost;

    /** Client side. */
    public RemoteVaultMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, Mode.values()[extraData.readByte()],
                extraData.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, null, extraData.readBlockPos(), extraData.readUtf());
    }

    /** Server side, on a Remote Vault block. */
    public RemoteVaultMenu(int containerId, Inventory playerInventory, RemoteVaultBlockEntity vault) {
        this(containerId, playerInventory, Mode.BLOCK, InteractionHand.MAIN_HAND, vault, vault.getBlockPos(), vault.linkAccess().ownerName());
    }

    private RemoteVaultMenu(int containerId, Inventory playerInventory, Mode mode, InteractionHand hand,
                            @Nullable RemoteVaultBlockEntity vault, BlockPos pos, String ownerName) {
        super(ModMenus.REMOTE_VAULT.get(), containerId, playerInventory, vault, pos);
        this.ownerName = ownerName;
        this.mode = mode;
        this.hand = hand;
        this.player = playerInventory.player;
        this.pos = pos;
        this.cards = new KeyContainer(mode == Mode.BLOCK ? 1 : RemoteChestItem.SLOTS);
        if (!player.level().isClientSide) {
            if (mode == Mode.BLOCK && vault != null) {
                cards.items.set(0, vault.stampKey());
            } else if (mode == Mode.CHEST && player.getItemInHand(hand).getItem() instanceof RemoteChestItem) {
                ItemStack chest = player.getItemInHand(hand);
                NonNullList<ItemStack> stored = RemoteChestItem.slots(chest);
                for (int i = 0; i < cards.items.size(); i++) {
                    cards.items.set(i, stored.get(i));
                }
                activeKey = RemoteChestItem.active(chest);
                signalMask = RemoteChestItem.signalMask(chest);
            }
        }
        this.firstKeySlot = slots.size();
        for (int i = 0; i < cards.getContainerSize(); i++) {
            addSlot(new KeySlot(cards, i, KEY_X, KEY_Y + i * KEY_PITCH));
        }
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return activeKey;
            }

            @Override
            public void set(int value) {
                activeKey = value;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return signalMask;
            }

            @Override
            public void set(int value) {
                signalMask = value;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return vault() != null ? 1 : 0;
            }

            @Override
            public void set(int value) {
                clientOnline = value != 0;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return mode == Mode.BLOCK && remoteVault() != null && remoteVault().linkAccess().canManage(player) ? 1 : 0;
            }

            @Override
            public void set(int value) {
                clientManage = value != 0;
            }
        });
        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return mode == Mode.BLOCK && remoteVault() != null ? remoteVault().linkAccess().shortId() : 0;
            }

            @Override
            public void set(int value) {
                clientKeyId = value & 0xFFFF;
            }
        });
    }

    public static void writeBlockData(RegistryFriendlyByteBuf buf, BlockPos pos, String ownerName) {
        buf.writeByte(Mode.BLOCK.ordinal());
        buf.writeBoolean(true);
        buf.writeBlockPos(pos);
        buf.writeUtf(ownerName);
    }

    /** Opens the window for the Remote Chest in {@code hand}, on its active card's vault, or the first card that reaches one. */
    public static void openFromChest(ServerPlayer player, InteractionHand hand) {
        ItemStack chest = player.getItemInHand(hand);
        if (!(chest.getItem() instanceof RemoteChestItem)) {
            return;
        }
        NonNullList<ItemStack> cards = RemoteChestItem.keys(chest);
        boolean powered = hasChestPower(chest);
        RemoteVaultBlockEntity vault = powered ? RemoteLink.resolve(player, cards.get(RemoteChestItem.active(chest))) : null;
        for (int i = 0; powered && vault == null && i < cards.size(); i++) {
            vault = RemoteLink.resolve(player, cards.get(i));
            if (vault != null) {
                RemoteChestItem.setActive(chest, i);
            }
        }
        RemoteVaultBlockEntity bound = vault;
        player.openMenu(new SimpleMenuProvider(
                        (id, inventory, who) -> new RemoteVaultMenu(id, inventory, Mode.CHEST, hand, bound, player.blockPosition(), ""),
                        Component.translatable("block.logicraft.remote_vault")),
                buf -> {
                    buf.writeByte(Mode.CHEST.ordinal());
                    buf.writeBoolean(hand == InteractionHand.MAIN_HAND);
                    buf.writeBlockPos(player.blockPosition());
                    buf.writeUtf("");
                });
        if (bound != null) {
            bound.pushView(player);
        }
    }

    /** A Logistics Tablet with no charge reaches nothing, so its window stays offline, though the cards can still be handled. */
    private static boolean hasChestPower(ItemStack chest) {
        return !(chest.getItem() instanceof LogisticsTabletItem) || TabletPower.hasPower(chest);
    }

    private boolean chestPowered() {
        return mode != Mode.CHEST || hasChestPower(player.getItemInHand(hand));
    }

    public Mode mode() {
        return mode;
    }

    /** How many Remote Key Card slots there are (the chest's Paired Signal Key slot is not one). */
    @Override
    public int cardCount() {
        return mode == Mode.BLOCK ? 1 : RemoteChestItem.KEYS;
    }

    @Override
    public int signalCount() {
        return mode == Mode.CHEST ? RemoteChestItem.SIGNAL_KEYS : 0;
    }

    /** The Paired Signal Key in a signal slot of a Logistics Tablet, or empty. */
    @Override
    public ItemStack signalKey(int index) {
        return mode == Mode.CHEST ? RemoteKeyCardItem.signalKey(cards.getItem(index)) : ItemStack.EMPTY;
    }

    @Override
    public boolean signalOn(int index) {
        return (signalMask & 1 << index) != 0;
    }

    /** Names the card in a slot (blank clears it). Only the block's owner may rename a card sitting in a vault. */
    @Override
    public void renameCard(int index, String name) {
        if (index < 0 || index >= cards.getContainerSize() || (mode == Mode.BLOCK && !canManage())) {
            return;
        }
        ItemStack card = cards.getItem(index);
        if (card.getItem() instanceof RemoteKeyCardItem) {
            RenameCardPacket.apply(card, name);
            cards.setChanged();
        }
    }

    @Override
    public ItemStack card(int index) {
        return cards.getItem(index);
    }

    @Override
    public int activeCard() {
        return activeKey;
    }

    /** Block mode: who owns the block, and whether this player may stamp cards and regenerate the key. */
    public String ownerName() {
        return ownerName;
    }

    public boolean canManage() {
        return mode == Mode.BLOCK && (player.level().isClientSide ? clientManage : remoteVault() != null && remoteVault().linkAccess().canManage(player));
    }

    /** A few hex digits that change whenever the key does. */
    public int keyId() {
        return clientKeyId;
    }

    @Override
    protected boolean cardSlotAvailable() {
        return mode == Mode.BLOCK;
    }

    @Override
    public boolean online() {
        return vault() != null || clientOnline;
    }

    @Nullable
    private RemoteVaultBlockEntity remoteVault() {
        return vault() instanceof RemoteVaultBlockEntity remote ? remote : null;
    }

    @Override
    public boolean clickMenuButton(Player clicker, int id) {
        if (id >= SIGNAL_BUTTON && id < SIGNAL_BUTTON + RemoteChestItem.SIGNAL_KEYS) {
            toggleSignal(id - SIGNAL_BUTTON);
            return true;
        }
        if (id == REGENERATE_BUTTON) {
            RemoteVaultBlockEntity vault = remoteVault();
            if (mode == Mode.BLOCK && !player.level().isClientSide && vault != null && vault.linkAccess().canManage(player)) {
                vault.linkAccess().claim(player);
                vault.regenerateKey();
                cards.items.set(0, vault.stampKey());
            }
            return true;
        }
        if (id < SELECT_BUTTON_BASE) {
            return super.clickMenuButton(clicker, id);
        }
        int index = id - SELECT_BUTTON_BASE;
        if (mode == Mode.CHEST && index >= 0 && index < cardCount() && RemoteLink.get(cards.getItem(index)) != null) {
            activeKey = index;
            ItemStack chest = player.getItemInHand(hand);
            if (chest.getItem() instanceof RemoteChestItem) {
                RemoteChestItem.setActive(chest, index);
            }
            if (player instanceof ServerPlayer serverPlayer && chestPowered() && RemoteLink.resolveGrid(serverPlayer, cards.getItem(index)) != null) {
                LogisticsTabletItem.open(serverPlayer, hand);
            } else {
                refreshVault();
            }
        }
        return true;
    }

    /** Server side: flips one signal key's signal, and tells the paired Output Links at once instead of on the tablet's next refresh. */
    private void toggleSignal(int signal) {
        ItemStack chest = player.getItemInHand(hand);
        if (mode != Mode.CHEST || player.level().isClientSide || !(chest.getItem() instanceof RemoteChestItem)) {
            return;
        }
        signalMask = RemoteChestItem.toggleSignal(chest, signal, player.getServer());
        if ((signalMask & 1 << signal) != 0) {
            reconnectBoost = BOOST_TICKS;
            ticks = 0;
            reconnect();
        }
    }

    /** Server side: tries the active card again; a grid that has become reachable replaces this window with the grid window. Returns whether it did. */
    private boolean reconnect() {
        if (player instanceof ServerPlayer serverPlayer && chestPowered() && RemoteLink.resolveGrid(serverPlayer, cards.getItem(activeKey)) != null) {
            LogisticsTabletItem.open(serverPlayer, hand);
            return true;
        }
        refreshVault();
        return false;
    }

    /** Server side: follows the active card to its vault, which may have just become reachable or gone out of reach. */
    private void refreshVault() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        RemoteVaultBlockEntity found = chestPowered() ? RemoteLink.resolve(serverPlayer, cards.getItem(activeKey)) : null;
        RemoteVaultBlockEntity current = remoteVault();
        if (found == current) {
            return;
        }
        if (current != null) {
            current.clearView();
        }
        bindVault(found);
        if (found != null) {
            found.pushView(serverPlayer);
        }
    }

    @Override
    public void broadcastChanges() {
        if (mode == Mode.CHEST && player instanceof ServerPlayer serverPlayer) {
            ticks++;
            if (reconnectBoost > 0) {
                reconnectBoost--;
            }
            if (ticks % (reconnectBoost > 0 ? BOOST_INTERVAL : RESOLVE_INTERVAL) == 0 && reconnect()) {
                return;
            }
            RemoteVaultBlockEntity vault = remoteVault();
            if (vault != null && ticks % VIEW_INTERVAL == 0) {
                vault.pushView(serverPlayer);
            }
        }
        super.broadcastChanges();
    }

    /** A tablet stored in a vault it reaches through would be unreachable, so none may go in. */
    /** A Key Card linked to another Remote Vault of the player's makes this one a mirror of it; the server checks the link. */
    @Override
    protected boolean acceptsCard(ItemStack stack) {
        if (super.acceptsCard(stack)) {
            return true;
        }
        if (mode != Mode.BLOCK || !(stack.getItem() instanceof RemoteKeyCardItem) || RemoteLink.get(stack) == null) {
            return false;
        }
        if (player.level().isClientSide) {
            return true;
        }
        RemoteVaultBlockEntity target = RemoteLink.resolve((ServerPlayer) player, stack);
        return target != null && target != remoteVault() && !target.isMirror() && target.linkAccess().canManage(player);
    }

    @Override
    protected boolean acceptsItem(ItemStack stack) {
        return !(stack.getItem() instanceof LogisticsTabletItem);
    }

    @Nullable
    @Override
    public net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> remoteDimension() {
        RemoteVaultBlockEntity vault = remoteVault();
        return mode == Mode.CHEST && vault != null && vault.getLevel() != null ? vault.getLevel().dimension() : null;
    }

    @Override
    public boolean drawsTabletPower() {
        return mode == Mode.CHEST && player.getItemInHand(hand).getItem() instanceof LogisticsTabletItem;
    }

    @Override
    public void removed(Player closing) {
        super.removed(closing);
        RemoteVaultBlockEntity vault = remoteVault();
        if (mode == Mode.CHEST && vault != null) {
            vault.clearView();
        }
    }

    @Override
    public boolean stillValid(Player who) {
        if (mode == Mode.CHEST) {
            return who.getItemInHand(hand).getItem() instanceof RemoteChestItem;
        }
        return who.level().getBlockState(pos).getBlock() instanceof RemoteVaultBlock && who.distanceToSqr(pos.getCenter()) <= 64;
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        if (index >= firstKeySlot && slot.hasItem() && !slot.mayPickup(who)) {
            return ItemStack.EMPTY;
        }
        if (slot.hasItem() && (index >= firstKeySlot || isKeyItem(slot.getItem()) && index >= PLAYER_START)) {
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();
            boolean moved = index >= firstKeySlot
                    ? moveItemStackTo(stack, PLAYER_START, firstKeySlot, true)
                    : moveItemStackTo(stack, firstKeySlot, slots.size(), false);
            if (moved) {
                if (stack.isEmpty()) {
                    slot.setByPlayer(ItemStack.EMPTY);
                } else {
                    slot.setChanged();
                }
                return original;
            }
            if (index >= firstKeySlot) {
                return ItemStack.EMPTY;
            }
        }
        return super.quickMoveStack(who, index);
    }

    private NonNullList<ItemStack> items() {
        return cards.items;
    }

    private static boolean isKeyItem(ItemStack stack) {
        return stack.getItem() instanceof RemoteKeyCardItem || stack.getItem() instanceof PairedSignalKeyItem;
    }

    /** The cards: kept here on both sides, and on the server also written back to the vault (block) or the Remote Chest (chest) on every change. */
    private final class KeyContainer implements Container {

        private final NonNullList<ItemStack> items;

        KeyContainer(int size) {
            items = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        private void persist() {
            if (player.level().isClientSide) {
                return;
            }
            if (mode == Mode.BLOCK) {
                if (remoteVault() != null) {
                    if (!items.get(0).isEmpty()) {
                        remoteVault().linkAccess().claim(player);
                    }
                    remoteVault().setStampKey(items.get(0));
                }
            } else {
                ItemStack chest = player.getItemInHand(hand);
                if (chest.getItem() instanceof RemoteChestItem) {
                    NonNullList<ItemStack> before = RemoteChestItem.slots(chest);
                    RemoteChestItem.setKeys(chest, items);
                    signalMask = RemoteChestItem.syncSignals(chest, before, player.getServer());
                }
            }
        }

        @Override
        public int getContainerSize() {
            return items.size();
        }

        @Override
        public boolean isEmpty() {
            return items.stream().allMatch(ItemStack::isEmpty);
        }

        @Override
        public ItemStack getItem(int index) {
            return items.get(index);
        }

        @Override
        public ItemStack removeItem(int index, int amount) {
            ItemStack taken = ContainerHelper.removeItem(items, index, amount);
            persist();
            return taken;
        }

        @Override
        public ItemStack removeItemNoUpdate(int index) {
            ItemStack old = ContainerHelper.takeItem(items, index);
            persist();
            return old;
        }

        @Override
        public void setItem(int index, ItemStack stack) {
            items.set(index, stack);
            persist();
        }

        @Override
        public void setChanged() {
            persist();
        }

        @Override
        public boolean stillValid(Player who) {
            return true;
        }

        @Override
        public void clearContent() {
            items.clear();
            persist();
        }
    }

    /** Takes Remote Key Cards only; on a vault just blank ones or its own, since it links what goes in. */
    private final class KeySlot extends Slot {

        KeySlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!(stack.getItem() instanceof RemoteKeyCardItem)) {
                return false;
            }
            if (mode == Mode.CHEST) {
                return true;
            }
            RemoteVaultBlockEntity vault = remoteVault();
            RemoteLink.Link link = RemoteLink.get(stack);
            return canManage() && (vault == null || link == null || link.id().equals(vault.linkAccess().id()));
        }

        @Override
        public boolean mayPickup(Player who) {
            return mode == Mode.CHEST || canManage();
        }
    }
}
