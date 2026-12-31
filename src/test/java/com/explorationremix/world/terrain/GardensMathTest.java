package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** The Deep Gardens' distances and blurs with only a window's middle worked out, against the whole window's. */
class GardensMathTest {
    private static final int NX = 90, NZ = 70;

    private static boolean[] mask(Random rnd) {
        boolean[] m = new boolean[NX * NZ];
        int kind = rnd.nextInt(4);
        java.util.Arrays.fill(m, kind != 0);
        // rooms in rock, rock in rooms, or a few strewn blocks
        for (int r = 0; r < (kind == 3 ? 5 : 30); r++) {
            int x = rnd.nextInt(NX), z = rnd.nextInt(NZ), w = kind == 3 ? 1 : 1 + rnd.nextInt(25), d = kind == 3 ? 1 : 1 + rnd.nextInt(25);
            for (int i = x; i < Math.min(NX, x + w); i++) for (int j = z; j < Math.min(NZ, z + d); j++) m[i * NZ + j] = kind == 0;
        }
        return m;
    }

    /** The cells within {@code rim} of the edge emptied. */
    private static float[] middle(float[] a, int rim) {
        float[] o = a.clone();
        for (int i = 0; i < NX; i++) for (int j = 0; j < NZ; j++) if (i < rim || j < rim || i >= NX - rim || j >= NZ - rim) o[i * NZ + j] = 0f;
        return o;
    }

    @Test
    void theMiddlesDistancesAreTheWholesOwn() {
        Random rnd = new Random(21);
        for (int round = 0; round < 200; round++) {
            boolean[] m = mask(rnd);
            float cap = round % 5 == 0 ? 7.5f : 40f;
            float[] whole = GardensMath.edt(m, NX, NZ, cap);
            int rim = rnd.nextInt(33);
            assertArrayEquals(middle(whole, rim), GardensMath.edt(m, NX, NZ, cap, rim), "a rim of " + rim);
            if (round % 20 != 0) continue;
            // and the whole's are the plain ones: to the nearest false cell, cut at the cap
            for (int q = 0; q < 200; q++) {
                int i = rnd.nextInt(NX), j = rnd.nextInt(NZ);
                double best = cap;
                for (int ii = 0; ii < NX; ii++) for (int jj = 0; jj < NZ; jj++) if (!m[ii * NZ + jj]) best = Math.min(best, Math.sqrt((i - ii) * (i - ii) + (j - jj) * (j - jj)));
                assertEquals((float) best, whole[i * NZ + j], "at " + i + " " + j);
            }
        }
    }

    @Test
    void theMiddlesBlurIsTheWholesOwn() {
        Random rnd = new Random(22);
        for (int round = 0; round < 60; round++) {
            float[] a = new float[NX * NZ];
            for (int i = 0; i < a.length; i++) a[i] = rnd.nextInt(4) == 0 ? 0f : rnd.nextFloat() * 40f;
            double sigma = round % 2 == 0 ? 1.5 : 1.2;
            int rim = rnd.nextInt(33), reach = GardensMath.reach(sigma);
            float[] want = middle(GardensMath.gaussian(a, NX, NZ, sigma), rim);
            // what lies beyond the blur's reach of the kept cells may hold anything
            for (int i = 0; i < NX; i++) for (int j = 0; j < NZ; j++) if (i < rim - reach || j < rim - reach || i >= NX - rim + reach || j >= NZ - rim + reach) a[i * NZ + j] = Float.NaN;
            assertArrayEquals(want, GardensMath.gaussian(a, NX, NZ, sigma, rim), "a rim of " + rim + ", sigma " + sigma);
        }
    }
}
