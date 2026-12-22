package net.okkara.logicraft.blockentity.fabricator;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FabricatorAnimationTest {

    @Test
    void pressIsUpWhileAssemblingAndFullyDownOnEachStroke() {
        assertEquals(0F, FabricatorAnimation.pressDepth(0F));
        assertEquals(0F, FabricatorAnimation.pressDepth(FabricatorAnimation.ASSEMBLE_END - 0.1F));
        for (float stroke : FabricatorAnimation.STROKES) {
            assertEquals(1F, FabricatorAnimation.pressDepth(stroke), 1e-5F);
        }
    }

    @Test
    void strokeTicksMatchTheStrokes() {
        assertTrue(FabricatorAnimation.isStrokeTick(Math.round(FabricatorAnimation.STROKES[0] * FabricatorAnimation.DURATION_TICKS), FabricatorAnimation.DURATION_TICKS));
        assertFalse(FabricatorAnimation.isStrokeTick(1, FabricatorAnimation.DURATION_TICKS));
    }

    @Test
    void costlierCraftsTakeLonger() {
        assertEquals(FabricatorAnimation.DURATION_TICKS, FabricatorAnimation.durationFor(100));
        assertEquals(12 * 1000, FabricatorAnimation.durationFor(2000), 20);
    }
}
