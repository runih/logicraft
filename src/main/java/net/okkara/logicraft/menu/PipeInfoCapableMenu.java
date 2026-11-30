package net.okkara.logicraft.menu;

import net.minecraft.core.BlockPos;
import net.okkara.logicraft.logistics.RouteEntry;

import java.util.List;

/**
 * Implemented by any menu that shows a pipe's routing table, priority, and pass-through counter —
 * either as its whole content ({@link PipeInfoMenu}, for pipe types with no other functional GUI)
 * or alongside other functional slots ({@code RequestPipeMenu}, {@code WithdrawPipeMenu}). Letting
 * {@code PipeInfoPacket}/{@code AdjustPriorityPacket} and the pipe's own periodic snapshot target
 * this interface, same as {@link WithdrawCapableMenu} already does for the network browse panel,
 * is what makes that reuse possible without any of them needing to know about every concrete menu.
 */
public interface PipeInfoCapableMenu {

    /** The pipe this menu's info panel is showing. */
    BlockPos pipePos();

    /** Called client-side when a fresh {priority, pass-through count, routing table} snapshot arrives. */
    void setPipeInfo(int priority, int itemsRouted, List<RouteEntry> routingTable);

    int priority();

    int itemsRouted();

    List<RouteEntry> routingTable();
}
