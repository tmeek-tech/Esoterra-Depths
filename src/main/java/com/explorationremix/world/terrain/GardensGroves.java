package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensKinds.BLACKLIGHT;
import static com.explorationremix.world.terrain.GardensNoise.hash2;
import static com.explorationremix.world.terrain.GardensNoise.n2;
import static com.explorationremix.world.terrain.GardensNoise.ramp;
import static com.explorationremix.world.terrain.GardensPlan.SEAL;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static com.explorationremix.world.terrain.GardensVents.*;

/**
 * The Blacklight Caps as part of the Deep Gardens' dressing (0.48.2; Taran: "Can you update the Deep Gardens so that
 * blacklight caps feel more integrated"). Until then a feature strewed rings of them over the finished caves by a grid of
 * its own, blind to what grew there. Now they take the light the glow mats leave them: the neon crowds round the vents,
 * the caps stand in the dusk where its light gives out ({@link #dusk}), and past them hang the glowworms in the dark. In a
 * Blacklight Grove (GardensKinds) they take the vents' ground too:
 * <ul>
 * <li>{@link #giants}: wide dark parasols on thin bent stems, under which the neon giants give way;</li>
 * <li>{@link #caps}: small ones in huddles and rings on the floors, thickest at the giants' feet, and in shelves up the
 * dead chimneys, the spires and the dripstone;</li>
 * <li>{@link #ores}: the rock under a huddle often holds a mineral that glows in their light.</li>
 * </ul>
 * All of it grows with the depth, by band: a few huddles in the Seep Beds, groves with young giants in the Chimney Halls,
 * the tallest in the Vent Domes. Like the rest of the dressing every choice reads world hashes, noise and the blocks
 * within a few columns, so tiles agree at their seams.
 */
final class GardensGroves {
    /** A giant's cap, the ores that glow under it, the small caps (colour 0 to 2: one to three; the plant bit: on a wall). */
    static final byte BCAP = 15, ORE = 16, BLCAP = 17;

    // per band: bottom (Vent Domes), middle (Chimney Halls), top (Seep Beds)
    /** The widest cap, the tallest stem; none stand in the Seep Beds. */
    static final double[] CAP_R = {5.8, 3.8, 0}, STEM_MAX = {15, 9, 0};
    /** How thickly the huddles stand inside a grove, and in the dusk round the neon elsewhere. */
    static final double[] IN_GROVE = {1.0, 0.8, 0.34}, IN_DUSK = {0.5, 0.38, 0.10};
    /** The huddles' lattice (blocks) and their radii. */
    static final double HUDDLE = 9.0, HUDDLE_LO = 1.5, HUDDLE_HI = 4.4;
    /** How far a giant's own huddle reaches from its stem, and the furthest any huddle's blocks lie from its middle. */
    static final double FOOT = 3.6;

    private final GardensDress d;
    private final int nx, nz, sx;
    private final byte[] mat, vpart;
    private final long seed;
    /** The floor blocks round the giants' stems: each its share of caps (0 none), by block, near the tile. */
    private final java.util.Map<Integer, Double> feet = new java.util.HashMap<>();

    GardensGroves(GardensDress d) {
        this.d = d;
        nx = d.nx;
        nz = d.nz;
        sx = d.sx;
        mat = d.mat;
        vpart = d.vpart;
        seed = d.plan.seed;
    }

    /** How much a column belongs to a Blacklight Grove, 0 to 1. */
    private double grove(int q) { return d.kw[BLACKLIGHT][q]; }

    // ================================================================================================ the giants

