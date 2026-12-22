package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.okkara.logicraft.block.converter.PowerConverterBlock;
import net.okkara.logicraft.block.redstone.RedstoneLinkBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.config.LogiCraftConfig;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Shared base for every LogiCraft pipe: a thin central post with an arm toward each side it's
 * actually linked on, rendered via vanilla's multipart blockstate system (same mechanism as
 * iron bars / glass panes / glow lichen — see the connection_pipe blockstate JSON).
 */
public abstract class PipeBlock extends Block implements EntityBlock {

    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    public static final BooleanProperty DOWN = BlockStateProperties.DOWN;

    /**
     * Shared connected/powered indicator for inventory-attaching pipe types (Request/Supply/
     * Modular — Connection pipes use their own simpler {@code POWERED} boolean instead, since they
     * have no inventory attachment to be "disconnected" from).
     * 0 = not attached to an inventory, 1 = attached but the network has no power, 2 = attached and powered.
     */
    public static final IntegerProperty CONNECTION_STATUS = IntegerProperty.create("connection_status", 0, 2);

    /**
     * Which single side (if any) is plugged into an inventory, for pipe types that support
     * inventory attachment. Lets the blockstate render a distinct "socket" model on that one arm
     * — chests and barrels aren't full-sized blocks, so a plain arm model leaves a visible gap at
     * their face; the socket model flares out slightly past the block face to visually bridge it.
     */
    public static final EnumProperty<Socket> SOCKET = EnumProperty.create("socket", Socket.class);

    /**
     * Whether the socket arm should use the extended connector — the one that reaches past this
     * block's own face to bridge the gap to an inset neighbor like a chest or a hopper — instead of
     * the flush connector that stays within this block and sits flat against a normal full-size
     * block. Set from {@link net.okkara.logicraft.config.LogiCraftConfig#isInsetBlock}, which checks
     * the neighbor's actual shape and an explicit config override list.
     */
    public static final BooleanProperty SOCKET_EXTENDED = BooleanProperty.create("socket_extended");

    /**
     * Which single side (if any) is adjacent to a Power Controller. Only declared by pipe types
     * where {@link #supportsControllerAttachment()} is true — currently Provider pipes only, so
     * power has to enter the network the same way items do. Drives a distinct "power socket" arm
     * model so the connection is visible, not just functional.
     */
    public static final EnumProperty<Socket> POWER_SOCKET = EnumProperty.create("power_socket", Socket.class);

    /** Same role as {@link #SOCKET_EXTENDED}, but for the power socket's own connector. */
    public static final BooleanProperty POWER_SOCKET_EXTENDED = BooleanProperty.create("power_socket_extended");

    public enum Socket implements StringRepresentable {
        NONE, NORTH, SOUTH, EAST, WEST, UP, DOWN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Socket fromDirection(@Nullable Direction direction) {
            if (direction == null) {
                return NONE;
            }
            return switch (direction) {
                case NORTH -> NORTH;
                case SOUTH -> SOUTH;
                case EAST -> EAST;
                case WEST -> WEST;
                case UP -> UP;
                case DOWN -> DOWN;
            };
        }
    }

    /** A Pipe Plug's footprint on each side, indexed by Direction data value. */
    private static final VoxelShape[] PLUG_SHAPES = {
            Block.box(6, 4.5, 6, 10, 6, 10),   // DOWN
            Block.box(6, 10, 6, 10, 11.5, 10), // UP
            Block.box(6, 6, 4.5, 10, 10, 6),   // NORTH
            Block.box(6, 6, 10, 10, 10, 11.5), // SOUTH
            Block.box(4.5, 6, 6, 6, 10, 10),   // WEST
            Block.box(10, 6, 6, 11.5, 10, 10), // EAST
    };
    /** A facade's panel on each side, indexed by Direction data value. */
    private static final VoxelShape[] FACADE_SHAPES = {
            Block.box(0, 0, 0, 16, 2, 16),   // DOWN
            Block.box(0, 14, 0, 16, 16, 16), // UP
            Block.box(0, 0, 0, 16, 16, 2),   // NORTH
            Block.box(0, 0, 14, 16, 16, 16), // SOUTH
            Block.box(0, 0, 0, 2, 16, 16),   // WEST
            Block.box(14, 0, 0, 16, 16, 16), // EAST
    };
    private static final VoxelShape CORE_SHAPE = Block.box(6, 6, 6, 10, 10, 10);
    private static final VoxelShape ARM_NORTH = Block.box(6, 6, 0, 10, 10, 6);
    private static final VoxelShape ARM_SOUTH = Block.box(6, 6, 10, 10, 10, 16);
    private static final VoxelShape ARM_WEST = Block.box(0, 6, 6, 6, 10, 10);
    private static final VoxelShape ARM_EAST = Block.box(10, 6, 6, 16, 10, 10);
    private static final VoxelShape ARM_UP = Block.box(6, 10, 6, 10, 16, 10);
    private static final VoxelShape ARM_DOWN = Block.box(6, 0, 6, 10, 6, 10);
    /** Core plus arms for every combination of connected sides, indexed by a six-bit side mask. */
    private static final VoxelShape[] BASE_SHAPES = buildBaseShapes();

