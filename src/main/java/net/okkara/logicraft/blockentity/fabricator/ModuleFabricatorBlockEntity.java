package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.registry.ModRecipes;
import net.okkara.logicraft.menu.ModuleFabricatorMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.List;

/** Builds the 6 pipe module items. Itself only buildable in a {@link PipeFabricatorBlockEntity}. */
public class ModuleFabricatorBlockEntity extends AbstractFabricatorBlockEntity {

    public ModuleFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MODULE_FABRICATOR.get(), pos, state);
    }

    @Override
    protected int craftDurationFor(AbstractFabricatorRecipe recipe) {
        return FabricatorAnimation.durationFor(recipe.rfCost());
    }

    @Override
    protected void playCraftStartSound() {
        level.playSound(null, worldPosition, SoundEvents.BEACON_POWER_SELECT, SoundSource.BLOCKS, 0.6F, 2.0F);
    }

    /** Ingredients dissolve into the module with a rising tone, then a laser chirps and sparks along its rows. */
    @Override
    protected void onCraftTick(ServerLevel serverLevel, int elapsed) {
        float progress = elapsed / (float) craftDurationTicks();
        if (progress < FabricatorAnimation.ASSEMBLE_END) {
            if (elapsed % 5 == 0) {
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.25F, 0.8F + progress * 2F);
            }
            return;
        }
        float sweep = FabricatorAnimation.laserSweep(progress);
        if (elapsed % 3 == 0) {
            level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 0.3F, 1.6F + sweep * 0.4F);
        }
        if (elapsed % 2 == 0) {
            float[] spot = FabricatorAnimation.laserSpot(progress);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    worldPosition.getX() + 0.5 + spot[0] * 0.35, worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5 + spot[1] * 0.35,
                    2, 0.02, 0.02, 0.02, 0.05);
        }
    }

    @Override
    protected void playCraftDoneSound() {
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.5F, 2.0F);
        level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.5F, 1.8F);
    }

    @Override
    protected List<? extends RecipeHolder<? extends AbstractFabricatorRecipe>> allRecipes() {
        return level == null ? List.of() : level.getRecipeManager().getAllRecipesFor(ModRecipes.MODULE_FABRICATING_TYPE.get());
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.module_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ModuleFabricatorMenu(containerId, playerInventory, this);
    }
}
