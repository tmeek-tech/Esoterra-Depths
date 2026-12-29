package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.ElementDecor.What;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Pitchblende Hollows in the Ash Hollows, the Wasteland's refuge (0.48.6; Taran, 2026-12-29: "Can you please move the
 * Pitchblende Hollow to the Ash Hollows in the wasteland?"; 0.48.7: "every ash hollow is guaranteed one reactor pool"): one
 * in every patch of ash, clear of the layers over it and under it, walked into from the refuge's tunnels, lined with uranium's ore, its pool held by rock with
 * the reactor under it.
 */
class PitchblendeHollowTest {
    private static Terrain t;
    private static final List<PitchblendeHollow> HOLLOWS = new ArrayList<>();
    private static final List<CaveBox> BOXES = new ArrayList<>();

    @BeforeAll
    static void layThem() {
        t = new Terrain(TerrainSettings.defaults(), -64, 12345L);
        for (int cx = 0; HOLLOWS.size() < 4; cx++) {
            PitchblendeHollow h = t.wasteland.hollow(cx, 0);
            if (h == null) continue;
            HOLLOWS.add(h);
            int r = (int) Math.ceil(h.R()) + 12, x0 = Math.floorDiv((int) h.x - r, 16) * 16, z0 = Math.floorDiv((int) h.z - r, 16) * 16;
            int nx = Math.floorDiv((int) h.x + r, 16) * 16 + 16 - x0, nz = Math.floorDiv((int) h.z + r, 16) * 16 + 16 - z0;
            BOXES.add(new CaveBox(t, x0, h.lakeRow - 18, z0, nx, (int) h.h + 36, nz).decorate(false));
        }
    }

    @Test
    void everyCellHoldsOneInTheAshClearOfTheLayersRound() {
        int cells = 0, found = 0;
        for (long seed : new long[]{1, 2, 8004}) {
            Terrain w = new Terrain(TerrainSettings.defaults(), -64, seed);
            WastelandField f = w.wasteland;
            for (int cx = -4; cx < 4; cx++) for (int cz = -4; cz < 4; cz++) {
                cells++;
                PitchblendeHollow h = f.hollow(cx, cz);
                if (h == null) continue;
                found++;
                double r = h.R() + PitchblendeHollow.PAD;
                int n = PitchblendeHollow.CELL;
                assertTrue(h.x - r >= cx * n && h.x + r <= cx * n + n && h.z - r >= cz * n && h.z + r <= cz * n + n, h + " leaves its cell");
                assertTrue(f.ash((int) h.x, (int) h.z) >= 0.5, h + " outside the ash");
                // the Galleries' join under it, and over it the slab where the Gardens' vents lead out (GardensExits)
                assertTrue(!w.join.inBand(h.low()), h + " reaches the Galleries' rows");
                assertTrue(h.lakeRow + h.h + 3 < w.shape.bottom(Terrain.GARDENS) - GardensExits.E_OFF, h + " reaches the vents' ways down");
                assertTrue(h.h >= 13 && h.rx >= 19, h + " is small");
            }
        }
        assertTrue(found >= 0.98 * cells, found + " hollows in " + cells + " cells");
    }

    /**
     * Every patch of ash has one hollow in it, no more and no fewer, with ash all round the hollow's walls, and the patches
     * are of a size to walk about in.
     */
    @Test
    void everyPatchOfAshHasOnePool() {
        int step = 3, m = 1000, patches = 0;
        for (long seed : new long[]{1, 2, 8004}) {
            WastelandField f = new Terrain(TerrainSettings.defaults(), -64, seed).wasteland;
            boolean[] ash = new boolean[m * m];
            for (int i = 0; i < m; i++) for (int j = 0; j < m; j++) ash[i * m + j] = f.ash((i - m / 2) * step, (j - m / 2) * step) >= 0.5;
            for (int q = 0; q < m * m; q++) {
                if (!ash[q]) continue;
                java.util.ArrayDeque<Integer> open = new java.util.ArrayDeque<>(List.of(q));
                ash[q] = false;
                java.util.Set<PitchblendeHollow> in = new java.util.HashSet<>();
                int size = 0;
                boolean cut = false;
                while (!open.isEmpty()) {
                    int p = open.poll(), i = p / m, j = p % m, x = (i - m / 2) * step, z = (j - m / 2) * step;
                    size += step * step;
                    PitchblendeHollow h = f.hollowNear(x, z);
                    if (h != null && h.e(x, z) < h.lakeE) in.add(h);
                    if (i == 0 || j == 0 || i == m - 1 || j == m - 1) { cut = true; continue; }
                    for (int n : new int[]{p - 1, p + 1, p - m, p + m}) if (ash[n]) { ash[n] = false; open.add(n); }
                }
                if (cut) continue;
                patches++;
                String at = "the ash at " + (q / m - m / 2) * step + " " + (q % m - m / 2) * step + ", seed " + seed + ", " + size + " blocks big";
                assertEquals(1, in.size(), at + ", has pools: " + in);
                assertTrue(size > 6000 && size < 45000, at);
                PitchblendeHollow h = in.iterator().next();
                for (int n = 0; n < 64; n++) {
                    int x = (int) Math.floor(h.x + (h.rx * 1.13 + 6) * Math.cos(n * Math.PI / 32)), z = (int) Math.floor(h.z + (h.rx * 1.13 + 6) * Math.sin(n * Math.PI / 32));
                    assertTrue(f.ash(x, z) >= 0.5, h + " has no ash at its wall, " + x + " " + z);
                }
            }
        }
        assertTrue(patches > 60, patches + " patches");
    }

