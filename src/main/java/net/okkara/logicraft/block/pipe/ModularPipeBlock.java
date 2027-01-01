package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.minecraft.world.level.BlockGetter;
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
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.item.module.ModuleType;
import net.okkara.logicraft.item.module.PipeModuleItem;

import javax.annotation.Nullable;

/**
 * One tier of Modular Pipe — a pipe with {@code moduleSlotCount} slots, each independently
 * running whatever {@link PipeModuleItem} is plugged into it, so a single block can combine
 * several basic pipe types' jobs at once (e.g. a Supply module and a Provider module together).
 * Right-clicking with a module in hand plugs it into the first empty slot; right-clicking with an
 * empty hand (or anything that isn't a module) opens the management GUI instead. The socket facade
 * and per-arm link-diode are block-entity-driven, not blockstate properties — see {@link
 * net.okkara.logicraft.client.PowerConduitRenderer} — to avoid multiplying this block's state count
 * across all four mk tiers. {@link #POWERED} is the one cheap boolean kept in blockstate, purely
 * because light emission can only ever read blockstate.
 */
public class ModularPipeBlock extends RoutingPipeBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.LIT;

    private final int moduleSlotCount;
    private final String facadeModelPrefix;

    public ModularPipeBlock(BlockBehaviour.Properties properties, int moduleSlotCount, String facadeModelPrefix) {
        super(properties);
        this.moduleSlotCount = moduleSlotCount;
        this.facadeModelPrefix = facadeModelPrefix;
        registerDefaultState(defaultBlockState().setValue(POWERED, false));
    }

    public int moduleSlotCount() {
        return moduleSlotCount;
    }

    @Override
    public String facadeModelPrefix() {
        return facadeModelPrefix;
    }

    /** Bypasses Connection/Routing's own rendering-only properties — see {@link PipeBlock#addCoreStateProperties}. */
    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
        builder.add(POWERED);
    }

    @Override
    public boolean supportsInventoryAttachment() {
        return true;
    }

    /** Static attachment stays off — the power-socket block-state pair is too costly here; see {@link #attachesControllerAt}. */
    @Override
    public boolean supportsControllerAttachment() {
        return false;
    }

    /**
     * A Modular Pipe takes power from an adjacent Power Controller only while it holds a Provider module,
     * like a Provider Pipe. Which side the controller is on lives in the block entity, not the blockstate,
     * since adding the power-socket properties multiplies the block's states and ran the client out of heap.
     */
    @Override
    public boolean attachesControllerAt(BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe && pipe.hasModule(ModuleType.PROVIDER);
    }

    @Override
    protected boolean linksToPowerConverter() {
        return true;
    }

    @Override
    public boolean supportsPriority() {
        return true;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    /** Redstone dust only connects on a side the pipe is actually powering. */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null && level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe && pipe.emittedTo(direction.getOpposite()) > 0;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe ? pipe.emittedTo(direction.getOpposite()) : 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ModularPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return (lvl, pos, st, be) -> {
            if (be instanceof ModularPipeBlockEntity modular) {
                modular.tick();
            }
        };
    }

    @Override
    public ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (supportsPriority() && player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            if (!level.isClientSide) {
                int newPriority = pipeBE.cyclePriority();
                player.displayClientMessage(Component.translatable("gui.logicraft.pipe.priority", newPriority), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe)
                || !(player instanceof ServerPlayer)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!(stack.getItem() instanceof PipeModuleItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (pipe.insertModule(stack)) {
            if (!player.isCreative()) {
                stack.shrink(1);
            }
        } else {
            player.displayClientMessage(Component.translatable("gui.logicraft.modular_pipe.no_empty_slot"), true);
        }
        return ItemInteractionResult.sidedSuccess(false);
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        InteractionResult priorityResult = tryPriorityCycle(state, level, pos, player);
        if (priorityResult != InteractionResult.PASS) {
            return priorityResult;
        }
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ModularPipeBlockEntity pipe)
                || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }

        serverPlayer.openMenu(pipe, buf -> buf.writeBlockPos(pos));
        return InteractionResult.sidedSuccess(false);
    }
}
