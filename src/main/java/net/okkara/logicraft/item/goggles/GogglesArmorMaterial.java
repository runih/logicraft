package net.okkara.logicraft.item.goggles;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.okkara.logicraft.LogiCraftMod;

import java.util.List;
import java.util.Map;

/** Purely functional (zero defense) — the goggles are a debug tool, not armor. */
public final class GogglesArmorMaterial {

    public static final DeferredRegister<ArmorMaterial> ARMOR_MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, LogiCraftMod.MODID);

    public static final DeferredHolder<ArmorMaterial, ArmorMaterial> GOGGLES = ARMOR_MATERIALS.register("goggles",
            () -> new ArmorMaterial(
                    Map.of(ArmorItem.Type.HELMET, 0),
                    0,
                    SoundEvents.ARMOR_EQUIP_GENERIC,
                    () -> Ingredient.of(Items.GLASS_PANE),
                    List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(LogiCraftMod.MODID, "goggles"))),
                    0f,
                    0f));

    private GogglesArmorMaterial() {
    }
}
