package com.explorationremix.world.terrain;

import static com.explorationremix.world.terrain.GardensGroves.BCAP;
import static com.explorationremix.world.terrain.GardensPlan.SEAL;
import static com.explorationremix.world.terrain.GardensPlan.SY;
import static com.explorationremix.world.terrain.GardensVents.*;

/**
 * What the giant mushrooms of the Deep Gardens are made of, the glow caps of the vents ({@link GardensDress#glowCaps}) and
 * the Blacklight Caps of the groves ({@link GardensGroves}) alike (0.48.3; Taran, 2026-12-28: "I think the giant glow caps
 * could get an overhaul to look more like the giant blacklight caps, as long as the blacklight caps are still distinct"): a
 * pale stem with a wider foot, and a cap that is a shell one block thick, its rim turned down, so that from under it one
 * looks up into its gills. The two differ in their shape and their light: a glow cap is a tall bell on a straight stem and
 * shines in its neon, a Blacklight Cap is a wide, flat, dark parasol on a thin bent one.
 */
final class GardensGiants {
    private final GardensDress d;
    private final int nx, nz;
    private final byte[] mat, vpart;
    /** Where nothing may stand: the vents' walls, their porches, the gates' rooms. */
    private final long[] keep;

    GardensGiants(GardensDress d, long[] keep) {
        this.d = d;
        this.keep = keep;
        nx = d.nx;
        nz = d.nz;
        mat = d.mat;
        vpart = d.vpart;
    }

    private int at(int i, int j, int y) { return (i * nz + j) * SY + y; }

    boolean inside(int i, int j) { return i >= 0 && j >= 0 && i < nx && j < nz; }

    /** Open air that is free to grow into. */
    boolean clear(int i, int j, int y) {
        if (y < 0 || y >= SY - SEAL || !inside(i, j)) return false;
        int b = at(i, j, y);
        return mat[b] == AIR && vpart[b] == 0 && !GardensBits.get(keep, b);
    }

    /** Whether a giant can stand at row y of column (i, j): on the ground, not on another's cap or stem. */
    boolean stands(int i, int j, int y) {
        if (y <= SEAL || !clear(i, j, y)) return false;
        byte under = mat[at(i, j, y) - 1];
        return GardensField.holds(under) && under != CAP && under != BCAP && under != STEM;
    }

    /** The row nearest to y, at most {@code far} rows off, where a giant can stand in column (i, j), or -1. */
    int ground(int i, int j, int y, int far) {
        for (int e = 0; e <= 2 * far; e++) {
            int yy = y + ((e & 1) == 0 ? -(e / 2) : (e + 1) / 2);
            if (stands(i, j, yy)) return yy;
        }
        return -1;
    }

    /**
     * A stem from row y up, {@code tall} rows, that bends a block over (di, dj) at row {@code bend} (none if that lies over its
     * top) and has a wider foot for {@code foot} rows. Returns whether there was room; if not nothing is changed.
     */
    boolean stem(int i, int j, int y, int tall, int bend, int di, int dj, int foot) {
        for (int s = 0; s < tall + 2; s++) {
            if (s == bend && !clear(i + di, j + dj, y + s - 1)) return false;
            if (!(s < bend ? clear(i, j, y + s) : clear(i + di, j + dj, y + s))) return false;
        }
        for (int s = 0; s < tall; s++) {
            if (s == bend) stem(at(i + di, j + dj, y + s - 1));
            stem(s < bend ? at(i, j, y + s) : at(i + di, j + dj, y + s));
            if (s >= foot) continue;
            for (int[] e : FOUR)
                if (clear(i + e[0], j + e[1], y + s) && (s > 0 || GardensField.holds(mat[at(i + e[0], j + e[1], y) - 1]))) stem(at(i + e[0], j + e[1], y + s));
        }
        return true;
    }

    private void stem(int b) {
        d.lay(b, STEM);
        if (d.stems == null) d.stems = new long[d.solid.length];
        GardensBits.set(d.stems, b);
    }

    /**
     * A cap whose rim starts at row {@code y}: a shell {@code r} blocks wide each way that rises {@code rise} rows to its
     * middle, along a curve of the power {@code curve} (2 a flat bow, more a bell: level above and steep at its sides), its
     * rim turned down {@code hem} rows. {@code wob}: how far its outline strays from round. The way the gills run goes over
     * the colour ({@link #gills}, from bit {@link #GILLS_AT} up for a glow cap, whose colour is its neon).
     */
    void cap(int ci, int cj, int y, double r, double rise, double curve, int hem, double wob, long h, byte code, int colour) {
        shell(ci, cj, y, r, rise, curve, hem, wob, h, code, colour, true);
    }

    /** The share of such a cap that rock, a vent or a kept way leaves no room for (other giants, which grow into each other, don't count). */
    double crowded(int ci, int cj, int y, double r, double rise, double curve, int hem, double wob, long h) {
        return shell(ci, cj, y, r, rise, curve, hem, wob, h, AIR, 0, false);
    }

    private double shell(int ci, int cj, int y, double r, double rise, double curve, int hem, double wob, long h, byte code, int colour, boolean lay) {
        double ph = 6.283 * Hashing.unit(h, 6);
        int ri = (int) (r * (1 + wob)) + 1, all = 0, shut = 0;
        for (int a = -ri; a <= ri; a++)
            for (int c = -ri; c <= ri; c++) {
                if (!inside(ci + a, cj + c)) continue;
                double dd = Math.sqrt(a * a + c * c), rr = r * (1 + wob * Math.sin(3 * Math.atan2(c, a) + ph));
                if (dd > rr) continue;
                double e = dd / rr, out = Math.min(1, (dd + 1) / rr);
                int top = y + (int) Math.rint(rise * (1 - Math.pow(e, curve))), bot = Math.min(top, y + (int) Math.rint(rise * (1 - Math.pow(out, curve))));
                if (hem > 0 && dd > rr - 1.15) bot = y - hem;
                for (int yy = bot; yy <= top; yy++) {
                    boolean room = clear(ci + a, cj + c, yy);
                    all++;
                    if (!lay) {
                        if (!room && !giant(ci + a, cj + c, yy)) shut++;
                        continue;
                    }
                    if (!room) continue;
                    int o = at(ci + a, cj + c, yy);
                    d.lay(o, code);
                    d.colour[o] = (byte) (code == CAP ? colour | gills(a, c) << GILLS_AT : gills(a, c));
                }
            }
        return shut / (double) Math.max(1, all);
    }

    private boolean giant(int i, int j, int y) {
        if (y < 0 || y >= SY) return false;
        byte m = mat[at(i, j, y)];
        return m == CAP || m == BCAP || m == STEM;
    }

    /** How much of its cap a giant may do without: under a cone of dripstone or beside a wall it grows lower, then smaller, until it has room. */
    static final double CROWDED = 0.03;

    /** Where a glow cap's gills start in its colour, over the two bits of its neon. */
    static final int GILLS_AT = 3;

    /**
     * Which way the gills under a cap run at a column (dx, dz) from its middle: always outward, in the nearest of eight
     * directions. In a quarter turn dz over dx is 0, 1/2, 1 and 2, which run on from block to block; 4 to 7 are those
     * turned a quarter clockwise seen from above (the blocks' property {@code gills}).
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

    static final int[][] FOUR = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
}
