package net.okkara.logicraft.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.registry.ModMenus;

/**
 * The settings of the Remote Key Card in a hand: one slot for a Paired Signal Key, and buttons for the strength it sends. A card
 * with a key gets a toggle under its name in the Logistics Tablet. The name is set with a {@code RenameCardPacket}.
 */
public class CardConfigMenu extends AbstractContainerMenu {

    public static final int BUTTON_LEVEL_DOWN = 0;
    public static final int BUTTON_LEVEL_UP = 1;
    public static final int BUTTON_RESET_LINK = 2;
    public static final int KEY_X = 8;
    public static final int KEY_Y = 46;
    public static final int INVENTORY_Y = 98;

    private final Player player;
    private final InteractionHand hand;
    private final SimpleContainer container = new SimpleContainer(1);
    private boolean loading;

    public CardConfigMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
    }

    public CardConfigMenu(int containerId, Inventory playerInventory, InteractionHand hand) {
        super(ModMenus.CARD_CONFIG.get(), containerId);
        this.player = playerInventory.player;
        this.hand = hand;
        loading = true;
        container.setItem(0, RemoteKeyCardItem.signalKey(card()));
        loading = false;
        container.addListener(c -> save());
        addSlot(new Slot(container, 0, KEY_X, KEY_Y) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof PairedSignalKeyItem && SignalLink.get(stack) != null;
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            boolean held = hand == InteractionHand.MAIN_HAND && col == playerInventory.selected;
            addSlot(new Slot(playerInventory, col, 8 + col * 18, INVENTORY_Y + 58) {
                @Override
                public boolean mayPickup(Player player) {
                    return !held && super.mayPickup(player);
                }
            });
        }
    }

    private ItemStack card() {
        return player.getItemInHand(hand);
    }

    private void save() {
        ItemStack card = card();
        if (!loading && !player.level().isClientSide && card.getItem() instanceof RemoteKeyCardItem) {
            RemoteKeyCardItem.setSignalKey(card, container.getItem(0).copy());
        }
    }

    public boolean mainHand() {
        return hand == InteractionHand.MAIN_HAND;
    }

    public ItemStack key() {
        return container.getItem(0);
    }

    @Override
    public boolean clickMenuButton(Player clicker, int id) {
        if (id == BUTTON_RESET_LINK) {
            ItemStack card = card();
            if (RemoteLink.get(card) == null) {
                return false;
            }
            RemoteLink.clear(card);
            return true;
        }
        ItemStack key = container.getItem(0);
        if (key.isEmpty() || id != BUTTON_LEVEL_DOWN && id != BUTTON_LEVEL_UP) {
            return false;
        }
        PairedSignalKeyItem.setLevel(key, PairedSignalKeyItem.level(key) + (id == BUTTON_LEVEL_UP ? 1 : -1));
        container.setChanged();
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!slots.get(0).mayPlace(stack) || slots.get(0).hasItem() || !moveItemStackTo(stack.split(1), 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return card().getItem() instanceof RemoteKeyCardItem;
    }
}
