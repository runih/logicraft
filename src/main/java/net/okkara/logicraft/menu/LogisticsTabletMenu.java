package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.TabletPower;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.logistics.TransitInfo;
import net.okkara.logicraft.registry.ModItems;
import net.okkara.logicraft.registry.ModMenus;

import java.util.List;

/**
 * The Request terminal opened by a Logistics Tablet: no slots at all, just the network browser,
 * with everything ordered through it sent to {@link #requestPipePos()}. There is no pipe block
 * entity to push the live snapshots the way a Request pipe does, so the menu refreshes them itself
 * every {@link #SNAPSHOT_INTERVAL_TICKS} ticks while it is open.
 */
public class LogisticsTabletMenu extends AbstractContainerMenu implements RequestCapableMenu, TabletPoweredMenu {

    private static final int SNAPSHOT_INTERVAL_TICKS = 10;

    private final BlockPos pipePos;
    private final Player player;
    private int snapshotCooldown;
    private List<ItemStack> networkInventory = List.of();
    private List<NetworkRecipe> networkRecipes = List.of();
    private List<TransitInfo> requestTransits = List.of();
    private List<PendingRequestInfo> requestPending = List.of();

    public LogisticsTabletMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    public LogisticsTabletMenu(int containerId, Inventory playerInventory, BlockPos pipePos) {
        super(ModMenus.LOGISTICS_TABLET.get(), containerId);
        this.pipePos = pipePos;
        this.player = playerInventory.player;
    }

    public static void open(ServerPlayer player, PipeBlockEntity pipe) {
        BlockPos pos = pipe.getBlockPos();
        player.openMenu(new SimpleMenuProvider(
                        (id, inventory, p) -> new LogisticsTabletMenu(id, inventory, pos),
                        Component.translatable("item.logicraft.logistics_tablet")),
                buf -> buf.writeBlockPos(pos));
    }

    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer serverPlayer && --snapshotCooldown <= 0) {
            snapshotCooldown = SNAPSHOT_INTERVAL_TICKS;
            if (player.level().getBlockEntity(pipePos) instanceof PipeBlockEntity pipe) {
                RemoteOrdering.sendInventorySnapshot(serverPlayer, pipe);
            }
        }
    }

    /** Valid while the player still carries a tablet and the pipe it points at is still there (and loaded). */
    @Override
    public boolean stillValid(Player player) {
        return player.getInventory().contains(stack -> stack.is(ModItems.LOGISTICS_TABLET.get())) && TabletPower.online(player)
                && player.level().getBlockEntity(pipePos) instanceof PipeBlockEntity;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean drawsTabletPower() {
        return true;
    }

    @Override
    public BlockPos requestPipePos() {
        return pipePos;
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
}
