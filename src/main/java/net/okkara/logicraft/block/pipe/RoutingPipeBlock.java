package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.PowerUpgradeItem;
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
import net.okkara.logicraft.blockentity.pipe.RoutingPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A relay pipe that links only to other pipes, same as a {@link ConnectionPipeBlock} — but unlike
 * one, it's trusted at a junction: it always looks up the real route to an item's destination
 * instead of picking blind, as long as it currently has power. Out of range of any relay (see
 * {@link net.okkara.logicraft.config.LogiCraftConfig#maxConnectionPipeRun()}), it shows unpowered and
 * refuses to forward anything at all.
 *
 * <p>Base of every functional pipe type — the shared GUI (routing table, priority, pass-through
 * counter, Power Upgrade slot) every "smart" pipe shows comes from here.
 */
public class RoutingPipeBlock extends ConnectionPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    public RoutingPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        // Only when this is a bare Routing pipe: every functional pipe built on it overrides
        // createBlockStateDefinition to skip this rendering-only property too — see
        // PipeBlock#addCoreStateProperties — so its actual state definition never has it, even
        // though this constructor still runs for it via the super() chain.
        BlockState state = defaultBlockState();
        if (state.hasProperty(POWERED)) {
            state = state.setValue(POWERED, false);
        }
        registerDefaultState(state);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return false;
    }

    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    @Override
    public boolean supportsPriority() {
        return false;
    }

    /** Unlike a bare Connection pipe, Routing is trusted to look up the real route at a junction. */
    @Override
    public boolean routesDeterministically() {
        return true;
    }

    /**
     * Unlike a bare Connection pipe, Routing only conducts RF once upgraded (a block-entity flag),
     * so it can't promise a power arm from blockstate alone.
     */
    @Override
    protected boolean linksToPowerConverter() {
        return false;
    }

    /** Routing is a smart pipe, not a bare Connection relay — see {@link PipeBlock#isBareConnectionPipe}. */
    @Override
    public boolean isBareConnectionPipe() {
        return false;
    }

    /** Bypasses {@link ConnectionPipeBlock}'s own rendering-only properties — see {@link PipeBlock#addCoreStateProperties}. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RoutingPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.ROUTING_PIPE.get()
                ? (lvl, pos, st, be) -> ((RoutingPipeBlockEntity) be).tick()
                : null;
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof PowerUpgradeItem) || !(level.getBlockEntity(pos) instanceof RoutingPipeBlockEntity pipe)
                || !pipe.upgradeSlot().getStackInSlot(0).isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            pipe.upgradeSlot().setStackInSlot(0, stack.copyWithCount(1));
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RoutingPipeBlockEntity pipe
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(pipe, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
