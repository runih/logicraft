package net.okkara.logicraft.blockentity.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.storage.StorageVaultBlock;
import net.okkara.logicraft.item.storage.StorageCardContents;
import net.okkara.logicraft.item.storage.StorageCardItem;
import net.okkara.logicraft.menu.StorageVaultMenu;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModDataComponents;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A modular chest: the Storage Card inside decides how many slots exist (see {@link StorageCardItem}).
 * The items belong to the card, not the block: they are kept in the card's {@link StorageCardContents}, so
 * moving a card to another vault moves its items along. While a card is installed the vault works on a
 * live copy of them (the item handler) and writes it back onto the card whenever the card is read or saved.
 *
 * <p>The block's look (fill level) and the item icon / tooltip are refreshed at most once a second
 * after the contents change, so busy pipes feeding a vault don't flood clients with updates.
 */
public class StorageVaultBlockEntity extends BlockEntity implements MenuProvider {

    public static final int TOP_ITEM_COUNT = 12;

    private static final int MAX_SLOTS = StorageCardItem.capacityOfTier(StorageCardItem.MAX_TIER);
    /** What an infinite slot holds while loaded; big enough never to run dry, small enough that sums over every slot cannot overflow. */
    public static final int CREATIVE_COUNT = 1 << 20;

    private static final int REFRESH_COOLDOWN_TICKS = 20;
    private static final String CARD_KEY = "CardTier";
    private static final String USED_KEY = "Used";
    private static final String CARD_STACK_KEY = "Card";
    private static final String STACK_KEY = "Stack";
    private static final String TOP_KEY = "Top";
    private static final String TOP_COUNT_KEY = "N";

    /** One of the most plentiful item types, with the total stored across all slots. */
    public record TopItem(ItemStack stack, int total) {
    }

    private ItemStack card = ItemStack.EMPTY;
    private final VaultHandler handler = new VaultHandler();
    private int usedCache;
    private int contentVersion;
    private boolean usedDirty = true;
    /** The handler changed since the items were last written onto the card. */
    private boolean cardStale;
    private boolean viewDirty;
    private int refreshCooldown;
    /** For a mirror: the contentVersion of the vault it shows when its block last refreshed. */
    private int mirroredVersion;
    private List<TopItem> topItems = List.of();
    /** Client side only: the card tier the server last reported. */
    private int clientTier;

