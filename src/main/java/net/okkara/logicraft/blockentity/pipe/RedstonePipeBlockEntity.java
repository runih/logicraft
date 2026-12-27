package net.okkara.logicraft.blockentity.pipe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.okkara.logicraft.block.pipe.PipeBlock;
import net.okkara.logicraft.blockentity.redstone.SignalBroadcaster;
import net.okkara.logicraft.blockentity.redstone.SignalReceiver;
import net.okkara.logicraft.item.SignalKeyItem;
import net.okkara.logicraft.item.SignalLink;
import net.okkara.logicraft.menu.RedstonePipeMenu;
import net.okkara.logicraft.registry.ModBlockEntities;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.UUID;

/**
 * A pipe that talks to redstone on every side. Each side is Off, an Input or an Output:
 * <ul>
 *   <li>An Input reads the redstone next to that side (any block that powers it, plus the comparator
 *   reading of containers and the like) and sends it along a channel of its own — a blank Signal Key put in
 *   the side's slot is stamped with it, like the Input Redstone Link does.</li>
 *   <li>An Output holds a stamped Signal Key and powers the block on that side with the level that channel
 *   carries, the way a lever or repeater would.</li>
 * </ul>
 * It is a conductive pipe, so the channels travel through the pipes around it like any other signal; the
 * sending half is the shared {@link SignalBroadcaster}.
 */
public class RedstonePipeBlockEntity extends RoutingPipeBlockEntity implements SignalReceiver {

    public static final int OFF = 0;
    public static final int INPUT = 1;
    public static final int OUTPUT = 2;
    private static final int MODES = 3;
    /** An Output's channel silent for this long reads as level 0, like an Output Redstone Link. */
    private static final int TIMEOUT_TICKS = 25;

    private final int[] modes = new int[6];
    private final UUID[] channels = new UUID[6];
    private final int[] inputLevels = new int[6];
    private final int[] outputLevels = new int[6];
    private final long[] lastReceived = new long[6];
    /** What each side is powering its neighbour with right now. */
    private final int[] emitted = new int[6];
    private final SignalBroadcaster[] broadcasters = new SignalBroadcaster[6];

