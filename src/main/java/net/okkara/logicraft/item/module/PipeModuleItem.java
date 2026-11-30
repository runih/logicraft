package net.okkara.logicraft.item.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.menu.ModuleConfigMenu;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** A card that gives a Modular Pipe one extra simultaneous behavior once slotted into it. */
public class PipeModuleItem extends Item {

    private final ModuleType type;
    @Nullable
    private final PipeTier extractorTier;

    public PipeModuleItem(Properties properties, ModuleType type) {
        this(properties, type, null);
    }

    /** An Extractor module of a specific throughput tier. */
    public PipeModuleItem(Properties properties, PipeTier extractorTier) {
        this(properties, ModuleType.EXTRACTOR, extractorTier);
    }

    private PipeModuleItem(Properties properties, ModuleType type, @Nullable PipeTier extractorTier) {
        super(properties);
        this.type = type;
        this.extractorTier = extractorTier;
    }

    public ModuleType type() {
        return type;
    }

    /** Only set on Extractor modules. */
    @Nullable
    public PipeTier extractorTier() {
        return extractorTier;
    }

    /** Right-clicking a configurable module in hand opens its settings. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!ModuleConfig.isConfigurable(type)) {
            return InteractionResultHolder.pass(stack);
        }
        if (player instanceof ServerPlayer serverPlayer) {
            ModuleConfigMenu.open(serverPlayer, ModuleConfigMenu.Source.hand(hand));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (extractorTier != null) {
            tooltip.add(extractorTier.rateTooltip());
        }
        if (ModuleConfig.isConfigurable(type)) {
            tooltip.add(Component.translatable("item.logicraft.module.configure_hint").withStyle(ChatFormatting.DARK_GRAY));
        }
        if (type == ModuleType.POWER) {
            UUID link = PowerLink.get(stack);
            tooltip.add(link == null
                    ? Component.translatable("item.logicraft.power_module.unlinked").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("item.logicraft.power_module.linked", PowerLink.shortId(link)).withStyle(ChatFormatting.GOLD));
        }
    }
}
