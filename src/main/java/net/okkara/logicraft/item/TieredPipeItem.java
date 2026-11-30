package net.okkara.logicraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.okkara.logicraft.block.pipe.PipeTier;

import java.util.List;

/** The item form of any tiered pipe: same as a plain block item, plus its throughput in the tooltip. */
public class TieredPipeItem extends BlockItem {

    private final PipeTier tier;

    public TieredPipeItem(Block block, Properties properties, PipeTier tier) {
        super(block, properties);
        this.tier = tier;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(tier.rateTooltip());
    }
}
