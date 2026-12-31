package com.explorationremix.world.terrain;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The Deep Gardens' block tiles made in good time (0.50.6). Each of a tile's 64 chunks used to ask for it only as its own
 * blocks were filled in: the first one made it, which takes a second or more, and the others stood waiting for it, each
 * with one of the game's few threads for new chunks (two fifths of all their time on a computer with four cores), so that
 * no other chunk went on either. Now
 * <ul>
 * <li>a tile is begun as soon as the first of its new chunks is, some eight chunks before their blocks are due, if they
 * lie where a view will fill the land in ({@link #comes}, {@link #views});
 * <li>a chunk that comes to its blocks before its tile is there steps aside until then ({@link #whenMade}), and its
 * thread goes on with the next one.
 * </ul>
 *
 * <p>The tiles are made on {@link GardensField}'s planners, {@link #atOnce} at a time: those chunks wait for first, then
 * the nearest. A tile is a pure function of the seed, so who makes it, and when, never changes it.
 */
public final class GardensAhead {
    /** Chunks along a block tile's side. */
    private static final int SIDE = GardensField.TB / 16;
    /**
     * How many tiles may lie made that no chunk has come to yet: fewer than the field keeps, so that none is lost before it
     * is used.
     */
    static final int SPARE = GardensField.KEPT / 2;
    /** How many tiles of new chunks that no view comes to are remembered. */
    private static final int REMEMBERED = 1024;

    /** The field's tiles: whether one is made and kept, and one as it comes, begun if nobody has. */
    interface Tiles {
        boolean made(int bx, int bz);

        CompletableFuture<?> tile(int bx, int bz);
    }

    /** A tile that new chunks stand in, until it is made. */
    private static final class Job {
        final int bx, bz;
        /** The box of the new chunks that stand in it. */
        int x0, z0, x1, z1;
        /** Whether a chunk waits for it, and whether it is being made. */
        boolean due, begun;
        /** Done when the tile is made, or could not be. */
        final CompletableFuture<Void> done = new CompletableFuture<>();

        Job(int cx, int cz) {
            bx = Math.floorDiv(cx, SIDE);
            bz = Math.floorDiv(cz, SIDE);
            x0 = x1 = cx;
            z0 = z1 = cz;
        }

        void reach(int cx, int cz) {
            x0 = Math.min(x0, cx);
            z0 = Math.min(z0, cz);
            x1 = Math.max(x1, cx);
            z1 = Math.max(z1, cz);
        }
    }

    private final Tiles tiles;
    final int atOnce;
    private final Map<Long, Job> jobs = new LinkedHashMap<>();
    /** The tiles made before any chunk came to them, with the box of their new chunks. */
    private final Map<Long, Job> spare = new HashMap<>();
    private int making;
    /** The views: the chunk each is centred on, and how many chunks round it their blocks are filled in. */
    private volatile int[][] views = {};

    GardensAhead(Tiles tiles, int atOnce) {
        this.tiles = tiles;
        this.atOnce = atOnce;
    }

    private static long at(int bx, int bz) { return (long) bx << 32 | bz & 0xFFFFFFFFL; }

    /** Whether anything has told where the views lie. */
    public boolean sees() { return views.length > 0; }

    /** Where the views lie from now on: for each the chunk it is centred on (x, z) and how many chunks round it are filled in. */
    public void views(int[][] now) {
        if (java.util.Arrays.deepEquals(views, now)) return;
        views = now;
        next();
    }

    /** The new chunk (cx, cz) begins: its tile is made ahead if a view comes to it. Costs its thread next to nothing. */
    public void comes(int cx, int cz) {
        int bx = Math.floorDiv(cx, SIDE), bz = Math.floorDiv(cz, SIDE);
        if (tiles.made(bx, bz)) return;
        synchronized (this) {
            Job j = jobs.computeIfAbsent(at(bx, bz), k -> new Job(cx, cz));
            j.reach(cx, cz);
            if (jobs.size() > REMEMBERED) jobs.values().removeIf(o -> !o.due && !o.begun && far(o) == Integer.MAX_VALUE);
        }
        next();
    }

    /**
     * Null if the Deep Gardens' blocks of the chunk (cx, cz) can be had at once, else what is done when they can: its tile
     * is made before any that no chunk waits for. It is done, too, if the tile could not be made; the chunk then tries
     * itself and meets the error.
     */
    public CompletableFuture<?> whenMade(int cx, int cz) {
        int bx = Math.floorDiv(cx, SIDE), bz = Math.floorDiv(cz, SIDE);
        boolean made = tiles.made(bx, bz);
        Job j;
        synchronized (this) {
            spare.remove(at(bx, bz));
            if (made) return null;
            j = jobs.computeIfAbsent(at(bx, bz), k -> new Job(cx, cz));
            j.reach(cx, cz);
            j.due = true;
        }
        next();
        return j.done;
    }

    /** How far a tile's new chunks lie from the nearest view that comes to them (chunks), or the largest int if none does. */
    private int far(Job j) {
        int least = Integer.MAX_VALUE;
        for (int[] v : views) {
            int dx = Math.max(0, Math.max(j.x0 - v[0], v[0] - j.x1)), dz = Math.max(0, Math.max(j.z0 - v[1], v[1] - j.z1));
            if (Math.max(dx, dz) <= v[2]) least = Math.min(least, dx * dx + dz * dz);
        }
        return least;
    }

    /** The tile to make next, or null for none: of those chunks wait for the nearest, else the nearest a view comes to. */
    private Job choose() {
        Job best = null;
        int least = 0;
        for (Job j : jobs.values()) {
            if (j.begun || best != null && best.due && !j.due) continue;
            int d = far(j);
            if (!j.due && d == Integer.MAX_VALUE) continue;
            if (best == null || j.due && !best.due || d < least) {
                best = j;
                least = d;
            }
        }
        if (best == null || best.due || spare.size() < SPARE) return best;
        // those the view has left again, or that are no longer kept, will not be asked for
        spare.values().removeIf(j -> far(j) == Integer.MAX_VALUE || !tiles.made(j.bx, j.bz));
        return spare.size() < SPARE ? best : null;
    }

    /** Begins as many tiles as there is room for. */
    private void next() {
        while (true) {
            Job j;
            synchronized (this) {
                if (making >= atOnce) return;
                j = choose();
                if (j == null) return;
                j.begun = true;
                making++;
            }
            begin(j);
        }
    }

    private void begin(Job j) {
        tiles.tile(j.bx, j.bz).whenComplete((tile, error) -> {
            synchronized (this) {
                making--;
                jobs.remove(at(j.bx, j.bz), j);
                if (!j.due && error == null) spare.put(at(j.bx, j.bz), j);
            }
            j.done.complete(null);
            next();
        });
    }

    /** What there is to do, for /depths info. */
    synchronized String line() {
        int due = 0, near = 0;
        Set<Long> begun = new HashSet<>();
        for (Map.Entry<Long, Job> e : jobs.entrySet()) {
            if (e.getValue().begun) begun.add(e.getKey());
            else if (e.getValue().due) due++;
            else if (far(e.getValue()) != Integer.MAX_VALUE) near++;
        }
        return "tiles ahead: " + begun.size() + " of " + atOnce + " being made, " + due + " waited for, " + near + " to come, " + spare.size() + " made that no chunk has come to";
    }
}
