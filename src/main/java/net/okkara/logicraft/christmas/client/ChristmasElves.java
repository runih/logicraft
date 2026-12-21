package net.okkara.logicraft.christmas.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.okkara.logicraft.christmas.ChristmasTheme;
import net.okkara.logicraft.client.PowerConduitRenderer;
import org.joml.Matrix4f;

/**
 * While the theme is active, two little elves live inside every fabricator's glass shell: one hammers away at the product, the other
 * hops and spins like it has had too much eggnog, and while a craft runs it snows inside. When the machine is idle they just stand about.
 * Everything is measured in sixteenths of a block, like the fabricator models.
 */
public final class ChristmasElves {

    private static final float PX = 1F / 16F;
    private static final float FLOOR_Y = 2F;
    private static final float CEILING_Y = 13F;
    private static final float WALL_MIN = 1.6F;
    private static final float WALL_MAX = 14.4F;
    private static final int FLAKES = 48;

    private static final float[] SKIN = {1F, 0.80F, 0.65F};
    private static final float[] BOOTS = {0.30F, 0.18F, 0.08F};
    private static final float[] GREEN = {0.10F, 0.55F, 0.20F};
    private static final float[] RED = {0.80F, 0.08F, 0.12F};
    private static final float[] WHITE = {1F, 1F, 1F};
    private static final float[] DARK = {0.08F, 0.08F, 0.08F};
    private static final float[] HANDLE = {0.45F, 0.30F, 0.14F};
    private static final float[] IRON = {0.62F, 0.65F, 0.70F};

    private ChristmasElves() {
    }

    /** @param working true while a craft is running, which is when the elves toil and it snows */
    public static void renderIfActive(PoseStack poseStack, MultiBufferSource bufferSource, float time, boolean working) {
        if (!ChristmasTheme.active()) {
            return;
        }
        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        poseStack.pushPose();
        poseStack.scale(PX, PX, PX);
        elf(poseStack, solid, 2.5F, 2.5F, 45F, RED, GREEN, true, time, working);
        elf(poseStack, solid, 13.5F, 13.5F, 225F, GREEN, RED, false, time, working);
        if (working) {
            snow(poseStack.last().pose(), solid, time);
        }
        poseStack.popPose();
    }

