package com.explorationremix.world.terrain;

import java.util.List;

import static com.explorationremix.world.terrain.GardensGiants.FOUR;
import static com.explorationremix.world.terrain.GardensNoise.ramp;
import static com.explorationremix.world.terrain.GardensPlan.K;
import static com.explorationremix.world.terrain.GardensPlan.SEAL;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static com.explorationremix.world.terrain.GardensVents.*;

/**
 * What grows in the Blacklight Groves ({@link GardensGrove} says where they lie), and nowhere else (0.48.3; 0.48.2 spread it
 * over whole lands and into the dusk round every vent, which was far too much of it at once):
 * <ul>
 * <li>{@link #giants}: wide dark parasols on thin bent stems, the largest in the middle, so close that their caps lap;</li>
 * <li>{@link #caps}: small ones in huddles and rings on the floors, thickest at the giants' feet, and {@link #shelves} of
 * them up the dead chimneys, the pillars and the dripstone;</li>
 * <li>{@link #ores}: the rock under some of the huddles holds scheelite, which shines blue-white in their light.</li>
 * </ul>
 * And what is different in a Starlit Seep ({@link #seep}): the glowworms, their threads, the reeds and nothing else, which
 * GardensDress grows itself.
 *
 * <p>Like the rest of the dressing every choice reads world hashes and the blocks within a few columns, so tiles agree at
 * their seams.
 */
final class GardensGroves {
    /** A giant's cap, the ore that glows under it, the small caps (colour 0 to 2: one to three; the plant bit: on a wall). */
    static final byte BCAP = 15, ORE = 16, BLCAP = 17;

    /** The giants' lattice (blocks), the least room over a floor one needs, the widest cap and the tallest stem. */
    static final double GIANT = 9.5, CAP_R = 5.8, STEM_MAX = 14;
    static final int GIANT_ROOM = 7;
    /** The huddles' lattice, how many of its cells have one, and their radii. */
    static final double HUDDLE = 9.0, HUDDLES = 0.8, HUDDLE_LO = 1.5, HUDDLE_HI = 4.2;
    /** How far a giant's own huddle reaches from its stem. */
    static final double FOOT = 3.6;
    /** The shelves' clumps: a lattice of balls (blocks across, blocks up), how many of its cells have one. */
    static final double SHELF = 6.0, SHELF_Y = 7.0, SHELVES = 0.7;
    /** One huddle in so many has scheelite under it. */
    static final double ORES = 0.4;

