package net.okkara.logicraft.client.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.TerminusPipeMenu;

/** Nine filter slots and an "Everything" switch for the items that may overflow into this pipe. */
public class TerminusPipeScreen extends FilterRowPipeScreen<TerminusPipeMenu> {

    public TerminusPipeScreen(TerminusPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected Component toggleLabel() {
        return Component.translatable("gui.logicraft.terminus_pipe.everything");
    }

    @Override
    protected Component toggleTooltip() {
        return Component.translatable("gui.logicraft.terminus_pipe.everything_tooltip");
    }
}
