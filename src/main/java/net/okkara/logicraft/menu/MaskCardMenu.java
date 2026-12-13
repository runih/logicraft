package net.okkara.logicraft.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.MaskCardItem;
import net.okkara.logicraft.registry.ModMenus;

/** Edits the Mask Card in a hand: no slots, just one button per level plus All off / Invert. */
public class MaskCardMenu extends AbstractContainerMenu {

    public static final int BUTTON_ALL_OFF = 16;
    public static final int BUTTON_INVERT = 17;

    private final InteractionHand hand;
    private final ContainerData data;

    public MaskCardMenu(int containerId, Inventory inventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, inventory, extraData.readBoolean() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND);
    }

    public MaskCardMenu(int containerId, Inventory inventory, InteractionHand hand) {
        super(ModMenus.MASK_CARD.get(), containerId);
        this.hand = hand;
        Player player = inventory.player;
        this.data = player.level().isClientSide ? new SimpleContainerData(1) : new ContainerData() {
            @Override
            public int get(int index) {
                return MaskCardItem.mask(player.getItemInHand(hand));
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return 1;
            }
        };
        addDataSlots(data);
    }

    /** The 16 level switches; a data slot travels as 16 bits, so the sign is masked off again here. */
    public int mask() {
        return data.get(0) & MaskCardItem.ALL;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        ItemStack card = player.getItemInHand(hand);
        if (!(card.getItem() instanceof MaskCardItem)) {
            return false;
        }
        int mask = MaskCardItem.mask(card);
        if (id >= 0 && id < MaskCardItem.LEVELS) {
            mask ^= 1 << id;
        } else if (id == BUTTON_ALL_OFF) {
            mask = 0;
        } else if (id == BUTTON_INVERT) {
            mask = ~mask;
        } else {
            return false;
        }
        MaskCardItem.setMask(card, mask);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.getItemInHand(hand).getItem() instanceof MaskCardItem;
    }
}
