package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.blockentity.fabricator.AbstractFabricatorBlockEntity;
import net.okkara.logicraft.christmas.client.ChristmasElves;
import net.okkara.logicraft.blockentity.fabricator.FabricatorAnimation;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the moving parts inside a Fabricator's glass shell: the item the selected recipe builds
 * rests on the support, gently moving, with a press above it. While a craft runs ({@link
 * AbstractFabricatorBlockEntity#craftProgress}) the ingredients fly in and merge into it, then the
 * press hammers it a few times (the beats in {@link FabricatorAnimation}). A {@link Layout} says
 * how the product sits: the Pipe Fabricator lays a pipe on its side, the Module Fabricator lays a
 * flat module down. Everything is measured in sixteenths of a block ("px") like the block model.
 */
public class FabricatorRenderer<T extends AbstractFabricatorBlockEntity> implements BlockEntityRenderer<T> {

    /**
     * @param itemCenterY where the middle of the product sits, in px
     * @param itemScale   on top of FIXED display's own halving
     * @param upright     false lays a flat item down on the support; true stands the model up and lays it along x (a pipe)
     * @param pressDownY  the press head's lowest point, in px
     * @param laser       draws a laser gantry that scans the product instead of a press that hammers it
     */
    public record Layout(float itemCenterY, float itemScale, boolean upright, float pressDownY, boolean laser) {
        public static final Layout PIPE = new Layout(6.8F, 1.2F, true, 8.9F, false);
        public static final Layout MODULE = new Layout(4.3F, 0.35F, false, 6.0F, true);
    }

    private static final float PX = 1F / 16F;
    /** How wide, in px, the module's surface is that the laser's -0.5..0.5 aim point spans. */
    private static final float LASER_RANGE = 5F;

    private static final float PRESS_REST_Y = 11F;
    private static final float PRESS_HEAD_HEIGHT = 1.2F;
    private static final float CEILING_Y = 13F;

    private static final float INGREDIENT_START_RADIUS = 0.36F;
    private static final float INGREDIENT_START_Y = 0.78F;

    private final ItemRenderer itemRenderer;
    private final Layout layout;
    private final float centerY;
    /** The press's accent stripe, matching the block's lid. */
    private final float[] accent;

    public FabricatorRenderer(BlockEntityRendererProvider.Context context, Layout layout, float[] accent) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
        this.layout = layout;
        this.centerY = layout.itemCenterY() * PX;
        this.accent = accent;
    }

    @Override
    public void render(T fabricator, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        Level level = fabricator.getLevel();
        if (level == null) {
            return;
        }
        float progress = fabricator.craftProgress(partialTick);
        float time = level.getGameTime() + partialTick;
        PipePortRenderer.render(fabricator, partialTick, poseStack, bufferSource, packedLight, progress > 0F, accent);
        ChristmasElves.renderIfActive(poseStack, bufferSource, time, progress >= 0F);

        if (layout.laser()) {
            renderLaser(progress, time, poseStack, bufferSource);
        } else {
            renderPress(FabricatorAnimation.pressDepth(Math.max(progress, 0F)), poseStack, bufferSource);
        }

        ItemStack product = fabricator.displayStack();
        if (product.isEmpty()) {
            return;
        }
        renderProduct(product, progress, time, level, packedLight, packedOverlay, poseStack, bufferSource);
        if (progress >= 0F && progress < FabricatorAnimation.ASSEMBLE_END) {
            renderIngredients(fabricator.selectedRecipe(), progress, time, level, packedLight, packedOverlay, poseStack, bufferSource);
        }
    }

    private void renderProduct(ItemStack product, float progress, float time, Level level, int packedLight, int packedOverlay,
                               PoseStack poseStack, MultiBufferSource bufferSource) {
        float sway = layout.upright() ? (float) Math.sin(time * 0.05F) * 30F : time * 2F;
        float grow = 1F;
        float squash = 0F;
        if (progress >= 0F) {
            float settle = smooth(progress / 0.3F);
            sway *= 1F - settle;
            grow = smooth(progress / FabricatorAnimation.ASSEMBLE_END);
            squash = layout.laser() ? 0F : FabricatorAnimation.pressDepth(progress);
        }
        if (grow <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5, centerY, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(sway));
        if (layout.upright()) {
            // The model stands upright; lay it on its side along the x axis.
            poseStack.mulPose(Axis.ZP.rotationDegrees(90));
        } else {
            poseStack.mulPose(Axis.XP.rotationDegrees(-90));
        }
        float s = layout.itemScale() * grow;
        poseStack.scale(s * (1F - 0.18F * squash), s * (1F + 0.06F * squash), s * (1F + 0.1F * squash));
        itemRenderer.renderStatic(product, ItemDisplayContext.FIXED, packedLight, packedOverlay, poseStack, bufferSource, level, 0);
        poseStack.popPose();
    }

    /** Each ingredient drifts from above towards the product's position, shrinking as it is "absorbed". */
    private void renderIngredients(AbstractFabricatorRecipe recipe, float progress, float time, Level level, int packedLight, int packedOverlay,
                                   PoseStack poseStack, MultiBufferSource bufferSource) {
        if (recipe == null) {
            return;
        }
        List<FabricatorIngredient> ingredients = recipe.fabricatorIngredients();
        float t = progress / FabricatorAnimation.ASSEMBLE_END;
        float travel = t * t;
        for (int i = 0; i < ingredients.size(); i++) {
            ItemStack[] options = ingredients.get(i).ingredient().getItems();
            if (options.length == 0) {
                continue;
            }
            double angle = Math.toRadians(20 + i * 360.0 / ingredients.size());
            double startX = 0.5 + Math.cos(angle) * INGREDIENT_START_RADIUS;
            double startZ = 0.5 + Math.sin(angle) * INGREDIENT_START_RADIUS;
            poseStack.pushPose();
            poseStack.translate(startX + (0.5 - startX) * travel, INGREDIENT_START_Y + (centerY - INGREDIENT_START_Y) * travel,
                    startZ + (0.5 - startZ) * travel);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 12F + i * 90F));
            float scale = 0.55F * (1F - 0.85F * travel);
            poseStack.scale(scale, scale, scale);
            itemRenderer.renderStatic(options[0], ItemDisplayContext.FIXED, packedLight, packedOverlay, poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }
    }

    /** The press head and piston, drawn as plain coloured boxes the same way the Power Converter draws its core. */
    private void renderPress(float depth, PoseStack poseStack, MultiBufferSource bufferSource) {
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        float headBottom = PRESS_REST_Y + (layout.pressDownY() - PRESS_REST_Y) * depth;
        float headTop = headBottom + PRESS_HEAD_HEIGHT;
        PowerConduitRenderer.box(solid, pose, 7 * PX, headTop * PX, 7 * PX, 9 * PX, CEILING_Y * PX, 9 * PX, 0.62F, 0.67F, 0.76F, 1F);
        PowerConduitRenderer.box(solid, pose, 5 * PX, headBottom * PX, 5 * PX, 11 * PX, headTop * PX, 11 * PX, 0.30F, 0.35F, 0.43F, 1F);
        PowerConduitRenderer.box(solid, pose, 5.3F * PX, (headBottom - 0.3F) * PX, 5.3F * PX, 10.7F * PX, headBottom * PX, 10.7F * PX,
                accent[0], accent[1], accent[2], 1F);
    }

    /**
     * A gantry under the ceiling: a rail across the block with an emitter riding on it. While the
     * laser sweeps ({@link FabricatorAnimation#laserSpot}) the gantry follows the aim point and a
     * thin beam, with a wider glow around it, runs down to the module's surface.
     */
    private void renderLaser(float progress, float time, PoseStack poseStack, MultiBufferSource bufferSource) {
        Matrix4f pose = poseStack.last().pose();
        VertexConsumer solid = bufferSource.getBuffer(RenderType.debugQuads());
        boolean firing = progress > FabricatorAnimation.ASSEMBLE_END;
        float aimX = 8F;
        float aimZ = 8F;
        if (firing) {
            float[] spot = FabricatorAnimation.laserSpot(progress);
            aimX += spot[0] * LASER_RANGE;
            aimZ += spot[1] * LASER_RANGE;
        }
        float railY = CEILING_Y - 1F;
        PowerConduitRenderer.box(solid, pose, 2.5F * PX, railY * PX, (aimZ - 0.4F) * PX, 13.5F * PX, (railY + 0.8F) * PX, (aimZ + 0.4F) * PX,
                0.30F, 0.35F, 0.43F, 1F);
        PowerConduitRenderer.box(solid, pose, (aimX - 1.2F) * PX, (railY - 1.2F) * PX, (aimZ - 1.2F) * PX, (aimX + 1.2F) * PX, (railY + 0.8F) * PX,
                (aimZ + 1.2F) * PX, 0.62F, 0.67F, 0.76F, 1F);
        float lens = firing ? 1F : 0.35F;
        PowerConduitRenderer.box(solid, pose, (aimX - 0.5F) * PX, (railY - 1.5F) * PX, (aimZ - 0.5F) * PX, (aimX + 0.5F) * PX, (railY - 1.2F) * PX,
                (aimZ + 0.5F) * PX, accent[0] * lens, accent[1] * lens, accent[2] * lens, 1F);
        if (!firing) {
            return;
        }
        float flicker = 0.85F + 0.15F * (float) Math.sin(time * 2.1F);
        float targetY = centerY + 0.6F * PX;
        float top = (railY - 1.2F) * PX;
        PowerConduitRenderer.box(solid, pose, (aimX - 1.1F) * PX, targetY, (aimZ - 1.1F) * PX, (aimX + 1.1F) * PX, top, (aimZ + 1.1F) * PX,
                accent[0], accent[1], accent[2], 0.16F * flicker);
        PowerConduitRenderer.box(solid, pose, (aimX - 0.3F) * PX, targetY, (aimZ - 0.3F) * PX, (aimX + 0.3F) * PX, top, (aimZ + 0.3F) * PX,
                0.75F, 0.93F, 1F, 0.95F * flicker);
        // The hot spot where the beam meets the module.
        PowerConduitRenderer.box(solid, pose, (aimX - 0.9F) * PX, targetY - 0.1F * PX, (aimZ - 0.9F) * PX, (aimX + 0.9F) * PX, targetY + 0.15F * PX,
                (aimZ + 0.9F) * PX, 0.9F, 0.98F, 1F, 0.8F * flicker);
    }

    private static float smooth(float t) {
        float c = Math.max(0F, Math.min(1F, t));
        return c * c * (3F - 2F * c);
    }
}
