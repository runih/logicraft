package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeBlock;
import org.joml.Matrix4f;
import net.okkara.logicraft.block.redstone.RedstoneLinkBlock;
import net.okkara.logicraft.blockentity.redstone.RedstoneLinkBlockEntity;

/**
 * The Redstone Link's heart: a piece of redstone dust turning slowly in the middle of its glass shell,
 * bobbing a little. While the link carries a signal it spins faster and glows at full brightness.
 * Every side that takes part shows a small port on the block's face; while there is a signal, a red
 * lightning arc runs between the dust and each of those sides — from a powered neighbour into an Input,
 * from an Output out to whatever it powers.
 */
public class RedstoneLinkRenderer implements BlockEntityRenderer<RedstoneLinkBlockEntity> {

    private static final ItemStack DUST = new ItemStack(Items.REDSTONE);
    private static final int ARC_SEGMENTS = 6;
    private static final float PORT_HALF = 0.11F;

    public RedstoneLinkRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(RedstoneLinkBlockEntity link, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        if (link.getLevel() == null) {
            return;
        }
        boolean active = link.getBlockState().getValue(RedstoneLinkBlock.POWER) > 0;
        PipePortRenderer.render(link, partialTick, poseStack, bufferSource, packedLight, active, PipePortRenderer.DEFAULT_COLOR);
        float time = link.getLevel().getGameTime() + partialTick;
        float bob = (float) Math.sin(time / 12F) * 0.025F;
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5 + bob, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * (active ? 4F : 1.2F)));
        poseStack.scale(0.7F, 0.7F, 0.7F);
        Minecraft.getInstance().getItemRenderer().renderStatic(DUST, ItemDisplayContext.GROUND,
                active ? LightTexture.FULL_BRIGHT : packedLight, OverlayTexture.NO_OVERLAY, poseStack, bufferSource,
                link.getLevel(), 0);
        poseStack.popPose();

        renderSides(link, active, time, poseStack, bufferSource);
    }

    /** Whether the neighbour on {@code side} is one this link reads from (Input) or powers (Output). */
    private static boolean takesPart(Level level, BlockPos pos, Direction side, boolean output) {
        BlockPos neighbourPos = pos.relative(side);
        BlockState neighbour = level.getBlockState(neighbourPos);
        if (neighbour.isAir() || neighbour.getBlock() instanceof PipeBlock) {
            return false;
        }
        return output || neighbour.isSignalSource() || neighbour.hasAnalogOutputSignal() || level.getSignal(neighbourPos, side) > 0;
    }

    private void renderSides(RedstoneLinkBlockEntity link, boolean active, float time, PoseStack poseStack, MultiBufferSource bufferSource) {
        Level level = link.getLevel();
        BlockPos pos = link.getBlockPos();
        boolean output = link.isOutputMode();
        int power = link.power();
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        for (Direction side : Direction.values()) {
            BlockPos neighbourPos = pos.relative(side);
            BlockState neighbour = level.getBlockState(neighbourPos);
            boolean reads = !output && active && level.getSignal(neighbourPos, side) > 0;
            // An active Input also hands its signal on to the blocks on its other sides.
            boolean relays = !output && active && !reads && RedstoneLinkBlock.usesSignal(neighbour);
            if (!takesPart(level, pos, side, output) && !relays) {
                continue;
            }
            // An Input arcs from the neighbour powering it and to the others it feeds; an Output arcs to every neighbour it feeds.
            boolean arcs = active && (output || reads || relays);
            port(glow, pose, side, arcs ? 1F : 0.35F);
            if (arcs) {
                arc(glow, pose, side, power, (long) (time / 2F));
            }
        }
    }

    /** A small glowing square pressed against the face of the block on {@code side}. */
    private static void port(VertexConsumer consumer, Matrix4f pose, Direction side, float brightness) {
        float lo = 0.5F - PORT_HALF;
        float hi = 0.5F + PORT_HALF;
        float[] min = {lo, lo, lo};
        float[] max = {hi, hi, hi};
        int axis = side.getAxis().ordinal();
        boolean positive = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        min[axis] = positive ? 1F - 0.004F : -0.002F;
        max[axis] = positive ? 1.002F : 0.004F;
        PowerConduitRenderer.box(consumer, pose, min[0], min[1], min[2], max[0], max[1], max[2], 1F * brightness, 0.22F * brightness, 0.18F * brightness, 0.9F);
    }

    /** A zig-zag of axis-aligned bars from the dust to the face of the block, redrawn with new kinks every other tick. */
    private static void arc(VertexConsumer consumer, Matrix4f pose, Direction side, int power, long seed) {
        RandomSource random = RandomSource.create(seed * 31L + side.get3DDataValue());
        int axis = side.getAxis().ordinal();
        float sign = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1F : -1F;
        float start = 0.5F + sign * 0.07F;
        float end = 0.5F + sign * 0.5F;
        float jitter = 0.03F + 0.05F * power / 15F;
        float[][] points = new float[ARC_SEGMENTS + 1][3];
        for (int i = 0; i <= ARC_SEGMENTS; i++) {
            float edge = i == 0 || i == ARC_SEGMENTS ? 0F : 1F;
            for (int a = 0; a < 3; a++) {
                points[i][a] = a == axis ? start + (end - start) * i / ARC_SEGMENTS : 0.5F + (random.nextFloat() - 0.5F) * 2F * jitter * edge;
            }
        }
        float outer = 0.009F + 0.007F * power / 15F;
        for (int i = 0; i < ARC_SEGMENTS; i++) {
            float[] from = points[i];
            float[] to = points[i + 1];
            float[] corner = from.clone();
            corner[axis] = to[axis];
            bar(consumer, pose, from, corner, outer, 1F, 0.16F, 0.12F, 0.55F);
            bar(consumer, pose, corner, to, outer, 1F, 0.16F, 0.12F, 0.55F);
            bar(consumer, pose, from, corner, outer / 3F, 1F, 0.85F, 0.8F, 0.95F);
            bar(consumer, pose, corner, to, outer / 3F, 1F, 0.85F, 0.8F, 0.95F);
        }
    }

    private static void bar(VertexConsumer consumer, Matrix4f pose, float[] a, float[] b, float radius, float r, float g, float bl, float alpha) {
        PowerConduitRenderer.box(consumer, pose,
                Math.min(a[0], b[0]) - radius, Math.min(a[1], b[1]) - radius, Math.min(a[2], b[2]) - radius,
                Math.max(a[0], b[0]) + radius, Math.max(a[1], b[1]) + radius, Math.max(a[2], b[2]) + radius, r, g, bl, alpha);
    }
}
