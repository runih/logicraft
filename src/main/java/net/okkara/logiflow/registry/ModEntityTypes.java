package net.okkara.logiflow.registry;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import net.okkara.logiflow.LogiFlowMod;
import net.okkara.logiflow.logistics.PipeItemEntity;

public final class ModEntityTypes {

    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, LogiFlowMod.MODID);

    /**
     * Under its own registry name so it can have its own renderer — see {@code PipeItemRenderer}
     * — distinct from every other dropped item in the world. The pipes are a thin 4px tube; a
     * normal dropped-item render is noticeably wider than that, which is why it needs its own
     * smaller look rather than reusing {@link EntityType#ITEM}. Uses {@link PipeItemEntity}
     * rather than plain {@link ItemEntity} so it doesn't fight its own controlled movement with
     * vanilla's anti-suffocation push while travelling through the pipe's solid collision shape.
     */
    public static final RegistryObject<EntityType<PipeItemEntity>> PIPE_ITEM = ENTITY_TYPES.register("pipe_item",
            () -> EntityType.Builder.<PipeItemEntity>of(PipeItemEntity::new, MobCategory.MISC)
                    .sized(0.25F, 0.25F)
                    .clientTrackingRange(6)
                    .updateInterval(20)
                    .build("pipe_item"));

    private ModEntityTypes() {
    }
}
