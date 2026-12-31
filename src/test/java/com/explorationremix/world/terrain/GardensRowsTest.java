package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static com.explorationremix.world.terrain.GardensPlan.K;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Deep Gardens' noises worked out for a row of columns, and up a column, against the plain ones they stand in for: bit
 * for bit, since a block that rounds the other way in one of them would be another land ({@link GardensRows},
 * {@link GardensRowNoise}, {@link GardensColumnNoise}). A single storey of a column, too, against a whole window's.
 */
class GardensRowsTest {
    private final List<String> bad = new ArrayList<>();
    private int asked;

    private void same(String what, int k, int x, int z, float plain, float row) {
        asked++;
        if (Float.floatToRawIntBits(plain) != Float.floatToRawIntBits(row)) bad.add(what + " " + k + " at " + x + " " + z + ": " + plain + ", by rows " + row);
    }

    private void same(String what, double plain, double row) {
        asked++;
        if (Double.doubleToRawLongBits(plain) != Double.doubleToRawLongBits(row)) bad.add(what + ": " + plain + ", by rows " + row);
    }

    /** Every field of a column, on every storey, and the three bits a storey the lighter tiles keep; one row in four beside a gate. */
    @Test
    void aRowsColumnsAreTheColumnsOwn() {
        Random rnd = new Random(5);
        int gates = 0;
        for (long seed : new long[]{8675309L, 1234567890123L}) {
            GardensPlan p = new Terrain(TerrainSettings.defaults(), -64, seed).gardens.plan;
            GardensRows r = new GardensRows(p, 208);
            GardensPlan.Col c = new GardensPlan.Col();
            int all = (1 << K) - 1;
            int[] bits = new int[208];
            for (int q = 0; q < 40; q++) {
                int x = rnd.nextInt(20000) - 10000, z = rnd.nextInt(20000) - 10000, n = q % 3 == 0 ? 64 : q % 3 == 1 ? 208 : 1 + rnd.nextInt(100);
                List<GardensGates.Gate> near = q % 4 == 0 ? p.gates.near(x, z, 3000) : List.of();
                if (!near.isEmpty()) {
                    GardensGates.Gate g = near.get(rnd.nextInt(near.size()));
                    x = (int) g.x() + rnd.nextInt(180) - 90;
                    z = (int) g.z() - rnd.nextInt(n);
                    gates++;
                }
                r.columns(x, z, n);
                for (int j = 0; j < n; j++) {
                    int zz = z + j;
                    p.column(x, zz, c, all);
                    same("heat by low ground", 0, x, zz, c.hl, r.hl[j]);
                    same("heat", 0, x, zz, c.hot, r.hot[j]);
                    same("heat alone", 0, x, zz, c.hot, p.heat(x, zz));
                    same("mound", 0, x, zz, c.mound, r.mound[j]);
                    same("low border", 0, x, zz, c.lb, r.lb[j]);
                    same("high border", 0, x, zz, c.hb, r.hb[j]);
                    same("big halls", 0, x, zz, c.big, r.big[j]);
                    same("top", 0, x, zz, c.cap6, r.cap6[j]);
                    for (int k = 0; k < K; k++) {
                        same("floor", k, x, zz, c.f[k], r.f[k][j]);
                        same("domes", k, x, zz, c.wd[k], r.wd[k][j]);
                        same("halls", k, x, zz, c.wh[k], r.wh[k][j]);
                        same("beds", k, x, zz, c.wb[k], r.wb[k][j]);
                        same("tunnel's distance", k, x, zz, c.td[k], r.td[k][j]);
                        same("tunnel's width", k, x, zz, c.tw[k], r.tw[k][j]);
                        same("rooms", k, x, zz, c.m0[k], r.m0[k][j]);
                        same("halls' height", k, x, zz, c.cv[k], r.cv[k][j]);
                        same("bed noise", k, x, zz, c.mb[k], r.mb[k][j]);
                        same("pillars", k, x, zz, c.pil[k], r.pil[k][j]);
                        same("colonnades", k, x, zz, c.col[k], r.col[k][j]);
                        same("beds' height", k, x, zz, c.hn[k], r.hn[k][j]);
                    }
                }
                float[][] rooms = new float[K][];
                for (int k = q % 2; k < K; k += 2) rooms[k] = new float[208];
                r.bits(x, z, n, bits, 0, rooms);
                for (int j = 0; j < n; j++) {
                    p.column(x, z + j, c, all);
                    int b = 0;
                    for (int k = 0; k < K; k++) {
                        if (c.m0[k] > 0f) b |= 1 << k;
                        if (c.td[k] < c.tw[k]) b |= 1 << (8 + k);
                        if (c.mb[k] > 0f && (c.pil[k] < 0.42f || c.col[k] > 0.35f)) b |= 1 << (16 + k);
                        if (rooms[k] != null) same("rooms kept", k, x, z + j, c.m0[k], rooms[k][j]);
                    }
                    if (b != bits[j]) bad.add("bits at " + x + " " + (z + j) + ": " + Integer.toHexString(b) + ", by rows " + Integer.toHexString(bits[j]));
                }
            }
        }
        System.out.println("aRowsColumnsAreTheColumnsOwn: " + asked + " numbers, " + gates + " rows beside a gate");
        assertEquals(List.of(), bad.stream().limit(20).toList(), bad.size() + " of " + asked);
    }

