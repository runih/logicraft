package net.okkara.logicraft.blockentity.storage;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class RemoteViewTest {

    private static final int GROUND_TOP = RemoteView.RADIUS - 1;

    /** Stone from the bottom up to (and including) y = GROUND_TOP, air above. */
    private static RemoteView ground() {
        byte[] cells = new byte[RemoteView.CELLS];
        for (int x = 0; x < RemoteView.SIZE; x++) {
            for (int y = 0; y <= GROUND_TOP; y++) {
                for (int z = 0; z < RemoteView.SIZE; z++) {
                    cells[RemoteView.index(x, y, z)] = 1;
                }
            }
        }
        return new RemoteView(new int[] {Block.getId(Blocks.STONE.defaultBlockState())}, cells);
    }

    @Test
    void buriedBlocksAreNotKept() {
        RemoteView view = ground();
        view.cullHidden(RemoteView.RADIUS + 0.5, RemoteView.RADIUS + 1.6, RemoteView.RADIUS + 0.5);
        for (int y = 0; y < GROUND_TOP; y++) {
            assertEquals(0, view.cells()[RemoteView.index(RemoteView.RADIUS, y, RemoteView.RADIUS)], "layer " + y);
        }
        assertNotEquals(0, view.cells()[RemoteView.index(RemoteView.RADIUS, GROUND_TOP, RemoteView.RADIUS)]);
    }

    @Test
    void theSurfaceIsKeptAroundTheViewer() {
        RemoteView view = ground();
        view.cullHidden(RemoteView.RADIUS + 0.5, RemoteView.RADIUS + 1.6, RemoteView.RADIUS + 0.5);
        assertNotEquals(0, view.cells()[RemoteView.index(0, GROUND_TOP, 0)]);
        assertNotEquals(0, view.cells()[RemoteView.index(RemoteView.SIZE - 1, GROUND_TOP, RemoteView.RADIUS)]);
    }
}
