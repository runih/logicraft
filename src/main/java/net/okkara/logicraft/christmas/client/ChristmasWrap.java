package net.okkara.logicraft.christmas.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.okkara.logicraft.block.storage.StorageVaultBlock;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;
import net.okkara.logicraft.christmas.ChristmasTheme;
import org.joml.Matrix4f;

/**
 * Christmas theme for the Storage Vault: the vault is wrapped like a present in red paper with green
 * ribbon, and gets a 3D bow on top when nothing sits above it. All six sides are covered, so the vault's
 * item display is switched off. Faces that touch another vault are left out so joined vaults form one big gift.
 */
public final class ChristmasWrap {

    /** Draws the wrapping if the theme is active. Returns true when it did, so the caller skips the vault's normal front display. */
    public static boolean renderIfActive(StorageVaultBlockEntity vault, PoseStack poseStack, MultiBufferSource bufferSource) {
        Level level = vault.getLevel();
        if (level == null || !ChristmasTheme.active()) {
            return false;
        }
        render(vault.getBlockState(), level, vault.getBlockPos(), poseStack, bufferSource);
        return true;
    }

    private static final float[] PAPER = {0.78F, 0.07F, 0.10F};
    private static final float[] RIBBON = {0.07F, 0.50F, 0.17F};
    private static final float PAPER_OFFSET = 0.004F;
    private static final float RIBBON_OFFSET = 0.010F;
    private static final float BAND_MIN = 6F / 16F;
    private static final float BAND_MAX = 10F / 16F;

    private ChristmasWrap() {
    }

    public static void render(BlockState state, Level level, BlockPos pos, PoseStack poseStack, MultiBufferSource bufferSource) {
        Direction facing = state.getValue(StorageVaultBlock.FACING);
        float alpha = ChristmasTheme.clientOpacity() / 100F;
        if (alpha <= 0F) {
            return;
        }
        VertexConsumer consumer = bufferSource.getBuffer(alpha < 1F ? Sheets.translucentCullBlockSheet() : Sheets.cutoutBlockSheet());
        TextureAtlasSprite concrete = sprite("block/white_concrete");
        TextureAtlasSprite wool = sprite("block/white_wool");
        PoseStack.Pose pose = poseStack.last();

        for (Direction dir : Direction.values()) {
            if (linked(state, dir)) {
                continue;
            }
            int light = LevelRenderer.getLightColor(level, pos.relative(dir));
            float o = PAPER_OFFSET;
            face(consumer, pose, concrete, PAPER, dir, -o, -o, -o, 1 + o, 1 + o, 1 + o, light);
        }

        boolean alongZ = facing.getAxis() == Direction.Axis.Z;
        for (Direction dir : Direction.values()) {
            if (linked(state, dir)) {
                continue;
            }
            int light = LevelRenderer.getLightColor(level, pos.relative(dir));
            float o = RIBBON_OFFSET;
            boolean bandAlongFacing = dir == Direction.UP || dir == Direction.DOWN || dir.getAxis() == facing.getAxis();
            boolean bandAcross = dir == Direction.UP || dir == Direction.DOWN || dir.getAxis() != facing.getAxis();
            if (bandAlongFacing) {
                if (alongZ) {
                    face(consumer, pose, wool, RIBBON, dir, BAND_MIN, -o, -o, BAND_MAX, 1 + o, 1 + o, light);
                } else {
                    face(consumer, pose, wool, RIBBON, dir, -o, -o, BAND_MIN, 1 + o, 1 + o, BAND_MAX, light);
                }
            }
            if (bandAcross) {
                if (alongZ) {
                    face(consumer, pose, wool, RIBBON, dir, -o, -o, BAND_MIN, 1 + o, 1 + o, BAND_MAX, light);
                } else {
                    face(consumer, pose, wool, RIBBON, dir, BAND_MIN, -o, -o, BAND_MAX, 1 + o, 1 + o, light);
                }
            }
        }

        if (level.getBlockState(pos.above()).isAir()) {
            int light = LevelRenderer.getLightColor(level, pos.above());
            poseStack.pushPose();
            poseStack.translate(0.5, 1 + RIBBON_OFFSET, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            bow(consumer, poseStack, wool, light);
            poseStack.popPose();
        }
    }

    private static boolean linked(BlockState state, Direction dir) {
        BooleanProperty property = switch (dir) {
            case NORTH -> BlockStateProperties.NORTH;
            case SOUTH -> BlockStateProperties.SOUTH;
            case EAST -> BlockStateProperties.EAST;
            case WEST -> BlockStateProperties.WEST;
            case UP -> BlockStateProperties.UP;
            case DOWN -> BlockStateProperties.DOWN;
        };
        return state.getValue(property);
    }

    private static TextureAtlasSprite sprite(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(path));
    }

