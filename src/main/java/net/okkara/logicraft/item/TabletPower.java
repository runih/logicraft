package net.okkara.logicraft.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.logistics.DimensionLinks;
import net.okkara.logicraft.menu.TabletPoweredMenu;
import net.okkara.logicraft.registry.ModItems;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.okkara.logicraft.registry.ModDataComponents;

/** The Logistics Tablet's battery: the charge lives on the stack, and the tablet only works while it has some. */
public final class TabletPower {

    public static final int CAPACITY = 100_000;
    /** What each item moved through the tablet costs, in either direction; browsing is free. A full charge moves 10,000 items. */
    public static final int ITEM_COST = 10;

    private TabletPower() {
    }

    public static int stored(ItemStack tablet) {
        return Math.min(CAPACITY, tablet.getOrDefault(ModDataComponents.TABLET_ENERGY.get(), 0));
    }

    public static void set(ItemStack tablet, int amount) {
        tablet.set(ModDataComponents.TABLET_ENERGY.get(), Math.max(0, Math.min(CAPACITY, amount)));
    }

    public static boolean hasPower(ItemStack tablet) {
        return stored(tablet) > 0;
    }

    /** Whether the player's tablet is still running; a tablet window closes, and won't open, when it isn't. */
    public static boolean online(Player player) {
        return hasPower(find(player));
    }

    /** Takes up to {@code amount} out of the tablet; returns how much it had. */
    public static int draw(ItemStack tablet, int amount) {
        int taken = Math.min(amount, stored(tablet));
        if (taken > 0) {
            set(tablet, stored(tablet) - taken);
        }
        return taken;
    }

    /** The tablet a player is using: the held one first, then any charged one in the inventory. */
    public static ItemStack find(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.LOGISTICS_TABLET.get())) {
                return held;
            }
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ModItems.LOGISTICS_TABLET.get()) && hasPower(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** How many items the player's tablet can still move; unlimited when the window isn't a tablet's. Tells the player when it is none. */
    public static int affordableItems(ServerPlayer player) {
        if (!(player.containerMenu instanceof TabletPoweredMenu menu) || !menu.drawsTabletPower()) {
            return Integer.MAX_VALUE;
        }
        int items = stored(find(player)) / ITEM_COST;
        if (items > 0 && menu.remoteDimension() != null && !menu.remoteDimension().equals(player.level().dimension())) {
            items = Math.min(items, DimensionLinks.affordableItems(player, menu.remoteDimension()));
        } else if (items <= 0) {
            player.displayClientMessage(Component.translatable("item.logicraft.logistics_tablet.no_power").withStyle(ChatFormatting.RED), true);
        }
        return items;
    }

    /** Charges the tablet for {@code count} items moved, if the window belongs to one. */
    public static void payForItems(ServerPlayer player, int count) {
        if (count > 0 && player.containerMenu instanceof TabletPoweredMenu menu && menu.drawsTabletPower()) {
            ItemStack tablet = find(player);
            if (!tablet.isEmpty()) {
                draw(tablet, count * ITEM_COST);
            }
            if (menu.remoteDimension() != null && !menu.remoteDimension().equals(player.level().dimension())) {
                DimensionLinks.payForItems(player, menu.remoteDimension(), count);
            }
        }
    }

    /** Lets any charger that speaks RF fill the tablet, not just the Power Converter. */
    public static IEnergyStorage storage(ItemStack tablet) {
        return new IEnergyStorage() {
            @Override
            public int receiveEnergy(int toReceive, boolean simulate) {
                int accepted = Math.max(0, Math.min(toReceive, CAPACITY - stored(tablet)));
                if (!simulate && accepted > 0) {
                    set(tablet, stored(tablet) + accepted);
                }
                return accepted;
            }

            @Override
            public int extractEnergy(int toExtract, boolean simulate) {
                return 0;
            }

            @Override
            public int getEnergyStored() {
                return stored(tablet);
            }

            @Override
            public int getMaxEnergyStored() {
                return CAPACITY;
            }

            @Override
            public boolean canExtract() {
                return false;
            }

            @Override
            public boolean canReceive() {
                return true;
            }
        };
    }
}