    private final GardensDress d;
    private final int nx, nz, sx;
    private final byte[] mat, vpart;
    private final long seed;
    /** The groves that reach the window, and by storey how many blocks outside the nearest one a column lies (null: none near). */
    private final List<GardensGrove> near;
    private final float[][] out = new float[K][];
    /** The same for the groves alone, and for the seeps alone. */
    private final float[][] caps = new float[K][], seeps = new float[K][];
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
        near = d.plan.grovesNear(d.x0, d.z0, d.x0 + nx, d.z0 + nz, GardensGrove.NEON_BACK);
        for (GardensGrove g : near) {
            float[] o = all(out, g.k), own = all(g.seep ? seeps : caps, g.k);
            int r = (int) Math.ceil(g.R() + GardensGrove.NEON_BACK) + 1, ci = (int) Math.floor(g.x) - d.x0, cj = (int) Math.floor(g.z) - d.z0;
            for (int i = Math.max(0, ci - r); i <= Math.min(nx - 1, ci + r); i++)
                for (int j = Math.max(0, cj - r); j <= Math.min(nz - 1, cj + r); j++) {
                    float v = (float) g.out(d.x0 + i, d.z0 + j);
                    o[i * nz + j] = Math.min(o[i * nz + j], v);
                    own[i * nz + j] = Math.min(own[i * nz + j], v);
                }
            grove |= !g.seep;
        }
    }

    private float[] all(float[][] t, int k) {
        if (t[k] == null) java.util.Arrays.fill(t[k] = new float[nx * nz], 99f);
        return t[k];
    }

    private boolean grove;

    /** Whether any of a grove reaches the window. */
    boolean any() { return grove; }

    /** How far into a Starlit Seep column q lies on storey k: 0 outside, 1 from two blocks inside its edge on. */
    double seep(int k, int q) { return seeps[k] == null ? 0 : ramp(-seeps[k][q], 0, 2); }

    /** How many blocks outside the nearest grove or seep column q lies on storey k, negative inside; 99 where none is near. */
    double out(int k, int q) { return out[k] == null ? 99 : out[k][q]; }

    private boolean in(int k, int q) { return caps[k] != null && caps[k][q] < 0; }

    /** Whether column q lies in a grove on any storey. */
    private boolean under(int q) {
        for (float[] o : caps) if (o != null && o[q] < 0) return true;
        return false;
    }

    // ================================================================================================ the giants

    /**
     * The giants: one to a cell of a lattice, where the floor holds it. They need no light. The stem is thin and bends once
     * on its way up; the cap is flat and wide. Now and then a tall one carries a collar halfway. Returns how many.
     */
    int giants(GardensGiants g) {
        int n = 0;
        int c0 = (int) Math.floor(d.x0 / GIANT), c1 = (int) Math.floor((d.x0 + nx - 1) / GIANT), e0 = (int) Math.floor(d.z0 / GIANT), e1 = (int) Math.floor((d.z0 + nz - 1) / GIANT);
        for (int a = c0; a <= c1; a++)
            for (int c = e0; c <= e1; c++) {
                long h = Hashing.mix(seed + 5411, a, c, 0);
                int i = (int) Math.floor((a + 0.12 + 0.76 * Hashing.unit(h, 8)) * GIANT) - d.x0, j = (int) Math.floor((c + 0.12 + 0.76 * Hashing.unit(h, 9)) * GIANT) - d.z0;
                if (i < 1 || j < 1 || i >= nx - 1 || j >= nz - 1 || !under(i * nz + j)) continue;
                int q = i * nz + j;
                for (int y = SEAL + 1; y < SY - 12; y++) {
                    int b = q * SY + y;
                    if (!g.stands(i, j, y)) continue;
                    int k = d.storeyAt(q, y + 1);
                    if (!in(k, q) || out(k, q) > -2 || d.up(b) + 1 < GIANT_ROOM) continue;
                    if (grow(g, i, j, y, d.up(b) + 1, ramp(-out(k, q), 2, 13), h)) n++;
                }
            }
        return n;
    }

    /** One giant on the floor at row y with {@code room} rows of air; {@code mid}: 0 at a grove's edge, 1 well inside. */
    private boolean grow(GardensGiants g, int i, int j, int y, int room, double mid, long h) {
        int tall = (int) Math.min(room - 3.0, 2.6 + (room - 5) * (0.12 + (0.25 + 0.4 * mid) * Hashing.unit(h, 1)));
        tall = Math.max(3, Math.min(tall, (int) STEM_MAX));
        double r = 2.4 + (CAP_R - 2.4) * (0.35 + 0.65 * mid) * Math.min(1.0, (tall - 1.0) / 6.0) * (0.6 + 0.4 * Hashing.unit(h, 2));
        tall = Math.max(3, Math.min(tall, room - 2 - bow(r)));
        // the stem bends a block to one side partway up, and runs on up under the cap's bow
        int way = (int) (4 * Hashing.unit(h, 3)), di = way == 0 ? 1 : way == 1 ? -1 : 0, dj = way == 2 ? 1 : way == 3 ? -1 : 0;
        for (double s = r; s >= 1.4; s *= 0.75)
            for (int t = tall; t >= Math.max(3, tall * 2 / 3); t--) {
                int bend = t >= 5 ? 1 + (int) ((t - 2) * (0.3 + 0.4 * Hashing.unit(h, 4))) : SY;
                int ti = bend < t ? i + di : i, tj = bend < t ? j + dj : j;
                if (g.crowded(ti, tj, y + t, s, bow(s), 2, s >= 2.6 ? 1 : 0, wob(h), h) > GardensGiants.CROWDED) continue;
                if (!g.stem(i, j, y, t + bow(s), bend, di, dj, s >= 4.2 ? (int) Math.ceil(t * 0.22) : 0)) return false;
                shade(g, ti, tj, y + t, s, h);
                if (t >= 10 && Hashing.unit(h, 5) < 0.4) shade(g, ti, tj, y + Math.max(bend + 2, (int) (t * 0.62)), s * 0.52, h + 1);
                return true;
            }
        return false;
    }

    /** How many rows a cap {@code r} blocks wide each way rises over its rim, and how far its outline strays from round. */
    private static int bow(double r) { return r >= 4.4 ? 2 : r >= 2.6 ? 1 : 0; }

    private static double wob(long h) { return 0.07 + 0.06 * Hashing.unit(h, 7); }

    private void shade(GardensGiants g, int i, int j, int y, double r, long h) {
        g.cap(i, j, y, r, bow(r), 2, r >= 2.6 ? 1 : 0, wob(h), h, BCAP, 0);
    }

    // ================================================================================================ the small ones

    /** The share of caps a floor spot takes from the huddles of the lattice round it (0 none), and into {@code of} which huddle's hash. */
    private double huddle(int wx, int wz, int k, long[] of) {
        int ci = (int) Math.floor(wx / HUDDLE), cj = (int) Math.floor(wz / HUDDLE);
        double best = 0;
        for (int a = -1; a <= 1; a++)
            for (int c = -1; c <= 1; c++) {
                long h = Hashing.mix(seed + 5421, ci + a, k, cj + c);
                if (Hashing.unit(h, 1) >= HUDDLES) continue;
                double px = (ci + a + Hashing.unit(h, 2)) * HUDDLE - wx - 0.5, pz = (cj + c + Hashing.unit(h, 3)) * HUDDLE - wz - 0.5;
                double u = Hashing.unit(h, 4), r = HUDDLE_LO + (HUDDLE_HI - HUDDLE_LO) * u * u, e = Math.sqrt(px * px + pz * pz) / r;
                if (e > 1.12) continue;
                // the wide ones are mostly rings, as a mushroom's threads spread out and leave the middle spent
                double p = r > 2.7 && Hashing.unit(h, 5) < 0.75 ? 0.8 - 2.6 * Math.abs(e - 0.8) : 0.8 * (1 - e * e);
                if (p > best) {
                    best = p;
                    of[0] = h;
                }
            }
        return best;
    }

    /** Notes the floor round each giant's stem, whose own huddle grows there (after the last step that moves rock). */
    private void findFeet() {
        int r = (int) Math.ceil(FOOT);
        for (int i = d.iFrom(r, r); i < d.iTo(r, r); i++)
            for (int j = d.jFrom(r, r); j < d.jTo(r, r); j++) {
                int q = i * nz + j;
                if (!under(q)) continue;
                for (int y = SEAL + 2; y < SY - 3; y++) {
                    int b = q * SY + y;
                    if (mat[b] != STEM || mat[b - 1] == STEM || !GardensField.holds(mat[b - 1]) || !in(d.storeyAt(q, y + 1), q)) continue;
                    for (int a = -r; a <= r; a++)
                        for (int c = -r; c <= r; c++) {
                            double dd = Math.sqrt(a * a + c * c);
                            if (dd > FOOT || dd < 0.9) continue;
                            for (int yy = y - 2; yy <= y + 1; yy++) {
                                int f = ((i + a) * nz + j + c) * SY + yy - 1;
                                if (yy >= SEAL + 2 && d.plantFloor(f)) feet.merge(f, 0.62 * (1 - (dd - 0.9) / (FOOT - 0.4)), Math::max);
                            }
                        }
                }
            }
    }

    /**
     * The small caps on the floors: huddles and rings on a lattice of their own, and round every giant's stem. One to three
     * to a block, the most in a huddle's middle. Returns blocks.
     */
    int caps() {
        long hs = seed + 5431;
        long[] which = new long[1];
        findFeet();
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                if (!under(q)) continue;
                for (int y = SEAL + 2; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (!d.plantFloor(b) || mat[b + 2] != AIR) continue;
                    int k = d.storeyAt(q, y + 1);
                    if (!in(k, q)) continue;
                    double p = Math.max(huddle(wx, wz, k, which), feet.getOrDefault(b, 0.0));
                    long h = Hashing.mix(hs, wx, y, wz);
                    if (Hashing.unit(h, 1) >= p) continue;
                    int many = (int) Math.min(2, p * 2.2 + 1.5 * Hashing.unit(h, 2) - 0.5);
                    d.plant(b + 1, BLCAP, Math.max(0, many), false);
                    n++;
                }
            }
        return n;
    }

    /**
     * Shelves of caps on walls: up the dead chimneys, the pillars, the black dripstone and the giants' own stems, in climbing
     * clumps, up to {@code 14} rows over a floor. Returns blocks.
     */
    int shelves() {
        long hs = seed + 5441;
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                if (!under(q)) continue;
                for (int y = SEAL + 3; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (mat[b] != AIR || vpart[b] != 0 || mat[b - 1] != AIR || mat[b + 1] != AIR) continue;
                    int down = d.down(b);
                    if (down > 14) continue;
                    double hold = 0;
                    for (int[] e : FOUR) {
                        byte m = mat[b + e[0] * sx + e[1] * SY];
                        hold = Math.max(hold, m == DEAD || m == VDEAD ? 1 : m == GardensDress.SKIN || m == DRIP ? 0.5 : m == STEM ? 0.35 : 0);
                    }
                    if (hold <= 0 || !in(d.storeyAt(q, y - down + 1), q)) continue;
                    double c = clump(wx, y, wz, SHELVES * hold);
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
        int cx = (int) Math.floor(x / SHELF), cy = (int) Math.floor(y / SHELF_Y), cz = (int) Math.floor(z / SHELF);
        double best = 9;
        for (int a = -1; a <= 1; a++)
            for (int e = -1; e <= 1; e++)
                for (int c = -1; c <= 1; c++) {
                    long h = Hashing.mix(seed + 5442, cx + a, cy + e, cz + c);
                    if (Hashing.unit(h, 1) >= thick) continue;
                    double mx = (cx + a + Hashing.unit(h, 2)) * SHELF - x - 0.5, my = (cy + e + Hashing.unit(h, 3)) * SHELF_Y - y - 0.5,
                            mz = (cz + c + Hashing.unit(h, 4)) * SHELF - z - 0.5, r = 1.8 + 2.0 * Hashing.unit(h, 5);
                    best = Math.min(best, Math.sqrt(mx * mx + 0.45 * my * my + mz * mz) / r);
                }
        return best;
    }

    // ================================================================================================ the ores

    /** Under some of the huddles the plain rock holds scheelite, up to three deep. Returns blocks. */
    int ores() {
        long[] which = new long[1];
        int n = 0;
        for (int i = d.iFrom(0, 1); i < d.iTo(0, 1); i++)
            for (int j = d.jFrom(0, 1); j < d.jTo(0, 1); j++) {
                int q = i * nz + j, wx = d.x0 + i, wz = d.z0 + j;
                if (!under(q)) continue;
                for (int y = SEAL + 2; y < SY - 4; y++) {
                    int b = q * SY + y;
                    if (GardensField.holds(mat[b + 1]) || !GardensField.holds(mat[b]) || vpart[b] != 0) continue;
                    int k = d.storeyAt(q, y + 1);
                    if (!in(k, q) || huddle(wx, wz, k, which) <= 0 || Hashing.unit(which[0], 6) >= ORES) continue;
                    for (int e = 0; e < 3; e++) {
                        int o = b - e;
                        if (mat[o] != ROCK || vpart[o] != 0 || Hashing.unit(Hashing.mix(seed + 5451, wx, y - e, wz), 1) >= 0.5 - 0.1 * e) continue;
                        mat[o] = ORE;
                        d.colour[o] = 0;
                        n++;
                    }
                }
            }
        return n;
    }
}
