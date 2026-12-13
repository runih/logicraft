package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

/**
 * Nothing but the Autocrafter's persistent 3x3 grid plus the player's own inventory — no output
 * slot, since a finished craft never sits in this block at all (see {@code
 * AutocrafterBlockEntity#ejectResult}), and no buffer, since ingredients arrive straight into the
 * grid cells themselves through {@code AutocrafterItemHandler}.
 */
public class AutocrafterMenu extends AbstractContainerMenu {

    public static final int GRID_SLOT_COUNT = 9;
    public static final int PLAYER_INVENTORY_SLOT_START = GRID_SLOT_COUNT;
    private static final int PLAYER_INVENTORY_SLOT_COUNT = 36;
    /** Appended after the player's slots so the indices above stay put. */
    public static final int UPGRADE_SLOT_INDEX = GRID_SLOT_COUNT + PLAYER_INVENTORY_SLOT_COUNT;
    public static final int KEY_SLOT_INDEX = UPGRADE_SLOT_INDEX + 1;
    public static final int UPGRADE_SLOT_X = 152;
    public static final int UPGRADE_SLOT_Y = 17;
    public static final int KEY_SLOT_X = 152;
    public static final int KEY_SLOT_Y = 37;
    /** Button ids for {@link #clickMenuButton}: {@code state * 2} lowers that state's level, {@code state * 2 + 1} raises it. */
    public static final int BUTTON_LEVEL_STEP = 2;

    /** Shared with {@code AutocrafterScreen}, which positions the Lock/Reset buttons to the left of this. */
    public static final int GRID_LEFT = 92;
    public static final int GRID_TOP = 17;

    private final AutocrafterBlockEntity autocrafter;
    private final PersistentCraftingContainer craftingContainer;

    public AutocrafterMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolve(playerInventory, extraData.readBlockPos()));
    }

    public AutocrafterMenu(int containerId, Inventory playerInventory, AutocrafterBlockEntity autocrafter) {
        super(ModMenus.AUTOCRAFTER.get(), containerId);
        this.autocrafter = autocrafter;
        this.craftingContainer = new PersistentCraftingContainer(() -> autocrafter.onGridChanged(), 3, 3, autocrafter.grid());

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new AutocrafterGridSlot(craftingContainer, col + row * 3, GRID_LEFT + col * 18, GRID_TOP + row * 18, autocrafter));
            }
        }

        int invLeft = 8;
        int invTop = 106;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, invLeft + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, invLeft + col * 18, invTop + 58));
        }

        addSlot(new SlotItemHandler(autocrafter.upgradeSlot(), 0, UPGRADE_SLOT_X, UPGRADE_SLOT_Y));
        addSlot(new SlotItemHandler(autocrafter.keySlot(), 0, KEY_SLOT_X, KEY_SLOT_Y) {
            @Override
            public boolean isActive() {
                return autocrafter.hasRedstoneUpgrade();
            }

            @Override
            public boolean mayPlace(ItemStack stack) {
                return autocrafter.hasRedstoneUpgrade() && super.mayPlace(stack);
            }
        });

        slotsChanged(craftingContainer);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        int state = id / BUTTON_LEVEL_STEP;
        return autocrafter.adjustSignalLevel(state, id % BUTTON_LEVEL_STEP == 0 ? -1 : 1);
    }

    private static AutocrafterBlockEntity resolve(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter) {
            return autocrafter;
        }
        throw new IllegalStateException("No AutocrafterBlockEntity at " + pos);
    }

    public AutocrafterBlockEntity autocrafter() {
        return autocrafter;
    }

    @Override
    public void slotsChanged(Container container) {
        if (container == craftingContainer) {
            autocrafter.onGridChanged();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        int invStart = PLAYER_INVENTORY_SLOT_START;
        int invMainEnd = invStart + 27;
        int invEnd = invStart + PLAYER_INVENTORY_SLOT_COUNT;

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index >= UPGRADE_SLOT_INDEX) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (index >= invStart && moveItemStackTo(stackInSlot, UPGRADE_SLOT_INDEX, KEY_SLOT_INDEX + 1, false)) {
                // an upgrade or a Signal Key went straight into its slot
            } else if (index < GRID_SLOT_COUNT) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (index < invMainEnd) {
                if (!moveItemStackTo(stackInSlot, invMainEnd, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, invStart, invMainEnd, false)) {
                return ItemStack.EMPTY;
            }

            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stackInSlot.getCount() == copy.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stackInSlot);
        }
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(autocrafter.getLevel(), autocrafter.getBlockPos()),
                player, autocrafter.getBlockState().getBlock());
    }
}
