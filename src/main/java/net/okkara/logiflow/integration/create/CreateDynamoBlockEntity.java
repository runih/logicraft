package net.okkara.logiflow.integration.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.okkara.logiflow.LogiFlowMod;

import javax.annotation.Nullable;

public class CreateDynamoBlockEntity extends KineticBlockEntity {

    // RF generated per RPM of network speed. Tunable; a future config/tier pass can expose this
    // the same way the rest of LogiFlow's RF costs are tunable.
    private static final float RF_PER_RPM = 2.0f;
    private static final int ENERGY_CAPACITY = 8_000; // same buffer size as the Power Controller
    private static final int DEBUG_LOG_INTERVAL_TICKS = 20;

    private final DynamoEnergyStorage energyStorage = new DynamoEnergyStorage(ENERGY_CAPACITY);
    private final LazyOptional<IEnergyStorage> energyCapability = LazyOptional.of(() -> energyStorage);
    private int debugLogCooldown;
    private int lastRfPerTick;

    public CreateDynamoBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public CreateDynamoBlockEntity(BlockPos pos, BlockState state) {
        this(CreateDynamoContent.CREATE_DYNAMO_BLOCK_ENTITY.get(), pos, state);
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) {
            return;
        }

        float speed = Math.abs(getSpeed());
        int rfPerTick = Math.round(speed * RF_PER_RPM);
        lastRfPerTick = rfPerTick;
        boolean producing = rfPerTick > 0;
        if (producing) {
            energyStorage.generate(rfPerTick);
        }

        int charge = Math.min(CreateDynamoBlock.MAX_CHARGE,
                energyStorage.getEnergyStored() * CreateDynamoBlock.MAX_CHARGE / ENERGY_CAPACITY);
        BlockState state = getBlockState();
        if (state.getValue(CreateDynamoBlock.LIT) != producing || state.getValue(CreateDynamoBlock.CHARGE) != charge) {
            level.setBlockAndUpdate(worldPosition,
                    state.setValue(CreateDynamoBlock.LIT, producing).setValue(CreateDynamoBlock.CHARGE, charge));
        }

        if (--debugLogCooldown <= 0) {
            debugLogCooldown = DEBUG_LOG_INTERVAL_TICKS;
            if (speed > 0) {
                LogiFlowMod.LOGGER.debug("Create Dynamo at {}: {} RPM -> {} RF/t, buffer {}/{}",
                        getBlockPos(), speed, rfPerTick, energyStorage.getEnergyStored(), ENERGY_CAPACITY);
            }
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (cap == ForgeCapabilities.ENERGY && (side == null || side == getOutputFace())) {
            return energyCapability.cast();
        }
        return super.getCapability(cap, side);
    }

    private Direction getOutputFace() {
        return getBlockState().getValue(CreateDynamoBlock.FACING).getOpposite();
    }

    public int currentRfPerTick() {
        return lastRfPerTick;
    }

    public int getEnergyStored() {
        return energyStorage.getEnergyStored();
    }

    public int getCapacity() {
        return ENERGY_CAPACITY;
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCapability.invalidate();
    }
}
