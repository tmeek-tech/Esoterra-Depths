package com.explorationremix.world.compat;

import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import org.junit.jupiter.api.Test;

import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/** Where a piece of far land has land and where a wider one shows more ({@link PieceLand}, 0.49.9). */
class PieceLandTest {
    private static final int SURFACE = 5, HANDED_DOWN = -1;

    private static PieceLand land(IntBinaryOperator step) {
        ByteArrayList steps = new ByteArrayList();
        for (int x = 0; x < PieceLand.SIDE; x++) for (int z = 0; z < PieceLand.SIDE; z++) steps.add((byte) step.applyAsInt(x, z));
        return PieceLand.of(steps);
    }

    private static final PieceLand NONE = land((x, z) -> 0), ALL = land((x, z) -> SURFACE);

    @Test
    void anEmptyPieceGivesWayToAWiderOneWithLand() {
        for (int up = 1; up <= 7; up++) {
            assertTrue(NONE.lacks(ALL, up, 0, 0), "up " + up);
            assertTrue(NONE.lacks(ALL, up, (1 << up) - 1, 0), "up " + up);
            assertFalse(NONE.lacks(NONE, up, 0, 0), "up " + up);
            assertFalse(ALL.lacks(ALL, up, 0, 0), "up " + up);
        }
    }

    /** The wider piece's land counts only where the finer one lies in it. */
    @Test
    void onlyTheLandUnderThePieceCounts() {
        PieceLand corner = land((x, z) -> x >= 48 && z < 16 ? SURFACE : 0); // the place of the finer piece 3, 0 two steps down
        assertFalse(corner.none());
        assertTrue(NONE.none());
        for (int x = 0; x < 4; x++) for (int z = 0; z < 4; z++) {
            assertEquals(x == 3 && z == 0, NONE.lacks(corner, 2, x, z), x + " " + z);
            assertEquals(x == 3 && z == 0, corner.covers(2, x, z), x + " " + z);
        }
    }

    /** A gap one column wide is found on both sides of the test, however far apart the widths. */
    @Test
    void aSingleGapIsFound() {
        PieceLand gap = land((x, z) -> x == 63 && z == 5 ? 0 : SURFACE);
        assertFalse(gap.whole());
        assertTrue(ALL.whole());
        for (int up = 1; up <= 6; up++) assertTrue(gap.lacks(ALL, up, 0, 0), "up " + up);
        assertFalse(gap.covers(0, 0, 0));
        assertFalse(gap.covers(3, 7, 0));
        assertTrue(gap.covers(3, 7, 1));
        // the wider piece has a gap at the same place: x 63 of piece 0 is its column 31, z 5 its column 2
        PieceLand same = land((x, z) -> x == 31 && z == 2 ? 0 : SURFACE);
        assertFalse(gap.lacks(same, 1, 0, 0));
        assertTrue(gap.lacks(same, 1, 1, 0));
    }

    /** Land copied from a wider piece is land. */
    @Test
    void landHandedDownCounts() {
        assertTrue(land((x, z) -> HANDED_DOWN).whole());
    }

    @Test
    void aFineWholePieceCoversEveryPartOfItself() {
        for (int up = 0; up <= 6; up++) for (int at = 0; at < 1 << up; at++) assertTrue(ALL.covers(up, at, (1 << up) - 1 - at));
    }
}
