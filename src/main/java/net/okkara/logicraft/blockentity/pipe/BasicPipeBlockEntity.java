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
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.BasicPipeBlock;
import net.okkara.logicraft.menu.BasicPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * The network's passive destination. Its phantom slots name the items it is the default home for;
 * a toggle makes it the default for everything instead. With no inventory attached it drops what
 * arrives into the world.
 */
public class BasicPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    public static final int FILTER_SLOT_COUNT = 9;

    /** Phantom slots: only the item type matters, the stacks are never taken from or given to anyone. */
    private final ItemStackHandler filterSlots = new ItemStackHandler(FILTER_SLOT_COUNT) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private boolean acceptsEverything;

    public BasicPipeBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.BASIC_PIPE.get(), pos, state);
    }

    /** Lets a pipe built on the Basic pipe (the Terminus pipe) pass its own registered type up. */
    protected BasicPipeBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public ItemStackHandler filterSlots() {
        return filterSlots;
    }

    public boolean acceptsEverything() {
        return acceptsEverything;
    }

    public void setAcceptsEverything(boolean acceptsEverything) {
        this.acceptsEverything = acceptsEverything;
        setChanged();
    }

    public void tick() {
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(BasicPipeBlock.POWERED, connectionStatus() == 2);
        if (level instanceof ServerLevel serverLevel) {
            tickInfoSnapshot(serverLevel);
        }
    }

    @Override
    public boolean actsAsBasicEndpoint() {
        return true;
    }

    @Override
    public boolean isBasicDestinationFor(ItemStack stack) {
        return filtersContain(stack);
    }

    /** Whether any filter slot names the same item as {@code stack}. */
    protected boolean filtersContain(ItemStack stack) {
        for (int slot = 0; slot < FILTER_SLOT_COUNT; slot++) {
            ItemStack filter = filterSlots.getStackInSlot(slot);
            if (!filter.isEmpty() && ItemStack.isSameItemSameComponents(filter, stack)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean isBasicCatchAll() {
        return acceptsEverything;
    }

    @Nullable
    @Override
    public IItemHandler deliveryInventory() {
        IItemHandler attached = currentInventory();
        if (attached != null || level == null) {
            return attached;
        }
        return new WorldDropHandler(level, worldPosition);
    }

    @Override
    public boolean dropsDeliveriesIntoWorld() {
        return currentInventory() == null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("FilterSlots", filterSlots.serializeNBT(registries));
        tag.putBoolean("AcceptsEverything", acceptsEverything);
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
        acceptsEverything = tag.getBoolean("AcceptsEverything");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new BasicPipeMenu(containerId, playerInventory, this);
    }
}
