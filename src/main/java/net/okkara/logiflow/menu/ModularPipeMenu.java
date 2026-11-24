package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logiflow.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logiflow.item.module.ModuleType;
import net.okkara.logiflow.logistics.NetworkRecipe;
import net.okkara.logiflow.logistics.PendingRequestInfo;
import net.okkara.logiflow.logistics.TransitInfo;
import net.okkara.logiflow.registry.ModMenus;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), then one
 * module slot (a real item — the module itself, plugged in) + one phantom filter slot (a marker,
 * only matters for a Request module in that same row, but always present so switching a slot's
 * module doesn't need the menu rebuilt) per row, then the standard player inventory. The network
 * browse/withdraw panel only appears when this pipe currently holds a Withdraw module.
 */
public class ModularPipeMenu extends RoutingPipeMenu implements WithdrawCapableMenu {

    private static final int UPGRADE_SLOT = 0;
    public static final int MODULE_SLOT_START = 1;

    private final BlockPos pipePos;
    private final int moduleSlotCount;
    private final boolean hasWithdrawModule;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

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
        super(ModMenus.MODULAR_PIPE.get(), containerId, pipeBlockEntity);
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.moduleSlotCount = pipeBlockEntity.moduleSlotCount();
        this.hasWithdrawModule = hasWithdrawModule;

        addUpgradeSlot(8, 17 + moduleSlotCount * 20);

        for (int i = 0; i < moduleSlotCount; i++) {
            int y = 17 + i * 20;
            addSlot(new SlotItemHandler(pipeBlockEntity.moduleSlots(), i, 8, y));
            addSlot(new PhantomSlot(pipeBlockEntity.requestFilters(), i, 34, y));
        }

        int invTop = 17 + moduleSlotCount * 20 + 20;
        addPlayerInventory(playerInventory, invTop);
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
    public void setRequests(List<TransitInfo> transits, List<PendingRequestInfo> pending) {
        this.requestTransits = transits;
        this.requestPending = pending;
    }

    @Override
    public List<TransitInfo> requestTransits() {
        return requestTransits;
    }

    @Override
    public List<PendingRequestInfo> requestPending() {
        return requestPending;
    }

    /** Filter slots sit at odd offsets within the module range (module {@code i} at {@code MODULE_SLOT_START + 2i}, its filter right after). */
    private boolean isFilterSlot(int index) {
        int offset = index - MODULE_SLOT_START;
        return offset >= 0 && offset < moduleSlotCount * 2 && offset % 2 == 1;
    }

    /** Intercepts clicks on a filter slot so it always marks/clears instead of taking or giving a real item; module and upgrade slots are unaffected. */
    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (!isFilterSlot(slotId)) {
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

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        int moduleEnd = MODULE_SLOT_START + moduleSlotCount * 2;
        int invStart = moduleEnd;
        int invEnd = invStart + 36;

        if (index == UPGRADE_SLOT) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = slot.getItem();
            ItemStack original = stack.copy();
            if (!moveItemStackTo(stack, invStart, invEnd, true)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            return original;
        }

        ItemStack copy = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stackInSlot = slot.getItem();
            copy = stackInSlot.copy();
            if (index < moduleEnd) {
                if (!moveItemStackTo(stackInSlot, invStart, invEnd, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, MODULE_SLOT_START, moduleEnd, false)) {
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
}
