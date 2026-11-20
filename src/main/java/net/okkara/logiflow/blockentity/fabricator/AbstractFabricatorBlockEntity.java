package net.okkara.logiflow.blockentity.fabricator;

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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.okkara.logiflow.block.pipe.PipeBlock;
import net.okkara.logiflow.logistics.LogisticsNetwork;
import net.okkara.logiflow.logistics.LogisticsNetworkManager;

import javax.annotation.Nullable;

/**
 * Shared base for {@link PipeFabricatorBlockEntity} and {@link ModuleFabricatorBlockEntity}: a
 * fixed 3-slot grid (laid out horizontally or vertically — purely a {@code Menu}/{@code Screen}
 * layout detail, not a data concern here) plus whichever recipe the player picked from this
 * block's own build-list, persisted across closing the screen so reopening keeps the selection.
 * Neither Fabricator holds RF itself — like every other network-attached block in this mod, it
 * draws power through whichever pipe happens to be touching it, which only works once that pipe is
 * itself part of a network reaching a Power Controller (see {@link PipeBlock#supportsControllerAttachment}).
 */
public abstract class AbstractFabricatorBlockEntity extends BlockEntity implements MenuProvider {

    public static final int GRID_SIZE = 3;

    private final NonNullList<ItemStack> grid = NonNullList.withSize(GRID_SIZE, ItemStack.EMPTY);
    @Nullable
    private ResourceLocation selectedRecipeId;

    protected AbstractFabricatorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public NonNullList<ItemStack> grid() {
        return grid;
    }

    @Nullable
    public ResourceLocation selectedRecipeId() {
        return selectedRecipeId;
    }

    public void setSelectedRecipeId(@Nullable ResourceLocation id) {
        this.selectedRecipeId = id;
        syncToClients();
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
        if (selectedRecipeId != null) {
            tag.putString("SelectedRecipe", selectedRecipeId.toString());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ContainerHelper.loadAllItems(tag, grid, registries);
        selectedRecipeId = tag.contains("SelectedRecipe") ? ResourceLocation.tryParse(tag.getString("SelectedRecipe")) : null;
    }
}
