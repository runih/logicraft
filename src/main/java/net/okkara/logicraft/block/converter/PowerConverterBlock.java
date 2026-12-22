package net.okkara.logicraft.block.converter;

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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.converter.PowerConverterBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Turns RF from any adjacent source into power the pipe network can carry. Conductive pipes
 * touching it relay that power to every Modular Pipe holding a Power module paired with this block.
 */
public class PowerConverterBlock extends Block implements EntityBlock {

    /** Lit while RF is actually being delivered into the pipes. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    public PowerConverterBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(ACTIVE, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ACTIVE);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PowerConverterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.POWER_CONVERTER.get()
                ? (lvl, pos, st, be) -> ((PowerConverterBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PowerConverterBlockEntity converter
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(converter, buf -> {
                buf.writeBlockPos(pos);
                buf.writeUUID(converter.linkId());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && !level.isClientSide
                && level.getBlockEntity(pos) instanceof PowerConverterBlockEntity converter) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, converter.moduleSlot().getStackInSlot(0));
            for (int i = 0; i < converter.upgradeSlots().getSlots(); i++) {
                Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, converter.upgradeSlots().getStackInSlot(i));
            }
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, converter.chargeSlot().getStackInSlot(0));
            converter.releasePipes();
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
