package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.okkara.logicraft.block.converter.PowerConverterBlock;
import net.okkara.logicraft.blockentity.converter.PowerConverterBlockEntity;
import org.joml.Matrix4f;

/**
 * The Power Converter's heart: a translucent cube floating in the middle of its glass-and-iron
 * shell, tinted with the converter's colour, with a hair-thin line leading out of it towards each
 * pipe that is drawing power from it. The lines use the same look and pulse phase as the ones in
 * the pipes ({@link PowerConduitRenderer}), so a pulse leaving the cube carries straight on into the pipe.
 */
public class PowerConverterRenderer implements BlockEntityRenderer<PowerConverterBlockEntity> {

    private static final float CORE_HALF = 2F / 16F;
    private static final float CUBE_HALF = 3.5F / 16F;

    public PowerConverterRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(PowerConverterBlockEntity converter, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        if (converter.getLevel() == null) {
            return;
        }
        Matrix4f pose = poseStack.last().pose();
        int rgb = converter.colorRgb();
        float r = (rgb >> 16 & 0xFF) / 255F;
        float g = (rgb >> 8 & 0xFF) / 255F;
        float b = (rgb & 0xFF) / 255F;
        boolean flowing = converter.getBlockState().getValue(PowerConverterBlock.ACTIVE);
        PipePortRenderer.render(converter, partialTick, poseStack, bufferSource, packedLight, flowing, new float[]{r, g, b});
        float cubeDim = flowing ? 1F : PowerConduitRenderer.IDLE_BRIGHTNESS;

        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        // Lines first, then the cube's solid core, then the see-through shell, so each blends over what's inside it.
        int mask = converter.lineMask();
        int flowMask = converter.flowMask();
        for (Direction dir : Direction.values()) {
            int bit = 1 << dir.get3DDataValue();
            if ((mask & bit) != 0) {
                boolean armFlowing = (flowMask & bit) != 0;
                float dim = armFlowing ? 1F : PowerConduitRenderer.IDLE_BRIGHTNESS;
                float radius = armFlowing ? PowerConduitRenderer.LINE_RADIUS_FLOWING : PowerConduitRenderer.LINE_RADIUS;
                PowerConduitRenderer.armBox(solid, pose, dir, 0F, 0.5F, radius, r * dim, g * dim, b * dim, 1F);
            }
        }
        PowerConduitRenderer.box(solid, pose, 0.5F - CORE_HALF, 0.5F - CORE_HALF, 0.5F - CORE_HALF,
                0.5F + CORE_HALF, 0.5F + CORE_HALF, 0.5F + CORE_HALF, r * cubeDim, g * cubeDim, b * cubeDim, 0.9F);
        PowerConduitRenderer.box(solid, pose, 0.5F - CUBE_HALF, 0.5F - CUBE_HALF, 0.5F - CUBE_HALF,
                0.5F + CUBE_HALF, 0.5F + CUBE_HALF, 0.5F + CUBE_HALF, r, g, b, 0.3F);

        if (flowMask == 0) {
            return;
        }
        // Every pulse is "outgoing" here: it leaves the cube's centre exactly where the pipe's own
        // outgoing-arm pulse would be half a cycle later, so the two line up across the block boundary.
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        float time = (converter.getLevel().getGameTime() + partialTick) / PowerConduitRenderer.TICKS_PER_BLOCK;
        for (int pulse = 0; pulse < PowerConduitRenderer.PULSES_PER_BLOCK; pulse++) {
            float f = (time + pulse / PowerConduitRenderer.PULSES_PER_BLOCK) % 1F;
            if (f < 0.5F) {
                continue;
            }
            float centre = f - 0.5F;
            float from = Math.max(0F, centre - PowerConduitRenderer.PULSE_HALF_LENGTH);
            float to = Math.min(0.5F, centre + PowerConduitRenderer.PULSE_HALF_LENGTH);
            if (to <= from) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                if ((flowMask & (1 << dir.get3DDataValue())) != 0) {
                    PowerConduitRenderer.armBox(glow, pose, dir, from, to, PowerConduitRenderer.PULSE_RADIUS, r, g, b, 0.9F);
                }
            }
        }
    }
}
