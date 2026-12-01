package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

import java.util.ArrayList;
import java.util.List;

/**
 * The outline of one lava pool ({@link TerracePoolsFeature} with the outline {@code organic}, 0.30.1), drawn afresh from
 * the pool's own seed, so no two pools share a shape. Until 0.30.1 every pool of a feature was the disc of its radius,
 * which on a flat floor always came out as one stamped shape: in the Galleries (radius 5) a 7 x 7 square with a
 * one-block nub in the middle of each side (Taran, 1 Dec 2026: "Can you fix all the lava pools in the lower Galleries
 * having the same shape?", with a picture of a hall floor dotted with identical pools).
 *
 * <p>Size: s is drawn between the feature's least and greatest radius, small pools likelier (u to the power SKEW): in
 * the Galleries (2 to 9) about a third are puddles under 25 blocks and a quarter are pools over 120 (the old disc held
 * 53). Body: a lobe at the origin, an ellipse up to twice as long as it is wide at any angle, and up to four more,
 * either round it (a lobed pond) or each from the last, turning as it goes (a short winding flow, centred on its middle
 * lobe), all blended into one outline: a metaball field, each lobe's edge where its own field is T, so two lobes that
 * meet merge with a smooth waist. The field is read through a domain warp, a fine one that ripples the edge by about a
 * block and one as coarse as the pool that bends it, so no lobe reads as a circle or an ellipse. A share of the pools
 * of size PUDDLE_SIZE or more get one to three puddles a few blocks off (splashes), and a share of those of size
 * ISLAND_SIZE or more one or two islands of their floor's rock. Holes under ISLAND_LEAST cells are filled and every
 * spur is pruned (each cell keeps two neighbours in the outline or more), so no one-block nub or speck is left.
 *
 * <p>{@link #lay} fits the outline to the floor it lies on, as the old disc was fitted: the fluid takes the outline's
 * cells that are floor reached from the origin over the floor and whose four sides are such floor too, so every block
 * of it is held by floor (the rim) or by more of it, and a pool stops a block short of every step, wall and channel.
 * The outline first settles, up to SETTLE columns off the try, where it holds the most fluid, so on a rough floor a
 * pool fills the open patch beside its try rather than failing on its edge (on an open floor it stays put). The rim is
 * the floor round the fluid, the eight cells about each block of it; the rest of the floor stays as it is. The tests
 * lay pools with this same code (GalleriesDecor, DecorBox).
 */
public final class PoolShape {
    /** The field's level at a lobe's edge, and the edge's share of the lobe's field reach: sqrt(1 - sqrt(T)). */
    static final double T = 0.25, E0 = Math.sqrt(1 - Math.sqrt(T));
    /** Sizes: least + (most - least) * u^SKEW. */
    static final double SKEW = 2.0;
    /** The share of pools that run as a flow, of those of size PUDDLE_SIZE or more with puddles, of ISLAND_SIZE or more with islands. */
    static final double FLOW_CHANCE = 0.5, PUDDLE_CHANCE = 0.35, ISLAND_CHANCE = 0.35;
    static final double PUDDLE_SIZE = 3, ISLAND_SIZE = 6;
    /**
     * The fine warp (its reach and period, blocks; the reach less in pools under size 5, which it would break up) and
     * the coarse one (shares of the pool's size). Perlin.noise2 swings about 0.19 either way on average, so the fine warp
     * moves an edge about half a block, enough to step the long straight edges two lobes side by side leave.
     */
    static final double FINE_W = 2.6, FINE_P = 4.0, COARSE_W = 0.37, COARSE_P = 1.5;
    /**
     * Lobes and puddles are pulled in to lie within CAP_K * most + 2 of the origin and within MAX_REACH - 3.5; no cell
     * lies past HARD_K * most + 3, nor more than MAX_REACH columns off either way. So the square {@link #lay} reads and
     * sets, MAX_REACH + 1 each way, lies in the chunks next to the origin's, which a feature may write (the game refuses a
     * block set further off).
     */
    static final double CAP_K = 1.6, HARD_K = 1.75;
    public static final int MAX_REACH = 15;
    /** Holes in the outline smaller than this (cells) are filled: an island is 2 x 2 or more, never a speck. */
    static final int ISLAND_LEAST = 4;
    /** The first lobe's least half-width (blocks). */
    static final double MIN_HALF = 1.5;
    /** An outline the fine warp left with fewer cells than this is drawn again without it. */
    static final int LEAST_CELLS = 6;
    private static final int[] SX = {0, 1, 0, -1}, SZ = {-1, 0, 1, 0};

