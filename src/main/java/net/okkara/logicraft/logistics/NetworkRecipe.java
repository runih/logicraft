package net.okkara.logicraft.logistics;

import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.CraftActivity;

import java.util.List;

/**
 * One entry in the network-wide "if you put this in, this comes out" recipes list ({@link
 * LogisticsNetwork#knownRecipes()}) — purely for display in a Withdraw/Improved Crafting Grid
 * screen's recipes panel, never used to drive any actual crafting itself (that's {@code
 * NetworkCraftable}'s job). An ingredient's count is how many one craft uses (1 when unknown) and the
 * result's count is what one craft makes; everything else only needs item identity. {@code activity}
 * says what the crafter making it is doing right now (the best of them if several make it).
 */
public record NetworkRecipe(List<ItemStack> ingredients, ItemStack result, CraftActivity activity) {
}
