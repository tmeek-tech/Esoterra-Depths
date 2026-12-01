package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Perlin;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The lava pools' own outlines (0.30.1, {@link PoolShape}; Taran, 1 Dec 2026: "Can you fix all the lava pools in the
 * lower Galleries having the same shape?"). Until then every pool of a feature was the disc of its radius, on a flat
 * floor always the same square with a one-block nub mid-side. Measured 1 Dec 2026 over 2000 seeds of the Galleries'
 * sizes (2 to 9) on a flat floor: 1827 different outlines, and every one of the 1258 with 25 blocks or more its own
 * (only puddles repeat); lava 77.8 blocks on average, 37 % under 25 and 26 % over 120, the largest 320 (the old disc:
 * 53, every one); the farthest cell 14.2 from the origin. On the rough test floors 1435 of the 2000 settle off their
 * try. The Wasteland's sizes (2 to 5): 32.6 blocks on average, the largest 125; the Ash Hollows' (2 to 3): 15.3, 35.
 */
class PoolShapeTest {
    static final int LEAST = 2, MOST = 9, N = 2000;

    /** A pool laid on a flat floor: every cell floor. */
    static PoolShape.Layout flat(PoolShape s) { return s.lay((dx, dz) -> true); }

    static String key(PoolShape.Layout l) {
        StringBuilder b = new StringBuilder();
        int side = 2 * l.r + 1;
        for (int i = 0; i < side * side; i++) b.append(l.fluid[i] ? '#' : '.');
        return l.r + ":" + b;
    }

    /** The old stamp, kept as the disc outline: radius 5 on a flat floor lays a 7 x 7 square with a nub mid-side. */
    @Test
    void theDiscIsTheOldStamp() {
        PoolShape d = PoolShape.disc(5);
        int n = 0;
        for (int dz = -5; dz <= 5; dz++)
            for (int dx = -5; dx <= 5; dx++) {
                // the old interior: a cell whose four sides are in the disc
                boolean in = d.in(dx, dz) && d.in(dx + 1, dz) && d.in(dx - 1, dz) && d.in(dx, dz + 1) && d.in(dx, dz - 1);
                if (in) n++;
            }
        assertEquals(53, n, "the old radius-5 pool");
    }

    /**
     * No two pools alike but puddles (a 2 x 3 puddle is a 2 x 3 puddle): every pool of 25 blocks or more has its own
     * outline; and the same seed draws the same pool.
     */
    @Test
    void everyPoolItsOwnShape() {
        Set<String> seen = new HashSet<>(), seenBig = new HashSet<>();
        int big = 0;
        for (int i = 0; i < N; i++) {
            PoolShape.Layout l = flat(PoolShape.organic(seed(i), LEAST, MOST));
            String k = key(l);
            seen.add(k);
            if (l.fluids < 25) continue;
            big++;
            seenBig.add(k);
        }
        System.out.printf(Locale.ROOT, "PoolShapeTest: %d different outlines of %d; of the %d with 25 blocks or more, %d different%n", seen.size(), N, big, seenBig.size());
        assertEquals(big, seenBig.size(), "pools of 25 blocks or more alike");
        assertTrue(seen.size() >= N * 0.85, "outlines alike: " + (N - seen.size()) + " of " + N);
        for (int i = 0; i < 50; i++) assertEquals(key(flat(PoolShape.organic(seed(i), LEAST, MOST))), key(flat(PoolShape.organic(seed(i), LEAST, MOST))));
    }

