package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.pipe.FluidPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** The Fluid Extractor and Fluid Outlet pipes: see {@link FluidPipeBlockEntity}. Both attach to a tank rather than an inventory. */
public class FluidPipeBlock extends BasicPipeBlock {

    public enum Role {
        EXTRACTOR,
        OUTLET
    }

    private final Role role;

    public FluidPipeBlock(BlockBehaviour.Properties properties, Role role) {
        super(properties);
        this.role = role;
    }

    public Role role() {
        return role;
    }

    @Override
    public String facadeModelPrefix() {
        return role == Role.EXTRACTOR ? "fluid_extractor_pipe" : "fluid_outlet_pipe";
    }

    /** No configuration screen: only the priority cycle. */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        return priorityResult != InteractionResult.PASS ? priorityResult : InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FluidPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.FLUID_PIPE.get()
                ? (lvl, pos, st, be) -> ((FluidPipeBlockEntity) be).tick()
                : null;
    }
}
