package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.registry.ModItems;

/**
 * Pipe Plug interaction, done as an event so it wins over every pipe type's own right-click
 * (GUIs, upgrades): right-click a pipe with a plug to plug the side you aimed at, sneak + empty
 * hand to pull one off.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class PipePlugHandler {

    private PipePlugHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!(level.getBlockState(pos).getBlock() instanceof PipeBlock) || !(level.getBlockEntity(pos) instanceof PipeBlockEntity pipe)) {
            return;
        }
        Player player = event.getEntity();
        ItemStack held = player.getMainHandItem();
        boolean placing = held.is(ModItems.PIPE_PLUG.get());
        boolean removing = held.isEmpty() && player.isShiftKeyDown();
        if (!placing && !removing) {
            return;
        }
        Direction side = sideAimedAt(pos, event.getHitVec().getLocation(), event.getHitVec().getDirection());
        if (placing == pipe.isPlugged(side)) {
            // Placing on an already-plugged side, or removing from a bare one: leave it to the pipe's own click.
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) {
            return;
        }

        pipe.setPlugged(side, placing);
        if (placing) {
            if (!player.isCreative()) {
                held.shrink(1);
            }
        } else {
            ItemStack plug = new ItemStack(ModItems.PIPE_PLUG.get());
            if (!player.getInventory().add(plug)) {
                player.drop(plug, false);
            }
        }
        relink(level, pos, side);
    }

    /** Re-derives the links on both sides of the changed boundary and re-scans the logistics network. */
    static void relink(Level level, BlockPos pos, Direction side) {
        BlockPos neighbor = pos.relative(side);
        PipeBlock.refreshLinks(level, pos);
        PipeBlock.refreshLinks(level, neighbor);
        level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        // Anything mounted on a facade that is gone (torches, levers...) re-checks its support and drops off.
        level.getBlockState(pos).updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
        if (level instanceof ServerLevel serverLevel) {
            LogisticsNetworkManager manager = LogisticsNetworkManager.get(serverLevel);
            manager.onTopologyChanged(pos);
            if (level.getBlockState(neighbor).getBlock() instanceof PipeBlock) {
                manager.onTopologyChanged(neighbor);
            }
        }
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.IRON_TRAPDOOR_CLOSE, net.minecraft.sounds.SoundSource.BLOCKS, 0.6F, 1.4F);
    }

    /**
     * Which of the pipe's six sides a click means: the arm or plug that was hit if the click landed
     * out along one, otherwise the core face that was hit.
     */
    public static Direction sideAimedAt(BlockPos pos, Vec3 hit, Direction hitFace) {
        double dx = hit.x - pos.getX() - 0.5;
        double dy = hit.y - pos.getY() - 0.5;
        double dz = hit.z - pos.getZ() - 0.5;
        double ax = Math.abs(dx);
        double ay = Math.abs(dy);
        double az = Math.abs(dz);
        double largest = Math.max(ax, Math.max(ay, az));
        if (largest <= 0.1251) {
            return hitFace;
        }
        if (ax == largest) {
            return dx > 0 ? Direction.EAST : Direction.WEST;
        }
        if (ay == largest) {
            return dy > 0 ? Direction.UP : Direction.DOWN;
        }
        return dz > 0 ? Direction.SOUTH : Direction.NORTH;
    }
}
