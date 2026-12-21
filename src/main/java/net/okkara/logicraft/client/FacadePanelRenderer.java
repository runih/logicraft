package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeSocket;
import net.okkara.logicraft.item.FacadeStyle;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws a facade panel: a 2/16 thick slab of the block it imitates, either whole or — for {@link
 * FacadeMode#OPEN} — as a frame around a hole where the pipe's arm shows through. Shared by the pipe
 * renderer, the facade item and the Facade Fabricator's preview so all three look the same.
 */
public final class FacadePanelRenderer {

    public static final float THICKNESS = 2F / 16F;
    private static final float HOLE_MIN = 6F / 16F;
    private static final float HOLE_MAX = 10F / 16F;
    private static final float INSET = 0.002F;
    private static final float FACE_OFFSET = 0.002F;
    private static final float RING_WIDTH = 1F / 16F;
    private static final float RING_GAP = 1F / 16F;

    private FacadePanelRenderer() {
    }

    private static final float EDGE_EPSILON = 0.001F;
    private static final float[] FULL_BOUNDS = {0F, 0F, 1F, 1F};

    /**
     * The panel as it sits on a pipe's {@code dir} side. Where another facade on the same block space meets this one at a
     * corner, the panel on the side with the lower rank (up/down, then north/south, then east/west) is shortened by the
     * thickness, so the two never overlap and flicker.
     */
    public static void renderOnSide(BlockState block, FacadeMode mode, FacadeSocket socket, Direction dir, Predicate<Direction> hasFacade,
                                    PoseStack poseStack, MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        Quaternionf rotation = switch (dir) {
            case SOUTH -> Axis.YP.rotationDegrees(180);
            case EAST -> Axis.YP.rotationDegrees(-90);
            case WEST -> Axis.YP.rotationDegrees(90);
            case UP -> Axis.XP.rotationDegrees(90);
            case DOWN -> Axis.XP.rotationDegrees(-90);
            default -> new Quaternionf();
        };
        Vector3f localX = new Vector3f(1, 0, 0).rotate(rotation);
        Vector3f localY = new Vector3f(0, 1, 0).rotate(rotation);
        Direction xEnd = Direction.getNearest(localX.x, localX.y, localX.z);
        Direction yEnd = Direction.getNearest(localY.x, localY.y, localY.z);
        float[] bounds = {
                meets(dir, xEnd.getOpposite(), hasFacade) ? THICKNESS : 0F,
                meets(dir, yEnd.getOpposite(), hasFacade) ? THICKNESS : 0F,
                meets(dir, xEnd, hasFacade) ? 1F - THICKNESS : 1F,
                meets(dir, yEnd, hasFacade) ? 1F - THICKNESS : 1F};
        renderPanel(block, mode, socket, dir, rotation, bounds, poseStack, bufferSource, packedLight, packedOverlay);
    }

    private static boolean meets(Direction side, Direction neighbour, Predicate<Direction> hasFacade) {
        return hasFacade.test(neighbour) && rank(neighbour) > rank(side);
    }

    private static int rank(Direction side) {
        return switch (side.getAxis()) {
            case X -> 2;
            case Z -> 1;
            case Y -> 0;
        };
    }

    /** The panel against the north face of the block space: x and y across 0..1, z from 0 to {@link #THICKNESS}. */
    public static void renderNorthPanel(BlockState block, FacadeMode mode, FacadeSocket socket, Direction outward, PoseStack poseStack,
                                        MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        renderPanel(block, mode, socket, outward, new Quaternionf(), FULL_BOUNDS, poseStack, bufferSource, packedLight, packedOverlay);
    }

    /**
     * Draws the panel as the slice of a normal block it stands for: every visible face shows the block's own texture for that
     * world direction, cut to the part of the face the panel covers, so panels meeting at a corner (and a stack of them)
     * read as one block. {@code bounds} is {minX, minY, maxX, maxY} of the part of the panel, in its own frame, that is drawn.
     */
    private static void renderPanel(BlockState block, FacadeMode mode, FacadeSocket socket, Direction outward, Quaternionf rotation, float[] bounds,
                                    PoseStack poseStack, MultiBufferSource bufferSource, int light, int overlay) {
        VertexConsumer consumer = bufferSource.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose pose = poseStack.last();
        if (!mode.hasHole()) {
            slab(consumer, pose, block, rotation, outward, bounds[0], bounds[1], bounds[2], bounds[3], light, overlay);
            return;
        }
        slab(consumer, pose, block, rotation, outward, Math.max(0, bounds[0]), Math.max(0, bounds[1]), Math.min(1, bounds[2]), HOLE_MIN, light, overlay,
                bounds);
        slab(consumer, pose, block, rotation, outward, 0, HOLE_MAX, 1, 1, light, overlay, bounds);
        slab(consumer, pose, block, rotation, outward, 0, HOLE_MIN, HOLE_MIN, HOLE_MAX, light, overlay, bounds);
        slab(consumer, pose, block, rotation, outward, HOLE_MAX, HOLE_MIN, 1, HOLE_MAX, light, overlay, bounds);
        poseStack.pushPose();
        poseStack.translate(0.5, 0.5, 0.5);
        poseStack.mulPose(rotation);
        poseStack.translate(-0.5, -0.5, -0.5);
        renderSocketTrim(consumer, poseStack.last(), spriteFor(socket.trimOrDefault().defaultBlockState(), outward), socket.style(),
                socket.isMetallic() ? shine(light) : light, overlay);
        poseStack.popPose();
    }

    private static void slab(VertexConsumer consumer, PoseStack.Pose pose, BlockState block, Quaternionf rotation, Direction outward,
                             float x0, float y0, float x1, float y1, int light, int overlay, float[] clip) {
        slab(consumer, pose, block, rotation, outward, Math.max(x0, clip[0]), Math.max(y0, clip[1]), Math.min(x1, clip[2]), Math.min(y1, clip[3]),
                light, overlay);
    }

    /** A box spanning x0..x1, y0..y1 across the panel's own frame and 0..THICKNESS deep, drawn in block space with the visible faces only. */
    private static void slab(VertexConsumer consumer, PoseStack.Pose pose, BlockState block, Quaternionf rotation, Direction outward,
                             float x0, float y0, float x1, float y1, int light, int overlay) {
        if (x0 >= x1 || y0 >= y1) {
            return;
        }
        Vector3f a = new Vector3f(x0 - 0.5F, y0 - 0.5F, -0.5F).rotate(rotation).add(0.5F, 0.5F, 0.5F);
        Vector3f b = new Vector3f(x1 - 0.5F, y1 - 0.5F, THICKNESS - 0.5F).rotate(rotation).add(0.5F, 0.5F, 0.5F);
        float[] lo = {Math.min(a.x, b.x), Math.min(a.y, b.y), Math.min(a.z, b.z)};
        float[] hi = {Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z)};
        for (Direction face : Direction.values()) {
            int axis = face.getAxis().ordinal();
            boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            // The back face is drawn too, so the facade is not see-through from inside the block space.
            boolean show = face == outward || face == outward.getOpposite()
                    || (positive ? hi[axis] > 1F - EDGE_EPSILON : lo[axis] < EDGE_EPSILON);
            if (show) {
                blockFace(consumer, pose, block, face, lo, hi, light, overlay);
            }
        }
    }

    /** One face of the box {@code lo..hi}, textured with the block's texture for that direction, sliced the way a full block's face would be. */
    private static void blockFace(VertexConsumer consumer, PoseStack.Pose pose, BlockState block, Direction face, float[] lo, float[] hi,
                                  int light, int overlay) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(block);
        List<BakedQuad> quads = model.getQuads(block, face, RandomSource.create(42), ModelData.EMPTY, null);
        List<TextureAtlasSprite> sprites = new java.util.ArrayList<>();
        List<Integer> colors = new java.util.ArrayList<>();
        for (BakedQuad quad : quads) {
            sprites.add(quad.getSprite());
            colors.add(quad.isTinted() ? Minecraft.getInstance().getBlockColors().getColor(block, null, null, quad.getTintIndex()) : -1);
        }
        if (quads.isEmpty()) {
            sprites.add(model.getParticleIcon(ModelData.EMPTY));
            colors.add(-1);
        }
        float x0 = lo[0];
        float y0 = lo[1];
        float z0 = lo[2];
        float x1 = hi[0];
        float y1 = hi[1];
        float z1 = hi[2];
        float[][] corners = switch (face) {
            case NORTH -> new float[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
            case SOUTH -> new float[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
            case UP -> new float[][]{{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
            case DOWN -> new float[][]{{x0, y0, z1}, {x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}};
            case WEST -> new float[][]{{x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}, {x0, y0, z0}};
            default -> new float[][]{{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}};
        };
        Matrix4f matrix = pose.pose();
        for (int i = 0; i < sprites.size(); i++) {
            TextureAtlasSprite sprite = sprites.get(i);
            int color = colors.get(i);
            float r = color == -1 ? 1F : (color >> 16 & 255) / 255F;
            float g = color == -1 ? 1F : (color >> 8 & 255) / 255F;
            float b = color == -1 ? 1F : (color & 255) / 255F;
            for (float[] corner : corners) {
                float u;
                float v;
                switch (face) {
                    case NORTH -> {
                        u = 1F - corner[0];
                        v = 1F - corner[1];
                    }
                    case SOUTH -> {
                        u = corner[0];
                        v = 1F - corner[1];
                    }
                    case WEST -> {
                        u = corner[2];
                        v = 1F - corner[1];
                    }
                    case EAST -> {
                        u = 1F - corner[2];
                        v = 1F - corner[1];
                    }
                    case UP -> {
                        u = corner[0];
                        v = corner[2];
                    }
                    default -> {
                        u = corner[0];
                        v = 1F - corner[2];
                    }
                }
                consumer.addVertex(matrix, corner[0], corner[1], corner[2]).setColor(r, g, b, 1F).setUv(sprite.getU(u), sprite.getV(v))
                        .setOverlay(overlay).setLight(light).setNormal(pose, face.getStepX(), face.getStepY(), face.getStepZ());
            }
        }
    }

    /** The socket's dressing: the hole's walls lined with trim, plus one or two flat trim rings on the panel's face. */
    private static final float CONNECTOR_MIN = 5F / 16F;
    private static final float CONNECTOR_MAX = 11F / 16F;
    private static final float CONNECTOR_HEIGHT = 1F / 16F;

    /** Metal trim catches the light: lifted towards full brightness so it reads as polished next to the matte panel. */
    private static int shine(int light) {
        int block = Math.max(LightTexture.block(light), 10);
        int sky = Math.max(LightTexture.sky(light), 12);
        return LightTexture.pack(block, sky);
    }

    private static void renderSocketTrim(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite trim, FacadeStyle style,
                                         int light, int overlay) {
        float lo = HOLE_MIN + INSET;
        float hi = HOLE_MAX - INSET;
        float z0 = 0;
        float z1 = THICKNESS;
        quad(consumer, pose, trim, lo, lo, z0, lo, hi, z0, lo, hi, z1, lo, lo, z1, 1, 0, 0, 0, HOLE_MIN, THICKNESS, HOLE_MAX, true, light, overlay);
        quad(consumer, pose, trim, hi, lo, z1, hi, hi, z1, hi, hi, z0, hi, lo, z0, -1, 0, 0, 0, HOLE_MIN, THICKNESS, HOLE_MAX, true, light, overlay);
        quad(consumer, pose, trim, lo, lo, z0, lo, lo, z1, hi, lo, z1, hi, lo, z0, 0, 1, 0, HOLE_MIN, 0, HOLE_MAX, THICKNESS, true, light, overlay);
        quad(consumer, pose, trim, lo, hi, z1, lo, hi, z0, hi, hi, z0, hi, hi, z1, 0, -1, 0, HOLE_MIN, 0, HOLE_MAX, THICKNESS, true, light, overlay);
        if (style == FacadeStyle.CONNECTOR) {
            // The raised square collar a pipe has where it plugs into a storage vault, standing out from the panel's face.
            strip(consumer, pose, trim, CONNECTOR_MIN, CONNECTOR_MIN, CONNECTOR_MAX, HOLE_MIN, -CONNECTOR_HEIGHT, 0, light, overlay);
            strip(consumer, pose, trim, CONNECTOR_MIN, HOLE_MAX, CONNECTOR_MAX, CONNECTOR_MAX, -CONNECTOR_HEIGHT, 0, light, overlay);
            strip(consumer, pose, trim, CONNECTOR_MIN, HOLE_MIN, HOLE_MIN, HOLE_MAX, -CONNECTOR_HEIGHT, 0, light, overlay);
            strip(consumer, pose, trim, HOLE_MAX, HOLE_MIN, CONNECTOR_MAX, HOLE_MAX, -CONNECTOR_HEIGHT, 0, light, overlay);
        }
        for (int ring = 0; ring < style.rings(); ring++) {
            float outerMin = HOLE_MIN - (ring + 1) * RING_WIDTH - ring * RING_GAP;
            ringFace(consumer, pose, trim, outerMin, outerMin + RING_WIDTH, light, overlay);
        }
    }

    /** A flat square ring on the panel's outer face, spanning {@code outerMin} to {@code 1 - outerMin} and cut out down to {@code innerMin} to {@code 1 - innerMin}. */
    private static void ringFace(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite trim, float outerMin, float innerMin,
                                 int light, int overlay) {
        float outerMax = 1F - outerMin;
        float innerMax = 1F - innerMin;
        faceRect(consumer, pose, trim, outerMin, outerMin, outerMax, innerMin, light, overlay);
        faceRect(consumer, pose, trim, outerMin, innerMax, outerMax, outerMax, light, overlay);
        faceRect(consumer, pose, trim, outerMin, innerMin, innerMin, innerMax, light, overlay);
        faceRect(consumer, pose, trim, innerMax, innerMin, outerMax, innerMax, light, overlay);
    }

    private static void faceRect(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite trim, float x0, float y0, float x1, float y1,
                                 int light, int overlay) {
        float z = -FACE_OFFSET;
        quad(consumer, pose, trim, x1, y0, z, x0, y0, z, x0, y1, z, x1, y1, z, 0, 0, -1, x0, y0, x1, y1, false, light, overlay);
    }

    private static TextureAtlasSprite spriteFor(BlockState block, Direction face) {
        var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(block);
        List<BakedQuad> quads = model.getQuads(block, face, RandomSource.create(42), ModelData.EMPTY, null);
        return quads.isEmpty() ? model.getParticleIcon(ModelData.EMPTY) : quads.get(0).getSprite();
    }

    /** A box spanning x0..x1, y0..y1 across the panel and 0..THICKNESS deep, textured with the matching part of the sprite. */
    private static void strip(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                              float x0, float y0, float x1, float y1, int light, int overlay) {
        strip(consumer, pose, sprite, x0, y0, x1, y1, 0, THICKNESS, light, overlay);
    }

    private static void strip(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                              float x0, float y0, float x1, float y1, float z0, float z1, int light, int overlay) {
        float depth = z1 - z0;
        // Front (north, z0) and back (south, z1), looking at the panel's outside from -z.
        quad(consumer, pose, sprite, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0, 0, -1, x0, y0, x1, y1, false, light, overlay);
        quad(consumer, pose, sprite, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0, 0, 1, x0, y0, x1, y1, false, light, overlay);
        // Top, bottom, west, east edges.
        quad(consumer, pose, sprite, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, x0, 0, x1, depth, true, light, overlay);
        quad(consumer, pose, sprite, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, x0, 0, x1, depth, true, light, overlay);
        quad(consumer, pose, sprite, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0, -1, 0, 0, 0, y0, depth, y1, true, light, overlay);
        quad(consumer, pose, sprite, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, 1, 0, 0, 0, y0, depth, y1, true, light, overlay);
    }

    /** Four corners in order, UV from the sprite region {@code u0..u1 / v0..v1} given in 0..1 sprite fractions (v flipped for upright faces). */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite,
                             float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float nx, float ny, float nz, float u0, float v0, float u1, float v1, boolean edge, int light, int overlay) {
        float uA = sprite.getU(u0);
        float uB = sprite.getU(u1);
        float vTop = sprite.getV(edge ? v0 : 1 - v1);
        float vBottom = sprite.getV(edge ? v1 : 1 - v0);
        Matrix4f matrix = pose.pose();
        vertex(consumer, pose, matrix, ax, ay, az, uB, vBottom, nx, ny, nz, light, overlay);
        vertex(consumer, pose, matrix, bx, by, bz, uA, vBottom, nx, ny, nz, light, overlay);
        vertex(consumer, pose, matrix, cx, cy, cz, uA, vTop, nx, ny, nz, light, overlay);
        vertex(consumer, pose, matrix, dx, dy, dz, uB, vTop, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, Matrix4f matrix, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int light, int overlay) {
        consumer.addVertex(matrix, x, y, z).setColor(1F, 1F, 1F, 1F).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
