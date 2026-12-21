package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.okkara.logicraft.blockentity.ChunkRodBlockEntity;
import net.okkara.logicraft.christmas.client.ChristmasChunkRod;
import net.okkara.logicraft.christmas.client.ChristmasSnowman;
import net.okkara.logicraft.profiling.ChunkProfiler;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.Locale;

/**
 * Draws the four borders of a Chunk Rod's chunk as glowing walls of falling glyphs that sweep outwards from the rod,
 * and, for anyone standing inside the chunk, the facts about it written on the walls.
 */
public class ChunkRodRenderer implements BlockEntityRenderer<ChunkRodBlockEntity> {

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float BAND_UP = 18F;
    private static final float BAND_DOWN = 6F;
    private static final float REVEAL_SPEED = 0.9F;
    private static final float REVEAL_SOFT = 6F;
    private static final double GLYPH_RANGE = 64.0;
    private static final float PITCH = 0.5F;
    private static final int COLUMNS = (int) (16 / PITCH);
    private static final int ROWS = (int) ((BAND_UP + BAND_DOWN) / PITCH);
    private static final int TRAIL = 12;
    private static final int TICK_SEGMENTS = 20;
    private static final float PULSE_TRAVEL = 45F;
    private static final float PULSE_RADIUS = 16.5F;
    private static final float GLYPH_SCALE = 0.05F;
    private static final String[] GLYPHS = "0101234567890123456789ABCDEF<>/\\|:+=*".chars()
            .mapToObj(c -> String.valueOf((char) c)).toArray(String[]::new);

    /** Where each wall starts, which way it runs and which way is inwards; walked clockwise seen from above. */
    private static final int[][] WALLS = {
            {0, 0, 1, 0, 0, 1},
            {1, 0, 0, 1, -1, 0},
            {1, 1, -1, 0, 0, -1},
            {0, 1, 0, -1, 1, 0},
    };
    private static final String[] COMPASS = {"N", "E", "S", "W"};
    // The colours of the Remote Vault inventory; the panel itself is solid so the rain behind it can't show through and flicker.
    private static final int CYAN = 0xFF50EBD2;
    private static final int EMERALD = 0xFF3CEB96;
    private static final int DIM = 0xFF7FB5AE;
    private static final int PANEL_GLASS = 0xFF07181E;
    private static final int GRAPH_BACKDROP = 0xFF020B0E;
    private static final float TEXT_SCALE = 0.6F;

    private final Font font;

