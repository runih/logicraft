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
import net.okkara.logicraft.blockentity.fabricator.FabricatorAnimation;
import net.okkara.logicraft.blockentity.fabricator.PipeFabricatorBlockEntity;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Draws the moving parts inside the Pipe Fabricator's glass shell: the pipe the selected recipe
 * builds lies on the support, gently swaying, with a press above it. While a craft runs
 * ({@link PipeFabricatorBlockEntity#craftProgress}) the ingredients fly in and merge into the
 * pipe, then the press hammers it a few times (the beats in {@link FabricatorAnimation}).
 * Everything is measured in sixteenths of a block ("px") like the block model.
 */
public class PipeFabricatorRenderer implements BlockEntityRenderer<PipeFabricatorBlockEntity> {

    private static final float PX = 1F / 16F;
    /** The pipe item model is 16 px long; FIXED display already halves it, so this stretches it to about 9.6 px. */
    private static final float PIPE_SCALE = 1.2F;
    /** The top of the support the pipe rests on, plus half the pipe's thickness. */
    private static final float PIPE_CENTER_Y = 6.8F * PX;

    private static final float PRESS_REST_Y = 11F;
    private static final float PRESS_DOWN_Y = 8.9F;
    private static final float PRESS_HEAD_HEIGHT = 1.2F;
    private static final float CEILING_Y = 13F;

    private static final float INGREDIENT_START_RADIUS = 0.36F;
    private static final float INGREDIENT_START_Y = 0.78F;

    private final ItemRenderer itemRenderer;

    public PipeFabricatorRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = Minecraft.getInstance().getItemRenderer();
    }

    @Override
    public void render(PipeFabricatorBlockEntity fabricator, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        Level level = fabricator.getLevel();
        if (level == null) {
            return;
        }
        float progress = fabricator.craftProgress(partialTick);
        float time = level.getGameTime() + partialTick;

        renderPress(FabricatorAnimation.pressDepth(Math.max(progress, 0F)), poseStack, bufferSource);

        ItemStack pipe = fabricator.displayStack();
        if (pipe.isEmpty()) {
            return;
        }
        renderPipe(pipe, progress, time, level, packedLight, packedOverlay, poseStack, bufferSource);
        if (progress >= 0F && progress < FabricatorAnimation.ASSEMBLE_END) {
            renderIngredients(fabricator.selectedRecipe(), progress, time, level, packedLight, packedOverlay, poseStack, bufferSource);
        }
    }

    private void renderPipe(ItemStack pipe, float progress, float time, Level level, int packedLight, int packedOverlay,
                            PoseStack poseStack, MultiBufferSource bufferSource) {
        float sway = (float) Math.sin(time * 0.05F) * 30F;
        float grow = 1F;
        float squash = 0F;
        if (progress >= 0F) {
            float settle = smooth(progress / 0.3F);
            sway *= 1F - settle;
            grow = smooth(progress / FabricatorAnimation.ASSEMBLE_END);
            squash = FabricatorAnimation.pressDepth(progress);
        }
        if (grow <= 0.01F) {
            return;
        }
        poseStack.pushPose();
        poseStack.translate(0.5, PIPE_CENTER_Y, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(sway));
        // The model stands upright; lay it on its side along the x axis.
        poseStack.mulPose(Axis.ZP.rotationDegrees(90));
        float s = PIPE_SCALE * grow;
        poseStack.scale(s * (1F - 0.18F * squash), s * (1F + 0.06F * squash), s * (1F + 0.1F * squash));
        itemRenderer.renderStatic(pipe, ItemDisplayContext.FIXED, packedLight, packedOverlay, poseStack, bufferSource, level, 0);
        poseStack.popPose();
    }

    /** Each ingredient drifts from above towards the pipe's position, shrinking as it is "absorbed". */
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
            poseStack.translate(startX + (0.5 - startX) * travel, INGREDIENT_START_Y + (PIPE_CENTER_Y - INGREDIENT_START_Y) * travel,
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
        float headBottom = PRESS_REST_Y + (PRESS_DOWN_Y - PRESS_REST_Y) * depth;
        float headTop = headBottom + PRESS_HEAD_HEIGHT;
        PowerConduitRenderer.box(solid, pose, 7 * PX, headTop * PX, 7 * PX, 9 * PX, CEILING_Y * PX, 9 * PX, 0.62F, 0.67F, 0.76F, 1F);
        PowerConduitRenderer.box(solid, pose, 5 * PX, headBottom * PX, 5 * PX, 11 * PX, headTop * PX, 11 * PX, 0.30F, 0.35F, 0.43F, 1F);
        PowerConduitRenderer.box(solid, pose, 5.3F * PX, (headBottom - 0.3F) * PX, 5.3F * PX, 10.7F * PX, headBottom * PX, 10.7F * PX,
                0.88F, 0.56F, 0.16F, 1F);
    }

    private static float smooth(float t) {
        float c = Math.max(0F, Math.min(1F, t));
        return c * c * (3F - 2F * c);
    }
}