    private static void bow(VertexConsumer consumer, PoseStack poseStack, TextureAtlasSprite wool, int light) {
        for (int side = 0; side < 2; side++) {
            poseStack.pushPose();
            if (side == 1) {
                poseStack.mulPose(Axis.YP.rotationDegrees(180));
            }
            poseStack.mulPose(Axis.ZP.rotationDegrees(28));
            PoseStack.Pose pose = poseStack.last();
            float t = 1.2F / 16F;
            float w = 1.6F / 16F;
            box(consumer, pose, wool, RIBBON, 1F / 16F, 0, -w, 7.5F / 16F, t, w, light);
            box(consumer, pose, wool, RIBBON, 1F / 16F, 4F / 16F, -w, 7.5F / 16F, 4F / 16F + t, w, light);
            box(consumer, pose, wool, RIBBON, 6.3F / 16F, 0, -w, 7.5F / 16F, 4F / 16F + t, w, light);
            poseStack.popPose();
        }
        PoseStack.Pose pose = poseStack.last();
        float k = 2F / 16F;
        box(consumer, pose, wool, RIBBON, -k, 0, -k, k, 3F / 16F, k, light);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-20));
        box(consumer, poseStack.last(), wool, RIBBON, -1.2F / 16F, 0, k, 1.2F / 16F, 0.6F / 16F, 6.5F / 16F, light);
        poseStack.popPose();
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(20));
        box(consumer, poseStack.last(), wool, RIBBON, -1.2F / 16F, 0, k, 1.2F / 16F, 0.6F / 16F, 6.5F / 16F, light);
        poseStack.popPose();
    }

    private static void box(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] color,
                            float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        for (Direction dir : Direction.values()) {
            face(consumer, pose, sprite, color, dir, x0, y0, z0, x1, y1, z1, light);
        }
    }

    /** One face of the box, with the box's own bounds so the same call draws a full cube face or a ribbon strip. */
    private static void face(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] color, Direction dir,
                             float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        float shade = switch (dir) {
            case UP -> 1F;
            case DOWN -> 0.5F;
            case NORTH, SOUTH -> 0.8F;
            default -> 0.6F;
        };
        float r = color[0] * shade;
        float g = color[1] * shade;
        float b = color[2] * shade;
        float[][] v = switch (dir) {
            case UP -> new float[][] {{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}};
            case DOWN -> new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}};
            case NORTH -> new float[][] {{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
            case SOUTH -> new float[][] {{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
            case EAST -> new float[][] {{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}};
            case WEST -> new float[][] {{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}};
        };
        Matrix4f matrix = pose.pose();
        float[][] uv = {{0, 1}, {1, 1}, {1, 0}, {0, 0}};
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(matrix, v[i][0], v[i][1], v[i][2]).setColor(r, g, b, ChristmasTheme.clientOpacity() / 100F)
                    .setUv(sprite.getU(uv[i][0]), sprite.getV(uv[i][1]))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, dir.getStepX(), dir.getStepY(), dir.getStepZ());
        }
    }
}