    public ChunkRodRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.getFont();
    }

    @Override
    public boolean shouldRenderOffScreen(ChunkRodBlockEntity rod) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 192;
    }

    /** The whole chunk column, so the borders are drawn even when the rod itself is out of sight. */
    @Override
    public AABB getRenderBoundingBox(ChunkRodBlockEntity rod) {
        ChunkPos chunk = rod.chunkPos();
        BlockPos pos = rod.getBlockPos();
        return new AABB(chunk.getMinBlockX(), pos.getY() - BAND_DOWN, chunk.getMinBlockZ(),
                chunk.getMaxBlockX() + 1, pos.getY() + BAND_UP, chunk.getMaxBlockZ() + 1);
    }

    @Override
    public void render(ChunkRodBlockEntity rod, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        Level level = rod.getLevel();
        if (level == null) {
            return;
        }
        ChristmasSnowman.renderIfActive(rod, poseStack, bufferSource, packedLight);
        float time = level.getGameTime() + partialTick;
        boolean bordersShown = rod.mode() != ChunkRodBlockEntity.MODE_OFF;
        if (bordersShown && Float.isNaN(rod.clientRevealStart())) {
            rod.setClientRevealStart(time);
        }
        float reveal = (time - rod.clientRevealStart()) * REVEAL_SPEED;

        BlockPos pos = rod.getBlockPos();
        ChunkPos chunk = rod.chunkPos();
        float minX = chunk.getMinBlockX() - pos.getX();
        float minZ = chunk.getMinBlockZ() - pos.getZ();
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float camX = (float) (camera.x - pos.getX());
        float camZ = (float) (camera.z - pos.getZ());
        boolean inside = camX >= minX && camX <= minX + 16 && camZ >= minZ && camZ <= minZ + 16;

        Matrix4f matrix = poseStack.last().pose();
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        if (bordersShown) {
            for (int wall = 0; wall < 4; wall++) {
                drawWall(glow, matrix, wall, minX, minZ, reveal);
            }
            drawCorners(glow, matrix, minX, minZ, reveal);
        }
        // The rod's own activity shows whatever the borders are doing.
        if (rod.loading()) {
            drawTickRing(glow, matrix, 0.34F, 0.38F, time, false);
            drawTickRing(glow, matrix, 0.74F, 0.30F, time, true);
            if (Float.isNaN(rod.clientWakeStart())) {
                rod.setClientWakeStart(time);
            }
            drawWakePulse(glow, matrix, minX, minZ, time - rod.clientWakeStart());
        }
        if (!bordersShown) {
            return;
        }
        double rangeSqr = GLYPH_RANGE * GLYPH_RANGE;
        for (int wall = 0; wall < 4; wall++) {
            if (wallDistanceSqr(wall, minX, minZ, camX, camZ) <= rangeSqr) {
                drawRain(poseStack, bufferSource, wall, minX, minZ, camX, camZ, time, reveal);
            }
        }
        if (inside && rod.mode() == ChunkRodBlockEntity.MODE_FULL && reveal > 8) {
            drawLabels(poseStack, bufferSource, rod, pos, minX, minZ);
        }
    }

    private static float wallX(int wall, float minX, float t) {
        int[] w = WALLS[wall];
        return minX + w[0] * 16 + w[2] * t;
    }

    private static float wallZ(int wall, float minZ, float t) {
        int[] w = WALLS[wall];
        return minZ + w[1] * 16 + w[3] * t;
    }

    private static float revealFactor(float reveal, float x, float z) {
        float dx = x - 0.5F;
        float dz = z - 0.5F;
        float distance = (float) Math.sqrt(dx * dx + dz * dz);
        return Math.max(0F, Math.min(1F, (reveal - distance) / REVEAL_SOFT));
    }

    private static double wallDistanceSqr(int wall, float minX, float minZ, float camX, float camZ) {
        double best = Double.MAX_VALUE;
        for (int t = 0; t <= 16; t += 2) {
            double dx = wallX(wall, minX, t) - camX;
            double dz = wallZ(wall, minZ, t) - camZ;
            best = Math.min(best, dx * dx + dz * dz);
        }
        return best;
    }

    private static void drawWall(VertexConsumer vc, Matrix4f m, int wall, float minX, float minZ, float reveal) {
        for (int i = 0; i < 16; i++) {
            float x0 = wallX(wall, minX, i);
            float z0 = wallZ(wall, minZ, i);
            float x1 = wallX(wall, minX, i + 1);
            float z1 = wallZ(wall, minZ, i + 1);
            float f = revealFactor(reveal, (x0 + x1) / 2, (z0 + z1) / 2);
            if (f <= 0) {
                continue;
            }
            float top = BAND_UP * f;
            float bottom = -BAND_DOWN * f;
            float a = 0.2F * f;
            // The leading edge of the sweep flashes white.
            float flash = f < 1 ? 1 - f : 0;
            int r = (int) (40 + 215 * flash);
            int g = (int) (230 + 25 * flash);
            int b = (int) (150 + 85 * flash);
            quad(vc, m, x0, 0, z0, x1, 0, z1, x1, top, z1, x0, top, z0, r, g, b, a, a, 0, 0);
            quad(vc, m, x0, bottom, z0, x1, bottom, z1, x1, 0, z1, x0, 0, z0, r, g, b, 0, 0, a, a);
            float line = Math.min(1F, f * 2);
            quad(vc, m, x0, -0.04F, z0, x1, -0.04F, z1, x1, 0.04F, z1, x0, 0.04F, z0, 150, 255, 215, line * 0.9F, line * 0.9F, line * 0.9F, line * 0.9F);
        }
    }

    private static void drawCorners(VertexConsumer vc, Matrix4f m, float minX, float minZ, float reveal) {
        for (int corner = 0; corner < 4; corner++) {
            float x = minX + (corner == 1 || corner == 2 ? 16 : 0);
            float z = minZ + (corner >= 2 ? 16 : 0);
            float f = revealFactor(reveal, x, z);
            if (f <= 0) {
                continue;
            }
            float top = BAND_UP * f;
            float bottom = -BAND_DOWN * f;
            float a = 0.8F * f;
            float w = 0.06F;
            quad(vc, m, x - w, 0, z, x + w, 0, z, x + w, top, z, x - w, top, z, 120, 255, 200, a, a, 0, 0);
            quad(vc, m, x - w, bottom, z, x + w, bottom, z, x + w, 0, z, x - w, 0, z, 120, 255, 200, 0, 0, a, a);
            quad(vc, m, x, 0, z - w, x, 0, z + w, x, top, z + w, x, top, z - w, 120, 255, 200, a, a, 0, 0);
            quad(vc, m, x, bottom, z - w, x, bottom, z + w, x, 0, z + w, x, 0, z - w, 120, 255, 200, 0, 0, a, a);
        }
    }

    /** A ring of segments around the rod with a lit head that steps one segment every game tick, like a clock hand. */
    private static void drawTickRing(VertexConsumer vc, Matrix4f m, float y, float radius, float time, boolean reverse) {
        int head = (int) Math.floor(time);
        float frac = time - head;
        float step = (float) (Math.PI * 2 / TICK_SEGMENTS);
        for (int i = 0; i < TICK_SEGMENTS; i++) {
            int behind = Math.floorMod(reverse ? i - head : head - i, TICK_SEGMENTS);
            float lit = Math.max(0F, 1F - (behind + frac) / 9F);
            lit *= lit;
            boolean marker = i % 5 == 0;
            float a = 0.3F + 0.7F * lit;
            int r = (int) (70 + 150 * lit);
            int g = (int) (240 + 15 * lit);
            int b = (int) (150 + 85 * lit);
            float a0 = i * step;
            float a1 = a0 + step * 0.8F;
            float x0 = 0.5F + radius * (float) Math.cos(a0);
            float z0 = 0.5F + radius * (float) Math.sin(a0);
            float x1 = 0.5F + radius * (float) Math.cos(a1);
            float z1 = 0.5F + radius * (float) Math.sin(a1);
            float h = marker ? 0.05F : 0.022F;
            quad(vc, m, x0, y - h, z0, x1, y - h, z1, x1, y + h, z1, x0, y + h, z0, r, g, b, a, a, a, a);
            float ix0 = 0.5F + (radius - 0.025F) * (float) Math.cos(a0);
            float iz0 = 0.5F + (radius - 0.025F) * (float) Math.sin(a0);
            float ix1 = 0.5F + (radius - 0.025F) * (float) Math.cos(a1);
            float iz1 = 0.5F + (radius - 0.025F) * (float) Math.sin(a1);
            float ox0 = 0.5F + (radius + 0.025F) * (float) Math.cos(a0);
            float oz0 = 0.5F + (radius + 0.025F) * (float) Math.sin(a0);
            float ox1 = 0.5F + (radius + 0.025F) * (float) Math.cos(a1);
            float oz1 = 0.5F + (radius + 0.025F) * (float) Math.sin(a1);
            quad(vc, m, ix0, y, iz0, ix1, y, iz1, ox1, y, oz1, ox0, y, oz0, r, g, b, a, a, a, a);
        }
    }

    /** One square shock wave that leaves the rod and runs out to the chunk borders, clipped to the chunk. */
    private static void drawWakePulse(VertexConsumer vc, Matrix4f m, float minX, float minZ, float age) {
        if (age >= PULSE_TRAVEL) {
            return;
        }
        float progress = age / PULSE_TRAVEL;
        float eased = 1 - (1 - progress) * (1 - progress);
        float half = 0.4F + eased * PULSE_RADIUS;
        float a = 0.5F * (float) Math.pow(1 - progress, 1.5) * Math.min(1F, age / 3F);
        float trail = Math.min(half, 0.9F);
        float maxX = minX + 16;
        float maxZ = minZ + 16;
        for (int side = 0; side < 4; side++) {
            // The line of the square's side, and where it runs along (clipped to the chunk).
            boolean alongZ = side % 2 == 0;
            float line = 0.5F + (side == 0 || side == 3 ? half : -half);
            float lo = Math.max(0.5F - half, alongZ ? minZ : minX);
            float hi = Math.min(0.5F + half, alongZ ? maxZ : maxX);
            if (line < (alongZ ? minX : minZ) - 0.05F || line > (alongZ ? maxX : maxZ) + 0.05F || lo >= hi) {
                continue;
            }
            float inward = line + (side == 0 || side == 3 ? -trail : trail);
            if (alongZ) {
                quad(vc, m, line, 0, lo, line, 0, hi, line, 2.5F, hi, line, 2.5F, lo, 120, 255, 215, a, a, 0, 0);
                quad(vc, m, line, -1.5F, lo, line, -1.5F, hi, line, 0, hi, line, 0, lo, 120, 255, 215, 0, 0, a, a);
                quad(vc, m, inward, 0.03F, lo, inward, 0.03F, hi, line, 0.03F, hi, line, 0.03F, lo, 150, 255, 225, 0, 0, a, a);
            } else {
                quad(vc, m, lo, 0, line, hi, 0, line, hi, 2.5F, line, lo, 2.5F, line, 120, 255, 215, a, a, 0, 0);
                quad(vc, m, lo, -1.5F, line, hi, -1.5F, line, hi, 0, line, lo, 0, line, 120, 255, 215, 0, 0, a, a);
                quad(vc, m, lo, 0.03F, inward, hi, 0.03F, inward, hi, 0.03F, line, lo, 0.03F, line, 150, 255, 225, 0, 0, a, a);
            }
        }
    }

    /** Emits the quad twice, once per winding, so it shows from both sides whatever the render type culls. */
    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, float a0, float a1, float a2, float a3) {
        vertex(vc, m, x0, y0, z0, r, g, b, a0);
        vertex(vc, m, x1, y1, z1, r, g, b, a1);
        vertex(vc, m, x2, y2, z2, r, g, b, a2);
        vertex(vc, m, x3, y3, z3, r, g, b, a3);
        vertex(vc, m, x3, y3, z3, r, g, b, a3);
        vertex(vc, m, x2, y2, z2, r, g, b, a2);
        vertex(vc, m, x1, y1, z1, r, g, b, a1);
        vertex(vc, m, x0, y0, z0, r, g, b, a0);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, float z, int r, int g, int b, float a) {
        if (ChristmasChunkRod.active()) {
            int[] tinted = ChristmasChunkRod.tint(r, g, b, y);
            r = tinted[0];
            g = tinted[1];
            b = tinted[2];
        }
        vc.addVertex(m, x, y, z).setColor(r, g, b, Math.max(0, Math.min(255, Math.round(a * 255))));
    }

    private void drawRain(PoseStack poseStack, MultiBufferSource bufferSource, int wall, float minX, float minZ,
                          float camX, float camZ, float time, float reveal) {
        int[] w = WALLS[wall];
        float wallPlaneX = wallX(wall, minX, 0);
        float wallPlaneZ = wallZ(wall, minZ, 0);
        // Glyphs only face one way, so draw them on whichever side of the wall the camera is on.
        float side = ((camX - wallPlaneX) * w[4] + (camZ - wallPlaneZ) * w[5]) >= 0 ? 1F : -1F;
        float fx = w[4] * side;
        float fz = w[5] * side;
        Quaternionf facing = Axis.YP.rotationDegrees(fz > 0 ? 0 : fz < 0 ? 180 : fx > 0 ? 90 : -90);
        int cycle = ROWS + TRAIL;
        int timeBucket = (int) (time / 7);

        for (int column = 0; column < COLUMNS; column++) {
            float t = (column + 0.5F) * PITCH;
            float x = wallX(wall, minX, t) + fx * 0.03F;
            float z = wallZ(wall, minZ, t) + fz * 0.03F;
            float f = revealFactor(reveal, x, z);
            if (f < 0.15F) {
                continue;
            }
            int hash = mix(wall * 977 + column * 131 + 17);
            float speed = 0.3F + (hash >>> 8 & 0xFF) / 255F * 0.4F;
            float head = (time * speed + (hash & 0xFFFF) / 65535F * cycle) % cycle;
            int headRow = (int) head;
            for (int k = 0; k < TRAIL; k++) {
                int row = headRow - k;
                if (row < 0 || row >= ROWS) {
                    continue;
                }
                float y = BAND_UP - row * PITCH;
                float vertical = y >= 0 ? 1.2F - y / 15F : 1F + y / BAND_DOWN;
                float alpha = f * Math.max(0F, Math.min(1F, vertical)) * (1F - k / (float) TRAIL);
                int alphaByte = Math.round(alpha * 255);
                if (alphaByte < 12) {
                    continue;
                }
                int color = k == 0
                        ? alphaByte << 24 | 215 << 16 | 255 << 8 | 235
                        : alphaByte << 24 | 60 << 16 | 235 << 8 | 150;
                int glyphHash = mix(hash + row * 31 + (k == 0 ? (int) (time / 2) : timeBucket));
                String glyph = ChristmasChunkRod.glyph(GLYPHS[Math.floorMod(glyphHash, GLYPHS.length)], glyphHash);
                drawGlyph(poseStack, bufferSource, glyph, x, y, z, facing, GLYPH_SCALE, ChristmasChunkRod.active() ? ChristmasChunkRod.tintArgb(color, y) : color, false);
            }
        }
    }

    /** Draws text centred on a point, facing the way the quaternion turns +Z. */
    private void drawGlyph(PoseStack poseStack, MultiBufferSource bufferSource, String text, float x, float y, float z,
                           Quaternionf facing, float scale, int color, boolean shadow) {
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        poseStack.mulPose(facing);
        poseStack.scale(scale, -scale, scale);
        font.drawInBatch(text, -font.width(text) / 2F, -font.lineHeight / 2F, color, shadow, poseStack.last().pose(),
                bufferSource, Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
        poseStack.popPose();
    }

    private void drawLabels(PoseStack poseStack, MultiBufferSource bufferSource, ChunkRodBlockEntity rod, BlockPos pos,
                            float minX, float minZ) {
        int cyan = 0xFF50EBD2;
        for (int wall = 0; wall < 4; wall++) {
            if (wall == rod.panelSide()) {
                continue;
            }
            int[] w = WALLS[wall];
            float x = wallX(wall, minX, 8) + w[4] * 0.1F;
            float z = wallZ(wall, minZ, 8) + w[5] * 0.1F;
            Quaternionf facing = Axis.YP.rotationDegrees(w[5] > 0 ? 0 : w[5] < 0 ? 180 : w[4] > 0 ? 90 : -90);
            boolean alongX = wall % 2 == 0;
            int border = alongX ? Math.round(minZ + pos.getZ() + w[1] * 16) : Math.round(minX + pos.getX() + w[0] * 16);
            drawGlyph(poseStack, bufferSource, COMPASS[wall], x, 14.5F, z, facing, 0.3F, 0xC0000000 | (cyan & 0xFFFFFF), false);
            drawGlyph(poseStack, bufferSource, (alongX ? "Z " : "X ") + border, x, 12.3F, z, facing, 0.09F, cyan, false);
        }
        drawPanel(poseStack, bufferSource, rod, pos, minX, minZ);
    }

    private void drawPanel(PoseStack poseStack, MultiBufferSource bufferSource, ChunkRodBlockEntity rod, BlockPos pos,
                           float minX, float minZ) {
        ChunkPos chunk = rod.chunkPos();
        Level level = rod.getLevel();
        String biome = level.getBiome(pos).unwrapKey().map(key -> key.location().getPath()).orElse("unknown")
                .replace('_', ' ').toUpperCase(Locale.ROOT);
        String[][] lines = {
                {"CHUNK", chunk.x + ", " + chunk.z},
                {"X RANGE", chunk.getMinBlockX() + " .. " + chunk.getMaxBlockX()},
                {"Z RANGE", chunk.getMinBlockZ() + " .. " + chunk.getMaxBlockZ()},
                {"REGION", "r." + (chunk.x >> 5) + "." + (chunk.z >> 5) + ".mca"},
                {"BIOME", biome},
                {"SLIME", rod.slime() < 0 ? "N/A" : rod.slime() == 1 ? "YES" : "NO"},
                {"FORCED", rod.forced() || rod.loading() ? "YES" : "NO"},
                {"ENTITIES", String.valueOf(rod.entities())},
                {"TILES", String.valueOf(rod.tiles())},
        };

        // Laid out in "screen pixels", one per 1/16 block, in the style of the Remote Vault inventory.
        float pixel = 1F / 16F;
        int width = 250;
        int height = 132;
        int divider = 140;
        float originY = 11.8F;

        // The panel is written on the inner face of the chosen border, facing into the chunk.
        int[] w = WALLS[rod.panelSide()];
        poseStack.pushPose();
        poseStack.translate(wallX(rod.panelSide(), minX, 8) + w[4] * 0.06F, originY, wallZ(rod.panelSide(), minZ, 8) + w[5] * 0.06F);
        poseStack.mulPose(Axis.YP.rotationDegrees(w[5] > 0 ? 0 : w[5] < 0 ? 180 : w[4] > 0 ? 90 : -90));
        poseStack.translate(-width * pixel / 2, 0, 0);
        poseStack.scale(pixel, -pixel, pixel);
        VertexConsumer back = bufferSource.getBuffer(RenderType.textBackground());
        // Every layer sits a little in front of the one below, so nothing fights over the same depth and flickers.
        Matrix4f m = poseStack.last().pose();
        Matrix4f m1 = new Matrix4f(m).translate(0, 0, 0.4F);
        Matrix4f m2 = new Matrix4f(m).translate(0, 0, 0.8F);
        fill(back, m, 0, 0, width, height, PANEL_GLASS);
        for (int y = 2; y < height; y += 4) {
            fill(back, m1, 0, y, width, y + 1, 0x1080FFE6);
        }
        brackets(back, m2, width, height, 10, CYAN);
        fill(back, m2, 20, 0, width - 20, 1, 0x4050EBD2);
        fill(back, m1, divider, 14, divider + 1, height - 10, 0x3050EBD2);

        // Drawing any text ends this buffer, so every rectangle has to be added before the first string.
        int rightLeft = divider + 8;
        int rightWidth = width - rightLeft - 8;
        double budgetFraction = rod.loadMs() / 50.0;
        int loadColor = loadColor(budgetFraction);
        fill(back, m1, rightLeft, 28, rightLeft + rightWidth, 30, GRAPH_BACKDROP);
        fill(back, m2, rightLeft, 27, rightLeft + Math.max(1, Math.round(rightWidth * (float) Math.min(1.0, budgetFraction))), 31, loadColor);

        int graphTop = 56;
        int graphBottom = 84;
        float[] history = rod.history();
        float peak = 1F;
        for (float sample : history) {
            peak = Math.max(peak, sample * 1.15F);
        }
        fill(back, m1, rightLeft, graphTop, rightLeft + rightWidth, graphBottom, GRAPH_BACKDROP);
        fill(back, m2, rightLeft, graphBottom, rightLeft + rightWidth, graphBottom + 1, 0xFF2A7F76);
        fill(back, m2, rightLeft, graphTop, rightLeft + rightWidth, graphTop + 1, 0xFF174A46);
        float slot = rightWidth / (float) ChunkRodBlockEntity.HISTORY;
        for (int i = 0; i < history.length; i++) {
            float x = rightLeft + (ChunkRodBlockEntity.HISTORY - history.length + i) * slot;
            float barHeight = Math.max(1F, history[i] / peak * (graphBottom - graphTop - 1));
            fill(back, m2, x, graphBottom - barHeight, x + slot * 0.8F, graphBottom, loadColor(history[i] / 50.0));
        }

        poseStack.translate(0, 0, 1.6F);
        Matrix4f text = poseStack.last().pose();
        int left = 8;
        int valueLeft = left + 46;
        text(text, bufferSource, "// CHUNK SCAN", left, 6, EMERALD);
        for (int i = 0; i < lines.length; i++) {
            int y = 18 + i * 9;
            text(text, bufferSource, lines[i][0], left, y, CYAN);
            int color = switch (lines[i][1]) {
                case "YES" -> 0xFF7CFF9C;
                case "NO" -> 0xFFB0C8C8;
                default -> 0xFFFFFFFF;
            };
            text(text, bufferSource, fit(lines[i][1], divider - 6 - valueLeft), valueLeft, y, color);
        }
        text(text, bufferSource, "B BLOCK   E ENTITY", left, height - 16, DIM);

        text(text, bufferSource, "// TICK LOAD", rightLeft, 6, EMERALD);
        text(text, bufferSource, String.format(Locale.ROOT, "%.2f MS/TICK", rod.loadMs()), rightLeft, 17, 0xFFFFFFFF);
        text(text, bufferSource, String.format(Locale.ROOT, "%.1f%% OF 50 MS", budgetFraction * 100), rightLeft, 34, DIM);

        text(text, bufferSource, "HISTORY", rightLeft, 46, CYAN);
        String scaleLabel = String.format(Locale.ROOT, "%.1f MS", peak);
        text(text, bufferSource, scaleLabel, rightLeft + rightWidth - width(scaleLabel), 46, DIM);

        text(text, bufferSource, "TOP CONSUMERS", rightLeft, 90, CYAN);
        if (rod.top().isEmpty()) {
            text(text, bufferSource, "NO DATA YET", rightLeft, 100, DIM);
        }
        for (int i = 0; i < rod.top().size(); i++) {
            ChunkProfiler.Entry entry = rod.top().get(i);
            int y = 100 + i * 9;
            String ms = String.format(Locale.ROOT, "%.2f", entry.ms());
            int msWidth = width(ms);
            String name = entry.id().substring(entry.id().indexOf(':') + 1).replace('_', ' ').toUpperCase(Locale.ROOT);
            if (entry.count() > 1) {
                name += " x" + entry.count();
            }
            text(text, bufferSource, entry.blockEntity() ? "B" : "E", rightLeft, y, entry.blockEntity() ? EMERALD : 0xFFFFB02E);
            text(text, bufferSource, fit(name, rightWidth - msWidth - 12), rightLeft + 8, y, 0xFFFFFFFF);
            text(text, bufferSource, ms, rightLeft + rightWidth - msWidth, y, loadColor);
        }
        poseStack.popPose();
    }

    private static int loadColor(double budgetFraction) {
        return budgetFraction >= 0.5 ? 0xFFFF4A4A : budgetFraction > 0.1 ? 0xFFFFB02E : EMERALD;
    }

    /** Width in panel pixels; the text is drawn smaller than the font's natural size. */
    private int width(String text) {
        return Math.round(font.width(text) * TEXT_SCALE);
    }

    private void text(Matrix4f matrix, MultiBufferSource bufferSource, String text, int x, int y, int color) {
        Matrix4f scaled = new Matrix4f(matrix).scale(TEXT_SCALE, TEXT_SCALE, 1F);
        font.drawInBatch(text, x / TEXT_SCALE, y / TEXT_SCALE, color, false, scaled, bufferSource, Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
    }

    private String fit(String text, int pixels) {
        if (width(text) <= pixels) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.round((pixels - width("..")) / TEXT_SCALE)) + "..";
    }

    /** A flat rectangle in the panel's pixel space, visible from both sides. */
    private static void fill(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int argb) {
        vc.addVertex(m, x0, y0, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y0, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y1, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x0, y1, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x0, y1, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y1, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x1, y0, 0).setColor(argb).setLight(FULL_BRIGHT);
        vc.addVertex(m, x0, y0, 0).setColor(argb).setLight(FULL_BRIGHT);
    }

    private static void brackets(VertexConsumer vc, Matrix4f m, int width, int height, int length, int color) {
        fill(vc, m, 0, 0, length, 1, color);
        fill(vc, m, 0, 0, 1, length, color);
        fill(vc, m, width - length, 0, width, 1, color);
        fill(vc, m, width - 1, 0, width, length, color);
        fill(vc, m, 0, height - 1, length, height, color);
        fill(vc, m, 0, height - length, 1, height, color);
        fill(vc, m, width - length, height - 1, width, height, color);
        fill(vc, m, width - 1, height - length, width, height, color);
    }

    /** A cheap integer hash, so each column and glyph gets the same pseudo-random values every frame. */
    private static int mix(int value) {
        int h = value * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return h;
    }
}
