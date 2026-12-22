package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.network.RenameCardPacket;

/** Names the Remote Key Card in a hand. */
public class RenameCardScreen extends Screen {

    private final int target;
    private final ItemStack card;
    private EditBox box;

    public RenameCardScreen(int target, ItemStack card) {
        super(Component.translatable("gui.logicraft.link.rename"));
        this.target = target;
        this.card = card;
    }

    @Override
    protected void init() {
        box = new EditBox(font, width / 2 - 80, height / 2 - 20, 160, 20, title);
        box.setMaxLength(RenameCardPacket.MAX_LENGTH);
        box.setValue(card.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME) ? card.getHoverName().getString() : "");
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> done()).bounds(width / 2 - 80, height / 2 + 8, 160, 20).build());
    }

    private void done() {
        PacketDistributor.sendToServer(new RenameCardPacket(target, box.getValue()));
        onClose();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 257 || keyCode == 335) {
            done();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, height / 2 - 36, 0xFFFFFF);
    }
}
