package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.FleeRoute.Air;
import com.explorationremix.creature.bat.FleeRoute.Point;
import com.explorationremix.creature.bat.MouthRoute.Ground;
import com.explorationremix.creature.bat.MouthRoute.Way;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A colony's way to the evening sky: out along its cave to the mouth and up across the land, never through rock and
 * never low over the ground; up a shaft where the cave opens overhead; none from a cave shut all round, or from a roost
 * too far into the cave.
 */
class MouthRouteTest {
    /** Land at height 40 (its first open block) everywhere, with a hill over the cave: x from -40 to 20 tops out at 70. */
    static final Ground HILL = (x, z) -> x >= -40 && x <= 20 ? 70 : 40;

    /**
     * Rock under the land's top, but for the boxes (each {x0, y0, z0, x1, y1, z1}, inclusive), with open air over the
     * land's top everywhere.
     */
    static Air cave(Ground ground, int[]... boxes) {
        return (x, y, z) -> {
            if (y >= ground.top(x, z)) return true;
            for (int[] b : boxes)
                if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5]) return true;
            return false;
        };
    }

    private static boolean open(Air air, Point p) {
        return air.open((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()));
    }

    @Test
    void aHallWithATunnelToTheHillsideStreamsOutOfItsMouthAndUpOverTheLand() {
        // a hall in the hill (x -30 to -10), its roost at the top of it, and a tunnel east out of the hillside at x 20
        int[] hall = {-30, 45, -8, -10, 60, 8}, tunnel = {-10, 46, -2, 26, 50, 2};
        Air air = cave(HILL, hall, tunnel);
        Point roost = new Point(-20.5, 60.62, 0.5);
        Way w = MouthRoute.plan(air, HILL, roost);
        assertNotNull(w, "a way out of the hill");
        Point exit = w.exit();
        assertTrue(exit.y() >= HILL.top((int) Math.floor(exit.x()), (int) Math.floor(exit.z())), "the mouth has open sky over it: " + exit);
        assertTrue(exit.x() > 19.0 && exit.x() < 24.0, "out of the tunnel's end in the hillside: " + exit);
        assertTrue(w.cave() <= MouthRoute.REACH, "within reach: " + w.cave());
        for (Point p : w.points()) assertTrue(open(air, p), "through the open air only: " + p);
        for (int i = w.mouth(); i + 1 < w.points().size(); i++)
            assertTrue(MouthRoute.clearBetween(air, w.points().get(i), w.points().get(i + 1)), "clear between its points across the sky: " + w.points().get(i));
        // up across the land the way it came out (east), well clear of the ground
        Point end = w.end();
        assertTrue(end.x() > exit.x() + 40.0, "on out the way it came out: " + end);
        assertTrue(end.y() > exit.y() + 15.0, "up into the sky: " + end);
        for (int i = w.mouth() + 1; i < w.points().size(); i++) {
            Point p = w.points().get(i);
            assertTrue(p.y() >= HILL.top((int) Math.floor(p.x()), (int) Math.floor(p.z())) + MouthRoute.CLEAR - 1.0e-9, "clear of the land: " + p);
        }
        // each step of the way through the cave a lattice step at most across, and along the tunnel (y 46 to 50) its middle
        Point last = roost;
        for (int i = 0; i <= w.mouth(); i++) {
            Point p = w.points().get(i);
            assertTrue(Math.abs(p.x() - last.x()) <= MouthRoute.STEP + 1.0 && Math.abs(p.z() - last.z()) <= MouthRoute.STEP + 1.0,
                    "a step at a time: " + last + " to " + p);
            if (i < w.mouth() && p.x() > -6.0 && p.x() < 18.0) assertEquals(48.5, p.y(), 0.6, "along the middle of the tunnel: " + p);
            last = p;
        }
    }

    @Test
    void homeFromTheNightItStartsBackWhereTheWorldRuns() {
        // a way of 10 points, its mouth the 5th (index 4): the colony starts back from the furthest point out across the sky
        // up to which the world runs (past it, it would wait frozen in the sky)
        List<Integer> way = List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
        assertEquals(9, MouthRoute.furthestRunning(way, 4, p -> true), "all of it running: from its far end");
        assertEquals(6, MouthRoute.furthestRunning(way, 4, p -> p <= 6), "the world stops running past the 7th point");
        assertEquals(4, MouthRoute.furthestRunning(way, 4, p -> p <= 4), "only to its mouth: from the mouth");
        assertEquals(-1, MouthRoute.furthestRunning(way, 4, p -> p < 4), "not even its mouth: home at once");
        assertEquals(6, MouthRoute.furthestRunning(way, 4, p -> p != 7), "a gap: never on past it, though the far end runs again");
    }

    @Test
    void nearAMouthAFrightKeepsItInTheCave() {
        // a colony at the roof of the hillside's tunnel, 10 blocks in from the mouth (x 21), a lizard coming along the tunnel
        // from the west: straight away from it is out of the mouth into the open. Through the air as it was, the stream poured
        // out and was left outside; through the cave's air alone (no open sky: 0.34.4) it keeps under the hill
        int[] hall = {-30, 45, -8, -10, 60, 8}, tunnel = {-10, 46, -2, 26, 50, 2};
        Air air = cave(HILL, hall, tunnel);
        Air inside = (x, y, z) -> air.open(x, y, z) && y < HILL.top(x, z);
        Point start = new Point(10.5, 50.5, 0.5), threat = new Point(-5.5, 46.0, 0.5);
        List<Point> before = FleeRoute.plan(air, start, start, threat, 25.0);
        assertTrue(before.stream().anyMatch(p -> p.y() >= HILL.top((int) Math.floor(p.x()), (int) Math.floor(p.z()))),
                "through the air as it was, out of the mouth: " + before);
        List<Point> now = FleeRoute.plan(inside, start, start, threat, 25.0);
        for (Point p : now)
            assertTrue(p.y() < HILL.top((int) Math.floor(p.x()), (int) Math.floor(p.z())), "under the hill all the way: " + p);
    }

    @Test
    void itKeepsOverTheTreesBetweenItsPointsAcrossTheSky() {
        // the hillside's tunnel again, with a wood on the land beyond the mouth: trees 19 blocks tall here and there, one
        // standing on the way out between the first two points across the sky (where a way kept only over each point's
        // own ground went through its crown)
        int[] hall = {-30, 45, -8, -10, 60, 8}, tunnel = {-10, 46, -2, 26, 50, 2};
        java.util.function.IntBinaryOperator trees = (x, z) -> (x >= 28 && x <= 31 && z >= -2 && z <= 1)
                || (Math.floorMod(x, 9) < 3 && Math.floorMod(z, 11) < 3 && x > 34) ? 59 : 0;
        Ground wood = (x, z) -> Math.max(HILL.top(x, z), trees.applyAsInt(x, z));
        Air air = cave(wood, hall, tunnel);
        Way w = MouthRoute.plan(air, wood, new Point(-20.5, 60.62, 0.5));
        assertNotNull(w, "a way out of the hill");
        List<Point> pts = w.points();
        assertTrue(pts.size() - 1 - w.mouth() >= 4, "on out across the wood: " + pts.subList(w.mouth(), pts.size()));
        for (int i = w.mouth(); i + 1 < pts.size(); i++)
            assertTrue(MouthRoute.clearBetween(air, pts.get(i), pts.get(i + 1)), "clear of the trees between " + pts.get(i) + " and " + pts.get(i + 1));
        for (int i = w.mouth() + 1; i < pts.size(); i++)
            assertTrue(pts.get(i).y() >= pts.get(i - 1).y() - 1.0e-9, "never lower than the point before: " + pts.subList(w.mouth(), pts.size()));
    }

    @Test
    void whereTheCaveOpensOverheadItGoesUpTheShaft() {
        Ground flat = (x, z) -> 60;
        // a hall with a shaft up to the land from its middle; the tunnel off to the side goes nowhere
        Air air = cave(flat, new int[]{-12, 30, -12, 12, 40, 12}, new int[]{-2, 40, -2, 2, 59, 2}, new int[]{12, 32, -2, 40, 36, 2});
        Way w = MouthRoute.plan(air, flat, new Point(8.5, 40.62, 8.5));
        assertNotNull(w);
        Point exit = w.exit();
        assertTrue(Math.abs(exit.x()) <= 3.0 && Math.abs(exit.z()) <= 3.0, "up the shaft: " + exit);
        assertTrue(exit.y() >= 60.0, "out at its top: " + exit);
        assertTrue(w.end().y() > 60.0 + MouthRoute.CLEAR, "and up over the land: " + w.end());
    }

    @Test
    void aCaveShutAllRoundHasNoWay() {
        Air air = cave(HILL, new int[]{-30, 45, -8, -10, 60, 8});
        assertNull(MouthRoute.plan(air, HILL, new Point(-20.5, 60.62, 0.5)));
    }

    @Test
    void aRoostFarIntoTheCaveHasNone() {
        // the same tunnel, but the hall 80 blocks into the hill: further than a colony goes out at night
        Ground longHill = (x, z) -> x >= -120 && x <= 20 ? 70 : 40;
        Air air = cave(longHill, new int[]{-110, 45, -8, -90, 60, 8}, new int[]{-90, 46, -2, 26, 50, 2});
        assertNull(MouthRoute.plan(air, longHill, new Point(-100.5, 60.62, 0.5)));
    }
}
