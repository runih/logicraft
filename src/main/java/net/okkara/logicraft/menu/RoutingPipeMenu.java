package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.neoforged.neoforge.items.SlotItemHandler;
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.logistics.RouteEntry;

import java.util.List;

/**
 * Shared base for every functional pipe's menu — mirrors {@link
 * net.okkara.logicraft.block.pipe.RoutingPipeBlock} on the block side. Holds the routing table/
 * priority/pass-through-counter data every "smart" pipe shows (the {@link PipeInfoCapableMenu}
 * contract), and the one slot every pipe built on Routing has available: the Power Upgrade slot
 * ({@link RoutingPipeBlockEntity#upgradeSlot()}) — previously only {@link PipeInfoMenu} exposed
 * it (and only for the literal Routing pipe), even though Request/Supply/Withdraw/Crafting/
 * Extractor/Basic/Modular have all had a working upgrade slot on their block entity since the
 * pipe class hierarchy was introduced. A leaf calls {@link #addUpgradeSlot} and {@link
 * #addPlayerInventory} wherever its own layout has room, in whatever order it likes — this base
 * class doesn't add any slots on its own, so a leaf's constructor stays in full control of slot
 * ordering (and therefore of its own {@code quickMoveStack} index ranges).
 */
public abstract class RoutingPipeMenu extends AbstractContainerMenu implements PipeInfoCapableMenu {

    protected final RoutingPipeBlockEntity pipeBlockEntity;
    private final BlockPos pipePos;
    private int priority;
    private int itemsRouted;
    private List<RouteEntry> routingTable = List.of();

    protected RoutingPipeMenu(MenuType<?> type, int containerId, RoutingPipeBlockEntity pipeBlockEntity) {
        super(type, containerId);
        this.pipeBlockEntity = pipeBlockEntity;
        this.pipePos = pipeBlockEntity.getBlockPos();
        this.priority = pipeBlockEntity.priority();
        this.itemsRouted = pipeBlockEntity.itemsRouted();
    }

    /** The Power Upgrade slot every pipe built on Routing has — a real slot, not a phantom one, since it holds an actual item the pipe needs physically present. */
    protected final Slot addUpgradeSlot(int x, int y) {
        return addSlot(new SlotItemHandler(pipeBlockEntity.upgradeSlot(), 0, x, y));
    }

    /** The standard 3 rows + hotbar, starting at {@code top} — how far down that is is entirely up to how much room the leaf's own slots need above it. */
    protected final void addPlayerInventory(Inventory playerInventory, int top) {
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, top + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInventory, col, 8 + col * 18, top + 58));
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

    @Override
    public boolean stillValid(Player player) {
        return stillValid(ContainerLevelAccess.create(pipeBlockEntity.getLevel(), pipeBlockEntity.getBlockPos()),
                player, pipeBlockEntity.getBlockState().getBlock());
    }
}
