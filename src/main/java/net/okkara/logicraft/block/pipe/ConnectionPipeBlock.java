package net.okkara.logicraft.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.okkara.logicraft.blockentity.pipe.ConnectionPipeBlockEntity;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A pure relay pipe: links only to other pipes, never to an inventory, and carries no power
 * indication of its own — only a {@link RoutingPipeBlock} shows that. At an actual junction (3+
 * live links) it has no idea which way an item should go; a {@link RoutingPipeBlock} is needed
 * there to route reliably.
 */
public class ConnectionPipeBlock extends PipeBlock {

    /** Whether this pipe currently has at least one live link — purely cosmetic, no power tie-in. */
    public static final BooleanProperty CONNECTED = BooleanProperty.create("connected");

    /**
     * Whether this pipe is within power range of a powered source ({@code network.hasPowerAt});
     * drives the small link diode on each function-pipe arm. Declared only here — adding it to every pipe type
     * would double their (already large) block-state counts and exhaust the client's heap.
     */
    public static final BooleanProperty LINK_POWERED = BooleanProperty.create("link_powered");

    /** Per-arm flag: the neighbour on that side is a function pipe (not another Connection pipe) — only those arms get a diode. */
    public static final BooleanProperty FUNCTION_NORTH = BooleanProperty.create("fn_north");
    public static final BooleanProperty FUNCTION_EAST = BooleanProperty.create("fn_east");
    public static final BooleanProperty FUNCTION_SOUTH = BooleanProperty.create("fn_south");
    public static final BooleanProperty FUNCTION_WEST = BooleanProperty.create("fn_west");
    public static final BooleanProperty FUNCTION_UP = BooleanProperty.create("fn_up");
    public static final BooleanProperty FUNCTION_DOWN = BooleanProperty.create("fn_down");

    public static BooleanProperty functionPropertyFor(Direction direction) {
        return switch (direction) {
            case NORTH -> FUNCTION_NORTH;
            case EAST -> FUNCTION_EAST;
            case SOUTH -> FUNCTION_SOUTH;
            case WEST -> FUNCTION_WEST;
            case UP -> FUNCTION_UP;
            case DOWN -> FUNCTION_DOWN;
        };
    }

    public ConnectionPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        // Only when this is a bare Connection pipe: a subclass (Routing, and everything built on
        // it) overrides createBlockStateDefinition to skip these rendering-only properties — see
        // PipeBlock#addCoreStateProperties — so its actual state definition never has them, even
        // though this constructor still runs for it via the super() chain.
        BlockState state = defaultBlockState();
        if (state.hasProperty(CONNECTED)) {
            state = state.setValue(CONNECTED, false).setValue(LINK_POWERED, false);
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
    protected boolean linksToPowerConverter() {
        return true;
    }

    @Override
    protected boolean linksToRedstoneLink() {
        return true;
    }

    @Override
    public boolean routesDeterministically() {
        return false;
    }

    @Override
    public boolean isBareConnectionPipe() {
        return true;
    }

    @Override
    public boolean supportsPriority() {
        return false;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTED, LINK_POWERED, FUNCTION_NORTH, FUNCTION_EAST, FUNCTION_SOUTH, FUNCTION_WEST, FUNCTION_UP, FUNCTION_DOWN);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConnectionPipeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return type == ModBlockEntities.CONNECTION_PIPE.get()
                ? (lvl, pos, st, be) -> ((ConnectionPipeBlockEntity) be).tick()
                : null;
    }
}
