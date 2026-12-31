package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensBits.W;
import static com.explorationremix.world.terrain.GardensPlan.K;
import static com.explorationremix.world.terrain.GardensPlan.SEAL;
import static com.explorationremix.world.terrain.GardensPlan.SY;

/**
 * The Deep Gardens' rock over a window (the previews' gen3.carve, layer.seal and carve_landings, gen3.talus_passes):
 * every storey opened from its floor to its ceiling with rough walls, the seal rows, the gate landings, then rubble
 * slopes under every drop. Rubble spreads one column a round from a drop, at most as far as the drop is high (40), so
 * a window is exact a margin of that in from its edges.
 *
 * <p>Blocks are indexed {@code (i * nz + j) * SY + y}: a column's rows lie together.
 */
final class GardensRock {
    /** What the gates carve and keep: their landings and the stubs of their passages. */
    interface Gates {
        /** Whether a block is open space of a gate (landing or passage). */
        boolean open(int wx, int y, int wz);

        /** Whether a block is kept from rubble (round a landing). */
        boolean keep(int wx, int y, int wz);

        /** Whether any gate's room can reach this column (a quick out). */
        boolean near(int wx, int wz);

        /** Whether any gate's room can reach any column from (xa, za) to (xb, zb): a whole window's quick out. */
        default boolean near(int xa, int za, int xb, int zb) { return true; }
    }

    /** The 2D fields the carve reads, by world column. */
    interface Storeys {
        float floor(int k, int wx, int wz);

        float ceil(int k, int wx, int wz);

        boolean foot(int k, int wx, int wz);

        /** The roughness of storey k's walls at a column. */
        float rough(int k, int wx, int wz);

        /** The low border (rubble pass 2 works under it plus 6). */
        float lowBorder(int wx, int wz);
    }

    final int x0, z0, nx, nz;
    /** The solid blocks, those of them that are rubble, and what the gates keep clear ({@link GardensBits}). */
    final long[] solid, talus, kept;

