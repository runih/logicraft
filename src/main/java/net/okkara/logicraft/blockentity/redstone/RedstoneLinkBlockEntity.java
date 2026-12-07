package net.okkara.logicraft.blockentity.redstone;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.redstone.RedstoneLinkBlock;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RedstoneLinkMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.UUID;

/**
 * One end of a redstone channel. As an <b>Input</b> it reads the strongest signal around it and sends it, through a
 * {@link SignalBroadcaster}, to every receiver in reach that follows this Input's {@link #linkId()}. As an
 * <b>Output</b> it follows the channel of the key in its slot, emits whatever level it was last handed, and falls
 * back to 0 when nothing refreshes it.
 */
public class RedstoneLinkBlockEntity extends BlockEntity implements MenuProvider, SignalReceiver {

    private static final String LINK_KEY = "LinkId";
    /** An Output drops back to 0 once nothing has refreshed it for this long. */
    private static final int TIMEOUT_TICKS = 25;

    private UUID linkId = UUID.randomUUID();

    /**
     * The one key slot. An Input stamps a blank key with its own channel (and takes only blank keys or its own);
     * an Output takes a stamped key and follows that channel.
     */
    private final ItemStackHandler keySlot = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!(stack.getItem() instanceof SignalKeyItem)) {
                return false;
            }
            UUID channel = SignalLink.get(stack);
            return isOutputMode() ? channel != null : channel == null || channel.equals(linkId);
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
            stampKey();
        }
    };

    private final SignalBroadcaster broadcaster = new SignalBroadcaster(this, () -> linkId, this::stampKey);

    private long lastReceived = Long.MIN_VALUE;

    public RedstoneLinkBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REDSTONE_LINK.get(), pos, state);
    }

    public UUID linkId() {
        return linkId;
    }

    public ItemStackHandler keySlot() {
        return keySlot;
    }

    public boolean isOutputMode() {
        return getBlockState().getValue(RedstoneLinkBlock.OUTPUT);
    }

    public int power() {
        return getBlockState().getValue(RedstoneLinkBlock.POWER);
    }

    /** The channel this link is on: its own as an Input, its key's as an Output (null without a stamped key). */
    @Nullable
    public UUID channel() {
        return isOutputMode() ? SignalLink.get(keySlot.getStackInSlot(0)) : linkId;
    }

    /** Input: how many Outputs it is driving. Output: 1 while an Input is feeding it, else 0. */
    public int linkedCount() {
        if (isOutputMode()) {
            return level != null && lastReceived != Long.MIN_VALUE && level.getGameTime() - lastReceived <= TIMEOUT_TICKS ? 1 : 0;
        }
        return broadcaster.receiverCount();
    }

    /** Switches between Input and Output; refused while a key is in the slot, since its channel would no longer fit. */
    public boolean toggleMode() {
        if (level == null || level.isClientSide || !keySlot.getStackInSlot(0).isEmpty()) {
            return false;
        }
        release();
        BlockState state = getBlockState();
        level.setBlock(worldPosition, state.setValue(RedstoneLinkBlock.OUTPUT, !state.getValue(RedstoneLinkBlock.OUTPUT))
                .setValue(RedstoneLinkBlock.POWER, 0), Block.UPDATE_ALL);
        lastReceived = Long.MIN_VALUE;
        return true;
    }

    public void tick() {
        if (level == null || level.isClientSide) {
            return;
        }
        if (isOutputMode()) {
            tickOutput();
        } else {
            tickInput();
        }
    }

    private void tickOutput() {
        long now = level.getGameTime();
        if (power() > 0) {
            if (lastReceived == Long.MIN_VALUE) {
                lastReceived = now;
            } else if (now - lastReceived > TIMEOUT_TICKS) {
                setPower(0);
            }
        }
    }

    @Override
    public boolean listensTo(UUID channel) {
        return isOutputMode() && SignalLink.isLinkedTo(keySlot.getStackInSlot(0), channel);
    }

    /** Called by the Input driving this Output; ignored unless the key in the slot is for that channel. */
    @Override
    public void receive(UUID channel, int signal, long now) {
        if (level == null || !isOutputMode() || !SignalLink.isLinkedTo(keySlot.getStackInSlot(0), channel)) {
            return;
        }
        lastReceived = now;
        setPower(signal);
    }

    private void tickInput() {
        int signal = level.getBestNeighborSignal(worldPosition);
        if (signal != power()) {
            setPower(signal);
        }
        broadcaster.setColor(SignalKeyItem.colorOf(keySlot.getStackInSlot(0)));
        broadcaster.update(signal);
    }

    private void setPower(int signal) {
        BlockState state = getBlockState();
        if (state.getValue(RedstoneLinkBlock.POWER) != signal) {
            // An Output must notify its neighbours; an Input only needs its own look updated.
            level.setBlock(worldPosition, state.setValue(RedstoneLinkBlock.POWER, signal),
                    state.getValue(RedstoneLinkBlock.OUTPUT) ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
        }
    }

    private void stampKey() {
        ItemStack stack = keySlot.getStackInSlot(0);
        if (!stack.isEmpty() && level != null && !isOutputMode()) {
            SignalLink.stamp(stack, linkId);
        }
    }

    /** Stops every pipe this link was driving from showing its line, and lets its Outputs go quiet — called when it is broken or switched. */
    public void release() {
        broadcaster.release();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putUUID(LINK_KEY, linkId);
        tag.put("KeySlot", keySlot.serializeNBT(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID(LINK_KEY)) {
            linkId = tag.getUUID(LINK_KEY);
        }
        if (tag.contains("KeySlot")) {
            keySlot.deserializeNBT(registries, tag.getCompound("KeySlot"));
        }
    }

    /** Carries the channel onto the dropped item, so picking an Input up and replacing it keeps its keys working. */
    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        CompoundTag tag = new CompoundTag();
        tag.putUUID(LINK_KEY, linkId);
        builder.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        CustomData data = input.get(DataComponents.CUSTOM_DATA);
        if (data != null) {
            CompoundTag tag = data.copyTag();
            if (tag.hasUUID(LINK_KEY)) {
                linkId = tag.getUUID(LINK_KEY);
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.logicraft.redstone_link");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new RedstoneLinkMenu(containerId, playerInventory, this);
    }
}
