package net.okkara.logicraft.blockentity.redstone;

import java.util.UUID;

/** A block entity that can be driven by a redstone channel sent through the pipes by a {@link SignalBroadcaster}. */
public interface SignalReceiver {

    /** Whether this receiver currently follows {@code channel}. */
    boolean listensTo(UUID channel);

    /** Delivers the sender's level for {@code channel}; the sender repeats it every few ticks while it is alive. */
    void receive(UUID channel, int signal, long now);
}
