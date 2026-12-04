package com.explorationremix.creature.climb;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.Arrays;

/**
 * A way through the caves for a climber the size of a Mossback, farther than its paths reach (0.38.4): a Mossback set
 * down out in its hunting ground as the caves were made has never walked between it and its den, and a path in the
 * caves reaches only some twenty blocks, so it works the way out here, a few hundred cells a tick, and walks it crumb
 * by crumb as it would a trail of its own.
 *
 * <p>The search is A* (weighted, for a good way found soon rather than the best found late) over the low corners of
 * the 2 x 1 x 2 box the Mossback fills ({@link ClimbNodeEvaluator}): a box is open where none of its four cells is rock,
 * lava, a harmful block or water with no air over it. It holds on where any cell round the box is rock (a floor, a wall, a ceiling, a
 * step's edge) or where it swims; from there it may go any way into an open box, but up only to one it can hold on
 * at, and from one with nothing to hold it only falls. A box it has to fall through costs more than one it walks or
 * climbs through, so a way down a wall beats a jump off a ledge. Unloaded chunks are rock to it.
 *
 * <p>Plain block coordinates and a function for what each cell holds, no game classes, so it can be tested on its own.
 */
public final class CaveRoute {
    /** What a cell holds: open (air, plants, a carpet, a slab), rock, water with open air over it, none to go in, not loaded. */
    public static final byte OPEN = 1, SOLID = 2, WATER = 3, BAD = 4, UNLOADED = 5;

    /** How far the search may look past the box round where it starts and its goal, across and up (blocks). */
    public static final int MARGIN = 40, UP = 40, DOWN = 16;
    /** The most boxes one search looks at before it gives up. */
    public static final int MAX_NODES = 30000;
    /** How much more a guess at the distance left weighs than the way come so far (1 is plain A*). */
    static final float WEIGHT = 1.5F;
    /** What a box costs where it falls (nothing to hold on to), and in water, over one it walks or climbs through. */
    static final float FALL_COST = 3.0F, WATER_COST = 2.0F;

    /** What each cell holds: one of {@link #OPEN}, {@link #SOLID}, {@link #WATER}, {@link #BAD}, {@link #UNLOADED}. */
    public interface Cells { byte at(int x, int y, int z); }

    /** Where the search ends, and how far a box is from it at least (in blocks walked: never more than it is). */
    public interface Goal {
        boolean reached(int x, int y, int z);
        double estimate(int x, int y, int z);
    }

    public enum Status { RUNNING, FOUND, NONE }

    private final Cells cells;
    private final Goal goal;
    private final int minX, minY, minZ, maxX, maxY, maxZ, maxNodes;
    private final float weight;
    private final Long2ByteOpenHashMap seen = new Long2ByteOpenHashMap();
    private final Long2FloatOpenHashMap cost = new Long2FloatOpenHashMap();
    private final Long2LongOpenHashMap from = new Long2LongOpenHashMap();
    private final LongOpenHashSet closed = new LongOpenHashSet();
    private long[] heap = new long[256];
    private float[] heapF = new float[256];
    private int size;
    private int expanded;
    private boolean unloaded, edge;
    private long end;
    private Status status = Status.RUNNING;
    private long nearest;
    private double nearestLeft = Double.MAX_VALUE;

    /**
     * A search from the box at (sx, sy, sz) to {@code goal}, inside the given bounds (the cells round their edge read
     * as rock), looking at no more than {@code maxNodes} boxes.
     */
    public CaveRoute(Cells cells, int sx, int sy, int sz, Goal goal, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int maxNodes) {
        this(cells, sx, sy, sz, goal, minX, minY, minZ, maxX, maxY, maxZ, maxNodes, WEIGHT);
    }

