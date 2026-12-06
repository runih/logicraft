package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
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
 * Right-click a pipe to open the Withdraw terminal for it from anywhere: whatever is withdrawn is
 * sent to that pipe, just as if it were a Withdraw pipe's screen. Works on any pipe that delivers
 * into an inventory. Handled in {@link #onItemUseFirst} so the pipe's own screen (a Basic pipe's
 * filter, say) doesn't open instead.
 */
public class LogisticsTabletItem extends Item {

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

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.logicraft.logistics_tablet.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
