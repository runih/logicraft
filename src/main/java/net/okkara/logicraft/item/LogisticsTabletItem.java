package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.menu.ImprovedCraftingGridMenu;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.RemoteOrdering;
import net.okkara.logicraft.menu.LogisticsTabletMenu;

import java.util.List;

/**
 * Right-click a pipe to open the Request terminal for it from anywhere: whatever is requested is
 * sent to that pipe, just as if it were a Request pipe's screen. Works on any pipe that delivers
 * into an inventory. Handled in {@link #onItemUseFirst} so the pipe's own screen (a Basic pipe's
 * filter, say) doesn't open instead.
 */
public class LogisticsTabletItem extends RemoteChestItem {

    public LogisticsTabletItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof PipeBlockEntity pipe)) {
            return InteractionResult.PASS;
        }
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!TabletPower.hasPower(stack)) {
            return refuse(player, "item.logicraft.logistics_tablet.no_power");
        }
        if (!(level instanceof ServerLevel serverLevel) || LogisticsNetworkManager.get(serverLevel).networkAt(pos) == null) {
            return refuse(player, "item.logicraft.logistics_tablet.no_network");
        }
        if (!RemoteOrdering.canOrderTo(pipe)) {
            return refuse(player, "item.logicraft.logistics_tablet.no_inventory");
        }
        LogisticsTabletMenu.open(player, pipe);
        RemoteOrdering.sendInventorySnapshot(player, pipe);
        return InteractionResult.CONSUME;
    }

    private static InteractionResult refuse(Player player, String translationKey) {
        player.displayClientMessage(Component.translatable(translationKey).withStyle(ChatFormatting.RED), true);
        return InteractionResult.CONSUME;
    }

    /** Right-click opens the tablet: the card dock on the right, and on the left whatever the active card links to. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            open(serverPlayer, hand);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Opens the crafting grid window when the active card links to one, the vault window otherwise (which also covers "nothing linked"). */
    public static void open(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof RemoteChestItem)) {
            return;
        }
        boolean offline = stack.getItem() instanceof LogisticsTabletItem && !TabletPower.hasPower(stack);
        if (offline) {
            player.displayClientMessage(Component.translatable("item.logicraft.logistics_tablet.no_power").withStyle(ChatFormatting.RED), true);
        }
        ImprovedCraftingGridBlockEntity grid = offline ? null : RemoteLink.resolveGrid(player, keys(stack).get(active(stack)));
        if (!offline && grid == null) {
            RemoteLink.explainBlocked(player, keys(stack).get(active(stack)));
        }
        if (grid != null) {
            player.openMenu(new SimpleMenuProvider(
                            (id, inventory, who) -> new ImprovedCraftingGridMenu(id, inventory, grid, hand),
                            Component.translatable("block.logicraft.improved_crafting_grid")),
                    buf -> ImprovedCraftingGridMenu.writeRemoteData(buf, grid, hand, ImprovedCraftingGridMenu.remoteRequestPipe(player, grid)));
        } else {
            RemoteVaultMenu.openFromChest(player, hand);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.logistics_tablet.tooltip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.logicraft.logistics_tablet.charge", TabletPower.stored(stack), TabletPower.CAPACITY)
                .withStyle(TabletPower.hasPower(stack) ? ChatFormatting.GREEN : ChatFormatting.RED));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13f * TabletPower.stored(stack) / TabletPower.CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0xFF50EBD2;
    }
}
