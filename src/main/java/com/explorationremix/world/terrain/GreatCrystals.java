package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Net.Chamber;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The great crystals of one Kunzite Hall (0.47.0): where each stands, which way it leans and how big it is, worked out from
 * the hall's own hash the first time a chunk asks and the same for every chunk the hall touches. Spodumene, which kunzite is
 * the pink kind of, grows some of the longest crystals there are: flat prisms like felled trees, the longest measured at the
 * Etta mine in South Dakota 42 feet from end to end. So a hall has a few heroes as long as half the hall that cross over its
 * pool, some going from wall to wall; a fan of lesser ones round each hero's foot and from some more nests; a few that broke
 * off lying about the shore; and a crust of small clusters thick at the nests and thinning away from them ({@link #druse}).
 *
 * <p>No crystal stands in the way: each keeps off the hall's walks and doors with room for a head under it.
 */
public final class GreatCrystals {
    /** What a crystal is made of. */
    public static final int KUNZITE = 1, HIDDENITE = 2, SPODUMENE = 3;

    /**
     * One crystal: a flattened prism with cut corners along the unit vector (dx, dy, dz) from its foot, {@code ru} to
     * each side one way across and {@code rv} the other, ending in a slanted cut like a chisel's; its foot reaches
     * {@link #ROOT} blocks back into the rock. A pink or green one is white for its first {@code white} blocks.
     */
    public record Prism(int kind, double x, double y, double z, double dx, double dy, double dz, double len, double ru, double rv,
                        double ux, double uy, double uz, double vx, double vy, double vz, double white, boolean spans,
                        int x0, int y0, int z0, int x1, int y1, int z1) {
        /** How far along the crystal the middle of a block lies when it is in it, else NaN. */
        double along(int bx, int by, int bz) {
            if (bx < x0 || bx > x1 || by < y0 || by > y1 || bz < z0 || bz > z1) return Double.NaN;
            double px = bx + 0.5 - x, py = by + 0.5 - y, pz = bz + 0.5 - z;
            double t = px * dx + py * dy + pz * dz;
            if (t < -ROOT || t > len) return Double.NaN;
            double u = (px * ux + py * uy + pz * uz) / ru, v = (px * vx + py * vy + pz * vz) / rv;
            double au = Math.abs(u), av = Math.abs(v);
            if (au > 1 || av > 1 || au + av > 1.52) return Double.NaN;
            if (!spans) {
                // the chisel: a long slope off one flat side, a short one off the other
                double end = len - t;
                if (v > 2 * end / (2.1 * rv) - 1 || -v > 2 * end / (0.7 * rv) - 1) return Double.NaN;
            }
            return t;
        }
    }

    /** How far a crystal's foot is sunk in the rock. */
    static final double ROOT = 3.5;
    /** The head room kept over a walk, over the walk's own. */
    static final double HEAD = 1.0;

    /** A nest: where crystals start from, the way into the open there, and how far its crust of small ones reaches. */
    record Nest(double x, double y, double z, double nx, double ny, double nz, double reach, int kind) {}

    public final List<Prism> prisms;
    final List<Nest> nests;
    private final Terrain t;
    private final Chamber c;
    private final Perlin crustN;

    /** The crystals of a hall, worked out once. */
    public static GreatCrystals of(Terrain t, Chamber c) {
        GreatCrystals g = c.crystals;
        if (g != null) return g;
        synchronized (c) {
            if (c.crystals == null) c.crystals = new GreatCrystals(t, c);
            return c.crystals;
        }
    }

    private GreatCrystals(Terrain t, Chamber c) {
        this.t = t;
        this.c = c;
        prisms = new ArrayList<>();
        nests = new ArrayList<>();
        crustN = new Perlin(Hashing.mix(c.hash, 0x63727973L, 0, 0));
        plan();
        prisms.sort(Comparator.comparingDouble(p -> -p.len * p.ru * p.rv));
    }

    private GreatCrystals(GreatCrystals all, List<Prism> prisms, List<Nest> nests) {
        t = all.t;
        c = all.c;
        crustN = all.crustN;
        this.prisms = prisms;
        this.nests = nests;
    }

    /** Only the crystals and nests that reach into columns x0 to x1 by z0 to z1, for a chunk's own look. */
    GreatCrystals within(int x0, int z0, int x1, int z1) {
        List<Prism> p = new ArrayList<>();
        for (Prism q : prisms) if (q.x1 >= x0 && q.x0 <= x1 && q.z1 >= z0 && q.z0 <= z1) p.add(q);
        List<Nest> n = new ArrayList<>();
        for (Nest q : nests) {
            double r = q.reach * 1.25 + 1;
            if (q.x + r >= x0 && q.x - r <= x1 && q.z + r >= z0 && q.z - r <= z1) n.add(q);
        }
        return new GreatCrystals(this, p, n);
    }

    // ------------------------------------------------------------------------------------------------ the plan
    private double r(long salt, double a, double b) { return Hashing.range(Hashing.mix(c.hash, salt, 77, 0), a, b); }

    /** Blocks into the rock from the hall's surface; negative in the open. */
    private double depth(double x, double y, double z) { return t.gemDepth(c, (int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)); }

    private void plan() {
        double mid = c.lakeY + c.h * 0.36;
        int heroes = 0;
        // the heroes: from low on one side to high on another, over the water; most tries fail on the walks
        for (int i = 0; i < 260 && heroes < 6; i++) {
            long s = 1000 + i * 16L;
            double a = r(s, 0, Math.PI * 2), low = r(s + 1, -0.55, 0.25);
            double[] foot = wall(c.x + 0.25 * c.rx * Math.cos(a + 2), mid, c.z + 0.25 * c.rz * Math.sin(a + 2), Math.cos(a), low, Math.sin(a));
            if (foot == null) continue;
            // toward the far side, a little off the middle, and up
            double b = a + Math.PI + r(s + 2, -0.7, 0.7), pitch = Math.toRadians(r(s + 3, 17, 46));
            double[] d = {Math.cos(b) * Math.cos(pitch), Math.sin(pitch), Math.sin(b) * Math.cos(pitch)};
            double far = reach(foot, d, 70);
            if (far < 24) continue;
            double len = r(s + 4, 28, 46), ru = r(s + 5, 2.3, 3.2);
            boolean spans = far < len + 2;
            if (spans) len = far + 2.5;
            else if (far - len < 5) len = far - 5;
            int kind = heroes == 2 ? HIDDENITE : heroes == 4 ? SPODUMENE : KUNZITE;
            if (!add(kind, foot, d, len, ru, ru * r(s + 6, 0.6, 0.8), r(s + 7, -0.5, 0.5), r(s + 8, 0.1, 0.24) * len, spans, 0.75)) continue;
            heroes++;
            nests.add(nest(foot, r(s + 9, 8, 12), kind));
        }
        // one stands in the pool, its crystals rising out of the water, which they light from under
        for (int i = 0; i < 12; i++) {
            long s = 8000 + i * 16L;
            double a = r(s, 0, Math.PI * 2), q = r(s + 1, 0, 0.16);
            double[] foot = wall(c.x + Math.cos(a) * c.rx * q, c.lakeY + 1, c.z + Math.sin(a) * c.rz * q, 0, -1, 0);
            if (foot == null) continue;
            nests.add(new Nest(foot[0], foot[1], foot[2], 0, 1, 0, 9, KUNZITE));
            heroes++;
            break;
        }
        // more nests, on the walls, the shore and the ceiling
        for (int i = 0; i < 60 && nests.size() < heroes + 5; i++) {
            long s = 9000 + i * 16L;
            double a = r(s, 0, Math.PI * 2), el = r(s + 1, -0.9, 1.1);
            double[] foot = wall(c.x + 0.3 * c.rx * Math.cos(a), mid, c.z + 0.3 * c.rz * Math.sin(a), Math.cos(a), el, Math.sin(a));
            if (foot == null || foot[1] < c.lakeY) continue;
            boolean near = false;
            for (Nest n : nests) if (Math.hypot(Math.hypot(n.x - foot[0], n.z - foot[2]), n.y - foot[1]) < 14) near = true;
            if (!near) nests.add(nest(foot, r(s + 2, 6, 10), r(s + 3, 0, 1) < 0.72 ? KUNZITE : r(s + 3, 0, 1) < 0.88 ? HIDDENITE : SPODUMENE));
        }
        // each nest's fan: lesser crystals leaning apart round the way into the open
        int k = 0;
        for (Nest n : List.copyOf(nests)) {
            int fan = k < heroes ? 3 : 4, small = 7;
            int kind = n.kind;
            for (int j = 0, made = 0; j < 40 && made < fan + small; j++) {
                long s = 30_000 + k * 1000L + j * 16L;
                boolean big = made < fan;
                double spread = big ? r(s, 0.15, 0.85) : r(s, 0.3, 1.15), turn = r(s + 1, 0, Math.PI * 2);
                double[] d = lean(n, spread, turn);
                double off = big ? r(s + 2, 0, 2.5) : r(s + 2, 1.5, n.reach * 0.7), oa = r(s + 3, 0, Math.PI * 2);
                double[] foot = beside(n, off, oa);
                if (foot == null) continue;
                double len = big ? r(s + 4, 11, 21) * (1.15 - 0.45 * spread) : r(s + 4, 3.5, 8.5);
                double ru = big ? r(s + 5, 1.2, 1.9) : r(s + 5, 0.62, 1.0);
                len = Math.min(len, reach(foot, d, len + 5) - 3);
                if (len < 3) continue;
                int own = r(s + 7, 0, 1) < 0.85 ? kind : KUNZITE;
                if (add(own, foot, d, len, ru, ru * r(s + 6, 0.65, 0.95), r(s + 8, -1.5, 1.5), big ? r(s + 9, 0.05, 0.2) * len : 0, false, big ? 0.6 : 0.9)) made++;
            }
            k++;
        }
        // and some that fell from the roof long ago lie where they came down, on the shore
        for (int i = 0, made = 0; i < 90 && made < 14; i++) {
            long s = 600_000 + i * 16L;
            double a = r(s, 0, Math.PI * 2), q = r(s + 1, 0.4, 0.92), yaw = r(s + 2, 0, Math.PI * 2), pitch = r(s + 3, -0.05, 0.22);
            double u = Math.cos(a) * q * c.rx, v = Math.sin(a) * q * c.rz;
            double[] foot = wall(c.x + u * c.cos - v * c.sin, c.lakeY + 7, c.z + u * c.sin + v * c.cos, 0, -1, 0);
            if (foot == null || foot[1] < c.lakeY) continue;
            double[] d = {Math.cos(yaw) * Math.cos(pitch), Math.sin(pitch), Math.sin(yaw) * Math.cos(pitch)};
            double ru = r(s + 4, 0.7, 1.5), len = r(s + 5, 3, 9);
            foot[1] += 0.5 * ru;
            if (reach(foot, d, len + 1) < len) continue;
            if (add(r(s + 6, 0, 1) < 0.8 ? KUNZITE : HIDDENITE, foot, d, len, ru, ru * r(s + 7, 0.7, 0.95), r(s + 8, -0.4, 0.4), 0, false, 1.2)) made++;
        }
    }

    private Nest nest(double[] p, double reach, int kind) {
        // the way into the open: down the slope of the depth into the rock
        double e = 2.5;
        double nx = depth(p[0] - e, p[1], p[2]) - depth(p[0] + e, p[1], p[2]);
        double ny = depth(p[0], p[1] - e, p[2]) - depth(p[0], p[1] + e, p[2]);
        double nz = depth(p[0], p[1], p[2] - e) - depth(p[0], p[1], p[2] + e);
        // the walls' own slope is blunt near the floor and the ceiling: lean it a little toward the middle of the hall
        double mx = c.x - p[0], my = c.lakeY + c.h * 0.4 - p[1], mz = c.z - p[2], ml = Math.sqrt(mx * mx + my * my + mz * mz);
        double nl = Math.max(1e-6, Math.sqrt(nx * nx + ny * ny + nz * nz));
        nx = nx / nl + 0.6 * mx / ml; ny = ny / nl + 0.6 * my / ml; nz = nz / nl + 0.6 * mz / ml;
        nl = Math.max(1e-6, Math.sqrt(nx * nx + ny * ny + nz * nz));
        return new Nest(p[0], p[1], p[2], nx / nl, ny / nl, nz / nl, reach, kind);
    }

    /** Whether the small crystals at a block are green: the nearest nest's great ones are. */
    boolean greenAt(int x, int y, int z) {
        Nest best = null;
        double bd = 1e9;
        for (Nest n : nests) {
            double d = (x - n.x) * (x - n.x) + (y - n.y) * (y - n.y) + (z - n.z) * (z - n.z);
            if (d < bd) { bd = d; best = n; }
        }
        return best != null && best.kind == HIDDENITE;
    }

    /** A direction {@code spread} radians off a nest's own, turned round it. */
    private static double[] lean(Nest n, double spread, double turn) {
        double[] a = across(n.nx, n.ny, n.nz);
        double bx = n.ny * a[2] - n.nz * a[1], by = n.nz * a[0] - n.nx * a[2], bz = n.nx * a[1] - n.ny * a[0];
        double s = Math.sin(spread), co = Math.cos(spread), p = Math.cos(turn), q = Math.sin(turn);
        return new double[]{n.nx * co + (a[0] * p + bx * q) * s, n.ny * co + (a[1] * p + by * q) * s, n.nz * co + (a[2] * p + bz * q) * s};
    }

    /** A unit vector across (x, y, z), level where it can be. */
    private static double[] across(double x, double y, double z) {
        double l = Math.hypot(x, z);
        return l < 0.05 ? new double[]{1, 0, 0} : new double[]{z / l, 0, -x / l};
    }

    /** The rock's surface {@code off} blocks beside a nest, or null. */
    private double[] beside(Nest n, double off, double turn) {
        double[] a = across(n.nx, n.ny, n.nz);
        double bx = n.ny * a[2] - n.nz * a[1], by = n.nz * a[0] - n.nx * a[2], bz = n.nx * a[1] - n.ny * a[0];
        double p = Math.cos(turn) * off, q = Math.sin(turn) * off;
        double x = n.x + a[0] * p + bx * q + n.nx * 4, y = n.y + a[1] * p + by * q + n.ny * 4, z = n.z + a[2] * p + bz * q + n.nz * 4;
        if (depth(x, y, z) > 0) return null;
        for (double s = 0; s < 12; s += 0.5) {
            double px = x - n.nx * s, py = y - n.ny * s, pz = z - n.nz * s;
            if (depth(px, py, pz) > 0) return new double[]{px, py, pz};
        }
        return null;
    }

    /** Where a line from the open (x, y, z) first meets rock, or null. */
    private double[] wall(double x, double y, double z, double dx, double dy, double dz) {
        double l = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (depth(x, y, z) > 0) return null;
        for (double s = 1; s < 80; s += 0.75) {
            double px = x + dx / l * s, py = y + dy / l * s, pz = z + dz / l * s;
            if (depth(px, py, pz) > 0) return new double[]{px, py, pz};
        }
        return null;
    }

    /** How far a crystal from {@code p} along {@code d} grows before it meets rock, to {@code max}. */
    private double reach(double[] p, double[] d, double max) {
        for (double s = 4; s < max; s += 0.75) if (depth(p[0] + d[0] * s, p[1] + d[1] * s, p[2] + d[2] * s) > 0) return s;
        return max;
    }

    /** Adds a crystal unless it would stand on or low over a walk, or run along inside another. */
    private boolean add(int kind, double[] p, double[] d, double len, double ru, double rv, double roll, double white, boolean spans, double gap) {
        double[] a = across(d[0], d[1], d[2]);
        double bx = d[1] * a[2] - d[2] * a[1], by = d[2] * a[0] - d[0] * a[2], bz = d[0] * a[1] - d[1] * a[0];
        double co = Math.cos(roll), si = Math.sin(roll);
        double ux = a[0] * co + bx * si, uy = a[1] * co + by * si, uz = a[2] * co + bz * si;
        double vx = bx * co - a[0] * si, vy = by * co - a[1] * si, vz = bz * co - a[2] * si;
        // the chisel's long slope faces up
        if (vy < 0) { vx = -vx; vy = -vy; vz = -vz; ux = -ux; uy = -uy; uz = -uz; }
        double ey = Math.abs(uy) * ru + Math.abs(vy) * rv, ex = Math.max(ru, rv);
        // from the end of its root, which a tunnel may pass behind the wall
        for (double s = -ROOT; s <= len; s += 1) {
            double x = p[0] + d[0] * s, y = p[1] + d[1] * s, z = p[2] + d[2] * s;
            if (blocked(x, z, y - ey, y + ey, ex)) return false;
            if (s < 0) continue;
            for (Prism o : prisms) {
                // how near the other's axis comes: they may cross and share a foot, but not lie one in the other
                double qx = x - o.x, qy = y - o.y, qz = z - o.z, along = qx * o.dx + qy * o.dy + qz * o.dz;
                if (along < 5 && s < 5 || along < 0 || along > o.len) continue;
                double off = Math.sqrt(Math.max(0, qx * qx + qy * qy + qz * qz - along * along));
                double turn = Math.abs(d[0] * o.dx + d[1] * o.dy + d[2] * o.dz);
                if (off < (ru + o.ru) * gap && turn > 0.8) return false;
            }
        }
        double rx = Math.abs(ux) * ru + Math.abs(vx) * rv + 1, ry = ey + 1, rz = Math.abs(uz) * ru + Math.abs(vz) * rv + 1;
        double ax = p[0] - d[0] * ROOT, ay = p[1] - d[1] * ROOT, az = p[2] - d[2] * ROOT, ox = p[0] + d[0] * len, oy = p[1] + d[1] * len, oz = p[2] + d[2] * len;
        prisms.add(new Prism(kind, p[0], p[1], p[2], d[0], d[1], d[2], len, ru, rv, ux, uy, uz, vx, vy, vz, white, spans,
                (int) Math.floor(Math.min(ax, ox) - rx), (int) Math.floor(Math.min(ay, oy) - ry), (int) Math.floor(Math.min(az, oz) - rz),
                (int) Math.ceil(Math.max(ax, ox) + rx), (int) Math.ceil(Math.max(ay, oy) + ry), (int) Math.ceil(Math.max(az, oz) + rz)));
        return true;
    }

    /** Whether something at heights y0 to y1 over column (x, z), reaching {@code r} to each side, is on a walk or a tunnel or low over it. */
    private boolean blocked(double x, double z, double y0, double y1, double r) {
        Network.LCol lc = t.network.layer(t.network.column((int) Math.floor(x), (int) Math.floor(z)), Terrain.BLUE);
        for (int k = 0; k < lc.nw; k++)
            if (lc.wd[k] < lc.ww[k] + r + 0.8 && y1 > lc.wf[k] - 0.5 && y0 < lc.wf[k] + lc.wh[k] + HEAD) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the blocks
    /** The crystal a block is part of (KUNZITE, HIDDENITE or SPODUMENE), 0 for none. */
    public int at(int x, int y, int z) {
        for (Prism p : prisms) {
            double s = p.along(x, y, z);
            if (Double.isNaN(s)) continue;
            return s < p.white + 2.2 * crustN.noise3(x * 0.4, y * 0.4, z * 0.4) ? SPODUMENE : p.kind;
        }
        return 0;
    }

    /**
     * How thick the crust of small crystals is at a block, 0 to 1: full at a nest, thinning to nothing at its reach, in
     * patches.
     */
    public double druse(int x, int y, int z) {
        double best = 0;
        for (Nest n : nests) {
            double d = Math.sqrt((x + 0.5 - n.x) * (x + 0.5 - n.x) + (y + 0.5 - n.y) * (y + 0.5 - n.y) + (z + 0.5 - n.z) * (z + 0.5 - n.z)) / (n.reach * 1.25);
            if (d < 1) best = Math.max(best, 1 - d * d);
        }
        if (best <= 0) return 0;
        return Math.max(0, Math.min(1, best + 0.55 * crustN.noise3(x * 0.16 + 9, y * 0.16, z * 0.16)));
    }
}
