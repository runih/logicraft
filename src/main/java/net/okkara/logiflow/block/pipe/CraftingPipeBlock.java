package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logiflow.blockentity.pipe.CraftingPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to an Improved Crafting Grid or a Fabricator and unlocks their network side: without
 * one attached, both blocks still work exactly as they always have (manual placement,
 * manual/redstone-triggered crafting) — see {@code CraftingPipeBlockEntity}.
 */
public class CraftingPipeBlock extends PipeBlock {

    public CraftingPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CONNECTION_STATUS, 0).setValue(SOCKET, Socket.NONE).setValue(SOCKET_EXTENDED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTION_STATUS, SOCKET, SOCKET_EXTENDED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CraftingPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.CRAFTING_PIPE.get()
                ? (lvl, pos, st, be) -> ((CraftingPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = super.useWithoutItem(state, level, pos, player, hit);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof CraftingPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
