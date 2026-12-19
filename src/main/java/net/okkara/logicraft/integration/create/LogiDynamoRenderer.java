package net.okkara.logicraft.integration.create;

import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Renders Create's own spinning shaft model on top of the dynamo, reusing Create's rotation math
 * ({@link KineticBlockEntityRenderer}) so the shaft visibly turns in sync with the kinetic
 * network's current speed — the same mechanism Create's own shaft-bearing blocks use. Looks the
 * shaft block up by its vanilla registry id rather than through Create's own {@code AllBlocks}
 * (a Registrate-backed accessor) — Registrate isn't on this mod's classpath.
 */
public class LogiDynamoRenderer extends KineticBlockEntityRenderer<LogiDynamoBlockEntity> {

    private static final ResourceLocation SHAFT_ID = ResourceLocation.fromNamespaceAndPath("create", "shaft");

    public LogiDynamoRenderer(BlockEntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    protected BlockState getRenderedBlockState(LogiDynamoBlockEntity blockEntity) {
        Direction.Axis axis = blockEntity.getBlockState().getValue(LogiDynamoBlock.FACING).getAxis();
        return BuiltInRegistries.BLOCK.get(SHAFT_ID).defaultBlockState().setValue(RotatedPillarKineticBlock.AXIS, axis);
    }
}
