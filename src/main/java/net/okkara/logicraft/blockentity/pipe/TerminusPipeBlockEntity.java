package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logicraft.menu.TerminusPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * The overflow destination. An item only ends up here when a Basic pipe (or a Modular Pipe's
 * Polymorph module) names it as its specific destination but has no room left; the item then
 * skips the catch-all Basic pipes and goes to a Terminus pipe that lists it (or accepts
 * everything). It delivers into an attached inventory, or drops the item into the world when
 * nothing is attached — the same behaviour as a Basic pipe, see {@link BasicPipeBlockEntity}.
 * It never claims items by itself, so it does not change how catch-all pipes work.
 */
public class TerminusPipeBlockEntity extends BasicPipeBlockEntity {

    public TerminusPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TERMINUS_PIPE.get(), pos, state);
    }

    @Override
    public boolean isBasicDestinationFor(ItemStack stack) {
        return false;
    }

    @Override
    public boolean isBasicCatchAll() {
        return false;
    }

    @Override
    public boolean isOverflowDestinationFor(ItemStack stack) {
        return acceptsEverything() || filtersContain(stack);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new TerminusPipeMenu(containerId, playerInventory, this);
    }
}
