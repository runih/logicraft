package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.block.pipe.FluidPipeBlock;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Fluid endpoint of the network. Attaches to a tank (anything with a fluid handler) instead of an
 * inventory. The Extractor role seals a bucket of the tank's fluid into an empty Fluid Capsule taken
 * from the network's stock and sends it off; the Outlet role is the only place a filled capsule is
 * ever delivered, and empties it into its tank. Capsules never go to item destinations and items never
 * go to fluid pipes, see {@link PipeTransferLogic}.
 */
public class FluidPipeBlockEntity extends RoutingPipeBlockEntity {

    private static final int EXTRACT_INTERVAL_TICKS = 10;

    private final FluidPipeBlock.Role role;
    private int cooldown;

    public FluidPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FLUID_PIPE.get(), pos, state);
        this.role = ((FluidPipeBlock) state.getBlock()).role();
    }

    public FluidPipeBlock.Role role() {
        return role;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(FluidPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);

        if (--cooldown > 0) {
            return;
        }
        cooldown = EXTRACT_INTERVAL_TICKS;
        IFluidHandler tank = currentFluidHandler();
        ChemicalPort chemicals = currentChemicalPort();
        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        boolean moved = false;
        if (tank != null) {
            moved = role == FluidPipeBlock.Role.EXTRACTOR
                    ? PipeTransferLogic.tryExtractFluid(worldPosition, tank, network, fluid -> true)
                    : PipeTransferLogic.tryPullFluid(worldPosition, tank, network, fluid -> true);
        }
        if (!moved && chemicals != null) {
            if (role == FluidPipeBlock.Role.EXTRACTOR) {
                PipeTransferLogic.tryExtractChemical(worldPosition, chemicals, network, id -> true);
            } else {
                PipeTransferLogic.tryPullChemical(worldPosition, chemicals, network, id -> true);
            }
        }
    }

    /** Capsules arrive through the usual item delivery path, which sees the tank as a one-slot capsule sink. */
    @Nullable
    @Override
    public IItemHandler currentInventory() {
        IFluidHandler tank = currentFluidHandler();
        ChemicalPort chemicals = currentChemicalPort();
        return tank == null && chemicals == null ? null : new FluidCapsuleInventory(tank, fluid -> true, chemicals, id -> true);
    }

    @Override
    protected boolean hasInventory(Direction dir) {
        if (level == null) {
            return false;
        }
        BlockPos neighborPos = worldPosition.relative(dir);
        if (blocksLink(dir) || level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
            return false;
        }
        return level.getCapability(Capabilities.FluidHandler.BLOCK, neighborPos, dir.getOpposite()) != null
                || ChemicalPorts.at(level, neighborPos, dir.getOpposite()) != null;
    }

    @Override
    public boolean actsAsBasicEndpoint() {
        return role == FluidPipeBlock.Role.OUTLET;
    }

    @Override
    public boolean handlesFluidCapsules() {
        return role == FluidPipeBlock.Role.OUTLET;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }
}
