package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensKinds.PLUMES;
import static com.explorationremix.world.terrain.GardensPlan.K;
import static com.explorationremix.world.terrain.GardensPlan.SEAL;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static com.explorationremix.world.terrain.GardensVents.*;

/**
 * The Plume Fields' small chimneys (0.48.2): between the great vents the floor there breaks into clusters of young ones,
 * two to five blocks high, each with a glowing tip in the colour the ground has there, on blackstone, with tube worms
 * crowding round their feet. They are live spires like the others ({@link GardensDress#spires}), so the mats, the grass
 * and the neon giants find their light by themselves. They stand a step apart and stay low, so that the view runs on over
 * them; none in the Seep Beds, which have no vents. Every choice reads world hashes and the blocks of its own column and
 * the ones beside it, so tiles agree at their seams.
 */
final class GardensSmokers {
    /** One cluster at most to a storey's cell of this many blocks, and the chimneys' spacing along a sunflower's spiral. */
    static final double CELL = 14.0, SPACING = 1.45;
    /** The fewest and the most chimneys of a cluster. */
    static final int LEAST = 4, MOST = 13;
    // per band: bottom (Vent Domes), middle (Chimney Halls), top (Seep Beds)
    /** The share of the cells with a cluster, and how tall its middle ones grow. */
    static final double[] SHARE = {0.9, 0.8, 0}, TALL = {5.0, 4.0, 0};
    /** The room over a chimney's floor. */
    private static final int ROOM = 9;
    /** How far (columns) the worms and the blackstone lie from a chimney. */
    private static final int FOOT = 3;

    private final GardensDress d;
    private final int nx, nz, sx;
    private final byte[] mat, vpart;
    private final long seed;

    GardensSmokers(GardensDress d) {
        this.d = d;
        nx = d.nx;
        nz = d.nz;
        sx = d.sx;
        mat = d.mat;
        vpart = d.vpart;
        seed = d.plan.seed;
    }

    /**
     * The chimneys, on the floors as the caves left them, the tallest in a cluster's middle; the taller ones with a glowing
     * bead further down. {@code pcol}: the mats' colour field. Returns how many.
     */
    int chimneys(short[] down, short[] up, boolean[] keep, int[] pcol) {
        double r = SPACING * Math.sqrt(MOST) + 1;
        GardensDress.IntList at = new GardensDress.IntList(), tall = new GardensDress.IntList(), hue = new GardensDress.IntList(), bead = new GardensDress.IntList();
        for (int ci = (int) Math.floor((d.x0 - r) / CELL); ci * CELL <= d.x0 + nx + r; ci++)
            for (int cj = (int) Math.floor((d.z0 - r) / CELL); cj * CELL <= d.z0 + nz + r; cj++)
                for (int k = 0; k < K; k++) {
                    long h = Hashing.mix(seed + 5461, ci, k, cj);
                    double mx = (ci + Hashing.unit(h, 2)) * CELL, mz = (cj + Hashing.unit(h, 3)) * CELL, turn = 6.2832 * Hashing.unit(h, 4);
                    int many = LEAST + (int) ((MOST - LEAST + 1) * Hashing.unit(h, 5));
                    for (int m = 0; m < many; m++) {
                        double e = Math.sqrt(m / (double) many), a = turn + 2.39996 * m, rr = SPACING * Math.sqrt(m);
                        int i = (int) Math.floor(mx + rr * Math.cos(a)) - d.x0, j = (int) Math.floor(mz + rr * Math.sin(a)) - d.z0;
                        if (i < 2 || j < 2 || i >= nx - 2 || j >= nz - 2) continue;
                        int q = i * nz + j;
                        if (d.kw[PLUMES][q] <= 0 || Hashing.unit(h, 1) >= d.kw[PLUMES][q] * d.table(SHARE, k, q)) continue;
                        int b = floor(i, j, k, down, up, keep);
                        if (b < 0) continue;
                        double most = 1.4 + (d.table(TALL, k, q) - 1.4) * (1 - 0.75 * e) * (0.65 + 0.35 * Hashing.unit(h, 10 + m));
                        int n = (int) Math.max(m == 0 ? 3 : 2, Math.round(most));
                        at.add(b);
                        tall.add(m == 0 ? -n : n);
                        hue.add(d.ground(k, q, mx, mz, pcol));
                        bead.add(n >= 4 && Hashing.unit(h, 30 + m) < 0.6 ? 1 + (int) ((n - 2) * Hashing.unit(h, 50 + m)) : 0);
                    }
                }
        for (int c = 0; c < at.n; c++) {
            int b = at.a[c], n = Math.abs(tall.a[c]);
            for (int y = 0; y < n; y++) mat[b + y] = LIVE;
            mat[b + n - 1] = TIP;
            d.colour[b + n - 1] = (byte) hue.a[c];
            if (bead.a[c] > 0) {
                mat[b + bead.a[c]] = GardensDress.STREAK;
                d.colour[b + bead.a[c]] = (byte) hue.a[c];
            }
            // the middle one on a thicker foot
            if (tall.a[c] < 0)
                for (int[] f : GardensGroves.FOUR) {
                    int o = b + f[0] * sx + f[1] * SY;
                    if (mat[o] == AIR && GardensField.holds(mat[o - 1]) && vpart[o] == 0 && !keep[o]) mat[o] = LIVE;
                }
        }
        return at.n;
    }

