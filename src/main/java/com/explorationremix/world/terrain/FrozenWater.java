package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Frozen lakes and waterfalls in the cold caves (0.27.5, Taran: "Can you make it so that lakes and waterfalls in ice
 * caves are frozen?"). Until then the Frost Fern Grotto, the frozen Root Vaults and the snowy sinkholes froze only some
 * of their water, in round sheets, and every waterfall ran. Now, once everything else has grown in a chunk:
 * <ul>
 *     <li><b>Lakes.</b> The top of every still water (the pack's lakes, the shapes' pools, a sinkhole's lake) turns to
 *     clear ice with the water left under it, and along the shore, in patches, to white packed ice. Still water under
 *     rock held in only by a block it would wash out ({@link World#washes}) freezes white.</li>
 *     <li><b>Where water would run.</b> Water that would pour out of its place (a spring in a wall, the edge of a lake
 *     open to a lower cave) freezes where it is, and its run is worked out as the game's own water would run it
 *     ({@link #run}: down while it can, along a ledge toward the nearest drop within four blocks, spreading where no
 *     drop is near), so the fall freezes where it would have poured: its columns, and the stretches over ledges that
 *     join a cascade, in clear ice that never melts ({@link Sink#fall}).</li>
 *     <li><b>A frozen fall's look.</b> White rime bulges over it in lumps from a smooth field, sparse at the top and
 *     thickening toward its foot, more of it against the rock; icicles hang from its lip and the rime's undersides; where
 *     it lands an ice cone builds up, the bigger the longer the drop. Rime and cones keep out of narrow places and off
 *     the ways, so a frozen fall never shuts a passage its water left open.</li>
 * </ul>
 * Each chunk freezes its own water and the runs that start in it, writing up to {@link #REACH} blocks into the chunks
 * round it. It decides everything from the world as it stood before it wrote, so the order its falls are worked in
 * changes nothing. A pure function of the seed and of what the world answers: safe on any thread.
 */
public final class FrozenWater {
    /** What a block is to running water: rock (anything it cannot run into), open (air, or what it washes over), water. */
    public static final int SOLID = 0, OPEN = 1, WATER = 2;

    /** What the freeze asks of the world. */
    public interface World {
        /**
         * {@link #SOLID}, {@link #OPEN} (air, or what the water would wash through: plants, snow, frost) or {@link #WATER}
         * (water, or the clear ice of a lake that is already frozen).
         */
        int kind(int x, int y, int z);

        /** Whether water at a block freezes: it lies in a cold cave. */
        boolean icy(int x, int y, int z);

        /** Whether icicles may hang at a block (Immersive Weathering's melt outside its icy biomes). */
        boolean icicles(int x, int y, int z);

        /** How icy the cave is at a block, 0 to 1 (the Frost Fern Grotto's depth): blue ice in the rime deep down. */
        double iciness(int x, int y, int z);

        /** A way's walking corridor near a column (the den gates' ramps): no rime, cone or icicle there. */
        boolean way(int x, int z, int y0, int y1);

        /**
         * Whether water beside a block, or over it, would wash it out and run on (a dry slab Terrain Slabs laid): rock to
         * a run, but still water held in by it freezes.
         */
        default boolean washes(int x, int y, int z) { return false; }
    }

    /** Where the ice goes. Each block is given one thing at most. */
    public interface Sink {
        /** The top of still water: clear ice (vanilla's, which a torch melts into the lake again), or white packed ice. */
        void lake(int x, int y, int z, boolean packed);

        /** Where water would have run: clear ice that never melts. */
        void fall(int x, int y, int z);

        /** Rime over a fall, or its cone: packed ice, or blue ice. */
        void rime(int x, int y, int z, boolean blue);

        /** An icicle block, pointing down, {@code index} blocks from its base, of {@code length}: only into open space. */
        void icicle(int x, int y, int z, int index, int length);

        /**
         * A block the water would have run through that stays open: whatever water a feature laid there already (a
         * fall's column, set down at once) is taken away, as its source is frozen.
         */
        void clear(int x, int y, int z);
    }

    /** How far past its own chunk a chunk writes: the chunks round it. */
    public static final int REACH = 16;
    /** How far along a ledge water looks for a drop (vanilla's slope find distance for water). */
    static final int SLOPE = 4;
    /** No slope found within reach. */
    private static final int NONE = 1000;
    /** The most blocks one run follows, and one chunk's runs together: a cap, never met in caves (a sink of a cave is). */
    static final int MAX_RUN = 1024, MAX_CHUNK = 24000;
    /** Rime: the lumps' size, its share at a fall's top and foot, more against the rock, and round a fall's lip. */
    static final double RIME_SCALE = 2.4, RIME_TOP = 0.12, RIME_FOOT = 0.66, RIME_ROCK = 0.14, RIME_LIP = 0.5, RIME_LINK = 0.3;
    /** How far down a fall (0 top, 1 foot) its rime spreads a second block out. */
    static final double FLARE_FROM = 0.72;
    /** A cone's height and radius per block of drop, and at most. */
    static final double CONE_H = 0.22, CONE_H_MAX = 4.5, CONE_R = 0.16, CONE_R_MAX = 3.2;
    /** Open ways round a block (of eight) that keep it roomy enough for rime or a full cone at walking height. */
    static final int ROOMY = 5;
    /** Chance of an icicle under a lip (a source's outflow, a stretch over a ledge, the rime round them), and under rime. */
    static final double ICICLE_LIP = 0.65, ICICLE_RIME = 0.4;
    /** Share of a lake's shore that is packed ice (a patchy field over it). */
    static final double SHORE_PACKED = 0.55;

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final long seed;
    private final Perlin rimeN, coneN, shoreN;

    public FrozenWater(long seed) {
        this.seed = seed;
        long s = Hashing.mix(seed, 0xF20, 0x2E, 0xA7);
        rimeN = new Perlin(Hashing.mix(s, 1, 0, 0));
        coneN = new Perlin(Hashing.mix(s, 2, 0, 0));
        shoreN = new Perlin(Hashing.mix(s, 3, 0, 0));
    }

    public long seed() { return seed; }

    // ------------------------------------------------------------------------------------------------ keys

    /** A block as one long: x and z 26 bits each, y 12 bits (the deep world's -784 to 319). */
    public static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    static int kx(long k) { return (int) (k >> 38); }

    static int kz(long k) { return (int) (k << 26 >> 38); }

    static int ky(long k) { return (int) (k << 52 >> 52); }

    // ------------------------------------------------------------------------------------------------ the chunk

    /** The world, as it stood before this chunk wrote, read once per block. */
    private static final class View {
        final World w;
        final int x0, z0, lo, hi;
        final Map<Long, Integer> kinds = new HashMap<>();

        View(World w, int x0, int z0, int lo, int hi) {
            this.w = w;
            this.x0 = x0;
            this.z0 = z0;
            this.lo = lo;
            this.hi = hi;
        }

        int kind(int x, int y, int z) {
            if (y < lo || y > hi) return SOLID;
            return kinds.computeIfAbsent(key(x, y, z), k -> w.kind(x, y, z));
        }

        /** Within the blocks this chunk may write (its own and the chunks round it). */
        boolean writable(int x, int y, int z) {
            return x >= x0 - REACH && x < x0 + 16 + REACH && z >= z0 - REACH && z < z0 + 16 + REACH && y >= lo && y <= hi;
        }

        /** Water below a block, or room for it: where water at the block would go down (vanilla's water hole). */
        boolean hole(int x, int y, int z) {
            int k = kind(x, y - 1, z);
            return k == OPEN || k == WATER;
        }

        /** Rock beside a block. */
        boolean byRock(int x, int y, int z) {
            for (int[] d : DIRS) if (kind(x + d[0], y, z + d[1]) == SOLID) return true;
            return false;
        }

        /** How many of the eight ways round a block are open. */
        int openRound(int x, int y, int z) {
            int n = 0;
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && kind(x + dx, y, z + dz) == OPEN) n++;
            }
            return n;
        }

        /** A floor (rock or water) at most two blocks under a block: the block is at a body's height over it. */
        boolean low(int x, int y, int z) {
            return kind(x, y - 1, z) != OPEN || kind(x, y - 2, z) != OPEN;
        }

        /** Room for a body over a block: the two blocks over it are open. */
        boolean headroom(int x, int y, int z) {
            return kind(x, y + 1, z) == OPEN && kind(x, y + 2, z) == OPEN;
        }

        /** A block at a body's height in a narrow place (fewer than {@link #ROOMY} open ways round it). */
        boolean narrow(int x, int y, int z) {
            return low(x, y, z) && openRound(x, y, z) < ROOMY;
        }
    }

    /**
     * Freezes the water of one chunk: {@code water} holds the chunk's blocks of free water (not a waterlogged block) in
     * the cold caves, as {@link #key}s, and {@code spill} the blocks of free water near it, in chunks already decorated,
     * that freeze only if they pour (a source a fall feature of this chunk set into a wall over the edge); {@code (x0,
     * z0)} is the chunk's corner; {@code lo} and {@code hi} the lowest and highest blocks that may freeze or take ice.
     */
    public void chunk(int x0, int z0, int lo, int hi, long[] water, long[] spill, World w, Sink out) {
        View v = new View(w, x0, z0, lo, hi);
        long[] sorted = new long[water.length + spill.length];
        System.arraycopy(water, 0, sorted, 0, water.length);
        System.arraycopy(spill, 0, sorted, water.length, spill.length);
        Arrays.sort(sorted);
        java.util.Set<Long> own = new java.util.HashSet<>(water.length * 2);
        for (long k : water) own.add(k);
        Map<Long, Integer> ice = new LinkedHashMap<>();   // block -> what it becomes (the codes below)
        Map<Long, Double> down = new HashMap<>();          // a fall's blocks -> how far down their fall (0 top, 1 foot)
        Map<Long, Integer> feet = new LinkedHashMap<>();   // a fall's landings -> the drop above them (negative: on water)
        java.util.Set<Long> passed = new java.util.LinkedHashSet<>();   // blocks a run went through
        List<Long> lips = new ArrayList<>();
        int budget = MAX_CHUNK;
        List<Long> lakes = new ArrayList<>();
        for (long k : sorted) {
            int x = kx(k), y = ky(k), z = kz(k);
            if (v.kind(x, y, z) != WATER || ice.containsKey(k)) continue;
            boolean pours = v.kind(x, y - 1, z) == OPEN;
            for (int[] d : DIRS) pours |= v.kind(x + d[0], y, z + d[1]) == OPEN;
            if (pours) {
                // past the cap (never met in caves) the water still freezes where it is, so none of it runs
                if (budget <= 0) ice.put(k, FALL);
                else budget -= run(x, y, z, v, ice, down, feet, lips, passed);
            } else if (own.contains(k) && v.kind(x, y + 1, z) == OPEN) {
                lakes.add(k);
            } else if (held(v, x, y, z)) {
                // under rock, held in only by a laid slab the water would wash out: white ice, which never melts
                ice.put(k, LAKE_PACKED);
            }
        }
        // the lakes' tops, where no run froze them first
        for (long k : lakes) {
            if (ice.containsKey(k)) continue;
            int x = kx(k), y = ky(k), z = kz(k);
            boolean shore = false;
            for (int[] d : DIRS) shore |= v.kind(x + d[0], y, z + d[1]) == SOLID;
            boolean packed = shore && 0.5 + 0.5 * shoreN.noise2(x / 4.0, z / 4.0) < SHORE_PACKED;
            ice.put(k, packed ? LAKE_PACKED : LAKE);
        }
        rime(v, ice, down, lips);
        cones(v, ice, feet);
        icicles(v, ice, lips);
        for (long k : passed) if (!ice.containsKey(k)) out.clear(kx(k), ky(k), kz(k));
        for (Map.Entry<Long, Integer> e : ice.entrySet()) {
            long k = e.getKey();
            int x = kx(k), y = ky(k), z = kz(k);
            switch (e.getValue()) {
                case LAKE -> out.lake(x, y, z, false);
                case LAKE_PACKED -> out.lake(x, y, z, true);
                case FALL -> out.fall(x, y, z);
                case RIME -> out.rime(x, y, z, false);
                case BLUE -> out.rime(x, y, z, true);
                default -> {
                    int code = e.getValue();
                    if (code >= ICICLE) out.icicle(x, y, z, (code - ICICLE) & 15, (code - ICICLE) >> 4);
                }
            }
        }
    }

    /** Water held in by a block it would wash out, beside it or under it ({@link World#washes}). */
    private static boolean held(View v, int x, int y, int z) {
        if (v.w.washes(x, y - 1, z)) return true;
        for (int[] d : DIRS) if (v.w.washes(x + d[0], y, z + d[1])) return true;
        return false;
    }

    /** What a block becomes: lake ice, white lake ice, a fall's clear ice, rime, blue rime, an icicle (index, length). */
    private static final int LAKE = 1, LAKE_PACKED = 2, FALL = 3, RIME = 4, BLUE = 5, ICICLE = 16;

    // ------------------------------------------------------------------------------------------------ the run

    /** A block a run's water reaches. */
    private static final class Node {
        final int x, y, z;
        final long key;
        /** 8: the source, or falling; 7 down to 1: flowing, as vanilla counts a block's water. */
        final int amount;
        final boolean falling, source;
        final Node parent;
        final int order;
        boolean frozen;

        Node(int x, int y, int z, int amount, boolean falling, boolean source, Node parent, int order) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.key = key(x, y, z);
            this.amount = amount;
            this.falling = falling;
            this.source = source;
            this.parent = parent;
            this.order = order;
        }
    }

    /**
     * Follows the water from a source that would pour (a block of water with open space beside it or under it) as the
     * game's flowing water goes (FlowingFluid): down through open space while it can; where it cannot, out to the
     * sides, one block less water each block, toward the nearest drop within {@link #SLOPE} blocks if any, else every
     * open way; into water below, it ends. The source, the falling blocks and the stretches that lead to a drop or into
     * water freeze; water that would only have spread over a floor does not. A frozen fall keeps a passage open where
     * its water left one ({@link #shuts}). Returns how many blocks it followed.
     */
    private int run(int sx, int sy, int sz, View v, Map<Long, Integer> ice, Map<Long, Double> down,
                    Map<Long, Integer> feet, List<Long> lips, java.util.Set<Long> passed) {
        Map<Long, Node> seen = new HashMap<>();
        PriorityQueue<Node> queue = new PriorityQueue<>((a, b) -> a.amount != b.amount ? b.amount - a.amount : a.order - b.order);
        int[] order = {0};
        queue.add(new Node(sx, sy, sz, 8, false, true, null, order[0]++));
        List<Node> nodes = new ArrayList<>();
        while (!queue.isEmpty() && nodes.size() < MAX_RUN) {
            Node n = queue.poll();
            if (seen.containsKey(n.key)) continue;
            seen.put(n.key, n);
            nodes.add(n);
            int below = v.kind(n.x, n.y - 1, n.z);
            if (below == OPEN && v.writable(n.x, n.y - 1, n.z)) {
                push(queue, seen, n.x, n.y - 1, n.z, 8, true, n, order);
                // a source with water on three sides runs out sideways as well
                if (n.source && waterSides(v, n) >= 3) spread(v, queue, seen, n, 7, order);
            } else if (n.source) {
                spread(v, queue, seen, n, 7, order);
            } else if (below == SOLID || below == OPEN) {
                int a = n.falling ? 7 : n.amount - 1;
                if (a > 0) spread(v, queue, seen, n, a, order);
            }
            // below == WATER (and not a source): it runs into the water under it and ends there
        }
        // what freezes: the source, every falling block, and each stretch that leads to a fall or into water
        for (Node n : nodes) {
            if (n.source || n.falling) n.frozen = true;
        }
        for (Node n : nodes) {
            boolean ends = n.falling && n.parent != null && !n.parent.falling
                    || !n.falling && !n.source && v.kind(n.x, n.y - 1, n.z) == WATER;
            if (!ends) continue;
            for (Node p = n.falling ? n.parent : n; p != null && !p.frozen; p = p.parent) p.frozen = true;
        }
        boolean fell = false;
        for (Node n : nodes) fell |= n.falling || n.frozen && !n.source;
        if (!fell) {
            // a seep on a floor: the water would only have spread over it; the source and the blocks right by it freeze
            for (Node n : nodes) if (n.parent != null && n.parent.source) n.frozen = true;
        }
        for (Node n : nodes) if (n.frozen && !n.source && shuts(v, n)) n.frozen = false;
        for (Node n : nodes) {
            if (!n.frozen) {
                passed.add(n.key);
                continue;
            }
            ice.put(n.key, FALL);
            passed.remove(n.key);
            if (n.source || n.parent != null && n.parent.source && !n.falling) lips.add(n.key);
            if (!n.falling) down.merge(n.key, n.source ? 0.0 : RIME_LINK, Math::max);
        }
        // each fall's column, top to foot: how far down each block lies, and the drop over its landing
        for (Node n : nodes) {
            if (!n.frozen || !n.falling || n.parent != null && n.parent.falling && n.parent.frozen) continue;
            List<Node> column = new ArrayList<>();
            for (Node c = n; c != null && c.falling && c.frozen; c = seen.get(key(c.x, c.y - 1, c.z))) column.add(c);
            int len = column.size();
            for (int i = 0; i < len; i++) {
                down.merge(column.get(i).key, len > 1 ? i / (double) (len - 1) : 1.0, Math::max);
            }
            Node foot = column.get(len - 1);
            int under = v.kind(foot.x, foot.y - 1, foot.z);
            if (under == SOLID) feet.merge(foot.key, len, Math::max);
            else if (under == WATER && v.w.icy(foot.x, foot.y - 1, foot.z)) feet.merge(foot.key, -len, Math::min);
        }
        return nodes.size();
    }

    /**
     * Whether a block of a run would shut a way through if it froze: on a way's corridor; a stretch over a floor with no
     * room for a body over it (so it is a step up, never a wall); a fall's block, or a stretch over a drop, at a body's
     * height in a narrow place, where the water could be walked through. There the fall stays open: the ice stops above
     * head height, or short of the passage.
     */
    private static boolean shuts(View v, Node n) {
        if (v.w.way(n.x, n.z, n.y - 1, n.y + 1)) return true;
        int below = v.kind(n.x, n.y - 1, n.z);
        if (!n.falling && below != OPEN) return !v.headroom(n.x, n.y, n.z) && v.openRound(n.x, n.y, n.z) < ROOMY;
        return v.narrow(n.x, n.y, n.z);
    }

    private static void push(PriorityQueue<Node> queue, Map<Long, Node> seen, int x, int y, int z, int amount, boolean falling,
                             Node parent, int[] order) {
        if (seen.containsKey(key(x, y, z))) return;
        queue.add(new Node(x, y, z, amount, falling, false, parent, order[0]++));
    }

    private static int waterSides(View v, Node n) {
        int c = 0;
        for (int[] d : DIRS) if (v.kind(n.x + d[0], n.y, n.z + d[1]) == WATER) c++;
        return c;
    }

    /** Out to the sides with this much water: toward the nearest drop within reach, or every open way if none is near. */
    private static void spread(View v, PriorityQueue<Node> queue, Map<Long, Node> seen, Node n, int amount, int[] order) {
        int best = NONE;
        boolean[] pick = new boolean[4];
        int[] dist = new int[4];
        for (int i = 0; i < 4; i++) {
            int x = n.x + DIRS[i][0], z = n.z + DIRS[i][1];
            dist[i] = NONE + 1;
            if (!v.writable(x, n.y, z) || v.kind(x, n.y, z) != OPEN) continue;
            dist[i] = v.hole(x, n.y, z) ? 0 : slope(v, x, n.y, z, 1, i ^ 1);
            best = Math.min(best, dist[i]);
        }
        for (int i = 0; i < 4; i++) pick[i] = dist[i] == best;
        for (int i = 0; i < 4; i++) {
            if (pick[i]) push(queue, seen, n.x + DIRS[i][0], n.y, n.z + DIRS[i][1], amount, false, n, order);
        }
    }

    /** How far along open blocks the nearest drop lies, up to {@link #SLOPE}, not back the way it came. */
    private static int slope(View v, int x, int y, int z, int depth, int from) {
        int best = NONE;
        for (int i = 0; i < 4; i++) {
            if (i == from) continue;
            int nx = x + DIRS[i][0], nz = z + DIRS[i][1];
            if (!v.writable(nx, y, nz) || v.kind(nx, y, nz) != OPEN) continue;
            if (v.hole(nx, y, nz)) return depth;
            if (depth < SLOPE) best = Math.min(best, slope(v, nx, y, nz, depth + 1, i ^ 1));
        }
        return best;
    }

    // ------------------------------------------------------------------------------------------------ the look

    /** Whether rime or a cone may take a block: open, writable, off the ways, and not choking a passage at walking height. */
    private static boolean room(View v, Map<Long, Integer> ice, int x, int y, int z) {
        if (!v.writable(x, y, z) || v.kind(x, y, z) != OPEN || ice.containsKey(key(x, y, z)) || v.narrow(x, y, z)) return false;
        return !v.w.way(x, z, y - 1, y + 1);
    }

    private double lump(int x, int y, int z) {
        return 0.5 + 0.5 * rimeN.noise3(x / RIME_SCALE, y / (RIME_SCALE * 1.7), z / RIME_SCALE);
    }

    private boolean blue(View v, int x, int y, int z) {
        double h = Hashing.unit(Hashing.mix(seed ^ 0xB1CEL, x, y, z));
        return h < 0.05 + 0.15 * v.w.iciness(x, y, z);
    }

    /**
     * White rime over the falls: beside each block of a fall, as often as a smooth field of lumps falls under its share
     * there (sparse at the top, thick at the foot, more against the rock, a ring round the lip), and low on a fall a
     * second block out from the first.
     */
    private void rime(View v, Map<Long, Integer> ice, Map<Long, Double> down, List<Long> lips) {
        Map<Long, Double> first = new LinkedHashMap<>();
        java.util.Set<Long> lip = new java.util.HashSet<>(lips);
        for (Map.Entry<Long, Double> e : down.entrySet()) {
            long k = e.getKey();
            int x = kx(k), y = ky(k), z = kz(k);
            double t = e.getValue();
            double share = RIME_TOP + (RIME_FOOT - RIME_TOP) * t * t;
            boolean atLip = lip.contains(k);
            if (atLip) share = Math.max(share, RIME_LIP);
            for (int[] d : DIRS) {
                int nx = x + d[0], nz = z + d[1];
                if (!room(v, ice, nx, y, nz)) continue;
                double s = share + (v.byRock(nx, y, nz) ? RIME_ROCK : 0);
                if (lump(nx, y, nz) < s) {
                    first.merge(key(nx, y, nz), t, Math::max);
                    // the rime round a lip overhangs the fall's top: icicles hang from it as from the lip
                    if (atLip) lips.add(key(nx, y, nz));
                }
            }
        }
        for (Map.Entry<Long, Double> e : first.entrySet()) {
            long k = e.getKey();
            ice.put(k, blue(v, kx(k), ky(k), kz(k)) ? BLUE : RIME);
        }
        for (Map.Entry<Long, Double> e : first.entrySet()) {
            double t = e.getValue();
            if (t < FLARE_FROM) continue;
            long k = e.getKey();
            int x = kx(k), y = ky(k), z = kz(k);
            double share = (RIME_TOP + (RIME_FOOT - RIME_TOP) * t * t) - 0.22;
            for (int[] d : DIRS) {
                int nx = x + d[0], nz = z + d[1];
                if (!room(v, ice, nx, y, nz)) continue;
                if (lump(nx, y, nz) < share + (v.byRock(nx, y, nz) ? RIME_ROCK : 0)) ice.put(key(nx, y, nz), blue(v, nx, y, nz) ? BLUE : RIME);
            }
        }
    }

    /**
     * An ice cone where each fall landed: round its foot, as high as the drop allows (the longer the drop, the higher and
     * wider), on the floor (or the frozen lake) round it, its edge wobbled by a field. Small in narrow places, and
     * never so high that a body cannot stand on it.
     */
    private void cones(View v, Map<Long, Integer> ice, Map<Long, Integer> feet) {
        for (Map.Entry<Long, Integer> e : feet.entrySet()) {
            long k = e.getKey();
            int fx = kx(k), fy = ky(k), fz = kz(k);
            boolean onWater = e.getValue() < 0;
            int drop = Math.abs(e.getValue());
            long h0 = Hashing.mix(seed ^ 0xC0E5L, fx, fy, fz);
            double height = Math.min(CONE_H_MAX, 1 + CONE_H * drop) * (0.8 + 0.4 * Hashing.unit(h0));
            double radius = Math.min(CONE_R_MAX, 0.6 + CONE_R * drop) * (0.85 + 0.3 * Hashing.unit(Hashing.mix(h0, 1, 0, 0)));
            if (onWater) {
                height = Math.min(height, 2.2);
                radius = Math.min(radius, 1.6);
            }
            if (v.openRound(fx, fy, fz) < ROOMY) {
                height = Math.min(height, 2);
                radius = Math.min(radius, 1.2);
            }
            int reach = (int) Math.ceil(radius + 0.5);
            for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
                if (dx == 0 && dz == 0) continue;
                int x = fx + dx, z = fz + dz;
                double d = Math.hypot(dx, dz) / (1 + 0.28 * coneN.noise2(x / 2.3, z / 2.3));
                if (d > radius + 0.5) continue;
                int h = (int) Math.round(height * (1 - d / (radius + 1.0)));
                if (h <= 0) continue;
                // the floor of this column near the foot: open with rock, water or ice under it
                int base = Integer.MIN_VALUE;
                for (int y = fy + 1; y >= fy - 2; y--) {
                    if (v.kind(x, y, z) == OPEN && (v.kind(x, y - 1, z) != OPEN || ice.containsKey(key(x, y - 1, z)))) {
                        base = y;
                        break;
                    }
                }
                if (base == Integer.MIN_VALUE) continue;
                for (int y = base; y < base + h; y++) {
                    if (!v.writable(x, y, z) || v.kind(x, y, z) != OPEN || ice.containsKey(key(x, y, z))) break;
                    if (!v.headroom(x, y, z) || v.w.way(x, z, y - 1, y + 1)) break;
                    ice.put(key(x, y, z), blue(v, x, y, z) ? BLUE : RIME);
                }
            }
        }
    }

    /** Icicles under the lips and the rime: from ice with open space under it, one to three blocks long. */
    private void icicles(View v, Map<Long, Integer> ice, List<Long> lips) {
        java.util.Set<Long> lip = new java.util.HashSet<>(lips);
        List<long[]> hangs = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : ice.entrySet()) {
            int code = e.getValue();
            if (code != FALL && code != RIME && code != BLUE) continue;
            long k = e.getKey();
            int x = kx(k), y = ky(k), z = kz(k);
            if (v.kind(x, y - 1, z) != OPEN || ice.containsKey(key(x, y - 1, z))) continue;
            long h = Hashing.mix(seed ^ 0x1C1CL, x, y, z);
            double chance = lip.contains(k) || code == FALL ? ICICLE_LIP : ICICLE_RIME;
            if (Hashing.unit(h) >= chance) continue;
            int want = 1 + (int) (3 * Hashing.unit(Hashing.mix(h, 1, 0, 0)));
            int len = 0;
            while (len < want && v.writable(x, y - 1 - len, z) && v.kind(x, y - 1 - len, z) == OPEN
                    && !ice.containsKey(key(x, y - 1 - len, z)) && !v.narrow(x, y - 1 - len, z) && v.w.icicles(x, y - 1 - len, z)) len++;
            // leave a block of headroom under the tip, and none over a way
            if (len > 0 && (v.kind(x, y - 1 - len, z) != OPEN || ice.containsKey(key(x, y - 1 - len, z)))) len--;
            if (len <= 0 || v.w.way(x, z, y - len, y - 1)) continue;
            hangs.add(new long[]{x, y, z, len});
        }
        for (long[] hng : hangs) {
            int x = (int) hng[0], y = (int) hng[1], z = (int) hng[2], len = (int) hng[3];
            for (int i = 0; i < len; i++) ice.putIfAbsent(key(x, y - 1 - i, z), ICICLE + (len << 4) + i);
        }
    }
}
