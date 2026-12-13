package net.okkara.logicraft.block.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;
import net.okkara.logicraft.item.storage.StorageCardItem;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A modular chest. Blocks placed against each other join into one big wall: the {@code north}..{@code down}
 * flags (world directions, not rotated by {@link #FACING}) are true where another vault touches, and the
 * model drops the glass, posts and plates that would sit between them.
 */
public class StorageVaultBlock extends Block implements EntityBlock {

    public static final int MAX_FILL = 12;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    /** 0 means no memory card, otherwise the card's tier. */
    public static final IntegerProperty CARD = IntegerProperty.create("card", 0, StorageCardItem.MAX_TIER);
    public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, MAX_FILL);

    private static final Map<Direction, BooleanProperty> LINKS = Map.of(
            Direction.NORTH, BlockStateProperties.NORTH,
            Direction.EAST, BlockStateProperties.EAST,
            Direction.SOUTH, BlockStateProperties.SOUTH,
            Direction.WEST, BlockStateProperties.WEST,
            Direction.UP, BlockStateProperties.UP,
            Direction.DOWN, BlockStateProperties.DOWN);

    public StorageVaultBlock(BlockBehaviour.Properties properties) {
        super(properties);
        BlockState state = defaultBlockState().setValue(FACING, Direction.NORTH).setValue(CARD, 0).setValue(FILL, 0);
        for (BooleanProperty link : LINKS.values()) {
            state = state.setValue(link, false);
        }
        registerDefaultState(state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, CARD, FILL);
        LINKS.values().forEach(builder::add);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        for (Map.Entry<Direction, BooleanProperty> link : LINKS.entrySet()) {
            state = state.setValue(link.getValue(), context.getLevel().getBlockState(context.getClickedPos().relative(link.getKey())).is(this));
        }
        return state;
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(LINKS.get(direction), neighborState.is(this));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StorageVaultBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return !level.isClientSide && type == vaultType()
                ? (lvl, pos, st, be) -> ((StorageVaultBlockEntity) be).serverTick()
                : null;
    }

    /** The block entity type this block creates; a variant block overrides it together with {@link #newBlockEntity}. */
    protected BlockEntityType<? extends StorageVaultBlockEntity> vaultType() {
        return ModBlockEntities.STORAGE_VAULT.get();
    }

    /** Right-clicking with a card installs it (returning a replaced one), if the vault can still hold what's in it. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof StorageCardItem) || !(level.getBlockEntity(pos) instanceof StorageVaultBlockEntity vault)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SUCCESS;
        }
        ItemStack previous = vault.card();
        vault.setCard(stack);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        if (!previous.isEmpty() && !player.getInventory().add(previous)) {
            player.drop(previous, false);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StorageVaultBlockEntity vault
                && player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(vault, pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    /** A broken vault drops itself and its card; the items stay on the card. */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = new ArrayList<>();
        drops.add(new ItemStack(this));
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof StorageVaultBlockEntity vault && !vault.card().isEmpty()) {
            drops.add(vault.card().copy());
        }
        return drops;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof StorageVaultBlockEntity vault && vault.capacity() > 0 && vault.usedSlots() > 0) {
            return 1 + vault.usedSlots() * 14 / vault.capacity();
        }
        return 0;
    }
}
