package net.okkara.logicraft.christmas.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;

/** Coloured boxes drawn from a block texture, shared by the Christmas decorations. */
final class ChristmasShapes {

    private ChristmasShapes() {
    }

    static TextureAtlasSprite sprite(String path) {
        return Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(path));
    }

    static void box(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] color, float alpha,
                    float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        for (Direction dir : Direction.values()) {
            face(consumer, pose, sprite, color, alpha, dir, x0, y0, z0, x1, y1, z1, light);
        }
    }

    /** One face of the box, with the box's own bounds so the same call draws a full cube face or a ribbon strip. */
    static void face(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, float[] color, float alpha, Direction dir,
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
            consumer.addVertex(matrix, v[i][0], v[i][1], v[i][2]).setColor(r, g, b, alpha)
                    .setUv(sprite.getU(uv[i][0]), sprite.getV(uv[i][1]))
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, dir.getStepX(), dir.getStepY(), dir.getStepZ());
        }
    }
}
