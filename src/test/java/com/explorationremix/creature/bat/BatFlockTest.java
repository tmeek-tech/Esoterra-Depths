package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.Roosts.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The flock a client draws: a roost hangs still; a fright sends its bats off in a wave from the threat; the stream
 * follows the colony's centre, strung out along its path and out of the rock; they circle, then hang again, each on
 * its own point.
 */
class BatFlockTest {
    /** A hall: open from x -40 to 40, y 0 to 8 (its ceiling), z -6 to 6; past x -8 a low, narrow tunnel. */
    static final BatFlock.Space HALL = (x, y, z) -> {
        if (x <= -40.0 || x >= 40.0 || y <= 0.0 || y >= 8.0 || z <= -6.0 || z >= 6.0) return false;
        return x > -8.0 || (Math.abs(z - 0.5) < 1.5 && y > 2.0 && y < 5.5);
    };
    /** The same hall without the tunnel. */
    static final BatFlock.Space OPEN_HALL = (x, y, z) -> x > -40.0 && x < 40.0 && y > 0.0 && y < 8.0 && z > -6.0 && z < 6.0;
    static final double ROOF = 8.0;
    /** Where the colony's centre sits while it roosts (BatColony: its roost point less MILL_UNDER). */
    static final double ROOSTING_Y = ROOF - 1.0 + 0.62 - 1.4;

    /** The points under the hall's ceiling round the anchor block (ax, 7, az), as the client lists them. */
    static List<Spot> ceiling(int ax, int az, long seed) {
        List<Spot> c = new ArrayList<>();
        for (int x = ax - 4; x <= ax + 4; x++)
            for (int z = Math.max(-5, az - 4); z <= Math.min(5, az + 4); z++) Roosts.face(x, 7, z, seed, c);
        return c;
    }

    /** A colony of n hanging round the anchor block (0, 7, 0), first seen roosting. */
    static BatFlock roosting(int n, long seed) {
        BatFlock f = new BatFlock(seed);
        List<Spot> c = ceiling(0, 0, seed);
        int[] took = Roosts.pick(c, 0.5, ROOF, 0.5, n, seed);
        for (int k = 0; k < n; k++) f.seat(f.add(0.5, 6.0, 0.5), c.get(took[k]));
        f.roostAt(0.5, 7.6, 0.5);
        return f;
    }

    /** Sends the flock's bats in to hang round the anchor block (ax, 7, az), as the client does once the colony lands. */
    static Spot[] settle(BatFlock f, int ax, int az, long seed) {
        List<Spot> c = ceiling(ax, az, seed);
        int[] took = Roosts.pick(c, ax + 0.5, ROOF, az + 0.5, f.size(), seed);
        Random r = new Random(seed);
        Spot[] given = new Spot[f.size()];
        for (int k = 0; k < f.size(); k++) {
            Spot s = c.get(took[k]);
            int best = -1;
            double bestD = Double.MAX_VALUE;
            for (int i = 0; i < f.size(); i++) {
                if (given[i] != null) continue;
                double d = sq(f.x(i) - s.x()) + sq(f.y(i) - s.y()) + sq(f.z(i) - s.z());
                if (d < bestD) { bestD = d; best = i; }
            }
            given[best] = s;
            f.settleOn(best, s, r.nextInt(25) + k * 2);
        }
        f.roostAt(ax + 0.5, 7.6, az + 0.5);
        return given;
    }

    static double sq(double v) { return v * v; }

    @Test
    void aRoostHangsStillButForAFewLoops() {
        BatFlock f = roosting(30, 21L);
        double[] hx = new double[30], hy = new double[30], hz = new double[30];
        for (int i = 0; i < 30; i++) { hx[i] = f.x(i); hy[i] = f.y(i); hz[i] = f.z(i); }
        int fewest = 30;
        for (int t = 0; t < 3000; t++) {
            f.step(0.5, ROOSTING_Y, 0.5, HALL);
            int hanging = 0;
            for (int i = 0; i < 30; i++) {
                if (f.hanging(i)) {
                    hanging++;
                    assertEquals(hx[i], f.x(i), 1e-9, "a hanging bat keeps its point");
                    assertEquals(hy[i], f.y(i), 1e-9);
                }
                assertTrue(HALL.open(f.x(i), f.y(i), f.z(i)) || f.hanging(i), "out of the rock on its loops");
                assertTrue(Math.sqrt(sq(f.x(i) - 0.5) + sq(f.y(i) - 7.6) + sq(f.z(i) - 0.5)) < 5.0, "its loops stay under the roost");
            }
            fewest = Math.min(fewest, hanging);
        }
        assertTrue(fewest >= 27, "never more than a few out at once: " + fewest);
    }

