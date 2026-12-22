package net.okkara.logicraft.client.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.item.PairedSignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.network.ConfigureSignalKeyPacket;
import net.okkara.logicraft.network.RenameCardPacket;

/** Names a Paired Signal Key in a hand and sets the redstone strength it sends from a Logistics Tablet. */
public class SignalKeyScreen extends Screen {

    private final int target;
    private final ItemStack key;
    private EditBox box;
    private int level;

    public SignalKeyScreen(int target, ItemStack key) {
        super(Component.translatable("gui.logicraft.signal_key.title"));
        this.target = target;
        this.key = key;
        this.level = PairedSignalKeyItem.level(key);
    }

    @Override
    protected void init() {
        int x = width / 2 - 80;
        int y = height / 2 - 30;
        box = new EditBox(font, x, y, 160, 20, Component.translatable("gui.logicraft.link.rename"));
        box.setMaxLength(RenameCardPacket.MAX_LENGTH);
        box.setValue(key.has(DataComponents.CUSTOM_NAME) ? key.getHoverName().getString() : "");
        addRenderableWidget(box);
        setInitialFocus(box);
        addRenderableWidget(Button.builder(Component.literal("-"), btn -> level = Math.max(1, level - 1)).bounds(x, y + 38, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), btn -> level = Math.min(PairedSignalKeyItem.MAX_LEVEL, level + 1)).bounds(x + 140, y + 38, 20, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> done()).bounds(x, y + 66, 160, 20).build());
    }

    private void done() {
        PacketDistributor.sendToServer(new ConfigureSignalKeyPacket(target, box.getValue(), level));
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
        int x = width / 2 - 80;
        int y = height / 2 - 30;
        graphics.drawCenteredString(font, title, width / 2, y - 24, 0xFFFFFF);
        java.util.UUID channel = SignalLink.get(key);
        if (channel != null) {
            graphics.drawCenteredString(font, Component.translatable("item.logicraft.signal_key.channel", SignalLink.shortId(channel)), width / 2, y - 12, 0xA0A0A0);
        }
        graphics.drawString(font, Component.translatable("gui.logicraft.signal_key.strength"), x, y + 24, 0xA0A0A0);
        graphics.drawCenteredString(font, Component.literal(Integer.toString(level)), width / 2, y + 44, 0xFFFFFF);
    }
}
