package net.okkara.logicraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.logistics.PipePlugHandler;

/** While a facade is held and aimed at a pipe, outlines the panel it would be placed as: green if the side is free, red if taken. */
@EventBusSubscriber(modid = LogiCraftMod.MODID, value = Dist.CLIENT)
public final class FacadePlacementPreview {

    private static final double THICKNESS = 2D / 16D;
    private static final double GROW = 0.003D;

    private FacadePlacementPreview() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || !(minecraft.player.getMainHandItem().getItem() instanceof FacadeItem)
                || FacadeItem.blockOf(minecraft.player.getMainHandItem()) == null
                || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = hit.getBlockPos();
        if (!(minecraft.level.getBlockEntity(pos) instanceof PipeBlockEntity pipe)) {
            return;
        }
        Direction side = PipePlugHandler.sideAimedAt(pos, hit.getLocation(), hit.getDirection());
        boolean free = pipe.facade(side) == null;

        AABB box = panel(side).move(pos.getX(), pos.getY(), pos.getZ()).inflate(GROW);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        poseStack.pushPose();
        poseStack.translate(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(poseStack, buffers.getBuffer(RenderType.lines()), box,
                free ? 0.2F : 0.9F, free ? 1F : 0.2F, 0.2F, 1F);
        poseStack.popPose();
        buffers.endBatch(RenderType.lines());
    }

    private static AABB panel(Direction side) {
        double lo = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1D - THICKNESS : 0D;
        double hi = lo + THICKNESS;
        return switch (side.getAxis()) {
            case X -> new AABB(lo, 0, 0, hi, 1, 1);
            case Y -> new AABB(0, lo, 0, 1, hi, 1);
            case Z -> new AABB(0, 0, lo, 1, 1, hi);
        };
    }
}