    /**
     * The giants: at the peaks of a slow noise, as the neon ones, in a grove and as often as the grove has the column.
     * They need no light. The stem is thin and bends once on its way up; the cap is a shell, one block thick and a little
     * vaulted, its rim turned down, so that from under it one looks up into its gills. Now and then a tall one carries a
     * collar halfway. Returns how many.
     */
    int giants(short[] down, short[] up, boolean[] keep, int[] pm) {
        double[] fv = new double[nx * nz];
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int q = i * nz + j;
                fv[q] = grove(q) > 0 ? n2(pm, (d.x0 + i) / 6.0, (d.z0 + j) / 6.0) : -9;
            }
        int n = 0;
        for (int i = 8; i < nx - 8; i++)
            for (int j = 8; j < nz - 8; j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j, base = q * SY;
                double v0 = fv[q];
                if (v0 < 0.12) continue;
                boolean peak = true;
                for (int a = -3; a <= 3 && peak; a++)
                    for (int c = -3; c <= 3; c++) if ((a != 0 || c != 0) && fv[(i + a) * nz + j + c] > v0) { peak = false; break; }
                if (!peak || hash2(seed + 5411, wx, wz) >= grove(q)) continue;
                for (int y = SEAL + 1; y < SY - 14; y++) {
                    int b = base + y;
                    if (mat[b] != AIR || down[b] != 0 || vpart[b] != 0 || keep[b]) continue;
                    int k = d.storeyAt(q, y + 1), bd = d.f.dom[k][q];
                    if (bd == 2 || d.f.vw[k][q] >= 1.0 || !GardensField.holds(mat[b - 1])) continue;
                    int room = up[b];
                    if (room < 8) continue;
                    long h = Hashing.mix(seed + 5412, wx, y, wz);
                    if (grow(i, j, y, room, bd, h, keep)) n++;
                }
            }
        return n;
    }

    private boolean grow(int i, int j, int y, int room, int bd, long h, boolean[] keep) {
        int tall = (int) Math.min(room - 4.0, 3.5 + (room - 6) * (0.12 + 0.6 * Hashing.unit(h, 1)));
        tall = Math.max(3, Math.min(tall, (int) STEM_MAX[bd]));
        double r = 2.2 + (CAP_R[bd] - 2.2) * Math.min(1.0, (tall - 2.0) / 7.0) * (0.55 + 0.45 * Hashing.unit(h, 2));
        // the stem bends a block to one side partway up
        int way = (int) (4 * Hashing.unit(h, 3)), di = way == 0 ? 1 : way == 1 ? -1 : 0, dj = way == 2 ? 1 : way == 3 ? -1 : 0;
        int bend = tall >= 5 ? 1 + (int) ((tall - 2) * (0.3 + 0.4 * Hashing.unit(h, 4))) : tall + 9;
        int ti = i, tj = j;
        for (int s = 0; s < tall + 2; s++) {
            if (s == bend) {
                ti = i + di;
                tj = j + dj;
                if (!clear(ti, tj, y + s - 1, keep)) return false;
            }
            if (!clear(ti, tj, y + s, keep)) return false;
        }
        ti = i;
        tj = j;
        for (int s = 0; s < tall; s++) {
            if (s == bend) {
                ti = i + di;
                tj = j + dj;
                mat[at(ti, tj, y + s - 1)] = STEM;
            }
            mat[at(ti, tj, y + s)] = STEM;
            // a thicker foot under a wide cap
            if (r >= 4.2 && s < tall * 0.22)
                for (int[] e : FOUR) {
                    int o = at(i + e[0], j + e[1], y + s);
                    if (mat[o] == AIR && vpart[o] == 0 && !keep[o] && (s > 0 || GardensField.holds(mat[o - 1]))) mat[o] = STEM;
                }
        }
        cap(ti, tj, y + tall, r, h, keep);
        if (tall >= 10 && Hashing.unit(h, 5) < 0.4) cap(ti, tj, y + Math.max(bend + 2, (int) (tall * 0.62)), r * 0.52, h + 1, keep);
        return true;
    }

    /** A cap whose rim starts at row {@code y}: a vaulted shell with its rim turned down a block. */
    private void cap(int ci, int cj, int y, double r, long h, boolean[] keep) {
        double rise = r >= 4.4 ? 2 : r >= 2.6 ? 1 : 0, ph = 6.283 * Hashing.unit(h, 6), wob = 0.07 + 0.06 * Hashing.unit(h, 7);
        int ri = (int) (r * 1.15) + 1;
        for (int a = -ri; a <= ri; a++)
            for (int c = -ri; c <= ri; c++) {
                int xi = ci + a, zj = cj + c;
                if (xi < 0 || zj < 0 || xi >= nx || zj >= nz) continue;
                double dd = Math.sqrt(a * a + c * c), rr = r * (1 + wob * Math.sin(3 * Math.atan2(c, a) + ph));
                if (dd > rr) continue;
                double e = dd / rr, e2 = Math.min(1, (dd + 1) / rr);
                int gills = gills(a, c), top = y + (int) Math.rint(rise * (1 - e * e)), bot = Math.min(top, y + (int) Math.rint(rise * (1 - e2 * e2)));
                if (r >= 2.6 && dd > rr - 1.15) bot = y - 1;
                for (int yy = bot; yy <= top; yy++) {
                    int o = at(xi, zj, yy);
                    if (yy >= SY - SEAL || mat[o] != AIR || vpart[o] != 0 || keep[o]) continue;
                    mat[o] = BCAP;
                    d.colour[o] = (byte) gills;
                }
            }
    }

    /**
     * Which way the gills under a cap run at a column (dx, dz) from its middle: always outward, in the nearest of eight
     * directions. In a quarter turn dz over dx is 0, 1/2, 1 and 2, which run on from block to block; 4 to 7 are those
     * turned a quarter clockwise seen from above (the block's property {@code gills}).
     */
    static int gills(int dx, int dz) {
        if (dx == 0 && dz == 0) return 0;
        double a = Math.toDegrees(Math.atan2(dz, dx));
        a = a < 0 ? a + 180 : a >= 180 ? a - 180 : a;
        boolean turned = a >= 90;
        if (turned) a -= 90;
        // halfway between the four: 13, 36, 54 and 77 degrees
        int k = a < 13.3 ? 0 : a < 35.8 ? 1 : a < 54.2 ? 2 : a < 76.7 ? 3 : 4;
        return k == 4 ? (turned ? 0 : 4) : k + (turned ? 4 : 0);
    }

    private int at(int i, int j, int y) { return (i * nz + j) * SY + y; }

    private boolean clear(int i, int j, int y, boolean[] keep) {
        if (y >= SY - SEAL) return false;
        int b = at(i, j, y);
        return mat[b] == AIR && vpart[b] == 0 && !keep[b];
    }

    static final int[][] FOUR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    // ================================================================================================ the small ones

    /** Where the neon's light gives out: 0 in the full light and in the dark, 1 in the dusk between. {@code lt}: of the mats' bar. */
    static double dusk(double lt) { return ramp(lt, 0.03, 0.22) * (1.0 - ramp(lt, 0.85, 1.5)); }

    /** The share of caps a floor spot takes from the huddles of the lattice round it (0 none), and into {@code out} which huddle's hash. */
    private double huddle(int wx, int wz, int k, double thick, long[] out) {
        int ci = (int) Math.floor(wx / HUDDLE), cj = (int) Math.floor(wz / HUDDLE);
        double best = 0;
        for (int a = -1; a <= 1; a++)
            for (int c = -1; c <= 1; c++) {
                long h = Hashing.mix(seed + 5421, ci + a, k, cj + c);
                if (Hashing.unit(h, 1) >= thick) continue;
                double px = (ci + a + Hashing.unit(h, 2)) * HUDDLE - wx - 0.5, pz = (cj + c + Hashing.unit(h, 3)) * HUDDLE - wz - 0.5;
                double u = Hashing.unit(h, 4), r = HUDDLE_LO + (HUDDLE_HI - HUDDLE_LO) * u * u, e = Math.sqrt(px * px + pz * pz) / r;
                if (e > 1.12) continue;
                // the wide ones are mostly rings, as a mushroom's threads spread out and leave the middle spent
                double p = r > 2.7 && Hashing.unit(h, 5) < 0.75 ? 0.8 - 2.6 * Math.abs(e - 0.8) : 0.8 * (1 - e * e);
                if (p > best) {
                    best = p;
                    out[0] = h;
                }
            }
        return best;
    }

    /** Notes the floor round each giant's stem, whose own huddle grows there (after the last step that moves rock). */
    private void findFeet(int reach) {
        int r = (int) Math.ceil(FOOT);
        for (int i = d.iFrom(reach + r, r); i < d.iTo(reach + r, r); i++)
            for (int j = d.jFrom(reach + r, r); j < d.jTo(reach + r, r); j++) {
                int q = i * nz + j;
                if (grove(q) <= 0) continue;
                for (int y = SEAL + 2; y < SY - 3; y++) {
                    int b = q * SY + y;
                    if (mat[b] != STEM || mat[b - 1] == STEM || !GardensField.holds(mat[b - 1]) || !dark(b)) continue;
                    for (int a = -r; a <= r; a++)
                        for (int c = -r; c <= r; c++) {
                            double dd = Math.sqrt(a * a + c * c);
                            if (dd > FOOT || dd < 0.9) continue;
                            for (int yy = y - 2; yy <= y + 1; yy++) {
                                int f = at(i + a, j + c, yy - 1);
                                if (yy >= SEAL + 2 && d.plantFloor(f)) feet.merge(f, 0.62 * (1 - (dd - 0.9) / (FOOT - 0.4)), Math::max);
                            }
                        }
                }
            }
    }

    /** Whether the stem at block b is a dark giant's: the first cap over its run (or beside it) is one. */
    private boolean dark(int b) {
        for (int y = 0; y < 20; y++) {
            for (int[] e : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                int o = b + y + e[0] * sx + e[1] * SY;
                if (o < 0 || o >= mat.length) continue;
                if (mat[o] == BCAP) return true;
                if (mat[o] == CAP) return false;
            }
        }
        return false;
    }

    /**
     * The small caps on the floors: huddles and rings on a lattice of their own, as thick as the place asks (a grove; the
     * dusk round the neon elsewhere), and round every dark giant's stem. One to three to a block, the most in a huddle's
     * middle. The mats stay the neon's. Returns blocks.
     */
    int caps(float[] heat) {
        long hs = seed + 5431;
        long[] which = new long[1];
        findFeet(0);
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                double g = grove(q);
                for (int y = SEAL + 2; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (!d.plantFloor(b) || mat[b] == MAT || mat[b + 2] != AIR) continue;
                    int k = d.storeyAt(q, y + 1);
                    double thick = Math.max(g * d.table(IN_GROVE, k, q), (1 - g) * d.table(IN_DUSK, k, q) * dusk(heat[b + 1] / d.matBar(k, q)));
                    double p = thick <= 0 ? 0 : huddle(wx, wz, k, thick, which);
                    Double foot = feet.get(b);
                    if (foot != null) p = Math.max(p, foot);
                    if (mat[b] == GardensDress.MATE) p *= 0.5;
                    if (p <= 0) continue;
                    long h = Hashing.mix(hs, wx, y, wz);
                    if (Hashing.unit(h, 1) >= p) continue;
                    int many = (int) Math.min(2, p * 2.2 + 1.5 * Hashing.unit(h, 2) - 0.5);
                    d.plant(b + 1, BLCAP, Math.max(0, many), false);
                    n++;
                }
            }
        return n;
    }

    /** The shelves' clumps: a lattice of balls (blocks across, blocks up), as the tube worms'. */
    static final double SHELF_CELL = 6.0, SHELF_CELL_Y = 7.0;

    /**
     * Shelves of caps on walls: up the dead chimneys, the spires, the black dripstone and the dark giants' own stems, in
     * climbing clumps, up to {@code 14} rows over a floor. Returns blocks.
     */
    int shelves(float[] heat, short[] down) {
        long hs = seed + 5441;
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                double g = grove(q);
                for (int y = SEAL + 3; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (mat[b] != AIR || vpart[b] != 0 || mat[b - 1] != AIR || mat[b + 1] != AIR || down[b] > 14) continue;
                    double hold = 0;
                    for (int[] e : FOUR) {
                        int o = b + e[0] * sx + e[1] * SY;
                        byte m = mat[o];
                        hold = Math.max(hold, m == DEAD || m == VDEAD ? 1 : m == GardensDress.SKIN || m == DRIP ? 0.5 : m == STEM ? 0.35 : m == LIVE || m == VLIVE ? 0.25 : 0);
                    }
                    if (hold <= 0) continue;
                    int k = d.storeyAt(q, y - down[b] + 1);
                    double thick = Math.max(g * d.table(IN_GROVE, k, q), (1 - g) * d.table(IN_DUSK, k, q) * 0.6 * dusk(heat[b] / d.matBar(k, q)));
                    if (thick <= 0) continue;
                    double c = clump(wx, y, wz, thick * hold);
                    if (c >= 1) continue;
                    long h = Hashing.mix(hs, wx, y, wz);
                    if (Hashing.unit(h, 1) >= 0.72 * (1 - c * c)) continue;
                    d.plant(b, BLCAP, Hashing.unit(h, 2) < 0.4 ? 0 : Hashing.unit(h, 3) < 0.6 ? 1 : 2, true);
                    n++;
                }
            }
        return n;
    }

    private double clump(int x, int y, int z, double thick) {
        int cx = (int) Math.floor(x / SHELF_CELL), cy = (int) Math.floor(y / SHELF_CELL_Y), cz = (int) Math.floor(z / SHELF_CELL);
        double best = 9;
        for (int a = -1; a <= 1; a++)
            for (int e = -1; e <= 1; e++)
                for (int c = -1; c <= 1; c++) {
                    long h = Hashing.mix(seed + 5442, cx + a, cy + e, cz + c);
                    if (Hashing.unit(h, 1) >= thick) continue;
                    double mx = (cx + a + Hashing.unit(h, 2)) * SHELF_CELL - x - 0.5, my = (cy + e + Hashing.unit(h, 3)) * SHELF_CELL_Y - y - 0.5,
                            mz = (cz + c + Hashing.unit(h, 4)) * SHELF_CELL - z - 0.5, r = 1.8 + 2.0 * Hashing.unit(h, 5);
                    best = Math.min(best, Math.sqrt(mx * mx + 0.45 * my * my + mz * mz) / r);
                }
        return best;
    }

    // ================================================================================================ the ores

    /**
     * Under two huddles of three the plain rock holds an ore that glows in their light: scheelite blue-white, powellite
     * yellow, up to three deep. Returns blocks.
     */
    int ores(float[] heat) {
        long[] which = new long[1];
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                double g = grove(q);
                for (int y = SEAL + 2; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (GardensField.holds(mat[b + 1]) || !GardensField.holds(mat[b]) || vpart[b] != 0) continue;
                    int k = d.storeyAt(q, y + 1);
                    double thick = Math.max(g * d.table(IN_GROVE, k, q), (1 - g) * d.table(IN_DUSK, k, q) * dusk(heat[b + 1] / d.matBar(k, q)));
                    if (thick <= 0) continue;
                    double p = huddle(wx, wz, k, thick, which);
                    double ore = Hashing.unit(which[0], 6);
                    if (p <= 0 || ore < 1 / 3.0) continue;
                    for (int e = 0; e < 3; e++) {
                        int o = b - e;
                        if (mat[o] != ROCK || vpart[o] != 0 || Hashing.unit(Hashing.mix(seed + 5451, wx, y - e, wz), 1) >= 0.5 - 0.1 * e) continue;
                        mat[o] = ORE;
                        d.colour[o] = (byte) (ore < 2 / 3.0 ? 0 : 1);
                        n++;
                    }
                }
            }
        return n;
    }
}