    /** No ember urchin comes into the refuge, and its hollow is a part of it. */
    @Test
    void itIsPartOfTheRefuge() {
        PitchblendeHollow h = HOLLOWS.get(0);
        assertTrue(t.wasteland.refuge((int) h.x, h.lakeRow + 2, (int) h.z));
        assertEquals(DeepBiome.PITCHBLENDE_HOLLOWS, t.wasteland.biome((int) h.x, h.lakeRow + 2, (int) h.z));
        assertEquals(DeepBiome.ASH_HOLLOWS, t.wasteland.biome((int) h.x, h.lakeRow + 60, (int) h.z));
        assertTrue(t.places(DeepBiome.PITCHBLENDE_HOLLOWS, h.x, h.z).get(0).x == h.x);
    }

    @Test
    void itsRockAndItsBiomeAreItsOwn() {
        for (int i = 0; i < BOXES.size(); i++) {
            CaveBox b = BOXES.get(i);
            PitchblendeHollow h = HOLLOWS.get(i);
            int inside = 0, named = 0, faces = 0, ore = 0;
            for (int x = b.v.x0 + 1; x < b.v.x0 + b.v.nx - 1; x++) for (int z = b.v.z0 + 1; z < b.v.z0 + b.v.nz - 1; z++) {
                if (h.e(x, z) >= 1) continue;
                for (int y = b.v.y0 + 1; y < b.v.y0 + b.v.ny - 1; y++) {
                    if (t.wasteland.hollowDepth(x, y, z) > 1) continue;
                    if (b.v.mat(x, y, z) == NoiseVox.AIR) {
                        inside++;
                        if (t.biomeAt(x, y, z) == DeepBiome.PITCHBLENDE_HOLLOWS) named++;
                    } else if (b.v.mat(x, y, z) == NoiseVox.ROCK && (b.v.mat(x, y + 1, z) != NoiseVox.ROCK || b.v.mat(x, y - 1, z) != NoiseVox.ROCK)) {
                        faces++;
                        if (b.rock(x, y, z) == Rock.PITCHBLENDE || b.rock(x, y, z) == Rock.GUMMITE) ore++;
                    }
                }
            }
            assertTrue(inside > 5000 && named == inside, h + ": " + named + " of " + inside + " blocks inside are the biome");
            assertTrue(faces > 500 && ore > 0.25 * faces, h + ": ore on " + ore + " of " + faces + " faces");
        }
    }

    /** The water stays where it is: rock or more water under every block of it and on all four sides. */
    @Test
    void thePoolIsHeldAndTheReactorLiesUnderIt() {
        for (int i = 0; i < BOXES.size(); i++) {
            CaveBox b = BOXES.get(i);
            PitchblendeHollow h = HOLLOWS.get(i);
            int water = 0, deepest = 0;
            for (int x = b.v.x0 + 1; x < b.v.x0 + b.v.nx - 1; x++) for (int z = b.v.z0 + 1; z < b.v.z0 + b.v.nz - 1; z++) {
                int deep = 0;
                for (int y = b.v.y0 + 1; y < b.v.y0 + b.v.ny - 1; y++) {
                    if (b.v.mat(x, y, z) != NoiseVox.WATER) continue;
                    water++;
                    deep++;
                    for (int[] d : new int[][]{{0, -1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}})
                        assertTrue(b.v.mat(x + d[0], y + d[1], z + d[2]) != NoiseVox.AIR, h + ": water runs out at " + x + " " + y + " " + z);
                }
                deepest = Math.max(deepest, deep);
            }
            assertTrue(water > 300 && deepest >= 4, h + ": " + water + " blocks of water, " + deepest + " deep");
            int[] n = new int[1];
            b.each((x, y, z, w, d) -> {
                if (w != What.REACTOR) return;
                n[0]++;
                assertTrue(b.v.mat(x, y + 1, z) == NoiseVox.WATER || b.what(x, y + 1, z) == What.REACTOR && b.v.mat(x, y + 2, z) == NoiseVox.WATER, h + ": a dry reactor block at " + x + " " + y + " " + z);
            });
            assertTrue(n[0] >= 60 && n[0] <= 400, h + ": " + n[0] + " blocks of reactor");
        }
    }

