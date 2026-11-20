package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logiflow.blockentity.pipe.RequestPipeBlockEntity;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/** 3 filter slots (what/how much to request) plus the standard player inventory. */
public class RequestPipeMenu extends AbstractContainerMenu implements PipeInfoCapableMenu {

    private static final int FILTER_SLOTS = RequestPipeBlockEntity.FILTER_SLOT_COUNT;
    private static final int PLAYER_INV_START = FILTER_SLOTS;
    private static final int PLAYER_INV_END = FILTER_SLOTS + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final RequestPipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();

    public RequestPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public RequestPipeMenu(int containerId, Inventory playerInventory, RequestPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.REQUEST_PIPE.get(), containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

        for (int i = 0; i < FILTER_SLOTS; i++) {
            addSlot(new SlotItemHandler(pipeBlockEntity.filterSlots(), i, 62 + i * 18, 17));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 142));
        }
    }

    private static RequestPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof RequestPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No RequestPipeBlockEntity at " + pos);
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

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            result = stackInSlot.copy();
            if (index < FILTER_SLOTS) {
                if (!moveItemStackTo(stackInSlot, PLAYER_INV_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, 0, FILTER_SLOTS, false)) {
                return ItemStack.EMPTY;
            }
            if (stackInSlot.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }
}
