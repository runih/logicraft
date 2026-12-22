package net.okkara.logicraft.client.screen;

import net.minecraft.Util;
import net.minecraft.core.GlobalPos;

import java.util.HashMap;
import java.util.Map;

/** Remembers which blocks the tablet is connected to, so reopening it or switching back to a card doesn't replay the uplink animation. */
final class TabletUplink {

    private static final long KEEP_ALIVE_MS = 10 * 60 * 1000L;
    private static final Map<GlobalPos, Long> CONNECTED = new HashMap<>();

    private TabletUplink() {
    }

    static boolean isConnected(GlobalPos target) {
        Long since = CONNECTED.get(target);
        if (since == null) {
            return false;
        }
        if (Util.getMillis() - since > KEEP_ALIVE_MS) {
            CONNECTED.remove(target);
            return false;
        }
        return true;
    }

    /** Starts (or, if already connected, keeps) the connection; the clock only starts once, so it really lapses after ten minutes. */
    static void connect(GlobalPos target) {
        if (!isConnected(target)) {
            CONNECTED.put(target, Util.getMillis());
        }
    }

    /** The block couldn't be reached (for instance its chunk isn't loaded), so the next connection has to be made from scratch. */
    static void drop(GlobalPos target) {
        CONNECTED.remove(target);
    }
}
