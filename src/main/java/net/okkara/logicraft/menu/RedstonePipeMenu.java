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
import net.okkara.logicraft.blockentity.pipe.RedstonePipeBlockEntity;
import net.okkara.logicraft.registry.ModBlocks;
import net.okkara.logicraft.registry.ModMenus;

/** Six rows, one per side: a button that steps the side through Off / Input / Output, its key slot and the level it sees. */
public class RedstonePipeMenu extends AbstractContainerMenu {

    public static final int ROW_Y = 18;
    public static final int ROW_STEP = 20;
    public static final int KEY_SLOT_X = 98;

    private static final int PLAYER_INV_Y = 152;

    private final ContainerData data;
    private final ContainerLevelAccess access;
    private final RedstonePipeBlockEntity pipe;

    public RedstonePipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()), new SimpleContainerData(12));
    }

    public RedstonePipeMenu(int containerId, Inventory playerInventory, RedstonePipeBlockEntity pipe) {
        this(containerId, playerInventory, pipe, new ContainerData() {
            @Override
            public int get(int index) {
                return index < 6 ? pipe.mode(index) : pipe.shownLevel(index - 6);
            }

            @Override
            public void set(int index, int value) {
            }

            @Override
            public int getCount() {
                return 12;
            }
        });
    }

    private RedstonePipeMenu(int containerId, Inventory playerInventory, RedstonePipeBlockEntity pipe, ContainerData data) {
        super(ModMenus.REDSTONE_PIPE.get(), containerId);
        this.data = data;
        this.pipe = pipe;
        this.access = ContainerLevelAccess.create(pipe.getLevel(), pipe.getBlockPos());
        addDataSlots(data);

        for (int side = 0; side < 6; side++) {
            int index = side;
            addSlot(new SlotItemHandler(pipe.keySlots(), side, KEY_SLOT_X + 1, ROW_Y + side * ROW_STEP + 1) {
                @Override
                public boolean isActive() {
                    return mode(index) != RedstonePipeBlockEntity.OFF;
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, PLAYER_INV_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, PLAYER_INV_Y + 58));
        }
    }

    private static RedstonePipeBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RedstonePipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RedstonePipeBlockEntity at " + pos);
    }

    public int mode(int side) {
        return data.get(side);
    }

    public int level(int side) {
        return data.get(6 + side);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        return pipe.cycleMode(id);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < 6) {
            if (!moveItemStackTo(stack, 6, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, 6, false)) {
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
        return stillValid(access, player, ModBlocks.REDSTONE_PIPE.get());
    }
}
