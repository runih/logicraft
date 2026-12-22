package net.okkara.logicraft.client.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.SupplyPipeMenu;

/**
 * Nine filter slots (item + count to keep stocked) and a "Drop to world" switch — opt-in here
 * since losing a requested item to the world instead of a chest is more often a mistake than not.
 */
public class SupplyPipeScreen extends FilterRowPipeScreen<SupplyPipeMenu> {

    public SupplyPipeScreen(SupplyPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected Component toggleLabel() {
        return Component.translatable("gui.logicraft.supply_pipe.drops_to_world");
    }

    @Override
    protected Component secondToggleLabel() {
        return Component.translatable("supply.partial");
    }

    @Override
    protected Component secondToggleTooltip() {
        return Component.translatable("supply.partial_tooltip");
    }

    @Override
    protected Component thirdToggleLabel() {
        return Component.translatable("supply.per_slot");
    }

    @Override
    protected Component thirdToggleTooltip() {
        return Component.translatable("supply.per_slot_tooltip");
    }

    @Override
    protected Component toggleTooltip() {
        return Component.translatable("gui.logicraft.supply_pipe.drops_to_world_tooltip");
    }
}
