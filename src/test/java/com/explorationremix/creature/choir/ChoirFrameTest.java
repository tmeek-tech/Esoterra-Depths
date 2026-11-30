package com.explorationremix.creature.choir;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The Hollow Choir's body laid out (the remake, 0.26.3): which way it lies, and what rearing and collapsing do to it. */
class ChoirFrameTest {
    private static ChoirFrame lay(double yaw, ChoirActs.Pose p) {
        return new ChoirFrame(ChoirSpec.shared()).lay(10, 64, -3, yaw, 0, p, 0);
    }

    private static void square(ChoirFrame.Segment s, String n) {
        assertEquals(1, s.x.length(), 1e-6, n);
        assertEquals(1, s.y.length(), 1e-6, n);
        assertEquals(1, s.z.length(), 1e-6, n);
        assertEquals(0, s.x.dot(s.y), 1e-6, n);
        assertEquals(0, s.y.dot(s.z), 1e-6, n);
        assertEquals(0, s.z.dot(s.x), 1e-6, n);
        // x to its left, y down, z back: left cross down is back
        assertTrue(new Vector3d(s.x).cross(s.y).dot(s.z) > 0.999, n + " is mirrored");
    }

    @Test
    void everySegmentHasASquareFrameInEveryAct() {
        ChoirActs.Pose p = new ChoirActs.Pose();
        for (int act = 0; act < ChoirActs.NAMES.length; act++)
            for (int t = 0; t < 60; t += 4) {
                ChoirActs.pose(p, act, 2, -1, t, 5, 0, -1);
                ChoirFrame f = lay(37, p);
                String n = ChoirActs.NAMES[act] + " at " + t + ": ";
                square(f.hips, n + "hips");
                square(f.belly, n + "belly");
                square(f.chest, n + "chest");
                square(f.neck1, n + "neck");
                square(f.neck2, n + "neck");
                square(f.head, n + "head");
                square(f.jaw, n + "jaw");
                for (ChoirFrame.Segment s : f.tail) square(s, n + "tail");
            }
    }

    @Test
    void itLiesAlongTheWayItFaces() {
        ChoirActs.Pose p = new ChoirActs.Pose();
        ChoirActs.pose(p, ChoirActs.STALK, 1, 1, 0, 0, 0, 0);
        // facing south (+z): its head is south of its heart, its tail north, its back up where it should be
        ChoirFrame s = lay(0, p);
        assertTrue(s.head.o.z > s.heart.z + 2, "the head is not ahead of the heart");
        assertTrue(s.tailEnd.z < s.j0.z - 2, "the tail does not trail behind");
        assertEquals(64 + ChoirSpec.BACK, s.j1.y, 1e-9, "the back is not at its height");
        assertEquals(10, s.j0.x, 1e-6, "the spine is not straight down its middle");
        // the same turned to face west (-x): everything turns with it about where it stands
        ChoirFrame w = lay(90, p);
        Vector3d a = new Vector3d(s.head.o).sub(10, 64, -3), b = new Vector3d(w.head.o).sub(10, 64, -3);
        assertEquals(a.z, -b.x, 1e-6);
        assertEquals(a.y, b.y, 1e-6);
        assertEquals(a.x, b.z, 1e-6, "its left and right are swapped");
        assertTrue(w.l.z > 0.99, "facing west, its left is not south");
    }

    @Test
    void rearingLiftsItsFrontAndLeavesItsHindQuartersDown() {
        ChoirActs.Pose rest = new ChoirActs.Pose(), rear = new ChoirActs.Pose();
        rear.rear = 0.8;
        ChoirFrame a = lay(0, rest), b = lay(0, rear);
        assertTrue(b.head.o.y > a.head.o.y + 2.0, "rearing lifts its head only " + (b.head.o.y - a.head.o.y));
        assertTrue(Math.abs(b.j0.y - a.j0.y) < 0.4, "rearing lifts its hips " + (b.j0.y - a.j0.y));
        ChoirActs.Pose down = new ChoirActs.Pose();
        down.collapse = 1;
        ChoirFrame c = lay(0, down);
        assertEquals(64 + ChoirSpec.BACK_DOWN, c.j1.y, 1e-9, "collapsed, it does not lie on its keel");
        assertTrue(c.head.o.y < a.head.o.y - 1.5, "collapsed, its head stays up");
    }

    @Test
    void itsJawOpensDownward() {
        ChoirActs.Pose shut = new ChoirActs.Pose(), open = new ChoirActs.Pose();
        open.jaw = 1;
        Vector3d tipShut = lay(0, shut).jaw.point(0, 3, -17, new Vector3d()), tipOpen = lay(0, open).jaw.point(0, 3, -17, new Vector3d());
        assertTrue(tipOpen.y < tipShut.y - 0.4, "the jaw's tip drops only " + (tipShut.y - tipOpen.y));
    }
}