    private static VoxelShape[] buildBaseShapes() {
        VoxelShape[] arms = {ARM_NORTH, ARM_SOUTH, ARM_EAST, ARM_WEST, ARM_UP, ARM_DOWN};
        VoxelShape[] shapes = new VoxelShape[64];
        for (int mask = 0; mask < shapes.length; mask++) {
            VoxelShape shape = CORE_SHAPE;
            for (int i = 0; i < arms.length; i++) {
                if ((mask & (1 << i)) != 0) shape = Shapes.or(shape, arms[i]);
            }
            shapes[mask] = shape.optimize();
        }
        return shapes;
    }

    protected PipeBlock(BlockBehaviour.Properties properties) {
        super(properties.dynamicShape());
        registerDefaultState(defaultBlockState()
                .setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false)
                .setValue(WEST, false).setValue(UP, false).setValue(DOWN, false));
    }

    /**
     * Whether the block at {@code neighborPos} should be treated as inset (a chest, a hopper, ...)
     * rather than a normal full-size block, for the purposes of picking the socket connector model:
     * either its block ID is explicitly listed in {@link LogiCraftConfig#INSET_BLOCKS}, or — the
     * common case — its actual collision shape simply doesn't present a full, flat face in the
     * direction of {@code faceTowardPipe}.
     */
    public static boolean neighborIsInset(BlockGetter level, BlockPos neighborPos, Direction faceTowardPipe) {
        BlockState neighborState = level.getBlockState(neighborPos);
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(neighborState.getBlock());
        if (id != null && LogiCraftConfig.isConfiguredInsetBlock(id.toString())) {
            return true;
        }
        return !Block.isFaceFull(neighborState.getShape(level, neighborPos), faceTowardPipe);
    }

    /** Whether this pipe type may attach directly to a plain inventory, not just another pipe. */
    public abstract boolean supportsInventoryAttachment();

    /**
     * Whether this pipe type always conducts RF, so it draws a normal arm towards an adjacent Power
     * Converter. Routing pipes only conduct with a Power Upgrade (a block-entity flag), so they
     * can't promise an arm from blockstate alone.
     */
    protected boolean linksToPowerConverter() {
        return false;
    }

    /** Whether this pipe type always carries redstone signals, so it draws an arm towards an adjacent Redstone Link. */
    protected boolean linksToRedstoneLink() {
        return false;
    }

    /** Whether this pipe type may attach directly to a Power Controller — Provider pipes only. */
    public abstract boolean supportsControllerAttachment();

    /** Whether the pipe at {@code pos} may be fed power by an adjacent Power Controller; a Modular Pipe decides by its modules, the rest by type. */
    public boolean attachesControllerAt(BlockGetter level, BlockPos pos) {
        return supportsControllerAttachment();
    }

    /**
     * Whether this pipe type can be trusted at a junction to look up the real route instead of
     * picking blind, and relays power past itself the same way a Routing pipe does. True for every
     * pipe type by default — every "smart" endpoint (Request/Supply/Extractor/Default/Withdraw) is
     * built from a Routing pipe and legitimately carries that same relay capability — only a bare
     * {@link ConnectionPipeBlock} overrides this to false, since it's pure dumb tubing with no idea
     * which way an item should go and nothing routing-pipe-like inside it. Looking up the route
     * never requires power at the pipe doing the looking-up — power is only ever spent once, when a
     * transfer first commits (see {@link net.okkara.logicraft.blockentity.pipe.PipeTransferLogic}) —
     * so an item already in flight can't be dropped by a momentary power flicker partway through.
     */
    public boolean routesDeterministically() {
        return true;
    }

    /**
     * Whether this pipe type has a priority a player can adjust (sneak + right-click) to prefer it
     * over other pipes of the same type competing for the same job. True by default — only
     * {@link ConnectionPipeBlock} and {@link RoutingPipeBlock} override this to false, since they're
     * relays rather than endpoints and have nothing to compete over.
     */
    public boolean supportsPriority() {
        return true;
    }

    /**
     * True only for a bare {@link ConnectionPipeBlock} — not {@link RoutingPipeBlock}, nor any
     * functional pipe built on it. Needed specifically because those now extend
     * {@code ConnectionPipeBlock} for behavioral reuse, so a plain {@code instanceof
     * ConnectionPipeBlock} check — written back when Connection was a leaf sibling, meaning "this
     * is specifically a dumb relay, as opposed to any smart pipe" — would now match every smart
     * pipe too. Anywhere that distinction matters (the function-pipe-neighbor diode flag, the
     * power-conduit lamps/diode rendering, the routing-table GUI's dumb-relay filter) should call
     * this instead of {@code instanceof}.
     */
    public boolean isBareConnectionPipe() {
        return false;
    }

    /**
     * The shared prefix this pipe's facade models are registered under — e.g. {@code
     * "supply_pipe"} for every tier of Supply pipe, since they all reuse the same model set.
     * {@code null} for pipe types with no socket facade or link-diode to draw (Connection, Routing).
     * Used by {@link net.okkara.logicraft.client.PowerConduitRenderer} to look up the standalone
     * models registered via {@code ModelEvent.RegisterAdditional} (see {@link
     * net.okkara.logicraft.client.LogiCraftClientSetup}) — those models are no longer reachable
     * through blockstate at all, since adding {@code SOCKET}/{@code SOCKET_EXTENDED}/{@code
     * CONNECTION_STATUS} back to blockstate is exactly what multiplied every tiered pipe's state
     * count ~42x and blew up client-side model baking.
     */
    @Nullable
    public String facadeModelPrefix() {
        return null;
    }

    /**
     * Sneak + right-click cycles this pipe's priority instead of whatever a plain right-click would
     * normally do, so it never conflicts with a pipe type's own GUI-opening {@code use()} override —
     * those call this directly (never {@code super.useWithoutItem(...)}, which would instead resolve
     * to whichever intermediate class in the chain — e.g. {@link RoutingPipeBlock} — overrides {@code
     * useWithoutItem} to open its own default menu, swallowing the click before it reaches the leaf's
     * own menu) and only proceed with their own logic once this returns {@link InteractionResult#PASS}.
     */
    protected final InteractionResult tryPriorityCycle(BlockState state, Level level, BlockPos pos, Player player) {
        if (supportsPriority() && player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            if (!level.isClientSide) {
                int newPriority = pipeBE.cyclePriority();
                player.displayClientMessage(Component.translatable("gui.logicraft.pipe.priority", newPriority), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return tryPriorityCycle(state, level, pos, player);
    }

    /**
     * Adds just the six directional link properties every pipe type needs. Deliberately NOT
     * reached via {@code super.createBlockStateDefinition(...)} chaining once the pipe class
     * hierarchy got deeper than one level — that chains through every ancestor's own override,
     * and {@link ConnectionPipeBlock} and {@link RoutingPipeBlock} each add several more
     * properties of their own, purely for their own rendering. A deep chain of "+N more
     * properties" compounds multiplicatively (each boolean doubles the state count), not
     * additively, so a pipe five classes deep would multiply in every ancestor's rendering-only
     * properties it has no use for — the exact "blew the heap building the permutation table"
     * failure {@link ProviderPipeBlock}'s own class doc already warns about, just reached through
     * the class hierarchy instead of a single block's own property count. Every concrete leaf
     * type calls this directly instead of its immediate superclass's override, and adds only its
     * own properties on top — so blockstate size always matches what that one leaf actually
     * renders, regardless of how deep its class sits in the Java hierarchy.
     */
    protected static void addCoreStateProperties(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP, DOWN);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        addCoreStateProperties(builder);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockGetter level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = defaultBlockState();
        for (Direction dir : Direction.values()) {
            state = state.setValue(propertyFor(dir), canLinkTowards(level, pos, dir));
        }
        return state;
    }

    @Override
    public BlockState updateShape(BlockState state, Direction direction, BlockState neighborState,
                                   LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        return state.setValue(propertyFor(direction), canLinkTowards(level, pos, direction));
    }

    /**
     * Pipe-to-pipe link eligibility, plus a direct inventory link for pipe types that support it
     * (Request/Supply/Modular) — Connection pipes never satisfy the inventory branch since
     * {@link #supportsInventoryAttachment()} is false for them — plus a direct Power Controller
     * link, restricted the same way via {@link #supportsControllerAttachment()} (Provider pipes
     * only): power has to enter the network through a Provider pipe, same as items do.
     */
    protected boolean canLinkTowards(BlockGetter level, BlockPos pos, Direction direction) {
        if (blocksLink(level, pos, direction)) {
            return false;
        }
        BlockPos neighborPos = pos.relative(direction);
        if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
            return !blocksLink(level, neighborPos, direction.getOpposite());
        }
        if (linksToPowerConverter() && level.getBlockState(neighborPos).getBlock() instanceof PowerConverterBlock) {
            return true;
        }
        if (linksToRedstoneLink() && level.getBlockState(neighborPos).getBlock() instanceof RedstoneLinkBlock) {
            return true;
        }
        // Capability lookups need the full Level, not just BlockGetter — but both call sites
        // (getStateForPlacement, updateShape) always pass a real Level/LevelAccessor at runtime.
        if (!(level instanceof Level realLevel)) {
            return false;
        }
        if (supportsInventoryAttachment()
                && realLevel.getCapability(Capabilities.ItemHandler.BLOCK, neighborPos, direction.getOpposite()) != null) {
            return true;
        }
        return attachesControllerAt(level, pos)
                && realLevel.getCapability(Capabilities.EnergyStorage.BLOCK, neighborPos, direction.getOpposite()) != null;
    }

    /** Whether the pipe at {@code pos} (if any) has a Pipe Plug or a sealing facade on {@code side}. */
    public static boolean blocksLink(BlockGetter level, BlockPos pos, Direction side) {
        return level.getBlockEntity(pos) instanceof PipeBlockEntity pipe && pipe.blocksLink(side);
    }

    /**
     * Re-derives every link of the pipe at {@code pos} from scratch — used after a Pipe Plug is
     * added or removed, since a plug lives in the block entity, not the blockstate, so no neighbour
     * update fires on its own.
     */
    public static void refreshLinks(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof PipeBlock pipeBlock)) {
            return;
        }
        BlockState updated = state;
        for (Direction dir : Direction.values()) {
            updated = updated.setValue(propertyFor(dir), pipeBlock.canLinkTowards(level, pos, dir));
        }
        if (updated != state) {
            level.setBlock(pos, updated, Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            pipeBE.recomputeInventoryAttachment();
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager.get(serverLevel).onPipeAdded(pos);
        }
        if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            pipeBE.recomputeInventoryAttachment();
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (state.getBlock() != newState.getBlock()) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
                pipeBE.dropPlugs(level, pos);
                pipeBE.dropFacades(level, pos);
                pipeBE.dropCraftBuffer(level, pos);
                pipeBE.dropContents(level, pos);
            }
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                LogisticsNetworkManager.get(serverLevel).onPipeRemoved(pos);
            }
            super.onRemove(state, level, pos, newState, isMoving);
        }
    }

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                 BlockPos neighborPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, isMoving);
        if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipeBE) {
            pipeBE.recomputeInventoryAttachment();
        }
    }

    public static BooleanProperty propertyFor(Direction direction) {
        return switch (direction) {
            case NORTH -> NORTH;
            case SOUTH -> SOUTH;
            case EAST -> EAST;
            case WEST -> WEST;
            case UP -> UP;
            case DOWN -> DOWN;
        };
    }

    /** A facade makes its whole side a solid face, so levers, buttons and the like can be mounted on it. */
    @Override
    protected VoxelShape getBlockSupportShape(BlockState state, BlockGetter level, BlockPos pos) {
        VoxelShape shape = Shapes.empty();
        if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
            for (Direction dir : Direction.values()) {
                if (pipe.facade(dir) != null) {
                    shape = Shapes.or(shape, FACADE_SHAPES[dir.get3DDataValue()]);
                }
            }
        }
        return shape;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = (state.getValue(NORTH) ? 1 : 0) | (state.getValue(SOUTH) ? 2 : 0)
                | (state.getValue(EAST) ? 4 : 0) | (state.getValue(WEST) ? 8 : 0)
                | (state.getValue(UP) ? 16 : 0) | (state.getValue(DOWN) ? 32 : 0);
        VoxelShape shape = BASE_SHAPES[mask];
        if (level.getBlockEntity(pos) instanceof PipeBlockEntity pipe) {
            for (Direction dir : Direction.values()) {
                if (pipe.isPlugged(dir)) {
                    shape = Shapes.or(shape, PLUG_SHAPES[dir.get3DDataValue()]);
                }
                if (pipe.facade(dir) != null) {
                    shape = Shapes.or(shape, FACADE_SHAPES[dir.get3DDataValue()]);
                }
            }
        }
        return shape;
    }
}
