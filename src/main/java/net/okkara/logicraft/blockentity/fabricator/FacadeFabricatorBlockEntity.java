package net.okkara.logicraft.blockentity.fabricator;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.item.FacadeItem;
import net.okkara.logicraft.item.FacadeMode;
import net.okkara.logicraft.item.FacadeSocket;
import net.okkara.logicraft.item.FacadeStyle;
import net.okkara.logicraft.menu.FacadeFabricatorMenu;
import net.okkara.logicraft.registry.ModBlockEntities;
import net.okkara.logicraft.registry.ModItems;

import javax.annotation.Nullable;

/**
 * Slices one solid block, plus one Pipe Plug, into {@link FacadeItem#YIELD} facades. The player picks how the facades attach
 * ({@link FacadeMode}) and presses Create: the block and the RF are spent right away, a saw cuts the block
 * up inside the glass for {@link #CRAFT_TICKS} ticks, and only then do the facades land in the output slot.
 * An existing facade in the input slot is remade one to one (new mode, style and trim) without a plug.
 * Both slots are reachable by pipes and hoppers; RF is filled from outside like the other Fabricators.
 */
public class FacadeFabricatorBlockEntity extends BlockEntity implements MenuProvider {

    public static final int ENERGY_CAPACITY = 5_000;
    public static final int RF_COST = 200;
    public static final int CRAFT_TICKS = 60;
    private static final int ENERGY_MAX_RECEIVE = 1_000;
    private static final int MAX_STACK = 64;
    private static final long NO_CRAFT = -1L;

    private final ItemStackHandler input = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isFacadeSource(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    private final ItemStackHandler plugs = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return isPlugMaterial(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    private final ItemStackHandler trim = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return FacadeSocket.isTrimMaterial(stack);
        }

        @Override
        protected void onContentsChanged(int slot) {
            syncToClients();
        }
    };

