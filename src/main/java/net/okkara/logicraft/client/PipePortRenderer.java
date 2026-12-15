package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeBlock;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The docking port every LogiCraft machine draws where a pipe reaches it — the look the Autocrafter
 * introduced, shared so every block connects to pipes the same way. A flange and collar textured
 * like the pipe's dark frame, so the pipe's own arm runs straight into the block, with a short
 * glowing beam into the interior. A port locks into place when the pipe is attached (an iris-like
 * snap plus a flash ring and a burst of light packets) and retracts when it's removed; afterwards
 * light packets keep flowing in along the beam, and out again while {@code active} is set.
 *
 * <p>A port is drawn on every face whose neighbour is a pipe with an arm towards the block, which
 * is read from blockstates alone, so it works the same on every block entity without any extra
 * state on the block entity itself. The per-block "when did this side change" bookkeeping lives
 * here, keyed weakly by block entity.
 */
public final class PipePortRenderer {

    private static final ResourceLocation GENERIC_PIPE_TEXTURE = ResourceLocation.fromNamespaceAndPath("logicraft", "block/crafting_pipe");
    /** Ticks the docking port takes to lock into place, and to retract again when its pipe is removed. */
    private static final float DOCK_TICKS = 12F;
    private static final float UNDOCK_TICKS = 8F;
    private static final float FLASH_TICKS = 10F;
    /** How far into the interior the beam reaches from each face, in blocks; shorter through the top and bottom, where the contents sit. */
    private static final float BEAM_DEPTH_SIDE = 0.22F;
    private static final float BEAM_DEPTH_VERTICAL = 0.10F;
    private static final float BEAM_RADIUS = 0.006F;
    private static final float PACKET_RADIUS = 0.014F;
    private static final float PACKET_HALF_LENGTH = 0.03F;
    private static final int PACKETS_PER_BEAM = 2;
    public static final float[] DEFAULT_COLOR = {0.5F, 0.62F, 0.78F};

    private static final Map<BlockEntity, Links> LINKS = new WeakHashMap<>();

    private PipePortRenderer() {
    }

    /** Client bookkeeping of which sides had a pipe at the last frame, and since when. */
    private static final class Links {
        boolean known;
        int mask;
        final long[] changedAt = new long[6];

        /**
         * Notes which sides gained or lost a pipe since the last call, so a connect or disconnect
         * animation can play from the moment it changed. The first call only records the current
         * state: pipes that were already attached when the chunk loaded appear fully docked instead
         * of all animating at once.
         */
        void refresh(int newMask, long gameTime) {
            for (int i = 0; i < 6; i++) {
                if (!known) {
                    changedAt[i] = gameTime - 1000;
                } else if (((newMask ^ mask) & (1 << i)) != 0) {
                    changedAt[i] = gameTime;
                }
            }
            known = true;
            mask = newMask;
        }

        boolean linked(Direction side) {
            return (mask & (1 << side.get3DDataValue())) != 0;
        }
    }

    /** Whether the neighbour on {@code side} is a pipe that has an arm pointing at the block at {@code pos}. */
    public static boolean pipeLinkedAt(Level level, BlockPos pos, Direction side) {
        BlockState neighbour = level.getBlockState(pos.relative(side));
        return neighbour.getBlock() instanceof PipeBlock && neighbour.getValue(PipeBlock.propertyFor(side.getOpposite()));
    }

