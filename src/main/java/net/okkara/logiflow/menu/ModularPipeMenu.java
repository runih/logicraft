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
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;

/**
 * One module slot + one filter slot per row (the filter only matters for a Request module in
 * that same row, but it's always present so switching a slot's module doesn't need the menu
 * rebuilt), plus the standard player inventory. The routing table/priority/pass-through-counter
 * panel is the same one every other "smart" pipe shows; the network browse/withdraw panel only
 * appears when this pipe currently holds a Withdraw module.
 */
public class ModularPipeMenu extends AbstractContainerMenu implements PipeInfoCapableMenu, WithdrawCapableMenu {

    public static final int MODULE_SLOT_START = 0;

    private final ModularPipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private final int moduleSlotCount;
    private final boolean hasWithdrawModule;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();

    public ModularPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()), extraData.readBoolean());
    }

    public ModularPipeMenu(int containerId, Inventory playerInventory, ModularPipeBlockEntity pipeBlockEntity) {
        this(containerId, playerInventory, pipeBlockEntity, pipeBlockEntity.hasModule(ModuleType.WITHDRAW));
    }

    /**
     * Whether a Withdraw module is present has to be decided once, server-side, right here —
     * same reason {@code ImprovedCraftingGridMenu} threads its own withdraw-pipe flag through
     * extra data instead of reading it live: the client's own copy of this block entity hasn't
     * received a module-slot content sync yet by the time the screen lays itself out from this
     * constructor, so re-deriving it from {@code pipeBlockEntity.hasModule(...)} on the client
     * would see stale (empty) slots.
     */
    private ModularPipeMenu(int containerId, Inventory playerInventory, ModularPipeBlockEntity pipeBlockEntity, boolean hasWithdrawModule) {
        super(ModMenus.MODULAR_PIPE.get(), containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.moduleSlotCount = pipeBlockEntity.moduleSlotCount();
        this.hasWithdrawModule = hasWithdrawModule;
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

        for (int i = 0; i < moduleSlotCount; i++) {
            int y = 17 + i * 20;
            addSlot(new SlotItemHandler(pipeBlockEntity.moduleSlots(), i, 8, y));
            addSlot(new SlotItemHandler(pipeBlockEntity.requestFilters(), i, 34, y));
        }

        int invTop = 17 + moduleSlotCount * 20 + 20;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, invTop + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, invTop + 58));
        }
    }

    private static ModularPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No ModularPipeBlockEntity at " + pos);
    }

    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    public boolean hasWithdrawModule() {
        return hasWithdrawModule;
    }

    @Override
    public BlockPos pipePos() {
        return pipePos;
    }

    @Nullable
    @Override
    public BlockPos withdrawPipePos() {
        return hasWithdrawModule() ? pipePos : null;
    }

    @Override
    public void setNetworkInventory(List<ItemStack> items) {
        this.networkInventory = items;
    }

    @Override
    public List<ItemStack> networkInventory() {
        return networkInventory;
    }

    @Override
    public void setNetworkRecipes(List<NetworkRecipe> recipes) {
        this.networkRecipes = recipes;
    }

    @Override
    public List<NetworkRecipe> networkRecipes() {
        return networkRecipes;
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
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        int moduleEnd = moduleSlotCount * 2;
        int invStart = moduleEnd;
        int invEnd = invStart + 36;

        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index < moduleEnd) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, 0, moduleEnd, false)) {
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
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }
}
