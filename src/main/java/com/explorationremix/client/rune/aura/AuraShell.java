package com.explorationremix.client.rune.aura;

import java.util.ArrayDeque;
import java.util.Arrays;

/**
 * The pure geometry of a rune look's shell (0.24.7, Taran 2026-11-28: "Put the effect on a layer that has transparency
 * and is slightly larger than the armor or weapon"): where its cells lie on a face of the piece, how the shell stands off
 * the piece, and which way a weapon runs.
 *
 * <p>The shell is cut from what is actually drawn: each face of the item's model or the armor's model, cut into the
 * texels its texture shows there. Only opaque texels carry the shell, so it has the piece's own pixel outline, and round
 * them a rim of cells on the clear texels nearby ({@link #layout}'s {@code rim}) makes it a little larger than the piece,
 * fading outwards. The cells are laid out in the face's own terms (a and b, 0 to 1 along its two sides from its first
 * corner, a little past them for the rim), so one layout serves the face wherever it is drawn: a layout depends only on
 * how the texture is mapped onto the face.
 */
public final class AuraShell {
    private AuraShell() {}

    /** A texture's pixels: ABGR (as NativeImage gives them), {@code x} and {@code y} inside the texture. */
    public interface Pixels {
        int abgr(int x, int y);
    }

    /** Pixels at least this opaque (of 255) carry the shell. */
    static final int OPAQUE = 26;
    /** A face is cut into at most this many cells each way (a huge texture keeps its shell in coarser squares). */
    static final int MAX_CUTS = 64;
    /** How deep inside a piece's outline is counted (texels): deeper is all the same. */
    static final int DEEPEST = 8;

    /** A texel's x and y (either may lie a little outside its texture, for a rim cell), packed into one number. */
    public static int texel(int x, int y) { return ((x + 1024) & 0xFFFF) | ((y + 1024) & 0xFFFF) << 16; }

    public static int texelX(int texel) { return (texel & 0xFFFF) - 1024; }

    public static int texelY(int texel) { return (texel >>> 16) - 1024; }

    /**
     * One face's shell: {@code count} cells, the first {@link #inside} on texels the face shows, the rest its rim.
     * <ul>
     *   <li>{@code ab}: each cell's corners in the face's terms, four numbers a cell (a0, b0, a1, b1);</li>
     *   <li>{@code texels}: the texel each cell lies on ({@link #texel}; a rim cell past the texture's edge carries the
     *   texel it would be), so the front and back of a flat item, whose textures are mirrored, name a texel alike;</li>
     *   <li>{@code out}: how far a rim cell lies from the nearest texel the face shows (texels; 0 on them);</li>
     *   <li>{@code in}: how deep a cell on the piece lies inside its outline (1 on the outline, up to
     *   {@link #DEEPEST}; 0 for a rim cell);</li>
     *   <li>{@code na}, {@code nb}: the face's cuts along its two sides (1 by 1 for a face whose texture runs aslant).</li>
     * </ul>
     */
    public static final class Layout {
        public static final Layout NONE = new Layout(0, 0, new float[0], new int[0], new float[0], new float[0], 0, 0);
        public final int count, inside;
        public final float[] ab;
        public final int[] texels;
        public final float[] out, in;
        public final int na, nb;

        Layout(int count, int inside, float[] ab, int[] texels, float[] out, float[] in, int na, int nb) {
            this.count = count;
            this.inside = inside;
            this.ab = ab;
            this.texels = texels;
            this.out = out;
            this.in = in;
            this.na = na;
            this.nb = nb;
        }

        /** A face of an item's edge (a strip one texel across): a flat item's sides, laid out by {@link #edge}. */
        public boolean strip() { return Math.min(na, nb) == 1 && Math.max(na, nb) > 1; }

        /** A face large both ways (a flat item's front or back). */
        public boolean broad() { return na >= 4 && nb >= 4; }
    }

    /** How far (texture pixels) a face's sides may run off the texture's rows and columns and still be cut along them. */
    static final float SLACK = 0.25F;

    /** Whether a face's texture runs square to its sides ({@code st} as for {@link #layout}). */
    static boolean square(float[] st) {
        float sa = st[2] - st[0], ta = st[3] - st[1];
        float sb = st[6] - st[0], tb = st[7] - st[1];
        return Math.abs(ta) <= SLACK && Math.abs(sb) <= SLACK || Math.abs(sa) <= SLACK && Math.abs(tb) <= SLACK;
    }

