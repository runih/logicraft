package net.okkara.logicraft.menu;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;

/** A window that runs on the Logistics Tablet's battery; ordering items from the network through it costs power. */
public interface TabletPoweredMenu {

    boolean drawsTabletPower();

    /** The dimension of the block this window works on, so moving items across dimensions can be charged to the dimension link. Server side only. */
    @Nullable
    default ResourceKey<Level> remoteDimension() {
        return null;
    }
}
