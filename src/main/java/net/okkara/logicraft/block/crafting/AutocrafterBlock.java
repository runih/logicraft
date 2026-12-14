package net.okkara.logicraft.block.crafting;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.crafting.AutocrafterBlockEntity;
import net.okkara.logicraft.blockentity.crafting.AutocrafterOutputMode;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A standalone, single-recipe auto-crafter — see {@link AutocrafterBlockEntity} for the actual
 * crafting/ejection logic. The block is symmetrical: every face is glass, showing the crafting
 * grid inside (see {@code AutocrafterRenderer}), and every face can carry a Crafting Pipe or
 * Crafting Module — {@code ModCapabilities} exposes this block's item handler on all six sides —
 * so there's no blockstate and no "right way up". Only the recipe layout drawn inside has an
 * orientation, which is a turn count kept in the block entity and set from the GUI; a freshly
 * placed block starts out turned to read the right way up for whoever placed it.
 */
public class AutocrafterBlock extends Block implements EntityBlock {

    public AutocrafterBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (placer != null && level.getBlockEntity(pos) instanceof AutocrafterBlockEntity autocrafter) {
            autocrafter.setLayoutTurns(turnsFacing(placer.getDirection()));
        }
    }

    /** The turn count that puts the layout's top row furthest from someone looking along {@code viewDirection}. */
    private static int turnsFacing(Direction viewDirection) {
        return switch (viewDirection) {
            case WEST -> 1;
            case SOUTH -> 2;
            case EAST -> 3;
            default -> 0;
        };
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
