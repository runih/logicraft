package net.okkara.logicraft.logistics;

import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * One entry in the network-wide "if you put this in, this comes out" recipes list ({@link
 * LogisticsNetwork#knownRecipes()}) — purely for display in a Withdraw/Improved Crafting Grid
 * screen's recipes panel, never used to drive any actual crafting itself (that's {@code
 * NetworkCraftable}'s job). Counts on every stack here are meaningless; only item identity matters.
 */
public record NetworkRecipe(List<ItemStack> ingredients, ItemStack result) {
}
