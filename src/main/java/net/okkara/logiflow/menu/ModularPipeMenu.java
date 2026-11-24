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
import net.okkara.logiflow.registry.ModMenus;


/**
 * The Power Upgrade slot every pipe built on Routing has (see {@link RoutingPipeMenu}), then one
 * module slot (a real item — the module itself, plugged in) + one phantom filter slot (a marker,
 * only matters for a Request module in that same row, but always present so switching a slot's
 * module doesn't need the menu rebuilt) per row, then the standard player inventory.
 */
public class ModularPipeMenu extends RoutingPipeMenu {

    private static final int UPGRADE_SLOT = 0;
    public static final int MODULE_SLOT_START = 1;

    private final BlockPos pipePos;
    private final int moduleSlotCount;

    public ModularPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public ModularPipeMenu(int containerId, Inventory playerInventory, ModularPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.MODULAR_PIPE.get(), containerId, pipeBlockEntity);
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.moduleSlotCount = pipeBlockEntity.moduleSlotCount();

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
