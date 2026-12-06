package net.okkara.logicraft.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * The pairing between an Input Redstone Link and its Output links: the Input owns a UUID, and any
 * Signal Key stamped with that UUID makes the Output link holding it follow the Input. Kept in the
 * stack's custom data, like {@link net.okkara.logicraft.item.module.PowerLink} does for Power modules.
 */
public final class SignalLink {

    private static final String KEY = "SignalLink";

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

    public static void stamp(ItemStack stack, UUID id) {
        if (!isLinkedTo(stack, id)) {
            CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putUUID(KEY, id));
        }
    }

    public static String shortId(UUID id) {
        return id.toString().substring(0, 8);
    }

    private SignalLink() {
    }
}
