package net.okkara.logicraft.item.module;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.okkara.logicraft.blockentity.pipe.ChemicalPorts;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Every fluid and gas a fluid module's filter can list, in an order both sides agree on (sorted by id). */
public final class FluidFilterEntries {

    public record Entry(String id, Component name, boolean gas) {
    }

    private static List<Entry> cache;

    public static synchronized List<Entry> all() {
        if (cache == null) {
            List<Entry> entries = new ArrayList<>();
            for (Fluid fluid : BuiltInRegistries.FLUID) {
                if (fluid.isSource(fluid.defaultFluidState())) {
                    ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
                    entries.add(new Entry(id.toString(), fluid.getFluidType().getDescription(), false));
                }
            }
            // A fluid and a gas sharing an id (e.g. Mekanism hydrogen) are one entry named after the gas: the filter matches both.
            for (ResourceLocation id : ChemicalPorts.allIds()) {
                String key = id.toString();
                entries.removeIf(entry -> entry.id().equals(key));
                entries.add(new Entry(key, ChemicalPorts.name(id), true));
            }
            entries.sort(Comparator.comparing(Entry::id));
            cache = List.copyOf(entries);
        }
        return cache;
    }

    private FluidFilterEntries() {
    }
}
