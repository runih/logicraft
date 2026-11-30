package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;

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

    /** Called client-side when a fresh snapshot of what's still on its way to this pipe arrives. */
    void setRequests(List<TransitInfo> transits, List<PendingRequestInfo> pending);

    /** In-flight transits headed for the Withdraw pipe, with how far along each one is. */
    List<TransitInfo> requestTransits();

    /** The pipe's standing want if the network hasn't covered it yet (empty or a single entry). */
    List<PendingRequestInfo> requestPending();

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

    /** Like {@link #countLabel}, but 1000 and up is shortened to fit a slot: 1.5k, 12k, 3.2M. */
    static String compactCountLabel(int count) {
        if (count < 1000) {
            return countLabel(count);
        }
        boolean million = count >= 1_000_000;
        double scaled = count / (million ? 1_000_000.0 : 1000.0);
        String number = scaled < 10 ? String.valueOf((int) (scaled * 10) / 10.0) : String.valueOf((int) scaled);
        if (number.endsWith(".0")) {
            number = number.substring(0, number.length() - 2);
        }
        return number + (million ? "M" : "k");
    }
}
