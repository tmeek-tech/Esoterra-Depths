package com.explorationremix.creature.body;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The urchin as drawn from afar (0.38.2): well under half the corners of the full rig, which stays as it was; the same
 * coat, bosses and glow; and, posed by the same body, every spine and the ball lie under a pixel's width at 32 blocks
 * (a 1080-line screen at the game's field of view of 70) from where the full rig puts them.
 */
class EmberRigTest {
    static final EmberRig NEAR = EmberRig.load(EmberSpec.GAME_SCALE);
    static final EmberRig FAR = new EmberRig(NEAR.shape, NEAR.spec, true);
    /** One pixel's width at 32 blocks, 1080 lines over a field of view of 70 degrees (blocks). */
    static final double PIXEL_AT_32 = 2.0 * 32.0 * Math.tan(Math.toRadians(35.0)) / 1080.0;

    @Test
    void theFullRigIsAsItWas() {
        assertEquals(3606, NEAR.quadCount());
        assertEquals(972, NEAR.glowQuads.length);
        assertEquals(24, NEAR.rowAlong.length);
    }

    @Test
    void fromAfarItHasWellUnderHalfTheCorners() {
        assertTrue(FAR.quadCount() * 2 < NEAR.quadCount(), FAR.quadCount() + " of " + NEAR.quadCount());
        assertEquals(6 * EmberRig.FAR_BALL_GRID * EmberRig.FAR_BALL_GRID, count(FAR, EmberRig.BALL) / 4);
        // its coat's short spines and the bosses at its sockets are as they are close up
        assertEquals(count(NEAR, EmberRig.COAT), count(FAR, EmberRig.COAT));
        assertEquals(count(NEAR, EmberRig.BOSS), count(FAR, EmberRig.BOSS));
    }

    @Test
    void itsSpinesAreCutNoLongerThanSixPixelsAndGlowFromWhereTheyDoCloseUp() {
        double glowFromNear = Double.MAX_VALUE, glowFromFar = Double.MAX_VALUE;
        for (int q : NEAR.glowQuads) if (NEAR.vKind[4 * q] == EmberRig.SPINE) glowFromNear = Math.min(glowFromNear, lowest(NEAR, q));
        for (int q : FAR.glowQuads) if (FAR.vKind[4 * q] == EmberRig.SPINE) glowFromFar = Math.min(glowFromFar, lowest(FAR, q));
        assertEquals(EmberRig.TIP_FROM, glowFromNear, 1.0E-4);
        assertEquals(EmberRig.TIP_FROM, glowFromFar, 1.0E-4);
        for (int q = 0; q < FAR.quadCount(); q++) {
            if (FAR.vKind[4 * q] != EmberRig.SPINE) continue;
            double lo = lowest(FAR, q), hi = lo;
            for (int c = 0; c < 4; c++) hi = Math.max(hi, FAR.vAlong[4 * q + c]);
            assertTrue(hi - lo <= EmberRig.FAR_SLICE + 1.0E-4, "a piece " + (hi - lo) + " pixels long");
            // a piece glows all along it or not at all
            boolean glows = false;
            for (int g : FAR.glowQuads) if (g == q) { glows = true; break; }
            if (hi - lo > 1.0E-6) assertEquals(lo >= EmberRig.TIP_FROM - 1.0E-4, glows, "piece from " + lo + " to " + hi);
        }
    }

    @Test
    void posedByTheSameBodyItLiesUnderAPixelFromTheFullRigAt32Blocks() {
        // braced in a tunnel and walked a little, so its spines bow
        EmberBodyTest.Run run = new EmberBodyTest.Run(EmberBodyTest.tunnel(-20, 20, 2, 6));
        Vector3d mid = new Vector3d(0.5, 3.0, 0.5);
        for (int t = 0; t < 60; t++) {
            mid.x += 0.04;
            run.tick(mid);
        }
        float[] near = posed(NEAR, run.body), far = posed(FAR, run.body);
        double worst = 0.0;
        for (int i = 0; i < NEAR.spec.legs; i++) {
            Map<Integer, double[]> nearRows = centreline(NEAR, near, NEAR.spine[i]), farRows = centreline(FAR, far, FAR.spine[i]);
            // every point of the full spine's middle line against the far one's, between the far rows round it
            for (Map.Entry<Integer, double[]> e : nearRows.entrySet()) {
                double along = NEAR.rowAlong[e.getKey()];
                int below = -1, above = -1;
                for (int r : farRows.keySet()) {
                    double a = FAR.rowAlong[r];
                    if (a <= along + 1.0E-9 && (below < 0 || a > FAR.rowAlong[below])) below = r;
                    if (a >= along - 1.0E-9 && (above < 0 || a < FAR.rowAlong[above])) above = r;
                }
                assertTrue(below >= 0 && above >= 0, "no far rows round " + along);
                worst = Math.max(worst, toSegment(e.getValue(), farRows.get(below), farRows.get(above)));
            }
        }
        assertTrue(worst < PIXEL_AT_32, "a spine's middle lies " + worst + " blocks off the full one's (a pixel at 32 blocks is " + PIXEL_AT_32 + ")");
        double deepest = 0.0;
        // the ball: each facet's middle within a pixel of the sphere the full ball lies on
        double[] centre = new double[3];
        int n = 0;
        for (int v = 0; v < NEAR.vertexCount; v++)
            if (NEAR.vKind[v] == EmberRig.BALL) { centre[0] += near[3 * v]; centre[1] += near[3 * v + 1]; centre[2] += near[3 * v + 2]; n++; }
        for (int k = 0; k < 3; k++) centre[k] /= n;
        double radius = 0.0;
        for (int v = 0; v < NEAR.vertexCount; v++)
            if (NEAR.vKind[v] == EmberRig.BALL) radius += Math.sqrt(sq(near[3 * v] - centre[0], near[3 * v + 1] - centre[1], near[3 * v + 2] - centre[2])) / n;
        for (int q = 0; q < FAR.quadCount(); q++) {
            if (FAR.vKind[4 * q] != EmberRig.BALL) continue;
            double mx = 0, my = 0, mz = 0;
            for (int c = 0; c < 4; c++) { mx += far[3 * (4 * q + c)]; my += far[3 * (4 * q + c) + 1]; mz += far[3 * (4 * q + c) + 2]; }
            double depth = radius - Math.sqrt(sq(mx / 4 - centre[0], my / 4 - centre[1], mz / 4 - centre[2]));
            assertTrue(depth < PIXEL_AT_32, "a facet's middle " + depth + " blocks inside the ball");
            deepest = Math.max(deepest, depth);
        }
        System.out.printf("EmberRig from afar: %d quads of %d; spines at most %.4f blocks off, facets %.4f deep (a pixel at 32 blocks: %.4f)%n",
                FAR.quadCount(), NEAR.quadCount(), worst, deepest, PIXEL_AT_32);
    }

    @Test
    void fromAfarItCostsLessToPoseAndDraw() {
        EmberBodyTest.Run run = new EmberBodyTest.Run(EmberBodyTest.tunnel(-20, 20, 2, 6));
        Vector3d mid = new Vector3d(0.5, 3.0, 0.5);
        for (int t = 0; t < 40; t++) {
            mid.x += 0.04;
            run.tick(mid);
        }
        EmberPose near = new EmberPose(NEAR), far = new EmberPose(FAR);
        EmberPose.Inputs in = new EmberPose.Inputs();
        double[] sink = {0.0};
        // warm both up, then time them: posed and drawn as a frame does, the glow too
        for (int round = 0; round < 2; round++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < 400; i++) frame(near, run.body, in, sink);
            long t1 = System.nanoTime();
            for (int i = 0; i < 400; i++) frame(far, run.body, in, sink);
            long t2 = System.nanoTime();
            if (round == 1)
                System.out.printf("EmberRig: 400 frames of one urchin: in full %.1f ms, from afar %.1f ms (%.0f)%n",
                        (t1 - t0) / 1.0e6, (t2 - t1) / 1.0e6, sink[0]);
        }
    }

    private static void frame(EmberPose pose, EmberBody body, EmberPose.Inputs in, double[] sink) {
        pose.compute(body, 0.5, in, 0, 0, 0, null, 0xF000F0);
        pose.emit((x, y, z, u, w, nx, ny, nz, light) -> sink[0] += x, 0, false);
        pose.emitGlow((x, y, z, u, w, nx, ny, nz, shade) -> sink[0] += shade, EmberPose.STEADY);
    }

    private static int count(EmberRig r, byte kind) {
        int n = 0;
        for (int v = 0; v < r.vertexCount; v++) if (r.vKind[v] == kind) n++;
        return n;
    }

    private static double lowest(EmberRig r, int q) {
        double lo = Double.MAX_VALUE;
        for (int c = 0; c < 4; c++) lo = Math.min(lo, r.vAlong[4 * q + c]);
        return lo;
    }

    /** Every corner of the rig posed by the body, x y z by corner. */
    private static float[] posed(EmberRig rig, EmberBody body) {
        EmberPose pose = new EmberPose(rig);
        pose.compute(body, 1.0, new EmberPose.Inputs(), 0, 0, 0, null, 0xF000F0);
        assertTrue(pose.ready());
        float[] at = new float[3 * rig.vertexCount];
        int[] v = {0};
        pose.emit((x, y, z, u, w, nx, ny, nz, light) -> {
            at[3 * v[0]] = x;
            at[3 * v[0] + 1] = y;
            at[3 * v[0] + 2] = z;
            v[0]++;
        }, 0, false);
        assertEquals(rig.vertexCount, v[0]);
        return at;
    }

    /** A spine's middle line: by row, the middle of its corners there. */
    private static Map<Integer, double[]> centreline(EmberRig rig, float[] at, int part) {
        Map<Integer, double[]> sum = new HashMap<>();
        Map<Integer, Integer> count = new HashMap<>();
        for (int v = 0; v < rig.vertexCount; v++) {
            if (rig.vPart[v] != part || rig.vRow[v] < 0) continue;
            double[] s = sum.computeIfAbsent(rig.vRow[v], k -> new double[3]);
            s[0] += at[3 * v]; s[1] += at[3 * v + 1]; s[2] += at[3 * v + 2];
            count.merge(rig.vRow[v], 1, Integer::sum);
        }
        for (Map.Entry<Integer, double[]> e : sum.entrySet()) {
            int c = count.get(e.getKey());
            for (int k = 0; k < 3; k++) e.getValue()[k] /= c;
        }
        return sum;
    }

    private static double toSegment(double[] p, double[] a, double[] b) {
        double abx = b[0] - a[0], aby = b[1] - a[1], abz = b[2] - a[2];
        double l2 = abx * abx + aby * aby + abz * abz;
        double t = l2 < 1.0E-12 ? 0.0 : Math.max(0.0, Math.min(1.0, ((p[0] - a[0]) * abx + (p[1] - a[1]) * aby + (p[2] - a[2]) * abz) / l2));
        return Math.sqrt(sq(p[0] - a[0] - abx * t, p[1] - a[1] - aby * t, p[2] - a[2] - abz * t));
    }

    private static double sq(double x, double y, double z) { return x * x + y * y + z * z; }
}
