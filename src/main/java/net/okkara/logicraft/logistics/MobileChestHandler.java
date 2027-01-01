package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.MobileChestItem;
import net.okkara.logicraft.registry.ModItems;

/**
 * Sneak + right-click a Crafting Table with a Mobile Chest: anything stored in the chest drops and the table
 * is turned into a Mobile Crafting Grid by {@link MobileChestConversion}. Sneak + right-click any other block with an inventory pours the chest into it
 * ({@link MobileChestTransfer#pour}). Done as an event so it wins over the block's own right-click.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class MobileChestHandler {

    private MobileChestHandler() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown() || !(held.getItem() instanceof MobileChestItem)) {
            return;
        }
        if (!held.is(ModItems.MOBILE_CHEST.get()) || !level.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) {
            IItemHandler handler = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, event.getFace());
            if (handler != null) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
                if (!level.isClientSide) {
                    MobileChestTransfer.pour(held, handler);
                }
            }
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
        if (level.isClientSide) {
            return;
        }
        if (MobileChestConversion.isActive(level, pos)) {
            return;
        }
        held.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()
                .forEach(stored -> spawn(level, pos, stored.copy()));
        held.shrink(1);
        MobileChestConversion.start((ServerLevel) level, pos);
    }

    private static void spawn(Level level, BlockPos pos, ItemStack stack) {
        ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, stack);
        drop.setDefaultPickUpDelay();
        level.addFreshEntity(drop);
    }
}
