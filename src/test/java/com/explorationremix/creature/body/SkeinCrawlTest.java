package com.explorationremix.creature.body;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The small Skein's head crawls as the giant's does, on its own sizes (0.34.1, GiantCrawl#SKEIN): round a room, floor,
 * wall, ceiling and down again, at a creep, a dart and a lunge; over a thin shelf's edge onto its underside; into a low
 * crawlway but never a slot too low for it. It never lets go, never goes into the rock and never turns faster than it
 * may; standing, it snaps round; running, it skids to a stop; thrown back, it slides along its rock and round an edge
 * rather than off it; dropped from the ceiling, it lands on its feet.
 */
class SkeinCrawlTest {
    static final GiantCrawl.Spec S = GiantCrawl.SKEIN;

    static Terrain world(GiantCrawlTest.Rule r) {
        return GiantCrawlTest.world(r);
    }

    /** A room: floor below y 0, ceiling from y 6, walls at x -8 and 8, ends at z -10 and 10. */
    static boolean room(int x, int y, int z) {
        return y < 0 || y >= 6 || x >= 8 || x < -8 || z >= 10 || z < -10;
    }

    record Run(int ticks, int lost, int legs, double near, double far, double mostUpTurn, double mostTurn, double footFloat) {
        @Override public String toString() {
            return String.format(Locale.ROOT, "%d ticks, %d legs, lost %d, head %.2f..%.2f from rock, up turned at most %.0f deg/tick, "
                    + "heading at most %.1f deg/tick, foot floats %.2f", ticks, legs, lost, near, far, mostUpTurn, mostTurn, footFloat);
        }
    }

    static Run crawl(Terrain t, double[] start, double[] heading, List<double[]> trip, double pace, int most) {
        GiantCrawl c = new GiantCrawl(S);
        c.place(start[0], start[1], start[2], heading[0], heading[1], heading[2]);
        assertTrue(c.settle(t), "set down on rock");
        RockClearance rc = new RockClearance();
        Vector3d foot = new Vector3d(), n = new Vector3d();
        double[] q = new double[4];
        int leg = 0, lost = 0, ticks = 0;
        double near = Double.MAX_VALUE, far = 0, up = 0, turn = 0, floats = 0;
        while (leg < trip.size() && ticks < most) {
            double[] w = trip.get(leg);
            ticks++;
            if (!c.step(t, w[0], w[1], w[2], pace)) { lost++; continue; }
            double hd = rc.nearest(t, c.pos.x, c.pos.y, c.pos.z, 3.0, q) ? q[0] : 3.0;
            near = Math.min(near, hd);
            far = Math.max(far, hd);
            up = Math.max(up, Math.toDegrees(c.upTurned));
            turn = Math.max(turn, Math.toDegrees(c.turned));
            if (c.foot(t, foot, n)) floats = Math.max(floats, rc.nearest(t, foot.x, foot.y, foot.z, 3.0, q) ? q[0] : 3.0);
            double dx = w[0] - c.pos.x, dy = w[1] - c.pos.y, dz = w[2] - c.pos.z;
            if (dx * dx + dy * dy + dz * dz < 0.9 * 0.9) leg++;
        }
        return new Run(ticks, lost, leg, near, far, up, turn, floats);
    }

    @Test
    void itRunsRoundARoomFloorWallsAndCeilingWithoutLettingGo() {
        Terrain t = world(SkeinCrawlTest::room);
        // along the floor, up the far wall, across the ceiling, down the other wall and back out over the floor
        List<double[]> trip = List.of(new double[]{4, 0.35, 0}, new double[]{7.65, 3, 0}, new double[]{4, 5.65, 1},
                new double[]{-4, 5.65, 3}, new double[]{-7.65, 3, 3}, new double[]{-2, 0.35, 5}, new double[]{2, 0.35, -4});
        for (double pace : new double[]{0.12, 0.33, 0.55}) {
            Run r = crawl(t, new double[]{0, 0.35, 0}, new double[]{1, 0, 0}, trip, pace, 3000);
            System.out.println("[skein crawl] room at " + pace + ": " + r);
            assertEquals(0, r.lost(), "it never lets go");
            assertEquals(trip.size(), r.legs(), "it gets all the way round");
            assertTrue(r.near() > S.squeeze() - 0.02, "its head never goes into the rock: " + r.near());
            assertTrue(r.far() < S.ride() + 0.45, "nor floats off it: " + r.far());
            assertTrue(r.mostTurn() < Math.toDegrees(S.pivotTurn()) + 0.5, "it turns no faster than it may: " + r.mostTurn());
            assertTrue(r.footFloat() < 0.3, "the trail it lays lies on the rock: " + r.footFloat());
        }
    }

    @Test
    void itPoursOverAThinShelfsEdgeOntoItsUnderside() {
        // a shelf a block thick, out over a drop: over its edge, down its face and back in under it
        Terrain t = world((x, y, z) -> (y == 3 && x < 0) || y < -12);
        List<double[]> trip = List.of(new double[]{-0.6, 4.35, 0.5}, new double[]{0.6, 3.5, 0.5}, new double[]{-3, 2.65, 0.5});
        for (double pace : new double[]{0.2, 0.4}) {
            Run r = crawl(t, new double[]{-5, 4.35, 0.5}, new double[]{1, 0, 0}, trip, pace, 800);
            System.out.println("[skein crawl] shelf edge at " + pace + ": " + r);
            assertEquals(0, r.lost(), "it never lets go of the shelf");
            assertEquals(trip.size(), r.legs(), "it gets round onto the underside");
            assertTrue(r.near() > S.squeeze() - 0.02, "its head never goes into the rock: " + r.near());
        }
    }

    @Test
    void itSnapsRoundWhereItStands() {
        Terrain t = world(SkeinCrawlTest::room);
        GiantCrawl c = new GiantCrawl(S);
        c.place(0, 0.35, 0, 1, 0, 0);
        assertTrue(c.settle(t));
        int ticks = 0;
        // turning to face a point behind it, meaning to go nowhere (a snap: SkeinEntity's pivot)
        while (c.heading.x > -0.97 && ticks < 20) {
            assertTrue(c.step(t, -4, 0.35, 0.3, 0.0));
            assertTrue(c.turned <= S.pivotTurn() + 1.0E-9, "never faster than its snap: " + c.turned);
            ticks++;
        }
        System.out.println("[skein crawl] snapped right round in " + ticks + " ticks, " + String.format(Locale.ROOT, "%.2f", Math.hypot(c.pos.x, c.pos.z)) + " blocks from where it stood");
        assertTrue(ticks <= 6, "a snap right round takes a few ticks: " + ticks);
        assertTrue(Math.hypot(c.pos.x, c.pos.z) < 0.3, "where it stands: " + Math.hypot(c.pos.x, c.pos.z));
    }

    @Test
    void runningItCurvesAndSkidsToAStop() {
        Terrain t = world(SkeinCrawlTest::room);
        GiantCrawl c = new GiantCrawl(S);
        c.place(-6, 0.35, 0, 1, 0, 0);
        assertTrue(c.settle(t));
        for (int i = 0; i < 8; i++) assertTrue(c.step(t, 6, 0.35, 0, 0.4));
        assertTrue(c.speed > 0.35, "up to its pace in a few ticks: " + c.speed);
        // a goal off to its side: it curves round, no tighter than its circle at a run
        double most = 0;
        for (int i = 0; i < 10; i++) {
            double before = c.speed;
            assertTrue(c.step(t, c.pos.x, 0.35, 8, 0.4));
            most = Math.max(most, c.turned / Math.max(S.minTurn(), before / S.turnRadius()));
        }
        assertTrue(most < 1.0 + 1.0E-6 || c.speed < S.pivotPace(), "it curves no tighter than it may at its pace: " + most);
        // and skids to a stop
        Vector3d from = new Vector3d(c.pos);
        int ticks = 0;
        while (c.speed > 1.0E-3 && ticks < 30) {
            assertTrue(c.step(t, c.pos.x + c.heading.x * 4, 0.35, c.pos.z + c.heading.z * 4, 0.0));
            ticks++;
        }
        System.out.printf(Locale.ROOT, "[skein crawl] skidded to a stop in %d ticks, %.2f blocks%n", ticks, from.distance(c.pos));
        assertTrue(ticks <= 7, "it stops in a few ticks: " + ticks);
        assertTrue(from.distance(c.pos) < 1.6, "within a block or so: " + from.distance(c.pos));
    }

    @Test
    void itGoesIntoALowCrawlwayButNeverASlotTooLowForIt() {
        // a crawlway a block high from z 8 to 20
        Terrain low = world((x, y, z) -> y < 0 || (z >= 8 && z < 20 && y >= 1) || y >= 8);
        Run r = crawl(low, new double[]{0.5, 0.35, 0.5}, new double[]{0, 0, 1}, List.of(new double[]{0.5, 0.4, 14}, new double[]{0.5, 0.4, 26}), 0.33, 800);
        System.out.println("[skein crawl] crawlway: " + r);
        assertEquals(0, r.lost());
        assertEquals(2, r.legs(), "it gets through");
        assertTrue(r.near() > S.squeeze() - 0.02, "its head never goes into the rock: " + r.near());
        // a slot half a block high (a slab's underside over the floor): its head stays out
        Terrain slot = (x, y, z, sink) -> {
            if (y < 0) sink.box(x, y, z, x + 1, y + 1, z + 1);
            else if (y == 0 && z >= 8 && z < 20) sink.box(x, 0.5, z, x + 1, 1, z + 1);
            else if (y >= 1 && z >= 8 && z < 20) sink.box(x, y, z, x + 1, y + 1, z + 1);
        };
        Run s = crawl(slot, new double[]{0.5, 0.35, 0.5}, new double[]{0, 0, 1}, List.of(new double[]{0.5, 0.3, 14}), 0.33, 300);
        System.out.println("[skein crawl] slot: " + s);
        assertTrue(s.near() > S.squeeze() - 0.02, "its head never squeezes into the slot: " + s.near());
        assertEquals(0, s.legs(), "it never gets in");
    }

    @Test
    void thrownBackItSlidesAlongItsRockAndRoundAnEdge() {
        // a ledge: floor at x 0 and up, a drop to the lower floor beyond
        Terrain t = world((x, y, z) -> (y < 0 && x >= 0) || y < -6 || x >= 12);
        GiantCrawl c = new GiantCrawl(S);
        c.place(5, 0.35, 0.5, 1, 0, 0);
        assertTrue(c.settle(t));
        assertTrue(c.slide(t, -1.8, 0, 0));
        assertEquals(3.2, c.pos.x, 0.1, "thrown back along the floor");
        assertTrue(c.heading.x > 0.99, "still facing the way it faced");
        // towards the wall behind it at x 12 (turned round first): it stops short of it, never in it
        c.place(10.5, 0.35, 0.5, -1, 0, 0);
        assertTrue(c.settle(t));
        assertTrue(c.slide(t, 3, 0, 0));
        assertTrue(c.pos.x <= 12 - S.squeeze() + 0.02, "never into the wall: " + c.pos.x);
        // over the ledge's edge: round it and down its face, not off into the air
        c.place(1.0, 0.35, 0.5, 1, 0, 0);
        assertTrue(c.settle(t));
        for (int i = 0; i < 4; i++) assertTrue(c.slide(t, -0.5, 0, 0), "it keeps hold");
        RockClearance rc = new RockClearance();
        double[] q = new double[4];
        assertTrue(rc.nearest(t, c.pos.x, c.pos.y, c.pos.z, 3.0, q) && q[0] < S.ride() + 0.3, "still on the rock: " + c.pos);
        System.out.printf(Locale.ROOT, "[skein crawl] thrown over the edge: at %.2f %.2f, its way out %.2f %.2f%n", c.pos.x, c.pos.y, c.up.x, c.up.y);
        assertTrue(c.up.x < -0.5, "round onto the ledge's face: " + c.up);
    }

    @Test
    void droppedFromTheCeilingItLandsOnItsFeet() {
        Terrain t = world(SkeinCrawlTest::room);
        GiantCrawl c = new GiantCrawl(S);
        c.place(0, 5.65, 0, 1, 0, 0);
        assertTrue(c.settle(t));
        assertTrue(c.up.y < -0.99, "clinging to the ceiling");
        c.fallVelocity.set(0.05, 0, 0);
        int ticks = 0;
        boolean landed = false;
        while (!landed && ticks < 60) {
            // it turns over as it falls (SkeinEntity's moveHead)
            c.up.lerp(new Vector3d(0, 1, 0), 0.3);
            if (c.up.lengthSquared() < 1.0E-6) c.up.set(1, 0, 0);
            c.up.normalize();
            landed = c.fall(t);
            ticks++;
        }
        System.out.printf(Locale.ROOT, "[skein crawl] fell from the ceiling in %d ticks to %.2f %.2f %.2f%n", ticks, c.pos.x, c.pos.y, c.pos.z);
        assertTrue(landed, "it lands");
        assertTrue(c.up.y > 0.95, "on the floor, on its feet: " + c.up);
        assertEquals(S.ride(), c.pos.y, 0.05, "riding over the floor");
    }
}
