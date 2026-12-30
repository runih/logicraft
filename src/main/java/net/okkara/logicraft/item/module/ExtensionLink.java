package net.okkara.logicraft.item.module;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The pairing between a Crafting module and its Extension modules: a card stamped with a UUID in the
 * Crafting module's Extensions tab, and any Extension module holding a card with that same UUID is
 * fed by that Crafting module's crafts.
 */
public final class ExtensionLink {

    private static final String KEY = "ExtensionLink";

    @Nullable
    public static UUID get(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.hasUUID(KEY) ? tag.getUUID(KEY) : null;
    }

    public static void stamp(ItemStack stack, UUID id) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(KEY, id));
    }

    public static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private ExtensionLink() {
    }
}
