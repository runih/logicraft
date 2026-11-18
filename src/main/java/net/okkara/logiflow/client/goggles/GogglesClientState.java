package net.okkara.logiflow.client.goggles;

import net.okkara.logiflow.network.GogglesDataPacket;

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
