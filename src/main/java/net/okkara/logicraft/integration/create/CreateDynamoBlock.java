package net.okkara.logicraft.integration.create;

import com.simibubi.create.content.kinetics.base.DirectionalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** Optional Create integration: a kinetic block that turns rotation into RF. */
public class CreateDynamoBlock extends DirectionalKineticBlock implements IBE<CreateDynamoBlockEntity> {

    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final int MAX_CHARGE = 24;
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, MAX_CHARGE);

    public CreateDynamoBlock(BlockBehaviour.Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LIT, false).setValue(CHARGE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LIT, CHARGE);
    }

    @Override
    public Direction.Axis getRotationAxis(BlockState state) {
        return state.getValue(FACING).getAxis();
    }

    @Override
    public boolean hasShaftTowards(LevelReader world, BlockPos pos, BlockState state, Direction face) {
        // Shaft out of both ends, so dynamos placed in a row along their shaft axis turn each other
        // and each one adds its own stress impact to the shared network.
        return face.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public Class<CreateDynamoBlockEntity> getBlockEntityClass() {
        return CreateDynamoBlockEntity.class;
    }

    @Override
    public BlockEntityType<? extends CreateDynamoBlockEntity> getBlockEntityType() {
        return CreateDynamoContent.CREATE_DYNAMO_BLOCK_ENTITY.get();
    }
}
