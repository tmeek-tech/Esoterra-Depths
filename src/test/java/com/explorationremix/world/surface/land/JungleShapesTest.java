package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The jungles' shapes (biome overhaul, Phase 5, 0.44.0), which every chunk works out for its own columns: the Fern
 * Gullies' streams ({@link GullyField}) never stand under the sea or open at a side, fall in the hills and on low ground
 * alike, and lie at the foot of steep walls; a crag of the Veridium Crags ({@link CragShape}) is a group of leaning fins
 * with overhangs and no level top, inside the reach the chunks look for it in.
 */
class JungleShapesTest {
    private static final int SEA = 62, N = 160;

    /** Rolling ground, {@code hill} blocks up and down round {@code base}. */
    private static GullyField field(long seed, double base, double hill) {
        Perlin g = new Perlin(seed * 31);
        return new GullyField(new Perlin(seed), new Perlin(seed + 1), new Perlin(seed + 2), new Perlin(seed + 3), SEA,
                (x, z) -> ground(g, base, hill, x, z));
    }

    private static double ground(Perlin g, double base, double hill, double x, double z) {
        return Math.max(SEA - 3, base + hill * g.noise3(x / 150, 0, z / 150) + 0.12 * hill * g.noise3(x / 40, 5, z / 40));
    }

    @Test
    void theStreamsAreHeldAndFallFromReachToReach() {
        double[][] lands = {{65, 3}, {68, 8}, {95, 40}};
        int beds = 0, falls = 0, steep = 0, open = 0;
        for (double[] land : lands) {
            for (long seed = 1; seed <= 4; seed++) {
                GullyField f = field(seed, land[0], land[1]);
                Perlin g = new Perlin(seed * 31);
                GullyField.Column[][] c = new GullyField.Column[N][N];
                int[][] top = new int[N][N];
                for (int x = 0; x < N; x++) {
                    for (int z = 0; z < N; z++) {
                        int h = (int) Math.round(ground(g, land[0], land[1], x, z));
                        c[x][z] = f.column(x, z, 1);
                        top[x][z] = c[x][z].top(h);
                        // shaped twice, by a neighbour's run or not, it stays as it is
                        assertEquals(top[x][z], c[x][z].top(top[x][z]));
                        assertTrue(c[x][z].water() >= SEA, "water under the sea at " + x + " " + z);
                    }
                }
                for (int x = 1; x < N - 1; x++) {
                    for (int z = 1; z < N - 1; z++) {
                        if (!c[x][z].bed()) continue;
                        beds++;
                        assertTrue(top[x][z] < c[x][z].water(), "a dry bed at " + x + " " + z);
                        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                        for (int[] d : sides) {
                            GullyField.Column o = c[x + d[0]][z + d[1]];
                            if (o.bed()) {
                                if (o.water() < c[x][z].water()) falls++;
                            } else if (top[x + d[0]][z + d[1]] < c[x][z].water()) open++;
                        }
                        // six to twelve blocks from the water the wall has climbed well over it on most of its length
                        int high = 0;
                        for (int[] d : sides) for (int k = 5; k <= 12; k++) {
                            int a = x + k * d[0], b = z + k * d[1];
                            if (a >= 0 && b >= 0 && a < N && b < N) high = Math.max(high, top[a][b] - c[x][z].water());
                        }
                        if (high >= 6) steep++;
                    }
                }
            }
        }
        System.out.printf("gullies: %d bed columns, %d fall edges, %d open sides, %.0f%% under walls of six blocks or more%n", beds, falls, open, 100.0 * steep / beds);
        assertTrue(beds > 6000, "few streams: " + beds);
        assertTrue(falls > 60, "few falls: " + falls);
        // a side stands open only beside the step from one reach to the next, where FernGullyFeature closes it
        assertTrue(open < beds / 100, open + " open sides on " + beds + " columns");
        assertTrue(steep > 0.7 * beds, "low walls: " + steep + " of " + beds);
    }

    @Test
    void aRavineEndsInsideItsLand() {
        // toward the land's border the shaping fades to nothing: no wall of earth or cut along it
        GullyField f = field(3, 80, 20);
        for (int x = 0; x < N; x++) {
            for (int z = 0; z < N; z += 3) {
                GullyField.Column c = f.column(x, z, 0);
                int h = (int) Math.round(ground(new Perlin(93), 80, 20, x, z));
                assertEquals(h, c.top(h), 1);
                assertFalse(c.bed());
            }
        }
    }

    @Test
    void theNearestStreamIsNearestFromEverySide() {
        Perlin path = new Perlin(5), bend = new Perlin(6);
        int near = 0;
        for (int x = -300; x < 300; x += 11) {
            for (int z = -300; z < 300; z += 7) {
                GullyField.Stream s = GullyField.nearest(path, bend, x, z, 26);
                if (s == null) continue;
                near++;
                assertEquals(s.distance(), Math.hypot(x - s.x(), z - s.z()), 1e-6);
                // from the stream's own line it is no way at all
                GullyField.Stream on = GullyField.nearest(path, bend, s.x(), s.z(), 26);
                assertNotNull(on);
                assertTrue(on.distance() < 3, "off its own line by " + on.distance());
            }
        }
        assertTrue(near > 1000, "few columns near a stream: " + near);
    }

    @Test
    void aCragLeansOverhangsAndEndsInNoLevelTop() {
        Perlin strike = new Perlin(99);
        int hung = 0;
        double tallest = 0;
        for (int k = 0; k < 30; k++) {
            CragShape c = new CragShape(k * 7919L + 13, 0, 0, strike, (x, z) -> 70);
            int blocks = 0, top = 0, over = 0, far = 0;
            int[] layer = new int[80];
            for (int x = -40; x <= 40; x++) {
                for (int z = -40; z <= 40; z++) {
                    boolean gap = false;
                    for (int y = c.top; y >= 70; y--) {
                        boolean rock = c.rock(x, y, z);
                        if (!rock) gap = true;
                        else {
                            blocks++;
                            layer[y - 70]++;
                            top = Math.max(top, y);
                            far = Math.max(far, Math.max(Math.abs(x), Math.abs(z)));
                            if (gap && y > 74 && !c.rock(x, y - 1, z)) over++;
                        }
                    }
                }
            }
            assertTrue(far <= CragShape.REACH, "crag " + k + " reaches " + far);
            assertTrue(top - 70 >= 16 && top - 70 <= 48, "crag " + k + " is " + (top - 70) + " high");
            assertTrue(blocks > 700 && blocks < 9000, "crag " + k + " has " + blocks + " blocks");
            // its highest layers are a crest, not a table
            assertTrue(layer[top - 70] <= 14 && layer[top - 71] <= 28, "crag " + k + " has a level top: " + layer[top - 70] + ", " + layer[top - 71]);
            if (over > 12) hung++;
            tallest = Math.max(tallest, top - 70);
        }
        assertTrue(hung > 20, "few crags overhang: " + hung);
        assertTrue(tallest > 27, "none stands over the trees: " + tallest);
    }

    @Test
    void everyChunkSeesTheSameCrag() {
        CragShape a = CragShape.of(8675309L, 3, -4, new Perlin(1), (x, z) -> 70 + x / 40), b = CragShape.of(8675309L, 3, -4, new Perlin(1), (x, z) -> 70 + x / 40);
        if (a == null) {
            assertNull(b);
            return;
        }
        for (int d = -20; d <= 20; d++) for (int y = 60; y < 110; y++) assertEquals(a.rock((int) a.x + d, y, (int) a.z + d / 2), b.rock((int) b.x + d, y, (int) b.z + d / 2));
    }
}
