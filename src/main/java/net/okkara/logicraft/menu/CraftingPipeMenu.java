package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

import java.util.ArrayList;
import java.util.List;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), then two
 * sets of phantom slots of which only the one matching the pipe's mode is active: a 3x3 recipe
 * grid for crafting mode, one input slot for furnace mode (see {@link
 * CraftingPipeBlockEntity#furnaceMode}), then the standard player inventory. Both are markers,
 * never real items — same pattern as {@link BasicPipeMenu}'s filter slots. The mode is switched
 * with {@link #BUTTON_CRAFTING_MODE}/{@link #BUTTON_FURNACE_MODE}. Positions must match
 * {@code CraftingPipeScreen}.
 */
public class CraftingPipeMenu extends RoutingPipeMenu implements CraftingContentsMenu {

    public static final int BUTTON_CRAFTING_MODE = 0;
    public static final int BUTTON_FURNACE_MODE = 1;

    /** Where the target slot sits: the middle of the screen's 26px target cell (see CraftingPipeScreen). */
    public static final int TARGET_SLOT_X = 110;
    public static final int TARGET_SLOT_Y = 62;

    public static final int UPGRADE_SLOT = 0;
    public static final int PATTERN_SLOTS_START = 1;
    public static final int FURNACE_INPUT_SLOT = PATTERN_SLOTS_START + CraftingPipeBlockEntity.PATTERN_SIZE;
    public static final int TARGET_SLOT = FURNACE_INPUT_SLOT + 1;
    private static final int PLAYER_INV_START = TARGET_SLOT + 1;
    private static final int HOTBAR_END = PLAYER_INV_START + 36;

    private final CraftingPipeBlockEntity pipe;
    private final CraftingContentsLink contents;
    private final Player viewer;

    public CraftingPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public CraftingPipeMenu(int containerId, Inventory playerInventory, CraftingPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.CRAFTING_PIPE.get(), containerId, pipeBlockEntity);
        this.pipe = pipeBlockEntity;
        this.viewer = playerInventory.player;
        this.contents = new CraftingContentsLink(() -> pipe);
        addUpgradeSlot(152, 5);
        for (int i = 0; i < CraftingPipeBlockEntity.PATTERN_SIZE; i++) {
            addSlot(new ModeSlot(pipeBlockEntity.craftingPattern(), i, 8 + (i % 3) * 18, 44 + (i / 3) * 18, false));
        }
        addSlot(new ModeSlot(pipeBlockEntity.ingredientFilter(), 0, 26, 62, true));
        addSlot(new ModeSlot(pipeBlockEntity.craftingTarget(), 0, TARGET_SLOT_X, TARGET_SLOT_Y, false));
        addPlayerInventory(playerInventory, 150);

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.furnaceMode() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setFurnaceMode(value != 0);
            }
        });
    }

    private static CraftingPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof CraftingPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No CraftingPipeBlockEntity at " + pos);
    }

    public boolean furnaceMode() {
        return pipe.furnaceMode();
    }

    /** The recipe grid's current markers, row-major. */
    public List<ItemStack> patternStacks() {
        List<ItemStack> stacks = new ArrayList<>(CraftingPipeBlockEntity.PATTERN_SIZE);
        for (int i = 0; i < CraftingPipeBlockEntity.PATTERN_SIZE; i++) {
            stacks.add(slots.get(PATTERN_SLOTS_START + i).getItem());
        }
        return stacks;
    }

    /** The product the player marked for a machine, or empty. */
    public ItemStack targetStack() {
        return slots.get(TARGET_SLOT).getItem();
    }

    public ItemStack furnaceInput() {
        return slots.get(FURNACE_INPUT_SLOT).getItem();
    }

    @Override
    public CraftingContentsLink contentsLink() {
        return contents;
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        contents.tick(viewer);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (contents.handleButton(player, id)) {
            return true;
        }
        if (id == BUTTON_CRAFTING_MODE || id == BUTTON_FURNACE_MODE) {
            pipe.setFurnaceMode(id == BUTTON_FURNACE_MODE);
            return true;
        }
        return false;
    }

    /** Intercepts clicks on the phantom slots so they always mark/clear instead of taking or giving a real item. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < PATTERN_SLOTS_START || slotId >= PLAYER_INV_START) {
            super.clicked(slotId, button, clickType, player);
            return;
        }
        Slot slot = slots.get(slotId);
        if (!slot.isActive()) {
            return;
        }
        if (slotId == TARGET_SLOT) {
            PhantomSlot.clickCounted(slot, getCarried(), button, clickType);
        } else if (clickType == ClickType.PICKUP || clickType == ClickType.QUICK_MOVE) {
            ItemStack carried = getCarried();
            if (clickType == ClickType.PICKUP && !carried.isEmpty()) {
                slot.set(carried.copyWithCount(1));
            } else {
                slot.set(ItemStack.EMPTY);
            }
        }
    }

    /**
     * Shift-clicking the Power Upgrade moves it to the player's inventory, same as every other
     * Routing-descendant menu. Shift-clicking an item from the player's inventory marks it in the
     * active mode's next free phantom slot instead of moving it.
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
        if (pipe.furnaceMode()) {
            slots.get(FURNACE_INPUT_SLOT).set(stack.copyWithCount(1));
            return ItemStack.EMPTY;
        }
        for (int i = 0; i < CraftingPipeBlockEntity.PATTERN_SIZE; i++) {
            Slot slot = slots.get(PATTERN_SLOTS_START + i);
            if (!slot.hasItem()) {
                slot.set(stack.copyWithCount(1));
                break;
            }
        }
        return ItemStack.EMPTY;
    }

    /** A phantom slot that's only present (drawn, hoverable, clickable) in one of the pipe's two modes. */
    private final class ModeSlot extends PhantomSlot {

        private final boolean furnaceSlot;

        ModeSlot(IItemHandler handler, int index, int x, int y, boolean furnaceSlot) {
            super(handler, index, x, y);
            this.furnaceSlot = furnaceSlot;
        }

        @Override
        public boolean isActive() {
            return !contents.showing() && pipe.furnaceMode() == furnaceSlot;
        }
    }
}
