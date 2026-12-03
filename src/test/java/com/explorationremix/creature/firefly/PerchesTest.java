package com.explorationremix.creature.firefly;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Where landed fireflies sit: points on real faces, spread over a patch round the anchor, never out of reach. */
class PerchesTest {

    /** The floor faces of a square of open blocks at y 64, (2r + 1) blocks across round (0, 64, 0). */
    private static List<Perches.Spot> floor(int r, long seed) {
        List<Perches.Spot> out = new ArrayList<>();
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++) Perches.face(x, 64, z, 0, -1, 0, seed, out);
        return out;
    }

    private static double dist(Perches.Spot a, Perches.Spot b) {
        return Math.sqrt(a.dist2(b.x(), b.y(), b.z()));
    }

    @Test
    void aFaceGivesFourPointsOnItJustOffTheRock() {
        // the open block (3, 10, -2); its rock is the wall to the east (+x)
        List<Perches.Spot> out = new ArrayList<>();
        Perches.face(3, 10, -2, 1, 0, 0, 77, out);
        assertEquals(4, out.size());
        for (Perches.Spot s : out) {
            assertEquals(4.0 - Perches.LIFT, s.x(), 1.0E-9, "on the face, lifted off it into the open block");
            assertTrue(s.y() > 10.1 && s.y() < 10.9, "inside the face, not at its edge: y " + s.y());
            assertTrue(s.z() > -1.9 && s.z() < -1.1, "inside the face, not at its edge: z " + s.z());
            assertEquals(-1.0, s.nx());
            assertEquals(0.0, s.ny());
            assertEquals(0.0, s.nz());
        }
        for (int i = 0; i < 4; i++)
            for (int j = i + 1; j < 4; j++) assertTrue(dist(out.get(i), out.get(j)) > 0.25, "spread over the face");
        // a floor and a ceiling
        out.clear();
        Perches.face(0, 64, 0, 0, -1, 0, 1, out);
        Perches.face(0, 64, 0, 0, 1, 0, 1, out);
        for (int i = 0; i < 4; i++) {
            assertEquals(64.0 + Perches.LIFT, out.get(i).y(), 1.0E-9);
            assertEquals(1.0, out.get(i).ny());
        }
        for (int i = 4; i < 8; i++) {
            assertEquals(65.0 - Perches.LIFT, out.get(i).y(), 1.0E-9);
            assertEquals(-1.0, out.get(i).ny());
        }
    }

    @Test
    void theSwarmSpreadsOverAPatchRoundTheAnchor() {
        for (long seed : new long[]{0, 3, 99, -12345}) {
            List<Perches.Spot> spots = floor(3, seed);
            int n = 24;
            int[] pick = Perches.pick(spots, 0.5, 64.25, 0.5, n, seed);
            assertEquals(n, pick.length);
            Set<Integer> distinct = new HashSet<>();
            double mean = 0;
            for (int k : pick) {
                assertTrue(distinct.add(k), "two fireflies on one point");
                double d = Math.sqrt(spots.get(k).dist2(0.5, 64.25, 0.5));
                assertTrue(d <= Perches.reach(n), "out of reach: " + d);
                mean += d / n;
            }
            for (int i = 0; i < n; i++)
                for (int j = i + 1; j < n; j++)
                    assertTrue(dist(spots.get(pick[i]), spots.get(pick[j])) > 0.3 * Flock.SPREAD, "seed " + seed + ": two fireflies heaped together");
            // nearer the anchor than the faces round it are on the whole: a patch, not scattered to the edges
            double all = 0;
            int usable = 0;
            for (Perches.Spot s : spots) {
                double d = Math.sqrt(s.dist2(0.5, 64.25, 0.5));
                if (d <= Perches.reach(n)) { all += d; usable++; }
            }
            assertTrue(mean < all / usable, "mean " + mean + " against " + all / usable);
        }
    }

    @Test
    void aBigSwarmSettlesOverAWiderPatchAsThicklyAsASmallOne() {
        assertEquals(Perches.REACH, Perches.reach(8), 1.0E-12, "a small swarm keeps the old patch");
        assertTrue(Perches.reach(160) > Perches.reach(45) && Perches.reach(45) > Perches.reach(16));
        assertTrue(Perches.reach(Flock.MAX) <= Perches.MAX_REACH);
        // a floor wide enough that neither patch meets its edge
        List<Perches.Spot> spots = floor((int) Math.ceil(7 * Flock.SPREAD), 4);
        double[] mean = new double[2], apart = new double[2];
        int[] sizes = {24, 140};
        for (int k = 0; k < 2; k++) {
            int n = sizes[k];
            int[] pick = Perches.pick(spots, 0.5, 64.25, 0.5, n, 4);
            assertEquals(n, pick.length);
            Set<Integer> distinct = new HashSet<>();
            for (int s : pick) {
                assertTrue(distinct.add(s), n + ": two fireflies on one point");
                mean[k] += Math.sqrt(spots.get(s).dist2(0.5, 64.25, 0.5)) / n;
                double nearest = Double.MAX_VALUE;
                for (int t : pick) if (t != s) nearest = Math.min(nearest, dist(spots.get(s), spots.get(t)));
                apart[k] += nearest / n;
            }
        }
        // as thick: the patch's area grows with the swarm, so its mean distance by the square root
        double ratio = mean[1] / mean[0], wanted = Math.sqrt(140.0 / 24.0);
        assertTrue(ratio > wanted * 0.7 && ratio < wanted * 1.3, "patch widths " + mean[0] + " and " + mean[1]);
        assertTrue(apart[1] > apart[0] * 0.95, "no thicker: nearest neighbour " + apart[0] + " for 24, " + apart[1] + " for 140");
    }

    @Test
    void theySitAboutABlockApart() {
        // twice as far apart as before 0.37.5, when they sat about half a block apart
        List<Perches.Spot> spots = floor(12, 6);
        for (int n : new int[]{16, 45, 140}) {
            int[] pick = Perches.pick(spots, 0.5, 64.25, 0.5, n, 6);
            double apart = 0;
            for (int s : pick) {
                double nearest = Double.MAX_VALUE;
                for (int t : pick) if (t != s) nearest = Math.min(nearest, dist(spots.get(s), spots.get(t)));
                apart += nearest / n;
            }
            assertTrue(apart > 0.95 && apart < 1.3, n + ": nearest neighbour " + apart + " off on average");
        }
    }

    @Test
    void besideAnotherSwarmTheySpreadIntoItsGaps() {
        // a swarm of 45 sits round (0.5, 64.25, 0.5); another of 45 lands with its anchor five blocks east, so the
        // patches overlap
        List<Perches.Spot> spots = floor(14, 3);
        int[] first = Perches.pick(spots, 0.5, 64.25, 0.5, 45, 3);
        List<double[]> sitting = new ArrayList<>();
        for (int k : first) sitting.add(new double[]{spots.get(k).x(), spots.get(k).y(), spots.get(k).z()});
        int[] alone = Perches.pick(spots, 5.5, 64.25, 0.5, 45, 4);
        int[] beside = Perches.pick(spots, 5.5, 64.25, 0.5, 45, 4, sitting);
        assertEquals(45, beside.length);
        double closeAlone = 0, closeBeside = 0;
        for (int k = 0; k < 45; k++) {
            double a = Double.MAX_VALUE, b = Double.MAX_VALUE;
            for (double[] o : sitting) {
                a = Math.min(a, Math.sqrt(spots.get(alone[k]).dist2(o[0], o[1], o[2])));
                b = Math.min(b, Math.sqrt(spots.get(beside[k]).dist2(o[0], o[1], o[2])));
            }
            if (a < 0.5 * Flock.SPREAD) closeAlone++;
            if (b < 0.5 * Flock.SPREAD) closeBeside++;
            assertTrue(b > 0.3 * Flock.SPREAD, "one sits right on top of the other swarm's: " + b + " off");
        }
        assertTrue(closeAlone > 5, "the test's patches overlap: " + closeAlone + " close without looking");
        assertTrue(closeBeside < closeAlone / 4, "into the gaps: " + closeBeside + " close to the other swarm's, " + closeAlone + " without looking");
        // still its own patch round its own anchor
        double mean = 0;
        for (int k : beside) mean += Math.sqrt(spots.get(k).dist2(5.5, 64.25, 0.5)) / 45;
        assertTrue(mean < Perches.reach(45) * 0.75, "round its own anchor: " + mean);
    }

    @Test
    void theFirstSitsNearestTheAnchor() {
        List<Perches.Spot> spots = floor(2, 5);
        int[] pick = Perches.pick(spots, 1.2, 64.25, -0.7, 8, 5);
        double first = Math.sqrt(spots.get(pick[0]).dist2(1.2, 64.25, -0.7));
        for (Perches.Spot s : spots) assertTrue(first <= Math.sqrt(s.dist2(1.2, 64.25, -0.7)) + 0.05, "a nearer point was left");
    }

    @Test
    void pointsOutOfReachAreNeverChosen() {
        List<Perches.Spot> spots = floor(6, 1);
        int[] pick = Perches.pick(spots, 0.5, 64.25, 0.5, 32, 1);
        for (int k : pick) assertTrue(Math.sqrt(spots.get(k).dist2(0.5, 64.25, 0.5)) <= Perches.reach(32));
        // a lone ledge far off gives nothing
        List<Perches.Spot> far = new ArrayList<>();
        Perches.face(10, 64, 10, 0, -1, 0, 1, far);
        assertEquals(0, Perches.pick(far, 0.5, 64.25, 0.5, 8, 1).length);
        assertEquals(0, Perches.pick(new ArrayList<>(), 0.5, 64.25, 0.5, 8, 1).length);
    }

    @Test
    void withTooFewPointsTheyDoubleUp() {
        List<Perches.Spot> one = new ArrayList<>();
        Perches.face(0, 64, 0, 0, -1, 0, 2, one);          // four points
        int[] pick = Perches.pick(one, 0.5, 64.25, 0.5, 10, 2);
        assertEquals(10, pick.length, "every firefly gets a point");
        Set<Integer> distinct = new HashSet<>();
        for (int k : pick) distinct.add(k);
        assertEquals(4, distinct.size(), "all four used before any is used twice");
        for (int i = 0; i < 4; i++) assertEquals(pick[i], pick[i + 4], "then round again in the same order");
    }

    @Test
    void theSameSeedGivesTheSamePatch() {
        List<Perches.Spot> a = floor(3, 8), b = floor(3, 8);
        assertArrayEquals(Perches.pick(a, 0.5, 64.25, 0.5, 20, 8), Perches.pick(b, 0.5, 64.25, 0.5, 20, 8));
    }
}
