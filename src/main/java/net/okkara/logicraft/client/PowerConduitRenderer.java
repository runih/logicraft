package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.blockentity.pipe.ModularPipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.module.ModuleType;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Draws the power conduits inside a pipe: for every Power Converter whose power is routed through
 * the pipe (i.e. there's a paired Power module somewhere downstream), a hair-thin line down the
 * middle of the pipe in that converter's colour. Idle, it's just the dim line; while RF is actually
 * flowing the line brightens and same-coloured pulses slide along it. Where converters share a pipe
 * their colours blend — per arm, so the line goes back to each converter's own colour on the arms
 * only it uses. Drawn here rather than through the pipe's blockstate because blockstate properties
 * multiply a pipe's model count (a Modular pipe already sits near the client's memory limit — see
 * {@code ModularPipeBlock}), and because a block entity also knows <em>which way</em> the power is
 * travelling.
 *
 * <p>Pulses follow one shared global phase, so a pulse leaving one pipe's far face lines up with the
 * same pulse entering the next pipe: along the arm power arrives from they travel towards the
 * centre, along every other arm away from it.
 */
public class PowerConduitRenderer implements BlockEntityRenderer<PipeBlockEntity> {

    static final float LINE_RADIUS = 0.005F;
    static final float LINE_RADIUS_FLOWING = 0.007F;
    static final float PULSE_RADIUS = 0.012F;
    static final float PULSE_HALF_LENGTH = 0.07F;
    static final float PULSES_PER_BLOCK = 2F;
    static final float TICKS_PER_BLOCK = 16F;
    static final float IDLE_BRIGHTNESS = 0.6F;

    private final BlockRenderDispatcher blockRenderer;

