package net.okkara.logicraft.logistics;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.item.MobileChestItem;
import net.okkara.logicraft.menu.MobileChestMenu;

import java.util.List;

/**
 * Keeps every filtered item at {@value MobileChestFilters#TARGET} in the player's inventory: the excess is
 * stored in the Mobile Chest and a shortage is topped up from it.
 */
@EventBusSubscriber(modid = LogiCraftMod.MODID)
public final class MobileChestFilterHandler {

    private static final int INTERVAL = 10;

    private MobileChestFilterHandler() {
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % INTERVAL != 0
                || player.containerMenu != player.inventoryMenu
                // A stack held on the cursor is not in the inventory; balancing now would refill its slot and swallow the stack when it is put down.
                || !player.containerMenu.getCarried().isEmpty()) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack chest = inventory.getItem(i);
            if (chest.getItem() instanceof MobileChestItem && MobileChestFilters.isEnabled(chest)) {
                balance(player, chest);
            }
        }
    }

    /**
     * A filtered item is picked up by the chest first: the inventory only keeps what it needs to stay at
     * {@value MobileChestFilters#TARGET} (and has room for), and the rest goes straight into the chest, so a full inventory doesn't stop the chest collecting.
     */
    @SubscribeEvent
    public static void onItemPickup(ItemEntityPickupEvent.Pre event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) {
            return;
        }
        ItemEntity entity = event.getItemEntity();
        ItemStack stack = entity.getItem();
        if (stack.isEmpty() || entity.hasPickUpDelay() || player.containerMenu instanceof MobileChestMenu) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && !stack.isEmpty(); i++) {
            ItemStack chest = inventory.getItem(i);
            if (!(chest.getItem() instanceof MobileChestItem) || !MobileChestFilters.isEnabled(chest) || !MobileChestFilters.read(chest, player.level().registryAccess()).stream()
                    .anyMatch(filter -> ItemStack.isSameItemSameComponents(filter, stack))) {
                continue;
            }
            int keep = Math.min(Math.max(0, MobileChestFilters.TARGET - count(inventory, stack)), space(inventory, stack));
            int surplus = stack.getCount() - keep;
            if (surplus <= 0) {
                return;
            }
            SimpleContainer contents = new SimpleContainer(((MobileChestItem) chest.getItem()).size());
            chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents.getItems());
            ItemStack rest = addAll(contents, stack.copyWithCount(surplus));
            int stored = surplus - rest.getCount();
            if (stored > 0) {
                chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents.getItems()));
                stack.shrink(stored);
                player.take(entity, stored);
            }
        }
        if (stack.isEmpty()) {
            entity.discard();
            event.setCanPickup(TriState.FALSE);
        }
    }

    private static void balance(ServerPlayer player, ItemStack chest) {
        List<ItemStack> filters = MobileChestFilters.read(chest, player.level().registryAccess());
        if (filters.stream().allMatch(ItemStack::isEmpty)) {
            return;
        }
        SimpleContainer contents = new SimpleContainer(((MobileChestItem) chest.getItem()).size());
        chest.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents.getItems());
        boolean changed = false;
        for (ItemStack filter : filters) {
            if (!filter.isEmpty()) {
                changed |= balance(player.getInventory(), contents, filter);
            }
        }
        if (changed) {
            chest.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents.getItems()));
        }
    }

    private static boolean balance(Inventory inventory, SimpleContainer contents, ItemStack filter) {
        int held = count(inventory, filter);
        if (held > MobileChestFilters.TARGET) {
            int moved = Math.min(held - MobileChestFilters.TARGET, space(contents, filter));
            if (moved > 0) {
                addAll(contents, take(inventory, filter, moved));
                return true;
            }
        } else if (held < MobileChestFilters.TARGET) {
            int moved = Math.min(Math.min(MobileChestFilters.TARGET - held, count(contents, filter)), space(inventory, filter));
            if (moved > 0) {
                inventory.add(takeFromContents(contents, filter, moved));
                return true;
            }
        }
        return false;
    }

    /**
     * Adds {@code stack} one full stack at a time. {@link SimpleContainer#addItem} would drop an oversized stack into a single
     * empty slot, which is then too big to save and loses the surplus.
     */
    static ItemStack addAll(SimpleContainer container, ItemStack stack) {
        ItemStack remaining = stack.copy();
        while (!remaining.isEmpty()) {
            ItemStack rest = container.addItem(remaining.split(Math.min(remaining.getCount(), remaining.getMaxStackSize())));
            if (!rest.isEmpty()) {
                remaining.grow(rest.getCount());
                break;
            }
        }
        return remaining;
    }

    private static int count(Container container, ItemStack filter) {
        int total = 0;
        for (int i = 0; i < slots(container); i++) {
            ItemStack stack = container.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, filter)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    private static int space(Container container, ItemStack filter) {
        int max = filter.getMaxStackSize();
        int free = 0;
        for (int i = 0; i < slots(container); i++) {
            ItemStack stack = container.getItem(i);
            if (stack.isEmpty()) {
                free += max;
            } else if (ItemStack.isSameItemSameComponents(stack, filter)) {
                free += max - stack.getCount();
            }
        }
        return free;
    }

    /** Only the 36 main slots take part, never armour or offhand. */
    private static int slots(Container container) {
        return container instanceof Inventory ? Inventory.INVENTORY_SIZE : container.getContainerSize();
    }

    /** Takes from the main inventory first and from the hotbar last. */
    private static ItemStack take(Inventory inventory, ItemStack filter, int amount) {
        ItemStack taken = filter.copyWithCount(0);
        for (int i = Inventory.INVENTORY_SIZE - 1; i >= 0 && taken.getCount() < amount; i--) {
            ItemStack stack = inventory.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, filter)) {
                int part = Math.min(stack.getCount(), amount - taken.getCount());
                stack.shrink(part);
                taken.grow(part);
                if (stack.isEmpty()) {
                    inventory.setItem(i, ItemStack.EMPTY);
                }
            }
        }
        return taken;
    }

    private static ItemStack takeFromContents(SimpleContainer contents, ItemStack filter, int amount) {
        ItemStack taken = filter.copyWithCount(0);
        for (int i = 0; i < contents.getContainerSize() && taken.getCount() < amount; i++) {
            ItemStack stack = contents.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, filter)) {
                int part = Math.min(stack.getCount(), amount - taken.getCount());
                stack.shrink(part);
                taken.grow(part);
                if (stack.isEmpty()) {
                    contents.setItem(i, ItemStack.EMPTY);
                }
            }
        }
        return taken;
    }
}