    /**
     * The shell's cells over an edge of a flat item: a face one texel across (a generated item's sides, a strip along a
     * run of its outline's texels, or a single texel's end), {@code st} as for {@link #layout}. One cell on each texel it
     * shows, and no rim: each lies on the item's outline ({@code in} 1), so it is lit as the outline beside it on the front
     * and back is (0.26.9, Taran 2026-11-30: "The effect only covers the front and back of the sword. Can you have it
     * cover the sides too?"). None for a face whose texture runs aslant, or one wider than a texel both ways.
     */
    public static Layout edge(float[] st, int w, int h, Pixels pixels) {
        if (!square(st)) return Layout.NONE;
        Layout l = layout(st, w, h, pixels, 0.0F);
        if (l.count == 0 || Math.min(l.na, l.nb) != 1) return Layout.NONE;
        Arrays.fill(l.in, 1.0F);
        return l;
    }

    /**
     * The shell's cells over a face whose four corners map to the texture pixels {@code st} (xy each, fractional, in
     * order round the face; the texture is {@code w} x {@code h}), with a rim reaching {@code rim} texels out from the
     * texels it shows. A face whose texture runs square to its sides (any face of a generated item, an armor model or a
     * Blockbench box) is cut along the texel lines; one mapped aslant is one cell, kept if its middle texel is opaque.
     */
    public static Layout layout(float[] st, int w, int h, Pixels pixels, float rim) {
        float sa = st[2] - st[0], ta = st[3] - st[1];
        float sb = st[6] - st[0], tb = st[7] - st[1];
        int na, nb;
        boolean square;
        if (Math.abs(ta) <= SLACK && Math.abs(sb) <= SLACK) {
            na = cuts(sa);
            nb = cuts(tb);
            square = true;
        } else if (Math.abs(sa) <= SLACK && Math.abs(tb) <= SLACK) {
            na = cuts(ta);
            nb = cuts(sb);
            square = true;
        } else {
            na = 1;
            nb = 1;
            square = false;
        }
        int r = square && rim > 0 ? (int) Math.ceil(rim) : 0;
        int gw = na + 2 * r, gh = nb + 2 * r;
        // the face's texels, with a margin of r cells all round for the rim
        boolean[] solid = new boolean[gw * gh];
        int[] tex = new int[gw * gh];
        float[] uv = new float[2];
        for (int i = -r; i < na + r; i++) {
            for (int j = -r; j < nb + r; j++) {
                float am = (i + 0.5F) / na, bm = (j + 0.5F) / nb;
                bilerp(st, am, bm, uv);
                int x = (int) Math.floor(uv[0]), y = (int) Math.floor(uv[1]);
                int g = (i + r) * gh + (j + r);
                tex[g] = texel(x, y);
                boolean onFace = i >= 0 && i < na && j >= 0 && j < nb;
                if (onFace && x >= 0 && y >= 0 && x < w && y < h) solid[g] = (pixels.abgr(x, y) >>> 24) >= OPAQUE;
                else if (onFace) solid[g] = (pixels.abgr(clamp(x, 0, w - 1), clamp(y, 0, h - 1)) >>> 24) >= OPAQUE;
            }
        }
        float[] depth = depths(solid, gw, gh);
        int max = gw * gh;
        float[] ab = new float[max * 4];
        int[] texels = new int[max];
        float[] out = new float[max], in = new float[max];
        int n = 0;
        // the texels the face shows first
        for (int i = 0; i < na; i++) {
            for (int j = 0; j < nb; j++) {
                int g = (i + r) * gh + (j + r);
                if (!solid[g]) continue;
                put(ab, n, i, j, na, nb);
                texels[n] = tex[g];
                in[n] = depth[g];
                n++;
            }
        }
        int inside = n;
        // then the rim, on the clear texels near them (past the face's own edge too)
        if (r > 0) {
            for (int i = -r; i < na + r; i++) {
                for (int j = -r; j < nb + r; j++) {
                    int g = (i + r) * gh + (j + r);
                    if (solid[g]) continue;
                    float d = nearest(solid, gw, gh, i + r, j + r, r);
                    if (d > rim) continue;
                    put(ab, n, i, j, na, nb);
                    texels[n] = tex[g];
                    out[n] = d;
                    n++;
                }
            }
        }
        if (n == 0) return Layout.NONE;
        return new Layout(n, inside, Arrays.copyOf(ab, n * 4), Arrays.copyOf(texels, n), Arrays.copyOf(out, n), Arrays.copyOf(in, n), na, nb);
    }