    /** As above, the guess at the distance left weighing {@code weight} times the way come (for trying others). */
    public CaveRoute(Cells cells, int sx, int sy, int sz, Goal goal, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int maxNodes,
                     float weight) {
        this.cells = cells;
        this.goal = goal;
        this.weight = weight;
        this.minX = minX; this.minY = minY; this.minZ = minZ;
        this.maxX = maxX; this.maxY = maxY; this.maxZ = maxZ;
        this.maxNodes = maxNodes;
        cost.defaultReturnValue(Float.POSITIVE_INFINITY);
        long k = key(sx, sy, sz);
        cost.put(k, 0.0F);
        push(k, (float) (weight * goal.estimate(sx, sy, sz)));
    }

    /**
     * A search from (sx, sy, sz) to (gx, gy, gz), within {@code reach} across and {@code reachY} up or down of it, in
     * the box round both with {@link #MARGIN} more across, {@link #UP} more over the higher and {@link #DOWN} more under
     * the lower (and no lower than {@code floorY}).
     */
    public static CaveRoute toward(Cells cells, int sx, int sy, int sz, int gx, int gy, int gz, double reach, int reachY, int floorY) {
        return toward(cells, sx, sy, sz, gx, gy, gz, reach, reachY, floorY, MAX_NODES, WEIGHT);
    }

    /** As above, looking at no more than {@code maxNodes} boxes, the guess at the distance left weighing {@code weight}. */
    public static CaveRoute toward(Cells cells, int sx, int sy, int sz, int gx, int gy, int gz, double reach, int reachY, int floorY,
                                   int maxNodes, float weight) {
        return toward(cells, sx, sy, sz, gx, gy, gz, reach, reachY, floorY, maxNodes, weight, MARGIN, UP);
    }

    /** As above, in the box round both with {@code margin} more across and {@code up} more over the higher. */
    public static CaveRoute toward(Cells cells, int sx, int sy, int sz, int gx, int gy, int gz, double reach, int reachY, int floorY,
                                   int maxNodes, float weight, int margin, int up) {
        Goal goal = new Goal() {
            @Override
            public boolean reached(int x, int y, int z) {
                return Math.abs(y - gy) <= reachY && (double) (x - gx) * (x - gx) + (double) (z - gz) * (z - gz) <= reach * reach;
            }

            @Override
            public double estimate(int x, int y, int z) {
                double across = Math.max(0.0, Math.hypot(x - gx, z - gz) - reach);
                return across + Math.max(0, Math.abs(y - gy) - reachY);
            }
        };
        return new CaveRoute(cells, sx, sy, sz, goal,
                Math.min(sx, gx) - margin, Math.max(floorY, Math.min(sy, gy) - DOWN), Math.min(sz, gz) - margin,
                Math.max(sx, gx) + margin, Math.max(sy, gy) + up, Math.max(sz, gz) + margin, maxNodes, weight);
    }

    public Status status() { return status; }
    /** Whether it gave up for having looked at as many boxes as it may (else it ran out of boxes to look at, or found it). */
    public boolean ranOut() { return status == Status.NONE && expanded > maxNodes; }
    /** The box it looked at that came nearest the goal (by its guess), and how far that was: x, y, z, distance. */
    public double[] nearest() { return new double[]{kx(nearest), ky(nearest), kz(nearest), nearestLeft}; }
    /** How many boxes it has looked at. */
    public int expanded() { return expanded; }
    /** Whether it came to chunks that are not loaded (so a way may lie through them all the same). */
    public boolean sawUnloaded() { return unloaded; }
    /** Whether it came to the edge of where it may look with the cave going on past it (so a way may lie out there). */
    public boolean sawEdge() { return edge; }
    /**
     * Whether no way was found and none can be: it looked at every box it could reach, all of them in loaded chunks and
     * none at the edge of where it may look. The cave it started in does not meet the goal's.
     */
    public boolean cutOff() { return status == Status.NONE && !ranOut() && !unloaded && !edge; }

