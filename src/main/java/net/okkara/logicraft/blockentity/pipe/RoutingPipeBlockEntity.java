package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.RoutingPipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.item.PowerUpgradeItem;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.PipeInfoMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Block entity of the Routing pipe. Adds a power-upgrade slot on top of a Connection pipe and is
 * the base class of every pipe that does real work (Request, Supply, Crafting, Request).
 */
public class RoutingPipeBlockEntity extends ConnectionPipeBlockEntity implements MenuProvider {

    private final ItemStackHandler upgradeSlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.getItem() instanceof PowerUpgradeItem;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            setPowerUpgraded(!getStackInSlot(slot).isEmpty());
            // The tier sets how far this router relays power, so the network's reach has to be recomputed.
            if (level instanceof ServerLevel serverLevel) {
                LogisticsNetworkManager.get(serverLevel).onTopologyChanged(worldPosition);
            }
        }
    };

    public RoutingPipeBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.ROUTING_PIPE.get(), pos, state);
    }

    /** Lets every functional pipe built on Routing pass its own registered type up. */
    protected RoutingPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Holds the Power Upgrade that lets this Routing pipe carry RF — empty by default, so it doesn't. */
    public ItemStackHandler upgradeSlot() {
        return upgradeSlot;
    }

    /**
     * Unlike a bare Connection pipe (always a conductor), Routing — and every functional pipe built
     * on it — only conducts once upgraded.
     */
    @Override
    public boolean isPowerConductor() {
        return isPowerUpgraded();
    }

    @Override
    public int powerThroughputCap() {
        return upgradeSlot.getStackInSlot(0).getItem() instanceof PowerUpgradeItem upgrade ? upgrade.tier().routingRfPerTick() : 0;
    }

    /** Blocks per tick an item leaves this router at; faster Power Upgrades speed up the connection pipes after it. */
    public double transitSpeedPerTick() {
        return upgradeSlot.getStackInSlot(0).getItem() instanceof PowerUpgradeItem upgrade ? upgrade.tier().transitSpeedPerTick() : PipeTier.BASE_TRANSIT_SPEED;
    }

    /** 1 without a Power Upgrade, otherwise the upgrade tier's scale: multiplies the RF a transfer from here costs and the Connection pipe run this router can power. */
    public int upgradeScale() {
        return upgradeSlot.getStackInSlot(0).getItem() instanceof PowerUpgradeItem upgrade ? upgrade.tier().upgradeScale() : 1;
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, upgradeSlot.getStackInSlot(0));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("UpgradeSlot", upgradeSlot.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("UpgradeSlot")) {
            upgradeSlot.deserializeNBT(registries, tag.getCompound("UpgradeSlot"));
        }
        powerUpgraded = !upgradeSlot.getStackInSlot(0).isEmpty();
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        boolean powered = network != null && network.hasPowerAt(worldPosition);

        BlockState state = getBlockState();
        if (state.getValue(RoutingPipeBlock.POWERED) != powered) {
            level.setBlockAndUpdate(worldPosition, state.setValue(RoutingPipeBlock.POWERED, powered));
        }
        tickInfoSnapshot(serverLevel);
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
}
