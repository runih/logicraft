package net.okkara.logicraft.item.module;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The pairing between a Power Converter and its Power modules: the Converter owns a UUID, and any
 * Power module stamped with that same UUID receives RF from it. Stored in the stack's custom data
 * so it survives being moved between inventories and pipes without a bespoke data component.
 */
public final class PowerLink {

    private static final String KEY = "PowerLink";

    @Nullable
    public static UUID get(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null || !data.contains(KEY)) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return tag.hasUUID(KEY) ? tag.getUUID(KEY) : null;
    }

    public static boolean isLinkedTo(ItemStack stack, UUID id) {
        return id.equals(get(stack));
    }

    /** Stamps the whole stack in place; returns whether anything changed. */
    public static boolean stamp(ItemStack stack, UUID id) {
        if (isLinkedTo(stack, id)) {
            return false;
        }
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(KEY, id));
        return true;
    }

    public static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private PowerLink() {
    }
}
