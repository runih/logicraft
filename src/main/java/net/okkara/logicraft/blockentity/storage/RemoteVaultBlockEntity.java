package net.okkara.logicraft.blockentity.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.LinkAccess;
import net.okkara.logicraft.item.RemoteKeyCardItem;
import net.okkara.logicraft.item.RemoteLink;
import net.okkara.logicraft.item.RemoteLinkTarget;
import net.okkara.logicraft.menu.RemoteVaultMenu;
import net.okkara.logicraft.network.RemoteViewPacket;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * A Storage Vault that can be opened from anywhere with a Remote Chest holding a Remote Key Card stamped by it. It has an id of its own
 * (what the cards carry) and a key slot where blank Remote Key Cards get stamped. While someone is connected through a Remote Chest, a
 * snapshot of their surroundings (see {@link RemoteView}) is sent to everyone near the vault, which draws it inside the glass.
 */
public class RemoteVaultBlockEntity extends StorageVaultBlockEntity implements RemoteLinkTarget {

    private static final String KEY_KEY = "StampKey";
    private static final int RESEND_TICKS = 100;

    private final LinkAccess linkAccess = new LinkAccess();
    private ItemStack stampKey = ItemStack.EMPTY;
    private long lastSent;
    /** The surroundings on show: the last one sent (server) or received (client). */
    @Nullable
    private RemoteView view;

    public RemoteVaultBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REMOTE_VAULT.get(), pos, state);
    }

    @Override
    public LinkAccess linkAccess() {
        return linkAccess;
    }

    /** Swaps the key, so every card handed out so far stops working, and re-stamps the card waiting in the slot. */
    public void regenerateKey() {
        linkAccess.regenerate();
        if (!stampKey.isEmpty() && level != null) {
            RemoteLink.stamp(stampKey, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
        }
        setChanged();
    }

    /** Whether a Remote Key Card sits in the card slot: this vault then shows the items of the vault the card is linked to. */
    public boolean isMirror() {
        return rawCard().getItem() instanceof RemoteKeyCardItem;
    }

    /** One level only: a mirror never follows another mirror, and one out of reach (unloaded, removed, re-keyed) shows nothing. */
    @Nullable
    @Override
    protected StorageVaultBlockEntity content() {
        if (!isMirror()) {
            return this;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        RemoteVaultBlockEntity target = RemoteLink.resolve(serverLevel.getServer(), rawCard());
        return target != null && target != this && !target.isMirror() ? target : null;
    }

    public ItemStack stampKey() {
        return stampKey;
    }

    /** Keeps {@code key} in the stamp slot; a blank Remote Key Card is stamped with this vault on the way in. */
    public void setStampKey(ItemStack key) {
        if (!key.isEmpty() && level != null && RemoteLink.get(key) == null) {
            RemoteLink.stamp(key, linkAccess.id(), GlobalPos.of(level.dimension(), worldPosition));
        }
        stampKey = key;
        setChanged();
    }

    @Nullable
    public RemoteView view() {
        return view;
    }

    /** Client side: a snapshot (or null to clear it) arrived from the server. */
    public void setClientView(@Nullable RemoteView newView) {
        view = newView;
    }

    /** Server side: shows what surrounds {@code player} now. Unchanged surroundings are only resent now and then, for players who came near since. */
    public void pushView(ServerPlayer player) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RemoteView fresh = RemoteView.capture(player.serverLevel(), player.blockPosition(), player.getEyePosition());
        long now = serverLevel.getGameTime();
        if (view != null && view.sameAs(fresh) && now - lastSent < RESEND_TICKS) {
            return;
        }
        view = fresh;
        lastSent = now;
        send(serverLevel, fresh);
    }

    public void clearView() {
        if (level instanceof ServerLevel serverLevel && view != null) {
            view = null;
            send(serverLevel, null);
        }
    }

    private void send(ServerLevel serverLevel, @Nullable RemoteView shown) {
        PacketDistributor.sendToPlayersTrackingChunk(serverLevel, new ChunkPos(worldPosition),
                new RemoteViewPacket(worldPosition, shown == null ? new int[0] : shown.stateIds(), shown == null ? new byte[0] : shown.cells()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        linkAccess.save(tag);
        if (!stampKey.isEmpty()) {
            tag.put(KEY_KEY, stampKey.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        linkAccess.load(tag);
        stampKey = tag.contains(KEY_KEY) ? ItemStack.parse(registries, tag.getCompound(KEY_KEY)).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.remote_vault");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new RemoteVaultMenu(containerId, inventory, this);
    }
}
