package net.okkara.logicraft.block.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logicraft.blockentity.crafting.AutocrafterOutputMode;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A standalone, single-recipe auto-crafter — see {@link AutocrafterBlockEntity} for the actual
 * crafting/ejection logic. The bottom face is always the output — a finished craft falls out from
 * underneath the block when nothing catches it, regardless of orientation (see {@link
 * AutocrafterBlockEntity#ejectResult}) — so {@link #FACING} (the one face meant to carry a Crafting
 * Pipe or Crafting Module; that's where {@code ModCapabilities} exposes this block's item handler)
 * is restricted to the five directions that aren't {@code DOWN}. Every other face is plain, opaque
 * casing both visually (see the blockstate/model) and functionally — nothing can attach there —
 * while the four faces that are neither the input nor the bottom render as glass, showing the
 * crafting grid inside (see {@code AutocrafterRenderer}).
 */
public class AutocrafterBlock extends Block implements EntityBlock {

    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public AutocrafterBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getNearestLookingDirection().getOpposite();
        return defaultBlockState().setValue(FACING, facing == Direction.DOWN ? Direction.UP : facing);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AutocrafterBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlockEntities.AUTOCRAFTER.get()
                ? (lvl, pos, st, be) -> {
                    AutocrafterBlockEntity autocrafter = (AutocrafterBlockEntity) be;
                    autocrafter.serverTick();
                    autocrafter.tickRedstone();
                }
                : null;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @Nullable Direction direction) {
        return direction != null && level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter && autocrafter.hasRedstoneUpgrade();
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter ? autocrafter.redstoneOutput() : 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getSignal(state, level, pos, direction);
    }

    /**
     * A plain right-click opens the GUI, unless the output mode is {@code COLLECT}, in which case
     * it instead crafts once and hands the result straight to the player — see
     * {@link AutocrafterBlockEntity#tryManualCollect}. Shift-right-click always opens the GUI
     * either way, since the mode button itself only lives inside it.
     */
    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter
                && player instanceof ServerPlayer serverPlayer) {
            if (!player.isShiftKeyDown() && autocrafter.outputMode() == AutocrafterOutputMode.COLLECT) {
                autocrafter.tryManualCollect(serverPlayer);
            } else {
                serverPlayer.openMenu(autocrafter, buf -> buf.writeBlockPos(pos));
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter) {
                Containers.dropContents(level, pos, autocrafter.grid());
                for (ItemStack stack : autocrafter.upgradeContents()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, stack);
                }
                if (!level.isClientSide) {
                    autocrafter.stopRedstone();
                }
                if (!autocrafter.outputStack().isEmpty()) {
                    Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, autocrafter.outputStack());
                }
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }
}
