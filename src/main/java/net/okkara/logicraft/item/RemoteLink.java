package net.okkara.logicraft.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.okkara.logicraft.logistics.DimensionLinks;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.okkara.logicraft.blockentity.crafting.ImprovedCraftingGridBlockEntity;
import net.okkara.logicraft.blockentity.storage.RemoteVaultBlockEntity;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The pairing between a linkable block (Remote Vault, Improved Crafting Grid) and its Remote Key Cards: the block owns a key (see {@link LinkAccess}), and a card stamped with that key (and the
 * block's dimension and position, so the card knows where to look) opens it. Kept in the stack's custom data like {@link SignalLink}.
 */
public final class RemoteLink {

    private static final String KEY = "RemoteVault";

    /** Where a key points: the vault's id and place. */
    public record Link(UUID id, GlobalPos pos) {
    }

    @Nullable
    public static Link get(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag tag = data.copyTag().getCompound(KEY);
        ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("Dim"));
        if (!tag.hasUUID("Id") || dimension == null) {
            return null;
        }
        return new Link(tag.getUUID("Id"), GlobalPos.of(ResourceKey.create(Registries.DIMENSION, dimension), BlockPos.of(tag.getLong("Pos"))));
    }

    public static void stamp(ItemStack stack, UUID id, GlobalPos pos) {
        CompoundTag link = new CompoundTag();
        link.putUUID("Id", id);
        link.putString("Dim", pos.dimension().location().toString());
        link.putLong("Pos", pos.pos().asLong());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.put(KEY, link));
    }

    /** Back to a blank card, ready to be linked to a block again. */
    public static void clear(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
    }

    /** The block {@code card} points at, or null when the card is blank, the place isn't loaded, or the block there no longer has the card's key. */
    @Nullable
    public static BlockEntity resolveTarget(MinecraftServer server, ItemStack card) {
        Link link = get(card);
        if (link == null) {
            return null;
        }
        ServerLevel level = server.getLevel(link.pos().dimension());
        if (level == null || !level.isLoaded(link.pos().pos())) {
            return null;
        }
        BlockEntity target = level.getBlockEntity(link.pos().pos());
        return target instanceof RemoteLinkTarget linkTarget && linkTarget.linkAccess().id().equals(link.id()) ? target : null;
    }

    /** Like {@link #resolveTarget(MinecraftServer, ItemStack)}, but also null when {@code player} has no working dimension link to where the card points. */
    @Nullable
    public static BlockEntity resolveTarget(ServerPlayer player, ItemStack card) {
        BlockEntity target = resolveTarget(player.server, card);
        return target != null && target.getLevel() != null && DimensionLinks.check(player, target.getLevel().dimension()) == DimensionLinks.Status.OK ? target : null;
    }

    @Nullable
    public static RemoteVaultBlockEntity resolve(ServerPlayer player, ItemStack card) {
        return resolveTarget(player, card) instanceof RemoteVaultBlockEntity vault ? vault : null;
    }

    @Nullable
    public static ImprovedCraftingGridBlockEntity resolveGrid(ServerPlayer player, ItemStack card) {
        return resolveTarget(player, card) instanceof ImprovedCraftingGridBlockEntity grid ? grid : null;
    }

    /** Tells {@code player} why the card's target is out of reach, when the only thing in the way is the dimension link. */
    public static void explainBlocked(ServerPlayer player, ItemStack card) {
        Link link = get(card);
        if (link == null || link.pos().dimension().equals(player.level().dimension())) {
            return;
        }
        DimensionLinks.Status status = DimensionLinks.check(player, link.pos().dimension());
        if (status != DimensionLinks.Status.OK) {
            player.displayClientMessage(DimensionLinks.message(status, player.level().dimension(), link.pos().dimension()), true);
        }
    }

    /** The vault {@code card} points at, or null when it doesn't point at a reachable vault. */
    @Nullable
    public static RemoteVaultBlockEntity resolve(MinecraftServer server, ItemStack card) {
        return resolveTarget(server, card) instanceof RemoteVaultBlockEntity vault ? vault : null;
    }

    /** The Improved Crafting Grid {@code card} points at, or null when it doesn't point at a reachable one. */
    @Nullable
    public static ImprovedCraftingGridBlockEntity resolveGrid(MinecraftServer server, ItemStack card) {
        return resolveTarget(server, card) instanceof ImprovedCraftingGridBlockEntity grid ? grid : null;
    }

    /** The card's own name when it has one, otherwise where it points. */
    public static String label(ItemStack card, Link link) {
        return card.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) ? card.getHoverName().getString() : describe(link);
    }

    public static String describe(Link link) {
        BlockPos pos = link.pos().pos();
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + " (" + link.pos().dimension().location().getPath() + ")";
    }

    public static boolean sameDimension(Link link, Level level) {
        return link.pos().dimension().equals(level.dimension());
    }

    private RemoteLink() {
    }
}
