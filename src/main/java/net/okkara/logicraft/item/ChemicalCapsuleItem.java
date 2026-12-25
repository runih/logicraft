package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.registry.ModDataComponents;
import net.okkara.logicraft.registry.ModItems;

import javax.annotation.Nullable;
import java.util.List;

/**
 * A capsule that carries one bucket's worth of a Mekanism chemical. It is a {@link FluidCapsuleItem} so every
 * capsule rule (routing only to fluid pipes, parking, hand insertion) applies to it unchanged; its fluid
 * contents are simply always empty.
 */
public class ChemicalCapsuleItem extends FluidCapsuleItem {

    public ChemicalCapsuleItem(Properties properties) {
        super(properties);
    }

    /** The chemical sealed inside, or {@code null} for anything that isn't a filled chemical capsule. */
    @Nullable
    public static ChemicalContent chemical(ItemStack stack) {
        return stack.getItem() instanceof ChemicalCapsuleItem ? stack.get(ModDataComponents.CAPSULE_CHEMICAL.get()) : null;
    }

    public static ItemStack filled(ChemicalContent chemical) {
        ItemStack capsule = new ItemStack(ModItems.CHEMICAL_CAPSULE.get());
        if (chemical.amount() > 0) {
            capsule.set(ModDataComponents.CAPSULE_CHEMICAL.get(), chemical);
        }
        return capsule;
    }

    @Override
    public Component getName(ItemStack stack) {
        ChemicalContent chemical = chemical(stack);
        return chemical == null
                ? super.getName(stack)
                : Component.translatable("item.logicraft.fluid_capsule.filled",
                Component.translatable(Util.makeDescriptionId("chemical", chemical.id())));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ChemicalContent chemical = chemical(stack);
        if (chemical != null) {
            tooltip.add(Component.translatable("item.logicraft.fluid_capsule.amount", chemical.amount(), CAPACITY)
                    .withStyle(ChatFormatting.GRAY));
        }
    }
}