    @Test
    void aFrightSendsThemOffInAWaveFromTheThreat() {
        BatFlock f = roosting(30, 22L);
        double tx = 10.0, ty = 1.0, tz = 0.5;
        double[] near = new double[30];
        int[] went = new int[30];
        Arrays.fill(went, -1);
        for (int i = 0; i < 30; i++) near[i] = Math.sqrt(sq(f.x(i) - tx) + sq(f.y(i) - ty) + sq(f.z(i) - tz));
        f.flush(tx, ty, tz);
        f.formation(BatFlock.STREAM);
        for (int t = 0; t < 60; t++) {
            f.step(0.5 - 0.3 * t, 6.0, 0.5, OPEN_HALL);
            for (int i = 0; i < 30; i++) if (went[i] < 0 && f.y(i) < ROOF - Roosts.LIFT - 0.005) went[i] = t;
        }
        double nearest = Arrays.stream(near).min().orElseThrow();
        for (int i = 0; i < 30; i++) {
            assertTrue(went[i] >= 0, "every bat let go");
            if (near[i] == nearest) assertTrue(went[i] <= 2, "the nearest the threat first: " + went[i]);
        }
        assertTrue(correlation(near, went) > 0.75, "a wave across the roost from the threat: " + correlation(near, went));
        for (int i = 0; i < 30; i++) assertFalse(f.hanging(i));
    }

    @Test
    void aStrikeSendsThemAllAtOnce() {
        BatFlock f = roosting(30, 23L);
        f.burst(0.5, 3.0, 0.5);
        f.formation(BatFlock.STREAM);
        int[] went = new int[30];
        Arrays.fill(went, -1);
        for (int t = 0; t < 10; t++) {
            f.step(0.5 - 0.3 * t, 6.0, 0.5, OPEN_HALL);
            for (int i = 0; i < 30; i++) if (went[i] < 0 && f.y(i) < ROOF - Roosts.LIFT - 0.005) went[i] = t;
        }
        for (int i = 0; i < 30; i++) assertTrue(went[i] >= 0 && went[i] <= 2, "struck at, all let go at once: " + went[i]);
    }

    /** Flushes a roost of 34 and streams it 120 ticks down the hall into the tunnel; counts its bats' ticks in rock. */
    static int stream(BatFlock f, List<double[]> centres) {
        f.flush(10.0, 1.0, 0.5);
        f.formation(BatFlock.STREAM);
        int inRock = 0;
        double cx = 0.5, cy = ROOSTING_Y, cz = 0.5;
        for (int t = 0; t < 120; t++) {
            cx -= 0.3;
            cy += (3.5 - cy) * 0.08;       // down to the tunnel's height as it goes
            centres.add(new double[]{cx, cy, cz});
            f.step(cx, cy, cz, HALL);
            for (int i = 0; i < f.size(); i++) {
                if (!HALL.open(f.x(i), f.y(i), f.z(i)) && !f.hanging(i) && f.y(i) < ROOF - 0.1) inRock++;
                assertTrue(Math.abs(f.fy(i, 1.0)) <= Math.sin(BatFlock.PITCH) + 1e-9, "never head straight up or down");
                double l = Math.sqrt(sq(f.fx(i, 1.0)) + sq(f.fy(i, 1.0)) + sq(f.fz(i, 1.0)));
                assertEquals(1.0, l, 1e-6, "a heading");
            }
        }
        return inRock;
    }

    @Test
    void theStreamFollowsTheCentreAndKeepsOutOfTheRock() {
        BatFlock f = roosting(34, 24L);
        List<double[]> centres = new ArrayList<>();
        int inRock = stream(f, centres);
        assertTrue(inRock <= 34 * 120 / 200, "bat-ticks in rock: " + inRock + " of " + 34 * 120);
        double[] c = centres.get(centres.size() - 1);
        double minX = 99, maxX = -99;
        for (int i = 0; i < f.size(); i++) {
            double d = Math.sqrt(sq(f.x(i) - c[0]) + sq(f.y(i) - c[1]) + sq(f.z(i) - c[2]));
            assertTrue(d < BatFlock.STREAM_LAG * 0.3 * 1.25 + 3.0, "with the stream: " + d);
            assertTrue(f.x(i) > c[0] - 2.0, "behind the centre, not ahead of it");
            minX = Math.min(minX, f.x(i));
            maxX = Math.max(maxX, f.x(i));
        }
        assertTrue(maxX - minX > 3.0, "strung out along the path, not a ball: " + (maxX - minX));
        for (int i = 0; i < f.size(); i++) assertTrue(HALL.open(f.x(i), f.y(i), f.z(i)), "in the tunnel");
    }

