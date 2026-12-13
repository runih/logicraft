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
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.item.RemoteChestItem;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.registry.ModMenus;

import javax.annotation.Nullable;

/**
 * The Storage Vault window with a column of Remote Key Card slots beside it, in two flavours:
 * <ul>
 *   <li>{@link Mode#BLOCK}: opened on a Remote Vault. Its single card slot links blank cards to that vault.</li>
 *   <li>{@link Mode#CHEST}: opened from a Remote Chest. The slots are the chest's cards; the active one decides which vault the
 *   window shows, wherever it is. While it is out of reach (unloaded, or the card is blank) the window is offline but the cards can still be handled.</li>
 * </ul>
 */
public class RemoteVaultMenu extends StorageVaultMenu {

    public enum Mode { BLOCK, CHEST }

    /** Menu button ids from here up pick a card in a Remote Chest (the card is the offset). */
    public static final int SELECT_BUTTON_BASE = 2000;
    public static final int KEY_X = 202;
    public static final int KEY_Y = 22;
    public static final int KEY_PITCH = 26;

    private static final int RESOLVE_INTERVAL = 20;
    private static final int VIEW_INTERVAL = 10;

    private final Mode mode;
    private final InteractionHand hand;
    private final Player player;
    private final BlockPos pos;
    private final KeyContainer cards;
    private final int firstKeySlot;
    private int activeKey;
    private boolean clientOnline;
    private int ticks;

    /** Client side. */
    public RemoteVaultMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, Mode.values()[extraData.readByte()],
                extraData.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, null, extraData.readBlockPos());
    }

    /** Server side, on a Remote Vault block. */
    public RemoteVaultMenu(int containerId, Inventory playerInventory, RemoteVaultBlockEntity vault) {
        this(containerId, playerInventory, Mode.BLOCK, InteractionHand.MAIN_HAND, vault, vault.getBlockPos());
    }

    private RemoteVaultMenu(int containerId, Inventory playerInventory, Mode mode, InteractionHand hand,
                            @Nullable RemoteVaultBlockEntity vault, BlockPos pos) {
        super(ModMenus.REMOTE_VAULT.get(), containerId, playerInventory, vault, pos);
        this.mode = mode;
        this.hand = hand;
        this.player = playerInventory.player;
        this.pos = pos;
        this.cards = new KeyContainer(mode == Mode.BLOCK ? 1 : RemoteChestItem.KEYS);
        if (!player.level().isClientSide) {
            if (mode == Mode.BLOCK && vault != null) {
                cards.items.set(0, vault.stampKey());
            } else if (mode == Mode.CHEST && player.getItemInHand(hand).getItem() instanceof RemoteChestItem) {
                ItemStack chest = player.getItemInHand(hand);
                for (int i = 0; i < cards.items.size(); i++) {
                    cards.items.set(i, RemoteChestItem.keys(chest).get(i));
                }
                activeKey = RemoteChestItem.active(chest);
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
                return vault() != null ? 1 : 0;
            }

            @Override
            public void set(int value) {
                clientOnline = value != 0;
            }
        });
    }

    public static void writeBlockData(RegistryFriendlyByteBuf buf, BlockPos pos) {
        buf.writeByte(Mode.BLOCK.ordinal());
        buf.writeBoolean(true);
        buf.writeBlockPos(pos);
    }

    /** Opens the window for the Remote Chest in {@code hand}, on its active card's vault, or the first card that reaches one. */
    public static void openFromChest(ServerPlayer player, InteractionHand hand) {
        ItemStack chest = player.getItemInHand(hand);
        if (!(chest.getItem() instanceof RemoteChestItem)) {
            return;
        }
        NonNullList<ItemStack> cards = RemoteChestItem.keys(chest);
        RemoteVaultBlockEntity vault = RemoteLink.resolve(player.server, cards.get(RemoteChestItem.active(chest)));
        for (int i = 0; vault == null && i < cards.size(); i++) {
            vault = RemoteLink.resolve(player.server, cards.get(i));
            if (vault != null) {
                RemoteChestItem.setActive(chest, i);
            }
        }
        RemoteVaultBlockEntity bound = vault;
        player.openMenu(new SimpleMenuProvider(
                        (id, inventory, who) -> new RemoteVaultMenu(id, inventory, Mode.CHEST, hand, bound, player.blockPosition()),
                        Component.translatable("block.logicraft.remote_vault")),
                buf -> {
                    buf.writeByte(Mode.CHEST.ordinal());
                    buf.writeBoolean(hand == InteractionHand.MAIN_HAND);
                    buf.writeBlockPos(player.blockPosition());
                });
        if (bound != null) {
            bound.pushView(player);
        }
    }

    public Mode mode() {
        return mode;
    }

    public int cardCount() {
        return cards.getContainerSize();
    }

    public ItemStack card(int index) {
        return cards.getItem(index);
    }

    public int activeCard() {
        return activeKey;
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
        if (id < SELECT_BUTTON_BASE) {
            return super.clickMenuButton(clicker, id);
        }
        int index = id - SELECT_BUTTON_BASE;
        if (mode == Mode.CHEST && index >= 0 && index < cards.getContainerSize() && RemoteLink.get(cards.getItem(index)) != null) {
            activeKey = index;
            ItemStack chest = player.getItemInHand(hand);
            if (chest.getItem() instanceof RemoteChestItem) {
                RemoteChestItem.setActive(chest, index);
            }
            refreshVault();
        }
        return true;
    }

    /** Server side: follows the active card to its vault, which may have just become reachable or gone out of reach. */
    private void refreshVault() {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        RemoteVaultBlockEntity found = RemoteLink.resolve(serverPlayer.server, cards.getItem(activeKey));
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
            if (ticks % RESOLVE_INTERVAL == 0) {
                refreshVault();
            }
            RemoteVaultBlockEntity vault = remoteVault();
            if (vault != null && ticks % VIEW_INTERVAL == 0) {
                vault.pushView(serverPlayer);
            }
        }
        super.broadcastChanges();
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
        if (slot.hasItem() && (index >= firstKeySlot || slot.getItem().getItem() instanceof RemoteKeyCardItem && index >= PLAYER_START)) {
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
                    remoteVault().setStampKey(items.get(0));
                }
            } else {
                ItemStack chest = player.getItemInHand(hand);
                if (chest.getItem() instanceof RemoteChestItem) {
                    RemoteChestItem.setKeys(chest, items);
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
            RemoteVaultBlockEntity vault = remoteVault();
            RemoteLink.Link link = RemoteLink.get(stack);
            return mode == Mode.CHEST || vault == null || link == null || link.id().equals(vault.vaultId());
        }
    }
}
