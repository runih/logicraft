package net.okkara.logicraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.Component;
import net.okkara.logicraft.item.WelcomeBookletItem;

import java.util.ArrayList;
import java.util.List;

/** Client-only: opens the booklet in the vanilla book reader. */
public final class WelcomeBooklet {

    private WelcomeBooklet() {
    }

    public static void open() {
        List<Component> pages = new ArrayList<>();
        for (int i = 1; i <= WelcomeBookletItem.PAGE_COUNT; i++) {
            pages.add(Component.translatable("book.logicraft.welcome.page" + i));
        }
        Minecraft.getInstance().setScreen(new BookViewScreen(new BookViewScreen.BookAccess(pages)));
    }
}
