package com.explorationremix.world.surface.land;

import org.junit.jupiter.api.Test;

import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Past the edge of what is made so far the ground lies as high as at the edge ({@link LandBlocks#beyond}, 0.49.7), for a rule
 * that looks about a column: Distant Horizons makes its chunks three by three with nothing round them.
 */
class GroundBeyondTest {
    private static final int BOTTOM = -784;

    /** Three by three chunks from 0 0 on are made, on a slope. */
    private static final IntBinaryOperator GROUND = (x, z) -> 70 + x + z / 4;
    private static final IntBinaryOperator HEIGHT = (x, z) -> x >= 0 && x < 48 && z >= 0 && z < 48 ? GROUND.applyAsInt(x, z) + 1 : BOTTOM;

    private static int beyond(int x, int z) { return LandBlocks.beyond(x, z, BOTTOM, HEIGHT, GROUND); }

    @Test
    void theGroundGoesOnLevelPastTheEdge() {
        assertEquals(GROUND.applyAsInt(47, 20), beyond(48, 20));
        assertEquals(GROUND.applyAsInt(47, 20), beyond(53, 20));
        assertEquals(GROUND.applyAsInt(0, 20), beyond(-6, 20));
        assertEquals(GROUND.applyAsInt(20, 0), beyond(20, -2));
        assertEquals(GROUND.applyAsInt(20, 47), beyond(20, 63));
    }

    @Test
    void roundACornerItIsTheCorners() {
        assertEquals(GROUND.applyAsInt(0, 0), beyond(-2, -5));
        assertEquals(GROUND.applyAsInt(47, 47), beyond(50, 48));
        assertEquals(GROUND.applyAsInt(47, 0), beyond(48, -1));
    }

    /** With nothing made on any side it stays under the world, as the heightmap has it. */
    @Test
    void farFromAllLandItIsNowhere() {
        assertEquals(BOTTOM - 1, beyond(200, 200));
    }
}