    /** The pool's drawn size (blocks), and how many lobes, puddles and islands it took. */
    public final double size;
    public final int lobes, puddles, islands;
    /** Half the side of the square that holds the outline (columns from the origin, each way). */
    public final int reach;
    /** The farthest of the outline's cells from the origin (blocks, centre to centre). */
    public final double extent;
    private final boolean[] in;

    private PoolShape(double size, int lobes, int puddles, int islands, int reach, double extent, boolean[] in) {
        this.size = size;
        this.lobes = lobes;
        this.puddles = puddles;
        this.islands = islands;
        this.reach = reach;
        this.extent = extent;
        this.in = in;
    }

    /** Whether cell (dx, dz) from the origin lies in the outline. */
    public boolean in(int dx, int dz) {
        if (Math.abs(dx) > reach || Math.abs(dz) > reach) return false;
        return in[(dz + reach) * (2 * reach + 1) + dx + reach];
    }

    /** How many cells the outline holds. */
    public int cells() {
        int n = 0;
        for (boolean b : in) if (b) n++;
        return n;
    }

    /** The old outline: the disc of radius r (cells with dx^2 + dz^2 <= r^2). */
    public static PoolShape disc(int r) {
        int size = 2 * r + 1;
        boolean[] in = new boolean[size * size];
        for (int dz = -r; dz <= r; dz++) for (int dx = -r; dx <= r; dx++) in[(dz + r) * size + dx + r] = dx * dx + dz * dz <= r * r;
        return new PoolShape(r, 1, 0, 0, r, r, in);
    }

    /** One lobe: an ellipse of semi-axes a and b at angle th round (cx, cz), its field weighted by w. */
    private static final class Lobe {
        double cx, cz;
        final double a, b, ia, ib, cos, sin, w;

        Lobe(double cx, double cz, double a, double b, double th, double w) {
            this.cx = cx;
            this.cz = cz;
            this.a = a;
            this.b = b;
            this.ia = E0 / a;
            this.ib = E0 / b;
            this.cos = Math.cos(th);
            this.sin = Math.sin(th);
            this.w = w;
        }

        /** The farthest its field reaches from its centre. */
        double fieldReach() { return Math.max(a, b) / E0; }

        /** Moves its centre towards the origin until its edge lies within cap of it (its far side). */
        void pullIn(double cap) {
            double d = Math.hypot(cx, cz), far = Math.max(a, b);
            if (d + far <= cap || d == 0) return;
            double k = Math.max(0, cap - far) / d;
            cx *= k;
            cz *= k;
        }

        double field(double x, double z) {
            double dx = x - cx, dz = z - cz;
            double u = (dx * cos + dz * sin) * ia, v = (-dx * sin + dz * cos) * ib;
            double e2 = u * u + v * v;
            if (e2 >= 1) return 0;
            double f = 1 - e2;
            return w * f * f;
        }
    }

    /** Draws from a seed: the n-th draw is uniform in [0, 1). */
    private static final class Draws {
        private final long seed;
        private int n;

        Draws(long seed) { this.seed = seed; }

        double u() { return Hashing.unit(Hashing.mix(seed, 0x5017L, n++, 0x9E37L)); }

        int pick(int... of) { return of[Math.min(of.length - 1, (int) (u() * of.length))]; }
    }

