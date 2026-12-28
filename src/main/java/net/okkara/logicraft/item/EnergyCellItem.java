package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.okkara.logicraft.registry.ModDataComponents;
import net.okkara.logicraft.registry.ModItems;

import java.util.List;

/**
 * A single-use cell that carries RF through the pipe network as an ordinary item. An Energy Charger
 * drains a block into a new cell and an Energy Discharger pours it into a machine and uses it up. It
 * is a {@link FluidCapsuleItem} so every capsule rule (routing only to dedicated pipes, parking,
 * hand insertion, dropping when a pipe breaks) applies to it unchanged; its fluid contents are always empty.
 */
public class EnergyCellItem extends FluidCapsuleItem {

    /** RF a Mk. I Modular Pipe's Charger drains into one cell; each further Mk quadruples it. */
    public static final int BASE_DRAIN = 4_000;
    /** Share of the drained RF that is lost sealing it into the cell. */
    public static final int LOSS_PERCENT = 5;

    public EnergyCellItem(Properties properties) {
        super(properties);
    }

    public static boolean isCell(ItemStack stack) {
        return stack.getItem() instanceof EnergyCellItem;
    }

    /** The RF stored in the cell; 0 for an empty cell or any other item. */
    public static int energy(ItemStack stack) {
        return isCell(stack) ? stack.getOrDefault(ModDataComponents.CELL_ENERGY.get(), 0) : 0;
    }

    /** How much RF a Charger on a pipe with {@code slots} module slots (2 to 5 for Mk. I to IV) takes from a block per cell. */
    public static int drainFor(int slots) {
        return BASE_DRAIN << (2 * Math.max(0, slots - 2));
    }

    /** What a cell holds after {@code drained} RF went into it. */
    public static int storedFrom(int drained) {
        return (int) (drained * (100L - LOSS_PERCENT) / 100);
    }

    public static ItemStack charged(int energy) {
        ItemStack cell = new ItemStack(ModItems.ENERGY_CELL.get());
        if (energy > 0) {
            cell.set(ModDataComponents.CELL_ENERGY.get(), energy);
        }
        return cell;
    }

    @Override
    public Component getName(ItemStack stack) {
        return energy(stack) > 0 ? Component.translatable("item.logicraft.energy_cell.charged") : super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int energy = energy(stack);
        if (energy > 0) {
            tooltip.add(Component.translatable("item.logicraft.energy_cell.amount", energy).withStyle(ChatFormatting.GRAY));
        }
    }
}