    private static void elf(PoseStack poseStack, VertexConsumer solid, float x, float z, float yaw, float[] tunic, float[] hat,
                            boolean hammering, float time, boolean working) {
        poseStack.pushPose();
        float hop = !hammering && working ? Math.abs((float) Math.sin(time * 0.45F)) * 1.8F : 0F;
        poseStack.translate(x, FLOOR_Y + hop, z);
        float spin = !hammering && working ? time * 14F : 0F;
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw + spin));
        float breathe = working ? 0F : (float) Math.sin(time * 0.1F + x) * 0.08F;
        Matrix4f m = poseStack.last().pose();

        PowerConduitRenderer.box(solid, m, -0.9F, 0, -0.45F, -0.1F, 1.3F, 0.45F, BOOTS[0], BOOTS[1], BOOTS[2], 1F);
        PowerConduitRenderer.box(solid, m, 0.1F, 0, -0.45F, 0.9F, 1.3F, 0.45F, BOOTS[0], BOOTS[1], BOOTS[2], 1F);
        PowerConduitRenderer.box(solid, m, -1F, 1.3F, -0.65F, 1F, 3.1F + breathe, 0.65F, tunic[0], tunic[1], tunic[2], 1F);
        PowerConduitRenderer.box(solid, m, -1.02F, 1.9F, -0.67F, 1.02F, 2.3F, 0.67F, DARK[0], DARK[1], DARK[2], 1F);
        PowerConduitRenderer.box(solid, m, -0.3F, 1.85F, 0.65F, 0.3F, 2.35F, 0.7F, 0.95F, 0.80F, 0.25F, 1F);

        poseStack.pushPose();
        poseStack.translate(0, 3.1F + breathe, 0);
        if (!hammering && working) {
            poseStack.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(time * 0.9F) * 12F));
        }
        Matrix4f head = poseStack.last().pose();
        PowerConduitRenderer.box(solid, head, -0.9F, 0, -0.85F, 0.9F, 1.6F, 0.85F, SKIN[0], SKIN[1], SKIN[2], 1F);
        PowerConduitRenderer.box(solid, head, -1.15F, 0.5F, -0.25F, -0.9F, 1.1F, 0.25F, SKIN[0], SKIN[1], SKIN[2], 1F);
        PowerConduitRenderer.box(solid, head, 0.9F, 0.5F, -0.25F, 1.15F, 1.1F, 0.25F, SKIN[0], SKIN[1], SKIN[2], 1F);
        PowerConduitRenderer.box(solid, head, -0.55F, 0.8F, 0.85F, -0.2F, 1.15F, 0.9F, DARK[0], DARK[1], DARK[2], 1F);
        PowerConduitRenderer.box(solid, head, 0.2F, 0.8F, 0.85F, 0.55F, 1.15F, 0.9F, DARK[0], DARK[1], DARK[2], 1F);
        PowerConduitRenderer.box(solid, head, -0.2F, 0.3F, 0.85F, 0.2F, 0.5F, 0.9F, 0.85F, 0.35F, 0.35F, 1F);
        PowerConduitRenderer.box(solid, head, -1F, 1.6F, -0.95F, 1F, 2.2F, 0.95F, hat[0], hat[1], hat[2], 1F);
        PowerConduitRenderer.box(solid, head, -0.65F, 2.2F, -0.6F, 0.65F, 2.9F, 0.6F, hat[0], hat[1], hat[2], 1F);
        float floppy = (float) Math.sin(time * 0.15F) * 0.15F;
        PowerConduitRenderer.box(solid, head, -0.3F + floppy, 2.9F, -0.3F, 0.3F + floppy, 3.5F, 0.3F, hat[0], hat[1], hat[2], 1F);
        PowerConduitRenderer.box(solid, head, -0.3F + floppy * 2, 3.5F, -0.3F, 0.3F + floppy * 2, 4.05F, 0.3F, WHITE[0], WHITE[1], WHITE[2], 1F);
        poseStack.popPose();

        arm(poseStack, solid, -1.25F, tunic, hammering, working, time, true);
        arm(poseStack, solid, 1.25F, tunic, hammering, working, time, false);
        poseStack.popPose();
    }

    private static void arm(PoseStack poseStack, VertexConsumer solid, float shoulderX, float[] tunic, boolean hammering, boolean working,
                            float time, boolean left) {
        poseStack.pushPose();
        poseStack.translate(shoulderX, 2.9F, 0);
        boolean swinging = hammering && working && !left;
        if (swinging) {
            poseStack.mulPose(Axis.XP.rotationDegrees(-(70F + 60F * (float) Math.sin(time * 1.1F))));
        } else if (working) {
            // Hands in the air for the dancer, a mild shake for the hammerer's free arm.
            float wave = (float) Math.sin(time * 0.8F + (left ? 0 : 2)) * 25F;
            float angle = hammering ? 20F + wave * 0.3F : 150F + wave;
            poseStack.mulPose(Axis.ZP.rotationDegrees(left ? -angle : angle));
        } else {
            poseStack.mulPose(Axis.ZP.rotationDegrees((left ? -1 : 1) * (8F + (float) Math.sin(time * 0.1F) * 3F)));
        }
        Matrix4f m = poseStack.last().pose();
        PowerConduitRenderer.box(solid, m, -0.3F, -1.4F, -0.3F, 0.3F, 0F, 0.3F, tunic[0], tunic[1], tunic[2], 1F);
        PowerConduitRenderer.box(solid, m, -0.3F, -1.8F, -0.3F, 0.3F, -1.4F, 0.3F, SKIN[0], SKIN[1], SKIN[2], 1F);
        if (swinging) {
            PowerConduitRenderer.box(solid, m, -0.12F, -3.4F, -0.12F, 0.12F, -1.6F, 0.12F, HANDLE[0], HANDLE[1], HANDLE[2], 1F);
            PowerConduitRenderer.box(solid, m, -0.6F, -3.9F, -0.4F, 0.6F, -3.2F, 0.4F, IRON[0], IRON[1], IRON[2], 1F);
        }
        poseStack.popPose();
    }

    /** Flakes that drift down through the shell, each on its own track, wrapping back to the ceiling. */
    private static void snow(Matrix4f m, VertexConsumer solid, float time) {
        float height = CEILING_Y - FLOOR_Y - 0.5F;
        float span = WALL_MAX - WALL_MIN;
        for (int i = 0; i < FLAKES; i++) {
            int hash = mix(i * 7919 + 13);
            float speed = 0.04F + (hash >>> 8 & 0xFF) / 255F * 0.05F;
            float fall = ((time * speed + (hash & 0xFFFF) / 65535F * 10F) % 1F);
            float y = CEILING_Y - 0.5F - fall * height;
            float x = WALL_MIN + (hash >>> 16 & 0xFF) / 255F * span + (float) Math.sin(time * 0.07F + i) * 0.7F;
            float z = WALL_MIN + (hash >>> 24 & 0xFF) / 255F * span + (float) Math.cos(time * 0.06F + i * 1.7F) * 0.7F;
            x = Math.max(WALL_MIN, Math.min(WALL_MAX, x));
            z = Math.max(WALL_MIN, Math.min(WALL_MAX, z));
            float size = 0.22F + (hash >>> 4 & 3) * 0.06F;
            PowerConduitRenderer.box(solid, m, x - size, y - size, z - size, x + size, y + size, z + size, 1F, 1F, 1F, 0.9F);
        }
        // A little snow settles on the floor while it works.
        PowerConduitRenderer.box(solid, m, WALL_MIN, FLOOR_Y, WALL_MIN, WALL_MAX, FLOOR_Y + 0.25F, WALL_MAX, 0.95F, 0.97F, 1F, 0.35F);
    }

    private static int mix(int value) {
        int h = value * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h;
    }
}
