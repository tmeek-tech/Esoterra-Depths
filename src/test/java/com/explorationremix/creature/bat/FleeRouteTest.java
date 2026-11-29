package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.FleeRoute.Point;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.explorationremix.creature.bat.FleeRoute.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * A startled colony's way out: away across the floor where the cave is open, along the wall where rock stands between
 * the roost and "away", never back past the threat, and none at all where it is shut in.
 */
class FleeRouteTest {
    /** Open air: inside any of the boxes (each {x0, y0, z0, x1, y1, z1}, inclusive). */
    private static Air boxes(int[]... boxes) {
        return (x, y, z) -> {
            for (int[] b : boxes)
                if (x >= b[0] && x <= b[3] && y >= b[1] && y <= b[4] && z >= b[2] && z <= b[5]) return true;
            return false;
        };
    }

    private static double flat(Point a, Point b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    private static void eachStepOpen(Air air, Point start, List<Point> way) {
        Point last = start;
        for (Point p : way) {
            assertTrue(air.open((int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z())), "the way runs through air: " + p);
            assertTrue(Math.abs(p.x() - last.x()) + Math.abs(p.y() - last.y()) + Math.abs(p.z() - last.z()) <= STEP + 1.0,
                    "a step at a time: " + last + " to " + p);
            last = p;
        }
    }

    @Test
    void inAnOpenHallItStreamsStraightAwayAcrossTheFloor() {
        Air air = boxes(new int[]{-60, 0, -60, 60, 20, 60});
        Point start = new Point(0.5, 20.5, 0.5), threat = new Point(-11.5, 0.0, 0.5);
        List<Point> way = plan(air, start, start, threat, 30.0);
        assertFalse(way.isEmpty());
        eachStepOpen(air, start, way);
        Point end = way.get(way.size() - 1);
        assertTrue(flat(end, start) >= 30.0, "as far as it means to go: " + end);
        assertTrue(end.x() > 20.0, "away from the lizard, not round it: " + end);
        for (Point p : way) {
            assertTrue(flat(p, threat) > flat(start, threat) - 0.5, "never back toward it: " + p);
            assertTrue(p.y() >= start.y() - 4.0, "it keeps high, it does not dive at the floor: " + p);
        }
        assertTrue(way.size() <= 30.0 / STEP + 8, "near enough straight: " + way.size() + " steps");
    }

    @Test
    void aRoostAgainstTheFarWallStreamsOutAlongItNotIntoTheNearestPocket() {
        // a dome 21 across and 15 high; the colony hangs at its east wall, under the ceiling, a lizard comes across the
        // floor from the west; east is rock but for a dead-end pocket; the way out is a passage north along the top
        Air air = boxes(
                new int[]{0, 0, 0, 20, 14, 20},       // the cave
                new int[]{21, 11, 8, 30, 14, 14},     // a pocket east, going nowhere
                new int[]{15, 10, 21, 20, 14, 80});   // the passage north
        Point start = new Point(20.5, 14.5, 10.5), threat = new Point(8.5, 0.0, 10.5);
        List<Point> way = plan(air, start, start, threat, 28.0);
        assertFalse(way.isEmpty());
        eachStepOpen(air, start, way);
        Point end = way.get(way.size() - 1);
        assertTrue(flat(end, start) >= 28.0, "it gets as far as it means to: " + end);
        assertTrue(end.z() > 21.0, "out along the passage north: " + end);
        double keep = Math.min(KEEP_OFF, flat(start, threat) - 1.0);
        for (Point p : way) assertTrue(flat(p, threat) >= keep, "never across the floor near the lizard: " + p);
    }

    @Test
    void itNeverGoesBackPastTheLizardToGetOut() {
        // a tunnel west to east, shut a few blocks east of the roost: the only way out is past the lizard
        Air air = boxes(new int[]{-60, 0, 0, 4, 5, 4});
        Point start = new Point(0.5, 5.5, 2.5), threat = new Point(-9.5, 0.0, 2.5);
        List<Point> way = plan(air, start, start, threat, 25.0);
        assertTrue(way.isEmpty(), "nowhere worth flying: it circles where it is, it does not fly at the lizard: " + way);
    }

    @Test
    void shutInItHasNoWay() {
        Air air = boxes(new int[]{0, 0, 0, 2, 2, 2});
        assertTrue(plan(air, new Point(1.5, 2.5, 1.5), new Point(1.5, 2.5, 1.5), new Point(-10.0, 0.0, 1.5), 20.0).isEmpty());
    }

    @Test
    void cutShortItGoesAsFarAsTheCaveLets() {
        // a cave 16 long east of the roost and no further: short of its goal, it still goes to the far end
        Air air = boxes(new int[]{0, 0, 0, 16, 6, 6});
        Point start = new Point(0.5, 6.5, 3.5), threat = new Point(-8.5, 0.0, 3.5);
        List<Point> way = plan(air, start, start, threat, 30.0);
        assertFalse(way.isEmpty());
        assertTrue(flat(way.get(way.size() - 1), start) >= 14.0, "to the far end: " + way.get(way.size() - 1));
    }
}
