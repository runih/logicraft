package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.logistics.TransitInfo;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * What a Crafting pipe/module's crafter is holding on to — the data behind the "Contents" tab —
 * and the "send everything back" reset for when a build has gone wrong. Everything staged or
 * finished goes back into the network the way an Extractor's items do (so only where something
 * will take it), items still travelling to the crafter turn round, and every standing order that
 * steers it is dropped. A request that is still outstanding elsewhere simply starts a fresh build.
 */
public final class CraftingContents {

    public enum Where {
        GRID, BUFFER, TRANSIT, OUTPUT
    }

    /** {@code stack}'s count is how many; entries of the same item and place are already merged. */
    public record Entry(ItemStack stack, Where where) {

        public static final StreamCodec<RegistryFriendlyByteBuf, Entry> STREAM_CODEC = StreamCodec.composite(
                ItemStack.OPTIONAL_STREAM_CODEC, entry -> entry.stack().copyWithCount(1),
                ByteBufCodecs.VAR_INT, entry -> entry.stack().getCount(),
                ByteBufCodecs.idMapper(i -> Where.values()[i], Where::ordinal), Entry::where,
                (stack, count, where) -> new Entry(stack.copyWithCount(count), where));
    }

    private static final int MOVE_LIMIT = 4096;

    public static List<Entry> snapshot(PipeBlockEntity pipe) {
        List<Entry> entries = new ArrayList<>();
        NetworkCraftable craftable = pipe.networkCraftable();
        if (craftable == null) {
            return entries;
        }
        addAll(entries, craftable.resettableIngredients(), Where.GRID);
        if (craftable.usesPipeBuffer()) {
            addAll(entries, pipe.craftBuffer(), Where.BUFFER);
        }
        LogisticsNetwork network = network(pipe);
        if (network != null) {
            for (TransitInfo transit : network.activeTransits()) {
                if (!transit.returning() && transit.destination().equals(pipe.getBlockPos())) {
                    add(entries, transit.item(), Where.TRANSIT);
                }
            }
        }
        addAll(entries, craftable.outputInventory(), Where.OUTPUT);
        return entries;
    }

    /** @return how many items went back into the network; whatever nothing will take yet stays where it is. */
    public static int sendAllToNetwork(PipeBlockEntity pipe) {
        NetworkCraftable craftable = pipe.networkCraftable();
        LogisticsNetwork network = network(pipe);
        if (craftable == null || network == null) {
            return 0;
        }
        BlockPos pos = pipe.getBlockPos();
        pipe.clearIngredientOrders();
        craftable.clearPlannedOutputs();
        // Orders this pipe placed with the crafters upstream of it.
        for (BlockPos other : network.pipePositions()) {
            if (network.blockEntityAt(other) instanceof PipeBlockEntity otherPipe) {
                for (NetworkCraftable crafter : otherPipe.networkCraftables()) {
                    crafter.setPlannedOutput(pos, 0, 0);
                }
            }
        }
        network.recallTransitsTo(pos);

        int moved = 0;
        for (int pass = 0; pass < 8; pass++) {
            int sent = PipeTransferLogic.pushUpTo(craftable.resettableIngredients(), pos, network, MOVE_LIMIT);
            if (craftable.usesPipeBuffer()) {
                sent += PipeTransferLogic.pushUpTo(pipe.craftBuffer(), pos, network, MOVE_LIMIT);
            }
            sent += PipeTransferLogic.pushUpTo(craftable.outputInventory(), pos, network, MOVE_LIMIT);
            if (sent <= 0) {
                break;
            }
            moved += sent;
        }
        return moved;
    }

    @Nullable
    private static LogisticsNetwork network(PipeBlockEntity pipe) {
        return pipe.getLevel() instanceof ServerLevel level ? LogisticsNetworkManager.get(level).networkAt(pipe.getBlockPos()) : null;
    }

    private static void addAll(List<Entry> entries, @Nullable IItemHandler handler, Where where) {
        if (handler == null) {
            return;
        }
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            add(entries, handler.getStackInSlot(slot), where);
        }
    }

    private static void add(List<Entry> entries, ItemStack stack, Where where) {
        if (stack.isEmpty()) {
            return;
        }
        for (int i = 0; i < entries.size(); i++) {
            Entry existing = entries.get(i);
            if (existing.where() == where && ItemStack.isSameItemSameComponents(existing.stack(), stack)) {
                entries.set(i, new Entry(existing.stack().copyWithCount(existing.stack().getCount() + stack.getCount()), where));
                return;
            }
        }
        entries.add(new Entry(stack.copy(), where));
    }
}