    private final ItemStackHandler output = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };

    private final FacadeEnergy energy = new FacadeEnergy();

    private final class FacadeEnergy extends EnergyStorage {
        FacadeEnergy() {
            super(ENERGY_CAPACITY, ENERGY_MAX_RECEIVE, 0);
        }

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int received = super.receiveEnergy(toReceive, simulate);
            if (received > 0 && !simulate) {
                setChanged();
            }
            return received;
        }

        void spend(int amount) {
            energy -= amount;
            setChanged();
        }

        void load(int stored) {
            energy = Math.max(0, Math.min(capacity, stored));
        }
    }

    /** Block, plug and trim slots for insertion, the output slot for extraction, as seen from pipes and hoppers. */
    private final IItemHandler automationView = new IItemHandler() {
        private ItemStackHandler handler(int slot) {
            return switch (slot) {
                case 0 -> input;
                case 1 -> plugs;
                case 2 -> trim;
                default -> output;
            };
        }

        @Override
        public int getSlots() {
            return 4;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return handler(slot).getStackInSlot(0);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot == 3 ? stack : handler(slot).insertItem(0, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot == 3 ? output.extractItem(0, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return MAX_STACK;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot != 3 && handler(slot).isItemValid(0, stack);
        }
    };

    private FacadeMode mode = FacadeMode.COVER;
    private FacadeStyle style = FacadeStyle.CONNECTOR;
    /** Game time the running craft started at, or {@link #NO_CRAFT}. */
    private long craftStartTick = NO_CRAFT;
    /** Ticks a craft had already been running when this block entity was loaded, until {@link #resolveLoadedCraft} converts it. */
    private int loadedElapsed = -1;
    /** The single block being sliced and the facades it becomes; empty when no craft runs. */
    private ItemStack craftingBlock = ItemStack.EMPTY;
    private FacadeMode craftingMode = FacadeMode.COVER;
    private FacadeSocket craftingSocket = FacadeSocket.DEFAULT;

    public FacadeFabricatorBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FACADE_FABRICATOR.get(), pos, state);
    }

    /** A block item whose block is allowed as a facade, or an existing facade that can be remade. */
    public static boolean isFacadeSource(ItemStack stack) {
        return sourceState(stack) != null;
    }

    /** A Pipe Plug, or an existing facade (of any block) standing in for one. */
    public static boolean isPlugMaterial(ItemStack stack) {
        return stack.is(ModItems.PIPE_PLUG.get()) || isRecraft(stack);
    }

    /** True for an existing facade in the input slot: remaking it is one to one and needs no plug. */
    public static boolean isRecraft(ItemStack stack) {
        return stack.getItem() instanceof FacadeItem && FacadeItem.blockOf(stack) != null;
    }

    /** The block the facades will imitate: the block item's own block, or the one an existing facade imitates. */
    @Nullable
    public static BlockState sourceState(ItemStack stack) {
        if (stack.getItem() instanceof FacadeItem) {
            return FacadeItem.blockOf(stack);
        }
        if (stack.getItem() instanceof BlockItem block && FacadeItem.isAllowed(block.getBlock().defaultBlockState())) {
            return block.getBlock().defaultBlockState();
        }
        return null;
    }

    public ItemStackHandler inputSlot() {
        return input;
    }

    public ItemStackHandler plugSlot() {
        return plugs;
    }

    public ItemStackHandler trimSlot() {
        return trim;
    }

    public ItemStackHandler outputSlot() {
        return output;
    }

    public IItemHandler itemHandler() {
        return automationView;
    }

    public IEnergyStorage energyStorage() {
        return energy;
    }

    public int energyStored() {
        return energy.getEnergyStored();
    }

    public FacadeMode mode() {
        return mode;
    }

    public void setMode(FacadeMode mode) {
        if (this.mode != mode) {
            this.mode = mode;
            syncToClients();
        }
    }

    public FacadeStyle style() {
        return style;
    }

    public void cycleStyle() {
        style = style.next();
        syncToClients();
    }

    /** The socket the next craft would make: the chosen style, trimmed with whatever sits in the trim slot (open facades only). */
    public FacadeSocket socket() {
        return new FacadeSocket(style, FacadeSocket.trimBlockFor(trim.getStackInSlot(0)));
    }

    public boolean isCrafting() {
        resolveLoadedCraft();
        return craftStartTick != NO_CRAFT;
    }

    /** How far the craft has come, 0..1, or -1 while idle; {@code partialTick} smooths the animation between ticks. */
    public float craftProgress(float partialTick) {
        resolveLoadedCraft();
        if (craftStartTick == NO_CRAFT || level == null) {
            return -1F;
        }
        float elapsed = level.getGameTime() - craftStartTick + partialTick;
        return Math.max(0F, Math.min(1F, elapsed / CRAFT_TICKS));
    }

    /** Ticks the running craft has been going for, or 0 while idle. */
    public int craftElapsed() {
        float progress = craftProgress(0F);
        return progress < 0F ? 0 : Math.round(progress * CRAFT_TICKS);
    }

    /** The block shown inside: the one being sliced, otherwise whatever waits in the input slot. */
    @Nullable
    public BlockState displayBlock() {
        ItemStack source = craftingBlock.isEmpty() ? input.getStackInSlot(0) : craftingBlock;
        return sourceState(source);
    }

    public ItemStack craftingStack() {
        return craftingBlock;
    }

    public FacadeMode displayMode() {
        return craftingBlock.isEmpty() ? mode : craftingMode;
    }

    private ItemStack facadesFor(ItemStack source, FacadeMode facadeMode, FacadeSocket socket) {
        return FacadeItem.of(sourceState(source).getBlock(), isRecraft(source) ? 1 : FacadeItem.YIELD, facadeMode, socket);
    }

    /** Whether the finished facades would still fit on top of what already sits in the output slot. */
    private boolean outputAccepts(ItemStack facades) {
        ItemStack existing = output.getStackInSlot(0);
        return existing.isEmpty()
                || ItemStack.isSameItemSameComponents(existing, facades) && existing.getCount() + facades.getCount() <= MAX_STACK;
    }

    /** Why a craft can't start right now, or null if it can. */
    @Nullable
    public Component cannotCraftReason() {
        ItemStack source = input.getStackInSlot(0);
        if (isCrafting()) {
            return Component.translatable("gui.logicraft.facade_fabricator.busy");
        }
        if (!isFacadeSource(source)) {
            return Component.translatable("gui.logicraft.facade_fabricator.no_block");
        }
        if (!outputAccepts(facadesFor(source, mode, socket()))) {
            return Component.translatable("gui.logicraft.facade_fabricator.output_full");
        }
        if (!isRecraft(source) && plugs.getStackInSlot(0).isEmpty()) {
            return Component.translatable("gui.logicraft.facade_fabricator.no_plug");
        }
        if (energy.getEnergyStored() < RF_COST) {
            return Component.translatable("gui.logicraft.facade_fabricator.no_power", RF_COST);
        }
        return null;
    }

    /** The Create button: spends the block and the RF and starts the saw. Returns whether a craft began. */
    public boolean startCraft() {
        if (level == null || level.isClientSide || cannotCraftReason() != null) {
            return false;
        }
        boolean recraft = isRecraft(input.getStackInSlot(0));
        craftingBlock = input.extractItem(0, 1, false);
        craftingMode = mode;
        craftingSocket = mode.hasHole() ? socket() : FacadeSocket.DEFAULT;
        if (!recraft) {
            plugs.extractItem(0, 1, false);
        }
        if (mode.hasHole()) {
            trim.extractItem(0, 1, false);
        }
        energy.spend(RF_COST);
        craftStartTick = level.getGameTime();
        level.playSound(null, worldPosition, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.6F, 0.8F);
        syncToClients();
        return true;
    }

    private void resolveLoadedCraft() {
        if (loadedElapsed >= 0 && level != null) {
            craftStartTick = level.getGameTime() - loadedElapsed;
            loadedElapsed = -1;
        }
    }

    private void serverTick() {
        if (!isCrafting() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int elapsed = (int) (level.getGameTime() - craftStartTick);
        BlockState block = displayBlock();
        if (block != null && elapsed >= FacadeFabricatorAnimation.firstCutTick() && elapsed < FacadeFabricatorAnimation.lastCutTick()) {
            if (elapsed % 2 == 0) {
                serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, block),
                        worldPosition.getX() + 0.5, worldPosition.getY() + 0.35, worldPosition.getZ() + 0.5, 3, 0.12, 0.08, 0.12, 0.05);
            }
            if (elapsed % 3 == 0) {
                level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.25F, 1.7F);
            }
        }
        if (elapsed < CRAFT_TICKS) {
            return;
        }
        ItemStack facades = facadesFor(craftingBlock, craftingMode, craftingSocket);
        if (!outputAccepts(facades)) {
            return;
        }
        ItemStack existing = output.getStackInSlot(0);
        output.setStackInSlot(0, existing.isEmpty() ? facades : existing.copyWithCount(existing.getCount() + facades.getCount()));
        craftingBlock = ItemStack.EMPTY;
        craftStartTick = NO_CRAFT;
        level.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.4F, 2.0F);
        syncToClients();
    }

    @Nullable
    public static <T extends BlockEntity> BlockEntityTicker<T> serverTicker(Level level, BlockEntityType<T> actual) {
        if (level.isClientSide || actual != ModBlockEntities.FACADE_FABRICATOR.get()) {
            return null;
        }
        return (tickLevel, pos, state, blockEntity) -> ((FacadeFabricatorBlockEntity) blockEntity).serverTick();
    }

    public void syncToClients() {
        setChanged();
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = getBlockState();
            serverLevel.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Input", input.serializeNBT(registries));
        tag.put("Trim", trim.serializeNBT(registries));
        tag.putString("Style", style.getSerializedName());
        tag.put("Plugs", plugs.serializeNBT(registries));
        tag.put("Output", output.serializeNBT(registries));
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putString("Mode", mode.getSerializedName());
        if (!craftingBlock.isEmpty()) {
            tag.put("CraftBlock", craftingBlock.save(registries));
            tag.putString("CraftMode", craftingMode.getSerializedName());
            CompoundTag socketTag = new CompoundTag();
            craftingSocket.save(socketTag);
            tag.put("CraftSocket", socketTag);
            tag.putInt("CraftElapsed", craftElapsed());
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input.deserializeNBT(registries, tag.getCompound("Input"));
        trim.deserializeNBT(registries, tag.getCompound("Trim"));
        style = FacadeStyle.byName(tag.getString("Style"));
        craftingSocket = FacadeSocket.load(tag.getCompound("CraftSocket"));
        plugs.deserializeNBT(registries, tag.getCompound("Plugs"));
        output.deserializeNBT(registries, tag.getCompound("Output"));
        energy.load(tag.getInt("Energy"));
        mode = FacadeMode.byName(tag.getString("Mode"));
        craftingBlock = tag.contains("CraftBlock") ? ItemStack.parse(registries, tag.getCompound("CraftBlock")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        craftingMode = FacadeMode.byName(tag.getString("CraftMode"));
        craftStartTick = NO_CRAFT;
        loadedElapsed = craftingBlock.isEmpty() ? -1 : tag.getInt("CraftElapsed");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.facade_fabricator");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new FacadeFabricatorMenu(containerId, playerInventory, this);
    }
}