    /**
     * The organic outline of the pool drawn from seed, its size between least and most (blocks; least <= most), as the
     * class tells.
     */
    public static PoolShape organic(long seed, int least, int most) {
        Draws d = new Draws(seed);
        least = Math.max(1, Math.min(least, most));
        double s = least + (most - least) * Math.pow(d.u(), SKEW);
        double cap = Math.min(CAP_K * most + 2, MAX_REACH - 3.5), hard = HARD_K * most + 3;
        List<Lobe> body = new ArrayList<>(), holes = new ArrayList<>();
        // the first lobe, at the origin, never under 3 blocks across (so even the smallest pool keeps a body)
        double q = 1 + d.u(), a = s * (0.8 + 0.2 * d.u());
        body.add(new Lobe(0, 0, a * Math.sqrt(q), Math.max(MIN_HALF, a / Math.sqrt(q)), Math.PI * d.u(), 1));
        int n = s < 3 ? d.pick(0, 1, 1) : s < 5.5 ? d.pick(1, 2, 2) : d.pick(2, 2, 3, 4);
        boolean flow = d.u() < FLOW_CHANCE;
        double heading = 2 * Math.PI * d.u();
        for (int i = 0; i < n; i++) {
            double r = s * (0.32 + 0.3 * d.u()), q2 = 1 + 0.6 * d.u();
            double cx, cz, th;
            if (flow) {
                // each lobe from the last, turning as it goes
                Lobe prev = body.get(body.size() - 1);
                heading += (d.u() - 0.5) * 1.6;
                double dist = ((prev.a + prev.b) / 2 + r) * (0.55 + 0.3 * d.u());
                cx = prev.cx + dist * Math.cos(heading);
                cz = prev.cz + dist * Math.sin(heading);
                th = heading + (d.u() - 0.5) * 0.8;
            } else {
                // round the first
                double phi = 2 * Math.PI * d.u(), dist = s * (0.55 + 0.4 * d.u());
                cx = dist * Math.cos(phi);
                cz = dist * Math.sin(phi);
                th = Math.PI * d.u();
            }
            Lobe l = new Lobe(cx, cz, r * Math.sqrt(q2), r / Math.sqrt(q2), th, 1);
            if (!flow) l.pullIn(cap);
            body.add(l);
        }
        if (flow) {
            // a flow is centred on its middle lobe, so the origin lies in its body, not at one end
            Lobe mid = body.get(body.size() / 2);
            double sx = mid.cx, sz = mid.cz;
            for (Lobe l : body) {
                l.cx -= sx;
                l.cz -= sz;
                l.pullIn(cap);
            }
        }
        int lobes = body.size(), puddles = 0, islands = 0;
        if (s >= PUDDLE_SIZE && d.u() < PUDDLE_CHANCE) {
            int k = d.pick(1, 1, 2, 3);
            for (int i = 0; i < k; i++) {
                double phi = 2 * Math.PI * d.u(), dist = s * (1.0 + 0.3 * d.u()) + 2 + 2 * d.u();
                double r = 1.2 + 1.2 * d.u(), q2 = 1 + 0.5 * d.u(), th = Math.PI * d.u();
                Lobe l = new Lobe(dist * Math.cos(phi), dist * Math.sin(phi), r * Math.sqrt(q2), r / Math.sqrt(q2), th, 1);
                l.pullIn(cap);
                body.add(l);
                puddles++;
            }
        }
        if (s >= ISLAND_SIZE && d.u() < ISLAND_CHANCE) {
            // islands in the first (largest) lobe, away from its edge: a hole in the field, weighted twice
            Lobe main = body.get(0);
            int k = d.pick(1, 1, 2);
            for (int i = 0; i < k; i++) {
                double phi = 2 * Math.PI * d.u(), dist = s * 0.35 * d.u();
                double r = 1.6 + 1.0 * d.u(), ratio = 0.7 + 0.3 * d.u(), th = Math.PI * d.u();
                holes.add(new Lobe(main.cx + dist * Math.cos(phi), main.cz + dist * Math.sin(phi), r, r * ratio, th, 2));
                islands++;
            }
        }
        // the warp: a fine ripple and a coarse bend, anchored so the origin stays where it is
        Perlin p = new Perlin(Hashing.mix(seed, 0x9001L, 0x51L, 0x7FL));
        double fineW = FINE_W * Math.min(1, s / 5), coarseW = COARSE_W * s, coarseP = COARSE_P * s;
        double far = 0;
        for (Lobe l : body) far = Math.max(far, Math.hypot(l.cx, l.cz) + l.fieldReach());
        int r0 = Math.min(MAX_REACH, (int) Math.ceil(Math.min(hard, far + 1.5 * (fineW + coarseW))) + 1);
        int side = 2 * r0 + 1;
        boolean[] m = sample(p, body, holes, fineW, coarseW, coarseP, r0, hard);
        // a puddle the ripple broke up is drawn again without it
        int held = 0;
        for (boolean b : m) if (b) held++;
        if (held < LEAST_CELLS) m = sample(p, body, holes, 0, coarseW, coarseP, r0, hard);
        // crop to the cells it holds
        int reach = 1;
        double extent = 0;
        for (int dz = -r0; dz <= r0; dz++)
            for (int dx = -r0; dx <= r0; dx++) {
                if (!m[(dz + r0) * side + dx + r0]) continue;
                reach = Math.max(reach, Math.max(Math.abs(dx), Math.abs(dz)));
                extent = Math.max(extent, Math.sqrt(dx * dx + dz * dz));
            }
        int size = 2 * reach + 1;
        boolean[] in = new boolean[size * size];
        for (int dz = -reach; dz <= reach; dz++)
            for (int dx = -reach; dx <= reach; dx++) in[(dz + reach) * size + dx + reach] = m[(dz + r0) * side + dx + r0];
        return new PoolShape(s, lobes, puddles, islands, reach, extent, in);
    }