    /** Places near and far, close together and strewn, on the noise's own lattice lines too. */
    private static double place(Random rnd, int j) {
        return switch (j % 5) {
            case 0 -> rnd.nextInt(600) - 300;
            case 1 -> (rnd.nextInt(600) - 300) + 1e-13 * (rnd.nextInt(3) - 1);
            case 2 -> rnd.nextDouble() * 4e5 - 2e5;
            default -> rnd.nextDouble() * 40 - 20;
        };
    }

    @Test
    void theNoisesOfARowAreThePlainOnes() {
        Random rnd = new Random(7);
        int n = 208;
        GardensRowNoise r = new GardensRowNoise(n);
        double[] ax = new double[n], az = new double[n], out = new double[n], tmp = new double[3];
        for (int round = 0; round < 60; round++) {
            int[] p = GardensNoise.perm(rnd.nextInt());
            double x = place(rnd, round), z = place(rnd, round / 5), step = round % 4 == 0 ? 3.7 : 1.0 / (4 + rnd.nextInt(120));
            for (int j = 0; j < n; j++) {
                az[j] = round % 6 == 5 ? place(rnd, j) : z + j * step;
                ax[j] = round % 6 == 5 ? place(rnd, j / 3) : x + Math.sin(0.03 * j);
            }
            int from = round % 3 == 0 ? 0 : rnd.nextInt(n), to = round % 3 == 0 ? n : from + rnd.nextInt(n - from + 1), octaves = 1 + round % 3;
            r.n2(p, x, az, from, to, out);
            for (int j = from; j < to; j++) same("n2", GardensNoise.n2(p, x, az[j]), out[j]);
            r.n2(p, ax, az, from, to, out);
            for (int j = from; j < to; j++) same("n2, warped", GardensNoise.n2(p, ax[j], az[j]), out[j]);
            r.fbm2(p, x, az, octaves, from, to, out);
            for (int j = from; j < to; j++) same("fbm2", GardensNoise.fbm2(p, x, az[j], octaves), out[j]);
            r.fbm2(p, ax, az, octaves, from, to, out);
            for (int j = from; j < to; j++) same("fbm2, warped", GardensNoise.fbm2(p, ax[j], az[j], octaves), out[j]);
            double scale = 60 + round;
            r.zeroLine(p, scale, ax, az, from, to, out);
            for (int j = from; j < to; j++) same("zero line", GardensPlan.zldA(p, scale, ax[j], az[j], tmp), out[j]);
        }
        assertEquals(List.of(), bad.stream().limit(20).toList(), bad.size() + " of " + asked);
    }

    @Test
    void theNoiseUpAColumnIsThePlainOne() {
        Random rnd = new Random(11);
        for (int round = 0; round < 400; round++) {
            int[] p = GardensNoise.perm(rnd.nextInt());
            GardensColumnNoise c = new GardensColumnNoise(p);
            for (int col = 0; col < 3; col++) {
                double x = place(rnd, round + col), z = place(rnd, round / 5), scale = 3.0 + rnd.nextInt(9);
                c.at(x, z);
                for (int j = 0; j < 40; j++) {
                    // up the column a block at a time, and here and there
                    double y = round % 3 == 2 ? place(rnd, j) : (j - 7 + round % 5) / scale;
                    same("n3", GardensNoise.n3(p, x, y, z), c.n3(y));
                }
            }
        }
        assertEquals(List.of(), bad.stream().limit(20).toList(), bad.size() + " of " + asked);
    }

    /**
     * What a block's noise can come to at most ({@link GardensRock#N3_MAX}), which tells the carve and the dressing the
     * rows they needn't ask it for. A corner's gradient picks two of its three offsets, each forward or back, so a place
     * gets at most the two longest from each corner, by the corner's weight; every eighth of a cell is the same but turned.
     * Along each axis that sum climbs by at most 2.875 a unit: 1.875 of it by the weights (the steepest they get, between
     * two corners whose offsets are at most 1 apart), and 1 by the offsets.
     */
    @Test
    void theNoiseStaysWithinItsBound() {
        int n = 128;
        double most = 0;
        for (int i = 0; i <= n; i++)
            for (int j = i; j <= n; j++)
                for (int l = j; l <= n; l++) {
                    double x = i / 256.0, y = j / 256.0, z = l / 256.0, sum = 0;
                    for (int c = 0; c < 8; c++) {
                        double a = (c & 1) == 0 ? x : 1 - x, b = (c & 2) == 0 ? y : 1 - y, d = (c & 4) == 0 ? z : 1 - z;
                        sum += GardensNoise.fade(1 - a) * GardensNoise.fade(1 - b) * GardensNoise.fade(1 - d) * (a + b + d - Math.min(a, Math.min(b, d)));
                    }
                    most = Math.max(most, sum);
                }
        double between = 3 * 2.875 / 512;
        Random rnd = new Random(13);
        double seen = 0;
        for (int round = 0; round < 8; round++) {
            int[] p = GardensNoise.perm(rnd.nextInt());
            for (int j = 0; j < 250_000; j++) seen = Math.max(seen, Math.abs(GardensNoise.n3(p, rnd.nextDouble() * 256, rnd.nextDouble() * 256, rnd.nextDouble() * 256)));
        }
        System.out.println("theNoiseStaysWithinItsBound: " + most + " on the grid, " + (most + between) + " with what lies between, " + seen + " seen");
        assertTrue(most + between < GardensRock.N3_MAX, most + " and " + between);
        assertTrue(seen <= most + between, seen + " seen");
    }