    /**
     * Sizes from puddles to big pools, about as much lava as before per try: the Galleries' pools on a flat floor hold
     * 60 to 100 blocks on average (the old disc 53, at one try in 3 chunks; now one in 4), a quarter to a half of them
     * under 25 blocks and 15 to 40 % over 120, the biggest over 200.
     */
    @Test
    void sizesRunFromPuddlesToBigPools() {
        int small = 0, big = 0, most = 0;
        long sum = 0;
        int flows = 0, puddles = 0, islands = 0;
        for (int i = 0; i < N; i++) {
            PoolShape s = PoolShape.organic(seed(i), LEAST, MOST);
            int n = flat(s).fluids;
            sum += n;
            if (n < 25) small++;
            if (n > 120) big++;
            most = Math.max(most, n);
            if (s.puddles > 0) puddles++;
            if (s.islands > 0) islands++;
            if (s.lobes > 1) flows++;
        }
        double mean = (double) sum / N;
        System.out.printf(Locale.ROOT, "PoolShapeTest sizes: mean %.1f, %.1f %% under 25, %.1f %% over 120, largest %d; %d with more lobes, %d with puddles, %d with islands%n",
                mean, 100.0 * small / N, 100.0 * big / N, most, flows, puddles, islands);
        assertTrue(mean >= 60 && mean <= 100, "mean lava " + mean);
        assertTrue(small >= N / 4 && small <= N / 2, "puddles: " + small);
        assertTrue(big >= N * 0.15 && big <= N * 0.4, "big pools: " + big);
        assertTrue(most > 200, "largest " + most);
        assertTrue(puddles > N / 10 && islands > N / 50, "puddles " + puddles + ", islands " + islands);
    }

    /**
     * No nub, spur or speck: on any floor every block of the lava has two of its four sides lava or more, and every
     * island in it is ISLAND_LEAST cells or more.
     */
    @Test
    void noNubsSpursOrSpecks() {
        for (int i = 0; i < N; i++) {
            PoolShape s = PoolShape.organic(seed(i), LEAST, MOST);
            for (PoolShape.Layout l : new PoolShape.Layout[]{flat(s), s.lay(floor(i))}) {
                int side = 2 * l.r + 1;
                for (int z = 0; z < side; z++)
                    for (int x = 0; x < side; x++) {
                        if (!l.fluid[z * side + x]) continue;
                        int n = 0;
                        if (x > 0 && l.fluid[z * side + x - 1]) n++;
                        if (x < side - 1 && l.fluid[z * side + x + 1]) n++;
                        if (z > 0 && l.fluid[(z - 1) * side + x]) n++;
                        if (z < side - 1 && l.fluid[(z + 1) * side + x]) n++;
                        assertTrue(n >= 2, "a spur at " + (x - l.r) + ", " + (z - l.r) + " of seed " + i);
                    }
            }
            // islands of the outline itself
            int side = 2 * s.reach + 1;
            boolean[] seen = new boolean[side * side];
            for (int z = 0; z < side; z++)
                for (int x = 0; x < side; x++) {
                    if (s.in(x - s.reach, z - s.reach) || seen[z * side + x]) continue;
                    int[] q = new int[side * side];
                    int head = 0, tail = 0;
                    boolean border = false;
                    q[tail++] = z * side + x;
                    seen[z * side + x] = true;
                    while (head < tail) {
                        int c = q[head++], cx = c % side, cz = c / side;
                        if (cx == 0 || cz == 0 || cx == side - 1 || cz == side - 1) border = true;
                        int[][] st = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                        for (int[] d : st) {
                            int nx = cx + d[0], nz = cz + d[1];
                            if (nx < 0 || nz < 0 || nx >= side || nz >= side) continue;
                            int j = nz * side + nx;
                            if (seen[j] || s.in(nx - s.reach, nz - s.reach)) continue;
                            seen[j] = true;
                            q[tail++] = j;
                        }
                    }
                    assertTrue(border || tail >= PoolShape.ISLAND_LEAST, "an island of " + tail + " in seed " + i);
                }
        }
    }

