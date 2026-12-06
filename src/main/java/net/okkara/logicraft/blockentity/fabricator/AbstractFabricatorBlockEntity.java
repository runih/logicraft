package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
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
 * A craft starts from the screen's Create button, a redstone pulse (see {@link
 * #onNeighborRedstoneChanged}) or a Crafting Pipe, all through {@link #startCraft}. It spends the
 * ingredients and RF right away, plays the build animation, and only then drops the result into
 * the output slot — a plain accumulator a player (or an attached pipe) draws from afterward, the
 * same shape as a furnace's output slot.
 */
public abstract class AbstractFabricatorBlockEntity extends BlockEntity implements MenuProvider, NetworkCraftable {

    public static final int GRID_SIZE = 3;

    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    private final NonNullList<ItemStack> output = NonNullList.withSize(1, ItemStack.EMPTY);
    private final FabricatorItemHandler itemHandler = new FabricatorItemHandler(this);
    @Nullable
    private ResourceLocation selectedRecipeId;
    private boolean poweredPrevious;

    private static final long NO_CRAFT = -1L;
    /** Game time the running craft started at, or {@link #NO_CRAFT}. */
    private long craftStartTick = NO_CRAFT;
    /** Ticks a craft had already been running when this block entity was loaded, until {@link #resolveLoadedCraft} converts it. */
    private int loadedElapsed = -1;
    /** The finished item waiting inside the machine for the animation to end. */
    private ItemStack craftingResult = ItemStack.EMPTY;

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
        startCraft();
    }

    /** How many ticks a craft takes; 0 means the result appears immediately, with no animation. */
    protected int craftDurationTicks() {
        return 0;
    }

    /** Whether a craft is running right now (its ingredients are already spent, its result not yet delivered). */
    public boolean isCrafting() {
        return craftStartTick != NO_CRAFT || loadedElapsed >= 0;
    }

    /** How far through the current craft we are, 0.0 to 1.0, or -1 when idle. Works on both sides. */
    public float craftProgress(float partialTick) {
        resolveLoadedCraft();
        if (craftStartTick == NO_CRAFT || level == null || craftDurationTicks() <= 0) {
            return -1F;
        }
        float elapsed = level.getGameTime() - craftStartTick + partialTick;
        return Math.max(0F, Math.min(1F, elapsed / craftDurationTicks()));
    }

    /** The item shown inside the machine: the result in the making, otherwise whatever the selected recipe builds. */
    public ItemStack displayStack() {
        if (!craftingResult.isEmpty()) {
            return craftingResult;
        }
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        return recipe == null ? ItemStack.EMPTY : recipe.rawResult();
    }

    /** The selected recipe, if any — on the client too, since recipes are synced to every player. */
    @Nullable
    public AbstractFabricatorRecipe selectedRecipe() {
        return resolveSelectedRecipe();
    }

    public ItemStack craftingResult() {
        return craftingResult;
    }

    /**
     * Why a craft can or can't start right now. {@code availableEnergy} is passed in because the
     * server asks the network directly, while the screen only knows the value synced to it.
     */
    public FabricatorCraftStatus craftStatus(@Nullable AbstractFabricatorRecipe recipe, int availableEnergy) {
        if (isCrafting()) {
            return FabricatorCraftStatus.BUSY;
        }
        if (recipe == null || level == null) {
            return FabricatorCraftStatus.NO_RECIPE;
        }
        FabricatorRecipeInput input = new FabricatorRecipeInput(grid);
        if (!recipe.matches(input, level)) {
            return FabricatorCraftStatus.MISSING_INGREDIENTS;
        }
        if (availableEnergy < recipe.rfCost()) {
            return FabricatorCraftStatus.NOT_ENOUGH_ENERGY;
        }
        if (!outputHasRoomFor(recipe.rawResult())) {
            return FabricatorCraftStatus.OUTPUT_BLOCKED;
        }
        return FabricatorCraftStatus.READY;
    }

    /**
     * Spends the ingredients and RF and starts the build. The result is held inside the machine
     * until the animation has played, then moved to the output slot (see {@link #finishCraft}).
     * Does nothing unless {@link #craftStatus} says {@code READY}.
     */
    public boolean startCraft() {
        if (!(level instanceof ServerLevel)) {
            return false;
        }
        AbstractFabricatorRecipe recipe = resolveSelectedRecipe();
        if (recipe == null || craftStatus(recipe, networkBufferedEnergy()) != FabricatorCraftStatus.READY
                || !canAffordCraft(recipe.rfCost())) {
            return false;
        }
        craftingResult = recipe.assemble(new FabricatorRecipeInput(grid), level.registryAccess());
        consumeIngredients(recipe);
        consumeCraftEnergy(recipe.rfCost());
        if (craftDurationTicks() <= 0) {
            finishCraft();
        } else {
            craftStartTick = level.getGameTime();
            level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.5F, 1.4F);
            syncToClients();
        }
        return true;
    }

    /** Called every server tick by the block's ticker; plays the beats of the animation and delivers the result at the end. */
    public void serverTick() {
        resolveLoadedCraft();
        if (craftStartTick == NO_CRAFT || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int elapsed = (int) (level.getGameTime() - craftStartTick);
        if (FabricatorAnimation.isStrokeTick(elapsed)) {
            level.playSound(null, worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.35F, 1.5F);
            serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, 6, 0.2, 0.05, 0.2, 0.15);
        }
        if (elapsed >= craftDurationTicks()) {
            finishCraft();
        }
    }

    private void finishCraft() {
        if (!outputHasRoomFor(craftingResult)) {
            return;
        }
        ItemStack existingOutput = output.get(0);
        if (existingOutput.isEmpty()) {
            output.set(0, craftingResult);
        } else {
            existingOutput.grow(craftingResult.getCount());
        }
        craftingResult = ItemStack.EMPTY;
        craftStartTick = NO_CRAFT;
        loadedElapsed = -1;
        if (level != null) {
            level.playSound(null, worldPosition, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        syncToClients();
    }

    private boolean outputHasRoomFor(ItemStack result) {
        ItemStack existingOutput = output.get(0);
        return existingOutput.isEmpty()
                || (ItemStack.isSameItemSameComponents(existingOutput, result)
                && existingOutput.getCount() + result.getCount() <= existingOutput.getMaxStackSize());
    }

    /** After loading from disk or a network sync we only know how long ago the craft started, so pin it to this world's clock. */
    private void resolveLoadedCraft() {
        if (loadedElapsed >= 0 && level != null) {
            craftStartTick = level.getGameTime() - loadedElapsed;
            loadedElapsed = -1;
        }
    }

    /** Ticker for the owning block: only the server advances a craft; the client just reads {@link #craftProgress}. */
    @Nullable
    public static <T extends BlockEntity> BlockEntityTicker<T> serverTicker(Level level, BlockEntityType<T> actual,
                                                                             BlockEntityType<? extends AbstractFabricatorBlockEntity> expected) {
        if (level.isClientSide || actual != expected) {
            return null;
        }
        return (tickLevel, pos, state, blockEntity) -> ((AbstractFabricatorBlockEntity) blockEntity).serverTick();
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
        if (selectedRecipeId == null || level == null) {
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
        if (!craftingResult.isEmpty()) {
            tag.put("CraftResult", craftingResult.save(registries));
        }
        if (craftStartTick != NO_CRAFT && level != null) {
            tag.putInt("CraftElapsed", (int) (level.getGameTime() - craftStartTick));
        } else if (loadedElapsed >= 0) {
            tag.putInt("CraftElapsed", loadedElapsed);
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
        craftingResult = tag.contains("CraftResult") ? ItemStack.parse(registries, tag.getCompound("CraftResult")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        craftStartTick = NO_CRAFT;
        loadedElapsed = tag.contains("CraftElapsed") ? tag.getInt("CraftElapsed") : -1;
    }
}
