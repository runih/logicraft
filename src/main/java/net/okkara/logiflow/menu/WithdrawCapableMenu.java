package net.okkara.logiflow.menu;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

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
}
