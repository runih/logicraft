package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.logistics.LogisticsNetwork;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Works out the whole build order behind a request in one pass: walks down from what's wanted
 * through every crafter in the network that makes one of its ingredients, netting off what the
 * network already has on hand, what's sitting in each crafter's own buffer and what's already on
 * its way there. The result says how much each crafter in the chain has to make and which raw
 * items the network doesn't have enough of — so every step can be ordered at once instead of
 * each one only noticing its need after the step above it has run dry.
 */
public final class CraftingPlanner {

    /** How long a published plan keeps steering the crafters in it; callers re-plan more often than this. */
    public static final int PLAN_TTL_TICKS = 30;

    /** {@code units} is how many more of the crafter's result it has to make for the plan. */
    public record Entry(BlockPos pos, NetworkCraftable craftable, int units) {
    }

    /** Keyed by the crafter itself rather than its position: one Fabricator offers a crafter per recipe. */
    public record Plan(Map<NetworkCraftable, Entry> entries, Map<Item, Integer> missing) {

        /** Hands every crafter in the plan its share, tagged with {@code source} so overlapping plans from different requests add up. */
        public void apply(BlockPos source, long gameTime) {
            for (Entry entry : entries.values()) {
                entry.craftable().setPlannedOutput(source, entry.units(), gameTime + PLAN_TTL_TICKS);
            }
        }

        public boolean hasUpstream(BlockPos root) {
            return entries.values().stream().anyMatch(entry -> !entry.pos().equals(root));
        }
    }

    private record Producer(BlockPos pos, NetworkCraftable craftable, int resultCount, Map<Item, Integer> recipe, Map<Item, Integer> stagedLeft) {
    }

    private final LogisticsNetwork network;
    private final Map<Item, List<Producer>> producers = new HashMap<>();
    private final Map<Item, Integer> stockLeft = new HashMap<>();
    private final Map<NetworkCraftable, Entry> entries = new LinkedHashMap<>();
    private final Map<Item, Integer> missing = new LinkedHashMap<>();

    private CraftingPlanner(LogisticsNetwork network) {
        this.network = network;
        for (BlockPos pos : network.pipePositions()) {
            if (!(network.blockEntityAt(pos) instanceof PipeBlockEntity pipe)) {
                continue;
            }
            for (NetworkCraftable craftable : pipe.networkCraftables()) {
                if (!craftable.suppliesNetwork()) {
                    continue;
                }
                ItemStack result = craftable.displayedResult();
                Map<Item, Integer> recipe = craftable.recipeIngredients();
                if (result.isEmpty() || recipe.isEmpty()) {
                    continue;
                }
                producers.computeIfAbsent(result.getItem(), item -> new ArrayList<>())
                        .add(new Producer(pos, craftable, Math.max(1, result.getCount()), recipe, stagedAt(network, pos, craftable)));
            }
        }
    }

    /** What's wanted is {@code units} of {@code product}, on top of nothing — typically an outstanding Request/Request demand. */
    public static Plan plan(LogisticsNetwork network, Item product, int units) {
        CraftingPlanner planner = new CraftingPlanner(network);
        planner.need(product, units, new HashSet<>());
        return planner.result();
    }

    /**
     * Plans {@code crafts} craft(s) of {@code root} itself, which isn't a producer the network
     * can draw on (e.g. an Autocrafter in Collect mode): the root is recorded as making them, and
     * everything it needs is traced down from there.
     */
    public static Plan planCrafts(LogisticsNetwork network, BlockPos rootPos, NetworkCraftable root, int crafts) {
        CraftingPlanner planner = new CraftingPlanner(network);
        ItemStack result = root.displayedResult();
        planner.entries.put(root, new Entry(rootPos, root, crafts * Math.max(1, result.getCount())));
        Map<Item, Integer> staged = stagedAt(network, rootPos, root);
        Set<Item> path = new HashSet<>();
        if (!result.isEmpty()) {
            path.add(result.getItem());
        }
        planner.needIngredients(root.recipeIngredients(), staged, crafts, path);
        return planner.result();
    }

    private Plan result() {
        return new Plan(entries, missing);
    }

    private static Map<Item, Integer> stagedAt(LogisticsNetwork network, BlockPos pos, NetworkCraftable craftable) {
        Map<Item, Integer> staged = new HashMap<>(craftable.stagedIngredients());
        if (craftable.usesPipeBuffer() && network.blockEntityAt(pos) instanceof PipeBlockEntity pipe) {
            for (int slot = 0; slot < pipe.craftBuffer().getSlots(); slot++) {
                ItemStack stack = pipe.craftBuffer().getStackInSlot(slot);
                if (!stack.isEmpty()) {
                    staged.merge(stack.getItem(), stack.getCount(), Integer::sum);
                }
            }
        }
        for (Item item : craftable.recipeIngredients().keySet()) {
            staged.merge(item, network.countInFlightTo(pos, new ItemStack(item)), Integer::sum);
        }
        return staged;
    }

    private void needIngredients(Map<Item, Integer> recipe, Map<Item, Integer> stagedLeft, int crafts, Set<Item> path) {
        for (Map.Entry<Item, Integer> ingredient : recipe.entrySet()) {
            int total = crafts * ingredient.getValue();
            int staged = stagedLeft.getOrDefault(ingredient.getKey(), 0);
            int used = Math.min(staged, total);
            stagedLeft.put(ingredient.getKey(), staged - used);
            need(ingredient.getKey(), total - used, path);
        }
    }

    private void need(Item item, int amount, Set<Item> path) {
        if (amount <= 0) {
            return;
        }
        int left = stockLeft.computeIfAbsent(item, i -> PipeTransferLogic.countNetworkStock(new ItemStack(i), network));
        int used = Math.min(left, amount);
        stockLeft.put(item, left - used);
        amount -= used;
        if (amount <= 0) {
            return;
        }
        Producer producer = pickProducer(item, path);
        if (producer == null) {
            missing.merge(item, amount, Integer::sum);
            return;
        }
        // Entries hold only what's still missing, which the crafter counts down as it builds, so
        // stock being taken out meanwhile never makes it build more than that.
        int shortfall = amount;
        entries.compute(producer.craftable(), (crafter, old) -> old == null
                ? new Entry(producer.pos(), crafter, shortfall)
                : new Entry(old.pos(), crafter, old.units() + shortfall));
        // A unit already being made has spent its ingredients, so it must not be planned (and its inputs bought) a second time.
        int toStart = Math.max(0, amount - producer.craftable().unitsInProgress());
        int crafts = (toStart + producer.resultCount() - 1) / producer.resultCount();
        path.add(item);
        needIngredients(producer.recipe(), producer.stagedLeft(), crafts, path);
        path.remove(item);
    }

    /** First crafter making {@code item} whose own recipe doesn't loop back through something already being built (a block-to-ingots crafter alongside an ingots-to-block one). */
    private Producer pickProducer(Item item, Set<Item> path) {
        for (Producer producer : producers.getOrDefault(item, List.of())) {
            if (producer.recipe().keySet().stream().noneMatch(path::contains)) {
                return producer;
            }
        }
        return null;
    }
}
