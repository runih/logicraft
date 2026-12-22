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
import net.okkara.logicraft.blockentity.pipe.ProviderPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to an inventory on every side it touches (unlike every other inventory-attaching pipe
 * type, which is limited to one) and makes all of their contents available for the network to
 * pull from via a combined view — see {@link ProviderPipeBlockEntity#currentInventory()}.
 *
 * <p>The item-socket facade is block-entity-driven, not a blockstate property — see {@link
 * net.okkara.logicraft.client.PowerConduitRenderer} — for the same reason {@link #POWER_SOCKET}
 * still is one: an earlier version gave every side its own independent socket property, which
 * multiplied this block's possible states past 1.9 million and blew the heap just building the
 * state permutation table at startup. {@link #POWERED} is the one cheap boolean kept in
 * blockstate, purely because light emission can only ever read blockstate.
 */
public class ProviderPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final PipeTier tier;

    public ProviderPipeBlock(BlockBehaviour.Properties properties, PipeTier tier) {
        super(properties);
        this.tier = tier;
        registerDefaultState(defaultBlockState()
                .setValue(POWERED, false)
                .setValue(POWER_SOCKET, Socket.NONE).setValue(POWER_SOCKET_EXTENDED, false));
    }

    public PipeTier tier() {
        return tier;
    }

    @Override
    public String facadeModelPrefix() {
        return "provider_pipe";
    }

    /** Bypasses Connection/Routing's own rendering-only properties — see {@link PipeBlock#addCoreStateProperties}. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED, POWER_SOCKET, POWER_SOCKET_EXTENDED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return true;
    }

    @Override
    public boolean supportsPriority() {
        return true;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ProviderPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.PROVIDER_PIPE.get()
                ? (lvl, pos, st, be) -> ((ProviderPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ProviderPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
