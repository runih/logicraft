package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.blockentity.pipe.TerminusPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** The overflow pipe: see {@link TerminusPipeBlockEntity}. Everything else works like a Basic pipe. */
public class TerminusPipeBlock extends BasicPipeBlock {

    public TerminusPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public String facadeModelPrefix() {
        return "terminus_pipe";
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TerminusPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.TERMINUS_PIPE.get()
                ? (lvl, pos, st, be) -> ((TerminusPipeBlockEntity) be).tick()
                : null;
    }
}
