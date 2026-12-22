package net.okkara.logicraft.item;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.okkara.logicraft.registry.ModDataComponents;

/** The Logistics Tablet's battery: the charge lives on the stack, and the tablet only works while it has some. */
public final class TabletPower {

    public static final int CAPACITY = 100_000;
    /** What an open tablet window draws: 80 RF a second, so a full charge lasts about twenty minutes. */
    public static final int DRAW_PER_TICK = 4;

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

    /** Takes up to {@code amount} out of the tablet; returns how much it had. */
    public static int draw(ItemStack tablet, int amount) {
        int taken = Math.min(amount, stored(tablet));
        if (taken > 0) {
            set(tablet, stored(tablet) - taken);
        }
        return taken;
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
