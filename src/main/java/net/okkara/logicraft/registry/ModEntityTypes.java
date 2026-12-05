package net.okkara.logicraft.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.okkara.logicraft.LogiCraftMod;
import net.okkara.logicraft.logistics.PipeItemEntity;

/** Registers the mod's entity types (currently just the item that travels through pipes). */
public final class ModEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, LogiCraftMod.MODID);

    /**
     * Under its own registry name so it can have its own renderer — see {@code PipeItemRenderer}
     * — distinct from every other dropped item in the world. The pipes are a thin 4px tube; a
     * normal dropped-item render is noticeably wider than that, which is why it needs its own
     * smaller look rather than reusing {@link EntityType#ITEM}. Uses {@link PipeItemEntity}
     * rather than plain {@link ItemEntity} so it doesn't fight its own controlled movement with
     * vanilla's anti-suffocation push while travelling through the pipe's solid collision shape.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<PipeItemEntity>> PIPE_ITEM = ENTITY_TYPES.register("pipe_item",
            () -> EntityType.Builder.<PipeItemEntity>of(PipeItemEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(6)
                    .updateInterval(1)
                    .build("pipe_item"));

    private ModEntityTypes() {
    }
}
