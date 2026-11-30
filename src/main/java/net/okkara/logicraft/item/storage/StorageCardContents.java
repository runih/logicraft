package net.okkara.logicraft.item.storage;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * The stacks stored on a Storage Card, as a sparse list of (slot, stack). They are synced to clients
 * in full, not as a summary: a client that only holds a summary sends that stripped copy straight back
 * to the server whenever it rewrites a slot itself (creative-mode inventory edits), which silently
 * erased the card's items.
 */
public final class StorageCardContents {

    public record Entry(int slot, ItemStack stack) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("slot").forGetter(Entry::slot),
                ItemStack.CODEC.fieldOf("stack").forGetter(Entry::stack)).apply(i, Entry::new));

        private boolean sameAs(Entry other) {
            return slot == other.slot && stack.getCount() == other.stack.getCount() && ItemStack.isSameItemSameComponents(stack, other.stack);
        }
    }

    public static final StorageCardContents EMPTY = new StorageCardContents(List.of(), 0);

    public static final Codec<StorageCardContents> CODEC = Entry.CODEC.listOf().xmap(StorageCardContents::of, StorageCardContents::entries);

    public static final StreamCodec<RegistryFriendlyByteBuf, StorageCardContents> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    private final List<Entry> entries;
    private final int hash;

    private StorageCardContents(List<Entry> entries, int hash) {
        this.entries = entries;
        this.hash = hash;
    }

    public static StorageCardContents of(List<Entry> entries) {
        if (entries.isEmpty()) {
            return EMPTY;
        }
        int hash = 1;
        for (Entry entry : entries) {
            hash = 31 * hash + entry.slot();
            hash = 31 * hash + ItemStack.hashItemAndComponents(entry.stack());
            hash = 31 * hash + entry.stack().getCount();
        }
        return new StorageCardContents(List.copyOf(entries), hash);
    }

    public List<Entry> entries() {
        return entries;
    }

    public int used() {
        return entries.size();
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof StorageCardContents contents) || contents.hash != hash || contents.entries.size() != entries.size()) {
            return false;
        }
        for (int i = 0; i < entries.size(); i++) {
            if (!entries.get(i).sameAs(contents.entries.get(i))) {
                return false;
            }
        }
        return true;
    }

    @Override
    public int hashCode() {
        return hash;
    }
}
