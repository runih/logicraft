package net.okkara.logiflow.block.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.okkara.logiflow.blockentity.pipe.ConnectionPipeBlockEntity;
import net.okkara.logiflow.registry.ModBlockEntities;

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

    public ConnectionPipeBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(CONNECTED, false));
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
    public boolean routesDeterministically() {
        return false;
    }

    @Override
    public boolean supportsPriority() {
        return false;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(CONNECTED);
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
