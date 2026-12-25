package net.okkara.logicraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.blockentity.pipe.PipeTransferLogic;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;

/** Right-clicking a pipe with a Fluid Capsule puts the capsule (e.g. one dropped from a broken pipe) back into the network. */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class FluidCapsuleInjection {

    private FluidCapsuleInjection() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!FluidCapsuleItem.isCapsule(held) || !(event.getLevel().getBlockEntity(event.getPos()) instanceof PipeBlockEntity)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        LogisticsNetwork network = LogisticsNetworkManager.get(level).networkAt(event.getPos());
        ItemStack rest = network == null ? held
                : PipeTransferLogic.acceptFromOutside(event.getPos(), false, network, held.copyWithCount(1), false);
        if (rest.isEmpty()) {
            if (!event.getEntity().isCreative()) {
                held.shrink(1);
            }
        } else {
            event.getEntity().displayClientMessage(Component.translatable("item.logicraft.fluid_capsule.no_destination"), true);
        }
    }
}
