package net.okkara.logiflow.integration.create;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders Create's own spinning shaft model on top of the dynamo, reusing Create's rotation math
 * ({@link KineticBlockEntityRenderer}) so the shaft visibly turns in sync with the kinetic
 * network's current speed — the same mechanism Create's own shaft-bearing blocks use.
 */
public class CreateDynamoRenderer extends KineticBlockEntityRenderer<CreateDynamoBlockEntity> {

    public CreateDynamoRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected BlockState getRenderedBlockState(CreateDynamoBlockEntity blockEntity) {
        Direction.Axis axis = blockEntity.getBlockState().getValue(CreateDynamoBlock.FACING).getAxis();
        return AllBlocks.SHAFT.getDefaultState().setValue(RotatedPillarKineticBlock.AXIS, axis);
    }
}
