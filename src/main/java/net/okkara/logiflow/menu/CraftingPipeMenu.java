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
import net.okkara.logiflow.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * {@link net.okkara.logiflow.client.screen.PipeInfoScreen}'s routing table/priority/pass-through
 * panel, plus one extra slot: what to feed a vanilla Furnace/Smoker/Blast Furnace's input slot
 * when that's what this pipe is attached to (see {@code CraftingPipeBlockEntity#ingredientFilter}
 * and {@code FurnaceNetworkCraftable}) — meaningless, and simply ignored, when attached to an
 * Improved Crafting Grid or a Fabricator instead, since those already track their own pattern.
 */
public class CraftingPipeMenu extends AbstractContainerMenu implements PipeInfoCapableMenu {

    private static final int INGREDIENT_FILTER_SLOT = 0;
    private static final int PLAYER_INV_START = 1;
    private static final int PLAYER_INV_END = PLAYER_INV_START + 27;
    private static final int HOTBAR_END = PLAYER_INV_END + 9;

    private final CraftingPipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();

    public CraftingPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public CraftingPipeMenu(int containerId, Inventory playerInventory, CraftingPipeBlockEntity pipeBlockEntity) {
        super(ModMenus.CRAFTING_PIPE.get(), containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

        addSlot(new SlotItemHandler(pipeBlockEntity.ingredientFilter(), 0, 80, 80));

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 198));
        }
    }

    private static CraftingPipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof CraftingPipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No CraftingPipeBlockEntity at " + pos);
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
            if (index == INGREDIENT_FILTER_SLOT) {
                if (!moveItemStackTo(stackInSlot, PLAYER_INV_START, HOTBAR_END, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stackInSlot, INGREDIENT_FILTER_SLOT, INGREDIENT_FILTER_SLOT + 1, false)) {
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
