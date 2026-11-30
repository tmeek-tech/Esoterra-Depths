package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One patch of dead coral on a cave floor, planned over a block query so the tests can lay it on their own blocks.
 * {@link DeadCoralPatchFeature} lays these in the Ash Hollows, the Wasteland's refuge (0.29.9; Taran, 2026-11-30: "Can you
 * remove calcite and dripstone from the Wasteland's refuges and add some dead corral in patches?").
 *
 * <p>A patch is the bones of an old reef on bare rock:
 * <ul>
 *   <li>a bed of coral blocks in the floor's top block (two deep in its middle), inside a rounded outline that a few slow
 *   waves push in and out and whose rim frays, so no patch shows a straight or circular edge; it follows the floor up and
 *   down a block at a time and never jumps onto another floor;</li>
 *   <li>two or three of the five kinds, each in clumps round a few seed points, so the texture changes across a patch
 *   without looking noisy;</li>
 *   <li>a few lumps, one block high and a block or a few across, never on a tunnel's walking channel, with room to stand on
 *   them, and only where the walks round them stay as they were ({@link Walks});</li>
 *   <li>coral creeping up the walls the patch meets, one to {@link Settings#creep} blocks, thinning out as it climbs;</li>
 *   <li>sprigs (coral plants) and fans standing on its blocks, thickest in the middle, and fans on the sides of its lumps,
 *   its creep and its steps;</li>
 *   <li>a few strays round it, on the floor the patch reaches: a lone coral block, sometimes with a sprig on it, where the
 *   reef thins out.</li>
 * </ul>
 * Every block the plan turns to coral was rock, and every sprig or fan goes into an open block, so the only blocks that
 * can stand in a walker's way are the lumps'. Nothing is laid outside its {@link Area} (the refuge's columns).
 */
public final class CoralPatch {
    /** What a block is to a patch: open (air), rock it may turn to coral, solid it keeps, a fluid, anything else (plants, shards). */
    public static final int OPEN = 0, ROCK = 1, SOLID = 2, FLUID = 3, OTHER = 4;
    /** The five coral kinds, in vanilla's order: tube, brain, bubble, fire, horn. */
    public static final int KINDS = 5;
    /**
     * What an entry of a plan sets: a coral block in the floor (bed), on the floor (lump) or in a wall (creep); a sprig (a
     * coral plant) or a fan standing on the block under it; a fan on the side of the block behind it.
     */
    public static final int BED = 0, LUMP = 1, CREEP = 2, SPRIG = 3, FAN = 4, WALL_FAN = 5;
    /** The four sides, as a wall fan faces them: north, east, south, west. */
    public static final int[] SX = {0, 1, 0, -1}, SZ = {-1, 0, 1, 0};

    /** The outline's waves: how far each pushes the edge in or out, as a share of the radius. */
    static final double WAVE3 = 0.16, WAVE5 = 0.10, WAVE2 = 0.06;
    /** Past the outline (its q of 1) the rim frays out to FRAY, each column kept less often the further out it lies. */
    static final double FRAY = 1.3, FRAY_KEPT = 0.5;
    /** Strays lie out to STRAY, on about STRAY_CHANCE of the floor there that the patch's floor reaches. */
    static final double STRAY = 1.75, STRAY_CHANCE = 0.05;
    /** The bed is two blocks deep inside this q. */
    static final double DEEP = 0.6;
    /** Lumps rise inside this q (their middles inside LUMP_MIDDLE), and keep LUMP_ROOM open blocks over their tops. */
    static final double LUMP_EDGE = 0.95, LUMP_MIDDLE = 0.75;
    static final int LUMP_ROOM = 3;
    /** The chance a wall block takes the creep at the first row over the floor (less each row up, and towards the rim). */
    static final double CREEP_CHANCE = 0.85;

    private static final int NONE = Integer.MIN_VALUE;
    /** The rows a patch's floor may move to from one column to the next, in the order tried. */
    private static final int[] STEP = {0, 1, -1};

    private CoralPatch() {}

    /** The blocks a patch is laid on: {@link #OPEN}, {@link #ROCK}, {@link #SOLID}, {@link #FLUID} or {@link #OTHER}. */
    @FunctionalInterface
    public interface Ground {
        int at(int x, int y, int z);
    }

    /** The columns a patch may lay anything in (the game's: the Ash Hollows'). */
    @FunctionalInterface
    public interface Area {
        boolean in(int x, int z);
    }

    /** Whether a solid block at (x, y, z) would stand on a tunnel's walking channel ({@link Walkway#nearChannel}). */
    @FunctionalInterface
    public interface Channel {
        boolean near(int x, int y, int z);
    }

    /** Whether solid blocks set at these places ({x, y, z} first in each) keep the walks round them ({@link WalkWindow#keeps}). */
    @FunctionalInterface
    public interface Walks {
        boolean keep(List<int[]> blocks);
    }

    /**
     * A patch's numbers: its largest radius (blocks), how many kinds it mixes, how many lumps it tries, the chance of a sprig
     * or fan on a block of its middle (less towards its rim), the share of those that are fans, the chance of a fan on an
     * open side of its lumps, creep and steps, and how far up the walls it creeps (0: not at all).
     */
    public record Settings(double radius, int kinds, int lumps, double sprigChance, double fanShare, double wallFanChance, int creep) {}

    /** What a patch sets, block by block, in the order to set them: its coral blocks first, then what stands or hangs on them. */
    public static final class Plan {
        private int n;
        private int[] x = new int[64], y = new int[64], z = new int[64], what = new int[64], kind = new int[64], side = new int[64];
        /** The columns of the bed (strays aside), the lumps' blocks, and the kinds the patch mixes. */
        int columns, lumpBlocks;
        final List<Integer> kinds = new ArrayList<>();

        private void add(int bx, int by, int bz, int w, int k, int s) {
            if (n == x.length) {
                x = Arrays.copyOf(x, n * 2);
                y = Arrays.copyOf(y, n * 2);
                z = Arrays.copyOf(z, n * 2);
                what = Arrays.copyOf(what, n * 2);
                kind = Arrays.copyOf(kind, n * 2);
                side = Arrays.copyOf(side, n * 2);
            }
            x[n] = bx;
            y[n] = by;
            z[n] = bz;
            what[n] = w;
            kind[n] = k;
            side[n] = s;
            n++;
        }

        public int size() { return n; }
        public int x(int i) { return x[i]; }
        public int y(int i) { return y[i]; }
        public int z(int i) { return z[i]; }
        /** {@link #BED}, {@link #LUMP}, {@link #CREEP}, {@link #SPRIG}, {@link #FAN} or {@link #WALL_FAN}. */
        public int what(int i) { return what[i]; }
        /** The coral kind, 0 to 4. */
        public int kind(int i) { return kind[i]; }
        /** A wall fan's facing, away from the block it hangs on (an index into {@link #SX} and {@link #SZ}); else -1. */
        public int side(int i) { return side[i]; }
    }

    /** A floor block: rock with two open blocks over it. */
    static boolean floor(Ground g, int x, int y, int z) {
        return g.at(x, y, z) == ROCK && g.at(x, y + 1, z) == OPEN && g.at(x, y + 2, z) == OPEN;
    }

    /** Whether a fluid touches the floor block at (x, y, z) from under or a side, or the open block over it from a side. */
    static boolean wet(Ground g, int x, int y, int z) {
        if (g.at(x, y - 1, z) == FLUID) return true;
        for (int s = 0; s < 4; s++) {
            if (g.at(x + SX[s], y, z + SZ[s]) == FLUID || g.at(x + SX[s], y + 1, z + SZ[s]) == FLUID) return true;
        }
        return false;
    }

    /** How far out a plan may set a block, each way from its origin's column: the strays' reach, plus a column for the creep. */
    public static int reach(double radius) {
        return (int) Math.ceil(radius * STRAY * (1 + WAVE3 + WAVE5 + WAVE2)) + 1;
    }

    /**
     * Plans a patch round the floor block (ox, fy, oz), drawing everything from {@code seed}; null where that block is no
     * floor (rock with two open blocks over it), a fluid touches it, or its column is outside the area.
     */
    public static Plan plan(Ground g, Area area, Channel channel, Walks walks, long seed, int ox, int fy, int oz, Settings s) {
        if (!area.in(ox, oz) || !floor(g, ox, fy, oz) || wet(g, ox, fy, oz)) return null;
        // the outline: an ellipse of its own size and turn, its edge pushed in and out by three slow waves
        double a = s.radius() * Hashing.range(Hashing.mix(seed, 1, 0, 0), 0.55, 1.0);
        double b = a * Hashing.range(Hashing.mix(seed, 2, 0, 0), 0.6, 1.0);
        double turn = Math.PI * Hashing.unit(Hashing.mix(seed, 3, 0, 0));
        double cos = Math.cos(turn), sin = Math.sin(turn);
        double p3 = 2 * Math.PI * Hashing.unit(Hashing.mix(seed, 4, 0, 0)), p5 = 2 * Math.PI * Hashing.unit(Hashing.mix(seed, 5, 0, 0)),
                p2 = 2 * Math.PI * Hashing.unit(Hashing.mix(seed, 6, 0, 0));
        int r = reach(a) - 1;
        int size = 2 * r + 1;
        double[] q = new double[size * size];
        for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) {
            double u = (dx * cos + dz * sin) / a, v = (-dx * sin + dz * cos) / b;
            double phi = Math.atan2(v, u);
            double wave = 1 + WAVE3 * Math.sin(3 * phi + p3) + WAVE5 * Math.sin(5 * phi + p5) + WAVE2 * Math.sin(2 * phi + p2);
            q[(dz + r) * size + dx + r] = Math.sqrt(u * u + v * v) / wave;
        }

        // the bed: the columns inside the outline (and some of the frayed rim) that the floor reaches from the origin, a
        // block up or down at a time, each with its floor row; then, out to the strays' reach, the floor round it
        int[] fl = new int[size * size];
        Arrays.fill(fl, NONE);
        fl[r * size + r] = fy;
        List<int[]> bed = reached(g, area, seed, ox, oz, r, size, q, fl, List.of(new int[]{0, 0}), true);
        List<int[]> rim = reached(g, area, seed, ox, oz, r, size, q, fl, bed, false);
        Plan plan = new Plan();
        plan.columns = bed.size();

        // the kinds: two or three of the five, each round a few seed points; a column takes its nearest seed's, the
        // distance roughened by a block or so, so the clumps' borders are ragged
        int k = Math.max(1, Math.min(KINDS, s.kinds()));
        int[] order = {0, 1, 2, 3, 4};
        for (int i = KINDS - 1; i > 0; i--) {
            int j = (int) (Hashing.unit(Hashing.mix(seed, 7, i, 0)) * (i + 1));
            int t = order[i];
            order[i] = order[j];
            order[j] = t;
        }
        for (int i = 0; i < k; i++) plan.kinds.add(order[i]);
        int seeds = k + 2;
        double[] sx = new double[seeds], sz = new double[seeds];
        int[] sk = new int[seeds];
        for (int i = 0; i < seeds; i++) {
            double u = a * Hashing.range(Hashing.mix(seed, 8, i, 0), -0.9, 0.9), v = b * Hashing.range(Hashing.mix(seed, 8, i, 1), -0.9, 0.9);
            sx[i] = u * cos - v * sin;
            sz[i] = u * sin + v * cos;
            sk[i] = order[i % k];
        }
        int[] kindAt = new int[size * size];
        for (int[] c : bed) {
            int idx = (c[1] + r) * size + c[0] + r;
            double best = Double.MAX_VALUE;
            for (int i = 0; i < seeds; i++) {
                double d = Math.hypot(c[0] - sx[i], c[1] - sz[i]) + 1.2 * Hashing.unit(Hashing.mix(seed, ox + c[0], 9 + i, oz + c[1]));
                if (d < best) {
                    best = d;
                    kindAt[idx] = sk[i];
                }
            }
        }

        // what the plan has taken, by block: a later step leaves these alone
        Map<Long, Integer> taken = new HashMap<>();
        for (int[] c : bed) {
            int idx = (c[1] + r) * size + c[0] + r, x = ox + c[0], z = oz + c[1], f = fl[idx];
            plan.add(x, f, z, BED, kindAt[idx], -1);
            taken.put(key(x, f, z), BED);
            if (q[idx] < DEEP && g.at(x, f - 1, z) == ROCK) plan.add(x, f - 1, z, BED, kindAt[idx], -1);
        }

        // the lumps: each round a middle inside LUMP_MIDDLE, a block or a few across, one block high with LUMP_ROOM open
        // blocks over it, off the walking channels; kept all together if the walks round them stay, else lump by lump
        boolean[] lump = new boolean[size * size], tried = new boolean[size * size];
        List<List<int[]>> lumps = new ArrayList<>();
        for (int i = 0; i < s.lumps(); i++) {
            int[] mid = null;
            for (int t = 0; t < 16 && mid == null; t++) {
                int[] c = bed.get((int) (Hashing.unit(Hashing.mix(seed, 10, i, t)) * bed.size()));
                if (q[(c[1] + r) * size + c[0] + r] < LUMP_MIDDLE) mid = c;
            }
            if (mid == null) continue;
            double lr = Hashing.range(Hashing.mix(seed, 11, i, 0), 0.7, 1.9);
            List<int[]> blocks = new ArrayList<>();
            for (int[] c : bed) {
                int idx = (c[1] + r) * size + c[0] + r;
                if (tried[idx] || q[idx] > LUMP_EDGE) continue;
                double d = Math.hypot(c[0] - mid[0], c[1] - mid[1]) + 0.5 * Hashing.unit(Hashing.mix(seed, ox + c[0], 12 + i, oz + c[1]));
                if (d > lr) continue;
                int x = ox + c[0], z = oz + c[1], y = fl[idx] + 1;
                boolean room = true;
                for (int h = 0; h <= LUMP_ROOM && room; h++) room = g.at(x, y + h, z) == OPEN;
                if (!room || channel.near(x, y, z)) continue;
                tried[idx] = true;
                blocks.add(new int[]{x, y, z, idx});
            }
            if (!blocks.isEmpty()) lumps.add(blocks);
        }
        List<int[]> kept = new ArrayList<>();
        if (!lumps.isEmpty()) {
            List<int[]> all = new ArrayList<>();
            for (List<int[]> l : lumps) all.addAll(l);
            if (walks.keep(all)) kept = all;
            else if (lumps.size() > 1) for (List<int[]> l : lumps) {
                List<int[]> more = new ArrayList<>(kept);
                more.addAll(l);
                if (walks.keep(more)) kept = more;
            }
        }
        for (int[] l : kept) {
            lump[l[3]] = true;
            plan.add(l[0], l[1], l[2], LUMP, kindAt[l[3]], -1);
            taken.put(key(l[0], l[1], l[2]), LUMP);
            plan.lumpBlocks++;
        }

        // the creep: up the walls beside the bed (over a lump, from its top), a row at a time while the luck holds
        List<int[]> faces = new ArrayList<>();   // {x, y, z, the side a fan there faces, kind}: open blocks beside coral
        for (int[] c : bed) {
            int idx = (c[1] + r) * size + c[0] + r, x = ox + c[0], z = oz + c[1];
            int top = fl[idx] + (lump[idx] ? 1 : 0);
            for (int d = 0; d < 4 && s.creep() > 0; d++) {
                int nx = x + SX[d], nz = z + SZ[d];
                if (!area.in(nx, nz)) continue;
                for (int h = 1; h <= s.creep(); h++) {
                    int y = top + h;
                    if (g.at(nx, y, nz) != ROCK || g.at(x, y, z) != OPEN || taken.containsKey(key(x, y, z)) || taken.containsKey(key(nx, y, nz))) break;
                    double chance = CREEP_CHANCE * (1 - (h - 1) / (double) s.creep()) * (1 - 0.45 * Math.min(1, q[idx]));
                    if (Hashing.unit(Hashing.mix(seed, nx, 13 + h, nz)) >= chance) break;
                    plan.add(nx, y, nz, CREEP, kindAt[idx], -1);
                    taken.put(key(nx, y, nz), CREEP);
                    faces.add(new int[]{x, y, z, (d + 2) & 3, kindAt[idx]});
                }
            }
        }
        // the open sides of the lumps, and of the bed where the floor steps down beside it
        for (int[] c : bed) {
            int idx = (c[1] + r) * size + c[0] + r, x = ox + c[0], z = oz + c[1];
            int y = fl[idx] + (lump[idx] ? 1 : 0);
            for (int d = 0; d < 4; d++) {
                int nx = x + SX[d], nz = z + SZ[d];
                if (area.in(nx, nz) && g.at(nx, y, nz) == OPEN && !taken.containsKey(key(nx, y, nz))) faces.add(new int[]{nx, y, nz, d, kindAt[idx]});
            }
        }

        // the fans on those sides, then the sprigs and fans standing on the bed and the lumps
        for (int[] f : faces) {
            long fk = key(f[0], f[1], f[2]);
            if (taken.containsKey(fk)) continue;
            double edge = Math.min(1, qAt(q, size, r, f[0] - ox, f[2] - oz));
            if (Hashing.unit(Hashing.mix(seed, f[0], 31 + f[1], f[2])) >= s.wallFanChance() * (1 - 0.4 * edge)) continue;
            plan.add(f[0], f[1], f[2], WALL_FAN, f[4], f[3]);
            taken.put(fk, WALL_FAN);
        }
        for (int[] c : bed) {
            int idx = (c[1] + r) * size + c[0] + r, x = ox + c[0], z = oz + c[1];
            int y = fl[idx] + (lump[idx] ? 1 : 0) + 1;
            if (g.at(x, y, z) != OPEN || taken.containsKey(key(x, y, z))) continue;
            long h = Hashing.mix(seed, x, 41 + y, z);
            if (Hashing.unit(h) >= s.sprigChance() * (1 - 0.55 * Math.min(1, q[idx]))) continue;
            plan.add(x, y, z, Hashing.unit(Hashing.mix(h, 1, 0, 0)) < s.fanShare() ? FAN : SPRIG, kindAt[idx], -1);
            taken.put(key(x, y, z), SPRIG);
        }

        // the strays: on the floor round the bed, a lone coral block now and then, sometimes with a sprig on it
        for (int[] c : rim) {
            int idx = (c[1] + r) * size + c[0] + r, x = ox + c[0], z = oz + c[1], f = fl[idx];
            long h = Hashing.mix(seed, x, 51, z);
            if (Hashing.unit(h) >= STRAY_CHANCE || taken.containsKey(key(x, f, z)) || taken.containsKey(key(x, f + 1, z))) continue;
            int kind = plan.kinds.get((int) (Hashing.unit(Hashing.mix(h, 2, 0, 0)) * plan.kinds.size()));
            plan.add(x, f, z, BED, kind, -1);
            taken.put(key(x, f, z), BED);
            if (Hashing.unit(Hashing.mix(h, 3, 0, 0)) < 0.5) {
                plan.add(x, f + 1, z, Hashing.unit(Hashing.mix(h, 4, 0, 0)) < s.fanShare() ? FAN : SPRIG, kind, -1);
                taken.put(key(x, f + 1, z), SPRIG);
            }
        }
        return plan;
    }

    /**
     * The columns a walk along the floor reaches from {@code from}, a block up or down at a time, without a fluid at hand
     * and inside the area: for the bed ({@code bed} true) those the outline takes, the starting columns among them; for the
     * rim the others out to the strays' reach, the starting columns not among them. Each reached column's floor row goes
     * into {@code fl}.
     */
    private static List<int[]> reached(Ground g, Area area, long seed, int ox, int oz, int r, int size, double[] q, int[] fl,
                                       List<int[]> from, boolean bed) {
        ArrayDeque<int[]> queue = new ArrayDeque<>(from);
        boolean[] seen = new boolean[size * size];
        for (int[] c : from) seen[(c[1] + r) * size + c[0] + r] = true;
        List<int[]> out = new ArrayList<>();
        while (!queue.isEmpty()) {
            int[] c = queue.poll();
            int f = fl[(c[1] + r) * size + c[0] + r];
            if (bed) out.add(c);
            for (int d = 0; d < 4; d++) {
                int dx = c[0] + SX[d], dz = c[1] + SZ[d];
                if (Math.abs(dx) > r || Math.abs(dz) > r) continue;
                int idx = (dz + r) * size + dx + r;
                if (seen[idx]) continue;
                boolean take = bed ? inBed(seed, ox + dx, oz + dz, q[idx]) : q[idx] <= STRAY && fl[idx] == NONE;
                if (!take || !area.in(ox + dx, oz + dz)) continue;
                int x = ox + dx, z = oz + dz, nf = NONE;
                for (int dy : STEP) {
                    if (floor(g, x, f + dy, z) && !wet(g, x, f + dy, z)) {
                        nf = f + dy;
                        break;
                    }
                }
                if (nf == NONE) continue;
                seen[idx] = true;
                fl[idx] = nf;
                queue.add(new int[]{dx, dz});
                if (!bed) out.add(new int[]{dx, dz});
            }
        }
        return out;
    }

    /** Whether the bed takes a column at q: all of it inside the outline, less and less of the frayed rim past it. */
    private static boolean inBed(long seed, int x, int z, double q) {
        if (q <= 1) return true;
        if (q > FRAY) return false;
        return Hashing.unit(Hashing.mix(seed, x, 21, z)) < (FRAY - q) / (FRAY - 1) * FRAY_KEPT;
    }

    private static double qAt(double[] q, int size, int r, int dx, int dz) {
        if (Math.abs(dx) > r || Math.abs(dz) > r) return FRAY;
        return q[(dz + r) * size + dx + r];
    }

    private static long key(int x, int y, int z) { return ((long) x & 0x3FFFFFF) << 38 | ((long) y & 0xFFF) << 26 | ((long) z & 0x3FFFFFF); }
}
