package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.logistics.NetworkRecipe;
import net.okkara.logicraft.logistics.PendingRequestInfo;
import net.okkara.logicraft.logistics.TransitInfo;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Implemented by any menu that can show the network search/request grid. {@link
 * RequestPipeMenu} always can; other menus (the Improved Crafting Grid) can too, only when a Request
 * pipe happens to be attached to their block. Letting {@code RequestInventoryPacket}/{@code
 * RequestPacket} and the pipe's periodic refresh target this interface instead of a
 * concrete menu type is what makes that reuse possible without the pipe or packets needing to
 * know about the Improved Crafting Grid at all.
 */
public interface RequestCapableMenu {

    /** The Request pipe this menu is drawing from, or {@code null} if none is attached. */
    @Nullable
    BlockPos requestPipePos();

    /** The level the Request pipe lives in. Usually the player's own, but a Logistics Tablet can reach a grid in another dimension. */
    default ServerLevel requestLevel(ServerPlayer player) {
        return player.serverLevel();
    }

    /** Called client-side when a fresh network-inventory snapshot arrives. */
    void setNetworkInventory(List<ItemStack> items);

    List<ItemStack> networkInventory();

    /** Called client-side when a fresh known-recipes snapshot arrives (see {@code LogisticsNetwork#knownRecipes()}). */
    void setNetworkRecipes(List<NetworkRecipe> recipes);

    List<NetworkRecipe> networkRecipes();

    /** Called client-side when a fresh snapshot of what's still on its way to this pipe arrives. */
    void setRequests(List<TransitInfo> transits, List<PendingRequestInfo> pending);

    /** In-flight transits headed for the Request pipe, with how far along each one is. */
    List<TransitInfo> requestTransits();

    /** The pipe's standing want if the network hasn't covered it yet (empty or a single entry). */
    List<PendingRequestInfo> requestPending();

    /**
     * How {@link #networkInventory()}'s count should actually be displayed. Entries always have a
     * count of at least 1 (see {@code LogisticsNetwork#aggregatedInventory()}); zero is shown as the
     * letter {@code C} ("none on hand, but the network can make it") should one ever turn up.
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
