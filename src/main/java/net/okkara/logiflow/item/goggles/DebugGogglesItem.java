package net.okkara.logiflow.item.goggles;

import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;

/** Worn in the head slot; while equipped, looking at a LogiFlow pipe shows a debug overlay. */
public class DebugGogglesItem extends ArmorItem {

    public DebugGogglesItem(Item.Properties properties) {
        super(GogglesArmorMaterial.INSTANCE, ArmorItem.Type.HELMET, properties);
    }
}
