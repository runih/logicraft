package net.okkara.logicraft.client.goggles;

import net.okkara.logicraft.network.GogglesDataPacket;

import javax.annotation.Nullable;

/** Caches the most recent server reply for the overlay to render from. */
public final class GogglesClientState {

    @Nullable
    private static GogglesDataPacket latest;

    public static void accept(GogglesDataPacket packet) {
        latest = packet;
    }

    @Nullable
    public static GogglesDataPacket latest() {
        return latest;
    }

    private GogglesClientState() {
    }
}
