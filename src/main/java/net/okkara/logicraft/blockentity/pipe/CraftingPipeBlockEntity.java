package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.CraftingPipeBlock;
import net.okkara.logicraft.block.pipe.PipeTier;
import net.okkara.logicraft.blockentity.NetworkCraftable;
import net.okkara.logicraft.logistics.LogisticsNetwork;
import net.okkara.logicraft.logistics.LogisticsNetworkManager;
import net.okkara.logicraft.menu.CraftingPipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Attaches to an Improved Crafting Grid, a Fabricator, or a vanilla Furnace/Smoker/Blast Furnace
 * (via {@link FurnaceNetworkCraftable}) and drives its {@link NetworkCraftable} side. Which of the
 * two families it drives is the pipe's {@link #furnaceMode()}: in crafting mode the phantom
 * {@link #craftingPattern()} is handed to an attached Improved Crafting Grid every pass (see
 * {@link NetworkCraftable#applyPattern}), in furnace mode the phantom {@link #ingredientFilter}
 * is what gets fed to the furnace's input slot — passively: see {@link PipeTransferLogic#tryCraftOnDemand}. It never
 * pulls an ingredient or triggers a craft on its own; only when something elsewhere in the
 * network currently wants the item {@code target} produces, and the network's real stock can't
 * already cover that want, does it pull what's missing in and let a craft happen — repeating that
 * as many times as it takes to catch up, or until the network runs out of an ingredient. Also the
 * gateway the rest of the network reaches it through — a provider endpoint for whatever it's made (so
 * a Request/Request pipe elsewhere can pull the result out) and a supply endpoint for whatever
 * it's still missing, driven by {@link #deficitFor} rather than a player-set filter. That request
 * side only feeds the demand planning: nothing is ever pushed into it (see {@link #pushDeficitFor}).
 */
public class CraftingPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int TICK_INTERVAL = 10;

    public static final int PATTERN_SIZE = 9;

    private boolean furnaceMode;

    /**
     * The 3x3 recipe, row-major, a crafting-mode pipe hands to an attached Improved Crafting Grid.
     * Phantom markers like {@link #ingredientFilter}: nothing is ever consumed from here. While
     * every slot is empty the attached block keeps whatever pattern it already has.
     */
    private final ItemStackHandler craftingPattern = new ItemStackHandler(PATTERN_SIZE) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    /**
     * What to feed a vanilla Furnace/Smoker/Blast Furnace's input slot while in furnace mode. A
     * plain template, never consumed from here directly: the item just sits in this slot as
     * configuration, the same way a Supply pipe's filter does.
     */
    private final ItemStackHandler ingredientFilter = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    /**
     * What a crafting-mode pipe attached to a plain machine (not one of our own crafters) expects it to
     * produce from {@link #craftingPattern}; the count is how many one craft yields. Phantom like the pattern.
     */
    private final ItemStackHandler craftingTarget = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final PipeTier tier;

    private final FurnaceNetworkCraftable.Orders furnaceOrders = new FurnaceNetworkCraftable.Orders();

    public CraftingPipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CRAFTING_PIPE.get(), pos, state);
        this.tier = ((CraftingPipeBlock) state.getBlock()).tier();
    }

    public PipeTier tier() {
        return tier;
    }

    public ItemStackHandler ingredientFilter() {
        return ingredientFilter;
    }

    public ItemStackHandler craftingPattern() {
        return craftingPattern;
    }

    public ItemStackHandler craftingTarget() {
        return craftingTarget;
    }

    /** True when this pipe drives a furnace-type block instead of a crafting grid. */
    public boolean furnaceMode() {
        return furnaceMode;
    }

    public void setFurnaceMode(boolean furnaceMode) {
        if (this.furnaceMode != furnaceMode) {
            this.furnaceMode = furnaceMode;
            setChanged();
        }
    }

    @Override
    public boolean actsAsProviderEndpoint() {
        return true;
    }

    @Override
    public boolean actsAsSupplyEndpoint() {
        return true;
    }

    /** Never accepts pushed items: ingredients only arrive because this pipe ordered them for a craft something wants. */
    @Override
    public int pushDeficitFor(ItemStack template, LogisticsNetwork network) {
        return 0;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        NetworkCraftable craftable = networkCraftable();
        if (template.isEmpty() || craftable == null) {
            return 0;
        }
        return missingIngredientNet(craftable, template, network);
    }

    @Nullable
    private BlockEntity attachedCraftable() {
        Direction side = inventorySide();
        return level == null || side == null ? null : level.getBlockEntity(worldPosition.relative(side));
    }

    /** A vanilla furnace, or any other smelting machine (Mekanism's Smelting Factory, ...), as fed from {@link #ingredientFilter}. */
    @Nullable
    private NetworkCraftable cookingCraftable(@Nullable BlockEntity target) {
        ItemStack ingredient = ingredientFilter.getStackInSlot(0);
        if (target instanceof AbstractFurnaceBlockEntity furnace) {
            return new FurnaceNetworkCraftable(furnace, ingredient, furnaceOrders);
        }
        Direction side = inventorySide();
        return side == null ? null : MachineNetworkCraftable.of(target, side.getOpposite(), ingredient, furnaceOrders);
    }

    /**
     * {@link #attachedCraftable()} resolved to a {@link NetworkCraftable} for the current mode: in
     * furnace mode only a vanilla Furnace/Smoker/Blast Furnace (adapted on the fly via {@link
     * FurnaceNetworkCraftable}, fed from {@link #ingredientFilter}), in crafting mode any of our
     * own {@link NetworkCraftable} blocks. {@code null} if the attached block doesn't fit the mode.
     */
    @Nullable
    @Override
    public NetworkCraftable networkCraftable() {
        BlockEntity target = attachedCraftable();
        if (furnaceMode) {
            return cookingCraftable(target);
        }
        if (target instanceof NetworkCraftable craftable) {
            return craftable.isIdleAndEmpty() ? null : craftable;
        }
        Direction side = inventorySide();
        if (side == null) {
            return null;
        }
        List<ItemStack> pattern = new ArrayList<>(PATTERN_SIZE);
        for (int i = 0; i < PATTERN_SIZE; i++) {
            pattern.add(craftingPattern.getStackInSlot(i));
        }
        return MachineNetworkCraftable.ofRecipe(target, side.getOpposite(), pattern, List.of(), craftingTarget.getStackInSlot(0), furnaceOrders);
    }

    /**
     * Overridden so a vanilla furnace's input and result slots are both reachable here regardless
     * of which single face this pipe happens to be attached on — the generic base implementation
     * would otherwise apply the furnace's own vanilla side restrictions ({@code getSlotsForFace}:
     * input only from the top, result only from the bottom), which would make either feeding it or
     * reading its output impossible depending on orientation. See {@link FurnaceNetworkCraftable}.
     * Attached to one of our own blocks, this is unchanged from the generic capability lookup,
     * since those already combine input and output into one capability themselves.
     */
    @Nullable
    @Override
    public IItemHandler currentInventory() {
        if (furnaceMode) {
            NetworkCraftable cooking = cookingCraftable(attachedCraftable());
            if (cooking != null) {
                return cooking.ingredientInputHandler();
            }
        } else if (networkCraftable() instanceof MachineNetworkCraftable machine) {
            // A machine takes each ingredient through its own face, which the single attached face can't do.
            return machine.ingredientInputHandler();
        }
        return super.currentInventory();
    }

    @Nullable
    @Override
    public IItemHandler deliveryInventory() {
        NetworkCraftable craftable = networkCraftable();
        IItemHandler inventory = currentInventory();
        return craftable != null && craftable.usesPipeBuffer() ? withCraftBuffer(inventory, false) : inventory;
    }

    public void tick() {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        tickInfoSnapshot(serverLevel);
        // Attachment changes arrive through neighbour updates, so this housekeeping only needs to
        // run a couple of times a second; pipes are staggered by position to spread the work out.
        if ((level.getGameTime() + worldPosition.hashCode()) % TICK_INTERVAL != 0) {
            return;
        }
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(CraftingPipeBlock.POWERED, connectionStatus() == 2);

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        NetworkCraftable craftable = networkCraftable();
        if (craftable != null && !furnaceMode) {
            applyCraftingPattern(craftable);
        }
        PipeTransferLogic.tryCraftOnDemand(worldPosition, craftable, network);
    }

    private void applyCraftingPattern(NetworkCraftable craftable) {
        List<ItemStack> grid = new ArrayList<>(PATTERN_SIZE);
        boolean any = false;
        for (int i = 0; i < PATTERN_SIZE; i++) {
            ItemStack stack = craftingPattern.getStackInSlot(i);
            any |= !stack.isEmpty();
            grid.add(stack);
        }
        if (any) {
            craftable.applyPattern(grid);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("IngredientFilter", ingredientFilter.serializeNBT(registries));
        tag.put("CraftingPattern", craftingPattern.serializeNBT(registries));
        tag.put("CraftingTarget", craftingTarget.serializeNBT(registries));
        tag.putBoolean("FurnaceMode", furnaceMode);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("IngredientFilter")) {
            ingredientFilter.deserializeNBT(registries, tag.getCompound("IngredientFilter"));
        }
        if (tag.contains("CraftingPattern")) {
            ItemStackHandler saved = new ItemStackHandler(PATTERN_SIZE);
            saved.deserializeNBT(registries, tag.getCompound("CraftingPattern"));
            for (int i = 0; i < PATTERN_SIZE && i < saved.getSlots(); i++) {
                craftingPattern.setStackInSlot(i, saved.getStackInSlot(i));
            }
        }
        if (tag.contains("CraftingTarget")) {
            craftingTarget.deserializeNBT(registries, tag.getCompound("CraftingTarget"));
        }
        // Saves from before the mode existed: a configured furnace ingredient meant "drives a furnace".
        furnaceMode = tag.contains("FurnaceMode") ? tag.getBoolean("FurnaceMode") : !ingredientFilter.getStackInSlot(0).isEmpty();
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CraftingPipeMenu(containerId, playerInventory, this);
    }
}