    @Test
    void whatGrowsStandsOnSomething() {
        for (int i = 0; i < BOXES.size(); i++) {
            CaveBox b = BOXES.get(i);
            Map<What, Integer> n = b.count();
            for (What w : new What[]{What.NEEDLES, What.PLATES, What.CRUST, What.CLAY}) assertTrue(n.getOrDefault(w, 0) >= 40, HOLLOWS.get(i) + ": few " + w + " in " + n);
            assertEquals("", b.footless(), HOLLOWS.get(i) + ": growing on nothing");
            // no lump of ore hangs in the air: each touches rock that is not its own
            assertEquals(0, loose(b), HOLLOWS.get(i) + ": lumps that hang on nothing");
        }
    }

    private static int loose(CaveBox b) {
        NoiseVox v = b.v;
        boolean[] seen = new boolean[v.nx * v.ny * v.nz];
        int[] bad = new int[1];
        b.each((x, y, z, w, d) -> {
            if (w != What.PITCHBLENDE && w != What.GUMMITE || seen[at(v, x, y, z)]) return;
            ArrayDeque<int[]> q = new ArrayDeque<>();
            q.add(new int[]{x, y, z});
            seen[at(v, x, y, z)] = true;
            boolean held = false;
            while (!q.isEmpty()) {
                int[] p = q.poll();
                for (int[] g : ElementDecor.DIRS) {
                    int a = p[0] + g[0], e = p[1] + g[1], c = p[2] + g[2];
                    if (!b.in(a, e, c)) { held = true; continue; }
                    What o = b.what(a, e, c);
                    if (o != What.PITCHBLENDE && o != What.GUMMITE) { held |= v.mat(a, e, c) == NoiseVox.ROCK; continue; }
                    if (seen[at(v, a, e, c)]) continue;
                    seen[at(v, a, e, c)] = true;
                    q.add(new int[]{a, e, c});
                }
            }
            if (!held) bad[0]++;
        });
        return bad[0];
    }

    private static int at(NoiseVox v, int x, int y, int z) { return ((x - v.x0) * v.nz + z - v.z0) * v.ny + y - v.y0; }

    /** From the shore a player walks out into the refuge's tunnels, over what grows there or round it, a block up or three down at a time. */
    @Test
    void aWalkerComesInAndOut() {
        for (int i = 0; i < BOXES.size(); i++) {
            CaveBox b = BOXES.get(i);
            NoiseVox v = b.v;
            PitchblendeHollow h = HOLLOWS.get(i);
            boolean[] seen = new boolean[v.nx * v.ny * v.nz];
            ArrayDeque<int[]> q = new ArrayDeque<>();
            for (double[] s : h.shore()) {
                int[] p = {(int) Math.floor(s[0]), (int) s[1], (int) Math.floor(s[2])};
                assertTrue(stands(b, p[0], p[1], p[2]), h + ": no place to stand at " + p[0] + " " + p[1] + " " + p[2]);
                if (q.isEmpty()) q.add(p);
            }
            seen[at(v, q.peek()[0], q.peek()[1], q.peek()[2])] = true;
            int out = 0, round = 0;
            while (!q.isEmpty()) {
                int[] p = q.poll();
                double e = h.e(p[0], p[2]);
                if (e > 1.12) out++;
                if (e < 0.9) round++;
                for (int d = 0; d < 4; d++) for (int up = 1; up >= -3; up--) {
                    int x = p[0] + NoiseVox.DX[d], y = p[1] + up, z = p[2] + NoiseVox.DZ[d];
                    if (!b.in(x, y + 1, z) || !b.in(x, y - 1, z) || !stands(b, x, y, z)) continue;
                    if (!seen[at(v, x, y, z)]) {
                        seen[at(v, x, y, z)] = true;
                        q.add(new int[]{x, y, z});
                    }
                    break;
                }
            }
            assertTrue(out > 60 && round > 300, h + ": " + round + " places walked inside, " + out + " outside");
        }
    }

    private static boolean stands(CaveBox b, int x, int y, int z) {
        return b.in(x, y - 1, z) && b.at(x, y - 1, z) >= ElementDecor.World.ROCK && b.at(x, y, z) == ElementDecor.World.AIR && b.at(x, y + 1, z) == ElementDecor.World.AIR;
    }
}
