package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logiflow.registry.ModMenus;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), 3 phantom
 * filter slots (what/how much to request), then the standard player inventory. Each filter slot's
 * stack is a marker, never a real item: clicking one with an item in hand marks it with that item
 * at the exact count held (the request target), clicking with an empty hand (or shift-clicking it)
 * clears it, and nothing is ever taken from or given to the player — same pattern as {@link
 * BasicPipeMenu}'s filter slots. The "drop to world" toggle is {@link #BUTTON_TOGGLE_DROPS_TO_WORLD}.
 */
public class RequestPipeMenu extends RoutingPipeMenu {

    public static final int BUTTON_TOGGLE_DROPS_TO_WORLD = 0;

    private static final int UPGRADE_SLOT = 0;
    private static final int FILTER_SLOTS_START = 1;
    private static final int FILTER_SLOTS = RequestPipeBlockEntity.FILTER_SLOT_COUNT;
    private static final int PLAYER_INV_START = FILTER_SLOTS_START + FILTER_SLOTS;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final RequestPipeBlockEntity pipe;

    public RequestPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public RequestPipeMenu(int containerId, Inventory playerInventory, RequestPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.REQUEST_PIPE.get(), containerId, pipeBlockEntity);
        this.pipe = pipeBlockEntity;
        addUpgradeSlot(8, 17);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            addSlot(new PhantomSlot(pipeBlockEntity.filterSlots(), i, 62 + i * 18, 17));
        }
        addPlayerInventory(playerInventory, 84);

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.dropsToWorld() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setDropsToWorld(value != 0);
            }
        });
    }

    private static RequestPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RequestPipeBlockEntity at " + pos);
    }

    public boolean dropsToWorld() {
        return pipe.dropsToWorld();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_DROPS_TO_WORLD) {
            pipe.setDropsToWorld(!pipe.dropsToWorld());
            return true;
        }
        return false;
    }

    /** Intercepts clicks on a filter slot so it always marks/clears instead of taking or giving a real item. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < FILTER_SLOTS_START || slotId >= FILTER_SLOTS_START + FILTER_SLOTS) {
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
     * Routing-descendant menu. Shift-clicking an item from the player's inventory marks it (at its
     * held count) in the first free filter slot instead of moving it.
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
        int firstFree = -1;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            ItemStack marked = slots.get(FILTER_SLOTS_START + i).getItem();
            if (marked.isEmpty()) {
                if (firstFree < 0) {
                    firstFree = i;
                }
            } else if (ItemStack.isSameItemSameComponents(marked, stack)) {
                return ItemStack.EMPTY;
            }
        }
        if (firstFree >= 0) {
            slots.get(FILTER_SLOTS_START + firstFree).set(stack.copy());
        }
        return ItemStack.EMPTY;
    }
}
