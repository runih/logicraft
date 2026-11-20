package net.okkara.logiflow.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.blockentity.NetworkCraftable;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.PipeInfoMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to an Improved Crafting Grid or a Fabricator and drives its {@link NetworkCraftable}
 * side — passively: see {@link net.okkara.logiflow.blockentity.pipe.PipeTransferLogic#tryCraftOnDemand}.
 * It never pulls an ingredient or triggers a craft on its own; only when something elsewhere in the
 * network currently wants the item {@code target} produces, and the network's real stock can't
 * already cover that want, does it pull what's missing in and let a craft happen — repeating that
 * as many times as it takes to catch up, or until the network runs out of an ingredient. Also the
 * gateway the rest of the network reaches it through — a supply endpoint for whatever it's made (so
 * a Request/Withdraw pipe elsewhere can pull the result out) and a request endpoint for whatever
 * it's still missing (so an Extractor pipe elsewhere can push ingredients toward it), both driven
 * by {@link #deficitFor} rather than a player-set filter.
 */
public class CraftingPipeBlockEntity extends PipeBlockEntity implements MenuProvider {

    private static final int TICK_INTERVAL = 10;

    private int tickCooldown;

    public CraftingPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRAFTING_PIPE.get(), pos, state);
    }

    @Override
    public boolean actsAsSupplyEndpoint() {
        return true;
    }

    @Override
    public boolean actsAsRequestEndpoint() {
        return true;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        if (template.isEmpty() || !(attachedCraftable() instanceof NetworkCraftable craftable)) {
            return 0;
        }
        return craftable.pendingIngredientNeed().getOrDefault(template.getItem(), 0);
    }

    @Nullable
    private BlockEntity attachedCraftable() {
        Direction side = inventorySide();
        return level == null || side == null ? null : level.getBlockEntity(worldPosition.relative(side));
    }

    @Nullable
    @Override
    public NetworkCraftable networkCraftable() {
        return attachedCraftable() instanceof NetworkCraftable craftable ? craftable : null;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        tickInfoSnapshot(serverLevel);
        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TICK_INTERVAL;

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryCraftOnDemand(worldPosition, attachedCraftable(), network);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.crafting_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new PipeInfoMenu(containerId, playerInventory, this);
    }
}
