package net.okkara.logiflow.menu;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Same as vanilla's {@link ResultSlot}, except after the normal ingredient consumption it tries to
 * refill any grid slot that's now empty from the Improved Crafting Grid's buffer chest. Place a
 * recipe's ingredients once and repeated crafting keeps working automatically as long as the
 * buffer holds matching stock, instead of requiring the player to manually restock the grid from
 * their own inventory every time.
 */
final class BufferFedResultSlot extends ResultSlot {

    private final CraftingContainer craftingContainer;
    private final IItemHandler buffer;

    BufferFedResultSlot(Player player, CraftingContainer craftingContainer, Container resultContainer,
                         IItemHandler buffer, int slot, int x, int y) {
        super(player, craftingContainer, resultContainer, slot, x, y);
        this.craftingContainer = craftingContainer;
        this.buffer = buffer;
    }

    @Override
    public void onTake(Player player, ItemStack stack) {
        ItemStack[] before = new ItemStack[craftingContainer.getContainerSize()];
        for (int i = 0; i < before.length; i++) {
            before[i] = craftingContainer.getItem(i).copy();
        }

        super.onTake(player, stack);

        for (int i = 0; i < before.length; i++) {
            if (!craftingContainer.getItem(i).isEmpty() || before[i].isEmpty()) {
                continue;
            }
            ItemStack refill = extractOneMatching(before[i]);
            if (!refill.isEmpty()) {
                craftingContainer.setItem(i, refill);
            }
        }
    }

    private ItemStack extractOneMatching(ItemStack template) {
        for (int slot = 0; slot < buffer.getSlots(); slot++) {
            ItemStack existing = buffer.getStackInSlot(slot);
            if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, template)) {
                continue;
            }
            ItemStack extracted = buffer.extractItem(slot, 1, false);
            if (!extracted.isEmpty()) {
                return extracted;
            }
        }
        return ItemStack.EMPTY;
    }
}
