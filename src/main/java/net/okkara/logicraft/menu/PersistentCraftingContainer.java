package net.okkara.logicraft.menu;

import net.minecraft.core.NonNullList;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Same shape as vanilla's {@code TransientCraftingContainer} (the 3x3 grid backing an ordinary
 * Crafting Table), except the backing list is the one saved on the Improved Crafting Grid's block
 * entity instead of a fresh one built per menu-open — so the grid's contents survive closing the
 * screen. {@code onChange} decouples this from any particular menu: {@link
 * net.okkara.logicraft.menu.ImprovedCraftingGridMenu} wires it to {@code slotsChanged}, while the
 * block entity's own read-only recipe-matching view (used to render the hovering result item)
 * passes a no-op, since nothing ever actually mutates that view.
 */
public final class PersistentCraftingContainer implements CraftingContainer {

    private final NonNullList<ItemStack> items;
    private final int width;
    private final int height;
    private final Runnable onChange;

    public PersistentCraftingContainer(Runnable onChange, int width, int height, NonNullList<ItemStack> items) {
        this.onChange = onChange;
        this.width = width;
        this.height = height;
        this.items = items;
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : items) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return slot >= getContainerSize() ? ItemStack.EMPTY : items.get(slot);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack result = ContainerHelper.removeItem(items, slot, amount);
        if (!result.isEmpty()) {
            onChange.run();
        }
        return result;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        onChange.run();
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    @Override
    public int getHeight() {
        return height;
    }

    @Override
    public int getWidth() {
        return width;
    }

    @Override
    public List<ItemStack> getItems() {
        return List.copyOf(items);
    }

    @Override
    public void fillStackedContents(StackedContents contents) {
        for (ItemStack stack : items) {
            contents.accountSimpleStack(stack);
        }
    }
}
