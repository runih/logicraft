package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.redstone.RedstoneLinkBlockEntity;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModMenus;

import java.util.UUID;

/** One key slot, a button that switches between Input and Output, and live readouts of the signal. */
public class RedstoneLinkMenu extends AbstractContainerMenu {

    public static final int TOGGLE_MODE_BUTTON_ID = 0;

    private static final int OUTPUT_MODE = 0;
    private static final int POWER = 1;
    private static final int LINKED = 2;
    private static final int DATA_COUNT = 3;

    public static final int KEY_SLOT_X = 8;
    public static final int KEY_SLOT_Y = 62;

    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final UUID linkId;
    private final RedstoneLinkBlockEntity link;

    public RedstoneLinkMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()), extraData.readUUID(), new SimpleContainerData(DATA_COUNT));
    }

    public RedstoneLinkMenu(int containerId, Inventory playerInventory, RedstoneLinkBlockEntity link) {
        this(containerId, playerInventory, link, link.linkId(), new ContainerData() {
            @Override
            public int get(int index) {
                return switch (index) {
                    case OUTPUT_MODE -> link.isOutputMode() ? 1 : 0;
                    case POWER -> link.power();
                    case LINKED -> link.linkedCount();
                    default -> 0;
                };
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return DATA_COUNT;
            }
        });
    }

    private RedstoneLinkMenu(int containerId, Inventory playerInventory, RedstoneLinkBlockEntity link, UUID linkId, ContainerData data) {
        super(ModMenus.REDSTONE_LINK.get(), containerId);
        this.data = data;
        this.linkId = linkId;
        this.link = link;
        this.access = ContainerLevelAccess.create(link.getLevel(), link.getBlockPos());
        addDataSlots(data);

        addSlot(new SlotItemHandler(link.keySlot(), 0, KEY_SLOT_X + 1, KEY_SLOT_Y + 1));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 104 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 162));
        }
    }

    private static RedstoneLinkBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link) {
            return link;
        }
        throw new IllegalStateException("No RedstoneLinkBlockEntity at " + pos);
    }

    /** This link's own channel; only meaningful as an Input (an Output follows the channel of its key). */
    public UUID linkId() {
        return linkId;
    }

    public boolean isOutput() {
        return data.get(OUTPUT_MODE) != 0;
    }

    public int power() {
        return data.get(POWER);
    }

    public int linked() {
        return data.get(LINKED);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == TOGGLE_MODE_BUTTON_ID) {
            return link.toggleMode();
        }
        return false;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index == 0) {
            if (!moveItemStackTo(stack, 1, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModBlocks.REDSTONE_LINK.get());
    }
}
