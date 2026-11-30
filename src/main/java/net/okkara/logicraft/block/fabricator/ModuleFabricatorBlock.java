package net.okkara.logicraft.block.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.fabricator.ModuleFabricatorBlockEntity;

import javax.annotation.Nullable;

/** Builds pipe modules — see {@code ModuleFabricatorBlockEntity}. Only buildable via a {@link PipeFabricatorBlock}. */
public class ModuleFabricatorBlock extends Block implements EntityBlock {

    public ModuleFabricatorBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ModuleFabricatorBlockEntity(pos, state);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ModuleFabricatorBlockEntity fabricator
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(fabricator, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof ModuleFabricatorBlockEntity fabricator) {
                Containers.dropContents(level, pos, fabricator.grid());
                Containers.dropContents(level, pos, fabricator.output());
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ModuleFabricatorBlockEntity fabricator) {
            fabricator.onNeighborRedstoneChanged();
        }
    }
}