    @Test
    void theyCircleAndThenHangAgain() {
        BatFlock f = roosting(30, 25L);
        f.flush(10.0, 1.0, 0.5);
        f.formation(BatFlock.STREAM);
        double cx = 0.5;
        for (int t = 0; t < 80; t++) f.step(cx -= 0.3, 5.0, 0.5, OPEN_HALL);
        // circling where the flight ended
        f.formation(BatFlock.MILL);
        for (int t = 0; t < 80; t++) f.step(cx, 5.0, 0.5, OPEN_HALL);
        for (int i = 0; i < f.size(); i++) {
            double d = Math.sqrt(sq(f.x(i) - cx) + sq(f.z(i) - 0.5));
            assertTrue(d < BatFlock.RING_MAX + 2.5, "on the wheel: " + d);
        }
        // in to a new roost, the colony's centre now at it
        int ax = (int) Math.floor(cx) + 3;
        Spot[] given = settle(f, ax, 0, 25L);
        int all = -1;
        for (int t = 0; t < 400 && all < 0; t++) {
            f.step(ax + 0.5, ROOSTING_Y, 0.5, OPEN_HALL);
            int hanging = 0;
            for (int i = 0; i < f.size(); i++) if (f.hanging(i)) hanging++;
            if (hanging == f.size()) all = t;
        }
        assertTrue(all >= 0, "all hang again");
        assertTrue(all > 40, "one after another, not at once: " + all);
        for (int i = 0; i < f.size(); i++) {
            assertEquals(given[i].x(), f.x(i), 1e-9, "each on its own point");
            assertEquals(given[i].y(), f.y(i), 1e-9);
            assertEquals(given[i].z(), f.z(i), 1e-9);
        }
    }

    @Test
    void aCalmTakeOffLetsGoOneAfterAnother() {
        BatFlock f = roosting(30, 26L);
        f.takeOff();
        f.formation(BatFlock.CRUISE);
        int[] went = new int[30];
        Arrays.fill(went, -1);
        for (int t = 0; t < 80; t++) {
            f.step(0.5 - 0.17 * t, 5.5, 0.5, OPEN_HALL);
            for (int i = 0; i < 30; i++) if (went[i] < 0 && f.y(i) < ROOF - Roosts.LIFT - 0.005) went[i] = t;
        }
        int first = Arrays.stream(went).min().orElseThrow(), last = Arrays.stream(went).max().orElseThrow();
        assertTrue(first >= 0, "all went");
        assertTrue(last - first > 20, "spread out over a while, not all at once: " + (last - first));
    }

    @Test
    void theSameSeedFliesTheSameWay() {
        BatFlock a = roosting(34, 27L), b = roosting(34, 27L);
        stream(a, new ArrayList<>());
        stream(b, new ArrayList<>());
        for (int i = 0; i < 34; i++) {
            assertEquals(a.x(i), b.x(i), 0.0);
            assertEquals(a.y(i), b.y(i), 0.0);
            assertEquals(a.z(i), b.z(i), 0.0);
        }
    }

    @Test
    void comingsAndGoings() {
        BatFlock f = new BatFlock(1L);
        for (int k = 0; k < BatFlock.MAX; k++) assertEquals(k, f.add(0, 4, 0));
        assertEquals(-1, f.add(0, 4, 0), "full");
        int lastId = f.id(BatFlock.MAX - 1);
        f.remove(3);
        assertEquals(BatFlock.MAX - 1, f.size());
        assertEquals(lastId, f.id(3), "the last took its place");
        assertEquals(f.size(), f.flying());
    }

