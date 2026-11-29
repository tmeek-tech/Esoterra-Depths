package com.explorationremix.creature.bat;

import com.explorationremix.creature.bat.Roosts.Spot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** How a bat is drawn: hanging head down under its point, wings spread in flight, never torn turning over between. */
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
            double drop = (BatShape.HANG_DROP + BatShape.HEAD_FRONT) * scale;
            assertEquals(s.y() - drop, lowest, 0.01, "its head the lowest of it");
            if (f.stretch(i) == 0.0) {
                still++;
                assertTrue(wide < 0.12 * scale, "wings wrapped round it, not spread: " + wide);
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
}
