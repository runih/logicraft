package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import net.okkara.logicraft.integration.mekanism.MekanismChemicals;

import javax.annotation.Nullable;

/** The only way core code reaches Mekanism chemicals: every call is a no-op unless Mekanism is loaded. */
public final class ChemicalPorts {

    public static boolean available() {
        ModList mods = ModList.get();
        return mods != null && mods.isLoaded("mekanism");
    }

    /** The chemical handler of the block at {@code pos}, as seen from {@code side}. */
    @Nullable
    public static ChemicalPort at(Level level, BlockPos pos, Direction side) {
        return available() ? MekanismChemicals.at(level, pos, side) : null;
    }

    /** The chemical an item (a Mekanism tank or similar) holds, used by filter markers. */
    @Nullable
    public static ResourceLocation containedIn(ItemStack stack) {
        return available() && !stack.isEmpty() ? MekanismChemicals.containedIn(stack) : null;
    }

    /** Every Mekanism chemical id (empty without Mekanism). */
    public static java.util.List<ResourceLocation> allIds() {
        return available() ? MekanismChemicals.allIds() : java.util.List.of();
    }

    public static net.minecraft.network.chat.Component name(ResourceLocation id) {
        return available() ? MekanismChemicals.name(id) : net.minecraft.network.chat.Component.literal(id.toString());
    }

    /** The ARGB tint of a chemical, or white when unknown. */
    public static int tint(ResourceLocation id) {
        return available() ? MekanismChemicals.tint(id) : 0xFFFFFFFF;
    }

    private ChemicalPorts() {
    }
}
