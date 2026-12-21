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
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorAnimation;
import net.okkara.logicraft.christmas.client.ChristmasElves;
import net.okkara.logicraft.blockentity.fabricator.FacadeFabricatorBlockEntity;
import org.joml.Matrix4f;

/**
 * The Facade Fabricator's insides: the block sits on the pedestal and a circular saw glides along it,
 * stopping at every boundary to cut a slice that then peels away. Timing comes from {@link FacadeFabricatorAnimation}.
 */
public class FacadeFabricatorRenderer implements BlockEntityRenderer<FacadeFabricatorBlockEntity> {

    private static final float PX = 1F / 16F;
    private static final float BLOCK_BOTTOM_Y = 4F;
    private static final float BLOCK_HEIGHT = 4.5F;
    private static final float BLOCK_MIN_Z = 5.75F;
    private static final float BLOCK_DEPTH = 4.5F;
    private static final float BLADE_Y = 8F;
    private static final float BLADE_Z = 8F;
    private static final float BLADE_RADIUS = 4.4F;
    private static final float BLADE_THICKNESS = 0.35F;
    private static final float CEILING_Y = 13F;
    private static final int WEDGES = 24;

    private final BlockRenderDispatcher blockRenderer;

    public FacadeFabricatorRenderer(BlockEntityRendererProvider.Context context) {
        this.blockRenderer = Minecraft.getInstance().getBlockRenderer();
    }

    @Override
    public void render(FacadeFabricatorBlockEntity fabricator, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        Level level = fabricator.getLevel();
        if (level == null) {
            return;
        }
        float raw = fabricator.craftProgress(partialTick);
        float progress = Math.max(raw, 0F);
        float time = level.getGameTime() + partialTick;
        float bladeX = raw < 0F ? 3.2F : FacadeFabricatorAnimation.bladeX(progress);
        float lift = raw < 0F ? 0F : FacadeFabricatorAnimation.bladeLift(progress);
        boolean cutting = raw >= 0F && FacadeFabricatorAnimation.isCutting(progress);

        ChristmasElves.renderIfActive(poseStack, bufferSource, time, raw >= 0F);
        renderBlock(fabricator.displayBlock(), progress, poseStack, bufferSource, packedLight, packedOverlay);
        renderSaw(bladeX, lift, cutting ? time * 55F : time * 4F, poseStack, bufferSource);
    }

    private void renderBlock(BlockState block, float progress, PoseStack poseStack, MultiBufferSource bufferSource,
                             int packedLight, int packedOverlay) {
        if (block == null) {
            return;
        }
        float shrink = FacadeFabricatorAnimation.sliceScale(progress);
        if (shrink <= 0.01F) {
            return;
        }
        float width = FacadeFabricatorAnimation.SLICE_WIDTH;
        for (int slice = 0; slice < FacadeFabricatorAnimation.SLICES; slice++) {
            float x = FacadeFabricatorAnimation.BLOCK_MIN_X + slice * width + FacadeFabricatorAnimation.sliceOffset(slice, progress);
            poseStack.pushPose();
            poseStack.translate((x + width / 2F) * PX, (BLOCK_BOTTOM_Y + BLOCK_HEIGHT / 2F) * PX, (BLOCK_MIN_Z + BLOCK_DEPTH / 2F) * PX);
            poseStack.scale(width * PX * shrink, BLOCK_HEIGHT * PX * shrink, BLOCK_DEPTH * PX * shrink);
            poseStack.translate(-0.5, -0.5, -0.5);
            blockRenderer.renderSingleBlock(block, poseStack, bufferSource, LightTexture.FULL_BRIGHT, packedOverlay);
            poseStack.popPose();
        }
    }

    private void renderSaw(float bladeX, float lift, float spinDegrees, PoseStack poseStack, MultiBufferSource bufferSource) {
        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        float centerY = BLADE_Y + lift * 3F;

        Matrix4f frame = poseStack.last().pose();
        PowerConduitRenderer.box(solid, frame, 2.5F * PX, (CEILING_Y - 1F) * PX, (BLADE_Z - 0.5F) * PX, 13.5F * PX, CEILING_Y * PX, (BLADE_Z + 0.5F) * PX,
                0.30F, 0.35F, 0.43F, 1F);
        PowerConduitRenderer.box(solid, frame, (bladeX - 0.8F) * PX, (centerY + 0.5F) * PX, (BLADE_Z - 1F) * PX, (bladeX + 0.8F) * PX, CEILING_Y * PX, (BLADE_Z + 1F) * PX,
                0.62F, 0.67F, 0.76F, 1F);

        poseStack.pushPose();
        poseStack.translate(bladeX * PX, centerY * PX, BLADE_Z * PX);
        poseStack.mulPose(Axis.XP.rotationDegrees(spinDegrees));
        Matrix4f pose = poseStack.last().pose();
        float half = BLADE_THICKNESS / 2F;
        for (int i = 0; i < WEDGES; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(i * 360F / WEDGES));
            Matrix4f wedge = poseStack.last().pose();
            float reach = i % 2 == 0 ? BLADE_RADIUS : BLADE_RADIUS - 0.7F;
            PowerConduitRenderer.box(solid, wedge, (-half) * PX, 0F, -0.8F * PX, half * PX, reach * PX, 0.8F * PX, 0.72F, 0.76F, 0.82F, 1F);
            poseStack.popPose();
        }
        PowerConduitRenderer.box(solid, pose, (-half - 0.1F) * PX, -0.9F * PX, -0.9F * PX, (half + 0.1F) * PX, 0.9F * PX, 0.9F * PX, 0.88F, 0.30F, 0.16F, 1F);
        poseStack.popPose();
    }
}
