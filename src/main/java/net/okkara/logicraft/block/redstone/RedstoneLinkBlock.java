package net.okkara.logicraft.block.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.block.ChunkRodBlock;
import net.okkara.logicraft.blockentity.redstone.RedstoneLinkBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Carries a redstone signal, level and all, through the pipe network. An Input link reads the
 * strongest signal around it; an Output link holding a Signal Key paired with that Input emits the
 * same level to its neighbours. The signal travels through conductive pipes touching the links.
 */
public class RedstoneLinkBlock extends Block implements EntityBlock {

    /** False = Input, true = Output. */
    public static final BooleanProperty OUTPUT = BooleanProperty.create("output");
    /** The signal level the link is reading (Input) or emitting (Output). */
    public static final IntegerProperty POWER = BlockStateProperties.POWER;

    public RedstoneLinkBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OUTPUT, false).setValue(POWER, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OUTPUT, POWER);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RedstoneLinkBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlockEntities.REDSTONE_LINK.get()
                ? (lvl, pos, st, be) -> ((RedstoneLinkBlockEntity) be).tick()
                : null;
    }

    /**
     * Whether a block beside an Input can actually make use of a relayed signal: anything with a redstone-driven state
     * (lit, powered, open, extended...) and the Chunk Rod. Plain blocks like dirt or stone don't, so no lightning goes there.
     */
    public static boolean usesSignal(BlockState state) {
        if (state.getBlock() instanceof ChunkRodBlock) {
            return true;
        }
        return state.hasProperty(BlockStateProperties.POWERED) || state.hasProperty(BlockStateProperties.LIT)
                || state.hasProperty(BlockStateProperties.TRIGGERED) || state.hasProperty(BlockStateProperties.EXTENDED)
                || state.hasProperty(BlockStateProperties.OPEN) || state.hasProperty(BlockStateProperties.POWER)
                || state.hasProperty(BlockStateProperties.ENABLED) || state.hasProperty(BlockStateProperties.UNSTABLE);
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return state.getValue(OUTPUT);
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (state.getValue(OUTPUT)) {
            return state.getValue(POWER);
        }
        // The signal reaches the block on the side opposite to the direction being asked about.
        return level.getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link ? link.signalTowards(direction.getOpposite()) : 0;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(link, buf -> {
                buf.writeBlockPos(pos);
                buf.writeUUID(link.linkId());
            });
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock() && !level.isClientSide
                && level.getBlockEntity(pos) instanceof RedstoneLinkBlockEntity link) {
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, link.keySlot().getStackInSlot(0));
            link.release();
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
