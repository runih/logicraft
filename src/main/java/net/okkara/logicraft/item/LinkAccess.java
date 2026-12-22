package net.okkara.logicraft.item;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * Who may link Remote Key Cards to a block, and the key those cards must carry. A block with a card slot (the Remote Vault and the
 * Improved Crafting Grid) owns one. Only the owner (or an operator) can stamp or take cards, and {@link #regenerate()} swaps the key so every
 * card handed out before stops working. The key itself is never sent to clients; they only get {@link #shortId()} to show.
 */
public final class LinkAccess {

    private static final String ID_KEY = "VaultId";
    private static final String OWNER_KEY = "LinkOwner";
    private static final String OWNER_NAME_KEY = "LinkOwnerName";

    private UUID id = UUID.randomUUID();
    @Nullable
    private UUID owner;
    private String ownerName = "";

    public UUID id() {
        return id;
    }

    @Nullable
    public UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    /** Hands the block to {@code player} when it has no owner yet (placed by a machine, or from before owners existed). */
    public boolean claim(Player player) {
        if (owner != null) {
            return false;
        }
        owner = player.getUUID();
        ownerName = player.getGameProfile().getName();
        return true;
    }

    /** Whether {@code player} may stamp, take and regenerate. An unowned block is open to whoever uses it first, who then {@link #claim}s it. */
    public boolean canManage(Player player) {
        return owner == null || owner.equals(player.getUUID()) || player.hasPermissions(2);
    }

    /** A fresh key: cards stamped with the old one no longer match. */
    public void regenerate() {
        id = UUID.randomUUID();
    }

    /** A few hex digits that change with the key, to show it without giving it away. */
    public int shortId() {
        return id.hashCode() & 0xFFFF;
    }

    public static String format(int shortId) {
        return String.format("%04X", shortId & 0xFFFF);
    }

    public void save(CompoundTag tag) {
        tag.putUUID(ID_KEY, id);
        if (owner != null) {
            tag.putUUID(OWNER_KEY, owner);
            tag.putString(OWNER_NAME_KEY, ownerName);
        }
    }

    public void load(CompoundTag tag) {
        if (tag.hasUUID(ID_KEY)) {
            id = tag.getUUID(ID_KEY);
        }
        owner = tag.hasUUID(OWNER_KEY) ? tag.getUUID(OWNER_KEY) : null;
        ownerName = tag.getString(OWNER_NAME_KEY);
    }

    /** Removes what {@link #save} wrote, for update tags that go to every nearby client. */
    public static void strip(CompoundTag tag) {
        tag.remove(ID_KEY);
    }
}
