package net.okkara.logicraft.item;

/** A block entity that Remote Key Cards can be linked to: it owns the {@link LinkAccess} the cards are checked against. */
public interface RemoteLinkTarget {

    LinkAccess linkAccess();
}
