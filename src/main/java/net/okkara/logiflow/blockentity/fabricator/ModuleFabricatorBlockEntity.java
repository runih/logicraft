package net.okkara.logiflow.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.menu.ModuleFabricatorMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/** Builds the 6 pipe module items. Itself only buildable in a {@link PipeFabricatorBlockEntity}. */
public class ModuleFabricatorBlockEntity extends AbstractFabricatorBlockEntity {

    public ModuleFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.MODULE_FABRICATOR.get(), pos, state);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.module_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ModuleFabricatorMenu(containerId, playerInventory, this);
    }
}
