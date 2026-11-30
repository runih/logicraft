package net.okkara.logicraft.block.pipe;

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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.pipe.WithdrawPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Never attaches to a Controller — it's a terminal, not a power endpoint. Right-click with an
 * empty hand opens a searchable view of everything the network's Supply pipes hold, lets the
 * player pick an item and a quantity, and withdraws it: straight into an attached inventory if
 * this pipe has one (same single-inventory-side mechanism as Request/Supply), otherwise dropped
 * in the world at this pipe — see {@code PipeItemTransit#complete} for the destination logic.
 */
public class WithdrawPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final PipeTier tier;

    public WithdrawPipeBlock(BlockBehaviour.Properties properties, PipeTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public String facadeModelPrefix() {
        return "withdraw_pipe";
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Override
    public boolean supportsPriority() {
        return true;
    }

    /**
     * Bypasses Connection/Routing's own rendering-only properties — see {@link
     * PipeBlock#addCoreStateProperties}. The socket facade is block-entity-driven, not a
     * blockstate property — see {@link net.okkara.logicraft.client.PowerConduitRenderer} — to
     * avoid multiplying this block's state count across all four tiers.
     */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WithdrawPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.WITHDRAW_PIPE.get()
                ? (lvl, pos, st, be) -> ((WithdrawPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof WithdrawPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, pos);
            pipe.sendInventorySnapshot(serverPlayer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
