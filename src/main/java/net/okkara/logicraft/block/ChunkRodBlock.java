package net.okkara.logicraft.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.menu.ChunkRodMenu;
import net.minecraft.world.entity.player.Player;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.chunk.ChunkRodLoading;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** A rod that lights up the borders of the chunk it stands in. Right-click cycles what it shows. */
public class ChunkRodBlock extends Block implements EntityBlock {

    private static final VoxelShape SHAPE = Shapes.or(
            Block.box(4, 0, 4, 12, 2, 12),
            Block.box(7, 2, 7, 9, 13, 9),
            Block.box(6, 13, 6, 10, 16, 10));

    public ChunkRodBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Refuses to be placed in a chunk that already has a rod. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        boolean taken = level.getChunkAt(pos).getBlockEntities().entrySet().stream()
                .anyMatch(entry -> !entry.getKey().equals(pos) && entry.getValue() instanceof ChunkRodBlockEntity);
        if (taken) {
            if (context.getPlayer() != null) {
                context.getPlayer().displayClientMessage(Component.translatable("message.logicraft.chunk_rod.exists"), true);
            }
            return null;
        }
        return defaultBlockState();
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChunkRodBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == ModBlockEntities.CHUNK_ROD.get()
                ? (lvl, pos, st, be) -> ((ChunkRodBlockEntity) be).serverTick()
                : null;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, block, fromPos, isMoving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ChunkRodBlockEntity rod) {
            rod.updateForceLoading();
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel serverLevel) {
            ChunkRodLoading.set(serverLevel, pos, false);
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    /** A Remote Key Card in hand opens the dimension link window; plain clicks keep cycling the display. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof RemoteKeyCardItem)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (player instanceof ServerPlayer serverPlayer && level.getBlockEntity(pos) instanceof ChunkRodBlockEntity rod) {
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, who) -> new ChunkRodMenu(id, inventory, rod),
                    Component.translatable("block.logicraft.chunk_rod")), buf -> buf.writeBlockPos(pos));
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ChunkRodBlockEntity rod) {
            if (player.isShiftKeyDown()) {
                rod.cyclePanelSide();
                player.displayClientMessage(Component.translatable("message.logicraft.chunk_rod.side." + rod.panelSide()), true);
            } else {
                rod.cycleMode();
                player.displayClientMessage(Component.translatable("message.logicraft.chunk_rod.mode." + rod.mode()), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
