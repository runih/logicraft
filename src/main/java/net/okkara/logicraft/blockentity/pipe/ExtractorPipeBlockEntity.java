package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.ExtractorPipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.ExtractorPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Active endpoint: every {@link PipeTier#intervalTicks()} ticks, pushes a batch of items from
 * its attached inventory into the network. The tier comes from the block, so all four tiers share
 * this one block entity type. Nine phantom filter slots restrict what is extracted, as a whitelist
 * or (with the toggle on) a blacklist; with no slots set, everything is extracted either way.
 */
public class ExtractorPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    public static final int FILTER_SLOT_COUNT = 9;

    private final PipeTier tier;
    private int cooldown;
    private boolean blacklist;

    /** Phantom slots: only the item type matters, the stacks are never taken from or given to anyone. */
    private final ItemStackHandler filterSlots = new ItemStackHandler(FILTER_SLOT_COUNT) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    public ExtractorPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.EXTRACTOR_PIPE.get(), pos, state);
        this.tier = ((ExtractorPipeBlock) state.getBlock()).tier();
    }

    public ItemStackHandler filterSlots() {
        return filterSlots;
    }

    public boolean isBlacklist() {
        return blacklist;
    }

    public void setBlacklist(boolean blacklist) {
        this.blacklist = blacklist;
        setChanged();
    }

    private boolean allows(ItemStack stack) {
        boolean anySet = false;
        for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
            ItemStack filter = filterSlots.getStackInSlot(slot);
            if (filter.isEmpty()) {
                continue;
            }
            anySet = true;
            if (ItemStack.isSameItemSameComponents(filter, stack)) {
                return !blacklist;
            }
        }
        return !anySet || blacklist;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(ExtractorPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);

        if (--cooldown > 0) {
            return;
        }
        cooldown = tier.intervalTicks();

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryExtract(worldPosition, network, tier.batchSize(), this::allows);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("FilterSlots", filterSlots.serializeNBT(registries));
        tag.putBoolean("Blacklist", blacklist);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("FilterSlots")) {
            filterSlots.deserializeNBT(registries, tag.getCompound("FilterSlots"));
        }
        blacklist = tag.getBoolean("Blacklist");
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ExtractorPipeMenu(containerId, playerInventory, this);
    }
}
