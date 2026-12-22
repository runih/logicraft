package net.okkara.logicraft.menu;

import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.RemoteChestItem;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.minecraft.world.inventory.DataSlot;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.network.RenameCardPacket;

import java.util.function.Consumer;

/**
 * The card slots and signal slot of a Logistics Tablet for a menu that is not the vault window (the crafting grid). The cards live
 * here on both sides, and on the server every change is written back to the tablet in the player's hand.
 */
public final class TabletDock implements TabletDockView {

    private final Player player;
    private final InteractionHand hand;
    private final KeyContainer cards = new KeyContainer(RemoteChestItem.SLOTS);
    private int activeKey;
    private int signalMask;
    private int firstSlot = -1;

    public TabletDock(Player player, InteractionHand hand) {
        this.player = player;
        this.hand = hand;
        ItemStack tablet = player.getItemInHand(hand);
        if (!player.level().isClientSide && tablet.getItem() instanceof RemoteChestItem) {
            NonNullList<ItemStack> stored = RemoteChestItem.slots(tablet);
            for (int i = 0; i < cards.items.size(); i++) {
                cards.items.set(i, stored.get(i));
            }
            activeKey = RemoteChestItem.active(tablet);
            signalMask = RemoteChestItem.signalMask(tablet);
        }
    }

    public InteractionHand hand() {
        return hand;
    }

    /** Adds the dock's slots to a menu; {@code firstSlotIndex} is where the first of them will sit in the menu's list. */
    public void addSlots(Consumer<Slot> adder, int firstSlotIndex, int xShift) {
        firstSlot = firstSlotIndex;
        for (int i = 0; i < cards.getContainerSize(); i++) {
            adder.accept(i < RemoteChestItem.KEYS
                    ? new KeySlot(cards, i, RemoteVaultMenu.KEY_X + xShift, RemoteVaultMenu.KEY_Y + i * RemoteVaultMenu.KEY_PITCH)
                    : new SignalKeySlot(cards, i, RemoteVaultMenu.KEY_X + xShift,
                    RemoteVaultMenu.SIGNAL_Y + (i - RemoteChestItem.KEYS) * RemoteVaultMenu.SIGNAL_PITCH));
        }
    }

    /** The values the client can't work out itself, kept in step by the menu's data slots. */
    public void addDataSlots(Consumer<DataSlot> adder) {
        adder.accept(new DataSlot() {
            @Override
            public int get() {
                return activeKey;
            }

            @Override
            public void set(int value) {
                activeKey = value;
            }
        });
        adder.accept(new DataSlot() {
            @Override
            public int get() {
                return signalMask;
            }

            @Override
            public void set(int value) {
                signalMask = value;
            }
        });
    }

    public boolean isDockSlot(int index) {
        return firstSlot >= 0 && index >= firstSlot && index < firstSlot + cards.getContainerSize();
    }

    public int firstSlot() {
        return firstSlot;
    }

    public int slotCount() {
        return RemoteChestItem.SLOTS;
    }

    /** Handles the dock's menu buttons; returns whether the card that is now active should make the caller switch windows. */
    public boolean clickButton(int id) {
        if (id >= RemoteVaultMenu.SIGNAL_BUTTON && id < RemoteVaultMenu.SIGNAL_BUTTON + RemoteChestItem.SIGNAL_KEYS) {
            ItemStack tablet = player.getItemInHand(hand);
            if (!player.level().isClientSide && tablet.getItem() instanceof RemoteChestItem) {
                signalMask = RemoteChestItem.toggleSignal(tablet, id - RemoteVaultMenu.SIGNAL_BUTTON, player.getServer());
            }
            return false;
        }
        int index = id - RemoteVaultMenu.SELECT_BUTTON_BASE;
        if (id >= RemoteVaultMenu.SELECT_BUTTON_BASE && index < RemoteChestItem.KEYS && RemoteLink.get(cards.getItem(index)) != null) {
            activeKey = index;
            ItemStack tablet = player.getItemInHand(hand);
            if (tablet.getItem() instanceof RemoteChestItem) {
                RemoteChestItem.setActive(tablet, index);
            }
            return true;
        }
        return false;
    }

    public boolean isDockButton(int id) {
        return id == RemoteVaultMenu.SIGNAL_BUTTON || id >= RemoteVaultMenu.SELECT_BUTTON_BASE && id < RemoteVaultMenu.REGENERATE_BUTTON;
    }

    public boolean stillHolding(Player who) {
        return who.getItemInHand(hand).getItem() instanceof RemoteChestItem;
    }

    @Override
    public int cardCount() {
        return RemoteChestItem.KEYS;
    }

    @Override
    public ItemStack card(int index) {
        return cards.getItem(index);
    }

    @Override
    public int activeCard() {
        return activeKey;
    }

    @Override
    public int signalCount() {
        return RemoteChestItem.SIGNAL_KEYS;
    }

    @Override
    public ItemStack signalKey(int index) {
        return cards.getItem(RemoteChestItem.SIGNAL_FIRST + index);
    }

    @Override
    public boolean signalOn(int index) {
        return (signalMask & 1 << index) != 0;
    }

    @Override
    public boolean online() {
        return true;
    }

    @Override
    public void renameCard(int index, String name) {
        if (index < 0 || index >= RemoteChestItem.SLOTS) {
            return;
        }
        ItemStack card = cards.getItem(index);
        if (card.getItem() instanceof RemoteKeyCardItem || card.getItem() instanceof PairedSignalKeyItem) {
            RenameCardPacket.apply(card, name);
            cards.setChanged();
        }
    }

    private final class KeyContainer implements Container {

        private final NonNullList<ItemStack> items;

        KeyContainer(int size) {
            items = NonNullList.withSize(size, ItemStack.EMPTY);
        }

        private void persist() {
            if (player.level().isClientSide) {
                return;
            }
            ItemStack tablet = player.getItemInHand(hand);
            if (tablet.getItem() instanceof RemoteChestItem) {
                NonNullList<ItemStack> before = RemoteChestItem.slots(tablet);
                RemoteChestItem.setKeys(tablet, items);
                signalMask = RemoteChestItem.syncSignals(tablet, before, player.getServer());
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

    private static final class SignalKeySlot extends Slot {

        SignalKeySlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof PairedSignalKeyItem && SignalLink.get(stack) != null;
        }
    }

    private static final class KeySlot extends Slot {

        KeySlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return stack.getItem() instanceof RemoteKeyCardItem;
        }
    }
}
