package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Where a ruin site's towns stand (0.39.1). Taran, 16 Dec 2026: "Can you make ruin sites wider and have zombies,
 * skeletons, strays, drowned, and husks spawn only there at night? ... Lay them out so that it's more like connected towns
 * rather than one big city." A site is a main town and two or three hamlets (the layout card's first option), each set
 * out {@link #APART_MIN} to {@link #APART_MAX} blocks from a town already placed and joined to it by an old road, so
 * the towns stand apart as places of their own and the roads run between them as a tree, now and then with one more
 * road closing a loop.
 *
 * <p>One site to a cell of the world's grid, {@code spacing} chunks a side (64 by default: sites about 1,000 blocks
 * apart, the spacing card's first option), every town kept {@link #INSET} chunks inside its cell, so two sites' towns
 * stand at least 256 blocks apart and a town belongs to the cell it stands in. Each town is a structure start of its
 * own, in its own chunk, and plans its ruins and its halves of its roads there ({@link SurfaceRuins}); the layout comes
 * from the world's seed and the cell alone, so the structure placement can ask, cheaply and for any chunk, whether a
 * town starts there. No Minecraft here.
 */
public final class RuinTowns {
    private RuinTowns() {}

    /** Every town stands this many chunks inside its cell's edges. */
    public static final int INSET = 8;
    /** Towns to a site: the main town and two or three hamlets. */
    public static final int TOWNS_MIN = 3, TOWNS_MAX = 4;
    /** A town is set out this far (blocks, between the middles of their chunks) from the town it hangs from. */
    public static final int APART_MIN = 150, APART_MAX = 220;
    /** No two towns of a site nearer than this. */
    public static final int NEAR = 140;
    /** A road never runs nearer than this to the middle of a town it does not join. */
    public static final int ROAD_CLEAR = 80;
    /** The chance of one more road, between two hamlets not yet joined, closing a loop. */
    public static final double LOOP_CHANCE = 0.35;

    /** One town: its index in its site (0 the main town) and the chunk it starts in. */
    public record Town(int index, int chunkX, int chunkZ, boolean main) {
        /** The middle of its chunk, where its planning starts. */
        public int x() { return chunkX * 16 + 8; }

        public int z() { return chunkZ * 16 + 8; }
    }

    /** A road between towns {@code a} and {@code b} (indexes, a below b), and its seed, the same from both ends. */
    public record Road(int a, int b, long seed) {
        public int other(int town) { return town == a ? b : a; }
    }

    /** A site: its cell, its towns (the main town first) and its roads. */
    public record Site(int cellX, int cellZ, List<Town> towns, List<Road> roads) {
        /** The town starting in a chunk, or null. */
        public Town town(int chunkX, int chunkZ) {
            for (Town t : towns) if (t.chunkX == chunkX && t.chunkZ == chunkZ) return t;
            return null;
        }

        /** The roads leaving a town. */
        public List<Road> roads(int index) {
            List<Road> out = new ArrayList<>(3);
            for (Road r : roads) if (r.a == index || r.b == index) out.add(r);
            return out;
        }

        /** Where a road's two halves meet: halfway between its towns' middles. */
        public int[] middle(Road r) {
            Town a = towns.get(r.a), b = towns.get(r.b);
            return new int[]{Math.floorDiv(a.x() + b.x(), 2), Math.floorDiv(a.z() + b.z(), 2)};
        }

        public Town main() { return towns.get(0); }
    }

    /** Chunks no town may start in (a village's surroundings, as the placement can tell them). */
    @FunctionalInterface
    public interface Avoid {
        boolean forbidden(int chunkX, int chunkZ);

        Avoid NONE = (x, z) -> false;
    }

    /**
     * Lays a cell's site out from the world's seed: the main town anywhere inside the cell's inset, the rest round it,
     * none in a chunk {@code avoid} forbids. No towns at all where the main town finds no chunk it may start in.
     */
    public static Site layout(long seed, int salt, int spacing, int cellX, int cellZ, Avoid avoid) {
        Random r = new Random(Hashing.mix(seed, salt, cellX, cellZ));
        int inner = Math.max(1, spacing - 2 * INSET);
        int ox = cellX * spacing + INSET, oz = cellZ * spacing + INSET;
        List<Town> towns = new ArrayList<>(TOWNS_MAX);
        List<Road> roads = new ArrayList<>(TOWNS_MAX);
        for (int t = 0; t < 16 && towns.isEmpty(); t++) {
            int cx = ox + r.nextInt(inner), cz = oz + r.nextInt(inner);
            if (!avoid.forbidden(cx, cz)) towns.add(new Town(0, cx, cz, true));
        }
        if (towns.isEmpty()) return new Site(cellX, cellZ, List.of(), List.of());
        int n = TOWNS_MIN + r.nextInt(TOWNS_MAX - TOWNS_MIN + 1);
        for (int i = 1; i < n; i++) {
            for (int t = 0; t < 32; t++) {
                // most hang from the main town; now and then one from a hamlet, so some sites run in a chain
                Town from = towns.size() == 1 || r.nextDouble() < 0.6 ? towns.get(0) : towns.get(1 + r.nextInt(towns.size() - 1));
                double a = r.nextDouble() * Math.PI * 2, d = APART_MIN + r.nextDouble() * (APART_MAX - APART_MIN);
                int cx = Math.floorDiv(from.x() + (int) Math.round(Math.cos(a) * d), 16), cz = Math.floorDiv(from.z() + (int) Math.round(Math.sin(a) * d), 16);
                if (cx < ox || cx >= ox + inner || cz < oz || cz >= oz + inner || avoid.forbidden(cx, cz)) continue;
                Town town = new Town(towns.size(), cx, cz, false);
                double apart = dist(from, town);
                if (apart < APART_MIN - 12 || apart > APART_MAX + 12 || !clearOf(town, towns) || !roadFits(from, town, towns, roads)) continue;
                towns.add(town);
                roads.add(road(seed, salt, cellX, cellZ, from.index, town.index));
                break;
            }
        }
        // one more road now and then, between two hamlets not yet joined, closing a loop
        if (towns.size() >= 3 && r.nextDouble() < LOOP_CHANCE) {
            for (int i = 1; i < towns.size(); i++)
                for (int j = i + 1; j < towns.size(); j++) {
                    Town a = towns.get(i), b = towns.get(j);
                    if (joined(roads, i, j)) continue;
                    double d = dist(a, b);
                    if (d < APART_MIN || d > APART_MAX + 12 || !roadFits(a, b, towns, roads)) continue;
                    roads.add(road(seed, salt, cellX, cellZ, i, j));
                    return new Site(cellX, cellZ, List.copyOf(towns), List.copyOf(roads));
                }
        }
        return new Site(cellX, cellZ, List.copyOf(towns), List.copyOf(roads));
    }

    static Road road(long seed, int salt, int cellX, int cellZ, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        return new Road(lo, hi, Hashing.mix(Hashing.mix(seed, salt ^ 0x524F4144L, cellX, cellZ), lo, hi, 0x726F6164L));
    }

    static double dist(Town a, Town b) { return Math.hypot(a.x() - b.x(), a.z() - b.z()); }

    private static boolean joined(List<Road> roads, int a, int b) {
        for (Road r : roads) if (r.a == Math.min(a, b) && r.b == Math.max(a, b)) return true;
        return false;
    }

    private static boolean clearOf(Town t, List<Town> towns) {
        for (Town o : towns) if (dist(t, o) < NEAR) return false;
        return true;
    }

    /** Whether a road from {@code a} to {@code b} keeps clear of every other town and crosses no road. */
    private static boolean roadFits(Town a, Town b, List<Town> towns, List<Road> roads) {
        for (Town o : towns) {
            if (o == a || o == b || o.index == a.index || o.index == b.index) continue;
            if (toSegment(o.x(), o.z(), a.x(), a.z(), b.x(), b.z()) < ROAD_CLEAR) return false;
        }
        for (Road r : roads) {
            if (r.a == a.index || r.b == a.index || r.a == b.index || r.b == b.index) continue;
            Town p = towns.get(r.a), q = towns.get(r.b);
            if (cross(a.x(), a.z(), b.x(), b.z(), p.x(), p.z(), q.x(), q.z())) return false;
        }
        return true;
    }

    /** The distance from a point to a segment. */
    public static double toSegment(double px, double pz, double ax, double az, double bx, double bz) {
        double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
        double t = len2 <= 0 ? 0 : Math.max(0, Math.min(1, ((px - ax) * dx + (pz - az) * dz) / len2));
        return Math.hypot(px - (ax + t * dx), pz - (az + t * dz));
    }

    /** Whether two segments cross. */
    static boolean cross(double ax, double az, double bx, double bz, double cx, double cz, double dx, double dz) {
        double d1 = side(cx, cz, dx, dz, ax, az), d2 = side(cx, cz, dx, dz, bx, bz);
        double d3 = side(ax, az, bx, bz, cx, cz), d4 = side(ax, az, bx, bz, dx, dz);
        return d1 * d2 < 0 && d3 * d4 < 0;
    }

    private static double side(double ax, double az, double bx, double bz, double px, double pz) {
        return (bx - ax) * (pz - az) - (bz - az) * (px - ax);
    }
}
