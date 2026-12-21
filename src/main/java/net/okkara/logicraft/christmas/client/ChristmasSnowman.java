package net.okkara.logicraft.christmas.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.christmas.ChristmasTheme;

/** While the theme is active the Chunk Rod is dressed up as a snowman that keeps an eye on whoever is nearby. */
public final class ChristmasSnowman {

    private static final float[] SNOW = {1F, 1F, 1F};
    private static final float[] COAL = {0.08F, 0.08F, 0.09F};
    private static final float[] CARROT = {1F, 0.5F, 0.08F};
    private static final float[] RED = {0.78F, 0.07F, 0.10F};
    private static final float[] GREEN = {0.07F, 0.50F, 0.17F};
    private static final float[] STICK = {0.40F, 0.27F, 0.12F};

    private ChristmasSnowman() {
    }

    public static void renderIfActive(ChunkRodBlockEntity rod, PoseStack poseStack, MultiBufferSource bufferSource, int light) {
        if (!ChristmasTheme.active()) {
            return;
        }
        BlockPos pos = rod.getBlockPos();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float yaw = (float) Math.toDegrees(Math.atan2(camera.x - (pos.getX() + 0.5), camera.z - (pos.getZ() + 0.5)));

        VertexConsumer consumer = bufferSource.getBuffer(Sheets.solidBlockSheet());
        TextureAtlasSprite concrete = ChristmasShapes.sprite("block/white_concrete");
        TextureAtlasSprite wool = ChristmasShapes.sprite("block/white_wool");
        poseStack.pushPose();
        poseStack.translate(0.5, 0, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        poseStack.scale(1F / 16F, 1F / 16F, 1F / 16F);
        PoseStack.Pose pose = poseStack.last();

        box(consumer, pose, concrete, SNOW, -6, 0, -6, 6, 7, 6, light);
        box(consumer, pose, concrete, SNOW, -4.5F, 6.5F, -4.5F, 4.5F, 11.5F, 4.5F, light);
        box(consumer, pose, concrete, SNOW, -3.5F, 11F, -3.5F, 3.5F, 15.5F, 3.5F, light);

        box(consumer, pose, concrete, COAL, -2F, 13F, 3.5F, -1F, 14F, 3.8F, light);
        box(consumer, pose, concrete, COAL, 1F, 13F, 3.5F, 2F, 14F, 3.8F, light);
        box(consumer, pose, concrete, CARROT, -0.5F, 12F, 3.5F, 0.5F, 13F, 6F, light);
        box(consumer, pose, concrete, COAL, -0.5F, 9.5F, 4.5F, 0.5F, 10.5F, 4.8F, light);
        box(consumer, pose, concrete, COAL, -0.5F, 7.8F, 4.5F, 0.5F, 8.8F, 4.8F, light);
        box(consumer, pose, concrete, COAL, -0.5F, 3.5F, 6F, 0.5F, 4.5F, 6.3F, light);
        box(consumer, pose, concrete, COAL, -0.5F, 1.8F, 6F, 0.5F, 2.8F, 6.3F, light);

        box(consumer, pose, concrete, STICK, 4.4F, 8.5F, -0.4F, 10F, 9.1F, 0.4F, light);
        box(consumer, pose, concrete, STICK, -10F, 8.5F, -0.4F, -4.4F, 9.1F, 0.4F, light);

        box(consumer, pose, wool, RED, -4F, 10.6F, -4F, 4F, 11.8F, 4F, light);
        box(consumer, pose, wool, GREEN, 1.5F, 7.2F, 3.9F, 3.3F, 11.8F, 4.6F, light);

        box(consumer, pose, concrete, COAL, -4.5F, 15.5F, -4.5F, 4.5F, 16.4F, 4.5F, light);
        box(consumer, pose, concrete, COAL, -3F, 16.4F, -3F, 3F, 19.5F, 3F, light);
        box(consumer, pose, wool, RED, -3.1F, 16.4F, -3.1F, 3.1F, 17.2F, 3.1F, light);
        poseStack.popPose();
    }

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] color,
                            float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        ChristmasShapes.box(consumer, pose, sprite, color, 1F, x0, y0, z0, x1, y1, z1, light);
    }
}