    public PowerConduitRenderer(BlockEntityRendererProvider.Context context) {
        this.blockRenderer = context.getBlockRenderDispatcher();
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(PipeBlockEntity pipe) {
        net.minecraft.world.phys.AABB box = new net.minecraft.world.phys.AABB(pipe.getBlockPos());
        if (pipe instanceof ModularPipeBlockEntity modular) {
            for (java.util.List<net.minecraft.core.BlockPos> path : modular.extensionPaths()) {
                for (net.minecraft.core.BlockPos step : path) {
                    box = box.minmax(new net.minecraft.world.phys.AABB(step));
                }
            }
        }
        return box;
    }

    @Override
    public void render(PipeBlockEntity pipe, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        if (pipe.getLevel() == null) {
            return;
        }
        Matrix4f pose = poseStack.last().pose();
        if (pipe instanceof ModularPipeBlockEntity modular && !modular.extensionPaths().isEmpty()) {
            renderExtensionLinks(modular, partialTick, pose, bufferSource);
        }
        if (pipe.hasFacades()) {
            for (Direction dir : Direction.values()) {
                BlockState facade = pipe.facade(dir);
                if (facade != null) {
                    renderFacade(pipe, facade, dir, poseStack, bufferSource, packedLight, packedOverlay);
                }
            }
        }
        if (pipe.isFullyCovered()) {
            return;
        }
        if (pipe.plugMask() != 0) {
            VertexConsumer plugs = bufferSource.getBuffer(RenderType.debugQuads());
            for (Direction dir : Direction.values()) {
                if (pipe.isPlugged(dir)) {
                    plug(plugs, pose, dir);
                }
            }
        }
        List<PipeBlockEntity.PowerLine> lines = pipe.powerLines();
        BlockState pipeState = pipe.getBlockState();
        boolean hasPowerModule = pipe instanceof ModularPipeBlockEntity modular && modular.hasModule(ModuleType.POWER);
        if (!(pipeState.getBlock() instanceof PipeBlock pipeBlock) || !pipeBlock.isBareConnectionPipe()) {
            int usedArms = 0;
            for (PipeBlockEntity.PowerLine line : lines) {
                usedArms |= line.outArms() | (line.from() >= 0 ? 1 << line.from() : 0);
            }
            boolean reached = !lines.isEmpty() || pipe.isPowerReached();
            VertexConsumer lamps = bufferSource.getBuffer(RenderType.debugQuads());
            for (Direction dir : Direction.values()) {
                if (!hasLinkRing(pipe, pipeState, dir)) {
                    continue;
                }
                if ((usedArms & (1 << dir.get3DDataValue())) != 0) {
                    lamp(lamps, pose, dir, UPPER_LAMP_Y, GREEN);
                } else if (reached) {
                    lamp(lamps, pose, dir, UPPER_LAMP_Y, RED);
                }
                if (hasPowerModule) {
                    lamp(lamps, pose, dir, LOWER_LAMP_Y, AMBER);
                }
            }
        }
        if (lines.isEmpty()) {
            return;
        }

        // Per arm: the blended colour of every line using it, and whether power moves in/out along it.
        float[][] armColor = new float[6][];
        boolean[] armFlowing = new boolean[6];
        boolean[] pulseIn = new boolean[6];
        boolean[] pulseOut = new boolean[6];
        float[] allColor = blend(lines);
        boolean anyFlowing = false;
        for (Direction dir : Direction.values()) {
            int i = dir.get3DDataValue();
            List<PipeBlockEntity.PowerLine> using = new ArrayList<>();
            for (PipeBlockEntity.PowerLine line : lines) {
                if (i == line.from() || (line.outArms() & (1 << i)) != 0) {
                    using.add(line);
                    boolean incoming = i == line.from();
                    if (incoming ? line.flowing() : (line.flowArms() & (1 << i)) != 0) {
                        armFlowing[i] = true;
                        if (incoming) {
                            pulseIn[i] = true;
                        } else {
                            pulseOut[i] = true;
                        }
                    }
                }
            }
            if (!using.isEmpty()) {
                armColor[i] = blend(using);
            }
            anyFlowing |= armFlowing[i];
        }

        // The pipe's blockstate has no arm towards a converter (or an energy-only machine), so add a
        // short frame stub there, textured like the pipe itself, for the line to run through.
        BlockState state = pipe.getBlockState();
        if (state.getBlock() instanceof PipeBlock) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
            VertexConsumer textured = null;
            for (Direction dir : Direction.values()) {
                if (armColor[dir.get3DDataValue()] != null && !state.getValue(PipeBlock.propertyFor(dir))) {
                    if (textured == null) {
                        textured = bufferSource.getBuffer(Sheets.cutoutBlockSheet());
                    }
                    stub(textured, pose, sprite, dir, packedLight);
                }
            }
        }

        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        boolean centreFlowing = anyFlowing;
        for (PipeBlockEntity.PowerLine line : lines) {
            centreFlowing |= line.flowing();
        }
        float centreRadius = (centreFlowing ? LINE_RADIUS_FLOWING : LINE_RADIUS) + 0.001F;
        float cd = centreFlowing ? 1F : IDLE_BRIGHTNESS;
        box(solid, pose, 0.5F - centreRadius, 0.5F - centreRadius, 0.5F - centreRadius,
                0.5F + centreRadius, 0.5F + centreRadius, 0.5F + centreRadius, allColor[0] * cd, allColor[1] * cd, allColor[2] * cd, 1F);
        for (Direction dir : Direction.values()) {
            int i = dir.get3DDataValue();
            if (armColor[i] == null) {
                continue;
            }
            float dim = armFlowing[i] ? 1F : IDLE_BRIGHTNESS;
            armBox(solid, pose, dir, 0F, 0.5F, armFlowing[i] ? LINE_RADIUS_FLOWING : LINE_RADIUS,
                    armColor[i][0] * dim, armColor[i][1] * dim, armColor[i][2] * dim, 1F);
        }
        if (!centreFlowing) {
            return;
        }
        // Fetching the additive glow buffer after the lines flushes them first, so the pulses draw on top.
        VertexConsumer glow = bufferSource.getBuffer(RenderType.lightning());
        float time = (pipe.getLevel().getGameTime() + partialTick) / TICKS_PER_BLOCK;
        for (int pulse = 0; pulse < PULSES_PER_BLOCK; pulse++) {
            float f = (time + pulse / PULSES_PER_BLOCK) % 1F;
            for (Direction dir : Direction.values()) {
                int i = dir.get3DDataValue();
                boolean incoming = f < 0.5F;
                if (armColor[i] == null || !(incoming ? pulseIn[i] : pulseOut[i])) {
                    continue;
                }
                float centre = incoming ? 0.5F - f : f - 0.5F;
                float from = Math.max(0F, centre - PULSE_HALF_LENGTH);
                float to = Math.min(0.5F, centre + PULSE_HALF_LENGTH);
                if (to > from) {
                    armBox(glow, pose, dir, from, to, PULSE_RADIUS, armColor[i][0], armColor[i][1], armColor[i][2], 0.9F);
                }
            }
        }
    }