    GardensRock(GardensPlan plan, Storeys st, Gates gates, int x0, int z0, int nx, int nz) {
        this.x0 = x0;
        this.z0 = z0;
        this.nx = nx;
        this.nz = nz;
        int n = nx * nz;
        solid = new long[n * W];
        int[] p1 = plan.perm(plan.seed + 900), p2 = plan.perm(plan.seed + 901);
        float[] fl = new float[K], ce = new float[K], ro = new float[K];
        boolean[] row = new boolean[SY];
        kept = new long[n * W];
        java.util.Arrays.fill(solid, -1L);
        Carver carver = new Carver(p1, p2);
        boolean gate = gates.near(x0, z0, x0 + nx - 1, z0 + nz - 1);
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int wx = x0 + i, wz = z0 + j, o = (i * nz + j) * W;
                for (int k = 0; k < K; k++) {
                    fl[k] = st.floor(k, wx, wz);
                    ce[k] = st.ceil(k, wx, wz);
                    ro[k] = st.rough(k, wx, wz);
                }
                carver.carve(fl, ce, ro, wx, wz, solid, o);
                if (!gate || !gates.near(wx, wz)) continue;
                rooms(gates, wx, wz, solid, o);
                for (int y = 0; y < SY; y++) row[y] = gates.keep(wx, y, wz);
                GardensBits.pack(row, kept, o);
            }
        // rubble: kmax 12 everywhere, then 40 in the dome band and round the holes where storeys merge
        talus = solid.clone();
        long[] keep = kept.clone();
        talusRounds(solid, keep, null, 12, 3, 80, nx, nz);
        boolean[] hole = new boolean[n];
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int wx = x0 + i, wz = z0 + j;
                for (int k = 0; k < K - 1 && !hole[i * nz + j]; k++)
                    hole[i * nz + j] = st.foot(k, wx, wz) && st.ceil(k, wx, wz) >= st.floor(k + 1, wx, wz) - 1f;
            }
        hole = GardensMath.dilateCross(hole, nx, nz, 4);
        for (int i = 0; i < nx; i++)
            for (int j = 0; j < nz; j++) {
                int q = i * nz + j;
                if (hole[q]) continue;
                // the rows at or over the low border and six more
                int from = Math.max(0, (int) Math.ceil(st.lowBorder(x0 + i, z0 + j) + 6f));
                for (int w = 0; w < W; w++) keep[q * W + w] |= GardensBits.from(w, from);
            }
        talusRounds(solid, keep, null, 40, 3, 80, nx, nz);
        for (int w = 0; w < talus.length; w++) talus[w] = solid[w] & ~talus[w];
    }

    /**
     * {@link GardensNoise#n3} stays within this either way. A corner's gradient picks two of its three offsets, and the
     * corners' weights add up to one: over a cell the sum of each corner's two longest offsets by its weight is at most
     * 1.04 ({@code GardensRowsTest} works it out on a fine grid, and how much more there can be between its places).
     */
    static final double N3_MAX = 1.07;

    /**
     * One column's carve (gen3.carve, layer.seal, the gate rooms) into {@code solid[base .. base + SY)}, which must come
     * in all rock: each storey open from its floor to its ceiling with rough walls, the seal rows, the gates' rooms.
     * {@code rough} is each storey's wall roughness (read only where the storey is at least a block high).
     */
    static void carveColumn(int[] p1, int[] p2, float[] floor, float[] ceil, float[] rough, int wx, int wz, Gates gates,
                            boolean[] solid, int base) {
        long[] rock = new long[W];
        java.util.Arrays.fill(rock, -1L);
        new Carver(p1, p2).carve(floor, ceil, rough, wx, wz, rock, 0);
        if (gates.near(wx, wz)) rooms(gates, wx, wz, rock, 0);
        for (int y = 0; y < SY; y++) solid[base + y] = GardensBits.get(rock, y);
    }

    /** The gates' rooms in a column, opened. */
    private static void rooms(Gates gates, int wx, int wz, long[] solid, int o) {
        for (int y = 0; y < SY; y++) if (gates.open(wx, y, wz)) solid[o + (y >> 6)] &= ~(1L << y);
    }

    /**
     * {@link #carveColumn} but for the gates' rooms, for one column after another. The noise is only asked where it could
     * decide: a row further from the floor and the ceiling than it can move them is open or rock whatever it says.
     *
     * <p>Holds its column's noises, so each thread needs its own.
     */
    private static final class Carver {
        private final GardensColumnNoise walls, grain;

        Carver(int[] p1, int[] p2) {
            walls = new GardensColumnNoise(p1);
            grain = new GardensColumnNoise(p2);
        }

        /** The column whose words start at {@code o}, all rock before. */
        void carve(float[] floor, float[] ceil, float[] rough, int wx, int wz, long[] solid, int o) {
            boolean asked = false;
            for (int k = 0; k < K; k++) {
                float f = floor[k], c = ceil[k];
                if (c - f < 1f) continue;
                double rg = rough[k];
                // the most the floor can move (0.2 r2) and the ceiling (r and r2), a hair over for the rounding
                double most = N3_MAX * Math.abs(rg) + 1e-6, atFloor = 0.1 * most, r2Most = 0.5 * most;
                int ya = Math.max(4, (int) f - 3), yb = Math.min(SY - 4, (int) c + 6);
                // the rows over the floor and under the ceiling whatever the noise says
                int from = Math.max(ya, (int) Math.floor(f + atFloor) + 1), to = Math.min(yb - 1, (int) Math.ceil(c - most - r2Most) - 1);
                if (from <= to) GardensBits.fill(solid, o, from, to, false);
                for (int y = ya; y < yb; y++) {
                    if (y == from && from <= to) {
                        y = to;
                        continue;
                    }
                    if (!GardensBits.get(solid, (o << 6) + y)) continue;
                    if (y < f - atFloor || y > c + most + r2Most) continue;
                    boolean overFloor = y > f + atFloor;
                    if (!asked) {
                        asked = true;
                        walls.at(wx / 10.0, wz / 10.0);
                        grain.at(wx / 4.5, wz / 4.5);
                    }
                    double r = rg * walls.n3(y / 8.0);
                    if (y > c + r + r2Most) continue;
                    boolean open = overFloor && y < c + r - r2Most;
                    if (!open) {
                        double r2 = 0.5 * rg * grain.n3(y / 4.5);
                        open = y > f + 0.2 * r2 && y < c + r + r2;
                    }
                    if (open) solid[o + (y >> 6)] &= ~(1L << y);
                }
            }
            GardensBits.fill(solid, o, 0, SEAL - 1, true);
            GardensBits.fill(solid, o, SY - SEAL, SY - 1, true);
        }
    }

    /**
     * common.talus: rubble settles at the foot of every drop, round by round, over any window of nx by nz columns. An
     * open block on a floor gets rubble when a neighbouring column has a floor 2..kmax higher that a player could walk
     * off into this column (open all the way up to it), and {@code head} blocks of air stay over the rubble. Blocks in
     * {@code keep} never take rubble; floors in {@code nosrc} (null for none) shed none. Each round reads the rock as
     * the last left it; only columns next to a change are looked at again, which gives the same rounds.
     */
    static void talusRounds(long[] solid, long[] keep, long[] nosrc, int kmax, int head, int rounds, int nx, int nz) {
        int n = nx * nz;
        // the rows that may take rubble at all, and every column's floors: an open row on a solid one, open over it
        long[] rows = new long[W], floors = new long[n * W];
        for (int w = 0; w < W; w++) rows[w] = GardensBits.from(w, SEAL + 1) & ~GardensBits.from(w, SY - SEAL - head - 1);
        for (int q = 0; q < n; q++) floors(solid, floors, q * W);
        boolean[] dirty = new boolean[n], next = new boolean[n];
        java.util.Arrays.fill(dirty, true);
        int[] add = new int[1024];
        for (int r = 0; r < rounds; r++) {
            int na = 0;
            for (int i = 1; i < nx - 1; i++)
                for (int j = 1; j < nz - 1; j++) {
                    int q = i * nz + j;
                    if (!dirty[q]) continue;
                    int o = q * W;
                    for (int w = 0; w < W; w++) {
                        long c = floors[o + w] & rows[w] & ~keep[o + w];
                        for (int h = 2; h <= head && c != 0; h++) c &= ~GardensBits.over(solid, o, w, h);
                        for (; c != 0; c &= c - 1) {
                            int y = (w << 6) + Long.numberOfTrailingZeros(c);
                            // a floor beside this column counts while the column is open up to a row over it
                            int top = GardensBits.first(solid, o, y + head + 1, SY - 1);
                            int to = Math.min(y + kmax, (top < 0 ? SY : top) - 2);
                            if (!sheds(floors, nosrc, o + nz * W, y + 2, to) && !sheds(floors, nosrc, o - nz * W, y + 2, to)
                                    && !sheds(floors, nosrc, o + W, y + 2, to) && !sheds(floors, nosrc, o - W, y + 2, to)) continue;
                            if (na == add.length) add = java.util.Arrays.copyOf(add, na * 2);
                            add[na++] = (o << 6) + y;
                        }
                    }
                }
            if (na == 0) break;
            java.util.Arrays.fill(next, false);
            for (int a = 0; a < na; a++) GardensBits.set(solid, add[a]);
            for (int a = 0; a < na; a++) {
                int q = add[a] / SY, i = q / nz, j = q - i * nz;
                floors(solid, floors, q * W);
                next[q] = true;
                if (i > 0) next[q - nz] = true;
                if (i < nx - 1) next[q + nz] = true;
                if (j > 0) next[q - 1] = true;
                if (j < nz - 1) next[q + 1] = true;
            }
            boolean[] t = dirty;
            dirty = next;
            next = t;
        }
    }

    /** The floors of the column whose words start at {@code o}: open rows on a solid one with an open row over them. */
    private static void floors(long[] solid, long[] floors, int o) {
        for (int w = 0; w < W; w++)
            floors[o + w] = GardensBits.under(solid, o, w, 1) & ~solid[o + w] & ~GardensBits.over(solid, o, w, 1);
    }

    /** Whether the lowest floor among a column's rows {@code from..to} is there and sheds rubble. */
    private static boolean sheds(long[] floors, long[] nosrc, int o, int from, int to) {
        int y = GardensBits.first(floors, o, from, to);
        return y >= 0 && (nosrc == null || !GardensBits.get(nosrc, (o << 6) + y - 1));
    }

    /** The preview's gate rooms: a plain ellipsoid landing and straight passage stubs (layer.carve_landings). */
    static Gates previewGates(java.util.List<GardensGates.Gate> gs, double landR, double landHalf) {
        return new Gates() {
            @Override
            public boolean open(int wx, int y, int wz) {
                float X = wx, Y = y, Z = wz;
                for (GardensGates.Gate g : gs) {
                    float cx = (float) g.x(), cz = (float) g.z(), cy = (float) (g.floor() + landHalf * 0.55);
                    float dx = X - cx, dz = Z - cz, dy = (Y - cy) / (float) landHalf;
                    float d = (dx * dx + dz * dz) / (float) (landR * landR) + dy * dy;
                    if (d < 1f && Y >= (float) g.floor()) return true;
                    float r2 = dx * dx + dz * dz;
                    if (g.entry()) {
                        if (r2 < 4.5f * 4.5f && Y > cy) return true;
                    } else {
                        float bx = X - cx - 6f;
                        float r2b = bx * bx + dz * dz;
                        if (r2b < 3.5f * 3.5f && Y < (float) (g.floor() + 3)) return true;
                    }
                }
                return false;
            }

            @Override
            public boolean keep(int wx, int y, int wz) {
                float X = wx, Y = y, Z = wz;
                for (GardensGates.Gate g : gs) {
                    float cx = (float) g.x(), cz = (float) g.z(), cy = (float) (g.floor() + landHalf * 0.55);
                    float dx = X - cx, dz = Z - cz, dy = (Y - cy) / (float) (landHalf + 2);
                    float d = (dx * dx + dz * dz) / (float) ((landR + 2) * (landR + 2)) + dy * dy;
                    if (d < 1f) return true;
                }
                return false;
            }

            @Override
            public boolean near(int wx, int wz) {
                for (GardensGates.Gate g : gs) if (Math.abs(wx - g.x()) < landR + 12 && Math.abs(wz - g.z()) < landR + 12) return true;
                return false;
            }
        };
    }
}