    private static void put(float[] ab, int n, int i, int j, int na, int nb) {
        ab[n * 4] = (float) i / na;
        ab[n * 4 + 1] = (float) j / nb;
        ab[n * 4 + 2] = (float) (i + 1) / na;
        ab[n * 4 + 3] = (float) (j + 1) / nb;
    }

    /** How far the clear cell (gi, gj) lies from the nearest solid one (cell steps, Euclidean), looking at most {@code r} away. */
    private static float nearest(boolean[] solid, int gw, int gh, int gi, int gj, int r) {
        float best = Float.MAX_VALUE;
        for (int di = -r; di <= r; di++) {
            int i = gi + di;
            if (i < 0 || i >= gw) continue;
            for (int dj = -r; dj <= r; dj++) {
                int j = gj + dj;
                if (j < 0 || j >= gh || !solid[i * gh + j]) continue;
                float d = (float) Math.sqrt(di * di + dj * dj);
                if (d < best) best = d;
            }
        }
        return best;
    }

    /**
     * Each solid cell's depth inside the outline: 1 beside a clear cell (or the grid's edge), then 2, and so on (steps
     * side to side), at most {@link #DEEPEST}; clear cells 0.
     */
    static float[] depths(boolean[] solid, int gw, int gh) {
        float[] d = new float[gw * gh];
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < gw; i++) {
            for (int j = 0; j < gh; j++) {
                int g = i * gh + j;
                if (!solid[g]) continue;
                boolean edge = i == 0 || j == 0 || i == gw - 1 || j == gh - 1 || !solid[g - gh] || !solid[g + gh] || !solid[g - 1] || !solid[g + 1];
                if (edge) {
                    d[g] = 1;
                    q.add(g);
                }
            }
        }
        while (!q.isEmpty()) {
            int g = q.poll();
            float next = d[g] + 1;
            if (next > DEEPEST) continue;
            int i = g / gh, j = g % gh;
            int[] around = {i > 0 ? g - gh : -1, i < gw - 1 ? g + gh : -1, j > 0 ? g - 1 : -1, j < gh - 1 ? g + 1 : -1};
            for (int o : around) {
                if (o < 0 || !solid[o] || d[o] != 0) continue;
                d[o] = next;
                q.add(o);
            }
        }
        for (int g = 0; g < d.length; g++) if (solid[g] && d[g] == 0) d[g] = DEEPEST;
        return d;
    }

    private static int cuts(float span) { return clamp(Math.round(Math.abs(span)), 1, MAX_CUTS); }

    /** The point at (a, b) across a four-cornered face whose corners' values are two each in {@code v}. */
    private static void bilerp(float[] v, float a, float b, float[] out) {
        for (int d = 0; d < 2; d++) {
            float c0 = v[d], c1 = v[2 + d], c2 = v[4 + d], c3 = v[6 + d];
            out[d] = (1 - a) * (1 - b) * c0 + a * (1 - b) * c1 + a * b * c2 + (1 - a) * b * c3;
        }
    }

    /**
     * The point at (a, b) across a four-cornered face with corners {@code c} (xyz each, from {@code o}): a and b may lie
     * a little outside 0 to 1, for the rim, which carries on in the face's plane.
     */
    public static void at(float[] c, int o, float a, float b, float[] out, int to) {
        for (int d = 0; d < 3; d++) {
            float c0 = c[o + d], c1 = c[o + 3 + d], c2 = c[o + 6 + d], c3 = c[o + 9 + d];
            out[to + d] = (1 - a) * (1 - b) * c0 + a * (1 - b) * c1 + a * b * c2 + (1 - a) * b * c3;
        }
    }

    static int clamp(int v, int lo, int hi) { return v < lo ? lo : Math.min(v, hi); }

    // ------------------------------------------------------------------------------------------------ standing off the piece

    /**
     * A face's corners (xyz each, 12 numbers, in order round it) moved to where its shell lies: {@code push} out along
     * {@code normal} (or, if that is null, the way the corners wind: towards whoever sees them go round anticlockwise),
     * and grown {@code grow} past each of its sides in its own plane, as a box grows when it is inflated (so the shells of
     * a box's six faces still meet at its edges). Into {@code out}.
     */
    public static void inflate(float[] c, float[] normal, float push, float grow, float[] out) {
        inflate(c, normal, push, grow, grow, out);
    }

    /** As {@link #inflate(float[], float[], float, float, float[])}, grown {@code growA} past its a sides and {@code growB} past its b sides. */
    public static void inflate(float[] c, float[] normal, float push, float growA, float growB, float[] out) {
        float ax = c[3] - c[0], ay = c[4] - c[1], az = c[5] - c[2];
        float bx = c[9] - c[0], by = c[10] - c[1], bz = c[11] - c[2];
        float nx, ny, nz;
        if (normal != null) {
            nx = normal[0];
            ny = normal[1];
            nz = normal[2];
        } else {
            nx = ay * bz - az * by;
            ny = az * bx - ax * bz;
            nz = ax * by - ay * bx;
        }
        float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nl > 1.0E-9F) {
            nx /= nl;
            ny /= nl;
            nz /= nl;
        }
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az), bl = (float) Math.sqrt(bx * bx + by * by + bz * bz);
        float ux = 0, uy = 0, uz = 0, vx = 0, vy = 0, vz = 0;
        if (al > 1.0E-9F && growA != 0) {
            ux = ax / al * growA;
            uy = ay / al * growA;
            uz = az / al * growA;
        }
        if (bl > 1.0E-9F && growB != 0) {
            vx = bx / bl * growB;
            vy = by / bl * growB;
            vz = bz / bl * growB;
        }
        // corner 0 is (a 0, b 0), 1 (1, 0), 2 (1, 1), 3 (0, 1)
        float[] sa = {-1, 1, 1, -1}, sb = {-1, -1, 1, 1};
        for (int q = 0; q < 4; q++) {
            int o = q * 3;
            out[o] = c[o] + nx * push + sa[q] * ux + sb[q] * vx;
            out[o + 1] = c[o + 1] + ny * push + sa[q] * uy + sb[q] * vy;
            out[o + 2] = c[o + 2] + nz * push + sa[q] * uz + sb[q] * vz;
        }
    }

    /** The unit normal of a face's corners by the way they wind (anticlockwise seen from the side it faces), into {@code out}. */
    public static void normal(float[] c, int o, float[] out) {
        float ax = c[o + 3] - c[o], ay = c[o + 4] - c[o + 1], az = c[o + 5] - c[o + 2];
        float bx = c[o + 9] - c[o], by = c[o + 10] - c[o + 1], bz = c[o + 11] - c[o + 2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0E-12F) {
            out[0] = 0;
            out[1] = 0;
            out[2] = 0;
            return;
        }
        out[0] = nx / l;
        out[1] = ny / l;
        out[2] = nz / l;
    }

    // ------------------------------------------------------------------------------------------------ the way a weapon runs

    /**
     * How a held weapon lies: for each cell, how far along it is (0 at the end the hand is nearer, 1 at the far end),
     * and across it (texels from the middle line, in the weapon's own plane); and its length and half-width in texels,
     * and where the hand holds it along it ({@code grip}, 0 to 1: a bow's is near its middle).
     */
    public record Frame(float[] along, float[] across, float length, float half, float grip) {}

    /**
     * The frame of cells whose middles are {@code mid} (xyz each, in the hand's space: the hand at the origin), a texel
     * being about {@code texel} long there; {@code piece[i]} tells the cells on the weapon's own texels from its rim (only
     * those set its line and its length). {@code plane}: the normal of the weapon's flat side, or null (a weapon built of
     * boxes: across is then measured in the plane of its two longest spreads). The line runs along the cells' longest
     * spread, from the end the hand is nearer (the pommel) to the far end (the tip).
     */
    public static Frame frame(float[] mid, int n, boolean[] piece, float texel, float[] plane) {
        float[] along = new float[n], across = new float[n];
        int m = 0;
        float mx = 0, my = 0, mz = 0;
        for (int i = 0; i < n; i++) {
            if (!piece[i]) continue;
            mx += mid[i * 3];
            my += mid[i * 3 + 1];
            mz += mid[i * 3 + 2];
            m++;
        }
        if (m == 0 || texel <= 0) return new Frame(along, across, 0, 0, 0);
        mx /= m;
        my /= m;
        mz /= m;
        double xx = 0, xy = 0, xz = 0, yy = 0, yz = 0, zz = 0;
        for (int i = 0; i < n; i++) {
            if (!piece[i]) continue;
            double dx = mid[i * 3] - mx, dy = mid[i * 3 + 1] - my, dz = mid[i * 3 + 2] - mz;
            xx += dx * dx;
            xy += dx * dy;
            xz += dx * dz;
            yy += dy * dy;
            yz += dy * dz;
            zz += dz * dz;
        }
        double[] ax = principal(xx, xy, xz, yy, yz, zz, null);
        // across: square to the line in the weapon's flat plane (or in the plane of its two longest spreads)
        double cx, cy, cz;
        if (plane != null && plane[0] * plane[0] + plane[1] * plane[1] + plane[2] * plane[2] > 1.0E-12) {
            cx = plane[1] * ax[2] - plane[2] * ax[1];
            cy = plane[2] * ax[0] - plane[0] * ax[2];
            cz = plane[0] * ax[1] - plane[1] * ax[0];
        } else {
            double[] second = principal(xx, xy, xz, yy, yz, zz, ax);
            cx = second[0];
            cy = second[1];
            cz = second[2];
        }
        double cl = Math.sqrt(cx * cx + cy * cy + cz * cz);
        if (cl < 1.0E-12) {
            cx = 0;
            cy = 0;
            cz = 0;
        } else {
            cx /= cl;
            cy /= cl;
            cz /= cl;
        }
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE, wide = 0;
        float[] t = new float[n];
        for (int i = 0; i < n; i++) {
            double dx = mid[i * 3] - mx, dy = mid[i * 3 + 1] - my, dz = mid[i * 3 + 2] - mz;
            t[i] = (float) (dx * ax[0] + dy * ax[1] + dz * ax[2]);
            across[i] = (float) ((dx * cx + dy * cy + dz * cz) / texel);
            if (piece[i]) {
                lo = Math.min(lo, t[i]);
                hi = Math.max(hi, t[i]);
                wide = Math.max(wide, Math.abs(across[i]));
            }
        }
        // the hand's end first
        float hand = (float) (-mx * ax[0] - my * ax[1] - mz * ax[2]);
        if (hand > (lo + hi) * 0.5F) {
            for (int i = 0; i < n; i++) {
                t[i] = -t[i];
                across[i] = -across[i];
            }
            float l = lo;
            lo = -hi;
            hi = -l;
            hand = -hand;
        }
        float span = hi - lo;
        if (span < texel) return new Frame(along, across, 0, wide, 0);
        for (int i = 0; i < n; i++) along[i] = (t[i] - lo) / span;
        float grip = Math.max(0.0F, Math.min(1.0F, (hand - lo) / span));
        return new Frame(along, across, span / texel, wide, grip);
    }

    /** The axis of the widest spread (square to {@code not}, if given), by repeated multiplication. */
    private static double[] principal(double xx, double xy, double xz, double yy, double yz, double zz, double[] not) {
        double ax, ay, az;
        if (xx >= yy && xx >= zz) {
            ax = 1;
            ay = 0;
            az = 0;
        } else if (yy >= zz) {
            ax = 0;
            ay = 1;
            az = 0;
        } else {
            ax = 0;
            ay = 0;
            az = 1;
        }
        ax += 0.1;
        ay += 0.13;
        az += 0.07;
        for (int k = 0; k < 48; k++) {
            if (not != null) {
                double d = ax * not[0] + ay * not[1] + az * not[2];
                ax -= d * not[0];
                ay -= d * not[1];
                az -= d * not[2];
            }
            double nx = xx * ax + xy * ay + xz * az, ny = xy * ax + yy * ay + yz * az, nz = xz * ax + yz * ay + zz * az;
            double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (len < 1.0E-20) break;
            ax = nx / len;
            ay = ny / len;
            az = nz / len;
        }
        if (not != null) {
            double d = ax * not[0] + ay * not[1] + az * not[2];
            ax -= d * not[0];
            ay -= d * not[1];
            az -= d * not[2];
            double len = Math.sqrt(ax * ax + ay * ay + az * az);
            if (len > 1.0E-20) {
                ax /= len;
                ay /= len;
                az /= len;
            }
        }
        return new double[]{ax, ay, az};
    }

    /** The middle of the first {@code n} sizes that aren't nothing (0 if all are). */
    public static float median(float[] v, int n) {
        float[] sorted = Arrays.copyOf(v, n);
        Arrays.sort(sorted);
        int first = 0;
        while (first < n && sorted[first] <= 1.0E-6F) first++;
        return first == n ? 0.0F : sorted[(first + n) / 2];
    }
}
