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
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;

import javax.annotation.Nullable;

/** Turns blocks into facades — see {@link FacadeFabricatorBlockEntity}. */
public class FacadeFabricatorBlock extends Block implements EntityBlock {

    public FacadeFabricatorBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FacadeFabricatorBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return FacadeFabricatorBlockEntity.serverTicker(level, type);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FacadeFabricatorBlockEntity fabricator
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(fabricator, buf -> buf.writeBlockPos(pos));
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof FacadeFabricatorBlockEntity fabricator) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fabricator.inputSlot().getStackInSlot(0));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fabricator.plugSlot().getStackInSlot(0));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fabricator.trimSlot().getStackInSlot(0));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fabricator.outputSlot().getStackInSlot(0));
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), fabricator.craftingStack());
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }
}
