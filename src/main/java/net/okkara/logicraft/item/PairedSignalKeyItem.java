package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.network.RenameCardPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.registry.ModItems;

import java.util.List;
import java.util.UUID;

/**
 * A Signal Key that comes stamped, in pairs: both keys of a craft carry the same fresh channel. One goes in an Output Redstone Link,
 * the other in a Logistics Tablet, whose toggle for that key then drives the Output from anywhere.
 */
public class PairedSignalKeyItem extends SignalKeyItem {

    public PairedSignalKeyItem(Properties properties) {
        super(properties);
    }

    public static final int MAX_LEVEL = 15;
    private static final String LEVEL = "SignalLevel";

    /** The redstone strength the key sends while switched on in a tablet (15 unless set). */
    public static int level(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.contains(LEVEL) ? Mth.clamp(data.copyTag().getInt(LEVEL), 1, MAX_LEVEL) : MAX_LEVEL;
    }

    public static void setLevel(ItemStack stack, int level) {
        int clamped = Mth.clamp(level, 1, MAX_LEVEL);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(LEVEL, clamped));
    }

    /** Right-click in the air to name the key and set its strength, shown in the Logistics Tablet. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            net.okkara.logicraft.client.ClientHooks.openSignalKey(hand == InteractionHand.MAIN_HAND ? RenameCardPacket.MAIN_HAND : RenameCardPacket.OFF_HAND, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** {@code count} keys sharing one new channel. */
    public static ItemStack pair(int count) {
        ItemStack stack = new ItemStack(ModItems.PAIRED_SIGNAL_KEY.get(), count);
        SignalLink.stamp(stack, UUID.randomUUID());
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("item.logicraft.paired_signal_key.strength", level(stack)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.logicraft.paired_signal_key.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