    /**
     * A storey of a column asked for alone, in whatever order, is the one a window over it holds, and the one a column with
     * all its storeys does: the plans read the first, the shapes are cut by the second. Beside gates, vent halls and groves
     * too, for the halls as they are first drawn and as the vents that stand lift them.
     */
    @Test
    void aStoreyAskedForAloneIsItsWindowsOwn() {
        Random rnd = new Random(17);
        int[] beside = new int[3];
        GardensField a = new Terrain(TerrainSettings.defaults(), -64, 8675309L).gardens, b = new Terrain(TerrainSettings.defaults(), -64, 8675309L).gardens;
        for (int round = 0; round < 16; round++) {
            boolean second = round >= 12;
            int n = 20, x = second ? 1336 + rnd.nextInt(60) : rnd.nextInt(8000) - 4000, z = second ? 1888 + rnd.nextInt(60) : rnd.nextInt(8000) - 4000;
            if (round % 4 == 1) {
                List<GardensGates.Gate> gates = a.plan.gates.near(x, z, 4000);
                if (!gates.isEmpty()) {
                    GardensGates.Gate g = gates.get(rnd.nextInt(gates.size()));
                    x = (int) g.x() - 10 + rnd.nextInt(40) - 20;
                    z = (int) g.z() - 10 + rnd.nextInt(40) - 20;
                    beside[0]++;
                }
            } else if (round % 4 == 2) {
                List<GardensPlan.VHall> halls = a.plan.vhallsNear(round % K, x - 600, z - 600, x + 600, z + 600, 0);
                if (!halls.isEmpty()) {
                    GardensPlan.VHall h = halls.get(rnd.nextInt(halls.size()));
                    x = (int) h.x() - rnd.nextInt(n);
                    z = (int) h.z() - rnd.nextInt(n);
                    beside[1]++;
                }
            } else if (round % 4 == 3 && !second) {
                List<GardensGrove> groves = a.plan.grovesNear(x - 700, z - 700, x + 700, z + 700, 0);
                if (!groves.isEmpty()) {
                    GardensGrove g = groves.get(rnd.nextInt(groves.size()));
                    x = (int) g.x - rnd.nextInt(n);
                    z = (int) g.z - rnd.nextInt(n);
                    beside[2]++;
                }
            }
            GardensField.Pass pa = second ? a.passB : a.passA, pb = second ? b.passB : b.passA;
            GardensStoreys w = new GardensStoreys(a.plan, x, z, n, n, pa.use, pa);
            List<Integer> asks = new ArrayList<>();
            for (int q = 0; q < n * n * K; q++) asks.add(q);
            java.util.Collections.shuffle(asks, rnd);
            for (int ask : asks) {
                int q = ask / K, k = ask % K, wx = x + q / n, wz = z + q % n;
                // here and there the whole column at once, over what is there of it already
                GardensField.PCol c = rnd.nextInt(40) == 0 ? pb.col(wx, wz) : pb.col(k, wx, wz);
                same("floor", k, wx, wz, w.floor[k][q], c.floor[k]);
                same("ceiling", k, wx, wz, w.ceil[k][q], c.ceil[k]);
                same("halls", k, wx, wz, w.wh[k][q], c.wh[k]);
                same("beds", k, wx, wz, w.wb[k][q], c.wb[k]);
                same("domes", k, wx, wz, w.dh[k][q], c.dh[k]);
                same("lift", k, wx, wz, w.bump[k][q], c.bump[k]);
                same("roughness", k, wx, wz, w.rough(k, q), c.rough[k]);
                same("footprint", k, wx, wz, w.foot[k][q] ? 1 : 0, c.foot(k) ? 1 : 0);
                same("rooms", k, wx, wz, w.rooms[k][q] ? 1 : 0, c.rooms(k) ? 1 : 0);
                same("style", k, wx, wz, w.dominant(k, q), c.dom[k]);
            }
        }
        System.out.println("aStoreyAskedForAloneIsItsWindowsOwn: " + asked + " numbers, " + beside[0] + " windows beside a gate, " + beside[1] + " at a vent hall, " + beside[2] + " in a grove");
        assertEquals(List.of(), bad.stream().limit(20).toList(), bad.size() + " of " + asked);
        assertTrue(beside[0] > 0 && beside[1] > 0 && beside[2] > 0);
    }
}
