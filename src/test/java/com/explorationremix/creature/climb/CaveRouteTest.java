package com.explorationremix.creature.climb;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The way through the caves a Mossback works out when it has none of its own (0.38.4): found along a tunnel and round
 * a bend, none between caves that do not meet, up a shaft by its walls but never up through the air, over a step, not
 * through deep water or chunks that are not loaded, a little at a time; and the crumbs it walks by along it.
 */
class CaveRouteTest {
    /** Rock, with the open cells a test carves out (and water). */
    static final class Rock implements CaveRoute.Cells {
        final Set<Long> open = new HashSet<>(), water = new HashSet<>(), unloaded = new HashSet<>();
        boolean air;                                   // everything not carved is open instead of rock
        final Set<Long> rock = new HashSet<>();        // with air: the cells that are rock

        Rock carve(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) open.add(CaveRoute.key(x, y, z));
            return this;
        }

        Rock fill(int x0, int y0, int z0, int x1, int y1, int z1) {
            for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) rock.add(CaveRoute.key(x, y, z));
            return this;
        }

        @Override
        public byte at(int x, int y, int z) {
            long k = CaveRoute.key(x, y, z);
            if (unloaded.contains(k)) return CaveRoute.UNLOADED;
            if (water.contains(k)) {
                long up = CaveRoute.key(x, y + 1, z);
                boolean airOver = !water.contains(up) && !unloaded.contains(up) && (air ? !rock.contains(up) : open.contains(up));
                return airOver ? CaveRoute.WATER : CaveRoute.BAD;
            }
            if (air) return rock.contains(k) ? CaveRoute.SOLID : CaveRoute.OPEN;
            return open.contains(k) ? CaveRoute.OPEN : CaveRoute.SOLID;
        }

        /** Whether the 2 x 1 x 2 box at (x, y, z) is all open (or water). */
        boolean boxOpen(int x, int y, int z) {
            for (int dx = 0; dx < 2; dx++)
                for (int dz = 0; dz < 2; dz++) {
                    byte c = at(x + dx, y, z + dz);
                    if (c != CaveRoute.OPEN && c != CaveRoute.WATER) return false;
                }
            return true;
        }
    }

    static CaveRoute.Status run(CaveRoute r) {
        CaveRoute.Status s;
        int guard = 0;
        do { s = r.step(250); } while (s == CaveRoute.Status.RUNNING && ++guard < 10_000);
        return s;
    }

    /** The path's length in blocks, and that each of its steps is one block to a neighbouring open box. */
    static double checkPath(Rock rock, int[] path) {
        assertTrue(path.length >= 6, "a way of more than one box");
        double length = 0;
        for (int i = 0; i < path.length / 3; i++) {
            assertTrue(rock.boxOpen(path[3 * i], path[3 * i + 1], path[3 * i + 2]), "every box on the way is open");
            if (i > 0) {
                int d = Math.abs(path[3 * i] - path[3 * i - 3]) + Math.abs(path[3 * i + 1] - path[3 * i - 2]) + Math.abs(path[3 * i + 2] - path[3 * i - 1]);
                assertEquals(1, d, "one block a step");
                length++;
            }
        }
        return length;
    }

    @Test
    void keysRoundTrip() {
        for (int x : new int[]{-30_000_000, -1, 0, 7, 29_999_999})
            for (int y : new int[]{-784, -64, -1, 0, 319})
                for (int z : new int[]{-30_000_000, -5, 0, 12, 29_999_999}) {
                    long k = CaveRoute.key(x, y, z);
                    assertEquals(x, CaveRoute.kx(k));
                    assertEquals(y, CaveRoute.ky(k));
                    assertEquals(z, CaveRoute.kz(k));
                }
    }

    @Test
    void alongATunnelFromTheGoalBack() {
        Rock rock = new Rock().carve(0, 0, 0, 60, 1, 2);
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 0, 56, 0, 0, 2.5, 2, -64);
        assertEquals(CaveRoute.Status.FOUND, run(r));
        int[] path = r.path();
        double len = checkPath(rock, path);
        assertTrue(Math.hypot(path[0] - 56, path[2]) <= 2.5, "it starts at the goal's end");
        assertArrayEquals(new int[]{1, 0, 0}, new int[]{path[path.length - 3], path[path.length - 2], path[path.length - 1]}, "and ends where it stood");
        assertTrue(len <= 60, "straight along: " + len);
    }

    @Test
    void roundABendTheWayGoes() {
        // a U: out along x, across in z, and back along x, rock between the two arms
        Rock rock = new Rock().carve(0, 0, 0, 40, 1, 2).carve(38, 0, 0, 40, 1, 30).carve(0, 0, 28, 40, 1, 30);
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 0, 1, 0, 28, 2.0, 1, -64);
        assertEquals(CaveRoute.Status.FOUND, run(r));
        double len = checkPath(rock, r.path());
        assertTrue(len >= 90, "round by the bend, not through the rock: " + len);
    }

    @Test
    void noneBetweenCavesThatDoNotMeet() {
        Rock rock = new Rock().carve(0, 0, 0, 20, 2, 20).carve(30, 0, 0, 50, 2, 20);
        CaveRoute r = CaveRoute.toward(rock, 2, 0, 2, 40, 0, 10, 2.5, 2, -64);
        assertEquals(CaveRoute.Status.NONE, run(r));
        assertTrue(r.expanded() > 100 && r.expanded() < CaveRoute.MAX_NODES, "every box of its own cave looked at, then none left: " + r.expanded());
        assertEquals(0, r.path().length);
    }

    @Test
    void upAShaftByItsWalls() {
        // a room at the bottom, a 2 x 2 shaft up 20 blocks, a tunnel off its top
        Rock rock = new Rock().carve(0, 0, 0, 9, 2, 9).carve(4, 3, 4, 5, 22, 5).carve(4, 21, 4, 30, 22, 5);
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 1, 28, 21, 4, 2.0, 1, -64);
        assertEquals(CaveRoute.Status.FOUND, run(r));
        checkPath(rock, r.path());
    }

    @Test
    void neverUpThroughTheAir() {
        // open air over a floor, nothing to climb: a ledge in mid air is out of reach
        Rock rock = new Rock();
        rock.air = true;
        rock.fill(-60, -1, -60, 80, -1, 80).fill(20, 10, 20, 21, 10, 21);
        CaveRoute r = CaveRoute.toward(rock, 0, 0, 0, 20, 11, 20, 1.0, 0, -64);
        assertEquals(CaveRoute.Status.NONE, run(r));
        // and once there is a wall up to it, it climbs it
        rock.fill(22, 0, 20, 22, 10, 21);
        CaveRoute again = CaveRoute.toward(rock, 0, 0, 0, 20, 11, 20, 1.0, 0, -64);
        assertEquals(CaveRoute.Status.FOUND, run(again));
    }

    @Test
    void overAStepAndDownALedge() {
        // a floor that steps up a block, then drops four
        Rock rock = new Rock().carve(0, 0, 0, 10, 3, 2).carve(11, 1, 0, 20, 4, 2).carve(21, -3, 0, 30, 4, 2);
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 0, 28, -3, 0, 1.5, 0, -64);
        assertEquals(CaveRoute.Status.FOUND, run(r));
        checkPath(rock, r.path());
        CaveRoute back = CaveRoute.toward(rock, 28, -3, 0, 1, 0, 0, 1.5, 0, -64);
        assertEquals(CaveRoute.Status.FOUND, run(back), "and back up the drop by its wall");
    }

    @Test
    void notThroughDeepWaterNorUnloadedChunks() {
        Rock rock = new Rock().carve(0, 0, 0, 40, 3, 2);
        // the tunnel flooded to its roof from x 15 to 20: no way through
        for (int x = 15; x <= 20; x++) for (int y = 0; y <= 3; y++) for (int z = 0; z <= 2; z++) rock.water.add(CaveRoute.key(x, y, z));
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 0, 36, 0, 0, 2.0, 3, -64);
        assertEquals(CaveRoute.Status.NONE, run(r));
        // only its floor under water, air over it: it swims across
        rock.water.clear();
        for (int x = 15; x <= 20; x++) for (int z = 0; z <= 2; z++) rock.water.add(CaveRoute.key(x, 0, z));
        assertEquals(CaveRoute.Status.FOUND, run(CaveRoute.toward(rock, 1, 0, 0, 36, 0, 0, 2.0, 3, -64)));
        // a chunk not loaded across the tunnel: none, and it says so
        rock.water.clear();
        for (int y = 0; y <= 3; y++) for (int z = 0; z <= 2; z++) rock.unloaded.add(CaveRoute.key(18, y, z));
        CaveRoute u = CaveRoute.toward(rock, 1, 0, 0, 36, 0, 0, 2.0, 3, -64);
        assertEquals(CaveRoute.Status.NONE, run(u));
        assertTrue(u.sawUnloaded());
    }

    @Test
    void aLittleAtATime() {
        Rock rock = new Rock().carve(0, 0, 0, 200, 1, 2);
        CaveRoute r = CaveRoute.toward(rock, 1, 0, 0, 196, 0, 0, 2.0, 1, -64);
        assertEquals(CaveRoute.Status.RUNNING, r.step(20));
        assertTrue(r.expanded() >= 15 && r.expanded() <= 20, "no more than it was given: " + r.expanded());
        int steps = 1;
        while (r.step(20) == CaveRoute.Status.RUNNING) steps++;
        assertEquals(CaveRoute.Status.FOUND, r.status());
        assertTrue(steps >= 8, "spread over ticks: " + steps);
        assertEquals(r.status(), r.step(20), "done stays done");
    }

    @Test
    void crumbsAlongTheWay() {
        int[] path = new int[3 * 101];
        for (int i = 0; i <= 100; i++) path[3 * i] = i;
        int[] pts = CaveRoute.points(path, 8.0, 31);
        assertEquals(0, pts[0]);
        assertEquals(100, pts[pts.length - 3]);
        for (int i = 1; i < pts.length / 3; i++) {
            int gap = pts[3 * i] - pts[3 * i - 3];
            assertTrue(gap >= 4 && gap <= 12, "about 8 apart: " + gap);
        }
        // a long way: no more than asked for, spread evenly
        int[] longWay = new int[3 * 1001];
        for (int i = 0; i <= 1000; i++) longWay[3 * i] = i;
        int[] few = CaveRoute.points(longWay, 8.0, 31);
        assertTrue(few.length / 3 <= 31, "at most 31: " + few.length / 3);
        assertEquals(1000, few[few.length - 3]);
        for (int i = 1; i < few.length / 3; i++) assertTrue(few[3 * i] - few[3 * i - 3] <= 51, "evenly spread");
        // a way of one box, and of two
        assertArrayEquals(new int[]{5, 6, 7}, CaveRoute.points(new int[]{5, 6, 7}, 8.0, 31));
        assertArrayEquals(new int[]{5, 6, 7, 6, 6, 7}, CaveRoute.points(new int[]{5, 6, 7, 6, 6, 7}, 8.0, 31));
    }

    @Test
    void cutOffOnlyWhenItSawItAll() {
        // two rooms that do not meet: cut off, and the nearest it came is at the first room's side nearest the goal
        Rock rock = new Rock().carve(0, 0, 0, 20, 2, 20).carve(30, 0, 0, 50, 2, 20);
        CaveRoute r = CaveRoute.toward(rock, 2, 0, 2, 40, 0, 10, 2.5, 2, -64);
        assertEquals(CaveRoute.Status.NONE, run(r));
        assertTrue(r.cutOff() && !r.ranOut() && !r.sawUnloaded() && !r.sawEdge());
        double[] near = r.nearest();
        assertTrue(near[0] >= 18, "as near as its room lets it: " + near[0]);
        int[] part = r.partialPath();
        checkPath(rock, part);
        assertEquals(near[0], part[0], "the partial way starts at that nearest box");
        assertArrayEquals(new int[]{2, 0, 2}, new int[]{part[part.length - 3], part[part.length - 2], part[part.length - 1]}, "and leads back to the start");
        assertTrue(r.seenBoxes().length >= r.expanded(), "every box it looked at");
        // the same with a chunk not loaded between: not cut off, as it cannot tell
        Rock hidden = new Rock().carve(0, 0, 0, 20, 2, 20).carve(30, 0, 0, 50, 2, 20);
        for (int y = 0; y <= 2; y++) for (int z = 0; z <= 20; z++) hidden.unloaded.add(CaveRoute.key(21, y, z));
        CaveRoute u = CaveRoute.toward(hidden, 2, 0, 2, 40, 0, 10, 2.5, 2, -64);
        assertEquals(CaveRoute.Status.NONE, run(u));
        assertFalse(u.cutOff());
        // a tunnel that runs on out of where it may look: not cut off either
        Rock tunnel = new Rock().carve(-200, 0, 0, 10, 1, 2);
        CaveRoute e = CaveRoute.toward(tunnel, 5, 0, 0, 5, 0, 60, 2.0, 1, -64);
        assertEquals(CaveRoute.Status.NONE, run(e));
        assertTrue(e.sawEdge() && !e.cutOff(), "the cave goes on past the edge");
        // nor one that gave up for looking at too many
        CaveRoute many = CaveRoute.toward(rock, 2, 0, 2, 40, 0, 10, 2.5, 2, -64, 50, 1.5F);
        assertEquals(CaveRoute.Status.NONE, run(many));
        assertTrue(many.ranOut() && !many.cutOff());
    }
}