    @Test
    void aSnatchedBatIsPulledIntoTheJawsAndGone() {
        BatFlock f = roosting(30, 31L);
        f.flush(10.0, 1.0, 0.5);
        f.formation(BatFlock.STREAM);
        double cx = 0.5;
        for (int t = 0; t < 40; t++) f.step(cx -= 0.3, 5.0, 0.5, OPEN_HALL);
        // jaws by the stream: the bat nearest them is the one taken
        double jx = f.x(7) + 1.0, jy = f.y(7) - 1.0, jz = f.z(7);
        int nearest = -1;
        double best = Double.MAX_VALUE;
        for (int i = 0; i < f.size(); i++) {
            double d = sq(f.x(i) - jx) + sq(f.y(i) - jy) + sq(f.z(i) - jz);
            if (d < best) { best = d; nearest = i; }
        }
        int id = f.id(nearest);
        assertEquals(nearest, f.snatch(jx, jy, jz));
        assertEquals(1, f.snatched());
        f.burst(jx, jy, jz);                     // the snap bursts the stream: the snatched one stays snatched
        assertEquals(1, f.snatched());
        double before = Math.sqrt(best);
        f.step(cx -= 0.3, 5.0, 0.5, OPEN_HALL);
        int at = -1;
        for (int i = 0; i < f.size(); i++) if (f.id(i) == id) at = i;
        assertTrue(at >= 0);
        double after = Math.sqrt(sq(f.x(at) - jx) + sq(f.y(at) - jy) + sq(f.z(at) - jz));
        assertTrue(after < before * 0.7, "pulled in: " + before + " to " + after);
        for (int t = 0; t < BatFlock.SNATCH_TICKS; t++) f.step(cx -= 0.3, 5.0, 0.5, OPEN_HALL);
        assertEquals(29, f.size(), "gone into the jaws");
        assertEquals(0, f.snatched());
        for (int i = 0; i < f.size(); i++) assertNotEquals(id, f.id(i), "that one, not another");
    }

    @Test
    void outAcrossTheSkyTheyFlyApartEachItsOwnWay() {
        BatFlock f = roosting(30, 32L);
        f.takeOff();
        f.formation(BatFlock.EMERGE);
        double cx = 0.5;
        for (int t = 0; t < 120; t++) f.step(cx += 0.25, 5.0, 0.5, BatFlock.ANYWHERE);
        double[] box = new double[6];
        assertTrue(f.bounds(box));
        double before = Math.hypot(box[3] - box[0], box[5] - box[2]);
        f.disperse();
        f.formation(BatFlock.EMERGE);            // the colony's flight no longer steers them
        assertEquals(BatFlock.DISPERSE, f.formation());
        double y0 = 0.0;
        for (int i = 0; i < f.size(); i++) y0 += f.y(i);
        for (int t = 0; t < 80; t++) f.step(cx, 5.0, 0.5, BatFlock.ANYWHERE);
        f.bounds(box);
        double spread = Math.hypot(box[3] - box[0], box[5] - box[2]);
        assertTrue(spread > before + 20.0, "spread out across the sky: " + before + " to " + spread);
        double y1 = 0.0;
        for (int i = 0; i < f.size(); i++) y1 += f.y(i);
        assertTrue(y1 / f.size() > y0 / f.size() + 4.0, "climbing as they go");
    }

    @Test
    void outToTheSkyTheRibbonIsLongerThanAFrightsStream() {
        double[] len = new double[2];
        byte[] ways = {BatFlock.STREAM, BatFlock.EMERGE};
        for (int k = 0; k < 2; k++) {
            BatFlock f = roosting(34, 33L);
            f.takeOff();
            f.formation(ways[k]);
            double cx = 0.5;
            for (int t = 0; t < 140; t++) f.step(cx += 0.25, 5.0, 0.5, BatFlock.ANYWHERE);
            double[] box = new double[6];
            f.bounds(box);
            len[k] = box[3] - box[0];
        }
        assertTrue(len[1] > len[0] * 1.8, "the evening's ribbon: " + len[1] + " against " + len[0]);
    }

    /** 0.38.8 (Taran: "Have bats chitter while flying"): a hanging roost has no bat in the air to chitter from. */
    @Test
    void aHangingRoostHasNoneInTheAirToChitter() {
        BatFlock f = roosting(30, 41L);
        assertEquals(-1, f.inTheAirNear(0.5, 4.0, 0.5, 12.0, 0.5));
        assertFalse(f.onlyLoops(), "none out on a loop yet");
    }

