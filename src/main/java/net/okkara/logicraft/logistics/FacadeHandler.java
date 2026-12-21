package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeSocket;

import javax.annotation.Nullable;

/**
 * Facade interaction, done as an event for the same reason as {@link PipePlugHandler}: right-click
 * a pipe side with a facade to cover it, sneak + empty hand on a facade to take it off. Runs before
 * the plug handler so that taking a facade off wins over its own sneak + empty hand click.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class FacadeHandler {

    /** A facade panel is 2/16 thick, so a hit this far out from the centre is on one. */
    private static final double PANEL_INNER = 0.5 - 2.0 / 16 - 0.001;

    private FacadeHandler() {
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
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
        Vec3 hit = event.getHitVec().getLocation();

        if (held.getItem() instanceof FacadeItem) {
            BlockState block = FacadeItem.blockOf(held);
            Direction side = PipePlugHandler.sideAimedAt(pos, hit, event.getHitVec().getDirection());
            if (block == null || pipe.facade(side) != null) {
                return;
            }
            consume(event, level);
            if (!level.isClientSide) {
                pipe.setFacade(side, block, FacadeItem.modeOf(held), FacadeItem.socketOf(held));
                PipePlugHandler.relink(level, pos, side);
                if (!player.isCreative()) {
                    held.shrink(1);
                }
                var sound = block.getSoundType();
                level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
            }
        } else if (held.isEmpty() && player.isShiftKeyDown()) {
            Direction side = facadeHit(pipe, pos, hit, event.getHitVec().getDirection());
            if (side == null) {
                return;
            }
            consume(event, level);
            if (!level.isClientSide) {
                ItemStack facade = FacadeItem.of(pipe.facade(side).getBlock(), 1, pipe.facadeMode(side), pipe.facadeSocket(side));
                pipe.setFacade(side, null, FacadeMode.COVER, FacadeSocket.DEFAULT);
                PipePlugHandler.relink(level, pos, side);
                if (!player.getInventory().add(facade)) {
                    player.drop(facade, false);
                }
                var sound = pipe.getBlockState().getSoundType();
                level.playSound(null, pos, sound.getBreakSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
            }
        }
    }

    private static void consume(PlayerInteractEvent.RightClickBlock event, Level level) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    /** The side whose facade panel the click landed on, preferring the face that was hit, or null if it hit none. */
    @Nullable
    private static Direction facadeHit(PipeBlockEntity pipe, BlockPos pos, Vec3 hit, Direction hitFace) {
        double[] offset = {hit.x - pos.getX() - 0.5, hit.y - pos.getY() - 0.5, hit.z - pos.getZ() - 0.5};
        Direction best = null;
        double bestDepth = 0;
        for (Direction dir : Direction.values()) {
            if (pipe.facade(dir) == null) {
                continue;
            }
            int axis = dir.getAxis().ordinal();
            double depth = offset[axis] * dir.getAxisDirection().getStep();
            if (depth < PANEL_INNER) {
                continue;
            }
            if (dir == hitFace) {
                return dir;
            }
            if (depth > bestDepth) {
                best = dir;
                bestDepth = depth;
            }
        }
        return best;
    }
}
