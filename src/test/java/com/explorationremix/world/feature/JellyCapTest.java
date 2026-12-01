package com.explorationremix.world.feature;

import com.explorationremix.block.JellyfishCapBlock;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The jellyfish caps' shape (0.30.6, Taran, 2026-12-01: "Can you make the glowing jellyfish caps?"; cards: 3 to 7
 * across, strands 2 to 8 blocks and longest in the middle): round, domed to a crown in the middle and thin all round the
 * rim, built of the cap block's four parts, and its strands longest under the middle.
 */
class JellyCapTest {
    private static final double[] PUFFS = {0.85, 1.0, 1.15};

    private static Map<Long, JellyCap.Cell> byColumn(List<JellyCap.Cell> cells) {
        Map<Long, JellyCap.Cell> m = new HashMap<>();
        for (JellyCap.Cell c : cells) assertNull(m.put(key(c.dx(), c.dz()), c), "a column twice: " + c);
        return m;
    }

    private static long key(int dx, int dz) { return ((long) dx << 32) ^ (dz & 0xffffffffL); }

    /** A round disc of columns: a plus for the smallest, then rounder and rounder. */
    @Test
    void capsAreRound() {
        int[] columns = {5, 12, 21, 32, 37};
        for (int w = 3; w <= 7; w++) {
            List<JellyCap.Cell> cells = JellyCap.cells(w, 1.0);
            assertEquals(columns[w - 3], cells.size(), "columns of a cap " + w + " across");
            Map<Long, JellyCap.Cell> m = byColumn(cells);
            // as wide as it should be, along both axes, and the same turned a quarter or mirrored (about its middle)
            int lo = -(w / 2), hi = (w - 1) / 2;
            for (JellyCap.Cell c : cells) {
                assertTrue(c.dx() >= lo && c.dx() <= hi && c.dz() >= lo && c.dz() <= hi, "inside its square: " + c);
                int mx = lo + hi - c.dx(), mz = lo + hi - c.dz();
                assertTrue(m.containsKey(key(mx, c.dz())) && m.containsKey(key(c.dx(), mz)) && m.containsKey(key(c.dz(), c.dx())),
                        "symmetric, width " + w + ": " + c);
            }
            for (int d = lo; d <= hi; d++) {
                assertTrue(m.containsKey(key(d, 0)) && m.containsKey(key(0, d)), "full width through its middle, width " + w);
            }
        }
    }

    /**
     * Thickest in the middle, never thicker further out, two blocks at most, and half a block (the rim) all round its
     * edge; the smallest caps are one block thick in the middle, the others have a dome over it (but a flat 4 wide).
     */
    @Test
    void domedToTheCrownThinAtTheRim() {
        for (int w = 3; w <= 7; w++) {
            for (double puff : PUFFS) {
                List<JellyCap.Cell> cells = JellyCap.cells(w, puff);
                Map<Long, JellyCap.Cell> m = byColumn(cells);
                int most = 0;
                for (JellyCap.Cell a : cells) {
                    assertTrue(a.halves() >= 1 && a.halves() <= 4, "1 to 4 half blocks: " + a);
                    most = Math.max(most, a.halves());
                    for (JellyCap.Cell b : cells) {
                        if (a.t() < b.t() - 1e-9) assertTrue(a.halves() >= b.halves(), "width " + w + ", puff " + puff + ": " + a + " under " + b);
                    }
                    boolean edge = !m.containsKey(key(a.dx() + 1, a.dz())) || !m.containsKey(key(a.dx() - 1, a.dz()))
                            || !m.containsKey(key(a.dx(), a.dz() + 1)) || !m.containsKey(key(a.dx(), a.dz() - 1));
                    if (edge) assertEquals(1, a.halves(), "the rim is half a block, width " + w + ", puff " + puff + ": " + a);
                    else assertTrue(a.halves() >= 2, "inside the rim a whole block or more, width " + w + ": " + a);
                }
                if (w == 3) assertEquals(2, most, "the smallest is one block thick in the middle (puff " + puff + ")");
                // (a flat 4 wide, one block thick in the middle with a thin rim, is the one cap without a dome)
                if (w >= 5 || w == 4 && puff >= 1) assertTrue(most >= 3, "a dome over the middle, width " + w + ", puff " + puff);
                if (w >= 6 && puff >= 1) assertEquals(4, most, "two blocks at the crown, width " + w);
            }
        }
    }

    /** Each column's thickness maps to the block's parts: the underside's and, over it, the dome's. */
    @Test
    void thicknessesMakeTheParts() {
        assertEquals(JellyfishCapBlock.Part.RIM, JellyfishCapBlock.Part.of(1, 0));
        assertNull(JellyfishCapBlock.Part.of(1, 1));
        assertEquals(JellyfishCapBlock.Part.BODY, JellyfishCapBlock.Part.of(2, 0));
        assertNull(JellyfishCapBlock.Part.of(2, 1));
        assertEquals(JellyfishCapBlock.Part.BODY, JellyfishCapBlock.Part.of(3, 0));
        assertEquals(JellyfishCapBlock.Part.DOME_RIM, JellyfishCapBlock.Part.of(3, 1));
        assertEquals(JellyfishCapBlock.Part.BODY, JellyfishCapBlock.Part.of(4, 0));
        assertEquals(JellyfishCapBlock.Part.DOME, JellyfishCapBlock.Part.of(4, 1));
        for (JellyfishCapBlock.Part p : JellyfishCapBlock.Part.values()) {
            assertEquals(p == JellyfishCapBlock.Part.RIM || p == JellyfishCapBlock.Part.BODY, p.underside(), p + " glows under");
        }
    }

    /** Strands 2 to 8 blocks: width + 1 under the middle, 2 at the rim, never longer further out, a block either way at random. */
    @Test
    void strandsLongestInTheMiddle() {
        for (int w = 3; w <= 7; w++) {
            assertEquals(w + 1, JellyCap.strand(w, 0, 0), "under the middle, width " + w);
            assertEquals(JellyCap.MIN_STRAND, JellyCap.strand(w, 1, 0), "at the rim, width " + w);
            int last = Integer.MAX_VALUE;
            for (double t = 0; t <= 1.0001; t += 0.05) {
                int s = JellyCap.strand(w, t, 0);
                assertTrue(s <= last, "never longer further out, width " + w + " at " + t);
                last = s;
                for (int j = -1; j <= 1; j++) {
                    int sj = JellyCap.strand(w, t, j);
                    assertTrue(sj >= 2 && sj <= 8, "2 to 8 blocks");
                    assertTrue(Math.abs(sj - s) <= 1, "a block either way at most");
                }
            }
        }
        assertEquals(8, JellyCap.maxStrand(7));
        assertEquals(4, JellyCap.maxStrand(3));
    }
}