    /** The block over storey k's floor at a column where a chimney can stand, or -1: open on every side, a step at most. */
    private int floor(int i, int j, int k, short[] down, short[] up, boolean[] keep) {
        int q = i * nz + j, base = q * SY;
        if (!d.f.foot[k][q] || d.f.vw[k][q] >= 0.6) return -1;
        int fi = (int) Math.floor(d.f.floor[k][q]);
        for (int y = Math.max(SEAL + 2, fi - 3); y <= Math.min(SY - ROOM - 2, fi + 3); y++) {
            int b = base + y;
            if (mat[b] != AIR || down[b] != 0) continue;
            if (up[b] < ROOM || vpart[b] != 0 || keep[b] || mat[b - 1] != ROCK && mat[b - 1] != TALUS) return -1;
            for (int a = -1; a <= 1; a++)
                for (int c = -1; c <= 1; c++) {
                    int o = b + a * sx + c * SY;
                    if (mat[o + 1] != AIR || mat[o + 2] != AIR || !GardensField.holds(mat[o - 1]) && !GardensField.holds(mat[o - 2])) return -1;
                }
            return b;
        }
        return -1;
    }

    private boolean live(int b) { return mat[b] == LIVE || mat[b] == TIP || mat[b] == GardensDress.STREAK; }

    /** A live chimney with a glowing tip near floor block b, the nearest: its distance, and into {@code of} its colour. */
    private double near(int i, int j, int y, int[] of) {
        double best = 9;
        for (int a = -FOOT; a <= FOOT; a++)
            for (int c = -FOOT; c <= FOOT; c++) {
                double e = Math.sqrt(a * a + c * c);
                if (e >= best || i + a < 0 || j + c < 0 || i + a >= nx || j + c >= nz) continue;
                int o = ((i + a) * nz + j + c) * SY + y + 1;
                if (!live(o) && !live(o + 1) || vpart[o] != 0) continue;
                for (int s = 0; s < 18; s++)
                    if (mat[o + s] == TIP) {
                        best = e;
                        of[0] = d.colour[o + s] & 3;
                        break;
                    } else if (s > 0 && !live(o + s)) break;
            }
        return best;
    }

    /** Blackstone dithered into the rock round them, as round the great vents. Returns blocks. */
    int aprons() {
        int n = 0;
        int[] of = new int[1];
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j;
                if (d.kw[PLUMES][q] <= 0) continue;
                for (int y = SEAL + 2; y < SY - 20; y++) {
                    int b = q * SY + y;
                    if (mat[b] != ROCK || GardensField.holds(mat[b + 1]) || vpart[b] != 0) continue;
                    double e = near(i, j, y, of);
                    if (Hashing.unit(Hashing.mix(seed + 5471, d.x0 + i, y, d.z0 + j), 1) >= 1.1 - 0.27 * e) continue;
                    mat[b] = GardensDress.VBASE;
                    n++;
                }
            }
        return n;
    }

    /** Tube worms round their feet, in their tips' colour, tall by the rock and thin further out. Returns blocks. */
    int worms() {
        long hs = seed + 5472, hc = seed + 5322;
        int n = 0;
        int[] of = new int[1];
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                double plume = d.kw[PLUMES][q];
                if (plume <= 0) continue;
                for (int y = SEAL + 2; y < SY - 20; y++) {
                    int b = q * SY + y;
                    if (!d.plantFloor(b) || mat[b + 2] != AIR) continue;
                    double e = near(i, j, y, of);
                    if (e > FOOT) continue;
                    double f = GardensDress.clump(hc, wx, y + 1, wz), p = plume * (1.05 - 0.26 * e) * (f < 1 ? 1 : 0.35);
                    if (Hashing.unit(Hashing.mix(hs, wx, y, wz), 1) >= p) continue;
                    d.plant(b + 1, GardensDress.WORM, of[0], e < 1.5 && f < 1);
                    n++;
                }
            }
        return n;
    }
}
