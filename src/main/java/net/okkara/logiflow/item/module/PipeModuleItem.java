package net.okkara.logiflow.item.module;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logiflow.block.pipe.ExtractorTier;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/** A card that gives a Modular Pipe one extra simultaneous behavior once slotted into it. */
public class PipeModuleItem extends Item {

    private final ModuleType type;
    @Nullable
    private final ExtractorTier extractorTier;

    public PipeModuleItem(Properties properties, ModuleType type) {
        this(properties, type, null);
    }

    /** An Extractor module of a specific throughput tier. */
    public PipeModuleItem(Properties properties, ExtractorTier extractorTier) {
        this(properties, ModuleType.EXTRACTOR, extractorTier);
    }

    private PipeModuleItem(Properties properties, ModuleType type, @Nullable ExtractorTier extractorTier) {
        super(properties);
        this.type = type;
        this.extractorTier = extractorTier;
    }

    public ModuleType type() {
        return type;
    }

    /** Only set on Extractor modules. */
    @Nullable
    public ExtractorTier extractorTier() {
        return extractorTier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (extractorTier != null) {
            tooltip.add(extractorTier.rateTooltip());
        }
        if (type == ModuleType.POWER) {
            UUID link = PowerLink.get(stack);
            tooltip.add(link == null
                    ? Component.translatable("item.logiflow.power_module.unlinked").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("item.logiflow.power_module.linked", PowerLink.shortId(link)).withStyle(ChatFormatting.GOLD));
        }
    }
}
