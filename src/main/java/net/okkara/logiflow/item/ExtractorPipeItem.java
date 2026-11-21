package net.okkara.logiflow.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.okkara.logiflow.block.pipe.ExtractorTier;

import java.util.List;

/** The item form of a tiered Extractor pipe: same as a plain block item, plus its throughput in the tooltip. */
public class ExtractorPipeItem extends BlockItem {

    private final ExtractorTier tier;

    public ExtractorPipeItem(Block block, Properties properties, ExtractorTier tier) {
        super(block, properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(tier.rateTooltip());
    }
}
