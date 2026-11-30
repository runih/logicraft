package net.okkara.logicraft.logistics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * One row of a pipe's routing table, as shown in its GUI: another "smart" pipe (anything but a
 * plain Connection pipe) reachable from it, how many hops away, and which of its own links to send
 * an item down first to get there — see {@link LogisticsNetwork#routingTableFrom}.
 */
public record RouteEntry(BlockPos pos, String blockDescriptionId, int distance, Direction nextHop) {
}
