package com.explorationremix.world.terrain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.explorationremix.world.terrain.GardensBits.W;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A window's blocks as bits: every question asked of 64 rows at once against the same one asked block by block. */
class GardensBitsTest {
    private static final int NX = 7, NZ = 9;

    /** Columns full, empty, with a few runs and strewn. */
    private static boolean[] window(Random rnd) {
        boolean[] a = new boolean[NX * NZ * SY];
        for (int q = 0; q < NX * NZ; q++) {
            int kind = rnd.nextInt(5);
            boolean on = rnd.nextBoolean();
            for (int y = 0; y < SY; y++) {
                if (kind == 2 && rnd.nextInt(20) == 0) on = !on;
                a[q * SY + y] = kind == 0 ? false : kind == 1 ? true : kind == 2 ? on : rnd.nextInt(kind == 3 ? 2 : 40) == 0;
            }
        }
        return a;
    }

    private static long[] bits(boolean[] a) {
        long[] b = new long[a.length >> 6];
        for (int i = 0; i < a.length; i++) if (a[i]) GardensBits.set(b, i);
        return b;
    }

    @Test
    void aColumnsRowsAreFoundAsBlockByBlock() {
        Random rnd = new Random(3);
        for (int round = 0; round < 20; round++) {
            boolean[] a = window(rnd);
            long[] b = bits(a);
            for (int i = 0; i < a.length; i++) assertEquals(a[i], GardensBits.get(b, i));
            for (int q = 0; q < NX * NZ; q++) {
                int o = q * W, c = q * SY;
                boolean[] row = java.util.Arrays.copyOfRange(a, c, c + SY);
                long[] packed = new long[W];
                GardensBits.pack(row, packed, 0);
                assertArrayEquals(java.util.Arrays.copyOfRange(b, o, o + W), packed);
                boolean any = false;
                for (boolean v : row) any |= v;
                assertEquals(!any, GardensBits.none(b, o));
                for (int y = 0; y <= SY; y++) {
                    int up = y, open = y;
                    while (up < SY && !row[up]) up++;
                    while (open < SY && row[open]) open++;
                    assertEquals(up, GardensBits.next(b, o, y));
                    assertEquals(open, GardensBits.firstOpen(b, o, y));
                    int to = rnd.nextInt(SY), first = y;
                    while (first <= to && first < SY && !row[first]) first++;
                    if (y < SY) assertEquals(y <= to && first <= to ? first : -1, GardensBits.first(b, o, y, to));
                    int under = y - 1, hole = y - 1;
                    while (under >= 0 && !row[under]) under--;
                    while (hole >= 0 && row[hole]) hole--;
                    assertEquals(under, GardensBits.last(b, o, y - 1));
                    assertEquals(hole, GardensBits.lastOpen(b, o, y - 1));
                    if (y >= 2 && y <= SY - 3) {
                        int five = 0;
                        for (int d = 0; d < 5; d++) if (row[y - 2 + d]) five |= 1 << d;
                        assertEquals(five, GardensBits.five(b, o, y));
                    }
                }
                for (int up = 1; up < 64; up += 1 + rnd.nextInt(9))
                    for (int y = 0; y < SY; y++) {
                        assertEquals(y + up < SY && row[y + up], (GardensBits.over(b, o, y >> 6, up) >>> y & 1L) != 0);
                        assertEquals(y - up >= 0 && row[y - up], (GardensBits.under(b, o, y >> 6, up) >>> y & 1L) != 0);
                    }
                for (int y = 0; y < SY; y++) {
                    boolean near = false;
                    for (int d = -2; d <= 2; d++) near |= y + d >= 0 && y + d < SY && row[y + d];
                    assertEquals(near, (GardensBits.within2(packed, y >> 6) >>> y & 1L) != 0);
                }
                int from = rnd.nextInt(SY), to = from + rnd.nextInt(SY - from);
                boolean on = rnd.nextBoolean();
                GardensBits.fill(b, o, from, to, on);
                java.util.Arrays.fill(a, c + from, c + to + 1, on);
                for (int y = 0; y < SY; y++) assertEquals(a[c + y], GardensBits.get(b, c + y));
            }
        }
    }