    public StorageVaultBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.STORAGE_VAULT.get(), pos, state);
    }

    protected StorageVaultBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    private static final IItemHandler OFFLINE_HANDLER = new ItemStackHandler(0);

    /** Where the items really live: this vault, or for a mirror the vault it shows; null while that one is out of reach. */
    @Nullable
    protected StorageVaultBlockEntity content() {
        return this;
    }

    /** The card as installed, without writing the items onto it first. */
    protected ItemStack rawCard() {
        return card;
    }

    public IItemHandler itemHandler() {
        StorageVaultBlockEntity content = content();
        return content == this ? handler : content == null ? OFFLINE_HANDLER : content.itemHandler();
    }

    /** The installed card, with its stored items up to date. */
    public ItemStack card() {
        flushToCard();
        return card;
    }

    public int tier() {
        StorageVaultBlockEntity content = content();
        return content == this ? StorageCardItem.tierOf(card) : content == null ? 0 : content.tier();
    }

    public int capacity() {
        return StorageCardItem.capacityOfTier(tier());
    }

    /** Whether a Creative Card is installed: its slots hold an endless supply of one item each. */
    public boolean creative() {
        return StorageCardItem.isCreative(tier());
    }

    /**
     * Creative card: takes {@code stack} into the vault. Stacks of an item already held anywhere are simply
     * absorbed; otherwise, if {@code slot} is free, it becomes that slot's infinite item. Returns whether the stack was taken.
     */
    public boolean creativeAccept(int slot, ItemStack stack) {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            return content != null && content.creativeAccept(slot, stack);
        }
        if (!creative() || stack.isEmpty() || slot < 0 || slot >= capacity() || !handler.getStackInSlot(slot).isEmpty() && !sameKind(handler.getStackInSlot(slot), stack)) {
            return false;
        }
        if (holds(stack)) {
            return true;
        }
        handler.setRaw(slot, stack.copyWithCount(CREATIVE_COUNT));
        contentsChanged();
        return true;
    }

    /** Creative card: takes {@code stack} into its own slot, the first free one if it is new. Returns whether the stack was taken. */
    public boolean creativeAccept(ItemStack stack) {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            return content != null && content.creativeAccept(stack);
        }
        if (!creative() || stack.isEmpty()) {
            return false;
        }
        if (holds(stack)) {
            return true;
        }
        for (int i = 0; i < capacity(); i++) {
            if (handler.getStackInSlot(i).isEmpty()) {
                return creativeAccept(i, stack);
            }
        }
        return false;
    }

    /** Creative card: empties {@code slot}, so its item stops being endless. */
    public void creativeClear(int slot) {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            if (content != null) {
                content.creativeClear(slot);
            }
            return;
        }
        if (creative() && slot >= 0 && slot < capacity() && !handler.getStackInSlot(slot).isEmpty()) {
            handler.setRaw(slot, ItemStack.EMPTY);
            contentsChanged();
        }
    }

    private boolean holds(ItemStack stack) {
        for (int i = 0; i < capacity(); i++) {
            if (sameKind(handler.getStackInSlot(i), stack)) {
                return true;
            }
        }
        return false;
    }

    private static boolean sameKind(ItemStack held, ItemStack stack) {
        return !held.isEmpty() && ItemStack.isSameItemSameComponents(held, stack);
    }

    public int usedSlots() {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            return content == null ? 0 : content.usedSlots();
        }
        if (usedDirty) {
            int used = 0;
            for (int i = 0; i < MAX_SLOTS; i++) {
                if (!handler.getStackInSlot(i).isEmpty()) {
                    used++;
                }
            }
            usedCache = used;
            usedDirty = false;
        }
        return usedCache;
    }

    public List<TopItem> topItems() {
        StorageVaultBlockEntity content = content();
        return content == this || content == null ? topItems : content.topItems();
    }

    /** Installs {@code newCard} (or removes the card when empty); the items on it become the vault's contents, and the old card keeps its own. */
    public void setCard(ItemStack newCard) {
        if (level == null || level.isClientSide) {
            return;
        }
        flushToCard();
        card = newCard.isEmpty() ? ItemStack.EMPTY : newCard.copyWithCount(1);
        loadFromCard();
        contentVersion++;
        usedDirty = true;
        refreshCooldown = 0;
        viewDirty = true;
        setChanged();
    }

    private void loadFromCard() {
        for (int i = 0; i < MAX_SLOTS; i++) {
            handler.setRaw(i, ItemStack.EMPTY);
        }
        cardStale = false;
        if (card.isEmpty()) {
            return;
        }
        int capacity = capacity();
        boolean creative = creative();
        for (StorageCardContents.Entry entry : card.getOrDefault(ModDataComponents.STORAGE_CONTENTS.get(), StorageCardContents.EMPTY).entries()) {
            if (entry.slot() >= 0 && entry.slot() < capacity) {
                // The card only stores the item (count 1); the count itself is never persisted.
                handler.setRaw(entry.slot(), creative ? entry.stack().copyWithCount(CREATIVE_COUNT) : entry.stack().copy());
            }
        }
    }

    /** Writes the handler's stacks onto the card; done lazily, whenever the card is read or saved. */
    private void flushToCard() {
        if (!cardStale || card.isEmpty()) {
            return;
        }
        cardStale = false;
        List<StorageCardContents.Entry> entries = new ArrayList<>();
        boolean creative = creative();
        for (int i = 0; i < MAX_SLOTS; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (!stack.isEmpty()) {
                entries.add(new StorageCardContents.Entry(i, creative ? stack.copyWithCount(1) : stack.copy()));
            }
        }
        if (entries.isEmpty()) {
            card.remove(ModDataComponents.STORAGE_CONTENTS.get());
        } else {
            card.set(ModDataComponents.STORAGE_CONTENTS.get(), StorageCardContents.of(entries));
        }
    }

    /** Bumps on every change to the stored items, so cached views of them (a menu's search results) know when to refresh. */
    public int contentVersion() {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            return content == null ? -1 : content.contentVersion();
        }
        return contentVersion;
    }

    /** Merges stacks of the same item together and lays them out in {@code mode} order from the first slot. */
    public void sort(VaultSort mode) {
        StorageVaultBlockEntity content = content();
        if (content != this) {
            if (content != null) {
                content.sort(mode);
            }
            return;
        }
        if (level == null || level.isClientSide) {
            return;
        }
        List<ItemStack> merged = new ArrayList<>();
        boolean creative = creative();
        for (int i = 0; i < MAX_SLOTS; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            int remaining = stack.getCount();
            if (creative && merged.stream().anyMatch(target -> ItemStack.isSameItemSameComponents(target, stack))) {
                continue;
            }
            for (ItemStack target : merged) {
                if (!creative && remaining > 0 && target.getCount() < target.getMaxStackSize() && ItemStack.isSameItemSameComponents(target, stack)) {
                    int moved = Math.min(remaining, target.getMaxStackSize() - target.getCount());
                    target.grow(moved);
                    remaining -= moved;
                }
            }
            if (remaining > 0) {
                merged.add(stack.copyWithCount(remaining));
            }
        }
        merged.sort(mode.comparator(sample -> {
            int total = 0;
            for (ItemStack other : merged) {
                if (ItemStack.isSameItemSameComponents(other, sample)) {
                    total += other.getCount();
                }
            }
            return total;
        }));
        for (int i = 0; i < MAX_SLOTS; i++) {
            handler.setRaw(i, i < merged.size() ? merged.get(i) : ItemStack.EMPTY);
        }
        contentsChanged();
    }

    private void contentsChanged() {
        contentVersion++;
        cardStale = true;
        usedDirty = true;
        viewDirty = true;
        setChanged();
    }

    public void serverTick() {
        int version = contentVersion();
        if (content() != this && version != mirroredVersion) {
            mirroredVersion = version;
            viewDirty = true;
        }
        if (refreshCooldown > 0) {
            refreshCooldown--;
        }
        if (viewDirty && refreshCooldown == 0 && level != null) {
            viewDirty = false;
            refreshCooldown = REFRESH_COOLDOWN_TICKS;
            refreshView();
        }
    }

    private void refreshView() {
        StorageVaultBlockEntity content = content();
        List<TopItem> newTop = content == this ? computeTopItems() : content == null ? List.of() : content.topItems();
        boolean topChanged = !sameTop(newTop, topItems);
        topItems = newTop;

        int capacity = capacity();
        int used = usedSlots();
        int fill = 0;
        if (capacity > 0 && used > 0) {
            fill = used >= capacity ? StorageVaultBlock.MAX_FILL
                    : Math.max(1, Math.min(StorageVaultBlock.MAX_FILL - 1, Math.round(used * (float) StorageVaultBlock.MAX_FILL / capacity)));
        }
        BlockState state = getBlockState();
        BlockState updated = state.setValue(StorageVaultBlock.CARD, Math.min(tier(), StorageCardItem.MAX_TIER)).setValue(StorageVaultBlock.FILL, fill);
        if (updated != state) {
            level.setBlock(worldPosition, updated, Block.UPDATE_ALL);
        } else if (topChanged) {
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private List<TopItem> computeTopItems() {
        List<ItemStack> kinds = new ArrayList<>();
        List<int[]> totals = new ArrayList<>();
        for (int i = 0; i < MAX_SLOTS; i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            int found = -1;
            for (int k = 0; k < kinds.size(); k++) {
                if (ItemStack.isSameItemSameComponents(kinds.get(k), stack)) {
                    found = k;
                    break;
                }
            }
            if (found < 0) {
                kinds.add(stack.copyWithCount(1));
                totals.add(new int[]{stack.getCount()});
            } else {
                totals.get(found)[0] += stack.getCount();
            }
        }
        List<TopItem> all = new ArrayList<>();
        for (int k = 0; k < kinds.size(); k++) {
            all.add(new TopItem(kinds.get(k), totals.get(k)[0]));
        }
        all.sort((a, b) -> Integer.compare(b.total(), a.total()));
        return List.copyOf(all.subList(0, Math.min(TOP_ITEM_COUNT, all.size())));
    }

    private static boolean sameTop(List<TopItem> a, List<TopItem> b) {
        if (a.size() != b.size()) {
            return false;
        }
        for (int i = 0; i < a.size(); i++) {
            if (a.get(i).total() != b.get(i).total() || !ItemStack.isSameItemSameComponents(a.get(i).stack(), b.get(i).stack())) {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!card.isEmpty()) {
            tag.put(CARD_STACK_KEY, card().save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        card = tag.contains(CARD_STACK_KEY) ? ItemStack.parse(registries, tag.getCompound(CARD_STACK_KEY)).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        loadFromCard();
        usedDirty = true;
        topItems = computeTopItems();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(CARD_KEY, tier());
        tag.putInt(USED_KEY, usedSlots());
        ListTag top = new ListTag();
        for (TopItem item : topItems) {
            CompoundTag entry = new CompoundTag();
            entry.put(STACK_KEY, item.stack().save(registries));
            entry.putInt(TOP_COUNT_KEY, item.total());
            top.add(entry);
        }
        tag.put(TOP_KEY, top);
        return tag;
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        clientTier = tag.getInt(CARD_KEY);
        usedCache = tag.getInt(USED_KEY);
        usedDirty = false;
        List<TopItem> top = new ArrayList<>();
        ListTag list = tag.getList(TOP_KEY, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack stack = ItemStack.parse(registries, entry.getCompound(STACK_KEY)).orElse(ItemStack.EMPTY);
            if (!stack.isEmpty()) {
                top.add(new TopItem(stack, entry.getInt(TOP_COUNT_KEY)));
            }
        }
        topItems = List.copyOf(top);
    }

    /** The default would run {@link #loadAdditional}, which knows nothing of the summary the update tag carries. */
    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public int displayTier() {
        return level != null && level.isClientSide ? clientTier : tier();
    }

    public int displayCapacity() {
        return StorageCardItem.capacityOfTier(displayTier());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.storage_vault");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new StorageVaultMenu(containerId, inventory, this);
    }

    /** All {@link #MAX_SLOTS} stacks always exist; only the first {@link #capacity()} are visible to the outside. */
    private final class VaultHandler extends ItemStackHandler {

        VaultHandler() {
            super(MAX_SLOTS);
        }

        void setRaw(int slot, ItemStack stack) {
            stacks.set(slot, stack);
        }

        @Override
        public int getSlots() {
            return capacity();
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (creative()) {
                return slot >= 0 && slot < capacity() && sameKind(stacks.get(slot), stack);
            }
            return slot < capacity();
        }

        /** On a Creative Card only a slot already holding the item takes it, and swallows it; pipes cannot create new infinite slots. */
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!creative()) {
                return super.insertItem(slot, stack, simulate);
            }
            return isItemValid(slot, stack) ? ItemStack.EMPTY : stack;
        }

        /** Infinite slots hand out copies and never shrink. */
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (!creative()) {
                return super.extractItem(slot, amount, simulate);
            }
            if (amount <= 0 || slot < 0 || slot >= capacity() || stacks.get(slot).isEmpty()) {
                return ItemStack.EMPTY;
            }
            ItemStack held = stacks.get(slot);
            return held.copyWithCount(Math.min(amount, held.getMaxStackSize()));
        }

        @Override
        protected void onContentsChanged(int slot) {
            contentsChanged();
        }
    }
}