    /** Looks at up to {@code budget} more boxes; the search's state after. */
    public Status step(int budget) {
        while (status == Status.RUNNING && budget-- > 0) {
            if (size == 0) { status = Status.NONE; break; }
            long k = pop();
            if (!closed.add(k)) continue;
            int x = kx(k), y = ky(k), z = kz(k);
            if (goal.reached(x, y, z)) { end = k; status = Status.FOUND; break; }
            if (++expanded > maxNodes) { status = Status.NONE; break; }
            double left = goal.estimate(x, y, z);
            if (left < nearestLeft) { nearestLeft = left; nearest = k; }
            float c = cost.get(k);
            // nothing to hold on to: it falls
            if (!holds(x, y, z)) { move(k, c, x, y - 1, z); continue; }
            move(k, c, x + 1, y, z);
            move(k, c, x - 1, y, z);
            move(k, c, x, y, z + 1);
            move(k, c, x, y, z - 1);
            move(k, c, x, y - 1, z);
            if (holds(x, y + 1, z)) move(k, c, x, y + 1, z);
        }
        if (status != Status.RUNNING) {
            // done: the open list and the cells read go (what it looked at and the ways back stay, for path(),
            // partialPath() and seenBoxes(), until the search itself is let go)
            heap = new long[0];
            heapF = new float[0];
            size = 0;
            seen.clear();
            seen.trim();
            cost.clear();
            cost.trim();
        }
        return status;
    }

    /**
     * The way found: x, y, z of each box along it in turn, from the goal's end back to where it started. Empty when
     * there is none.
     */
    public int[] path() {
        return status == Status.FOUND ? back(end) : new int[0];
    }

    /**
     * With none found: the way to the box it looked at that came nearest the goal ({@link #nearest}), as {@link #path}
     * gives a way found (that box's end first). Empty while it is still looking, or when it found the goal.
     */
    public int[] partialPath() {
        return status == Status.NONE && expanded > 0 ? back(nearest) : new int[0];
    }

    /** Every box it looked at (their keys, packed as BlockPos.asLong packs a position). */
    public long[] seenBoxes() {
        return closed.toLongArray();
    }

    /** The way from where it started to box {@code last}, read back from it: x, y, z of each box, {@code last} first. */
    private int[] back(long last) {
        int n = 1;
        for (long k = last; from.containsKey(k); k = from.get(k)) n++;
        int[] out = new int[3 * n];
        long k = last;
        for (int i = 0; i < n; i++) {
            out[3 * i] = kx(k);
            out[3 * i + 1] = ky(k);
            out[3 * i + 2] = kz(k);
            k = from.get(k);
        }
        return out;
    }

