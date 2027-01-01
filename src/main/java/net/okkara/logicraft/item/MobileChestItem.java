package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.menu.MobileChestMenu;

import java.util.List;

/** A portable chest: 3 rows, or 6 rows for the Large Mobile Chest. Sneak + right-click a Crafting Table with it to make a Mobile Crafting Grid ({@code MobileChestHandler}). */
public class MobileChestItem extends Item {

    private final int rows;

    public MobileChestItem(Properties properties, int rows) {
        super(properties);
        this.rows = rows;
    }

    public int size() {
        return rows * 9;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new MobileChestMenu(id, inventory, rows, hand), stack.getHoverName()),
                    buf -> buf.writeVarInt(rows));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".tooltip").withStyle(ChatFormatting.GRAY));
    }
}
