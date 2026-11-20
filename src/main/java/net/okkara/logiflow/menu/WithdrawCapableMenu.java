package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.okkara.logiflow.logistics.NetworkRecipe;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Implemented by any menu that can show the network search/withdraw grid. {@link
 * WithdrawPipeMenu} always can; other menus (the Improved Crafting Grid) can too, only when a Withdraw
 * pipe happens to be attached to their block. Letting {@code WithdrawInventoryPacket}/{@code
 * WithdrawRequestPacket} and the pipe's periodic refresh target this interface instead of a
 * concrete menu type is what makes that reuse possible without the pipe or packets needing to
 * know about the Improved Crafting Grid at all.
 */
public interface WithdrawCapableMenu {

    /** The Withdraw pipe this menu is drawing from, or {@code null} if none is attached. */
    @Nullable
    BlockPos withdrawPipePos();

    /** Called client-side when a fresh network-inventory snapshot arrives. */
    void setNetworkInventory(List<ItemStack> items);

    List<ItemStack> networkInventory();

    /** Called client-side when a fresh known-recipes snapshot arrives (see {@code LogisticsNetwork#knownRecipes()}). */
    void setNetworkRecipes(List<NetworkRecipe> recipes);

    List<NetworkRecipe> networkRecipes();

    /**
     * How {@link #networkInventory()}'s count should actually be displayed: by construction (see
     * {@code LogisticsNetwork#aggregatedInventory()}), an entry only ever has {@code count == 0}
     * when nothing of it exists anywhere in the network yet and it's listed purely because some
     * Crafting Pipe/module is set up to produce it — a real stock entry is never added in the first
     * place unless its count is at least 1. So zero isn't "none available", it's "nothing on hand,
     * but the network can make it" — shown as the letter {@code C} instead of a numeral for exactly
     * that reason, everywhere a count would otherwise be drawn.
     */
    static String countLabel(int count) {
        return count == 0 ? "C" : String.valueOf(count);
    }
}