    /** Streaming off from a fright, one of the bats near the listener chitters, from where it flies. */
    @Test
    void aBatInTheAirNearTheListenerChitters() {
        BatFlock f = roosting(30, 42L);
        f.flush(10.0, 1.0, 0.5);
        f.formation(BatFlock.STREAM);
        for (int t = 0; t < 30; t++) f.step(0.5 - 0.3 * t, 6.0, 0.5, OPEN_HALL);
        double ex = f.x(0), ey = f.y(0) - 2.0, ez = f.z(0);
        java.util.Set<Integer> picked = new java.util.HashSet<>();
        for (double roll = 0.0; roll < 1.0; roll += 0.01) {
            int i = f.inTheAirNear(ex, ey, ez, 12.0, roll);
            assertTrue(i >= 0, "a bat in the air close by");
            assertFalse(f.hanging(i), "not a hanging one");
            assertTrue(Math.sqrt(sq(f.x(i) - ex) + sq(f.y(i) - ey) + sq(f.z(i) - ez)) <= 12.0, "within reach of the ear");
            picked.add(i);
        }
        assertTrue(picked.size() > 5, "not always the same bat: " + picked.size());
        assertEquals(f.inTheAirNear(ex, ey, ez, 12.0, 1.0), f.inTheAirNear(ex, ey, ez, 12.0, 0.9999), "a roll of 1 picks the last");
        assertEquals(-1, f.inTheAirNear(ex + 200.0, ey, ez, 12.0, 0.5), "none from far off");
        assertFalse(f.onlyLoops(), "streaming, not looping");
    }

    /** A hanging roost's few bats out on their loops, and only they, count as loops. */
    @Test
    void aRoostsLoopsAreOnlyLoops() {
        BatFlock f = roosting(30, 43L);
        int looping = 0;
        for (int t = 0; t < 3000; t++) {
            f.step(0.5, ROOSTING_Y, 0.5, HALL);
            boolean out = false, other = false;
            for (int i = 0; i < f.size(); i++) {
                if (f.mode(i) == BatFlock.SORTIE) out = true;
                else if (!f.hanging(i) && f.mode(i) != BatFlock.SNATCHED) other = true;
            }
            assertEquals(out && !other, f.onlyLoops(), "tick " + t);
            if (f.onlyLoops()) looping++;
        }
        assertTrue(looping > 0, "now and then a bat goes out on a loop");
    }

    /** Fleeing, they chitter most; circling less; flying on their way, or out on loops, least. */
    @Test
    void theyChitterMostFleeingAFright() {
        byte[] busiestFirst = {BatFlock.STREAM, BatFlock.EMERGE, BatFlock.MILL, BatFlock.CRUISE};
        double last = 0;
        for (byte way : busiestFirst) {
            int lo = BatFlock.chitterGap(way, 0.0), hi = BatFlock.chitterGap(way, 0.999999);
            assertTrue(lo > 0 && lo < hi, "a range of gaps: " + way);
            assertEquals(hi, BatFlock.chitterGap(way, 1.0), "a roll of 1 is the longest gap");
            double mean = 0;
            for (int k = 0; k < 1000; k++) {
                int g = BatFlock.chitterGap(way, k / 1000.0);
                assertTrue(g >= lo && g <= hi);
                mean += g / 1000.0;
            }
            assertTrue(mean > last, "calmer than the formation before it: " + way + " " + mean);
            last = mean;
        }
        // a stream pours past chattering, under a second between chitters; a calm flight about every 3.5 seconds
        assertTrue(BatFlock.chitterGap(BatFlock.STREAM, 0.5) <= 20 && BatFlock.chitterGap(BatFlock.CRUISE, 0.5) >= 60);
        assertEquals(BatFlock.chitterGap(BatFlock.CRUISE, 0.5), BatFlock.chitterGap(BatFlock.DISPERSE, 0.5), "any other flight is calm");
    }

    /** Pearson's correlation of two series. */
    static double correlation(double[] a, int[] b) {
        int n = a.length;
        double ma = 0, mb = 0;
        for (int i = 0; i < n; i++) { ma += a[i]; mb += b[i]; }
        ma /= n; mb /= n;
        double sab = 0, saa = 0, sbb = 0;
        for (int i = 0; i < n; i++) {
            sab += (a[i] - ma) * (b[i] - mb);
            saa += sq(a[i] - ma);
            sbb += sq(b[i] - mb);
        }
        return sab / Math.sqrt(saa * sbb);
    }
}
