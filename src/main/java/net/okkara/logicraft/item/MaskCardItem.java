package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.menu.MaskCardMenu;

import java.util.List;

/**
 * A Mask Card remembers which of the 16 redstone levels (0-15) "count": one on/off switch per level, kept as a
 * 16-bit number in the stack. A Redstone Logic Card checks a Signal Key's level against the mask. Right-click to edit.
 */
public class MaskCardItem extends Item {

    public static final int LEVELS = 16;
    public static final int ALL = (1 << LEVELS) - 1;
    private static final String KEY = "Mask";

    public MaskCardItem(Properties properties) {
        super(properties);
    }

    public static int mask(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : data.copyTag().getInt(KEY) & ALL;
    }

    public static void setMask(ItemStack stack, int mask) {
        int clean = mask & ALL;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(KEY, clean));
    }

    public static boolean accepts(int mask, int level) {
        return level >= 0 && level < LEVELS && (mask >> level & 1) != 0;
    }

    /** "3, 5, 6", or an empty string when no level is switched on. */
    public static String describe(int mask) {
        StringBuilder text = new StringBuilder();
        for (int level = 0; level < LEVELS; level++) {
            if (accepts(mask, level)) {
                text.append(text.length() > 0 ? ", " : "").append(level);
            }
        }
        return text.toString();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.openMenu(new SimpleMenuProvider((containerId, inventory, ignored) -> new MaskCardMenu(containerId, inventory, hand),
                    stack.getHoverName()), buf -> buf.writeBoolean(hand == InteractionHand.MAIN_HAND));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        String levels = describe(mask(stack));
        tooltip.add(levels.isEmpty()
                ? Component.translatable("item.logicraft.mask_card.empty").withStyle(ChatFormatting.GRAY)
                : Component.translatable("item.logicraft.mask_card.levels", levels).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("item.logicraft.mask_card.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
