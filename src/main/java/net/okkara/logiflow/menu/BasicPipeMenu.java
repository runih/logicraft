package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logiflow.blockentity.pipe.BasicPipeBlockEntity;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * Six phantom slots (what this pipe is the default destination for) plus the standard player
 * inventory. The phantom slots only ever hold a one-item marker: clicking one with an item in hand
 * copies that item into it, clicking with an empty hand clears it, and nothing is taken from or
 * given to the player. The "accept everything" toggle is {@link #BUTTON_TOGGLE_ACCEPT_EVERYTHING}.
 */
public class BasicPipeMenu extends AbstractContainerMenu implements PipeInfoCapableMenu {

    public static final int BUTTON_TOGGLE_ACCEPT_EVERYTHING = 0;

    private static final int FILTER_SLOTS = BasicPipeBlockEntity.FILTER_SLOT_COUNT;
    private static final int PLAYER_INV_START = FILTER_SLOTS;
    private static final int PLAYER_INV_END = FILTER_SLOTS + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final BasicPipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();

    public BasicPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public BasicPipeMenu(int containerId, Inventory playerInventory, BasicPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.BASIC_PIPE.get(), containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

        for (int i = 0; i < FILTER_SLOTS; i++) {
            addSlot(new PhantomSlot(pipeBlockEntity, i, 62 + (i % 3) * 18, 17 + (i / 3) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }

        addDataSlot(new DataSlot() {
            @Override
            public int get() {
                return pipeBlockEntity.acceptsEverything() ? 1 : 0;
            }

            @Override
            public void set(int value) {
                pipeBlockEntity.setAcceptsEverything(value != 0);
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
        return pipeBlockEntity.acceptsEverything();
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_TOGGLE_ACCEPT_EVERYTHING) {
            pipeBlockEntity.setAcceptsEverything(!pipeBlockEntity.acceptsEverything());
            return true;
        }
        return false;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId < 0 || slotId >= FILTER_SLOTS) {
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

    @Override
    public BlockPos pipePos() {
        return pipePos;
    }

    @Override
    public void setPipeInfo(int priority, int itemsRouted, List<RouteEntry> routingTable) {
        this.priority = priority;
        this.itemsRouted = itemsRouted;
        this.routingTable = routingTable;
    }

    @Override
    public int priority() {
        return priority;
    }

    @Override
    public int itemsRouted() {
        return itemsRouted;
    }

    @Override
    public List<RouteEntry> routingTable() {
        return routingTable;
    }

    /** Shift-clicking an item from the player's inventory marks it in the first free phantom slot instead of moving it. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < PLAYER_INV_START || index >= HOTBAR_END) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slots.get(index).getItem();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int firstFree = -1;
        for (int i = 0; i < FILTER_SLOTS; i++) {
            ItemStack marked = slots.get(i).getItem();
            if (marked.isEmpty()) {
                if (firstFree < 0) {
                    firstFree = i;
                }
            } else if (ItemStack.isSameItemSameComponents(marked, stack)) {
                return ItemStack.EMPTY;
            }
        }
        if (firstFree >= 0) {
            slots.get(firstFree).set(stack.copyWithCount(1));
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }

    private static final class PhantomSlot extends SlotItemHandler {

        PhantomSlot(BasicPipeBlockEntity pipe, int index, int x, int y) {
            super(pipe.filterSlots(), index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
