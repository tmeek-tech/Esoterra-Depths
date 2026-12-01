package com.explorationremix.world.terrain;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Tectonic's underground rivers (the pack's tall flooded tunnels at sea level under its river lines, with their pillars,
 * glow lichen and lanterns): how far a block lies from their open space, so the Upper Caves stay sealed off from a
 * river's water and open into it only over its water line (Taran, 2026-12-01: "fix this mod's caves overlapping with
 * Tectonic's river caves", then "Open into it above the water"; see {@link UpperShapes#RIVER_KEEP}).
 *
 * <p>A river's open space is every block the pack leaves open ({@link UpperShapes.Pack}) where Tectonic's river term
 * ({@link Source#river}) is under {@link #OPEN}: its tunnel, the tunnel's water, and the pack's own caves where they run
 * into it (the river floods those too). Tectonic's aquifer floods a river to the sea's level, so its water is all of it
 * up to {@link #waterTop}. The distance is Euclidean between block centres, exact up to {@link #REACH}
 * (anything further reads {@link #FAR}). It is worked out a chunk (16 x 16 columns) at a time from the blocks within
 * REACH round the chunk, and kept, so a chunk's columns ask the pack once between them.
 *
 * <p>The river term, like the pack's other terrain, is blended straight between the corners of its noise cells (4 blocks
 * across, 8 up), so no block reads less than the least of its cell's corners: a chunk whose nearby corners all read
 * {@link #OPEN} or more has no river near it, and the corners of most chunks are never read at all
 * ({@link Source#columnFloor}). A pure function of the seed and the pack: the same on every call, safe on any thread.
 */
public final class RiverField {
    /** Tectonic's rivers as the world builds them. */
    public interface Source {
        /** Tectonic's river term at a block, as a noise chunk reads it: negative in and round a river's tunnel. */
        double river(int x, int y, int z);

        /**
         * A floor under the river term at every height of the column at (x, z), where x and z are corners of the noise
         * cells (multiples of 4), or -infinity if none is known. Lets a chunk far from any river skip its corners.
         */
        default double columnFloor(int x, int z) { return Double.NEGATIVE_INFINITY; }
    }

    /** Where the pack is open and the river term reads under this, the block is the river's. */
    public static final double OPEN = -0.05;
    /**
     * Where the river term reads under this, the block is open whatever the pack's terrain does there: the pack adds the
     * term to terrain that never reads over 0.4583 (Tectonic's squeezed density), so no need to ask the pack.
     */
    static final double OPEN_SURE = -0.47;
    /** Distances are exact up to this many blocks. */
    public static final int REACH = 10;
    /** What {@link #dist} reads where no river lies within {@link #REACH}. */
    public static final double FAR = REACH + 1;
    /** The heights the river term is read between (Tectonic's rivers lie about y 35 to 100, never outside these). */
    public static final int Y_MIN = 0, Y_MAX = 160;
    private static final int CELL_W = 4, CELL_H = 8;
    /** Kept chunks; past this many the store starts over (a chunk with a river keeps about 20 KB, one without nothing). */
    private static final int MAX_TILES = 2048;
    /** Distances are kept in sixteenths of a block. */
    private static final double UNIT = 16.0;
    private static final int FAR_CODE = (int) Math.round(FAR * UNIT);

    private final Source source;
    private final UpperShapes.Pack pack;
    private final int waterTop;
    private final ConcurrentHashMap<Long, Tile> tiles = new ConcurrentHashMap<>();

    /** @param seaLevel the pack's sea level, to which Tectonic's aquifer floods the rivers (63) */
    public RiverField(Source source, UpperShapes.Pack pack, int seaLevel) {
        this.source = source;
        this.pack = pack;
        this.waterTop = seaLevel - 1;
    }

    /** The rivers' term, for the dev commands. */
    public Source source() { return source; }

    /** The highest height a river's water fills (one under the sea's level): over it a river's open space is air. */
    public int waterTop() { return waterTop; }

    /** Distance in blocks from a block to the nearest block of a river's open space: 0 in it, {@link #FAR} with none within {@link #REACH}. */
    public double dist(int x, int y, int z) { return tile(x >> 4, z >> 4).dist(x, y, z); }

    /** True in a river's open space. */
    public boolean open(int x, int y, int z) { return dist(x, y, z) == 0; }

    /** The distances over chunk (cx, cz), worked out on first use. */
    public Tile tile(int cx, int cz) {
        long k = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
        Tile t = tiles.get(k);
        if (t != null) return t;
        if (tiles.size() > MAX_TILES) tiles.clear();
        return tiles.computeIfAbsent(k, kk -> build(cx, cz));
    }

    /** A chunk's distances: from height {@code y0} up, {@code ny} heights per column (none: no river within reach). */
    public static final class Tile {
        static final Tile NONE = new Tile(0, 0, 0, 0, null);
        final int x0, z0, y0, ny;
        private final byte[] d;

        Tile(int x0, int z0, int y0, int ny, byte[] d) {
            this.x0 = x0;
            this.z0 = z0;
            this.y0 = y0;
            this.ny = ny;
            this.d = d;
        }

        /** True where a river lies within reach of the chunk. */
        public boolean any() { return d != null; }

        /** See {@link RiverField#dist}; (x, z) must lie in this chunk. */
        public double dist(int x, int y, int z) {
            if (d == null || y < y0 || y >= y0 + ny) return FAR;
            return (d[(((x - x0) << 4) | (z - z0)) * ny + (y - y0)] & 0xFF) / UNIT;
        }
    }

    // ------------------------------------------------------------------------------------------------ building a tile

    private Tile build(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        int ax = x0 - REACH, az = z0 - REACH, n = 16 + 2 * REACH;
        // 1. the noise cells' corners round the chunk: which heights of cells could read under OPEN
        int gx0 = Math.floorDiv(ax, CELL_W), gx1 = Math.floorDiv(ax + n - 1, CELL_W) + 1;
        int gz0 = Math.floorDiv(az, CELL_W), gz1 = Math.floorDiv(az + n - 1, CELL_W) + 1;
        int gy0 = Math.floorDiv(Y_MIN, CELL_H), gy1 = Math.floorDiv(Y_MAX, CELL_H) + 1;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int gx = gx0; gx <= gx1; gx++) {
            for (int gz = gz0; gz <= gz1; gz++) {
                if (source.columnFloor(gx * CELL_W, gz * CELL_W) >= OPEN) continue;
                for (int gy = gy0; gy <= gy1; gy++) {
                    if (source.river(gx * CELL_W, gy * CELL_H, gz * CELL_W) < OPEN) {
                        lo = Math.min(lo, gy);
                        hi = Math.max(hi, gy);
                    }
                }
            }
        }
        if (lo > hi) return Tile.NONE;
        // a block reads under OPEN only in a cell with such a corner: the cells just under and over the lowest and highest
        int ya = Math.max(Y_MIN, (lo - 1) * CELL_H), yb = Math.min(Y_MAX, (hi + 1) * CELL_H);
        // 2. the river's open blocks over [ya, yb] in the chunk and REACH round it
        int ny = yb - ya + 1;
        boolean[] open = new boolean[n * n * ny];
        int openLo = Integer.MAX_VALUE, openHi = Integer.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < n; k++) {
                int x = ax + i, z = az + k;
                for (int j = 0; j < ny; j++) {
                    int y = ya + j;
                    double r = source.river(x, y, z);
                    if (r >= OPEN) continue;
                    if (r >= OPEN_SURE && pack.density(x, y, z) >= 0) continue;
                    open[(i * n + k) * ny + j] = true;
                    openLo = Math.min(openLo, y);
                    openHi = Math.max(openHi, y);
                }
            }
        }
        if (openLo > openHi) return Tile.NONE;
        // 3. Euclidean distances over the open blocks and REACH over and under them
        int ylo = openLo - REACH, yhi = openHi + REACH, my = yhi - ylo + 1;
        double big = (double) (n + my) * (n + my) + 1;
        double[] f = new double[n * n * my];
        java.util.Arrays.fill(f, big);
        for (int i = 0; i < n; i++)
            for (int k = 0; k < n; k++)
                for (int j = 0; j < ny; j++)
                    if (open[(i * n + k) * ny + j]) f[(i * n + k) * my + (ya + j - ylo)] = 0;
        int longest = Math.max(n, my);
        double[] line = new double[longest], out = new double[longest], zb = new double[longest + 1];
        int[] v = new int[longest];
        // along y (contiguous), then z, then x
        for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) edt(f, (i * n + k) * my, 1, my, line, out, v, zb);
        for (int i = 0; i < n; i++) for (int j = 0; j < my; j++) edt(f, i * n * my + j, my, n, line, out, v, zb);
        for (int k = 0; k < n; k++) for (int j = 0; j < my; j++) edt(f, k * my + j, n * my, n, line, out, v, zb);
        byte[] d = new byte[256 * my];
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int base = ((lx + REACH) * n + (lz + REACH)) * my, at = ((lx << 4) | lz) * my;
                for (int j = 0; j < my; j++) {
                    double e = Math.sqrt(f[base + j]);
                    d[at + j] = (byte) (e > REACH ? FAR_CODE : Math.min(FAR_CODE, (int) Math.round(e * UNIT)));
                }
            }
        }
        return new Tile(x0, z0, ylo, my, d);
    }

    /**
     * The squared distance transform of one line of {@code f} (Felzenszwalb and Huttenlocher): each entry becomes the least
     * of {@code f[p] + (q - p)^2} over the line, in place.
     */
    private static void edt(double[] f, int off, int stride, int len, double[] line, double[] out, int[] v, double[] zb) {
        for (int q = 0; q < len; q++) line[q] = f[off + q * stride];
        int k = 0;
        v[0] = 0;
        zb[0] = Double.NEGATIVE_INFINITY;
        zb[1] = Double.POSITIVE_INFINITY;
        for (int q = 1; q < len; q++) {
            double s = ((line[q] + (double) q * q) - (line[v[k]] + (double) v[k] * v[k])) / (2.0 * q - 2.0 * v[k]);
            while (s <= zb[k]) {
                k--;
                s = ((line[q] + (double) q * q) - (line[v[k]] + (double) v[k] * v[k])) / (2.0 * q - 2.0 * v[k]);
            }
            k++;
            v[k] = q;
            zb[k] = s;
            zb[k + 1] = Double.POSITIVE_INFINITY;
        }
        k = 0;
        for (int q = 0; q < len; q++) {
            while (zb[k + 1] < q) k++;
            double dq = q - v[k];
            out[q] = dq * dq + line[v[k]];
        }
        for (int q = 0; q < len; q++) f[off + q * stride] = out[q];
    }
}
