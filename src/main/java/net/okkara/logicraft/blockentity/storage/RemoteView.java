package net.okkara.logicraft.blockentity.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A snapshot of the blocks around a player, {@value #SIZE}x{@value #SIZE}x{@value #SIZE} with the player's feet in the middle. A Remote Vault
 * draws it as a small model inside its glass. Cells are palette indexes (0 = nothing to draw); only blocks that draw as a model are kept.
 */
public final class RemoteView {

    public static final int RADIUS = 4;
    public static final int SIZE = RADIUS * 2 + 1;
    public static final int CELLS = SIZE * SIZE * SIZE;
    private static final int MAX_PALETTE = 255;

    private final BlockState[] palette;
    private final byte[] cells;
    private int[] visible;

    public RemoteView(int[] stateIds, byte[] cells) {
        this.palette = new BlockState[stateIds.length];
        for (int i = 0; i < stateIds.length; i++) {
            palette[i] = Block.stateById(stateIds[i]);
        }
        this.cells = cells.length == CELLS ? cells : new byte[CELLS];
    }

    /** Captures the blocks around {@code center} that a viewer at {@code eye} can actually see, so nothing buried or sealed off is kept. */
    public static RemoteView capture(ServerLevel level, BlockPos center, Vec3 eye) {
        List<BlockState> states = new ArrayList<>();
        byte[] cells = new byte[CELLS];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    pos.set(center.getX() + x - RADIUS, center.getY() + y - RADIUS, center.getZ() + z - RADIUS);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    if (state.getRenderShape() != RenderShape.MODEL) {
                        continue;
                    }
                    int index = states.indexOf(state);
                    if (index < 0) {
                        if (states.size() >= MAX_PALETTE) {
                            continue;
                        }
                        states.add(state);
                        index = states.size() - 1;
                    }
                    cells[index(x, y, z)] = (byte) (index + 1);
                }
            }
        }
        int[] ids = new int[states.size()];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = Block.getId(states.get(i));
        }
        RemoteView view = new RemoteView(ids, cells);
        view.cullHidden(eye.x - (center.getX() - RADIUS), eye.y - (center.getY() - RADIUS), eye.z - (center.getZ() - RADIUS));
        return view;
    }

    /** Clears every cell none of whose free faces can be seen from the eye (given in cell coordinates). */
    void cullHidden(double eyeX, double eyeY, double eyeZ) {
        byte[] kept = new byte[CELLS];
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    int index = index(x, y, z);
                    if (cells[index] != 0 && seen(x, y, z, eyeX, eyeY, eyeZ)) {
                        kept[index] = cells[index];
                    }
                }
            }
        }
        System.arraycopy(kept, 0, cells, 0, CELLS);
        visible = null;
    }

    private boolean seen(int x, int y, int z, double eyeX, double eyeY, double eyeZ) {
        for (Direction face : Direction.values()) {
            if (!open(x + face.getStepX(), y + face.getStepY(), z + face.getStepZ())) {
                continue;
            }
            double px = x + 0.5 + face.getStepX() * 0.5;
            double py = y + 0.5 + face.getStepY() * 0.5;
            double pz = z + 0.5 + face.getStepZ() * 0.5;
            if (clear(eyeX, eyeY, eyeZ, px, py, pz)) {
                return true;
            }
        }
        return false;
    }

    /** Walks from the eye to the point in small steps; the last stretch before the point is left out, as it touches the block itself. */
    private boolean clear(double fromX, double fromY, double fromZ, double toX, double toY, double toZ) {
        double dx = toX - fromX;
        double dy = toY - fromY;
        double dz = toZ - fromZ;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int steps = (int) Math.ceil(length / 0.2);
        for (int i = 0; i < steps; i++) {
            double t = i / (double) steps * (1 - 0.04 / Math.max(length, 0.04));
            if (!open((int) Math.floor(fromX + dx * t), (int) Math.floor(fromY + dy * t), (int) Math.floor(fromZ + dz * t))) {
                return false;
            }
        }
        return true;
    }

    public static int index(int x, int y, int z) {
        return (x * SIZE + y) * SIZE + z;
    }

    public int[] stateIds() {
        int[] ids = new int[palette.length];
        for (int i = 0; i < ids.length; i++) {
            ids[i] = Block.getId(palette[i]);
        }
        return ids;
    }

    public byte[] cells() {
        return cells;
    }

    public boolean sameAs(RemoteView other) {
        return Arrays.equals(cells, other.cells) && Arrays.equals(palette, other.palette);
    }

    public BlockState stateAt(int index) {
        int slot = cells[index] & 0xFF;
        return slot == 0 ? null : palette[slot - 1];
    }

    /** Indexes of the cells worth drawing: those with a free face, so a solid mass costs only its surface. */
    public int[] visible() {
        if (visible == null) {
            int[] found = new int[CELLS];
            int count = 0;
            for (int x = 0; x < SIZE; x++) {
                for (int y = 0; y < SIZE; y++) {
                    for (int z = 0; z < SIZE; z++) {
                        int index = index(x, y, z);
                        if (cells[index] != 0 && exposed(x, y, z)) {
                            found[count++] = index;
                        }
                    }
                }
            }
            visible = Arrays.copyOf(found, count);
        }
        return visible;
    }

    private boolean exposed(int x, int y, int z) {
        return open(x + 1, y, z) || open(x - 1, y, z) || open(x, y + 1, z) || open(x, y - 1, z) || open(x, y, z + 1) || open(x, y, z - 1);
    }

    private boolean open(int x, int y, int z) {
        if (x < 0 || y < 0 || z < 0 || x >= SIZE || y >= SIZE || z >= SIZE) {
            return true;
        }
        BlockState state = stateAt(index(x, y, z));
        return state == null || !state.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }
}
