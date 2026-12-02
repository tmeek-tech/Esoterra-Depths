package com.explorationremix.world.nether;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's layered stone bands in the Nether, scaled up and reshaped (0.33.3; Taran, 2026-12-02: "scale up and tweak
 * Create's banded veins to make them look good", "I meant Create's layered stone bands in the nether.").
 *
 * <p>Create's own ({@code create:striated_ores_nether}) is a ball 31 blocks across in one chunk in 18, from y 40 to 90:
 * stripes of scoria with blackstone and basalt, or of scorchia with soul soil, magma and basalt, each 1 to 5 blocks
 * thick, cut off sharp at the ball's skin. In the pack's Amplified Nether (256 rows of cliffs) they are small, round and
 * only in the bottom fifth. These keep Create's two recipes, its stones and its rule (never two of a layer running), and
 * change the shape:
 * <ul>
 *     <li>a lens laid along its bedding, {@link #RADIUS_MIN} to {@link #RADIUS_MAX} blocks out from its middle along the
 *     bands and {@link #HALF_MIN} to {@link #HALF_MAX} across them, its footprint an oval; so a cliff cut through one
 *     shows a stack of long stripes, the middle ones running farthest, those near its top and bottom pinching out
 *     sooner, as real beds do in a lens of rock;</li>
 *     <li>the bedding tilted up to {@link #DIP_MAX} degrees (most lie nearly flat), gently folded, and dished up or down
 *     towards its rim;</li>
 *     <li>each band's edge wobbling about a block, each band reaching out its own way, and the lens's rim ragged, so no
 *     edge is a straight line or a ball's skin;</li>
 *     <li>a band of two rocks (basalt and smooth basalt, soul soil and soul sand) in patches of each, not a block-by-block
 *     speckle;</li>
 *     <li>{@link #PER_CELL} lenses in every {@link #CELL} by {@link #CELL} column, at any height of the Nether's own rows,
 *     two in one column kept apart.</li>
 * </ul>
 * Only the Nether's base stone (netherrack, basalt, blackstone) turns; the host layers leave it as it was.
 */
public final class NetherBands {
    /** A column of the world holds {@link #PER_CELL} lenses. */
    static final int CELL = 128, PER_CELL = 2;
    /** Out from a lens's middle along its bands (each way), and across them (each way). */
    static final double RADIUS_MIN = 36, RADIUS_MAX = 62, HALF_MIN = 14, HALF_MAX = 24;
    /** The oval's narrow way, as a share of its long way. */
    static final double OVAL_MIN = 0.65;
    /** The steepest bedding, in degrees; most lenses lie flatter ({@link #dip}). */
    static final double DIP_MAX = 32;
    /** The folds: up to this many blocks up and down, over this many blocks. */
    static final double FOLD_MAX = 4.5, FOLD_LEN_MIN = 48, FOLD_LEN_MAX = 110;
    /** How far the bands dish up or down at the rim. */
    static final double BOWL_MAX = 5;
    /** Every band's thickness, times Create's recipe in blocks ({@link Kind}). */
    static final double THICKNESS = 1.0;
    /** A band's edge wobbles this many blocks either way. */
    static final double WOBBLE = 0.9;
    /** The rim: ragged by this share of the lens's size, and each band reaching this share of it at least. */
    static final double RIM = 0.2, REACH_MIN = 0.8;
    /** Lenses keep their middles this far from the Nether's floor and roof. */
    static final int MARGIN = 14;

    private static final long SALT = 0x4E65746842616E64L;

    /** What a band is made of; HOST leaves the rock that was there. */
    public enum Rock { HOST, SCORIA, SCORCHIA, BLACKSTONE, BASALT, SMOOTH_BASALT, SOUL_SOIL, SOUL_SAND, MAGMA }

    /** One of a recipe's layers: its rock (two rocks lie in patches), thickness range in blocks, and weight. */
    record Layer(Rock a, Rock b, double min, double max, int weight) {
        Layer(Rock a, double min, double max, int weight) { this(a, a, min, max, weight); }
        boolean host() { return a == Rock.HOST; }
    }

    /**
     * Create's two recipes (create:striated_ores_nether, Create 6.0.8), their weights as Create's and their thicknesses
     * about one and a half times: the host 1, scoria 2 to 5, blackstone 1 to 2, basalt 2 to 3 in Create.
     */
    public enum Kind {
        SCORIA(new Layer(Rock.HOST, 1.5, 3, 1), new Layer(Rock.SCORIA, 3, 8, 2), new Layer(Rock.BLACKSTONE, 1.5, 3, 1),
                new Layer(Rock.BASALT, Rock.SMOOTH_BASALT, 3, 5, 1)),
        SCORCHIA(new Layer(Rock.HOST, 1.5, 3, 4), new Layer(Rock.SCORCHIA, 3, 8, 8), new Layer(Rock.SOUL_SOIL, Rock.SOUL_SAND, 1.5, 4.5, 4),
                new Layer(Rock.MAGMA, 1, 1.5, 1), new Layer(Rock.BASALT, Rock.SMOOTH_BASALT, 3, 5, 4));

        final Layer[] layers;

        Kind(Layer... layers) { this.layers = layers; }

        /** Create's roll: a weighted pick among the layers, never the one just laid. */
        Layer next(Layer last, Dice d) {
            int total = 0;
            for (Layer l : layers) if (l != last) total += l.weight;
            int pick = (int) (d.unit() * total);
            for (Layer l : layers) {
                if (l == last) continue;
                pick -= l.weight;
                if (pick < 0) return l;
            }
            return layers[0];
        }
    }

    /** One lens of bands. */
    public static final class Formation {
        public final Kind kind;
        /** Its middle. */
        public final double x, y, z;
        /** Along its dip (in the bedding), along its strike (in the bedding, level), and across the bedding. */
        final double ux, uy, uz, vx, vz, nx, ny, nz;
        /** Out along u and v, and across. */
        public final double ru, rv, half;
        final double foldAmp, foldDu, foldDv, foldK, foldPhase, bowl;
        /** Band i runs from starts[i] to starts[i + 1] across the bedding (blocks from the middle). */
        final double[] starts;
        final Layer[] layers;
        final double[] reach;
        /** The box it can touch. */
        public final int minX, maxX, minY, maxY, minZ, maxZ;

        Formation(Kind kind, double x, double y, double z, double dipDeg, double strikeDeg, double ru, double rv, double half,
                  double foldAmp, double foldDir, double foldLen, double foldPhase, double bowl, Dice d) {
            this.kind = kind;
            this.x = x; this.y = y; this.z = z;
            double dip = Math.toRadians(dipDeg), th = Math.toRadians(strikeDeg);
            double sd = Math.sin(dip), cd = Math.cos(dip), st = Math.sin(th), ct = Math.cos(th);
            ux = cd * ct; uy = sd; uz = cd * st;
            vx = -st; vz = ct;
            nx = -sd * ct; ny = cd; nz = -sd * st;
            this.ru = ru; this.rv = rv; this.half = half;
            this.foldAmp = foldAmp;
            this.foldDu = Math.cos(foldDir); this.foldDv = Math.sin(foldDir);
            this.foldK = 2 * Math.PI / foldLen;
            this.foldPhase = foldPhase;
            this.bowl = bowl;
            // the bands, bottom to top, from below the lowest fold to above the highest: a lens reaches sqrt(1 + RIM) of
            // its half thickness across at its middle, and its bowl (1 + RIM) squared times the bowl out at its rim
            double extent = half * Math.sqrt(1 + RIM) + foldAmp + Math.abs(bowl) * (1 + RIM) * (1 + RIM) + WOBBLE + 2;
            List<Double> s = new ArrayList<>();
            List<Layer> ls = new ArrayList<>();
            List<Double> rs = new ArrayList<>();
            double at = -extent - d.unit() * 3;
            Layer last = null;
            while (at < extent) {
                Layer l = kind.next(last, d);
                s.add(at);
                ls.add(l);
                rs.add(REACH_MIN + (1 - REACH_MIN) * d.unit());
                at += (l.min + (l.max - l.min) * d.unit()) * THICKNESS;
                last = l;
            }
            s.add(at);
            starts = s.stream().mapToDouble(Double::doubleValue).toArray();
            layers = ls.toArray(new Layer[0]);
            reach = rs.stream().mapToDouble(Double::doubleValue).toArray();
            // the box: the oriented box's eight corners, grown by the rim's raggedness
            double grow = 1 + RIM;
            double eu = ru * grow, ev = rv * grow, en = extent;
            double lx = Double.MAX_VALUE, hx = -Double.MAX_VALUE, ly = Double.MAX_VALUE, hy = -Double.MAX_VALUE, lz = Double.MAX_VALUE, hz = -Double.MAX_VALUE;
            for (int i = 0; i < 8; i++) {
                double a = (i & 1) == 0 ? -eu : eu, b = (i & 2) == 0 ? -ev : ev, c = (i & 4) == 0 ? -en : en;
                double px = x + a * ux + b * vx + c * nx, py = y + a * uy + c * ny, pz = z + a * uz + b * vz + c * nz;
                lx = Math.min(lx, px); hx = Math.max(hx, px);
                ly = Math.min(ly, py); hy = Math.max(hy, py);
                lz = Math.min(lz, pz); hz = Math.max(hz, pz);
            }
            minX = (int) Math.floor(lx); maxX = (int) Math.ceil(hx);
            minY = (int) Math.floor(ly); maxY = (int) Math.ceil(hy);
            minZ = (int) Math.floor(lz); maxZ = (int) Math.ceil(hz);
        }

        /** How many bands of each layer, bottom to top (for tests and the dev command). */
        public int bands() { return layers.length; }

        boolean touches(int x0, int z0, int x1, int z1) { return maxX >= x0 && minX <= x1 && maxZ >= z0 && minZ <= z1; }

        boolean contains(int bx, int by, int bz) {
            return bx >= minX && bx <= maxX && by >= minY && by <= maxY && bz >= minZ && bz <= maxZ;
        }
    }

    private final long seed;
    /** The Nether's own rows: its floor and how many rows its terrain fills (256 in Amplified Nether, 128 in vanilla). */
    private final int floor, depth;
    private final Perlin rim, wobble, patch;

    public NetherBands(long seed, int floor, int depth) {
        this.seed = seed;
        this.floor = floor;
        this.depth = depth;
        rim = new Perlin(seed ^ SALT ^ 0x52696DL);
        wobble = new Perlin(seed ^ SALT ^ 0x576F62L);
        patch = new Perlin(seed ^ SALT ^ 0x506174L);
    }

    private static volatile NetherBands last;

    /** The bands of a world (one kept: the Nether's generator asks for the same seed and rows every time). */
    public static NetherBands of(long seed, int floor, int depth) {
        NetherBands b = last;
        if (b == null || b.seed != seed || b.floor != floor || b.depth != depth) last = b = new NetherBands(seed, floor, depth);
        return b;
    }

    /** The lenses of one column of {@link #CELL} by {@link #CELL} blocks. */
    public List<Formation> cell(int cx, int cz) {
        List<Formation> out = new ArrayList<>(PER_CELL);
        int lo = floor + MARGIN, hi = floor + depth - MARGIN;
        if (hi <= lo) return out;
        for (int k = 0; k < PER_CELL; k++) {
            Dice d = new Dice(Hashing.mix(seed ^ SALT, cx, k, cz));
            Kind kind = d.unit() < 0.5 ? Kind.SCORIA : Kind.SCORCHIA;
            double x = (double) cx * CELL + d.unit() * CELL, z = (double) cz * CELL + d.unit() * CELL;
            double r = RADIUS_MIN + (RADIUS_MAX - RADIUS_MIN) * d.unit();
            double oval = OVAL_MIN + (1 - OVAL_MIN) * d.unit();
            double half = HALF_MIN + (HALF_MAX - HALF_MIN) * d.unit();
            double dip = dip(d.unit()), strike = 360 * d.unit();
            double foldAmp = FOLD_MAX * d.unit(), foldDir = 2 * Math.PI * d.unit();
            double foldLen = FOLD_LEN_MIN + (FOLD_LEN_MAX - FOLD_LEN_MIN) * d.unit(), foldPhase = 2 * Math.PI * d.unit();
            double bowl = BOWL_MAX * (2 * d.unit() - 1);
            // keep a second lens off the first: a few heights tried, else none
            double y = Double.NaN;
            for (int t = 0; t < 4 && Double.isNaN(y); t++) {
                double ty = lo + d.unit() * (hi - lo);
                boolean clear = true;
                for (Formation f : out) {
                    double dx = f.x - x, dz = f.z - z;
                    boolean apartAcross = Math.abs(f.y - ty) > f.half + half + FOLD_MAX * 2 + 6;
                    boolean apartAlong = Math.sqrt(dx * dx + dz * dz) > Math.max(f.ru, f.rv) + r + 8;
                    if (!apartAcross && !apartAlong) clear = false;
                }
                if (clear) y = ty;
            }
            if (Double.isNaN(y)) continue;
            // long way along the dip or along the strike, at random
            boolean longAlongDip = d.unit() < 0.5;
            double ru = longAlongDip ? r : r * oval, rv = longAlongDip ? r * oval : r;
            out.add(new Formation(kind, x, y, z, dip, strike, ru, rv, half, foldAmp, foldDir, foldLen, foldPhase, bowl, d));
        }
        return out;
    }

    /** Most bedding lies flat or nearly so; a few lenses tilt up to {@link #DIP_MAX}. */
    static double dip(double u) { return DIP_MAX * u * u; }

    /** The lenses whose boxes touch the chunk (16 by 16 columns from minX, minZ). */
    public List<Formation> near(int chunkX, int chunkZ) {
        int x0 = chunkX << 4, z0 = chunkZ << 4, x1 = x0 + 15, z1 = z0 + 15;
        int cx = Math.floorDiv(x0, CELL), cz = Math.floorDiv(z0, CELL);
        List<Formation> out = new ArrayList<>(2);
        for (int i = cx - 1; i <= cx + 1; i++)
            for (int k = cz - 1; k <= cz + 1; k++)
                for (Formation f : cell(i, k)) if (f.touches(x0, z0, x1, z1)) out.add(f);
        return out;
    }

    /**
     * The band rock at a block, from the lenses given (those near its chunk): null outside every lens and in a host
     * band. Where two lenses meet, the one the block lies deeper in wins.
     */
    public Rock at(List<Formation> fs, int bx, int by, int bz) {
        Rock best = null;
        double bestDepth = Double.MAX_VALUE;
        for (int i = 0, n = fs.size(); i < n; i++) {
            Formation f = fs.get(i);
            if (!f.contains(bx, by, bz)) continue;
            double px = bx + 0.5 - f.x, py = by + 0.5 - f.y, pz = bz + 0.5 - f.z;
            double u = px * f.ux + py * f.uy + pz * f.uz;
            double v = px * f.vx + pz * f.vz;
            double w = px * f.nx + py * f.ny + pz * f.nz;
            double au = u / f.ru, av = v / f.rv;
            double flat = au * au + av * av;
            if (flat > (1 + RIM) * (1 + RIM)) continue;
            double fold = f.foldAmp * Math.sin(f.foldK * (u * f.foldDu + v * f.foldDv) + f.foldPhase) + f.bowl * flat;
            double t = w + fold;
            double aw = t / f.half;
            // a blunt lens: near its full thickness most of the way out, then closing (an oval's square: r^4)
            double q = flat * flat + aw * aw;
            if (q > (1 + RIM) * 1.02) continue;
            double edge = 1 + RIM * rim.noise3(bx / 13.0, by / 11.0, bz / 13.0);
            if (q > edge) continue;
            double s = t + WOBBLE * wobble.noise3(bx / 7.0, by / 6.0, bz / 7.0);
            int band = band(f.starts, s);
            if (band < 0) continue;
            double depth = q / (edge * f.reach[band]);
            if (depth > 1 || depth >= bestDepth) continue;
            bestDepth = depth;
            Layer l = f.layers[band];
            best = l.host() ? Rock.HOST : (l.a == l.b || patch.noise3(bx / 6.0, by / 5.0, bz / 6.0) > 0 ? l.a : l.b);
        }
        return best == Rock.HOST ? null : best;
    }

    /** The band holding s across the bedding, or -1 outside the stack. */
    static int band(double[] starts, double s) {
        if (s < starts[0] || s >= starts[starts.length - 1]) return -1;
        int lo = 0, hi = starts.length - 2;
        while (lo < hi) {
            int mid = (lo + hi + 1) >>> 1;
            if (starts[mid] <= s) lo = mid; else hi = mid - 1;
        }
        return lo;
    }

    /** A seeded run of numbers in [0, 1). */
    static final class Dice {
        private long h;
        private int i;

        Dice(long h) { this.h = h; }

        double unit() { return Hashing.unit(Hashing.mix(h, ++i, 0x44, 0x69)); }
    }
}