    /**
     * Points along {@code path} (x, y, z triples) to walk by, both its ends among them and no more than {@code most} in
     * all, spaced evenly along the way, at least {@code spacing} blocks apart (further where the way is too long for
     * {@code most} at that).
     */
    public static int[] points(int[] path, double spacing, int most) {
        int n = path.length / 3;
        if (n <= 2 || most <= 2) {
            if (n <= 1) return Arrays.copyOf(path, path.length);
            int[] ends = new int[6];
            System.arraycopy(path, 0, ends, 0, 3);
            System.arraycopy(path, 3 * (n - 1), ends, 3, 3);
            return ends;
        }
        double[] along = new double[n];
        for (int i = 1; i < n; i++) {
            double dx = path[3 * i] - path[3 * i - 3], dy = path[3 * i + 1] - path[3 * i - 2], dz = path[3 * i + 2] - path[3 * i - 1];
            along[i] = along[i - 1] + Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        double length = along[n - 1];
        double step = Math.max(spacing, length / (most - 1));
        int[] idx = new int[most];
        int m = 0;
        idx[m++] = 0;
        double next = step;
        for (int i = 1; i < n - 1 && m < most - 1; i++) {
            if (along[i] < next || length - along[i] < step * 0.5) continue;
            idx[m++] = i;
            next = along[i] + step;
        }
        idx[m++] = n - 1;
        int[] out = new int[3 * m];
        for (int j = 0; j < m; j++) System.arraycopy(path, 3 * idx[j], out, 3 * j, 3);
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the boxes

    private void move(long fromKey, float c, int x, int y, int z) {
        boolean out = x < minX || x > maxX || y < minY || y > maxY || z < minZ || z > maxZ;
        if (out) {
            if (!edge && open(x, y, z)) edge = true;          // the cave goes on past where it may look
            return;
        }
        long k = key(x, y, z);
        if (closed.contains(k) || !open(x, y, z)) return;
        float step = 1.0F;
        if (wet(x, y, z)) step += WATER_COST - 1.0F;
        else if (!holds(x, y, z)) step += FALL_COST - 1.0F;
        float nc = c + step;
        if (nc >= cost.get(k)) return;
        cost.put(k, nc);
        from.put(k, fromKey);
        push(k, nc + (float) (weight * goal.estimate(x, y, z)));
    }

    private byte cell(int x, int y, int z) {
        long k = key(x, y, z);
        byte c = seen.get(k);
        if (c == 0) {
            c = cells.at(x, y, z);
            seen.put(k, c);
            if (c == UNLOADED) unloaded = true;
        }
        return c;
    }

    /** Whether the box at (x, y, z) is free to be in: none of its four cells rock, lava, harmful, water with no air over it, or unloaded. */
    private boolean open(int x, int y, int z) {
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++) {
                byte c = cell(x + dx, y, z + dz);
                if (c != OPEN && c != WATER) return false;
            }
        return true;
    }

    private boolean wet(int x, int y, int z) {
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++) if (cell(x + dx, y, z + dz) == WATER) return true;
        return false;
    }

    /**
     * Whether a climber in the box at (x, y, z) has something to hold on to: rock in any cell round the box, edges and
     * corners too (under it first, as that is the most often), or water it swims in.
     */
    private boolean holds(int x, int y, int z) {
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++) if (cell(x + dx, y - 1, z + dz) == SOLID) return true;
        if (wet(x, y, z)) return true;
        for (int dy = -1; dy <= 1; dy++)
            for (int dx = -1; dx <= 2; dx++)
                for (int dz = -1; dz <= 2; dz++) {
                    boolean inside = dx >= 0 && dx <= 1 && dz >= 0 && dz <= 1;
                    if (inside && dy <= 0) continue;              // the box itself, and the cells under it (read above)
                    if (cell(x + dx, y + dy, z + dz) == SOLID) return true;
                }
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the open list

    private void push(long k, float f) {
        if (size == heap.length) {
            heap = Arrays.copyOf(heap, size * 2);
            heapF = Arrays.copyOf(heapF, size * 2);
        }
        int i = size++;
        while (i > 0) {
            int p = (i - 1) >> 1;
            if (heapF[p] <= f) break;
            heap[i] = heap[p];
            heapF[i] = heapF[p];
            i = p;
        }
        heap[i] = k;
        heapF[i] = f;
    }

    private long pop() {
        long top = heap[0];
        long k = heap[--size];
        float f = heapF[size];
        int i = 0;
        while (true) {
            int l = 2 * i + 1;
            if (l >= size) break;
            int r = l + 1, c = r < size && heapF[r] < heapF[l] ? r : l;
            if (heapF[c] >= f) break;
            heap[i] = heap[c];
            heapF[i] = heapF[c];
            i = c;
        }
        if (size > 0) {
            heap[i] = k;
            heapF[i] = f;
        }
        return top;
    }

    // ------------------------------------------------------------------------------------------------ keys

    /** The same packing as BlockPos.asLong: x in the top 26 bits, z in the next 26, y in the low 12. */
    static long key(int x, int y, int z) {
        return ((long) x & 0x3FFFFFFL) << 38 | ((long) z & 0x3FFFFFFL) << 12 | ((long) y & 0xFFFL);
    }

    static int kx(long k) { return (int) (k >> 38); }
    static int ky(long k) { return (int) (k << 52 >> 52); }
    static int kz(long k) { return (int) (k << 26 >> 38); }
}
