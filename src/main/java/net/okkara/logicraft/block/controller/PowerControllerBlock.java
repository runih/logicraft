package net.okkara.logicraft.block.controller;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.controller.PowerControllerBlockEntity;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * The RF intake/buffer point for a logistics network: accepts power from any Forge Energy source
 * on any side and holds a small buffer, with an in-world gauge showing roughly how full it is.
 * Works with any RF producer, not just the LogiDynamo — matches LogiCraft's general RF design.
 */
public class PowerControllerBlock extends Block implements EntityBlock {

    public static final int MAX_CHARGE = 24;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, MAX_CHARGE);

    /**
     * How much free item storage the network(s) this Controller feeds have left, on the same 0-24
     * scale as {@link #CHARGE} (excluding the Improved Crafting Grid's buffer — see {@link
     * net.okkara.logicraft.logistics.LogisticsNetwork#storageStats}) — the second in-world bar,
     * same treatment as the power one. The blockstate is "multipart" specifically so these two
     * bars can be driven by independent conditions (one model layer picked by {@code charge},
     * a separate one picked by {@code storage_level}) instead of needing a model for every
     * combination of the two.
     */
    public static final IntegerProperty STORAGE_LEVEL = IntegerProperty.create("storage_level", 0, MAX_CHARGE);

    public PowerControllerBlock(BlockBehaviour.Properties properties) {
        super(properties);
        BlockState state = defaultBlockState().setValue(CHARGE, 0).setValue(STORAGE_LEVEL, 0);
        for (Direction dir : Direction.values()) {
            state = state.setValue(PipeBlock.propertyFor(dir), false);
        }
        registerDefaultState(state);
    }

    /**
     * One flag per side, true where a pipe is plugged into this Controller (that pipe's own
     * {@code power_socket} points back at it) — drives the port collar in the model so the pipe
     * looks like it continues into the block.
     */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE, STORAGE_LEVEL);
        for (Direction dir : Direction.values()) {
            builder.add(PipeBlock.propertyFor(dir));
        }
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.values()) {
            BlockState neighbor = context.getLevel().getBlockState(context.getClickedPos().relative(dir));
            state = state.setValue(PipeBlock.propertyFor(dir), isPipePluggedIn(context.getLevel(), context.getClickedPos().relative(dir), neighbor, dir));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(PipeBlock.propertyFor(direction), isPipePluggedIn(level, neighborPos, neighborState, direction));
    }

    private static boolean isPipePluggedIn(BlockGetter level, BlockPos neighborPos, BlockState neighbor, Direction towardNeighbor) {
        if (!(neighbor.getBlock() instanceof PipeBlock pipe)) {
            return false;
        }
        if (neighbor.hasProperty(PipeBlock.POWER_SOCKET)) {
            return pipe.supportsControllerAttachment()
                    && neighbor.getValue(PipeBlock.POWER_SOCKET) == PipeBlock.Socket.fromDirection(towardNeighbor.getOpposite());
        }
        return level.getBlockEntity(neighborPos) instanceof ModularPipeBlockEntity modular
                && modular.powerSide() == towardNeighbor.getOpposite();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PowerControllerBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.POWER_CONTROLLER.get()
                ? (lvl, pos, st, be) -> ((PowerControllerBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PowerControllerBlockEntity controller
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(controller, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        notifyAdjacentPipes(level, pos);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            notifyAdjacentPipes(level, pos);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    /**
     * A freshly (de)spawned Controller doesn't move or re-trigger its neighbors' own placement
     * events, so nothing else would tell an already-placed adjacent pipe's network to rescan for
     * it — only the pipe side normally notices a Controller, and only at the pipe's own placement
     * time. Pushing the rebuild from this side covers "pipe placed first, Controller added later."
     */
    private static void notifyAdjacentPipes(Level level, BlockPos pos) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = pos.relative(dir);
            if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
                LogisticsNetworkManager.get(serverLevel).onTopologyChanged(neighborPos);
            }
        }
    }
}
