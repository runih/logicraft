package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.blockentity.pipe.PipeBlockEntity;
import net.okkara.logiflow.blockentity.pipe.RoutingPipeBlockEntity;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logiflow.logistics.RouteEntry;
import net.okkara.logiflow.registry.ModMenus;

import java.util.List;

/**
 * The read-only "inspector" GUI for any pipe type with no other functional screen of its own
 * (Routing/Supply/Extractor/Default) — just the routing table, priority stepper, and pass-through
 * counter every "smart" pipe now shows. Works against the shared {@link PipeBlockEntity} base
 * rather than any one concrete subtype, since its content is identical across all four block
 * types; Request and Withdraw pipes show the same three things, but inline inside their own
 * existing menus alongside their functional slots, rather than through this one.
 */
public class PipeInfoMenu extends AbstractContainerMenu implements PipeInfoCapableMenu {

    private final PipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();
    private boolean hasUpgradeSlot;

    public static final int UPGRADE_SLOT_X = 8;
    public static final int UPGRADE_SLOT_Y = 104;

    public PipeInfoMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public PipeInfoMenu(int containerId, Inventory playerInventory, PipeBlockEntity pipeBlockEntity) {
        super(ModMenus.PIPE_INFO.get(), containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 140 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, 198));
        }
        if (pipeBlockEntity instanceof RoutingPipeBlockEntity routing) {
            hasUpgradeSlot = true;
            addSlot(new SlotItemHandler(routing.upgradeSlot(), 0, UPGRADE_SLOT_X + 1, UPGRADE_SLOT_Y + 1));
        }
    }

    /** Only the Routing pipe has one — it's where a Power Upgrade goes. */
    public boolean hasUpgradeSlot() {
        return hasUpgradeSlot;
    }

    private static PipeBlockEntity resolvePipe(Inventory inventory, BlockPos pos) {
        if (inventory.player.level().getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
            return pipe;
        }
        throw new IllegalStateException("No PipeBlockEntity at " + pos);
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
        if (!hasUpgradeSlot) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int upgradeIndex = slots.size() - 1;
        boolean moved = index == upgradeIndex
                ? moveItemStackTo(stack, 0, upgradeIndex, true)
                : moveItemStackTo(stack, upgradeIndex, upgradeIndex + 1, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }
}
