package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** What {@link LooseGround} takes for a piece the openings left hanging, over a hall 10 blocks high under flat land at y 20. */
class LooseGroundTest {
    /** The land, with {@code hole} open to the sky over the hall from (0, 0) to (15, 15). */
    private static LooseGround land(java.util.function.BiPredicate<Integer, Integer> hole) {
        return new LooseGround(p -> {
            int x = p.getX(), y = p.getY(), z = p.getZ();
            if (y > 20) return false;
            if (x < 0 || x > 15 || z < 0 || z > 15) return true;
            return y < 8 || y > 17 && !hole.test(x, z);
        }, -16, -16, 31, 31);
    }

    @Test
    void aRoofHoldsToItsWalls() {
        LooseGround g = land((x, z) -> x < 6);
        assertTrue(g.at(new BlockPos(10, 20, 7)).isEmpty(), "the brow over a hall");
        assertTrue(g.at(new BlockPos(12, 20, 3)).isEmpty(), "again, by what is known to hold");
        assertTrue(g.at(new BlockPos(-3, 20, 3)).isEmpty(), "whole ground");
        assertTrue(g.at(new BlockPos(3, 7, 3)).isEmpty(), "the hall's floor");
    }

    @Test
    void aBridgeHoldsToBothSides() {
        assertTrue(land((x, z) -> z < 5 || z > 9).at(new BlockPos(7, 20, 7)).isEmpty());
    }

    @Test
    void anIslandComesDownWhole() {
        LooseGround g = land((x, z) -> x < 5 || x > 9 || z < 5 || z > 8);
        assertEquals(5 * 4 * 3, g.at(new BlockPos(7, 20, 7)).size());
        // a corner alone holds nothing
        LooseGround corner = land((x, z) -> !(x >= 5 && x <= 8 && z >= 5 && z <= 8) && !(x > 8 && z > 8));
        assertEquals(4 * 4 * 3, corner.at(new BlockPos(6, 20, 6)).size());
        assertTrue(corner.at(new BlockPos(12, 20, 12)).isEmpty(), "the roof past the corner");
    }
}
