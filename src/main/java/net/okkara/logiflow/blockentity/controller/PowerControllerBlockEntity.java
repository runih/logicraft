package net.okkara.logiflow.blockentity.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.block.controller.PowerControllerBlock;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

public class PowerControllerBlockEntity extends BlockEntity {

    private static final int CAPACITY = 8_000;
    private static final int MAX_TRANSFER = 500;
    private static final int DEBUG_LOG_INTERVAL_TICKS = 20;

    private final ControllerEnergyStorage energyStorage = new ControllerEnergyStorage(CAPACITY, MAX_TRANSFER);
    private final LazyOptional<IEnergyStorage> energyCapability = LazyOptional.of(() -> energyStorage);
    private int debugLogCooldown;

    public PowerControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.POWER_CONTROLLER.get(), pos, state);
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }

        pullFromNeighbors();

        int chargeLevel = Math.min(PowerControllerBlock.MAX_CHARGE,
                energyStorage.getEnergyStored() * PowerControllerBlock.MAX_CHARGE / CAPACITY);
        BlockState state = getBlockState();
        if (state.getValue(PowerControllerBlock.CHARGE) != chargeLevel) {
            level.setBlockAndUpdate(worldPosition, state.setValue(PowerControllerBlock.CHARGE, chargeLevel));
        }

        if (--debugLogCooldown <= 0) {
            debugLogCooldown = DEBUG_LOG_INTERVAL_TICKS;
            LogiFlowMod.LOGGER.debug("Power Controller at {}: {}/{} RF buffered",
                    getBlockPos(), energyStorage.getEnergyStored(), CAPACITY);
        }
    }

    /**
     * Actively pulls RF from whatever is touching any of its 6 faces (a Dynamo, another mod's
     * generator, anything exposing Forge Energy) — the Controller is the network's required power
     * hub, so it has to go get the power itself rather than waiting for something to push it in.
     */
    private void pullFromNeighbors() {
        for (Direction dir : Direction.values()) {
            int roomLeft = energyStorage.receiveEnergy(MAX_TRANSFER, true);
            if (roomLeft <= 0) {
                return;
            }
            BlockEntity neighborBE = level.getBlockEntity(worldPosition.relative(dir));
            if (neighborBE == null) {
                continue;
            }
            IEnergyStorage neighborEnergy = neighborBE.getCapability(ForgeCapabilities.ENERGY, dir.getOpposite()).resolve().orElse(null);
            if (neighborEnergy == null) {
                continue;
            }
            int simulated = neighborEnergy.extractEnergy(roomLeft, true);
            if (simulated <= 0) {
                continue;
            }
            int extracted = neighborEnergy.extractEnergy(simulated, false);
            if (extracted > 0) {
                energyStorage.receiveEnergy(extracted, false);
            }
        }
    }

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getCapacity() {
        return CAPACITY;
    }

    @Override
    @Nonnull
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCapability.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCapability.invalidate();
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putInt("Energy", energyStorage.getEnergyStored());
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        energyStorage.setEnergy(tag.getInt("Energy"));
    }

    /** Adds a direct setter so loading saved NBT isn't limited by the capability's per-tick transfer cap. */
    private static final class ControllerEnergyStorage extends EnergyStorage {
        ControllerEnergyStorage(int capacity, int maxTransfer) {
            super(capacity, maxTransfer, maxTransfer);
        }

        void setEnergy(int amount) {
            energy = Math.max(0, Math.min(capacity, amount));
        }
    }
}