    /**
     * Held on any floor: every block of the lava lies in the outline, settled at most SETTLE columns off the try (on an
     * open floor not at all), on floor reached from the origin, with floor or lava on its four sides, and all of those
     * not lava are its rim; no lava where the floor is not.
     */
    @Test
    void heldOnAnyFloor() {
        int settled = 0;
        for (int i = 0; i < N; i++) {
            PoolShape s = PoolShape.organic(seed(i), LEAST, MOST);
            PoolShape.Layout open = flat(s);
            assertTrue(open.sx == 0 && open.sz == 0, "settled on an open floor, seed " + i);
            PoolShape.Floor f = floor(i);
            PoolShape.Layout l = s.lay(f);
            assertTrue(Math.abs(l.sx) <= PoolShape.SETTLE && Math.abs(l.sz) <= PoolShape.SETTLE);
            if (l.sx != 0 || l.sz != 0) settled++;
            int side = 2 * l.r + 1;
            for (int z = 1; z < side - 1; z++)
                for (int x = 1; x < side - 1; x++) {
                    int c = z * side + x;
                    if (!l.fluid[c]) continue;
                    int dx = x - l.r, dz = z - l.r;
                    assertTrue(s.in(dx - l.sx, dz - l.sz) && f.at(dx, dz), "lava off the outline or the floor, seed " + i);
                    assertEquals(PoolShape.Layout.POOL, l.cell[c]);
                    int[] sides = {c - 1, c + 1, c - side, c + side};
                    for (int j : sides) {
                        int sx = j % side - l.r, sz = j / side - l.r;
                        assertTrue(f.at(sx, sz), "lava beside no floor at " + sx + ", " + sz + ", seed " + i);
                        assertEquals(PoolShape.Layout.POOL, l.cell[j], "lava beside floor left bare, seed " + i);
                    }
                }
            // nothing on the square's edge
            for (int k = 0; k < side; k++)
                assertTrue(!l.fluid[k] && !l.fluid[(side - 1) * side + k] && !l.fluid[k * side] && !l.fluid[k * side + side - 1]);
        }
        System.out.printf(Locale.ROOT, "PoolShapeTest: %d of %d pools settled off their try on a rough floor%n", settled, N);
    }

    /**
     * Every pool reads and sets blocks within MAX_REACH + 1 = 16 columns of its origin, so in the chunks next to its
     * own, which a feature may write.
     */
    @Test
    void staysInTheChunksNextToItsOwn() {
        double far = 0;
        for (int i = 0; i < N; i++) {
            PoolShape s = PoolShape.organic(seed(i), LEAST, MOST);
            assertTrue(s.reach <= PoolShape.MAX_REACH, "reach " + s.reach);
            assertTrue(flat(s).r <= 16 && s.lay(floor(i)).r <= 16);
            far = Math.max(far, s.extent);
        }
        System.out.printf(Locale.ROOT, "PoolShapeTest: the farthest cell %.1f from its origin%n", far);
    }

    /** The Wasteland's and the Ash Hollows' smaller ranges: smaller pools, still each its own. */
    @Test
    void smallerRanges() {
        for (int[] r : new int[][]{{2, 5}, {2, 3}}) {
            Set<String> seen = new HashSet<>();
            long sum = 0;
            int most = 0;
            for (int i = 0; i < N; i++) {
                PoolShape.Layout l = flat(PoolShape.organic(seed(i), r[0], r[1]));
                seen.add(key(l));
                sum += l.fluids;
                most = Math.max(most, l.fluids);
                assertTrue(l.fluids >= 4, "no pool for seed " + i + " in " + r[0] + ".." + r[1]);
            }
            System.out.printf(Locale.ROOT, "PoolShapeTest %d..%d: mean %.1f, largest %d, %d different%n", r[0], r[1], (double) sum / N, most, seen.size());
            assertTrue(most <= (r[1] == 3 ? 60 : 160), "largest " + most);
            assertTrue(seen.size() >= N / 4, "too few outlines: " + seen.size());
        }
    }

    static long seed(int i) { return 0x5EEDL * 31 + i * 0x9E3779B97F4A7C15L; }

    /**
     * A floor with steps, walls and holes: a noise field's high ground is no floor (about a third of the cells), so
     * pools meet edges of every shape.
     */
    static PoolShape.Floor floor(int i) {
        Perlin p = new Perlin(seed(i) ^ 0xF100L);
        return (dx, dz) -> p.noise2(dx / 7.0, dz / 7.0) < 0.25 || dx == 0 && dz == 0;
    }
}
