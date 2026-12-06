package net.okkara.logicraft.menu;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.okkara.logicraft.blockentity.pipe.TerminusPipeBlockEntity;
import net.okkara.logicraft.registry.ModMenus;

/** Same nine filter slots and toggle as {@link BasicPipeMenu}, under the Terminus pipe's own menu type. */
public class TerminusPipeMenu extends BasicPipeMenu {

    public TerminusPipeMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, (TerminusPipeBlockEntity) resolvePipe(playerInventory, extraData.readBlockPos()));
    }

    public TerminusPipeMenu(int containerId, Inventory playerInventory, TerminusPipeBlockEntity pipe) {
        super(ModMenus.TERMINUS_PIPE.get(), containerId, playerInventory, pipe);
    }
}