    /**
     * The outline on the square of half-side r0: the cells within hard of the origin where the warped field of the body,
     * less the holes', passes T, its small holes filled and its spurs pruned.
     */
    private static boolean[] sample(Perlin p, List<Lobe> body, List<Lobe> holes, double fineW, double coarseW, double coarseP, int r0, double hard) {
        int side = 2 * r0 + 1;
        boolean[] m = new boolean[side * side];
        double[] w0 = warp(p, 0, 0, fineW, coarseW, coarseP), w = new double[2];
        for (int dz = -r0; dz <= r0; dz++)
            for (int dx = -r0; dx <= r0; dx++) {
                if (dx * dx + dz * dz > hard * hard) continue;
                warpInto(p, dx, dz, fineW, coarseW, coarseP, w);
                double x = w[0] - w0[0], z = w[1] - w0[1], f = 0;
                for (Lobe l : body) f += l.field(x, z);
                if (f <= T) continue;
                for (Lobe l : holes) f -= l.field(x, z);
                m[(dz + r0) * side + dx + r0] = f > T;
            }
        fillHoles(m, side, ISLAND_LEAST);
        prune(m, side);
        return m;
    }

    private static double[] warp(Perlin p, double x, double z, double fineW, double coarseW, double coarseP) {
        double[] w = new double[2];
        warpInto(p, x, z, fineW, coarseW, coarseP, w);
        return w;
    }

    private static void warpInto(Perlin p, double x, double z, double fineW, double coarseW, double coarseP, double[] w) {
        double fx = x / FINE_P, fz = z / FINE_P, cx = x / coarseP, cz = z / coarseP;
        w[0] = x + fineW * p.noise2(fx, fz) + coarseW * p.noise2(cx - 91.7, cz + 12.9);
        w[1] = z + fineW * p.noise2(fx + 57.3, fz - 23.1) + coarseW * p.noise2(cx + 33.3, cz + 71.1);
    }

