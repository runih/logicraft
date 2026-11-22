package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logiflow.registry.ModMenus;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), one extra
 * phantom slot — what to feed a vanilla Furnace/Smoker/Blast Furnace's input slot when that's what
 * this pipe is attached to (see {@code CraftingPipeBlockEntity#ingredientFilter} and {@code
 * FurnaceNetworkCraftable}), meaningless and simply ignored when attached to an Improved Crafting
 * Grid or a Fabricator instead — then the standard player inventory. The filter slot is a marker,
 * never a real item — same pattern as {@link BasicPipeMenu}'s filter slots.
 */
public class CraftingPipeMenu extends RoutingPipeMenu {

    private static final int UPGRADE_SLOT = 0;
    private static final int INGREDIENT_FILTER_SLOT = 1;
    private static final int PLAYER_INV_START = 2;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    public CraftingPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public CraftingPipeMenu(int containerId, Inventory playerInventory, CraftingPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.CRAFTING_PIPE.get(), containerId, pipeBlockEntity);
        addUpgradeSlot(8, 80);
        addSlot(new PhantomSlot(pipeBlockEntity.ingredientFilter(), 0, 80, 80));
        addPlayerInventory(playerInventory, 140);
    }

    private static CraftingPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof CraftingPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No CraftingPipeBlockEntity at " + pos);
    }

    /** Intercepts clicks on the filter slot so it always marks/clears instead of taking or giving a real item. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId != INGREDIENT_FILTER_SLOT) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) {
            ItemStack carried = getCarried();
            Slot slot = slots.get(slotId);
            if (clickType == ClickType.PICKUP && !carried.isEmpty()) {
                slot.set(carried.copy());
            } else {
                slot.set(ItemStack.EMPTY);
            }
        }
    }

    /**
     * Shift-clicking the Power Upgrade moves it to the player's inventory, same as every other
     * Routing-descendant menu. Shift-clicking an item from the player's inventory marks it in the
     * filter slot instead of moving it.
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index == UPGRADE_SLOT) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();
            if (!moveItemStackTo(stack, PLAYER_INV_START, HOTBAR_END, true)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return original;
        }
        if (index < PLAYER_INV_START || index >= HOTBAR_END) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slots.get(index).getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        slots.get(INGREDIENT_FILTER_SLOT).set(stack.copy());
        return ItemStack.EMPTY;
    }
}
