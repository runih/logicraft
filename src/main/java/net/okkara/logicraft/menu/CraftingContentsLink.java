package net.okkara.logicraft.menu;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.okkara.logicraft.blockentity.pipe.CraftingContents;
import net.okkara.logicraft.blockentity.pipe.PipeBlockEntity;
import net.okkara.logicraft.network.CraftingContentsPacket;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Everything a menu needs for the Contents tab, shared by the Crafting pipe and the Crafting
 * module. {@link #showing} is mirrored on both sides through the menu buttons; while the server's
 * copy is on, {@link #tick} keeps the client's list fresh.
 */
public final class CraftingContentsLink {

    public static final int BUTTON_SHOW = 90;
    public static final int BUTTON_HIDE = 91;
    public static final int BUTTON_SEND_ALL = 92;

    private static final int REFRESH_INTERVAL_TICKS = 10;

    private final Supplier<PipeBlockEntity> pipe;
    private boolean showing;
    private int cooldown;
    private List<CraftingContents.Entry> contents = List.of();

    /** {@code pipe} resolves the pipe the crafter hangs off, or null when there is none (yet). */
    public CraftingContentsLink(Supplier<PipeBlockEntity> pipe) {
        this.pipe = pipe;
    }

    public boolean showing() {
        return showing;
    }

    /** Client side: the tab was switched; the matching button goes to the server separately. */
    public void setShowing(boolean showing) {
        this.showing = showing;
    }

    public List<CraftingContents.Entry> contents() {
        return contents;
    }

    public void setContents(List<CraftingContents.Entry> contents) {
        this.contents = contents;
    }

    /** Server side. */
    public boolean handleButton(Player player, int id) {
        if (id != BUTTON_SHOW && id != BUTTON_HIDE && id != BUTTON_SEND_ALL) {
            return false;
        }
        if (id == BUTTON_HIDE) {
            showing = false;
            return true;
        }
        showing = true;
        PipeBlockEntity target = pipe.get();
        if (id == BUTTON_SEND_ALL && target != null) {
            int moved = CraftingContents.sendAllToNetwork(target);
            player.displayClientMessage(Component.translatable(moved > 0
                    ? "gui.logicraft.crafting_contents.sent" : "gui.logicraft.crafting_contents.nothing_sent", moved), true);
        }
        cooldown = 0;
        tick(player);
        return true;
    }

    /** Server side, every tick the menu is open. */
    public void tick(Player player) {
        if (!showing || !(player instanceof ServerPlayer serverPlayer) || --cooldown > 0) {
            return;
        }
        cooldown = REFRESH_INTERVAL_TICKS;
        @Nullable PipeBlockEntity target = pipe.get();
        PacketDistributor.sendToPlayer(serverPlayer, new CraftingContentsPacket(target == null ? List.of() : CraftingContents.snapshot(target)));
    }
}