    @Test
    void whatSpreadsReachesEveryColumnOfTheDisc() {
        Random rnd = new Random(4);
        for (double reach : new double[]{1.0, 2.0, 2.5, 3.2}) {
            boolean[] a = window(rnd);
            boolean[] want = new boolean[a.length];
            for (int i = 0; i < NX; i++)
                for (int j = 0; j < NZ; j++)
                    for (int ii = 0; ii < NX; ii++)
                        for (int jj = 0; jj < NZ; jj++) {
                            if ((i - ii) * (i - ii) + (j - jj) * (j - jj) > reach * reach) continue;
                            for (int y = 0; y < SY; y++) want[(i * NZ + j) * SY + y] |= a[(ii * NZ + jj) * SY + y];
                        }
            assertArrayEquals(bits(want), GardensBits.spread(bits(a), NX, NZ, reach), "within " + reach);
        }
    }

    @Test
    void theCodesAreToldApartByteByByte() {
        Random rnd = new Random(6);
        byte[] a = new byte[NX * NZ * SY];
        for (int most : new int[]{3, 12, 32, 256})
            for (int round = 0; round < 6; round++) {
                for (int i = 0; i < a.length; i++) a[i] = (byte) rnd.nextInt(most);
                byte c1 = (byte) rnd.nextInt(most), c2 = (byte) rnd.nextInt(most), c3 = (byte) (1 + rnd.nextInt(most - 1)), c4 = (byte) (1 + rnd.nextInt(most - 1));
                boolean[] neither = new boolean[a.length], one = new boolean[a.length];
                for (int i = 0; i < a.length; i++) {
                    neither[i] = a[i] != c1 && a[i] != c2;
                    one[i] = a[i] == c3 || a[i] == c4;
                }
                assertArrayEquals(bits(neither), GardensBits.neither(a, c1, c2), "neither " + c1 + " nor " + c2);
                assertArrayEquals(bits(one), GardensBits.oneOf(a, c3, c4), "one of " + c3 + " and " + c4);
            }
        assertThrows(IllegalArgumentException.class, () -> GardensBits.oneOf(a, (byte) 3, (byte) 0));
    }

    @AfterEach
    void noProbe() { GardensDress.PROBE = null; }

    /**
     * The dressing asks its bits, not its blocks, what is solid: after every step of it, on a tile with a bit of
     * everything, the two still say the same (the plants are laid last and are air to all of it).
     */
    @Test
    void theDressingsBitsAreItsBlocks() {
        List<String> wrong = new ArrayList<>();
        int[] solids = {0, 0, 0};
        GardensDress.PROBE = d -> {
            for (int b = 0; b < d.mat.length; b++) {
                byte m = d.mat[b];
                boolean plant = GardensField.plant(m), solid = m != GardensVents.AIR && m != GardensVents.OIL && !plant;
                if (solid) solids[0]++;
                if (plant) solids[1]++;
                if (m == GardensVents.OIL) solids[2]++;
                if (solid != GardensBits.get(d.solid, b)) wrong.add(m + " at " + b % SY + " of column " + b / SY);
            }
        };
        new Terrain(TerrainSettings.defaults(), -64, 8675309L).gardens.tileAt(1336, 1888);
        System.out.println("theDressingsBitsAreItsBlocks: " + solids[0] + " solid blocks, " + solids[1] + " plants, " + solids[2] + " of oil");
        assertTrue(solids[0] > 1_000_000 && solids[1] > 100 && solids[2] > 100);
        assertEquals(List.of(), wrong.stream().limit(20).toList(), wrong.size() + " blocks");
        assertFalse(solids[0] == 208 * 208 * SY);
    }
}
