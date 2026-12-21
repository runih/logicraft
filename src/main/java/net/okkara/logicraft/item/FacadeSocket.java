package net.okkara.logicraft.item;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.okkara.logicraft.registry.ModBlocks;

import javax.annotation.Nullable;

/**
 * How an open facade's socket is dressed: the {@link FacadeStyle} and the block whose texture the trim
 * is made of. A null trim means the default: the pipe's own look, like the socket where a pipe meets a storage vault.
 */
public record FacadeSocket(FacadeStyle style, @Nullable Block trim) {

    public static final FacadeSocket DEFAULT = new FacadeSocket(FacadeStyle.CONNECTOR, null);

    private static final String STYLE_KEY = "FacadeStyle";
    private static final String TRIM_KEY = "FacadeTrim";
    private static final String INGOT_SUFFIX = "_ingot";

    /** Metal ingots and wood can be used as trim. */
    public static boolean isTrimMaterial(ItemStack stack) {
        return !stack.isEmpty() && (isIngot(stack) || stack.is(ItemTags.PLANKS) || stack.is(ItemTags.LOGS));
    }

    private static boolean isIngot(ItemStack stack) {
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.endsWith(INGOT_SUFFIX);
    }

    /** The block a trim item looks like: planks and logs as themselves, an ingot as its storage block (iron if it has none). */
    @Nullable
    public static Block trimBlockFor(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem blockItem) {
            return blockItem.getBlock();
        }
        if (!isIngot(stack)) {
            return null;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        ResourceLocation storage = ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path.substring(0, path.length() - INGOT_SUFFIX.length()) + "_block");
        return BuiltInRegistries.BLOCK.getOptional(storage).orElse(Blocks.IRON_BLOCK);
    }

    public Block trimOrDefault() {
        return trim == null ? ModBlocks.BASIC_PIPE.get() : trim;
    }

    /** True for trim made from an ingot's block; wood trim stays matte. */
    public boolean isMetallic() {
        if (trim == null) {
            return false;
        }
        var state = trimOrDefault().defaultBlockState();
        return !state.is(net.minecraft.tags.BlockTags.PLANKS) && !state.is(net.minecraft.tags.BlockTags.LOGS);
    }

    public void save(CompoundTag tag) {
        tag.putString(STYLE_KEY, style.getSerializedName());
        if (trim != null) {
            tag.putString(TRIM_KEY, BuiltInRegistries.BLOCK.getKey(trim).toString());
        }
    }

    public static FacadeSocket load(CompoundTag tag) {
        Block trim = null;
        ResourceLocation id = tag.contains(TRIM_KEY) ? ResourceLocation.tryParse(tag.getString(TRIM_KEY)) : null;
        if (id != null) {
            trim = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        }
        return new FacadeSocket(FacadeStyle.byName(tag.getString(STYLE_KEY)), trim);
    }
}
