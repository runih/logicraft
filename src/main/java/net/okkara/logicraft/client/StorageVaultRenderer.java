package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.okkara.logicraft.ChristmasTheme;
import net.okkara.logicraft.block.storage.StorageVaultBlock;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;

/**
 * Draws the vault's most plentiful items as a grid of tiny, fixed-size flat icons on the outer
 * surface of the front, filled row by row from the upper left. Items that don't fit are left out.
 * While the Christmas theme is active the vault is gift-wrapped instead and no icons are shown. Hidden when another vault is stacked in front, since the front is then not exposed.
 */
public class StorageVaultRenderer implements BlockEntityRenderer<StorageVaultBlockEntity> {

    private static final double MAX_DISTANCE_SQR = 16.0 * 16.0;
    private static final int COLUMNS = 4;
    private static final int ROWS = 3;
    private static final float ICON_SIZE = 3F / 16F;
    private static final float PITCH = 3.5F / 16F;
    private static final float FIRST_CENTER_X = 3F / 16F - 0.5F;
    private static final float FIRST_CENTER_Y = 11F / 16F;
    private static final float SURFACE = 0.5F + 0.004F;

    public StorageVaultRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(StorageVaultBlockEntity vault, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        PipePortRenderer.render(vault, partialTick, poseStack, bufferSource, packedLight, false, PipePortRenderer.DEFAULT_COLOR);
        if (ChristmasTheme.active() && vault.getLevel() != null) {
            ChristmasWrap.render(vault.getBlockState(), vault.getLevel(), vault.getBlockPos(), poseStack, bufferSource);
            return;
        }
        if (vault.getLevel() != null) {
            ChristmasWrap.render(vault.getBlockState(), vault.getLevel(), vault.getBlockPos(), poseStack, bufferSource);
        }
        List<StorageVaultBlockEntity.TopItem> items = vault.topItems();
        Level level = vault.getLevel();
        if (items.isEmpty() || vault.displayTier() == 0 || level == null) {
            return;
        }
        Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        if (vault.getBlockPos().getCenter().distanceToSqr(camera) > MAX_DISTANCE_SQR) {
            return;
        }
        Direction facing = vault.getBlockState().getValue(StorageVaultBlock.FACING);
        if (level.getBlockState(vault.getBlockPos().relative(facing)).getBlock() instanceof StorageVaultBlock) {
            return;
        }
        int count = Math.min(items.size(), COLUMNS * ROWS);
        for (int i = 0; i < count; i++) {
            poseStack.pushPose();
            poseStack.translate(0.5, 0, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
            poseStack.translate(FIRST_CENTER_X + (i % COLUMNS) * PITCH, FIRST_CENTER_Y - (i / COLUMNS) * PITCH, SURFACE);
            poseStack.scale(ICON_SIZE, ICON_SIZE, 0.001F);
            Minecraft.getInstance().getItemRenderer().renderStatic(items.get(i).stack(), ItemDisplayContext.GUI, packedLight, packedOverlay,
                    poseStack, bufferSource, level, 0);
            poseStack.popPose();
        }
    }
}
