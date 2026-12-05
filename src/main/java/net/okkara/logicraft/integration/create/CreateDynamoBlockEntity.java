package net.okkara.logicraft.integration.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.config.LogiCraftConfig;

import javax.annotation.Nullable;

/** Block entity of the Create Dynamo: converts the rotation speed it receives into RF in its buffer. */
public class CreateDynamoBlockEntity extends KineticBlockEntity {

    private static final int ENERGY_CAPACITY = 8_000; // same buffer size as the Power Controller
    private static final int DEBUG_LOG_INTERVAL_TICKS = 20;

    private final DynamoEnergyStorage energyStorage = new DynamoEnergyStorage(ENERGY_CAPACITY);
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
        int rfPerTick = Math.round(speed * (float) LogiCraftConfig.rfPerRpm());
        lastRfPerTick = rfPerTick;
        boolean producing = rfPerTick > 0;
        if (producing) {
            energyStorage.generate(rfPerTick);
        }

        pushEnergy();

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
                LogiCraftMod.LOGGER.debug("Create Dynamo at {}: {} RPM -> {} RF/t, buffer {}/{}",
                        getBlockPos(), speed, rfPerTick, energyStorage.getEnergyStored(), ENERGY_CAPACITY);
            }
        }
    }

    /**
     * The energy capability provider registered for this block entity type (see {@code
     * CreateDynamoContent#registerCapabilities}) exposes this on every face, so a cable or machine
     * can find it wherever it touches the dynamo. Extract-only: nothing can push into it.
     */
    @Nullable
    public IEnergyStorage energyStorageForSide(@Nullable Direction side) {
        return energyStorage;
    }

    /** Offers the buffer to every adjacent energy acceptor (cables, cubes, batteries), since most of them never pull on their own. */
    private void pushEnergy() {
        for (Direction dir : Direction.values()) {
            if (energyStorage.getEnergyStored() <= 0) {
                return;
            }
            IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, worldPosition.relative(dir), dir.getOpposite());
            if (target == null || !target.canReceive()) {
                continue;
            }
            int offered = energyStorage.extractEnergy(energyStorage.getEnergyStored(), true);
            int accepted = target.receiveEnergy(offered, false);
            if (accepted > 0) {
                energyStorage.extractEnergy(accepted, false);
            }
        }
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
}
