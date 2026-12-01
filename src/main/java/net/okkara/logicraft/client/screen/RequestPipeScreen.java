package net.okkara.logicraft.client.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.RequestPipeMenu;

/**
 * Nine filter slots (item + count to keep stocked) and a "Drop to world" switch — opt-in here
 * since losing a requested item to the world instead of a chest is more often a mistake than not.
 */
public class RequestPipeScreen extends FilterRowPipeScreen<RequestPipeMenu> {

    public RequestPipeScreen(RequestPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected Component toggleLabel() {
        return Component.translatable("gui.logicraft.request_pipe.drops_to_world");
    }

    @Override
    protected Component secondToggleLabel() {
        return Component.translatable("gui.logicraft.request.partial");
    }

    @Override
    protected Component secondToggleTooltip() {
        return Component.translatable("gui.logicraft.request.partial_tooltip");
    }

    @Override
    protected Component thirdToggleLabel() {
        return Component.translatable("gui.logicraft.request.per_slot");
    }

    @Override
    protected Component thirdToggleTooltip() {
        return Component.translatable("gui.logicraft.request.per_slot_tooltip");
    }

    @Override
    protected Component toggleTooltip() {
        return Component.translatable("gui.logicraft.request_pipe.drops_to_world_tooltip");
    }
}
