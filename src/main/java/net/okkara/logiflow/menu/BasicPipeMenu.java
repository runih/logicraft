package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.BasicPipeBlockEntity;
import net.okkara.logiflow.registry.ModMenus;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), six
 * phantom slots (what this pipe is the default destination for), then the standard player
 * inventory. The phantom slots only ever hold a one-item marker: clicking one with an item in hand
 * copies that item into it, clicking with an empty hand clears it, and nothing is taken from or
 * given to the player. The "accept everything" toggle is {@link #BUTTON_TOGGLE_ACCEPT_EVERYTHING}.
 */
public class BasicPipeMenu extends RoutingPipeMenu {

    public static final int BUTTON_TOGGLE_ACCEPT_EVERYTHING = 0;

    private static final int UPGRADE_SLOT = 0;
    private static final int FILTER_SLOTS_START = 1;
    private static final int FILTER_SLOTS = BasicPipeBlockEntity.FILTER_SLOT_COUNT;
    private static final int PLAYER_INV_START = FILTER_SLOTS_START + FILTER_SLOTS;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final BasicPipeBlockEntity pipe;

    public BasicPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public BasicPipeMenu(int containerId, Inventory playerInventory, BasicPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.BASIC_PIPE.get(), containerId, pipeBlockEntity);
        this.pipe = pipeBlockEntity;
        addUpgradeSlot(8, 17);
        for (int i = 0; i < FILTER_SLOTS; i++) {
            addSlot(new PhantomSlot(pipeBlockEntity.filterSlots(), i, 62 + (i % 3) * 18, 17 + (i / 3) * 18));
        }
        addPlayerInventory(playerInventory, 84);

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipe.acceptsEverything() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipe.setAcceptsEverything(value != 0);
            }
        });
    }

    private static BasicPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof BasicPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No BasicPipeBlockEntity at " + pos);
    }

    public boolean acceptsEverything() {
        return pipe.acceptsEverything();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_ACCEPT_EVERYTHING) {
            pipe.setAcceptsEverything(!pipe.acceptsEverything());
            return true;
        }
        return false;
    }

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
                slot.set(carried.copyWithCount(1));
            } else {
                slot.set(ItemStack.EMPTY);
            }
        }
    }

    /**
     * Shift-clicking the Power Upgrade moves it to the player's inventory, same as every other
     * Routing-descendant menu. Shift-clicking an item from the player's inventory marks it in the
     * first free phantom slot instead of moving it.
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
            slots.get(FILTER_SLOTS_START + firstFree).set(stack.copyWithCount(1));
        }
        return ItemStack.EMPTY;
    }
}
