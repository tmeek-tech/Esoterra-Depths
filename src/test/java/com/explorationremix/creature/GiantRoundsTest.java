package com.explorationremix.creature;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The giant Skein's rounds about its rift (0.38.5): each leg follows the wall at its height, the rock on the side it
 * keeps, the way it already heads; round a narrow end it crosses to the far wall, round a broad one it follows the wall;
 * leg after leg it goes round the whole hall a switchback rift makes, never turning back; a node inside the circle it
 * turns in is let pass.
 */
class GiantRoundsTest {
    /** Open ground where the test says, rock everywhere else (and beyond 400 blocks every way). */
    private interface Shape { boolean open(double x, double z); }

    private static GiantRounds.Open of(Shape s) {
        return (x, z) -> Math.abs(x) < 400 && Math.abs(z) < 400 && s.open(x + 0.5, z + 0.5);
    }

    private static boolean byRock(GiantRounds.Open o, double[] p) {
        int x = (int) Math.floor(p[0]), z = (int) Math.floor(p[1]);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) if (!o.at(x + dx, z + dz)) return true;
        return false;
    }

    @Test
    void aBridgeItTakesLeadsOnNeverBack() {
        // heading east from (0, 0): over a bridge across its hall, a little on, it goes
        assertTrue(GiantRounds.leadsOn(new double[][]{{2, -10}, {2, 0}, {3, 10}, {4, 20}}, 0, 0, 1, 0));
        assertTrue(GiantRounds.leadsOn(new double[][]{{-5, 8}, {-4, 30}}, 0, 0, 1, 0), "a little back, to get onto it");
        // the ledge path's crossing running back along its hall it never takes, nor one it would go back to set out on
        assertFalse(GiantRounds.leadsOn(new double[][]{{-2, -10}, {-20, -5}, {-40, 0}}, 0, 0, 1, 0));
        assertFalse(GiantRounds.leadsOn(new double[][]{{-10, 0}, {20, 0}}, 0, 0, 1, 0));
        assertTrue(GiantRounds.leadsOn(new double[][]{{-40, 0}}, 0, 0, 0, 0), "with no heading, any will do");
    }

    @Test
    void alongAWallItKeepsTheRockOnItsSideTheWayItHeads() {
        // a wall to the south (rock from z 10 on)
        GiantRounds.Open o = of((x, z) -> z < 10);
        double[][] right = GiantRounds.alongWall(o, 0.5, 5.5, 1, 0, 1, 30);
        assertNotNull(right);
        // from the nearest column by the rock, on east with the rock on its right (south)
        assertArrayEquals(new double[]{0.5, 9.5}, right[0], 1e-9);
        for (int k = 1; k < right.length; k++) {
            assertEquals(right[k - 1][0] + 1.0, right[k][0], 1e-9);
            assertEquals(9.5, right[k][1], 1e-9);
        }
        assertEquals(30.5, right[right.length - 1][0], 1e-9);
        assertFalse(GiantRounds.goesBack(right, 1, 0));
        // no wall on its left: none to keep there
        assertNull(GiantRounds.alongWall(o, 0.5, 5.5, 1, 0, -1, 30));
        // heading west, the wall is on its left, and on west it goes
        double[][] west = GiantRounds.alongWall(o, 0.5, 5.5, -1, 0, -1, 30);
        assertTrue(west[west.length - 1][0] < -25.0);
        assertTrue(GiantRounds.onward(west, -1, 0) > 0.9);
        // with no heading, the nearest wall either way round: this way round goes west
        double[][] any = GiantRounds.alongWall(o, 0.5, 5.5, 0, 0, -1, 30);
        assertArrayEquals(new double[]{0.5, 9.5}, any[0], 1e-9);
        assertTrue(GiantRounds.goesBack(any, 1, 0));
        assertFalse(GiantRounds.goesBack(any, 0, 0), "with no heading, any way round will do");
        // a leg ends the first column its length off, straight
        int[] leg = GiantRounds.leg(right, 12.0, o);
        assertEquals(-1, leg[1]);
        assertEquals(12.5, right[leg[0]][0], 1e-9);
    }

    @Test
    void aRockOnItsOtherSideNeverTurnsItBack() {
        // a run 20 across (z 0 to 19) with a pillar 2 across in it (x -1 to 0, z 11 to 12), between it and the run's north
        // wall: heading east, the rock on its right (the run's south wall), the pillar on its left, nearer
        GiantRounds.Open o = of((x, z) -> z >= 0 && z < 20 && !(x >= -1 && x <= 1 && z >= 11 && z <= 13));
        double[][] w = GiantRounds.alongWall(o, 0.5, 15.5, 1, 0, 1, 40);
        assertNotNull(w);
        assertTrue(w[0][1] > 18.0, "from the wall on its right, not the pillar on its left: " + w[0][0] + " " + w[0][1]);
        assertTrue(GiantRounds.onward(w, 1, 0) > 0.9);
        assertTrue(w[w.length - 1][0] > 30.0, "on east along it");
        // a pillar is no wall: the rock on its left, it looks on past it (to the north wall, out of its reach here)
        assertNull(GiantRounds.alongWall(o, 0.5, 15.5, 1, 0, -1, 40));
        assertNotNull(GiantRounds.alongWall(o, 0.5, 9.5, 1, 0, -1, 40), "nearer the north wall, that one");
        // with the far wall nearer on its other side where the run narrows (a wall 3 deep), the same: its own side's wall
        GiantRounds.Open n = of((x, z) -> z >= 0 && z < 20 && !(x >= -10 && x <= 10 && z >= 11));
        double[][] r = GiantRounds.alongWall(n, 0.5, 9.5, 1, 0, -1, 40);
        assertNotNull(r);
        assertTrue(r[0][1] < 1.0, "from the north wall: " + r[0][1]);
        assertFalse(GiantRounds.goesBack(r, 1, 0));
    }

    @Test
    void aRockStandingFreeInTheHallIsNoWallToIt() {
        // a run 22 across (z 0 to 21) with a ridge standing free in it (x -60 to 60, z 6 to 9: the top of the rock
        // between two trenches), 4 thick and far longer round than it looks ahead along a wall; heading east by its
        // south side, the rock it keeps on its left
        GiantRounds.Open o = of((x, z) -> z >= 0 && z < 22 && !(Math.abs(x) <= 60.5 && z >= 6 && z < 10));
        double[][] w = GiantRounds.alongWall(o, 0.5, 11.5, 1, 0, -1, GiantRounds.AHEAD);
        assertNotNull(w);
        // round the ridge it would come back west along its far side; it goes on east along the run's own north wall
        assertTrue(w[0][1] < 1.0, "from the north wall, not the ridge: " + w[0][0] + " " + w[0][1]);
        for (double[] p : w) assertTrue(p[1] < 1.0, "along the north wall all the way: " + p[0] + " " + p[1]);
        assertTrue(GiantRounds.onward(w, 1, 0) > 0.9);
        assertTrue(w[w.length - 1][0] > 60.0, "on east past the ridge");
        assertNull(GiantRounds.island(o, new int[]{0, 0, 0, -1}, -1), "the run's wall is no rock standing free");
        // the same ridge joined to the north wall at its west end is that wall, and round it it goes, on east
        GiantRounds.Open spur = of((x, z) -> z >= 0 && z < 22 && !(x >= -60.5 && x <= 60.5 && z >= 6 && z < 10)
                && !(x >= -60.5 && x < -56 && z < 10));
        double[][] s = GiantRounds.alongWall(spur, 0.5, 11.5, 1, 0, -1, GiantRounds.AHEAD);
        assertNotNull(s);
        assertTrue(s[0][1] > 9.0 && s[0][1] < 11.0, "along the spur's side: " + s[0][1]);
        assertTrue(GiantRounds.onward(s, 1, 0) > 0.9);
        // and a pillar 11 across and 8 deep, a block off the north wall, all the same: past it, along the wall
        GiantRounds.Open p = of((x, z) -> z >= 0 && z < 22 && !(x >= -5 && x <= 6 && z >= 1 && z < 9));
        double[][] q = GiantRounds.alongWall(p, 0.5, 10.5, 1, 0, -1, GiantRounds.AHEAD);
        assertNotNull(q);
        assertTrue(q[0][1] < 1.0, "from the north wall behind the pillar: " + q[0][1]);
        assertTrue(GiantRounds.onward(q, 1, 0) > 0.9, "never round the pillar and back");
    }

    @Test
    void itLooksForTheWallOnlySoFar() {
        GiantRounds.Open o = of((x, z) -> z < 10);
        assertNotNull(GiantRounds.alongWall(o, 0.5, 10 - GiantRounds.REACH - 0.5, 1, 0, 1, 20));
        assertNull(GiantRounds.alongWall(o, 0.5, 10 - GiantRounds.REACH - 3.5, 1, 0, 1, 20), "out in the open, no wall near");
    }

    @Test
    void roundAHallItGoesAllTheWayRoundByItsWalls() {
        GiantRounds.Open o = of((x, z) -> x >= 0 && x < 60 && z >= 0 && z < 30);
        // heading east along the north wall, the rock on its left
        double[][] w = GiantRounds.alongWall(o, 30.5, 1.5, 1, 0, -1, 1000);
        assertNotNull(w);
        double xLo = 1e9, xHi = -1e9, zLo = 1e9, zHi = -1e9;
        for (double[] p : w) {
            assertTrue(o.at((int) Math.floor(p[0]), (int) Math.floor(p[1])));
            assertTrue(byRock(o, p), "every point along the wall");
            xLo = Math.min(xLo, p[0]); xHi = Math.max(xHi, p[0]); zLo = Math.min(zLo, p[1]); zHi = Math.max(zHi, p[1]);
        }
        assertEquals(0.5, xLo, 1e-9);
        assertEquals(59.5, xHi, 1e-9);
        assertEquals(0.5, zLo, 1e-9);
        assertEquals(29.5, zHi, 1e-9);
        // all the way round and back to where it began, once
        assertArrayEquals(w[0], w[w.length - 1], 1e-9);
        assertEquals(2 * (59 + 29) + 1, w.length);
        assertTrue(w[1][0] > w[0][0], "on east the way it heads");
    }

    @Test
    void whereAnEndNarrowsItCrossesToTheFarWallNeverRoundTheTip() {
        // a hall 40 across narrowing to a point 40 blocks on (x 80 to 120)
        GiantRounds.Open o = of((x, z) -> x >= 0 && x < 120 && Math.abs(z) < (x < 80 ? 20.0 : 20.0 * (120.0 - x) / 40.0));
        double[][] w = GiantRounds.alongWall(o, 90.5, -14.0, 1, 0, -1, GiantRounds.AHEAD);
        assertNotNull(w);
        int[] leg = GiantRounds.leg(w, 16.0, o);
        assertTrue(leg[1] >= 0, "it crosses");
        double[] from = w[leg[1]], to = w[leg[0]];
        assertTrue(from[1] < 0.0 && to[1] > 0.0, "from its own wall to the far one");
        double across = Math.hypot(to[0] - from[0], to[1] - from[1]);
        assertTrue(across < GiantRounds.CROSS && across > 0.85 * GiantRounds.CROSS, "as wide a turn as the end allows: " + across);
        assertTrue(Math.max(from[0], to[0]) < 108.0, "never into the tip");
        assertTrue(GiantRounds.clear(o, from, to));
        assertTrue(GiantRounds.turnsRound(w, leg[1], leg[0]), "it turns round there");
    }

    @Test
    void aDeepPocketInItsWallItPassesByTheMouth() {
        // a wall to the north with a pocket 6 across and 20 deep in it (x 10 to 15)
        GiantRounds.Open o = of((x, z) -> z >= 0 || (x >= 10 && x < 16 && z >= -20));
        double[][] w = GiantRounds.alongWall(o, 2.5, 0.5, 1, 0, -1, GiantRounds.AHEAD);
        int[] leg = GiantRounds.leg(w, 16.0, o);
        assertTrue(leg[1] >= 0, "across the pocket's mouth");
        assertFalse(GiantRounds.turnsRound(w, leg[1], leg[0]), "on the way it went");
        double[] to = w[leg[0]];
        assertTrue(to[0] >= 16.0 && to[1] >= 0.0, "on along the wall past the pocket: " + to[0] + " " + to[1]);
    }

    @Test
    void roundABroadEndItFollowsTheWall() {
        // a hall 40 across whose end is a half circle 40 across
        GiantRounds.Open o = of((x, z) -> x >= 0 && (x < 80 ? Math.abs(z) < 20 : Math.hypot(x - 80, z) < 20));
        double[][] w = GiantRounds.alongWall(o, 70.5, -18.5, 1, 0, -1, GiantRounds.AHEAD);
        assertNotNull(w);
        // from anywhere along the way round the end, its legs keep to the wall
        for (int i = 0; i + 1 < w.length; i += 3) {
            double[][] rest = java.util.Arrays.copyOfRange(w, i, w.length);
            assertEquals(-1, GiantRounds.leg(rest, 16.0, o)[1], "no crossing from " + w[i][0] + " " + w[i][1]);
        }
    }

    @Test
    void legAfterLegItGoesRoundTheWholeSwitchbackHallNeverTurningBack() {
        // a hall like a switchback rift's: three runs 30 across joined at alternate ends, the rock between them in
        // walls 30 thick, its two ends narrowing to a point over 40 blocks
        GiantRounds.Open o = of((x, z) -> {
            boolean runs = x >= 0 && x < 120 && ((z >= 0 && z < 30) || (z >= 60 && z < 90) || (z >= 120 && z < 150));
            boolean joins = (x >= 90 && x < 120 && z >= 30 && z < 60) || (x >= 0 && x < 30 && z >= 90 && z < 120);
            boolean ends = (x >= -40 && x < 0 && Math.abs(z - 15) < 15 * (x + 40) / 40)
                    || (x >= 120 && x < 160 && Math.abs(z - 135) < 15 * (160 - x) / 40);
            return runs || joins || ends;
        });
        // setting out east along the first run's north wall, the rock on its left
        double x = 60.5, z = 2.0, hx = 1, hz = 0;
        int side = -1, crossings = 0, reversals = 0;
        double xLo = 1e9, xHi = -1e9, zLo = 1e9, zHi = -1e9;
        boolean crossedBefore = false;
        double[] lastDir = null;
        for (int legNo = 0; legNo < 150; legNo++) {
            // its side kept all the way round (the rock on its right), each leg from the wall on that side
            double[][] w = GiantRounds.alongWall(o, x, z, hx, hz, side, GiantRounds.AHEAD);
            assertNotNull(w, "a wall on its side at leg " + legNo);
            assertFalse(GiantRounds.goesBack(w, hx, hz), "on the way it heads at leg " + legNo);
            int[] leg = GiantRounds.leg(w, 16.0, o);
            double[] e = w[leg[0]];
            boolean crosses = leg[1] >= 0 && GiantRounds.turnsRound(w, leg[1], leg[0]);
            if (crosses) crossings++;
            double dx = e[0] - x, dz = e[1] - z, d = Math.hypot(dx, dz);
            assertTrue(d > 6.0, "each leg goes on a way: " + d + " at leg " + legNo);
            double[] dir = {dx / d, dz / d};
            if (lastDir != null && !crosses && !crossedBefore && dir[0] * lastDir[0] + dir[1] * lastDir[1] < -0.5) reversals++;
            lastDir = dir;
            crossedBefore = crosses;
            // on from the leg's end, heading the way the wall goes on there
            int a = Math.max(0, leg[0] - 1), b = Math.min(w.length - 1, leg[0] + 2);
            double tx = w[b][0] - w[a][0], tz = w[b][1] - w[a][1], tl = Math.hypot(tx, tz);
            if (tl > 1e-6) { hx = tx / tl; hz = tz / tl; }
            x = e[0];
            z = e[1];
            xLo = Math.min(xLo, x); xHi = Math.max(xHi, x); zLo = Math.min(zLo, z); zHi = Math.max(zHi, z);
        }
        assertTrue(xLo < -5.0 && xHi > 125.0, "round the whole hall, into both its narrowing ends: " + xLo + " to " + xHi);
        assertTrue(zLo < 5.0 && zHi > 145.0, "along all three runs: " + zLo + " to " + zHi);
        assertTrue(xLo > -30.0 && xHi < 150.0, "never into the points of its ends: " + xLo + " to " + xHi);
        assertTrue(crossings >= 2, "over to the far wall at each narrow end: " + crossings);
        assertEquals(0, reversals, "never back the way it came");
    }

    @Test
    void aNodeInsideTheCircleItTurnsInIsLetPass() {
        double r = GiantRounds.RADIUS;
        // straight ahead it can always come to
        assertFalse(GiantRounds.insideTurn(2.0, 0.0, r));
        // square to its side, nearer than its circle is across: only by going round
        assertTrue(GiantRounds.insideTurn(5.0, 1.0, r));
        assertFalse(GiantRounds.insideTurn(9.0, 1.0, r));
        // 30 degrees off, 3 blocks on: inside (the circle there is 2 r sin 30 = 4 across)
        assertTrue(GiantRounds.insideTurn(3.0, 0.5, r));
        assertFalse(GiantRounds.insideTurn(5.0, 0.5, r));
        // turning as tight as it can: nothing is inside
        assertFalse(GiantRounds.insideTurn(1.0, 1.0, 0.0));
    }
}
