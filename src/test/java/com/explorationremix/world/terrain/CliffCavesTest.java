package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the mountains' ways into the caves ({@link CliffCaves}, 0.45.9, Taran: "Can you build all three of those cave
 * entrance ideas please?") in made-up crags:
 * <ul>
 *     <li>cliffs have them, and other lands don't;</li>
 *     <li>each is walked into from the open land before it and on to a tunnel of the warrens, step by step: no dead end;</li>
 *     <li>nothing hangs free in or before one, not its arch or its brow;</li>
 *     <li>but for the arches nothing is set on the land: a way in is only cut into its hill (0.48.9);</li>
 *     <li>all of it lies inside the heights the shapes give out ({@link UpperShapes#top}), so no chunk leaves any of it out;</li>
 *     <li>the same answers on every thread, whichever column is asked first.</li>
 * </ul>
 */
class CliffCavesTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, HALF = 440;

    /**
     * Ridges some 300 blocks apart: shelves and cliffs 24 to 60 blocks high between them, snowy north of z 0, with the pack's
     * caves as tubes far under. What the shapes are told of the ground lies up to 4 blocks under it, as in the game.
     */
    static final class Crags implements Overhead {
        static int ground(int x, int z) {
            double bend = x + 22 * Math.sin(z / 61.0) + 9 * Math.sin(z / 19.0);
            double t = UpperShapes.smooth((Math.sin(bend / 48.0) + 0.24) / 0.48);
            return 118 + (int) Math.round((42 + 18 * Math.sin(z / 83.0)) * t + 3 * Math.sin(x / 23.0 + z / 31.0) + 1.5 * Math.cos(z / 9.0));
        }

        @Override
        public Surface at(int x, int z) {
            int told = ground(x, z) - Math.floorMod((x >> 2) * 7 + (z >> 2) * 3, 5);
            return new Surface(told, RootKind.NONE, false, true, Cover.MOUNTAIN, z < 0, false);
        }

        @Override
        public double packDensity(int x, int y, int z) {
            int g = ground(x, z);
            if (y > g) return -1;
            double tube = Math.hypot(z - Math.round(z / 90.0) * 90.0, y - (52 + 6 * Math.sin(x / 37.0))) - 3.5;
            return Math.max(-1, Math.min(1, Math.min(tube, g + 0.5 - y) / 6.0));
        }
    }

    private static final Crags LAND = new Crags();

    private static UpperShapes shapes(long seed) { return new UpperShapes(seed, PACK_FLOOR, LAND, null, LAND::packDensity); }

    private static List<CliffCaves.Cave> caves(UpperShapes s) {
        List<CliffCaves.Cave> all = s.cliffs.around(0, 0, HALF);
        assertTrue(all.size() >= 12, "only " + all.size() + " caves in " + 2 * HALF + " blocks of cliffs");
        return all;
    }

    /** Whether rock fills a block in the end, as the game merges the shapes with the pack's ground. */
    static boolean rock(UpperShapes s, int x, int y, int z) { return rock(s, x, y, z, LAND); }

    static boolean rock(UpperShapes s, int x, int y, int z, Overhead land) {
        return (land.packDensity(x, y, z) > 0 || s.seals(x, y, z) || s.rim(x, y, z) || s.pitSeal(x, y, z)) && s.carve(x, y, z) >= 0;
    }

    @Test
    void onlyCliffsHaveThem() {
        int warm = 0, cold = 0, arches = 0, fallen = 0;
        for (long seed : SEEDS) for (CliffCaves.Cave k : caves(shapes(seed))) {
            if (k.cold) cold++;
            else warm++;
            if (k.arch != null) arches++;
            if (k.shaft != null) fallen++;
            assertEquals(k.cold, k.z < 0, "a cave's cold is its land's");
            int here = Crags.ground((int) Math.floor(k.x), (int) Math.floor(k.z)), in = Crags.ground((int) Math.floor(k.x + 12 * k.ix), (int) Math.floor(k.z + 12 * k.iz));
            assertTrue(Math.abs(k.floor - 1 - here) <= 2, "its floor " + k.floor + " is not the ground's " + here);
            assertTrue(in >= here + 9, "no cliff over it: " + here + " to " + in);
        }
        System.out.printf("%d caves in warm cliffs, %d in cold ones, %d with an arch, %d with a fallen roof%n", warm, cold, arches, fallen);
        assertTrue(warm > 4 && cold > 4 && arches > 2 && fallen > 0);
        // woods, plains, deserts and the like open in their own ways
        UpperShapes low = new UpperShapes(SEEDS[0], PACK_FLOOR, new EntrancesTest.World());
        assertEquals(0, low.cliffs.around(0, 0, HALF).size());
    }

    @Test
    void eachIsWalkedIntoAndOnToATunnel() {
        int all = 0;
        List<String> bad = new ArrayList<>();
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed);
            for (CliffCaves.Cave k : caves(s)) {
                all++;
                String why = walk(s, k);
                if (why != null) bad.add(String.format("mouth %.0f %.0f %.0f %s", k.x, k.floor, k.z, why));
            }
        }
        System.out.printf("%d caves walked, %d not: %s%n", all, bad.size(), bad);
        assertEquals(List.of(), bad);
    }

    /** Walks from a mouth both ways in steps of a block up or four down: null if that leads to open land and to the tunnel. */
    static String walk(UpperShapes s, CliffCaves.Cave k) { return walk(s, k, LAND); }

    static String walk(UpperShapes s, CliffCaves.Cave k, Overhead land) {
        Map<Long, Boolean> known = new HashMap<>();
        java.util.function.LongPredicate rock = p -> known.computeIfAbsent(p, q -> rock(s, x(q), y(q), z(q), land));
        int mx = (int) Math.floor(k.x), mz = (int) Math.floor(k.z), my = (int) k.floor;
        ArrayDeque<Long> todo = new ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        for (int d = 3; d >= -3 && todo.isEmpty(); d--) if (stands(rock, mx, my + d, mz)) todo.add(at(mx, my + d, mz));
        if (todo.isEmpty()) return "has no footing";
        seen.add(todo.peek());
        boolean out = false, in = false;
        int e = k.n - 1;
        while (!todo.isEmpty() && !(out && in) && seen.size() < 60000) {
            long p = todo.poll();
            int x = x(p), y = y(p), z = z(p);
            out |= (x + 0.5 - k.x) * k.ix + (z + 0.5 - k.z) * k.iz < -20;
            // its own end lies on the tunnel's middle line; a room of the tunnel's may open into it before that
            in |= Math.hypot(x + 0.5 - k.px[e], z + 0.5 - k.pz[e]) < 3.5 && Math.abs(y - k.fl[e]) < 3 || Math.hypot(x + 0.5 - k.x, z + 0.5 - k.z) > 16 && inTunnel(s, x, y, z);
            for (int h = 0; h < 4; h++) {
                int nx = x + (h == 0 ? 1 : h == 1 ? -1 : 0), nz = z + (h == 2 ? 1 : h == 3 ? -1 : 0);
                for (int dy = 1; dy >= -4; dy--) {
                    if (!stands(rock, nx, y + dy, nz)) continue;
                    if (dy == 1 && rock.test(at(x, y + 2, z))) continue;
                    boolean clear = true;
                    for (int up = y + dy + 2; up <= y + 1; up++) clear &= !rock.test(at(nx, up, nz));
                    if (!clear) continue;
                    long n = at(nx, y + dy, nz);
                    if (seen.add(n)) todo.add(n);
                    break;
                }
            }
        }
        return out ? in ? null : "leads to no tunnel" : "is not reached from outside";
    }

    private static boolean inTunnel(UpperShapes s, int x, int y, int z) {
        UpperShapes.Col c = s.column(x, z);
        for (int i = 0; i < 2; i++) if (c.wOn[i] && c.wLine[i] < c.wHw[i] - 0.5 && Math.abs(y + 0.5 - c.wYc[i]) < c.wHh[i]) return true;
        return false;
    }

    private static boolean stands(java.util.function.LongPredicate rock, int x, int y, int z) {
        return !rock.test(at(x, y, z)) && !rock.test(at(x, y + 1, z)) && rock.test(at(x, y - 1, z));
    }

    private static long at(int x, int y, int z) { return (x + 32768L) << 40 | (z + 32768L) << 16 | (y + 1024L); }

    private static int x(long p) { return (int) (p >> 40) - 32768; }

    private static int z(long p) { return (int) (p >> 16 & 0xFFFFFF) - 32768; }

    private static int y(long p) { return (int) (p & 0xFFFF) - 1024; }

    @Test
    void nothingHangsFree() {
        int boxes = 0, loose = 0, added = 0;
        String first = null;
        UpperShapes s = shapes(SEEDS[0]);
        for (CliffCaves.Cave k : caves(s)) {
            boxes++;
            int n = 48, h = 36, x0 = (int) Math.floor(k.x + 3 * k.ix) - n / 2, z0 = (int) Math.floor(k.z + 3 * k.iz) - n / 2, y0 = (int) k.floor - 8;
            boolean[] solid = new boolean[n * n * h], held = new boolean[n * n * h];
            ArrayDeque<Integer> q = new ArrayDeque<>();
            for (int v = 0; v < solid.length; v++) {
                int i = v % n, l = v / n % n, j = v / n / n;
                solid[v] = rock(s, x0 + i, y0 + j, z0 + l);
                if (solid[v] && LAND.packDensity(x0 + i, y0 + j, z0 + l) <= 0) added++;
                if (solid[v] && (i == 0 || l == 0 || j == 0 || i == n - 1 || l == n - 1)) {
                    held[v] = true;
                    q.add(v);
                }
            }
            while (!q.isEmpty()) {
                int v = q.poll(), i = v % n, l = v / n % n, j = v / n / n;
                for (int d = 0; d < 6; d++) {
                    int ii = i + (d == 0 ? 1 : d == 1 ? -1 : 0), ll = l + (d == 2 ? 1 : d == 3 ? -1 : 0), jj = j + (d == 4 ? 1 : d == 5 ? -1 : 0);
                    if (ii < 0 || ll < 0 || jj < 0 || ii >= n || ll >= n || jj >= h) continue;
                    int w = (jj * n + ll) * n + ii;
                    if (solid[w] && !held[w]) {
                        held[w] = true;
                        q.add(w);
                    }
                }
            }
            for (int v = 0; v < solid.length; v++) if (solid[v] && !held[v]) {
                loose++;
                if (first == null) first = (x0 + v % n) + " " + (y0 + v / n / n) + " " + (z0 + v / n % n) + " at the mouth " + (int) k.x + " " + (int) k.floor + " " + (int) k.z;
            }
        }
        System.out.printf("%d mouths, %d blocks of arches, %d blocks hang free (first: %s)%n", boxes, added, loose, first);
        assertTrue(added > 1000, "only " + added);
        // a pebble now and then, which the caves' dressing takes away in the game
        assertTrue(loose <= boxes, loose + " blocks, the first " + first);
    }

    /**
     * 0.48.9, Taran: "they still look like placed features rather than part of the landscape". Cones of rubble and a raised frame of
     * rock stood before the mouths until then. A cave with no arch leaves every block of air round its mouth as it was, its hollow
     * opens toward the land before it, and the ground of the hollow runs out into that land without a step.
     */
    @Test
    void aMouthIsOnlyCutIntoItsHill() {
        int looked = 0, hollows = 0;
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed);
            for (CliffCaves.Cave k : caves(s)) {
                if (k.arch != null) continue;
                looked++;
                int cut = 0, mx = (int) Math.floor(k.x), mz = (int) Math.floor(k.z);
                for (int x = mx - 26; x <= mx + 26; x++) for (int z = mz - 26; z <= mz + 26; z++) {
                    int g = Crags.ground(x, z);
                    for (int y = g + 1; y < g + 24; y++) assertFalse(rock(s, x, y, z), "rock over the ground at " + x + " " + y + " " + z + " by the mouth " + mx + " " + mz);
                    if (!rock(s, x, g, z) && s.cliffAt(x, z) != null) cut++;
                }
                if (cut > 20) hollows++;
                // down its middle, from under the brow out to the land
                int last = Integer.MIN_VALUE;
                for (int u = 0; u >= -18; u--) {
                    int x = (int) Math.floor(k.atX(u, 0)), z = (int) Math.floor(k.atZ(u, 0)), y = Crags.ground(x, z);
                    while (!rock(s, x, y, z)) y--;
                    if (last != Integer.MIN_VALUE) assertTrue(Math.abs(y - last) <= 3, "a step of " + (y - last) + " at " + x + " " + z + " before the mouth " + mx + " " + mz);
                    last = y;
                }
            }
        }
        System.out.printf("%d mouths without an arch, %d in a hollow%n", looked, hollows);
        assertTrue(looked > 20 && hollows > looked / 2, looked + " looked at, " + hollows + " in a hollow");
    }

    @Test
    void allOfItLiesInsideItsHeights() {
        UpperShapes s = shapes(SEEDS[0]);
        int columns = 0;
        for (CliffCaves.Cave k : caves(s))
            for (int x = k.x0 - 2; x <= k.x1 + 2; x += 2) for (int z = k.z0 - 2; z <= k.z1 + 2; z += 2) {
                int top = s.top(x, z);
                if (s.cliffAt(x, z) != null) columns++;
                for (int y = top + 1; y < top + 26; y++) {
                    assertFalse(s.added(x, y, z), "rock over the top " + top + " at " + x + " " + y + " " + z);
                    assertTrue(s.carve(x, y, z) >= 0 || LAND.packDensity(x, y, z) <= 0, "a cut over the top " + top + " at " + x + " " + y + " " + z);
                }
            }
        assertTrue(columns > 5000, "only " + columns);
    }

    @Test
    void theSameOnEveryThread() {
        UpperShapes one = shapes(SEEDS[1]), many = shapes(SEEDS[1]);
        List<int[]> spots = new ArrayList<>();
        for (CliffCaves.Cave k : caves(one)) for (int x = k.x0; x <= k.x1; x += 5) for (int z = k.z0; z <= k.z1; z += 5) spots.add(new int[]{x, z, (int) k.floor});
        double[] want = spots.stream().mapToDouble(p -> column(one, p)).toArray(), got = new double[want.length];
        List<Integer> order = new ArrayList<>(IntStream.range(0, want.length).boxed().toList());
        Collections.shuffle(order, new Random(7));
        order.parallelStream().forEach(i -> got[i] = column(many, spots.get(i)));
        assertArrayEquals(want, got, 0);
        assertTrue(IntStream.range(0, want.length).filter(i -> want[i] != want[0]).count() > want.length / 4, "nothing but one value");
    }

    /** What the shapes make of a column round a mouth's height, as one number. */
    private static double column(UpperShapes s, int[] p) {
        double sum = s.openingOut(p[0], p[1]);
        for (int y = p[2] - 8; y < p[2] + 24; y += 3) sum = 1.7 * sum % 1e6 + Math.min(64, s.carve(p[0], y, p[1])) + (s.added(p[0], y, p[1]) ? 13 : 0);
        return sum;
    }
}