    /** Fills every hole of m (open cells walled in by its cells) smaller than least. */
    private static void fillHoles(boolean[] m, int side, int least) {
        byte[] seen = new byte[side * side];
        int[] queue = new int[side * side];
        for (int start = 0; start < m.length; start++) {
            if (m[start] || seen[start] != 0) continue;
            int head = 0, tail = 0;
            boolean border = false;
            queue[tail++] = start;
            seen[start] = 1;
            while (head < tail) {
                int i = queue[head++], x = i % side, z = i / side;
                if (x == 0 || z == 0 || x == side - 1 || z == side - 1) border = true;
                for (int k = 0; k < 4; k++) {
                    int nx = x + SX[k], nz = z + SZ[k];
                    if (nx < 0 || nz < 0 || nx >= side || nz >= side) continue;
                    int j = nz * side + nx;
                    if (m[j] || seen[j] != 0) continue;
                    seen[j] = 1;
                    queue[tail++] = j;
                }
            }
            if (!border && tail < least) for (int k = 0; k < tail; k++) m[queue[k]] = true;
        }
    }

    /** Takes out every cell of m with fewer than two of its four sides in m, again until none is left: no spur, no nub. */
    static void prune(boolean[] m, int side) {
        boolean changed = true;
        while (changed) {
            changed = false;
            for (int z = 0; z < side; z++)
                for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    if (!m[i]) continue;
                    int n = 0;
                    for (int k = 0; k < 4; k++) {
                        int nx = x + SX[k], nz = z + SZ[k];
                        if (nx >= 0 && nz >= 0 && nx < side && nz < side && m[nz * side + nx]) n++;
                    }
                    if (n < 2) {
                        m[i] = false;
                        changed = true;
                    }
                }
        }
    }

    /** Whether the floor at cell (dx, dz) from the origin, in the pool's row, is floor a pool may take. */
    @FunctionalInterface
    public interface Floor {
        boolean at(int dx, int dz);
    }

    /** A pool fitted to its floor ({@link #lay}). */
    public static final class Layout {
        /** The pool's cells (fluid or rim), cells that are no floor, floor the pool leaves as it is; 0: not read. */
        public static final byte POOL = 1, NO_FLOOR = 2, LEFT = 3;
        /** Half the side of the square (columns from the origin, each way). */
        public final int r;
        /** By cell, (dz + r) * (2r + 1) + dx + r: POOL, NO_FLOOR, LEFT or 0. */
        public final byte[] cell;
        /** By cell: the cells that hold the fluid. */
        public final boolean[] fluid;
        /** The floor cells reached from the origin, and the fluid's cells. */
        public final int reached, fluids;
        /** Where the outline's centre settled (columns from the origin). */
        public final int sx, sz;
        /** The farthest of the pool's cells, its fluid and its rim, from where it settled (blocks, centre to centre). */
        public final double extent;

        Layout(int r, byte[] cell, boolean[] fluid, int reached, int fluids, int sx, int sz, double extent) {
            this.r = r;
            this.cell = cell;
            this.fluid = fluid;
            this.reached = reached;
            this.fluids = fluids;
            this.sx = sx;
            this.sz = sz;
            this.extent = extent;
        }

        public int index(int dx, int dz) { return (dz + r) * (2 * r + 1) + dx + r; }
    }

    /** How far an outline may settle from the try's spot to lie on more of the open floor (columns, each way). */
    public static final int SETTLE = 3;

    /** {@link #lay(Floor, int)} where the outline settles up to SETTLE columns off the origin. */
    public Layout lay(Floor floor) { return lay(floor, SETTLE); }

    /**
     * The pool on its floor ({@link Floor}, read once a cell): the floor reached from the origin over the square round
     * the outline, the outline settled where, within {@code settle} columns of the origin each way (fewer where the
     * square would pass MAX_REACH + 1), it holds the most fluid (ties go to the nearest), the fluid on its cells whose
     * four sides are such floor, pruned of spurs, and its rim, the floor in the eight cells round each block of the
     * fluid. So on a rough floor a pool settles into the open patch beside the try instead of failing on its edge,
     * and on an open floor it stays where it was tried. With the origin no floor, nothing is reached.
     */
    public Layout lay(Floor floor, int settle) {
        int shift = Math.max(0, Math.min(settle, MAX_REACH - reach));
        int r = reach + 1 + shift, side = 2 * r + 1;
        byte[] cell = new byte[side * side];
        boolean[] fluid = new boolean[side * side];
        int reached = 0;
        if (floor.at(0, 0)) {
            int[] queue = new int[side * side];
            int head = 0, tail = 0;
            queue[tail++] = r * side + r;
            cell[r * side + r] = Layout.LEFT;
            while (head < tail) {
                int i = queue[head++], x = i % side, z = i / side;
                reached++;
                for (int k = 0; k < 4; k++) {
                    int nx = x + SX[k], nz = z + SZ[k];
                    if (nx < 0 || nz < 0 || nx >= side || nz >= side) continue;
                    int j = nz * side + nx;
                    if (cell[j] != 0) continue;
                    if (!floor.at(nx - r, nz - r)) { cell[j] = Layout.NO_FLOOR; continue; }
                    cell[j] = Layout.LEFT;
                    queue[tail++] = j;
                }
            }
        }
        // where the outline holds the most fluid: each cell of it on reached floor with reached floor on its four sides
        int bestX = 0, bestZ = 0, best = -1, bestD = Integer.MAX_VALUE;
        if (reached > 0) {
            int os = 2 * reach + 1;
            for (int oz = -shift; oz <= shift; oz++)
                for (int ox = -shift; ox <= shift; ox++) {
                    int n = 0;
                    for (int z = 0; z < os; z++)
                        for (int x = 0; x < os; x++) {
                            if (!in[z * os + x]) continue;
                            int c = (z - reach + oz + r) * side + x - reach + ox + r;
                            if (cell[c] == Layout.LEFT && cell[c - 1] == Layout.LEFT && cell[c + 1] == Layout.LEFT
                                    && cell[c - side] == Layout.LEFT && cell[c + side] == Layout.LEFT) n++;
                        }
                    int d = Math.abs(ox) + Math.abs(oz);
                    if (n > best || n == best && d < bestD) {
                        best = n;
                        bestD = d;
                        bestX = ox;
                        bestZ = oz;
                    }
                }
        }
        for (int z = 1; z < side - 1; z++)
            for (int x = 1; x < side - 1; x++) {
                int i = z * side + x;
                if (cell[i] != Layout.LEFT || !in(x - r - bestX, z - r - bestZ)) continue;
                boolean held = true;
                for (int k = 0; k < 4 && held; k++) held = cell[(z + SZ[k]) * side + x + SX[k]] == Layout.LEFT;
                fluid[i] = held;
            }
        prune(fluid, side);
        int fluids = 0;
        double extent = 0;
        for (int z = 0; z < side; z++)
            for (int x = 0; x < side; x++) {
                int i = z * side + x;
                if (fluid[i]) fluids++;
                else if (cell[i] == Layout.LEFT) {
                    boolean rim = false;
                    for (int ez = -1; ez <= 1 && !rim; ez++)
                        for (int ex = -1; ex <= 1 && !rim; ex++) {
                            int nx = x + ex, nz = z + ez;
                            rim = nx >= 0 && nz >= 0 && nx < side && nz < side && fluid[nz * side + nx];
                        }
                    if (!rim) continue;
                } else continue;
                cell[i] = Layout.POOL;
                int ex = x - r - bestX, ez = z - r - bestZ;
                extent = Math.max(extent, Math.sqrt(ex * ex + ez * ez));
            }
        return new Layout(r, cell, fluid, reached, fluids, bestX, bestZ, extent);
    }
}
