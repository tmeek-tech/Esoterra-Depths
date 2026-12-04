package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.Roosts.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How a bat is drawn: hanging head down under its point, wings spread in flight, never torn turning over between; and
 * as vanilla's bat (0.25.6), its face looking ahead in flight and out from its belly's side hanging.
 */
class BatShapeTest {
    static final long SEED = 31L;

    /** Every corner drawn for bat i, (x, y, z) each. */
    static List<float[]> corners(BatFlock f, int i, double t) {
        List<float[]> out = new ArrayList<>();
        BatShape.draw(f, i, t, BatShape.scale(SEED, f.id(i)), SEED, 0.0, 0.0, 0.0,
                (x, y, z, u, v, nx, ny, nz) -> {
                    assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z), "a corner somewhere");
                    assertTrue(u >= 0.0F && u <= 1.0F && v >= 0.0F && v <= 1.0F, "on the texture");
                    assertEquals(1.0, Math.sqrt(nx * nx + ny * ny + nz * nz), 1e-3, "a normal");
                    out.add(new float[]{x, y, z});
                });
        return out;
    }

    @Test
    void aHangingBatHangsHeadDownUnderItsPoint() {
        BatFlock f = new BatFlock(SEED);
        int still = 0;
        for (int k = 0; k < 24; k++) {
            Spot s = new Spot(10.5 + k, 20.0 - Roosts.LIFT, -3.5, k * 0.7);
            int i = f.add(10.5 + k, 19.0, -3.5);
            f.seat(i, s);
            double scale = BatShape.scale(SEED, f.id(i));
            float lowest = Float.MAX_VALUE, highest = -Float.MAX_VALUE;
            double wide = 0.0;
            for (float[] c : corners(f, i, 1.0)) {
                lowest = Math.min(lowest, c[1]);
                highest = Math.max(highest, c[1]);
                wide = Math.max(wide, Math.hypot(c[0] - s.x(), c[2] - s.z()));
            }
            assertTrue(highest <= s.y() + 0.04 * scale, "nothing much above its feet: " + (highest - s.y()));
            double drop = (BatShape.HANG_DROP + BatShape.HANG_EARS) * scale;
            assertEquals(s.y() - drop, lowest, 0.01, "its head the lowest of it, its ears down as vanilla's hang");
            if (f.stretch(i) == 0.0) {
                still++;
                assertTrue(wide < 10.5 * BatShape.PX * scale, "wings wrapped round it, not spread: " + wide);
            } else assertTrue(wide < (BatShape.SPAN * 0.5 + 0.05) * scale, "a wing half out: " + wide);
        }
        assertTrue(still > 12, "most hang still");
    }

    @Test
    void inFlightItsWingsSpread() {
        BatFlock f = new BatFlock(SEED);
        int i = f.add(0.0, 4.0, 0.0);
        double scale = BatShape.scale(SEED, f.id(i));
        double widest = 0.0, furthest = 0.0;
        double[] c = new double[3];
        for (int t = 0; t < 40; t++) {
            f.step(0.0, 4.0, 0.0, BatFlock.ANYWHERE);
            BatShape.centre(f, i, 1.0, scale, c);
            // across its heading, flat
            double hx = f.fx(i, 1.0), hz = f.fz(i, 1.0), hl = Math.hypot(hx, hz);
            double lx = -hz / hl, lz = hx / hl;
            for (float[] p : corners(f, i, 1.0)) {
                double dx = p[0] - c[0], dy = p[1] - c[1], dz = p[2] - c[2];
                widest = Math.max(widest, Math.abs(dx * lx + dz * lz));
                furthest = Math.max(furthest, Math.sqrt(dx * dx + dy * dy + dz * dz));
            }
        }
        assertTrue(widest > 0.4 * BatShape.SPAN * scale, "spread wide on the beat: " + widest);
        assertTrue(furthest < (BatShape.SPAN * 0.5 + 0.05) * scale, "no part flung out: " + furthest);
    }

    /** The normal of bat i's face: the one quad cut wholly from vanilla's face (u and v 6 to 12 of its 64). */
    static double[] faceNormal(BatFlock f, int i, double t) {
        List<float[]> all = new ArrayList<>();
        BatShape.draw(f, i, t, BatShape.scale(SEED, f.id(i)), SEED, 0.0, 0.0, 0.0,
                (x, y, z, u, v, nx, ny, nz) -> all.add(new float[]{u * 64.0F, v * 64.0F, nx, ny, nz}));
        double[] n = null;
        for (int q = 0; q + 3 < all.size(); q += 4) {
            boolean face = true;
            for (int k = q; k < q + 4; k++) face &= all.get(k)[0] >= 5.99F && all.get(k)[0] <= 12.01F && all.get(k)[1] >= 5.99F && all.get(k)[1] <= 12.01F;
            if (!face) continue;
            assertNull(n, "one face");
            float[] c = all.get(q);
            n = new double[]{c[2], c[3], c[4]};
        }
        assertNotNull(n, "a face");
        return n;
    }

    @Test
    void itsFaceLooksAheadFlyingAndOutHanging() {
        BatFlock f = new BatFlock(SEED);
        int i = f.add(0.0, 4.0, 0.0);
        for (int t = 0; t < 20; t++) f.step(0.0, 4.0, 0.0, BatFlock.ANYWHERE);
        assertEquals(0.0, f.hang(i, 1.0), "flying");
        double[] n = faceNormal(f, i, 1.0);
        double hx = f.fx(i, 1.0), hy = f.fy(i, 1.0), hz = f.fz(i, 1.0), hl = Math.sqrt(hx * hx + hy * hy + hz * hz);
        assertTrue((n[0] * hx + n[1] * hy + n[2] * hz) / hl > 0.99, "flying, its face looks the way it flies");

        BatFlock g = new BatFlock(SEED);
        int j = g.add(0.5, 3.0, 0.5);
        g.seat(j, new Spot(0.5, 4.0 - Roosts.LIFT, 0.5, 1.0));
        double[] m = faceNormal(g, j, 1.0);
        assertEquals(0.0, m[1], 1e-5, "hanging, it looks out level, as vanilla's does");
        assertTrue(m[0] * Math.cos(1.0) + m[2] * Math.sin(1.0) < -0.99, "out from its belly's side, away from its back");
    }

    @Test
    void turningOverToHangNothingTears() {
        BatFlock f = new BatFlock(SEED);
        int i = f.add(0.5, 5.0, 0.5);
        Spot s = new Spot(0.5, 8.0 - Roosts.LIFT, 0.5, 2.0);
        f.settleOn(i, s, 0);
        int count = -1;
        boolean hung = false;
        for (int t = 0; t < 200 && !hung; t++) {
            f.step(0.5, 6.2, 0.5, BatFlock.ANYWHERE);
            for (double part : new double[]{0.0, 0.33, 0.67, 1.0}) {
                List<float[]> cs = corners(f, i, part);
                if (count < 0) count = cs.size();
                assertEquals(count, cs.size(), "the same parts all the way");
                double[] c = new double[3];
                BatShape.centre(f, i, part, BatShape.scale(SEED, f.id(i)), c);
                for (float[] p : cs)
                    assertTrue(Math.sqrt((p[0] - c[0]) * (p[0] - c[0]) + (p[1] - c[1]) * (p[1] - c[1]) + (p[2] - c[2]) * (p[2] - c[2]))
                            < 0.4 * BatShape.scale(SEED, f.id(i)), "held together");
            }
            hung = f.hanging(i);
        }
        assertTrue(hung, "it got there");
    }

    /** The game culls each bat by a box {@link BatShape#REACH} round its body's middle (0.38.1): nothing of it pokes out. */
    @Test
    void noCornerLiesBeyondItsReach() {
        BatFlock f = new BatFlock(SEED);
        double[] c = new double[3];
        double furthest = 0.0;
        // flying (a flock milling, then hurried off), then turning over to hang, then hanging (stretching now and then)
        for (int k = 0; k < 12; k++) f.add(0.5 + k * 0.3, 5.0, 0.5);
        for (int t = 0; t < 900; t++) {
            if (t == 60) f.burst(0.5, 5.0, 0.5);
            if (t == 200) for (int i = 0; i < f.size(); i++) f.settleOn(i, new Spot(0.5 + i, 9.0 - Roosts.LIFT, 0.5, i * 0.5), i * 3);
            f.step(0.5, 7.0, 0.5, BatFlock.ANYWHERE);
            for (double part : new double[]{0.0, 0.5, 1.0}) {
                for (int i = 0; i < f.size(); i++) {
                    double scale = BatShape.scale(SEED, f.id(i));
                    BatShape.centre(f, i, part, scale, c);
                    for (float[] p : corners(f, i, part)) {
                        double d = Math.sqrt((p[0] - c[0]) * (p[0] - c[0]) + (p[1] - c[1]) * (p[1] - c[1]) + (p[2] - c[2]) * (p[2] - c[2])) / scale;
                        furthest = Math.max(furthest, d);
                    }
                }
            }
        }
        assertTrue(furthest <= BatShape.REACH, "within its reach: " + furthest / BatShape.PX + " pixels");
        assertTrue(furthest > 0.8 * BatShape.REACH, "the reach not far bigger than it needs: " + furthest / BatShape.PX + " pixels");
    }

    /**
     * Drawn simple (0.38.2, far off at the lightest creature detail) a bat keeps its body, head and wings as they are and
     * leaves out its feet and its ears' edges: nine faces fewer, and every face it keeps one the full bat has.
     */
    @Test
    void drawnSimpleItKeepsTwentyOfItsFaces() {
        BatFlock f = new BatFlock(SEED);
        for (int k = 0; k < 6; k++) f.add(0.5 + k * 0.3, 5.0, 0.5);
        for (int t = 0; t < 300; t++) {
            if (t == 120) for (int i = 0; i < f.size(); i++) f.settleOn(i, new Spot(0.5 + i, 9.0 - Roosts.LIFT, 0.5, i * 0.5), i * 3);
            f.step(0.5, 7.0, 0.5, BatFlock.ANYWHERE);
            if (t % 50 != 0) continue;
            for (int i = 0; i < f.size(); i++) {
                List<float[]> full = quads(f, i, 0.5, false), simple = quads(f, i, 0.5, true);
                assertEquals(29, full.size());
                assertEquals(20, simple.size());
                for (float[] q : simple) {
                    boolean found = false;
                    for (float[] g : full) if (java.util.Arrays.equals(q, g)) { found = true; break; }
                    assertTrue(found, "a face the full bat has");
                }
            }
        }
    }

    /** Bat i's faces, the four corners' x, y, z, u, v each. */
    private static List<float[]> quads(BatFlock f, int i, double t, boolean simple) {
        List<float[]> out = new ArrayList<>();
        float[][] q = {new float[20]};
        int[] k = {0};
        BatShape.draw(f, i, t, BatShape.scale(SEED, f.id(i)), SEED, 0.0, 0.0, 0.0, simple, (x, y, z, u, v, nx, ny, nz) -> {
            float[] a = q[0];
            a[5 * k[0]] = x; a[5 * k[0] + 1] = y; a[5 * k[0] + 2] = z; a[5 * k[0] + 3] = u; a[5 * k[0] + 4] = v;
            if (++k[0] == 4) { out.add(a); q[0] = new float[20]; k[0] = 0; }
        });
        assertEquals(0, k[0], "whole faces");
        return out;
    }

    @Test
    void framesPointTheWayTheyShould() {
        double[] q = new double[4], m = new double[9];
        BatShape.flyingFrame(1.0, 0.0, 0.0, 0.0, q);
        BatShape.matrix(q, m);
        assertArrayEquals(new double[]{1, 0, 0}, new double[]{m[2], m[5], m[8]}, 1e-9, "its head along its heading");
        assertArrayEquals(new double[]{0, 1, 0}, new double[]{m[1], m[4], m[7]}, 1e-9, "its back up");
        BatShape.flyingFrame(1.0, 0.0, 0.0, 0.5, q);
        BatShape.matrix(q, m);
        // heading east, its right is south: banked right, its back tips south (into a turn to the right)
        assertArrayEquals(new double[]{0, Math.cos(0.5), Math.sin(0.5)}, new double[]{m[1], m[4], m[7]}, 1e-9, "banked into the turn");
        assertArrayEquals(new double[]{1, 0, 0}, new double[]{m[2], m[5], m[8]}, 1e-9, "still heading its way");
        for (double yaw : new double[]{0.0, 1.0, 2.5, -2.0}) {
            BatShape.hangingFrame(yaw, q);
            BatShape.matrix(q, m);
            assertArrayEquals(new double[]{0, -1, 0}, new double[]{m[2], m[5], m[8]}, 1e-9, "hanging, its head down");
            assertArrayEquals(new double[]{Math.cos(yaw), 0, Math.sin(yaw)}, new double[]{m[1], m[4], m[7]}, 1e-9, "its back its way");
        }
        double[] a = new double[4], b = new double[4], h = new double[4];
        BatShape.flyingFrame(0.0, 0.3, 1.0, 0.2, a);
        BatShape.hangingFrame(0.7, b);
        BatShape.slerp(a, b, 0.5, h);
        assertEquals(1.0, Math.sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2] + h[3] * h[3]), 1e-9);
    }

    @Test
    void eachBatItsOwnSize() {
        double min = 9, max = 0;
        for (int id = 0; id < 200; id++) {
            double s = BatShape.scale(SEED, id);
            assertEquals(s, BatShape.scale(SEED, id));
            min = Math.min(min, s);
            max = Math.max(max, s);
        }
        assertTrue(min >= 0.9 * BatShape.SIZE && max <= 1.1 * BatShape.SIZE && max - min > 0.15 * BatShape.SIZE);
    }

    @Test
    void heldInTheJawsItsWingsHangDownEitherSide() {
        // its head along +z, its back up, its left along +x (the frame's columns: left, back, head)
        double[] r = {1, 0, 0, 0, 1, 0, 0, 0, 1};
        List<float[]> c = new ArrayList<>();
        int[] quads = {0};
        BatShape.drawHeld(r, 0.0, 0.0, 0.0, BatShape.SIZE, -25.0, -45.0, (x, y, z, u, v, nx, ny, nz) -> {
            assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z));
            assertTrue(u >= 0.0F && u <= 1.0F && v >= 0.0F && v <= 1.0F, "on the texture");
            c.add(new float[]{x, y, z});
            quads[0]++;
        });
        // the body's six faces, the feet's one, the head's six, the ears' twelve, and two panels to each wing
        assertEquals((6 + 1 + 6 + 12 + 4) * 4, quads[0]);
        float lowest = Float.MAX_VALUE, left = -Float.MAX_VALUE, right = Float.MAX_VALUE, ahead = -Float.MAX_VALUE;
        for (float[] p : c) {
            lowest = Math.min(lowest, p[1]);
            left = Math.max(left, p[0]);
            right = Math.min(right, p[0]);
            ahead = Math.max(ahead, p[2]);
        }
        double s = BatShape.SIZE * BatShape.PX;
        assertTrue(lowest < -8.0 * s, "the wings hang well under its body: " + lowest / s + " pixels");
        assertTrue(left > 12.0 * s && right < -12.0 * s, "one out either side: " + left / s + ", " + right / s);
        assertTrue(ahead > 8.0 * s, "its head out ahead of its middle: " + ahead / s);
    }
}
