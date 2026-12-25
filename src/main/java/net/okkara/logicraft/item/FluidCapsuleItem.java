package net.okkara.logicraft.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.okkara.logicraft.registry.ModDataComponents;
import net.okkara.logicraft.registry.ModItems;

import java.util.List;

/**
 * A sealed capsule that carries one bucket of a fluid through the pipe network as an ordinary item,
 * so it travels, drops when a pipe breaks and gets routed like any other stack. A Fluid Extractor
 * pipe creates it from a tank's fluid and a Fluid Outlet pipe empties it into a tank and uses it up.
 * Capsules only ever go to fluid pipes, never to item destinations.
 */
public class FluidCapsuleItem extends Item {

    public static final int CAPACITY = FluidType.BUCKET_VOLUME;

    public FluidCapsuleItem(Properties properties) {
        super(properties);
    }

    public static boolean isCapsule(ItemStack stack) {
        return stack.getItem() instanceof FluidCapsuleItem;
    }

    /** The fluid sealed inside, or {@link FluidStack#EMPTY} for an empty capsule or any other item. */
    public static FluidStack contents(ItemStack stack) {
        if (!isCapsule(stack)) {
            return FluidStack.EMPTY;
        }
        SimpleFluidContent content = stack.get(ModDataComponents.CAPSULE_FLUID.get());
        return content == null ? FluidStack.EMPTY : content.copy();
    }

    /** A capsule holding {@code fluid} (at most {@link #CAPACITY}); it never stacks. */
    public static ItemStack filled(FluidStack fluid) {
        ItemStack capsule = new ItemStack(ModItems.FLUID_CAPSULE.get());
        if (!fluid.isEmpty()) {
            capsule.set(ModDataComponents.CAPSULE_FLUID.get(), SimpleFluidContent.copyOf(fluid));
        }
        return capsule;
    }

    @Override
    public Component getName(ItemStack stack) {
        FluidStack fluid = contents(stack);
        return fluid.isEmpty()
                ? super.getName(stack)
                : Component.translatable("item.logicraft.fluid_capsule.filled", fluid.getHoverName());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        FluidStack fluid = contents(stack);
        if (!fluid.isEmpty()) {
            tooltip.add(Component.translatable("item.logicraft.fluid_capsule.amount", fluid.getAmount(), CAPACITY)
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
