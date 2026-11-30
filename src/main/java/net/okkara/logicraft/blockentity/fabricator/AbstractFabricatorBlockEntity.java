package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.recipe.AbstractFabricatorRecipe;
import net.okkara.logicraft.recipe.FabricatorIngredient;
import net.okkara.logicraft.recipe.FabricatorRecipeInput;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared base for {@link PipeFabricatorBlockEntity} and {@link ModuleFabricatorBlockEntity}: a
 * fixed 3-slot grid (laid out horizontally or vertically — purely a {@code Menu}/{@code Screen}
 * layout detail, not a data concern here) plus whichever recipe the player picked from this
 * block's own build-list, persisted across closing the screen so reopening keeps the selection.
 * Neither Fabricator holds RF itself — like every other network-attached block in this mod, it
 * draws power through whichever pipe happens to be touching it, which only works once that pipe is
 * itself part of a network reaching a Power Controller (see {@link PipeBlock#supportsControllerAttachment}).
 * Crafting itself fires off a redstone pulse (see {@link #onNeighborRedstoneChanged}) rather than a
 * GUI click — the output slot is a plain accumulator a player (or an attached pipe) draws from
 * afterward, the same shape as a furnace's output slot.
 */
public abstract class AbstractFabricatorBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable {

    public static final int GRID_SIZE = 3;

    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final NonNullList<ItemStack> output = NonNullList.withSize(1, ItemStack.EMPTY);
    private final FabricatorItemHandler itemHandler = new FabricatorItemHandler(this);
    @Nullable
    private ResourceLocation selectedRecipeId;
    private boolean poweredPrevious;

    protected AbstractFabricatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public NonNullList<ItemStack> grid() {
        return grid;
    }

    /** Where a finished craft lands — a plain accumulator slot, not tied to any particular craft. */
    public NonNullList<ItemStack> output() {
        return output;
    }

    /** The capability view registered in {@code ModCapabilities} — also used directly by a Crafting Pipe/Module, bypassing the capability lookup. */
    public IItemHandler itemHandler() {
        return itemHandler;
    }

    @Override
    public IItemHandler ingredientInputHandler() {
        return itemHandler;
    }

    /**
     * Each still-unmet {@link FabricatorIngredient} of the selected recipe, reported as its result
     * item and declared count — the same greedy per-slot matching the screen's ghost icons use, just
     * aggregated into item totals for a Crafting Pipe/Module to pull toward instead of rendered.
     */
    @Override
    public Map<Item, Integer> pendingIngredientNeed() {
        Map<Item, Integer> need = new LinkedHashMap<>();
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        if (recipe == null) {
            return need;
        }
        boolean[] used = new boolean[grid.size()];
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            boolean satisfied = false;
            for (int i = 0; i < grid.size(); i++) {
                if (used[i]) {
                    continue;
                }
                ItemStack stack = grid.get(i);
                if (!stack.isEmpty() && requirement.matches(stack)) {
                    used[i] = true;
                    satisfied = true;
                    break;
                }
            }
            if (!satisfied) {
                ItemStack[] options = requirement.ingredient().getItems();
                if (options.length > 0) {
                    need.merge(options[0].getItem(), requirement.count(), Integer::max);
                }
            }
        }
        return need;
    }

    @Nullable
    public ResourceLocation selectedRecipeId() {
        return selectedRecipeId;
    }

    public void setSelectedRecipeId(@Nullable ResourceLocation id) {
        this.selectedRecipeId = id;
        syncToClients();
    }

    /**
     * Called from the Block's {@code neighborChanged} on every redstone update; fires {@link
     * #tryAutoCraft} once on the rising edge only (power going from off to on), same trigger shape
     * as a vanilla dispenser, so holding the signal high doesn't repeat-fire every tick.
     */
    public void onNeighborRedstoneChanged() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        boolean powered = level.hasNeighborSignal(worldPosition);
        if (powered && !poweredPrevious) {
            tryAutoCraft();
        }
        poweredPrevious = powered;
    }

    /**
     * Crafts once if everything lines up: a recipe is selected, the grid currently matches it, the
     * network can afford its {@code rf_cost}, and the output slot has room for the result. Silently
     * does nothing otherwise — the screen's buffer gauge and ghost icons are what tell the player
     * why, there's no separate failure feedback here.
     */
    @Override
    public void autoCraftTick() {
        tryAutoCraft();
    }

    public void tryAutoCraft() {
        if (!(level instanceof ServerLevel)) {
            return;
        }
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        if (recipe == null) {
            return;
        }
        FabricatorRecipeInput input = new FabricatorRecipeInput(grid);
        if (!recipe.matches(input, level) || !canAffordCraft(recipe.rfCost())) {
            return;
        }
        ItemStack result = recipe.assemble(input, level.registryAccess());
        ItemStack existingOutput = output.get(0);
        if (!existingOutput.isEmpty()
                && (!ItemStack.isSameItemSameComponents(existingOutput, result)
                || existingOutput.getCount() + result.getCount() > existingOutput.getMaxStackSize())) {
            return;
        }
        consumeIngredients(recipe);
        consumeCraftEnergy(recipe.rfCost());
        if (existingOutput.isEmpty()) {
            output.set(0, result);
        } else {
            existingOutput.grow(result.getCount());
        }
        syncToClients();
    }

    private void consumeIngredients(AbstractFabricatorRecipe recipe) {
        boolean[] used = new boolean[grid.size()];
        for (FabricatorIngredient requirement : recipe.fabricatorIngredients()) {
            for (int i = 0; i < grid.size(); i++) {
                if (used[i]) {
                    continue;
                }
                ItemStack stack = grid.get(i);
                if (!stack.isEmpty() && requirement.matches(stack)) {
                    used[i] = true;
                    stack.shrink(requirement.count());
                    if (stack.isEmpty()) {
                        grid.set(i, ItemStack.EMPTY);
                    }
                    break;
                }
            }
        }
    }

    @Nullable
    private AbstractFabricatorRecipe resolveSelectedRecipe() {
        if (selectedRecipeId == null || !(level instanceof ServerLevel)) {
            return null;
        }
        return level.getRecipeManager().byKey(selectedRecipeId)
                .map(RecipeHolder::value)
                .filter(AbstractFabricatorRecipe.class::isInstance)
                .map(AbstractFabricatorRecipe.class::cast)
                .orElse(null);
    }

    /** Pushes the grid/selection to every client tracking this block, not just a viewer with the screen open. */
    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /**
     * The network reachable through whichever adjacent pipe this Fabricator happens to be touching
     * — same proximity rule the Power Controller itself and the Improved Crafting Grid's Withdraw
     * pipe already use, rather than a magic "anywhere in the network" shortcut. {@code null} if no
     * pipe is attached, or the attached pipe isn't (yet) part of any network.
     */
    @Nullable
    private LogisticsNetwork attachedNetwork() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        for (Direction dir : Direction.values()) {
            BlockPos neighborPos = worldPosition.relative(dir);
            if (level.getBlockState(neighborPos).getBlock() instanceof PipeBlock) {
                LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(neighborPos);
                if (network != null) {
                    return network;
                }
            }
        }
        return null;
    }

    /** Whether the network has enough buffered RF right now to afford a craft costing {@code rfCost} — a peek, not a spend. */
    public boolean canAffordCraft(int rfCost) {
        LogisticsNetwork network = attachedNetwork();
        return network != null && network.totalBufferedEnergy() >= rfCost;
    }

    /** Actually spends the RF; only call once a craft is really happening. */
    public boolean consumeCraftEnergy(int rfCost) {
        LogisticsNetwork network = attachedNetwork();
        return network != null && network.tryConsumeEnergy(rfCost);
    }

    /** For the screen's buffer gauge — how much RF the attached network has on hand right now, or 0 if unreachable. */
    public int networkBufferedEnergy() {
        LogisticsNetwork network = attachedNetwork();
        return network == null ? 0 : network.totalBufferedEnergy();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, grid, registries);
        CompoundTag outputTag = new CompoundTag();
        ContainerHelper.saveAllItems(outputTag, output, registries);
        tag.put("Output", outputTag);
        if (selectedRecipeId != null) {
            tag.putString("SelectedRecipe", selectedRecipeId.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, grid, registries);
        if (tag.contains("Output")) {
            ContainerHelper.loadAllItems(tag.getCompound("Output"), output, registries);
        }
        selectedRecipeId = tag.contains("SelectedRecipe") ? ResourceLocation.tryParse(tag.getString("SelectedRecipe")) : null;
    }
}
