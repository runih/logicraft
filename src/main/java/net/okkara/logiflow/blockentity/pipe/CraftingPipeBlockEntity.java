package net.okkara.logiflow.blockentity.pipe;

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
import net.okkara.logiflow.block.pipe.CraftingPipeBlock;
import net.okkara.logiflow.block.pipe.PipeTier;
import net.okkara.logiflow.blockentity.NetworkCraftable;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;
import net.okkara.logiflow.menu.CraftingPipeMenu;
import net.okkara.logiflow.registry.ModBlockEntities;

import javax.annotation.Nullable;

/**
 * Attaches to an Improved Crafting Grid, a Fabricator, or a vanilla Furnace/Smoker/Blast Furnace
 * (via {@link FurnaceNetworkCraftable} — see {@link #ingredientFilter}) and drives its {@link
 * NetworkCraftable} side — passively: see {@link PipeTransferLogic#tryCraftOnDemand}. It never
 * pulls an ingredient or triggers a craft on its own; only when something elsewhere in the
 * network currently wants the item {@code target} produces, and the network's real stock can't
 * already cover that want, does it pull what's missing in and let a craft happen — repeating that
 * as many times as it takes to catch up, or until the network runs out of an ingredient. Also the
 * gateway the rest of the network reaches it through — a supply endpoint for whatever it's made (so
 * a Request/Withdraw pipe elsewhere can pull the result out) and a request endpoint for whatever
 * it's still missing (so an Extractor pipe elsewhere can push ingredients toward it), both driven
 * by {@link #deficitFor} rather than a player-set filter.
 */
public class CraftingPipeBlockEntity extends RoutingPipeBlockEntity implements MenuProvider {

    private static final int TICK_INTERVAL = 10;

    private int tickCooldown;

    /**
     * What to feed a vanilla Furnace/Smoker/Blast Furnace's input slot — meaningless, and ignored,
     * when the attached block is one of our own {@link NetworkCraftable}s instead, since those
     * already track their own pattern. A plain template, never consumed from here directly: the
     * item just sits in this slot as configuration, the same way a Request pipe's filter does.
     */
    private final ItemStackHandler ingredientFilter = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final PipeTier tier;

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

    @Override
    public boolean actsAsSupplyEndpoint() {
        return true;
    }

    @Override
    public boolean actsAsRequestEndpoint() {
        return true;
    }

    @Override
    public int deficitFor(ItemStack template, LogisticsNetwork network) {
        NetworkCraftable craftable = networkCraftable();
        if (template.isEmpty() || craftable == null) {
            return 0;
        }
        return craftable.pendingIngredientNeed().getOrDefault(template.getItem(), 0);
    }

    @Nullable
    private BlockEntity attachedCraftable() {
        Direction side = inventorySide();
        return level == null || side == null ? null : level.getBlockEntity(worldPosition.relative(side));
    }

    /**
     * {@link #attachedCraftable()} resolved to a {@link NetworkCraftable} — directly, if it's
     * already one of our own blocks, or adapted on the fly via {@link FurnaceNetworkCraftable} if
     * it's a vanilla Furnace/Smoker/Blast Furnace instead ({@link #ingredientFilter} supplies what
     * {@code FurnaceNetworkCraftable} would otherwise have no way to know). {@code null} if
     * neither applies.
     */
    @Nullable
    @Override
    public NetworkCraftable networkCraftable() {
        BlockEntity target = attachedCraftable();
        if (target instanceof NetworkCraftable craftable) {
            return craftable;
        }
        if (target instanceof AbstractFurnaceBlockEntity furnace) {
            return new FurnaceNetworkCraftable(furnace, ingredientFilter.getStackInSlot(0));
        }
        return null;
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
        if (attachedCraftable() instanceof AbstractFurnaceBlockEntity furnace) {
            return new FurnaceNetworkCraftable(furnace, ingredientFilter.getStackInSlot(0)).ingredientInputHandler();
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
        ensureNetworkMembership();
        recomputeInventoryAttachment();
        updateConnectionStatus();
        syncLitProperty(CraftingPipeBlock.POWERED, connectionStatus() == 2);
        tickInfoSnapshot(serverLevel);
        if (--tickCooldown > 0) {
            return;
        }
        tickCooldown = TICK_INTERVAL;

        LogisticsNetwork network = LogisticsNetworkManager.get(serverLevel).networkAt(worldPosition);
        if (network == null) {
            return;
        }
        PipeTransferLogic.tryCraftOnDemand(worldPosition, networkCraftable(), network);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("IngredientFilter", ingredientFilter.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("IngredientFilter")) {
            ingredientFilter.deserializeNBT(registries, tag.getCompound("IngredientFilter"));
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logiflow.crafting_pipe");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new CraftingPipeMenu(containerId, playerInventory, this);
    }
}