    /**
     * Draws every pipe connection of {@code be}: first the textured flange and collar (cutout layer),
     * then the solid core lamp, then all the additive glow, so each layer is only fetched once. Call
     * it before drawing anything else that fetches a buffer, since it relies on those switches to flush.
     *
     * @param active whether light packets should currently flow outwards (a craft completing, say)
     * @param color  the beam's colour, or {@link #DEFAULT_COLOR}
     */
    public static void render(BlockEntity be, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                              int packedLight, boolean active, float[] color) {
        Level level = be.getLevel();
        if (level == null) {
            return;
        }
        BlockPos pos = be.getBlockPos();
        int mask = 0;
        for (Direction dir : Direction.values()) {
            if (pipeLinkedAt(level, pos, dir)) {
                mask |= 1 << dir.get3DDataValue();
            }
        }
        Links links = LINKS.computeIfAbsent(be, key -> new Links());
        links.refresh(mask, level.getGameTime());

        float time = level.getGameTime() + partialTick;
        Direction[] ports = new Direction[6];
        float[] dock = new float[6];
        int count = 0;
        for (Direction dir : Direction.values()) {
            float age = time - links.changedAt[dir.get3DDataValue()];
            boolean linked = links.linked(dir);
            if (!linked && age >= UNDOCK_TICKS) {
                continue;
            }
            ports[count] = dir;
            dock[count] = linked ? Math.min(1F, age / DOCK_TICKS) : 1F - Math.min(1F, age / UNDOCK_TICKS);
            count++;
        }
        if (count == 0) {
            return;
        }

        // Always the dark pipe frame: a pipe's own particle icon can be its coloured plate.
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(GENERIC_PIPE_TEXTURE);
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer textured = bufferSource.getBuffer(Sheets.cutoutBlockSheet());
        for (int i = 0; i < count; i++) {
            renderCollar(textured, pose, sprite, ports[i], dock[i], portLight(level, pos, ports[i], packedLight));
        }
        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < count; i++) {
            renderCoreLamp(solid, pose, ports[i], dock[i], time, color);
        }
        // Fetching the glow buffer after the solid pieces flushes them first, so the glow draws on top.
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        for (int i = 0; i < count; i++) {
            Direction dir = ports[i];
            boolean linked = links.linked(dir);
            float sinceChange = time - links.changedAt[dir.get3DDataValue()];
            renderBeam(glow, pose, dir, dock[i], time, sinceChange, linked, active, color);
            if (linked && sinceChange < FLASH_TICKS) {
                renderFlash(glow, pose, dir, sinceChange / FLASH_TICKS, color);
            }
        }
    }

    /** The brighter of the block's own light and the pipe cell's, since an opaque block samples near-black inside itself. */
    private static int portLight(Level level, BlockPos pos, Direction side, int blockLight) {
        int outside = LevelRenderer.getLightColor(level, pos.relative(side));
        return LightTexture.pack(Math.max(LightTexture.block(blockLight), LightTexture.block(outside)),
                Math.max(LightTexture.sky(blockLight), LightTexture.sky(outside)));
    }

    /** Overshoots slightly before settling, so the port seems to snap into its socket. */
    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1F;
        float u = t - 1F;
        return 1F + c3 * u * u * u + c1 * u * u;
    }

    /**
     * The textured part: a plate filling the opening of the pipe's own socket flange (which reaches
     * 1/16 into this block), a narrower collar stepping down from it, and four posts continuing the
     * pipe's corner posts (6..7 and 9..10 of 16) from the face inwards — so the pipe's frame arm runs
     * into the block without a gap or a seam. While docking, the whole thing opens out like an iris and slides out from just inside the face.
     */
    private static void renderCollar(VertexConsumer consumer, Matrix4f pose, TextureAtlasSprite sprite, Direction dir,
                                     float dock, int light) {
        float eased = easeOutBack(dock);
        float scale = 0.55F + 0.45F * eased;
        float slide = (1F - Math.min(1F, eased)) * 0.1F;
        ring(consumer, pose, sprite, dir, 4F * scale, 2.6F * scale, 0F + slide, 0.9F / 16F + slide, light);
        ring(consumer, pose, sprite, dir, 3.2F * scale, 2F * scale, 0.9F / 16F + slide, 1.8F / 16F + slide, light);
        float post0 = 1F / 16F * scale;
        float post1 = 2F / 16F * scale;
        for (int su = -1; su <= 1; su += 2) {
            for (int sv = -1; sv <= 1; sv += 2) {
                float u0 = Math.min(su * post0, su * post1);
                float u1 = Math.max(su * post0, su * post1);
                float v0 = Math.min(sv * post0, sv * post1);
                float v1 = Math.max(sv * post0, sv * post1);
                float[][] b = portBounds(dir, u0, u1, v0, v1, slide, 3.2F / 16F + slide);
                PowerConduitRenderer.texturedBox(consumer, pose, sprite, light, b[0][0], b[0][1], b[0][2], b[1][0], b[1][1], b[1][2]);
            }
        }
    }

    /** A square ring {@code outer}/{@code inner} sixteenths from the face's centre, spanning the given depths (blocks) inward from the face plane. */
    private static void ring(VertexConsumer consumer, Matrix4f pose, TextureAtlasSprite sprite, Direction dir,
                             float outer, float inner, float depth0, float depth1, int light) {
        float o = outer / 16F;
        float i = inner / 16F;
        float[][][] parts = {
                portBounds(dir, -o, o, i, o, depth0, depth1),
                portBounds(dir, -o, o, -o, -i, depth0, depth1),
                portBounds(dir, -o, -i, -i, i, depth0, depth1),
                portBounds(dir, i, o, -i, i, depth0, depth1)
        };
        for (float[][] b : parts) {
            PowerConduitRenderer.texturedBox(consumer, pose, sprite, light, b[0][0], b[0][1], b[0][2], b[1][0], b[1][1], b[1][2]);
        }
    }

    /** A small lamp in the middle of the port that breathes while idle. */
    private static void renderCoreLamp(VertexConsumer consumer, Matrix4f pose, Direction dir, float dock, float time, float[] color) {
        float breathe = 0.3F + 0.12F * (float) Math.sin(time * 0.12F);
        float size = 0.03F * Math.min(1F, dock);
        float[][] b = portBounds(dir, -size, size, -size, size, 0.012F, 0.03F);
        PowerConduitRenderer.box(consumer, pose, b[0][0], b[0][1], b[0][2], b[1][0], b[1][1], b[1][2],
                color[0] * breathe, color[1] * breathe, color[2] * breathe, 1F);
    }

    /**
     * The glowing beam from the port into the interior, with light packets flowing along it: inwards
     * normally, outwards while {@code active}, faster and brighter then, and for the first moments
     * after docking a quick burst of packets runs in.
     */
    private static void renderBeam(VertexConsumer consumer, Matrix4f pose, Direction dir, float dock, float time,
                                   float sinceChange, boolean linked, boolean active, float[] color) {
        float length = (dir.getAxis() == Direction.Axis.Y ? BEAM_DEPTH_VERTICAL : BEAM_DEPTH_SIDE) * Math.min(1F, dock);
        if (length <= 0.002F) {
            return;
        }
        float start = 0.03F;
        float breathe = 0.28F + 0.1F * (float) Math.sin(time * 0.12F);
        float boost = active ? 1.3F : 1F;
        float beamAlpha = Math.min(1F, (breathe + (active ? 0.2F : 0F)) * Math.min(1F, dock));
        float[][] b = portBounds(dir, -BEAM_RADIUS, BEAM_RADIUS, -BEAM_RADIUS, BEAM_RADIUS, start, length);
        PowerConduitRenderer.box(consumer, pose, b[0][0], b[0][1], b[0][2], b[1][0], b[1][1], b[1][2],
                color[0], color[1], color[2], beamAlpha * 0.45F);
        float halo = BEAM_RADIUS * 2.5F;
        float[][] h = portBounds(dir, -halo, halo, -halo, halo, start, length);
        PowerConduitRenderer.box(consumer, pose, h[0][0], h[0][1], h[0][2], h[1][0], h[1][1], h[1][2],
                color[0], color[1], color[2], beamAlpha * 0.08F);
        if (!linked || dock < 1F) {
            return;
        }

        float speed = active ? 1F / 6F : 1F / 22F;
        // A burst right after docking: the packets run in twice as fast and the beam is at full power.
        if (sinceChange < DOCK_TICKS + 10F) {
            speed *= 2F;
            boost = Math.max(boost, 1.2F);
        }
        for (int k = 0; k < PACKETS_PER_BEAM; k++) {
            float f = (time * speed + (float) k / PACKETS_PER_BEAM) % 1F;
            float travel = active ? 1F - f : f;
            float d = start + PACKET_HALF_LENGTH + travel * (length - start - 2 * PACKET_HALF_LENGTH);
            float alpha = (float) Math.sin(Math.PI * f) * 0.5F * Math.min(1F, boost);
            float[][] p = portBounds(dir, -PACKET_RADIUS, PACKET_RADIUS, -PACKET_RADIUS, PACKET_RADIUS,
                    d - PACKET_HALF_LENGTH, d + PACKET_HALF_LENGTH);
            PowerConduitRenderer.box(consumer, pose, p[0][0], p[0][1], p[0][2], p[1][0], p[1][1], p[1][2],
                    Math.min(1F, color[0] + 0.25F), Math.min(1F, color[1] + 0.23F), Math.min(1F, color[2] + 0.22F), alpha);
        }
    }

    /** A square ring that expands from the port and fades — the "connected" pulse. */
    private static void renderFlash(VertexConsumer consumer, Matrix4f pose, Direction dir, float progress, float[] color) {
        float eased = 1F - (1F - progress) * (1F - progress);
        float half = 0.10F + 0.17F * eased;
        float thickness = 0.018F * (1F - 0.5F * progress);
        float alpha = 0.4F * (1F - progress);
        float depth = -0.004F;
        float[][][] parts = {
                portBounds(dir, -half, half, half - thickness, half, depth, depth + 0.01F),
                portBounds(dir, -half, half, -half, -half + thickness, depth, depth + 0.01F),
                portBounds(dir, -half, -half + thickness, -half + thickness, half - thickness, depth, depth + 0.01F),
                portBounds(dir, half - thickness, half, -half + thickness, half - thickness, depth, depth + 0.01F)
        };
        for (float[][] b : parts) {
            PowerConduitRenderer.box(consumer, pose, b[0][0], b[0][1], b[0][2], b[1][0], b[1][1], b[1][2],
                    Math.min(1F, color[0] + 0.1F), Math.min(1F, color[1] + 0.1F), Math.min(1F, color[2] + 0.12F), alpha);
        }
    }

    /**
     * Block-space bounds ({@code lo}, {@code hi}) of a box on the face towards {@code dir}: {@code u}
     * and {@code v} are offsets (blocks) from the face's centre along the two other axes in x/y/z
     * order, {@code depth} runs inward from the face plane (negative is outside the block).
     */
    private static float[][] portBounds(Direction dir, float u0, float u1, float v0, float v1, float depth0, float depth1) {
        float[] lo = new float[3];
        float[] hi = new float[3];
        int axis = dir.getAxis().ordinal();
        int lateral = 0;
        for (int i = 0; i < 3; i++) {
            if (i == axis) {
                boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                lo[i] = positive ? 1F - depth1 : depth0;
                hi[i] = positive ? 1F - depth0 : depth1;
            } else {
                lo[i] = 0.5F + (lateral == 0 ? u0 : v0);
                hi[i] = 0.5F + (lateral == 0 ? u1 : v1);
                lateral++;
            }
        }
        return new float[][]{lo, hi};
    }
}
