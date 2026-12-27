package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.block.pipe.ProviderPipeBlock;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.PipeInfoMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Passive endpoint — the pull side does the work — but unlike every other inventory-attaching pipe
 * type, it attaches to an inventory on every side it touches, not just one. {@link #currentInventory()}
 * merges all of them into a single {@link CombinedItemHandler} view.
 *
 * <p>The socket facade still only renders on one representative side at a time (whichever {@link
 * Direction#values()} finds first) via the shared {@link PipeBlock#SOCKET} property, same as every
 * other pipe type — giving every attached side its own facade needs a renderer driven by block
 * entity data, not more block-state properties; see {@link net.okkara.logicraft.block.pipe.ProviderPipeBlock}.
 */
public class ProviderPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private final Set<Direction> inventorySides = EnumSet.noneOf(Direction.class);
    private final PipeTier tier;

    public ProviderPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PROVIDER_PIPE.get(), pos, state);
        this.tier = ((ProviderPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    public void tick() {
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(ProviderPipeBlock.POWERED, connectionStatus() == 2);
        if (level instanceof ServerLevel serverLevel) {
            tickInfoSnapshot(serverLevel);
        }
    }

    @Override
    public boolean actsAsProviderEndpoint() {
        return true;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }

    @Override
    public void recomputeInventoryAttachment() {
        if (level == null) {
            return;
        }
        Set<Direction> found = EnumSet.noneOf(Direction.class);
        for (Direction dir : Direction.values()) {
            if (hasInventory(dir)) {
                found.add(dir);
            }
        }
        if (found.equals(inventorySides)) {
            return;
        }
        inventorySides.clear();
        inventorySides.addAll(found);

        Direction facade = found.isEmpty() ? null : found.iterator().next();
        boolean extended = facade != null && PipeBlock.neighborIsInset(level, worldPosition.relative(facade), facade.getOpposite());
        if (inventorySide != facade || extended != socketExtended) {
            inventorySide = facade;
            socketExtended = extended;
            setChanged();
            syncToClients();
        }

        if (level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
        }
    }

    @Nullable
    @Override
    public IItemHandler currentInventory() {
        if (level == null || inventorySides.isEmpty()) {
            return null;
        }
        List<IItemHandler> handlers = new ArrayList<>();
        for (Direction dir : inventorySides) {
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, worldPosition.relative(dir), dir.getOpposite());
            if (handler != null) {
                handlers.add(handler);
            }
        }
        return handlers.isEmpty() ? null : new CombinedItemHandler(handlers);
    }

    @Override
    public List<Direction> attachedInventorySides() {
        return List.copyOf(inventorySides);
    }
}
