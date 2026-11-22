package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logiflow.block.pipe.PipeTier;
import net.okkara.logiflow.block.pipe.WithdrawPipeBlock;
import net.okkara.logiflow.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.WithdrawCapableMenu;
import net.okkara.logiflow.menu.WithdrawPipeMenu;
import net.okkara.logiflow.network.NetworkRecipesPacket;
import net.okkara.logiflow.network.WithdrawInventoryPacket;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

public class WithdrawPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int SNAPSHOT_INTERVAL_TICKS = 10;
    private static final int INSERT_ITEMS_PER_TICK = 1;

    private int snapshotCooldown;

    /**
     * The last item a player tried to withdraw through this pipe that the network couldn't fully
     * cover from existing stock — {@code count} is the target they asked for, not a one-time pull
     * amount, same shape as {@code RequestPipeBlockEntity}'s filter. Set by {@code
     * WithdrawRequestPacket}; read by {@link #deficitFor}, which is what actually lets an
     * Autocrafter's freshly-crafted output get routed specifically back to whatever this pipe is
     * attached to (an Improved Crafting Grid's buffer, most likely) instead of wherever else in the
     * network it would otherwise end up. Never explicitly cleared — once the attached inventory
     * actually has enough, the deficit this computes just naturally drops to zero on its own.
     */
    private ItemStack pendingWant = ItemStack.EMPTY;
    private final PipeTier tier;

    public WithdrawPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WITHDRAW_PIPE.get(), pos, state);
        this.tier = ((WithdrawPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    public void setPendingWant(ItemStack wanted) {
        this.pendingWant = wanted;
    }

    /** @see #pendingWant */
    public ItemStack pendingWant() {
        return pendingWant;
    }

    @Override
    public boolean actsAsRequestEndpoint() {
        return true;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        if (pendingWant.isEmpty() || !ItemStack.isSameItemSameComponents(pendingWant, template)) {
            return 0;
        }
        IItemHandler inventory = currentInventory();
        if (inventory == null) {
            return 0;
        }
        return pendingWant.getCount() - PipeTransferLogic.countMatching(inventory, template)
                - network.countInFlightTo(worldPosition, template);
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasPowerAt(worldPosition);
        BlockState state = getBlockState();
        if (state.getValue(WithdrawPipeBlock.POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(WithdrawPipeBlock.POWERED, powered));
        }

        Direction side = inventorySide();
        if (network != null && side != null
                && level.getBlockEntity(worldPosition.relative(side)) instanceof ImprovedCraftingGridBlockEntity grid) {
            PipeTransferLogic.tryPush(grid.insertSlot(), worldPosition, network, INSERT_ITEMS_PER_TICK);
        }

        // The actual delivery for #pendingWant: the original withdraw click only ever pulled what
        // was available *at that instant*, so anything still short — including something a
        // Crafting Pipe/module only just started making in response to that same want — needs this
        // pipe to keep trying on its own, same as RequestPipeBlockEntity already does for its own
        // filter. Naturally stops mattering once the attached inventory actually has enough, since
        // #deficitFor (what this pulls toward) is then just 0.
        IItemHandler inventory = currentInventory();
        if (network != null && inventory != null && !pendingWant.isEmpty()) {
            PipeTransferLogic.tryPullMatching(pendingWant, inventory, worldPosition, network);
        }

        tickInfoSnapshot(serverLevel);

        if (--snapshotCooldown > 0) {
            return;
        }
        snapshotCooldown = SNAPSHOT_INTERVAL_TICKS;
        for (ServerPlayer player : serverLevel.players()) {
            if (player.containerMenu instanceof WithdrawCapableMenu menu && worldPosition.equals(menu.withdrawPipePos())) {
                sendInventorySnapshot(player);
            }
        }
    }

    /** Pushes a fresh aggregated-inventory snapshot, and the network's known recipes, to one player viewing this pipe's screen. */
    public void sendInventorySnapshot(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        List<ItemStack> items = network == null ? List.of() : network.aggregatedInventory();
        PacketDistributor.sendToPlayer(player, new WithdrawInventoryPacket(items));
        PacketDistributor.sendToPlayer(player, new NetworkRecipesPacket(network == null ? List.of() : network.knownRecipes()));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.withdraw_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WithdrawPipeMenu(containerId, playerInventory, this);
    }
}
