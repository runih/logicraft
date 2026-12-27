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
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.pipe.SupplyPipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.SupplyPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Block entity of the Supply pipe. It keeps the attached inventory stocked with the items set
 * in its filter slots by pulling them from the logistics network.
 */
public class SupplyPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    public static final int FILTER_SLOT_COUNT = 9;
    private static final int TRANSFER_INTERVAL_TICKS = 10;

    /**
     * Configuration/template slots, not a real exposed inventory: whatever item and count a slot
     * holds is the target this pipe tries to keep stocked in its attached inventory. These stacks
     * stay put — only matching items pulled fresh from the network are what actually moves.
     */
    private final ItemStackHandler filterSlots = new ItemStackHandler(FILTER_SLOT_COUNT);

    private final PipeTier tier;
    private int tickCooldown;
    private boolean dropsToWorld;
    /** Off: wait until the network holds a filter's whole missing amount before fetching any of it. */
    private boolean partial = true;
    /** On: each filter's amount is kept in every slot of the attached inventory instead of in total. */
    private boolean perSlot;

    public SupplyPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.SUPPLY_PIPE.get(), pos, state);
        this.tier = ((SupplyPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    public ItemStackHandler filterSlots() {
        return filterSlots;
    }

    public boolean partial() {
        return partial;
    }

    public void setPartial(boolean partial) {
        this.partial = partial;
        setChanged();
    }

    public boolean perSlot() {
        return perSlot;
    }

    public void setPerSlot(boolean perSlot) {
        this.perSlot = perSlot;
        setChanged();
    }

    /** @see #setDropsToWorld */
    public boolean dropsToWorld() {
        return dropsToWorld;
    }

    /**
     * Opt-in: with nothing attached, a plain Supply pipe simply stops requesting (see {@link
     * #deliveryInventory()}) rather than risk silently losing something a player expected to land
     * in a chest. Turning this on instead makes it behave like a Basic pipe with no inventory
     * attached — it keeps pulling its filtered targets and drops each delivery at the pipe.
     */
    public void setDropsToWorld(boolean dropsToWorld) {
        this.dropsToWorld = dropsToWorld;
        setChanged();
    }

    @Override
    public boolean actsAsSupplyEndpoint() {
        return true;
    }

    @Nullable
    @Override
    public IItemHandler deliveryInventory() {
        IItemHandler attached = currentInventory();
        if (attached != null && perSlot) {
            List<ItemStack> targets = new ArrayList<>();
            for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
                targets.add(filterSlots.getStackInSlot(slot));
            }
            return new PerSlotLimitHandler(attached, targets);
        }
        if (attached != null || level == null || !dropsToWorld) {
            return attached;
        }
        return new WorldDropHandler(level, worldPosition);
    }

    @Override
    public boolean dropsDeliveriesIntoWorld() {
        return dropsToWorld && currentInventory() == null;
    }

    /**
     * How many more of {@code template}'s item this pipe currently wants — target minus what's
     * already in its attached inventory minus what's already in flight toward it — or 0 if nothing
     * in its filter matches. Lets an Extractor pipe elsewhere in the network check whether pushing
     * an item here would actually be useful, without duplicating the deficit formula itself.
     */
    @Override
    public int pushDeficitFor(ItemStack template, LogisticsNetwork network) {
        return 0;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        IItemHandler inventory = deliveryInventory();
        if (inventory == null) {
            return 0;
        }
        for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
            ItemStack filter = filterSlots.getStackInSlot(slot);
            if (filter.isEmpty() || !ItemStack.isSameItemSameComponents(filter, template)) {
                continue;
            }
            return PipeTransferLogic.stockDeficit(filter, inventory, perSlot)
                    - network.countInFlightTo(worldPosition, template);
        }
        return 0;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(SupplyPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);
        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TRANSFER_INTERVAL_TICKS;

        IItemHandler inventory = deliveryInventory();
        if (inventory == null) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }

        // Only what's actually filtered may move — an empty filter means "request nothing", not
        // "grab whatever's available," so there's no unfiltered fallback here.
        boolean pulled = false;
        for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
            ItemStack template = filterSlots.getStackInSlot(slot);
            if (template.isEmpty()) {
                continue;
            }
            pulled |= PipeTransferLogic.tryPullMatching(template, inventory, worldPosition, network, partial, perSlot);
        }

        if (pulled) {
            LogiCraftMod.LOGGER.debug("Supply pipe at {} pulled an item (network {}, {} pipes, {} provider endpoints)",
                    worldPosition, network.id(), network.pipeCount(), network.providerEndpoints().size());
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("FilterSlots", filterSlots.serializeNBT(registries));
        tag.putBoolean("DropsToWorld", dropsToWorld);
        tag.putBoolean("Partial", partial);
        tag.putBoolean("PerSlot", perSlot);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("FilterSlots")) {
            // ItemStackHandler adopts the saved "Size", so a pipe saved with fewer slots would shrink this one.
            ItemStackHandler saved = new ItemStackHandler();
            saved.deserializeNBT(registries, tag.getCompound("FilterSlots"));
            for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
                filterSlots.setStackInSlot(slot, slot < saved.getSlots() ? saved.getStackInSlot(slot) : ItemStack.EMPTY);
            }
        }
        dropsToWorld = tag.getBoolean("DropsToWorld");
        partial = !tag.contains("Partial") || tag.getBoolean("Partial");
        perSlot = tag.getBoolean("PerSlot");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new SupplyPipeMenu(containerId, playerInventory, this);
    }
}