    private final ItemStackHandler keySlots = new ItemStackHandler(6) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            if (!(stack.getItem() instanceof SignalKeyItem)) {
                return false;
            }
            UUID key = SignalLink.get(stack);
            return switch (modes[slot]) {
                case INPUT -> key == null || key.equals(channels[slot]);
                case OUTPUT -> key != null;
                default -> false;
            };
        }

        @Override
        protected int getStackLimit(int slot, ItemStack stack) {
            return 1;
        }

        @Override
        protected void onContentsChanged(int slot) {
            stampKey(slot);
            setChanged();
        }
    };

    public RedstonePipeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.REDSTONE_PIPE.get(), pos, state);
        Arrays.fill(lastReceived, Long.MIN_VALUE / 2);
        for (int i = 0; i < 6; i++) {
            channels[i] = UUID.randomUUID();
        }
    }

    public ItemStackHandler keySlots() {
        return keySlots;
    }

    public int mode(Direction side) {
        return modes[side.get3DDataValue()];
    }

    public int mode(int side) {
        return modes[side];
    }

    /** The channel an Input on {@code side} sends on. */
    public UUID channel(int side) {
        return channels[side];
    }

    /** What the GUI shows for a side: the level read there (Input) or being delivered (Output). */
    public int shownLevel(int side) {
        return modes[side] == INPUT ? inputLevels[side] : modes[side] == OUTPUT ? outputLevels[side] : 0;
    }

    /** The redstone level this pipe powers its neighbour on {@code side} with. */
    public int emittedTo(Direction side) {
        return emitted[side.get3DDataValue()];
    }

    /** Steps a side through Off, Input and Output; refused while a key sits in its slot, since the key's channel would no longer fit. */
    public boolean cycleMode(int side) {
        if (level == null || level.isClientSide || side < 0 || side > 5 || !keySlots.getStackInSlot(side).isEmpty()) {
            return false;
        }
        releaseSide(side);
        modes[side] = (modes[side] + 1) % MODES;
        outputLevels[side] = 0;
        setChanged();
        syncToClients();
        PipeBlock.refreshLinks(level, worldPosition);
        return true;
    }

    private void stampKey(int slot) {
        ItemStack stack = keySlots.getStackInSlot(slot);
        if (!stack.isEmpty() && modes[slot] == INPUT) {
            SignalLink.stamp(stack, channels[slot]);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof net.minecraft.server.level.ServerLevel)) {
            return;
        }
        long now = level.getGameTime();
        for (int side = 0; side < 6; side++) {
            Direction dir = Direction.from3DDataValue(side);
            switch (modes[side]) {
                case INPUT -> {
                    int signal = readNeighbour(dir);
                    inputLevels[side] = signal;
                    SignalBroadcaster broadcaster = broadcasters[side];
                    if (broadcaster == null) {
                        int index = side;
                        broadcaster = broadcasters[side] = new SignalBroadcaster(this, () -> channels[index], () -> stampKey(index), true);
                    }
                    broadcaster.setColor(SignalKeyItem.colorOf(keySlots.getStackInSlot(side)));
                    broadcaster.update(signal);
                    setEmitted(side, 0);
                }
                case OUTPUT -> {
                    int signal = now - lastReceived[side] > TIMEOUT_TICKS ? 0 : outputLevels[side];
                    outputLevels[side] = signal;
                    setEmitted(side, signal);
                }
                default -> setEmitted(side, 0);
            }
        }
    }

    /** The strongest redstone level the block next to {@code side} delivers, counting a container's comparator reading as well. */
    private int readNeighbour(Direction side) {
        BlockPos neighbourPos = worldPosition.relative(side);
        if (!level.hasChunkAt(neighbourPos)) {
            return 0;
        }
        int signal = level.getSignal(neighbourPos, side);
        BlockState neighbour = level.getBlockState(neighbourPos);
        if (neighbour.hasAnalogOutputSignal()) {
            signal = Math.max(signal, neighbour.getAnalogOutputSignal(level, neighbourPos));
        }
        return signal;
    }

    private void setEmitted(int side, int value) {
        if (emitted[side] == value) {
            return;
        }
        emitted[side] = value;
        notifyNeighbours(side);
    }

    private void notifyNeighbours(int side) {
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        level.updateNeighborsAt(worldPosition.relative(Direction.from3DDataValue(side)), getBlockState().getBlock());
    }

    @Override
    public boolean listensTo(UUID channel) {
        for (int side = 0; side < 6; side++) {
            if (modes[side] == OUTPUT && SignalLink.isLinkedTo(keySlots.getStackInSlot(side), channel)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void receive(UUID channel, int signal, long now) {
        for (int side = 0; side < 6; side++) {
            if (modes[side] == OUTPUT && SignalLink.isLinkedTo(keySlots.getStackInSlot(side), channel)) {
                outputLevels[side] = signal;
                lastReceived[side] = now;
            }
        }
    }

    private void releaseSide(int side) {
        if (broadcasters[side] != null) {
            broadcasters[side].release();
            broadcasters[side] = null;
        }
        if (level != null && !level.isClientSide) {
            setEmitted(side, 0);
        }
        inputLevels[side] = 0;
    }

    @Override
    public void dropContents(Level level, BlockPos pos) {
        super.dropContents(level, pos);
        for (int side = 0; side < 6; side++) {
            releaseSide(side);
            Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, keySlots.getStackInSlot(side));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putIntArray("Modes", modes);
        tag.put("KeySlots", keySlots.serializeNBT(registries));
        for (int i = 0; i < 6; i++) {
            tag.putUUID("Channel" + i, channels[i]);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        int[] saved = tag.getIntArray("Modes");
        for (int i = 0; i < 6; i++) {
            modes[i] = i < saved.length ? saved[i] : OFF;
            if (tag.hasUUID("Channel" + i)) {
                channels[i] = tag.getUUID("Channel" + i);
            }
        }
        if (tag.contains("KeySlots")) {
            keySlots.deserializeNBT(registries, tag.getCompound("KeySlots"));
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new RedstonePipeMenu(containerId, playerInventory, this);
    }
}
