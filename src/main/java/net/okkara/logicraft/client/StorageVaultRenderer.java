package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.okkara.logicraft.blockentity.storage.StorageVaultBlockEntity;

/** Draws the vault's pipe ports and, for the Christmas theme, its gift wrapping. The front item display is disabled. */
public class StorageVaultRenderer implements BlockEntityRenderer<StorageVaultBlockEntity> {


    public StorageVaultRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(StorageVaultBlockEntity vault, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource,
                       int packedLight, int packedOverlay) {
        PipePortRenderer.render(vault, partialTick, poseStack, bufferSource, packedLight, false, PipePortRenderer.DEFAULT_COLOR);
        if (vault.getLevel() != null) {
            ChristmasWrap.render(vault.getBlockState(), vault.getLevel(), vault.getBlockPos(), poseStack, bufferSource);
        }
    }
}
