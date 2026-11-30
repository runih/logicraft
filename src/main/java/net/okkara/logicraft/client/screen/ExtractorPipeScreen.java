package net.okkara.logicraft.client.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.menu.ExtractorPipeMenu;

/** Nine filter slots and a "Blacklist" switch (off: only the listed items are extracted; on: everything but them). */
public class ExtractorPipeScreen extends FilterRowPipeScreen<ExtractorPipeMenu> {

    public ExtractorPipeScreen(ExtractorPipeMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
    }

    @Override
    protected Component toggleLabel() {
        return Component.translatable("gui.logicraft.extractor_pipe.blacklist");
    }

    @Override
    protected Component toggleTooltip() {
        return Component.translatable("gui.logicraft.extractor_pipe.blacklist_tooltip");
    }
}
