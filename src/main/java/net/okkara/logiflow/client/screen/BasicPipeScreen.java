package net.okkara.logiflow.client.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logiflow.menu.BasicPipeMenu;

/** Nine filter slots and a "Default" switch (accept everything no Request or other Basic pipe claims). */
public class BasicPipeScreen extends FilterRowPipeScreen<BasicPipeMenu> {

    public BasicPipeScreen(BasicPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected Component toggleLabel() {
        return Component.translatable("gui.logiflow.basic_pipe.default");
    }

    @Override
    protected Component toggleTooltip() {
        return Component.translatable("gui.logiflow.basic_pipe.accept_everything_tooltip");
    }
}