    /**
     * Whether this arm is where the old blockstate-driven link-diode band used to sit: a plain arm
     * to another pipe, except between two Connection pipes, and except on the one side (if any)
     * attached to an inventory instead of another pipe — the socket connector's own spot, not a
     * pipe-to-pipe link. {@code SOCKET} isn't a blockstate property any more — see {@link
     * PipeBlock#facadeModelPrefix} — so this reads the block entity's own synced attachment side(s)
     * instead of a blockstate value.
     */
    private static boolean hasLinkRing(PipeBlockEntity pipe, BlockState state, Direction dir) {
        if (!(state.getBlock() instanceof PipeBlock) || !state.getValue(PipeBlock.propertyFor(dir))) {
            return false;
        }
        if (pipe.attachedInventorySides().contains(dir)) {
            return false;
        }
        Block neighbour = pipe.getLevel().getBlockState(pipe.getBlockPos().relative(dir)).getBlock();
        return neighbour instanceof PipeBlock pipeNeighbour
                && !(((PipeBlock) state.getBlock()).isBareConnectionPipe() && pipeNeighbour.isBareConnectionPipe());
    }

    private static final float UPPER_LAMP_Y = 8.5F;
    private static final float LOWER_LAMP_Y = 7F;
    private static final float[] AMBER = {1F, 0.65F, 0.1F};
    private static final float[] GREEN = {0.2F, 0.9F, 0.3F};
    private static final float[] RED = {0.95F, 0.15F, 0.1F};

    /**
     * Lights one of the two small lamps on the side bar of the link-diode band of the arm towards
     * {@code dir}; an unlit lamp is just the baked dark dot. Built in the north-facing frame of
     * pipe_link_diode_*.json and rotated like the blockstate rotates that model.
     */
    private static void lamp(VertexConsumer consumer, Matrix4f pose, Direction dir, float yLo, float[] color) {
        float[] p0 = rotateToArm(dir, 9.95F, yLo - 0.05F, 0.15F);
        float[] p1 = rotateToArm(dir, 10.2F, yLo + 0.55F, 0.55F);
        box(consumer, pose, Math.min(p0[0], p1[0]), Math.min(p0[1], p1[1]), Math.min(p0[2], p1[2]),
                Math.max(p0[0], p1[0]), Math.max(p0[1], p1[1]), Math.max(p0[2], p1[2]), color[0], color[1], color[2], 1F);
    }

    /** A point (1/16 units) of the north-facing arm frame, rotated onto the arm towards {@code dir} and returned in block units. */
    private static float[] rotateToArm(Direction dir, float x, float y, float z) {
        float dx = x - 8F;
        float dy = y - 8F;
        float dz = z - 8F;
        float rx = dx;
        float ry = dy;
        float rz = dz;
        switch (dir) {
            case EAST -> { rx = -dz; rz = dx; }
            case SOUTH -> { rx = -dx; rz = -dz; }
            case WEST -> { rx = dz; rz = -dx; }
            case UP -> { ry = -dz; rz = dy; }
            case DOWN -> { ry = dz; rz = -dy; }
            default -> { }
        }
        return new float[]{(8F + rx) / 16F, (8F + ry) / 16F, (8F + rz) / 16F};
    }

    /** The block's own model squashed into a 2/16 thick panel against {@code dir}'s side of the cell. */
    private void renderFacade(PipeBlockEntity pipe, BlockState facade, Direction dir, PoseStack poseStack, MultiBufferSource bufferSource,
                              int packedLight, int packedOverlay) {
        FacadeMode mode = pipe.facadeMode(dir);
        BlockState pipeState = pipe.getBlockState();
        if (mode == FacadeMode.OPEN && pipeState.hasProperty(PipeBlock.propertyFor(dir)) && !pipeState.getValue(PipeBlock.propertyFor(dir))) {
            mode = FacadeMode.COVER;
        }
        if (facade.is(Blocks.GRASS_BLOCK) && dir.getAxis().isHorizontal() && pipe.getLevel() != null
                && pipe.getLevel().getBlockEntity(pipe.getBlockPos().above()) instanceof PipeBlockEntity above
                && above.facade(dir) != null && above.facade(dir).is(Blocks.GRASS_BLOCK)) {
            facade = Blocks.DIRT.defaultBlockState();
        }
        FacadePanelRenderer.renderOnSide(facade, mode, pipe.facadeSocket(dir), dir, side -> pipe.facade(side) != null, poseStack, bufferSource, packedLight, packedOverlay);
    }

    /** A Pipe Plug: a small black rubber square pressed against the pipe's side. */
    private static void plug(VertexConsumer consumer, Matrix4f pose, Direction dir) {
        plugBox(consumer, pose, dir, 6F, 10F, 10F, 11.5F, 0.07F, 0.07F, 0.08F);
    }

