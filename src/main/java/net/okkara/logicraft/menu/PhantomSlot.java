package net.okkara.logicraft.menu;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * A filter/pattern slot: it only ever holds a one-item marker of what to match, never a real item
 * a player can take back out. Pairs with a menu's {@code clicked()} override that intercepts
 * {@code PICKUP}/{@code QUICK_MOVE} on this slot's index to copy-and-clear instead of moving real
 * items — see {@link BasicPipeMenu} for the original, worked-out pattern this was pulled from.
 * Never use this for a slot that holds an actual functional item the pipe needs physically present
 * (a Power Upgrade, a Modular Pipe module) — those stay real {@link SlotItemHandler}s.
 */
public class PhantomSlot extends SlotItemHandler {

    public PhantomSlot(IItemHandler itemHandler, int index, int x, int y) {
        super(itemHandler, index, x, y);
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return false;
    }

    @Override
    public boolean mayPickup(Player player) {
        return false;
    }
}
