package net.okkara.logicraft.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.client.screen.RenameCardScreen;

/** Client-only entry points that common code reaches only behind a client-side check. */
public final class ClientHooks {

    public static void openRenameCard(int target, ItemStack card) {
        Minecraft.getInstance().setScreen(new RenameCardScreen(target, card));
    }

    private ClientHooks() {
    }
}