    /** A box in 1/16 units: {@code lateralLo..lateralHi} on both axes across the pipe, {@code depthLo..depthHi} along {@code dir} from the block's centre-line origin. */
    private static void plugBox(VertexConsumer consumer, Matrix4f pose, Direction dir, float lateralLo, float lateralHi,
                                 float depthLo, float depthHi, float r, float g, float b) {
        float[] lo = {lateralLo / 16F, lateralLo / 16F, lateralLo / 16F};
        float[] hi = {lateralHi / 16F, lateralHi / 16F, lateralHi / 16F};
        int axis = dir.getAxis().ordinal();
        if (dir.getAxisDirection() == Direction.AxisDirection.POSITIVE) {
            lo[axis] = depthLo / 16F;
            hi[axis] = depthHi / 16F;
        } else {
            lo[axis] = 1F - depthHi / 16F;
            hi[axis] = 1F - depthLo / 16F;
        }
        box(consumer, pose, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2], r, g, b, 1F);
    }

    /** Four 1/16-thick frame bars along {@code dir}, from the pipe core's face to the edge of the block. */
    private static void stub(VertexConsumer consumer, Matrix4f pose, TextureAtlasSprite sprite, Direction dir, int light) {
        float[][] corners = {{6F / 16F, 7F / 16F}, {9F / 16F, 10F / 16F}};
        int axis = dir.getAxis().ordinal();
        for (float[] a : corners) {
            for (float[] b : corners) {
                float[] lo = new float[3];
                float[] hi = new float[3];
                int lateral = 0;
                for (int i = 0; i < 3; i++) {
                    if (i == axis) {
                        boolean positive = dir.getAxisDirection() == Direction.AxisDirection.POSITIVE;
                        lo[i] = positive ? 10F / 16F : 0F;
                        hi[i] = positive ? 1F : 6F / 16F;
                    } else {
                        float[] range = lateral++ == 0 ? a : b;
                        lo[i] = range[0];
                        hi[i] = range[1];
                    }
                }
                texturedBox(consumer, pose, sprite, light, lo[0], lo[1], lo[2], hi[0], hi[1], hi[2]);
            }
        }
    }

    static void texturedBox(VertexConsumer c, Matrix4f pose, TextureAtlasSprite s, int light,
                                     float x0, float y0, float z0, float x1, float y1, float z1) {
        texturedQuad(c, pose, s, light, 0.5F, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
        texturedQuad(c, pose, s, light, 1F, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        texturedQuad(c, pose, s, light, 0.8F, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
        texturedQuad(c, pose, s, light, 0.8F, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        texturedQuad(c, pose, s, light, 0.6F, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        texturedQuad(c, pose, s, light, 0.6F, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
    }

    private static void texturedQuad(VertexConsumer c, Matrix4f pose, TextureAtlasSprite s, int light, float shade,
                                      float ax, float ay, float az, float bx, float by, float bz,
                                      float cx, float cy, float cz, float dx, float dy, float dz) {
        float[][] v = {{ax, ay, az, 0, 0}, {bx, by, bz, 1, 0}, {cx, cy, cz, 1, 1}, {dx, dy, dz, 0, 1}};
        int[] order = {0, 1, 2, 3, 3, 2, 1, 0};
        for (int i : order) {
            c.addVertex(pose, v[i][0], v[i][1], v[i][2])
                    .setColor(shade, shade, shade, 1F)
                    .setUv(s.getU(v[i][3]), s.getV(v[i][4]))
                    .setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light)
                    .setNormal(0F, 1F, 0F);
        }
    }

    /** The average RGB (0..1) of the given lines' colours. */
    private static float[] blend(List<PipeBlockEntity.PowerLine> lines) {
        float r = 0;
        float g = 0;
        float b = 0;
        for (PipeBlockEntity.PowerLine line : lines) {
            r += (line.color() >> 16 & 0xFF) / 255F;
            g += (line.color() >> 8 & 0xFF) / 255F;
            b += (line.color() & 0xFF) / 255F;
        }
        int n = lines.size();
        return new float[]{r / n, g / n, b / n};
    }

    /** A box along {@code dir} down the pipe's centre line, spanning {@code from}..{@code to} blocks out from the centre. */
    /** A dotted line with brighter dots travelling along it, down the chain of pipes from a Crafting module to each linked Extension pipe. */
    private static void renderExtensionLinks(ModularPipeBlockEntity pipe, float partialTick, Matrix4f pose, MultiBufferSource bufferSource) {
        net.minecraft.core.BlockPos self = pipe.getBlockPos();
        VertexConsumer line = bufferSource.getBuffer(RenderType.debugQuads());
        VertexConsumer glow = null;
        float time = (pipe.getLevel().getGameTime() + partialTick) / 40F;
        for (java.util.List<net.minecraft.core.BlockPos> steps : pipe.extensionPaths()) {
            float[][] path = new float[steps.size()][];
            float[] lengths = new float[steps.size() - 1];
            float total = 0F;
            for (int i = 0; i < path.length; i++) {
                net.minecraft.core.BlockPos step = steps.get(i);
                path[i] = new float[]{0.5F + step.getX() - self.getX(), 0.5F + step.getY() - self.getY(), 0.5F + step.getZ() - self.getZ()};
                if (i > 0) {
                    lengths[i - 1] = dist(path[i - 1], path[i]);
                    total += lengths[i - 1];
                }
            }
            int dashes = Math.max(8, (int) (total * 10));
            for (int i = 1; i < dashes; i++) {
                float[] at = along(path, lengths, total * i / dashes);
                float r = 0.004F;
                box(line, pose, at[0] - r, at[1] - r, at[2] - r, at[0] + r, at[1] + r, at[2] + r, 0.2F, 0.6F, 0.7F, 1F);
            }
            if (glow == null) {
                glow = bufferSource.getBuffer(RenderType.lightning());
            }
            int dots = Math.max(2, (int) total);
            for (int k = 0; k < dots; k++) {
                float[] at = along(path, lengths, total * ((time + (float) k / dots) % 1F));
                float r = 0.02F;
                box(glow, pose, at[0] - r, at[1] - r, at[2] - r, at[0] + r, at[1] + r, at[2] + r, 0.4F, 0.95F, 1F, 0.9F);
            }
        }
    }

    private static float dist(float[] a, float[] b) {
        float dx = b[0] - a[0];
        float dy = b[1] - a[1];
        float dz = b[2] - a[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static float[] along(float[][] path, float[] lengths, float distance) {
        int seg = 0;
        while (seg < lengths.length - 1 && distance > lengths[seg]) {
            distance -= lengths[seg];
            seg++;
        }
        float f = lengths[seg] <= 0F ? 0F : Math.min(1F, distance / lengths[seg]);
        float[] a = path[seg];
        float[] b = path[seg + 1];
        return new float[]{a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f};
    }

    static void armBox(VertexConsumer consumer, Matrix4f pose, Direction dir, float from, float to,
                                float radius, float r, float g, float b, float a) {
        float lo = 0.5F + from;
        float hi = 0.5F + to;
        float cLo = 0.5F - radius;
        float cHi = 0.5F + radius;
        switch (dir) {
            case EAST -> box(consumer, pose, lo, cLo, cLo, hi, cHi, cHi, r, g, b, a);
            case WEST -> box(consumer, pose, 1F - hi, cLo, cLo, 1F - lo, cHi, cHi, r, g, b, a);
            case UP -> box(consumer, pose, cLo, lo, cLo, cHi, hi, cHi, r, g, b, a);
            case DOWN -> box(consumer, pose, cLo, 1F - hi, cLo, cHi, 1F - lo, cHi, r, g, b, a);
            case SOUTH -> box(consumer, pose, cLo, cLo, lo, cHi, cHi, hi, r, g, b, a);
            case NORTH -> box(consumer, pose, cLo, cLo, 1F - hi, cHi, cHi, 1F - lo, r, g, b, a);
        }
    }

    /** Every face, emitted with both windings so culling never hides it. */
    public static void box(VertexConsumer c, Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1,
                             float r, float g, float b, float a) {
        quad(c, pose, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        quad(c, pose, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        quad(c, pose, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r, g, b, a);
        quad(c, pose, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        quad(c, pose, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
        quad(c, pose, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r, g, b, a);
    }

    private static void quad(VertexConsumer c, Matrix4f pose,
                              float ax, float ay, float az, float bx, float by, float bz,
                              float cx, float cy, float cz, float dx, float dy, float dz,
                              float r, float g, float b, float a) {
        c.addVertex(pose, ax, ay, az).setColor(r, g, b, a);
        c.addVertex(pose, bx, by, bz).setColor(r, g, b, a);
        c.addVertex(pose, cx, cy, cz).setColor(r, g, b, a);
        c.addVertex(pose, dx, dy, dz).setColor(r, g, b, a);
        c.addVertex(pose, dx, dy, dz).setColor(r, g, b, a);
        c.addVertex(pose, cx, cy, cz).setColor(r, g, b, a);
        c.addVertex(pose, bx, by, bz).setColor(r, g, b, a);
        c.addVertex(pose, ax, ay, az).setColor(r, g, b, a);
    }
}
