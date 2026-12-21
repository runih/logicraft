package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.menu.FacadeFabricatorMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Turns one solid block into {@link FacadeYield#COUNT} facades looking like it. Works on its own once it has RF:
 * a block in the input slot is consumed over {@link #CRAFT_TICKS} ticks and the facades appear in the output slot,
 * both reachable by pipes and hoppers. RF is filled from outside like the other Fabricators.
 */
public class FacadeFabricatorBlockEntity extends BlockEntity implements MenuProvider {

    public static final int ENERGY_CAPACITY = 5_000;
    public static final int CRAFT_TICKS = 40;
    public static final int RF_PER_TICK = 5;
    private static final int ENERGY_MAX_RECEIVE = 1_000;
    private static final int MAX_STACK = 64;

    private final ItemStackHandler input = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isFacadeSource(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final ItemStackHandler output = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final FacadeEnergy energy = new FacadeEnergy();

    private final class FacadeEnergy extends EnergyStorage {
        FacadeEnergy() {
            super(ENERGY_CAPACITY, ENERGY_MAX_RECEIVE, 0);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int received = super.receiveEnergy(toReceive, simulate);
            if (received > 0 && !simulate) {
                setChanged();
            }
            return received;
        }

        void spend(int amount) {
            energy -= amount;
        }

        void load(int stored) {
            energy = Math.max(0, Math.min(capacity, stored));
        }
    }

    /** The input slot for insertion and the output slot for extraction, as seen from pipes and hoppers. */
    private final IItemHandler automationView = new IItemHandler() {
        @Override
        public int getSlots() {
            return 2;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? input.getStackInSlot(0) : output.getStackInSlot(0);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 0 ? input.insertItem(0, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 1 ? output.extractItem(0, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return MAX_STACK;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot == 0 && isFacadeSource(stack);
        }
    };

    private int progress;

    public FacadeFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FACADE_FABRICATOR.get(), pos, state);
    }

    /** A block item whose block is allowed as a facade. */
    public static boolean isFacadeSource(ItemStack stack) {
        return stack.getItem() instanceof BlockItem block && FacadeItem.isAllowed(block.getBlock().defaultBlockState());
    }

    public ItemStackHandler inputSlot() {
        return input;
    }

    public ItemStackHandler outputSlot() {
        return output;
    }

    public IItemHandler itemHandler() {
        return automationView;
    }

    public IEnergyStorage energyStorage() {
        return energy;
    }

    public int progress() {
        return progress;
    }

    public int energyStored() {
        return energy.getEnergyStored();
    }

    /** Whether the finished facades would still fit on top of what already sits in the output slot. */
    private boolean outputAccepts(ItemStack facades) {
        ItemStack existing = output.getStackInSlot(0);
        return existing.isEmpty()
                || ItemStack.isSameItemSameComponents(existing, facades) && existing.getCount() + facades.getCount() <= MAX_STACK;
    }

    private void serverTick() {
        ItemStack source = input.getStackInSlot(0);
        ItemStack facades = isFacadeSource(source) ? FacadeItem.of(((BlockItem) source.getItem()).getBlock(), FacadeItem.YIELD) : ItemStack.EMPTY;
        if (facades.isEmpty() || !outputAccepts(facades)) {
            if (progress != 0) {
                progress = 0;
                setChanged();
            }
            return;
        }
        if (energy.getEnergyStored() < RF_PER_TICK) {
            return;
        }
        energy.spend(RF_PER_TICK);
        progress++;
        if (progress >= CRAFT_TICKS) {
            progress = 0;
            input.extractItem(0, 1, false);
            ItemStack existing = output.getStackInSlot(0);
            output.setStackInSlot(0, existing.isEmpty() ? facades : existing.copyWithCount(existing.getCount() + facades.getCount()));
        }
        setChanged();
    }

    @Nullable
    public static <T extends BlockEntity> BlockEntityTicker<T> serverTicker(Level level, BlockEntityType<T> actual) {
        if (level.isClientSide || actual != ModBlockEntities.FACADE_FABRICATOR.get()) {
            return null;
        }
        return (tickLevel, pos, state, blockEntity) -> ((FacadeFabricatorBlockEntity) blockEntity).serverTick();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Input", input.serializeNBT(registries));
        tag.put("Output", output.serializeNBT(registries));
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putInt("Progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input.deserializeNBT(registries, tag.getCompound("Input"));
        output.deserializeNBT(registries, tag.getCompound("Output"));
        energy.load(tag.getInt("Energy"));
        progress = tag.getInt("Progress");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.facade_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new FacadeFabricatorMenu(containerId, playerInventory, this);
    }
}
