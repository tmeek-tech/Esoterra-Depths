package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.Roosts.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.explorationremix.creature.bat.Roosts.*;
import static org.junit.jupiter.api.Assertions.*;

/** Where a roosting colony's bats hang: packed close in a patch round the anchor, on real ceiling, never too far. */
class RoostsTest {
    /** The faces of a flat ceiling at y = 9 over the open blocks (x, 8, z), |x|, |z| up to r round (0, 0). */
    static List<Spot> flat(int r, long seed) {
        List<Spot> c = new ArrayList<>();
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) face(x, 8, z, seed, c);
        return c;
    }

    @Test
    void aFaceGivesNinePointsUnderIt() {
        List<Spot> out = new ArrayList<>();
        face(3, 10, -5, 42L, out);
        assertEquals(9, out.size());
        for (Spot s : out) {
            assertEquals(11.0 - LIFT, s.y(), 1e-9, "the feet just under the rock");
            assertTrue(s.x() > 3.0 && s.x() < 4.0 && s.z() > -5.0 && s.z() < -4.0, "on the face: " + s);
            assertTrue(s.yaw() >= 0.0 && s.yaw() < Math.PI * 2.0);
        }
        List<Spot> again = new ArrayList<>();
        face(3, 10, -5, 42L, again);
        assertEquals(out, again, "the same seed, the same points");
        List<Spot> other = new ArrayList<>();
        face(3, 10, -5, 43L, other);
        assertNotEquals(out, other, "another colony, its own");
    }

    @Test
    void aColonyHangsPackedRoundItsAnchor() {
        List<Spot> c = flat(4, 7L);
        double ax = 0.5, ay = 9.0, az = 0.5;
        int[] took = pick(c, ax, ay, az, 30, 11L);
        assertEquals(30, took.length);
        Set<Integer> distinct = new HashSet<>();
        for (int i : took) distinct.add(i);
        assertEquals(30, distinct.size(), "with ceiling enough, a point each");
        double far = 0.0;
        for (int k = 0; k < took.length; k++) {
            Spot s = c.get(took[k]);
            double d = Math.sqrt(s.dist2(ax, ay, az));
            assertTrue(d <= REACH, "within reach");
            far = Math.max(far, d);
            for (int j = 0; j < k; j++)
                assertTrue(Math.sqrt(c.get(took[j]).dist2(s.x(), s.y(), s.z())) >= SPACING - 1e-9, "kept apart");
        }
        assertTrue(far <= BatRules.patchExtent(30) + 0.5, "a patch, not spread over the ceiling: " + far);
        assertTrue(Math.sqrt(c.get(took[0]).dist2(ax, ay, az)) < 0.6, "the first nearest the middle");
    }

    @Test
    void aPatchIsRoundNotALine() {
        List<Spot> c = flat(4, 9L);
        int[] took = pick(c, 0.5, 9.0, 0.5, 30, 3L);
        double minX = 99, maxX = -99, minZ = 99, maxZ = -99;
        for (int i : took) {
            minX = Math.min(minX, c.get(i).x()); maxX = Math.max(maxX, c.get(i).x());
            minZ = Math.min(minZ, c.get(i).z()); maxZ = Math.max(maxZ, c.get(i).z());
        }
        double w = maxX - minX, d = maxZ - minZ;
        assertTrue(Math.max(w, d) / Math.min(w, d) < 1.6, "about as wide as long: " + w + " by " + d);
    }

    @Test
    void tooLittleCeilingPacksThemCloserThenShares() {
        List<Spot> one = new ArrayList<>();
        face(0, 8, 0, 5L, one);
        int[] nine = pick(one, 0.5, 9.0, 0.5, 9, 1L);
        assertEquals(9, new HashSet<>(Arrays.stream(nine).boxed().toList()).size(), "packed closer, all nine used");
        int[] twenty = pick(one, 0.5, 9.0, 0.5, 20, 1L);
        assertEquals(20, twenty.length, "a point for every bat, shared");
        for (int i : twenty) assertTrue(i >= 0 && i < 9);
        assertEquals(0, pick(new ArrayList<>(), 0.5, 9.0, 0.5, 20, 1L).length, "no ceiling, nowhere to hang");
        assertEquals(0, pick(one, 0.5, 9.0, 0.5, 0, 1L).length);
    }

    @Test
    void pointsBeyondReachAreNeverTaken() {
        List<Spot> c = new ArrayList<>();
        face(6, 8, 0, 5L, c);              // a face more than REACH off
        assertEquals(0, pick(c, 0.5, 9.0, 0.5, 10, 1L).length);
        face(0, 8, 0, 5L, c);              // and one under the anchor
        for (int i : pick(c, 0.5, 9.0, 0.5, 30, 1L)) assertTrue(i >= 9, "only the near face's points");
    }

    @Test
    void theSameColonyHangsTheSameWay() {
        List<Spot> c = flat(3, 7L);
        assertArrayEquals(pick(c, 0.5, 9.0, 0.5, 30, 11L), pick(c, 0.5, 9.0, 0.5, 30, 11L));
    }
}
