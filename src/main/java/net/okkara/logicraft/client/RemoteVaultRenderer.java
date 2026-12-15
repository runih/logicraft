package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;
import net.okkara.logicraft.blockentity.storage.RemoteView;

/**
 * Draws the surroundings of whoever is connected to a Remote Vault (see {@link RemoteView}) as a see-through miniature
 * floating inside the vault's glass, with a small emerald block where that player stands.
 */
public class RemoteVaultRenderer implements BlockEntityRenderer<RemoteVaultBlockEntity> {

    private static final double MAX_DISTANCE_SQR = 24.0 * 24.0;
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float WORLD_ALPHA = 0.55F;
    /** The miniature is a cube this many block-pixels wide, centred in the vault's glass. */
    private static final float EXTENT = 10F / 16F;
    private static final float CENTER_Y = 7.5F / 16F;
    private static final BlockState MARKER = Blocks.EMERALD_BLOCK.defaultBlockState();

    public RemoteVaultRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(RemoteVaultBlockEntity vault, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        PipePortRenderer.render(vault, partialTick, poseStack, bufferSource, packedLight, false, PipePortRenderer.DEFAULT_COLOR);
        RemoteView view = vault.view();
        if (view == null) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (vault.getBlockPos().getCenter().distanceToSqr(camera) > MAX_DISTANCE_SQR) {
            return;
        }
        VertexConsumer translucent = bufferSource.getBuffer(Sheets.translucentCullBlockSheet());
        MultiBufferSource world = type -> new AlphaConsumer(translucent, WORLD_ALPHA);
        MultiBufferSource marker = type -> new AlphaConsumer(translucent, 0.95F);
        var renderer = Minecraft.getInstance().getBlockRenderer();

        poseStack.pushPose();
        poseStack.translate(0.5, CENTER_Y, 0.5);
        float scale = EXTENT / RemoteView.SIZE;
        poseStack.scale(scale, scale, scale);
        for (int index : view.visible()) {
            int x = index / (RemoteView.SIZE * RemoteView.SIZE);
            int y = index / RemoteView.SIZE % RemoteView.SIZE;
            int z = index % RemoteView.SIZE;
            poseStack.pushPose();
            poseStack.translate(x - RemoteView.RADIUS - 0.5, y - RemoteView.RADIUS - 0.5, z - RemoteView.RADIUS - 0.5);
            renderer.renderSingleBlock(view.stateAt(index), poseStack, world, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }
        poseStack.pushPose();
        poseStack.translate(-0.2, -0.5, -0.2);
        poseStack.scale(0.4F, 0.4F, 0.4F);
        renderer.renderSingleBlock(MARKER, poseStack, marker, FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        poseStack.popPose();
        poseStack.popPose();
    }

    /** Passes everything on to a real buffer, with the alpha scaled, so blocks that are opaque on their own come out see-through. */
    private static final class AlphaConsumer implements VertexConsumer {

        private final VertexConsumer delegate;
        private final float alpha;

        AlphaConsumer(VertexConsumer delegate, float alpha) {
            this.delegate = delegate;
            this.alpha = alpha;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alphaValue) {
            delegate.setColor(red, green, blue, Math.round(alphaValue * alpha));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
