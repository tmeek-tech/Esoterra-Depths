package com.explorationremix.world.terrain;

import com.explorationremix.block.TubeWormSignals;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Deep Gardens' vent field (round 2, 0.19.1) as the game builds it: the throats' exit search on the preview's patch
 * (the preview's two exits at its vents' size), the layer is dry and stands in its three bands, the per-block pass is
 * the field's answer, a deep vent's throat winds down through band 3 and comes out in a Wasteland tunnel, about half
 * the deep vents lead down so, spread out, and a player walks each way down, the gates open into the caves, no vent
 * stands in the Seep Beds, a tile is the same from any window, and every answer is the same on any thread. The
 * field's blocks were checked against the preview block for block over its patch while it was ported (the preview's
 * data is not kept in the repository); these are the game's own promises.
 */
class GardensFieldTest {
    static final long SEED = 8675309L;
    /**
     * A 200 x 200 area round what was the seed's first standing deep vent from the origin, at (-387.0, -254.8) since the
     * vents grew half again (GardensSites.GIRTH) until 0.30.2: the one at (-247.7, 61.4) found no exit for its wider
     * throat then. Since 0.30.2 the one at (-247.7, 61.4) is one of the ways down (its throat runs on in a winding
     * tunnel), and so the one at (-387.0, -254.8), 324 blocks off, is not: it stands as a plain live vent, and the area
     * keeps its vents, beds, oil and plants for the layer's own tests.
     */
    static final int AX = -487, AZ = -355, AS = 200;
    static final double VX = -387.0, VZ = -254.8;
    /** The seed's first way down from the origin ({@code throatsNear(0, 0, 1500, 1)}, as /depths tp deepvent finds it). */
    static final double DX = -247.7, DZ = 61.4;
    private static Terrain shared;

    static synchronized Terrain terrain() {
        if (shared == null) shared = new Terrain(TerrainSettings.defaults(), -64, SEED);
        return shared;
    }

    /**
     * The vent field's block tiles hold 192 rows (round 3; 240 before), so a Deep Gardens layer of any other height, the
     * old 240 among them, is refused when the terrain is made (0.19.4; before, a taller layer read past the tiles and
     * crashed generation). The world config fixes it at 192 ({@code ConfigKeysTest.theDeepGardensHeightIsFixed}).
     */
    @Test
    void aGardensLayerOfAnotherHeightIsRefused() {
        TerrainSettings d = TerrainSettings.defaults();
        for (int h : new int[]{176, 208, 240, 512}) {
            List<LayerSettings> ls = new ArrayList<>(d.layers());
            LayerSettings g = ls.get(Terrain.GARDENS);
            ls.set(Terrain.GARDENS, new LayerSettings(g.id(), h, g.fluidDepth(), g.lava(), g.heightMin(), g.heightMax(), g.widthMin(), g.widthMax()));
            TerrainSettings s = new TerrainSettings(d.bandThickness(), d.gateSpacing(), d.passageRadius(), d.landingRadius(), List.copyOf(ls));
            assertThrows(IllegalArgumentException.class, () -> new Terrain(s, -64, SEED), "a Deep Gardens layer of " + h + " rows");
        }
        assertEquals(192, terrain().shape.height(Terrain.GARDENS));
    }

    /**
     * The preview's patch (448 x 448 from 4096, -2560 at seed 8675309, round 1's gates, their floors at rows SY - 18 and
     * 18) and its two deep vents, searched against the game's own Wasteland. At the preview's size (GardensSites.GIRTH
     * 1) the first came out off its last turn at row -41 and the second by a 36-block S at row -50 (Y -521 and -530
     * since round 3 raised the layer's bottom; -569 and -578 before), exactly as the preview's exit search found them,
     * and round 3's storeys and bigger domes left both so. Pinned again since the vents grew half again, their rings
     * with them (Rh 16.1 and 16.0, from 11.5 and 11.4): the first's wider ring meets tunnels from row -36 down but on no
     * floor its level run can walk, and at row -47 its descent breaks into one, so its search finds no exit; the second
     * still comes out at row -50, by a 21-block outlet off a level run of 58. Since 0.30.2 a throat whose search finds no
     * exit runs on in a winding tunnel ({@link GardensExits#route}), so the pins are the search's own (with the winding
     * tunnels off), and with them on the first comes down to row -39 and runs on in one (47 samples, about 23 blocks)
     * to a Wasteland tunnel's floor at row -43, while the second is as before.
     */
    @Test
    void thePreviewsThroatsComeOutWhereThePreviewPutThem() {
        int x0 = 4096, z0 = -2560, s = 448;
        GardensPlan plan = new GardensPlan(GardensPlan.foldSeed(SEED), GardensGates.fixed(List.of(
                new GardensGates.Gate(x0 + 96.0, z0 + 112.0, GardensPlan.SY - 18.0, true, null),
                new GardensGates.Gate(x0 + 336.0, z0 + 332.0, 18.0, false, null))), true, x0, z0, s, s,
                GardensPlan.HALLS, GardensPlan.BEDS, new boolean[]{true, true, true, true, false, false});
        GardensStoreys a = new GardensStoreys(plan, x0, z0, s, s, null, 1e4f, false);
        List<GardensPlan.DeepSite> deeps = plan.deepSitesNear(x0, z0, x0 + s, z0 + s, 0);
        GardensSites sa = new GardensSites(plan, GardensSites.of(a));
        Set<List<Integer>> held = new HashSet<>();
        for (GardensSites.Site v : sa.resolve(sa.candidates(x0, z0, x0 + s, z0 + s), deeps, v -> true))
            if (v.family == 1) held.add(List.of(v.k, v.i, v.kk));
        GardensStoreys b = new GardensStoreys(plan, x0, z0, s, s, v -> held.contains(List.of(v.k(), v.i(), v.kk())), 1e4f, false);
        GardensSites sb = new GardensSites(plan, GardensSites.of(b));
        GardensVents gv = new GardensVents(plan);
        GardensExits ex = new GardensExits(gv, terrain()::wasteView);
        List<String> got = new ArrayList<>();
        List<GardensField.Exit> routed = new ArrayList<>();
        for (GardensPlan.DeepSite d : deeps) {
            GardensSites.Site v = sb.deepVent(d);
            if (v == null || v.form != 3) continue;
            GardensVents.Vent vt = gv.table(List.of(v), (x, y, z) -> 0).get(0);
            ex.routes = false;
            got.add(String.format(Locale.ROOT, "%.1f %.1f: %s", d.x() - x0, d.z() - z0, ex.find(d, vt)));
            ex.routes = true;
            routed.add(ex.find(d, vt));
        }
        assertEquals(List.of("212.0 106.2: null",
                "223.6 195.6: Exit[g=-50, levelLen=58.0, outletDep=249.0, outletLen=21.0]"), got);
        System.out.println("thePreviewsThroatsComeOutWhereThePreviewPutThem: with the winding tunnels, " + routed);
        assertEquals(List.of("Exit[g=-39, levelLen=1.0, outletDep=NaN, outletLen=NaN, route=47 samples to row -43]",
                "Exit[g=-50, levelLen=58.0, outletDep=249.0, outletLen=21.0]"), routed.stream().map(String::valueOf).toList());
    }

    /**
     * Over the area (every 5th column, every row): the layer is dry (no water table, Taran's pick; the seep pools are
     * the blocks' crude oil), the per-block pass is the field's answer whatever the interpolation and the corners are
     * rock (so no corner opens a block the field shut), the open blocks' biomes are their band's (Vent Domes at the
     * bottom, Chimney Halls, Seep Beds on top; since 0.48.2 the kinds of garden take columns of the lower two,
     * {@link GardensKindsTest}) and the bands lie in their order, about a seventh of the layer is open (14.36% when
     * pinned; 9.98% in round 2's 240 rows with its smaller domes and vents) and its rooms stand about a storey tall (39
     * at most when pinned, 32 in round 2).
     */
    @Test
    void theLayerIsDryAndStandsInItsBands() {
        Terrain t = terrain();
        int bot = t.shape.bottom(Terrain.GARDENS), top = t.shape.top(Terrain.GARDENS);
        List<String> fails = new ArrayList<>();
        long open = 0, total = 0;
        int tallest = 0;
        double[] sum = new double[3];
        long[] n = new long[3];
        for (int x = AX; x < AX + AS; x += 5)
            for (int z = AZ; z < AZ + AS; z += 5) {
                int run = 0;
                for (int y = bot; y <= top; y++) {
                    total++;
                    boolean o = t.gardens.open(x, y - bot, z);
                    if (t.fluidAt(x, y, z) != Terrain.AIR && fails.size() < 20) fails.add("fluid at " + x + " " + y + " " + z);
                    if ((t.fine(x, y, z, -1) < 0) != o || (t.fine(x, y, z, 1) < 0) != o) if (fails.size() < 20) fails.add("the per-block pass is not the field's at " + x + " " + y + " " + z);
                    if (y % 8 == 0 && t.rawDensity(x, y, z) <= 0 && fails.size() < 20) fails.add("an open corner at " + x + " " + y + " " + z);
                    if (!o) {
                        run = 0;
                        continue;
                    }
                    open++;
                    tallest = Math.max(tallest, ++run);
                    DeepBiome bi = t.biomeAt(x, y, z);
                    int band = t.gardens.band(x, y - bot, z);
                    boolean right = switch (bi) {
                        case VENT_DOMES -> band == 0;
                        case CHIMNEY_HALLS -> band == 1;
                        case SEEP_BEDS -> band == 2;
                        case BLACKLIGHT_GROVES, STARLIT_SEEPS, PLUME_FIELDS -> band < 2;
                        default -> false;
                    };
                    if (!right) {
                        if (fails.size() < 20) fails.add("biome " + bi + " at " + x + " " + y + " " + z);
                        continue;
                    }
                    sum[band] += y;
                    n[band]++;
                }
            }
        double share = open / (double) total;
        System.out.printf(Locale.ROOT, "theLayerIsDryAndStandsInItsBands: open %.2f%%, tallest run %d, mean y of the bands' open blocks %.1f %.1f %.1f (%d %d %d)%n",
                100 * share, tallest, sum[0] / n[0], sum[1] / n[1], sum[2] / n[2], n[0], n[1], n[2]);
        assertTrue(fails.isEmpty(), String.join("\n", fails));
        assertTrue(n[0] > 0 && n[1] > 0 && n[2] > 0, "a band with no open block");
        assertTrue(sum[0] / n[0] < sum[1] / n[1] && sum[1] / n[1] < sum[2] / n[2], "the bands out of order");
        assertTrue(share > 0.05 && share < 0.2, "open share " + share);
        assertTrue(tallest >= 20, "the tallest open run is " + tallest);
    }

    /**
     * The seed's first way down from the origin, a throat that runs on in a winding tunnel (0.30.2): the throat opens at
     * least one block in every row from the layer's floor down to its mouth, the band 3 rows it opens are open in the
     * game's per-block pass, at its mouth it meets a Wasteland tunnel (a throat block at the mouth's rows has an open
     * Wasteland block beside or under it that the throat did not carve), and a player walks it ({@link #aboutHalfTheDeepVentsLeadDownAndEachWalksBothWays}).
     */
    @Test
    void theDeepVentsThroatWindsDownIntoTheWasteland() {
        Terrain t = terrain();
        GardensField g = t.gardens;
        int bot = t.shape.bottom(Terrain.GARDENS);
        GardensSites.Site vent = null;
        for (GardensSites.Site s : g.ventsNear(DX - 1, DZ - 1, DX + 1, DZ + 1))
            if (s.form == 3 && Math.hypot(s.x - DX, s.z - DZ) < 1) vent = s;
        assertNotNull(vent, "no deep vent at " + DX + " " + DZ);
        assertFalse(Double.isNaN(vent.throatLevel), "the deep vent has no exit");
        assertNotNull(vent.route, "the deep vent's throat does not run on in a winding tunnel");
        int gs = (int) vent.route[vent.route.length - 1][2], R = (int) GardensField.UNDER_REACH;
        assertTrue(gs < -16 && gs >= GardensField.UNDER_LO, "the mouth's row " + gs);
        assertTrue(gs <= vent.gStand, "the winding tunnel climbs from the throat's level run at row " + vent.gStand + " to its mouth at row " + gs);
        int[] perRow = new int[-GardensField.UNDER_LO];
        int meets = 0;
        List<String> fails = new ArrayList<>();
        GardensExits.Waste.View w = t.wasteView();
        byte[] col = new byte[GardensExits.SLAB], nb = new byte[GardensExits.SLAB];
        int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int x = (int) DX - R; x <= (int) DX + R; x++)
            for (int z = (int) DZ - R; z <= (int) DZ + R; z++) {
                boolean any = false;
                for (int y = GardensField.UNDER_LO; y <= -1; y++) {
                    if (!g.throatUnder(x, y, z)) continue;
                    any = true;
                    perRow[y - GardensField.UNDER_LO]++;
                    if (y >= -16 && t.fine(x, y + bot, z, 1) >= 0 && fails.size() < 20) fails.add("band 3 shut at a throat block " + x + " " + (y + bot) + " " + z);
                }
                if (!any) continue;
                // the mouth: a throat block in its rows with Wasteland air beside or under it, outside the throat
                w.column(x, z, col);
                for (int y = gs - 1; y <= Math.min(-17, gs + 4); y++) {
                    if (!g.throatUnder(x, y, z)) continue;
                    int e = y - GardensField.UNDER_LO;
                    if (e > 0 && col[e - 1] == 0 && !g.throatUnder(x, y - 1, z)) meets++;
                    for (int[] d : side) {
                        if (g.throatUnder(x + d[0], y, z + d[1])) continue;
                        w.column(x + d[0], z + d[1], nb);
                        if (nb[e] == 0) meets++;
                    }
                }
            }
        StringBuilder rows = new StringBuilder();
        for (int y = -1; y >= gs; y--) {
            int c = perRow[y - GardensField.UNDER_LO];
            if (c == 0) fails.add("no throat block in row " + y);
            if (y % 5 == 0) rows.append(' ').append(y).append(':').append(c);
        }
        System.out.printf(Locale.ROOT, "theDeepVentsThroatWindsDownIntoTheWasteland: level run at row %d (%.2f), a winding tunnel of %d samples to row %d; throat blocks per row%s; %d open Wasteland faces at the mouth%n",
                vent.gStand, vent.throatLevel, vent.route.length, gs, rows, meets);
        assertTrue(fails.isEmpty(), String.join("\n", fails));
        assertTrue(meets > 0, "the throat meets no Wasteland tunnel at its mouth");
    }

    /**
     * The ways down are the only ones from the Deep Gardens to the Wasteland, so each must be walkable both ways (0.30.2):
     * for the seed's three nearest the origin (a winding tunnel among them), a walk from the throat's mouth on the
     * vent's floor, by steps of at most a block up or down with head room for the step, comes out in the Wasteland's
     * own caves under band 3 (and the same steps lead back up). About half the tall deep sites lead down, spread out:
     * every one that does outranks every other tall deep site within GardensField.DOWN_SPREAD, so no two ways down stand
     * that close, and every one stands as a live vent with an exit (the search's, or a winding tunnel).
     */
    @Test
    void aboutHalfTheDeepVentsLeadDownAndEachWalksBothWays() {
        Terrain t = terrain();
        GardensField g = t.gardens;
        List<GardensField.Throat> ways = g.throatsNear(0, 0, 1500, 3);
        assertEquals(3, ways.size(), "ways down near the origin");
        assertEquals(DX, ways.get(0).x(), 0.05, "the first way down's x");
        assertEquals(DZ, ways.get(0).z(), 0.05, "the first way down's z");
        List<String> fails = new ArrayList<>();
        for (GardensField.Throat w : ways) {
            String r = walk(t, w);
            System.out.printf(Locale.ROOT, "aboutHalfTheDeepVentsLeadDownAndEachWalksBothWays: the way down at %.1f %.1f (floor row %d, mouth row %d): %s%n", w.x(), w.z(), w.floorRow(), w.exitRow(), r);
            if (r.startsWith("STUCK") || r.startsWith("no ")) fails.add(String.format(Locale.ROOT, "the way down at %.1f %.1f: %s", w.x(), w.z(), r));
        }
        assertTrue(fails.isEmpty(), String.join("\n", fails));
        // the half that lead down, over a 3 x 3 km square: about one in two, and none within DOWN_SPREAD of another
        List<GardensPlan.DeepSite> tall = new ArrayList<>(), down = new ArrayList<>();
        for (GardensPlan.DeepSite d : t.gardens.plan.deepSitesNear(-1500, -1500, 1500, 1500, 0)) {
            if (!GardensSites.mayThroat(d)) continue;
            tall.add(d);
            if (g.leadsDown(d)) down.add(d);
        }
        double share = down.size() / (double) tall.size();
        System.out.printf(Locale.ROOT, "aboutHalfTheDeepVentsLeadDownAndEachWalksBothWays: %d of %d tall deep sites lead down (%.1f%%)%n", down.size(), tall.size(), 100 * share);
        assertTrue(tall.size() > 100, "too few tall deep sites to count: " + tall.size());
        assertTrue(share > 0.4 && share < 0.6, "the share of tall deep sites that lead down: " + share);
        for (GardensPlan.DeepSite a : down)
            for (GardensPlan.DeepSite b : down)
                if (a != b) assertTrue(Math.hypot(a.x() - b.x(), a.z() - b.z()) > GardensField.DOWN_SPREAD,
                        "two ways down " + Math.hypot(a.x() - b.x(), a.z() - b.z()) + " apart at " + a.x() + " " + a.z());
    }

    /**
     * A walk from a way down's mouth on its vent's floor, by steps of at most one block up or down (a step up needs head
     * room over the spot it leaves, a step down over the spot it reaches), as far as the Wasteland's own air under band 3
     * (a spot whose feet and head are not the throat's), over the blocks as the game makes them ({@link NoiseVox}): what
     * it found.
     */
    static String walk(Terrain t, GardensField.Throat w) {
        int bot = t.shape.bottom(Terrain.GARDENS), R = (int) GardensField.UNDER_REACH + 8;
        int ax = (int) Math.floor(w.x()), az = (int) Math.floor(w.z());
        NoiseVox v = NoiseVox.build(t, ax - R, az - R, 2 * R + 1, 2 * R + 1, bot + GardensField.UNDER_LO - 1, bot + w.floorRow() + 10);
        java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
        Set<Long> seen = new HashSet<>();
        int mx = (int) Math.floor(w.mouthX()), mz = (int) Math.floor(w.mouthZ());
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++)
                for (int y = bot + w.floorRow() - 4; y <= bot + w.floorRow() + 4; y++)
                    if (stands(v, mx + dx, y, mz + dz) && seen.add(key(mx + dx, y, mz + dz))) q.add(new int[]{mx + dx, y, mz + dz, 0});
        if (q.isEmpty()) return "no standing spot at the mouth";
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int lowest = Integer.MAX_VALUE, n = 0;
        while (!q.isEmpty()) {
            int[] p = q.poll();
            n++;
            lowest = Math.min(lowest, p[1]);
            if (p[1] < bot - 16 && !t.gardens.throatUnder(p[0], p[1] - bot, p[2]) && !t.gardens.throatUnder(p[0], p[1] + 1 - bot, p[2]))
                return String.format(Locale.ROOT, "walks out into the Wasteland at %d %d %d after %d steps", p[0], p[1], p[2], p[3]);
            for (int[] d : dirs) {
                int x = p[0] + d[0], z = p[2] + d[1];
                for (int dy = 1; dy >= -1; dy--) {
                    int y = p[1] + dy;
                    if (dy == 1 && v.rock(p[0], p[1] + 2, p[2])) continue;
                    if (dy == -1 && v.rock(x, y + 2, z)) continue;
                    if (!stands(v, x, y, z) || !seen.add(key(x, y, z))) continue;
                    q.add(new int[]{x, y, z, p[3] + 1});
                }
            }
        }
        return "STUCK: the lowest spot reached is at Y " + lowest + " (" + n + " spots)";
    }

    /** Feet and head open over rock, inside the box (outside it all is rock). */
    private static boolean stands(NoiseVox v, int x, int y, int z) {
        return v.in(x, y - 1, z) && v.in(x, y + 1, z) && v.rock(x, y - 1, z) && !v.rock(x, y, z) && !v.rock(x, y + 1, z);
    }

    private static long key(int x, int y, int z) { return ((long) (x & 0x3FFFFF) << 42) | ((long) (z & 0x3FFFFF) << 20) | (y & 0xFFFFF); }

    /**
     * The gates into and out of the layer: each passage's centre line is open through the layer's rows (no spire,
     * dripstone or rubble grows in a gate's landing or passage, 0.19.1) and each landing opens into the field's caves (a
     * walk from its floor gets 45 blocks out). Three gates of the seed: the entry of cell 0,-1, where a dead spire grew
     * in the landing, the exit of cell -1,0, where rubble ran into the passage, and the entry of cell 1,-1, which no way
     * left until a lifeline ({@link GardensStoreys#lifeline}) joined it to the caves outside its ring (1 of 32 gates
     * over 16 cells needed one). Since 0.30.2 an exit has no passage ({@link Terrain#bandSealed}: the deep vents' throats
     * are the only ways down), so only its landing is asked of: it stays a room the caves open into.
     */
    @Test
    void theGatesOpenIntoTheField() throws Exception {
        Terrain t = terrain();
        int[][] gates = {{0, -1, 2}, {-1, 0, 3}, {1, -1, 2}};
        ExecutorService ex = Executors.newFixedThreadPool(gates.length);
        List<String> fails = new ArrayList<>();
        try {
            List<Future<String>> fs = new ArrayList<>();
            for (int[] g : gates) fs.add(ex.submit(() -> gateFails(t, g[0], g[1], g[2])));
            for (Future<String> f : fs) {
                String r = f.get();
                if (r != null) fails.add(r);
            }
        } finally {
            ex.shutdownNow();
        }
        assertTrue(fails.isEmpty(), String.join("\n", fails));
    }

    /** What is wrong with gate b of a cell, or null. */
    static String gateFails(Terrain t, int cx, int cz, int b) {
        int bot = t.shape.bottom(Terrain.GARDENS), top = t.shape.top(Terrain.GARDENS);
        Plans.Gate g = t.plans.gate(b, cx, cz);
        String tg = "gate " + b + " of cell " + cx + "," + cz;
        for (int i = 0; i <= 400 && !t.bandSealed(b); i++) {
            double tt = i / 400.0;
            int x = (int) Math.floor(g.px(tt)), y = (int) Math.floor(g.py(tt)), z = (int) Math.floor(g.pz(tt));
            if (y < bot || y > top) continue;
            if (!t.gardens.open(x, y - bot, z)) return tg + ": its passage is shut at " + x + " " + y + " " + z + " (code " + (t.gardens.packed(x, y - bot, z) & 31) + ")";
        }
        double lx = b == 2 ? g.lx : g.ux, lz = b == 2 ? g.lz : g.uz, fl = b == 2 ? g.lFloor : g.uFloor;
        double r = reach(t, lx, lz, fl, 70);
        System.out.printf(Locale.ROOT, "theGatesOpenIntoTheField: %s, landing at %.0f %.0f: a walk gets %.0f out%n", tg, lx, lz, r);
        return r >= 45 ? null : tg + ": a walk from its landing gets only " + r + " blocks out";
    }

    /** How far from a landing's centre the open blocks joined to it (6 ways) reach, in a box of r round it. */
    static double reach(Terrain t, double lx, double lz, double fl, int r) {
        int bot = t.shape.bottom(Terrain.GARDENS), top = t.shape.top(Terrain.GARDENS);
        int x0 = (int) Math.floor(lx) - r, z0 = (int) Math.floor(lz) - r, y0 = Math.max(bot, (int) Math.floor(fl) - 40),
                y1 = Math.min(top, (int) Math.floor(fl) + 40), w = 2 * r + 1, ny = y1 - y0 + 1;
        boolean[] open = new boolean[w * w * ny], seen = new boolean[open.length];
        for (int i = 0; i < w; i++)
            for (int k = 0; k < w; k++)
                for (int y = 0; y < ny; y++) open[(i * w + k) * ny + y] = t.gardens.open(x0 + i, y0 + y - bot, z0 + k);
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        int ci = (int) Math.floor(lx) - x0, ck = (int) Math.floor(lz) - z0;
        for (int y = (int) Math.floor(fl) - y0 - 1; y <= (int) Math.floor(fl) - y0 + 3; y++) {
            if (y < 0 || y >= ny) continue;
            int id = (ci * w + ck) * ny + y;
            if (open[id] && !seen[id]) {
                seen[id] = true;
                q.add(id);
            }
        }
        double far = 0;
        int[][] d = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!q.isEmpty()) {
            int id = q.poll(), y = id % ny, ik = id / ny, k = ik % w, i = ik / w;
            far = Math.max(far, Math.hypot(i - ci, k - ck));
            for (int[] dd : d) {
                int ii = i + dd[0], kk = k + dd[1], yy = y + dd[2];
                if (ii < 0 || kk < 0 || yy < 0 || ii >= w || kk >= w || yy >= ny) continue;
                int o = (ii * w + kk) * ny + yy;
                if (open[o] && !seen[o]) {
                    seen[o] = true;
                    q.add(o);
                }
            }
        }
        return far;
    }

    /**
     * No vent stands in the Seep Beds (Taran, 2026-11-19: "No vents should be in the seeps"): over every column and row
     * of the area no block of a vent's walls, root or glow (its blackstone, crown, the vent beads down its sides and
     * inside it, the blackstone dithered round its foot; the Plume Fields' small chimneys have the same, 0.48.2) lies where
     * the band is the Seep Beds, and no standing vent's rim spire does (its blocks are spire codes, so each vent's own shape is asked). The area
     * holds both, and the beds.
     */
    @Test
    void noVentStandsInTheSeepBeds() {
        GardensField g = terrain().gardens;
        List<String> fails = new ArrayList<>();
        long vent = 0, beds = 0;
        for (int x = AX; x < AX + AS; x++)
            for (int z = AZ; z < AZ + AS; z++)
                for (int y = 0; y < GardensPlan.SY; y++) {
                    int c = g.packed(x, y, z) & 31;
                    boolean b = g.band(x, y, z) == 2;
                    if (b) beds++;
                    if ((c < GardensField.C_VDEAD || c > GardensField.C_CROWN) && c != GardensField.C_STREAK && c != GardensField.C_VBASE) continue;
                    vent++;
                    if (b && fails.size() < 20) fails.add("vent block (code " + c + ") in the Seep Beds at " + x + " " + y + " " + z);
                }
        List<GardensSites.Site> sites = g.ventsNear(AX, AZ, AX + AS, AZ + AS);
        int rims = 0;
        GardensVents.Geom geo = new GardensVents.Geom();
        for (GardensVents.Vent v : g.gv.table(sites, (x, y, z) -> 0)) {
            if (v.site.band == 2 && fails.size() < 20) fails.add("a vent of the Seep Beds at " + v.cx + " " + v.cz);
            int r = (int) v.t[47] + 1, icx = (int) Math.floor(v.cx), icz = (int) Math.floor(v.cz);
            for (int j = 0; j < (int) v.t[28]; j++)
                for (int y = (int) Math.floor(v.rim[j][2]); y < v.rim[j][2] + v.rim[j][1]; y++)
                    for (int x = icx - r; x <= icx + r; x++)
                        for (int z = icz - r; z <= icz + r; z++) {
                            if (x < AX || x >= AX + AS || z < AZ || z >= AZ + AS) continue;
                            if (g.gv.part(v, x, y, z, -999f, geo) != GardensVents.VP_RIM) continue;
                            rims++;
                            if (g.band(x, y, z) == 2 && fails.size() < 20) fails.add("a rim spire in the Seep Beds at " + x + " " + y + " " + z);
                        }
        }
        System.out.printf(Locale.ROOT, "noVentStandsInTheSeepBeds: %d vent blocks, %d rim spire blocks of %d vents, %d blocks of the Seep Beds%n", vent, rims, sites.size(), beds);
        assertTrue(vent > 0 && beds > 0, "the area has no vent or no Seep Beds");
        assertTrue(fails.isEmpty(), String.join("\n", fails));
    }

    /**
     * The crude oil lies in flat, sunken pools (2026-11-19): over the area every oil block has rock or oil on its four
     * sides and rock under it, and no oil over it, so no pool's surface steps and none spills; every pool has a way out
     * one block up (a side whose block has air over it, or oil leading to one). At least 1000 oil blocks lie in the area
     * for the check to mean anything, some in each band.
     */
    @Test
    void theOilLiesFlatAndHeld() {
        GardensField g = terrain().gardens;
        List<String> fails = new ArrayList<>();
        int[] byBand = new int[3];
        int oil = 0, shore = 0;
        for (int x = AX + 1; x < AX + AS - 1; x++)
            for (int z = AZ + 1; z < AZ + AS - 1; z++)
                for (int y = 1; y < GardensPlan.SY - 2; y++) {
                    if ((g.packed(x, y, z) & 31) != GardensField.C_OIL) continue;
                    oil++;
                    byBand[g.band(x, y, z)]++;
                    String at = x + " " + y + " " + z;
                    int under = g.packed(x, y - 1, z) & 31, over = g.packed(x, y + 1, z) & 31;
                    if ((under == GardensField.C_AIR || under == GardensField.C_OIL) && fails.size() < 20) fails.add("no rock under the oil at " + at);
                    if (over != GardensField.C_AIR && fails.size() < 20) fails.add("oil not open over it (code " + over + ") at " + at);
                    int[][] side = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                    for (int[] d : side) {
                        int c = g.packed(x + d[0], y, z + d[1]) & 31, up = g.packed(x + d[0], y + 1, z + d[1]) & 31;
                        if (c == GardensField.C_AIR && fails.size() < 20) fails.add("oil open at its side at " + at);
                        if (c != GardensField.C_AIR && c != GardensField.C_OIL && GardensField.airy(up)) shore++;
                    }
                }
        System.out.printf(Locale.ROOT, "theOilLiesFlatAndHeld: %d oil blocks (domes %d, halls %d, beds %d), %d shore sides one block up%n",
                oil, byBand[0], byBand[1], byBand[2], shore);
        assertTrue(fails.isEmpty(), String.join("\n", fails));
        assertTrue(oil >= 1000 && byBand[0] > 0 && byBand[1] > 0 && byBand[2] > 0, "too little oil to check: " + oil);
        assertTrue(shore > oil / 4, "too few ways out of the pools: " + shore + " for " + oil + " oil blocks");
    }

    /**
     * The plant life (0.20.2) stands where its blocks can live, over the area: every plant but a thread on whole rock
     * (or on its own lower half), the tube worms on rock or a live vent's ledge, every thread hanging from rock, a thread or
     * glowworms (which hang from rock themselves, 0.48.2) and keeping its room over the floor; tall grass and tall reeds come in exactly two halves; grass on a glow
     * mat takes the mat's colour, and grass is lime only within reach of a live deep vent (and always well within it).
     * Some of every plant grows in the area, the grass most of the floors' (against the threads: GardensKindsTest).
     */
    @Test
    void thePlantsStandOnTheirFloors() {
        GardensField g = terrain().gardens;
        List<String> fails = new ArrayList<>();
        int[] n = new int[32];
        int grassOnMat = 0, lime = 0;
        Set<Integer> floorCodes = Set.of(GardensField.C_ROCK, GardensField.C_TALUS, GardensField.C_MAT, GardensField.C_MATE, GardensField.C_SKIN,
                GardensField.C_SEEP, GardensField.C_VBASE, GardensField.C_ORE);
        Set<Integer> ceilCodes = Set.of(GardensField.C_ROCK, GardensField.C_SKIN, GardensField.C_DRIP, GardensField.C_TALUS, GardensField.C_SEALROCK, GardensField.C_ORE);
        for (int x = AX; x < AX + AS; x++)
            for (int z = AZ; z < AZ + AS; z++)
                for (int y = 1; y < GardensPlan.SY - 1; y++) {
                    int p = g.packed(x, y, z), c = p & 31;
                    if (!GardensField.plant(c)) continue;
                    n[c]++;
                    String at = x + " " + y + " " + z;
                    int under = g.packed(x, y - 1, z) & 31, over = g.packed(x, y + 1, z) & 31;
                    boolean floor = floorCodes.contains(under);
                    switch (c) {
                        case GardensField.C_THREAD -> {
                            int top = y;
                            while ((g.packed(x, top + 1, z) & 31) == GardensField.C_THREAD) top++;
                            int bottom = y;
                            while ((g.packed(x, bottom - 1, z) & 31) == GardensField.C_THREAD) bottom--;
                            if (!ceilCodes.contains(g.packed(x, top + 1, z) & 31)) fails.add("a thread hangs from nothing at " + at);
                            // glowworms with no thread under them lie at the ceiling itself and need less room
                            int room = (g.packed(x, bottom, z) >> 5 & 3) == GardensField.SILK ? GardensDress.THREAD_ROOM : GardensDress.LIGHT_ROOM;
                            for (int k = 1; k <= room; k++)
                                if (!GardensField.airy(g.packed(x, bottom - k, z) & 31)) { fails.add("a thread too near the floor at " + at); break; }
                        }
                        case GardensField.C_TALLG, GardensField.C_REED -> {
                            boolean upper = under == c;
                            if (upper && (g.packed(x, y - 2, z) & 31) == c) fails.add("a plant three high at " + at);
                            if (!upper && !floor) fails.add("code " + c + " on code " + under + " at " + at);
                            if (c == GardensField.C_TALLG && !upper && over != c) fails.add("tall grass with no upper half at " + at);
                        }
                        case GardensField.C_WORM -> {
                            // 0.20.6: standing on whole rock, or on a wall beside them, with room for the plumes over them
                            boolean holds = GardensField.holds(under);
                            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) holds |= GardensField.holds(g.packed(x + d[0], y, z + d[1]) & 31);
                            if (!holds) fails.add("tube worms holding to nothing at " + at);
                            if (GardensField.holds(over) || over == GardensField.C_WORM) fails.add("tube worms under code " + over + " at " + at);
                        }
                        // on a wall if it says so (GardensKindsTest), else on the floor
                        case GardensField.C_BLCAP -> {
                            if ((p & GardensField.PLANT_BIT) == 0 && !floor) fails.add("a small blacklight cap on code " + under + " at " + at);
                        }
                        default -> {
                            if (!floor) fails.add("code " + c + " on code " + under + " at " + at);
                        }
                    }
                    if (c == GardensField.C_GRASS || (c == GardensField.C_TALLG && under != c)) {
                        int colour = (p >> 5) & 3, below = g.packed(x, y - 1, z);
                        boolean nearLime = g.limeVentNear(x + 0.5, y, z + 0.5, GardensDress.LIME_REACH - 4.0);
                        boolean inLime = g.limeVentNear(x + 0.5, y, z + 0.5, GardensDress.LIME_REACH + 4.0);
                        if (colour == 2) lime++;
                        if (colour == 2 && !inLime) fails.add("lime grass far from a lime vent at " + at);
                        if (nearLime && colour != 2) fails.add("grass by a lime vent not lime at " + at);
                        if (!inLime && (under == GardensField.C_MAT || under == GardensField.C_MATE)) {
                            grassOnMat++;
                            if (colour != ((below >> 5) & 3)) fails.add("grass not the mat's colour at " + at);
                        }
                    }
                    if (fails.size() > 20) break;
                }
        System.out.printf(Locale.ROOT, "thePlantsStandOnTheirFloors: grass %d, tall grass %d, tube worms %d, glowworms and threads %d, seep reeds %d, small mushrooms %d"
                        + " (%d grass on mats, %d lime)%n", n[GardensField.C_GRASS], n[GardensField.C_TALLG], n[GardensField.C_WORM], n[GardensField.C_THREAD],
                n[GardensField.C_REED], n[GardensField.C_SHROOM], grassOnMat, lime);
        assertTrue(fails.isEmpty(), String.join("\n", fails));
        for (int c = GardensField.C_GRASS; c <= GardensField.C_SHROOM; c++) assertTrue(n[c] > 0, "no plants of code " + c + " in the area");
        assertTrue(n[GardensField.C_GRASS] + n[GardensField.C_TALLG] > 2 * (n[GardensField.C_WORM] + n[GardensField.C_SHROOM]), "the grass the floors' most common plant");
    }

    /**
     * The tube worms (0.20.6; Taran: "They should also be in clusters and mostly on the lower half of vents"): over the
     * area, most worm blocks are in clumps (three or more touching), the clumps many; the worms on a vent's own rock are
     * nearly all on its lower half and none near its top; some hold to the vents' steep walls; a clump's thick middle is
     * a good share of the worms but not most. And their warning ("send a propagating signal to nearby tube worms to
     * pull in", block.TubeWormSignals) crosses a colony: passed from worm to worm no further than its hop, it reaches
     * nearly all the worms near where it began (with a hop of 3.3 blocks it reached 59% and often died in the first
     * clump).
     */
    @Test
    void theTubeWormsGrowInClumpsLowOnTheVents() {
        GardensField g = terrain().gardens;
        Set<Integer> ventRock = Set.of(GardensField.C_LIVE, GardensField.C_VLIVE, GardensField.C_CROWN, GardensField.C_TIP, GardensField.C_STREAK);
        List<int[]> worms = new ArrayList<>();
        Map<Long, Integer> at = new HashMap<>();
        int wall = 0, thick = 0;
        for (int x = AX; x < AX + AS; x++)
            for (int z = AZ; z < AZ + AS; z++)
                for (int y = 1; y < GardensPlan.SY - 1; y++) {
                    int p = g.packed(x, y, z);
                    if ((p & 31) != GardensField.C_WORM) continue;
                    int under = g.packed(x, y - 1, z) & 31;
                    boolean onWall = !GardensField.holds(under);
                    boolean onVent = ventRock.contains(under);
                    for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                        if (onWall && ventRock.contains(g.packed(x + d[0], y, z + d[1]) & 31)) onVent = true;
                    if (onWall) wall++;
                    if ((p & GardensField.PLANT_BIT) != 0) thick++;
                    at.put(BlockPosKey.of(x, y, z), worms.size());
                    worms.add(new int[]{x, y, z, onVent ? 1 : 0});
                }
        int n = worms.size();
        assertTrue(n > 200, "too few tube worms to check: " + n);
        // clumps: worms touching (26 ways) join
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < n; i++) {
            int[] w = worms.get(i);
            for (int a = -1; a <= 1; a++)
                for (int b = -1; b <= 1; b++)
                    for (int c = -1; c <= 1; c++) {
                        Integer o = at.get(BlockPosKey.of(w[0] + a, w[1] + b, w[2] + c));
                        if (o != null) parent[find(parent, i)] = find(parent, o);
                    }
        }
        Map<Integer, Integer> size = new HashMap<>();
        for (int i = 0; i < n; i++) size.merge(find(parent, i), 1, Integer::sum);
        int inClumps = 0;
        for (int i = 0; i < n; i++) if (size.get(find(parent, i)) >= 3) inClumps++;
        // up the vents: each worm on a vent's own rock, by the nearest live vent's height over its sill
        int onVents = 0, low = 0, high = 0;
        for (int[] w : worms) {
            if (w[3] == 0) continue;
            GardensSites.Site best = null;
            double bd = 1e9;
            for (GardensSites.Site s : g.ventsNear(w[0] - 24, w[2] - 24, w[0] + 24, w[2] + 24)) {
                if (!s.live) continue;
                double d = Math.hypot(s.x + g.gv.ox - w[0], s.z + g.gv.oz - w[2]);
                if (d < bd) { bd = d; best = s; }
            }
            if (best == null) continue;
            onVents++;
            double hr = (w[1] - best.ys) / Math.max(1.0, best.H);
            if (hr < 0.5) low++;
            if (hr > 0.75) high++;
        }
        // the scare (block.TubeWormSignals) passed from worm to worm, each no further than its hop: of the worms within
        // its sure reach of a start (past it the scare thins out), how many it gets to, from every third worm
        int r = (int) Math.ceil(TubeWormSignals.HOP);
        double hop2 = TubeWormSignals.HOP * TubeWormSignals.HOP, sure2 = TubeWormSignals.THIN_FROM * TubeWormSignals.THIN_FROM,
                reach2 = TubeWormSignals.REACH * TubeWormSignals.REACH;
        int[][] next = new int[n][];
        for (int i = 0; i < n; i++) {
            int[] w = worms.get(i);
            List<Integer> l = new ArrayList<>();
            for (int a = -r; a <= r; a++)
                for (int b = -TubeWormSignals.HOP_UP; b <= TubeWormSignals.HOP_UP; b++)
                    for (int c = -r; c <= r; c++) {
                        if ((a == 0 && b == 0 && c == 0) || a * a + b * b + c * c > hop2) continue;
                        Integer o = at.get(BlockPosKey.of(w[0] + a, w[1] + b, w[2] + c));
                        if (o != null) l.add(o);
                    }
            next[i] = l.stream().mapToInt(Integer::intValue).toArray();
        }
        double coverSum = 0;
        int starts = 0, whole = 0;
        for (int s0 = 0; s0 < n; s0 += 3) {
            int[] st = worms.get(s0);
            boolean[] seen = new boolean[n];
            java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
            seen[s0] = true;
            queue.add(s0);
            int got = 0, within = 0;
            while (!queue.isEmpty()) {
                int i = queue.poll();
                if (dist2(worms.get(i), st) <= sure2) got++;
                for (int o : next[i])
                    if (!seen[o] && dist2(worms.get(o), st) <= reach2) {
                        seen[o] = true;
                        queue.add(o);
                    }
            }
            for (int[] w : worms) if (dist2(w, st) <= sure2) within++;
            coverSum += (double) got / within;
            starts++;
            if (got == within) whole++;
        }
        double cover = coverSum / starts;
        System.out.printf(Locale.ROOT, "theTubeWormsGrowInClumpsLowOnTheVents: %d worm blocks, %d clumps, %d in clumps of 3+, %d on walls, %d thick;"
                + " %d on vents' rock, %d on their lower half, %d high; a scare reaches %.0f%% of the worms within %.0f of its start, all of them from %d of %d starts%n",
                n, size.size(), inClumps, wall, thick, onVents, low, high, 100 * cover, TubeWormSignals.THIN_FROM, whole, starts);
        assertTrue(inClumps >= 0.75 * n, "worms not in clumps: " + inClumps + " of " + n + " in clumps of three or more");
        assertTrue(size.size() >= 20, "too few clumps: " + size.size());
        assertTrue(onVents > 50 && low >= 0.85 * onVents, "worms not on the vents' lower halves: " + low + " of " + onVents);
        assertTrue(high <= 0.01 * onVents, "worms near the vents' tops: " + high + " of " + onVents);
        assertTrue(wall >= 0.05 * n, "too few worms on the vents' walls: " + wall + " of " + n);
        assertTrue(thick >= 0.15 * n && thick <= 0.7 * n, "the clumps' thick middles: " + thick + " of " + n);
        assertTrue(cover >= 0.85, "a scare dies out in its colony: it reaches " + Math.round(100 * cover) + "% of the worms near its start");
        assertTrue(whole >= 0.5 * starts, "a scare reaches all the worms near its start from only " + whole + " of " + starts + " starts");
    }

    private static int dist2(int[] a, int[] b) {
        int dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        return dx * dx + dy * dy + dz * dz;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) i = parent[i] = parent[parent[i]];
        return i;
    }

    /** A block's place as one long key. */
    private static final class BlockPosKey {
        static long of(int x, int y, int z) { return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF); }
    }

    /**
     * A block tile's blocks never depend on the window they are made in, so tiles agree at their seams: the tile by the
     * deep vent (whose foot crosses the tile's seam at z -256) made over the game's window (40 round it) and over one
     * reaching 64 columns farther on its low sides (the vents, the rubble, the settling and the dressing all see more
     * round it) agree block for block, with its floors and bands, the oil and the seep glow along it included (since
     * the sunken pools, 2026-11-19: a pool reads only ground within GardensStoreys.OIL_R of it; before them the pools
     * spilled at the window's edges, and 782 blocks of oil or seep and 16 of dressing on them differed).
     */
    @Test
    void aTileIsTheSameFromAnyWindow() {
        GardensField g = terrain().gardens;
        int TB = GardensField.TB, BM = GardensField.BM, cx0 = Math.floorDiv((int) Math.floor(VX), TB) * TB, cz0 = Math.floorDiv((int) Math.floor(VZ), TB) * TB;
        GardensField.Tile a = g.makeTile(cx0, cz0, cx0 - BM, cz0 - BM, TB + 2 * BM, TB + 2 * BM);
        GardensField.Tile b = g.makeTile(cx0, cz0, cx0 - BM - 64, cz0 - BM - 64, TB + 2 * BM + 64, TB + 2 * BM + 64);
        int differ = 0, oil = 0, onOil = 0;
        String first = null;
        // the columns whose oil or seep glow differ, and the ones beside them
        boolean[] oilCol = new boolean[TB * TB], byOil = new boolean[TB * TB];
        for (int i = 0; i < TB; i++)
            for (int j = 0; j < TB; j++)
                for (int y = 0; y < GardensPlan.SY; y++) {
                    int q = (i * TB + j) * GardensPlan.SY + y, ca = a.blocks[q] & 31, cb = b.blocks[q] & 31;
                    if (a.blocks[q] != b.blocks[q] && (ca == GardensField.C_OIL || cb == GardensField.C_OIL || ca == GardensField.C_SEEP || cb == GardensField.C_SEEP))
                        oilCol[i * TB + j] = true;
                }
        for (int i = 0; i < TB; i++)
            for (int j = 0; j < TB; j++)
                for (int di = -1; di <= 1; di++)
                    for (int dj = -1; dj <= 1; dj++) {
                        int ii = i + di, jj = j + dj;
                        if (ii >= 0 && jj >= 0 && ii < TB && jj < TB && oilCol[ii * TB + jj]) byOil[i * TB + j] = true;
                    }
        for (int i = 0; i < TB; i++)
            for (int j = 0; j < TB; j++)
                for (int y = 0; y < GardensPlan.SY; y++) {
                    int q = (i * TB + j) * GardensPlan.SY + y, ca = a.blocks[q] & 31, cb = b.blocks[q] & 31;
                    if (a.blocks[q] == b.blocks[q]) continue;
                    if (ca == GardensField.C_OIL || cb == GardensField.C_OIL || ca == GardensField.C_SEEP || cb == GardensField.C_SEEP) {
                        oil++;
                        continue;
                    }
                    if (byOil[i * TB + j]) {
                        onOil++;
                        continue;
                    }
                    if (differ++ == 0) first = (cx0 + i) + " " + y + " " + (cz0 + j) + ": " + (a.blocks[q] & 0xFF) + " against " + (b.blocks[q] & 0xFF);
                }
        System.out.printf(Locale.ROOT, "aTileIsTheSameFromAnyWindow: tile %d,%d, %d and %d vents in the windows, %d and %d ms, %d oil or seep blocks differ, %d dressing blocks on them%n",
                cx0, cz0, a.vents, b.vents, a.ms, b.ms, oil, onOil);
        assertEquals(0, differ, "blocks that differ between the windows, first at " + first);
        assertEquals(0, oil, "oil or seep blocks that differ between the windows");
        assertEquals(0, onOil, "dressing blocks beside differing oil");
        assertArrayEquals(a.floors, b.floors, "the floors");
        assertArrayEquals(a.dom, b.dom, "the bands");
    }

    /**
     * The vents asked only as far as they matter (0.45.7, {@link GardensSites#standing}) are the whole rule's: over boxes
     * of the vents' tiles, each vent that stands and all it carries, and for each vent hall round them whether its own
     * stack stands. The whole rule works out every cluster within 80 blocks first: a rival within 1.15 (Rv + Rq) + 4 of a
     * vent (35 for two of R 13.5) lies up to about 24 from its cluster's anchor, and that up to 3 from its vent hall.
     */
    @Test
    void theVentsAskedAsFarAsTheyMatterAreTheWholeRules() {
        GardensField g = terrain().gardens;
        double pad = 80;
        int vents = 0, stacks = 0, halls = 0;
        for (int[] at : new int[][]{{-4, -3}, {-2, 0}, {31, 31}, {-30, 47}}) {
            double x0 = at[0] * GardensField.TS, z0 = at[1] * GardensField.TS, x1 = x0 + GardensField.TS, z1 = z0 + GardensField.TS;
            GardensSites asked = new GardensSites(g.plan, g.fields(g.new Memo(g.passB))), whole = new GardensSites(g.plan, g.fields(g.new Memo(g.passB)));
            List<GardensPlan.DeepSite> deeps = g.plan.deepSitesNear(x0 - GardensField.DEEP_PAD, z0 - GardensField.DEEP_PAD, x1 + GardensField.DEEP_PAD, z1 + GardensField.DEEP_PAD, 0);
            List<String> a = new ArrayList<>(), b = new ArrayList<>();
            for (GardensSites.Site s : asked.standing(x0, z0, x1, z1, deeps)) a.add(told(s));
            for (GardensSites.Site s : whole.resolve(whole.candidates(x0 - pad, z0 - pad, x1 + pad, z1 + pad), deeps,
                    v -> v.x >= x0 && v.x < x1 && v.z >= z0 && v.z < z1)) b.add(told(s));
            assertEquals(b, a, "the vents standing in the tile " + at[0] + " " + at[1]);
            vents += a.size();
            // the first pass: which vent halls' own stacks stand
            GardensSites first = new GardensSites(g.plan, g.fields(g.new Memo(g.passA))), firstWhole = new GardensSites(g.plan, g.fields(g.new Memo(g.passA)));
            for (int k = 0; k < GardensPlan.K; k++)
                for (GardensPlan.VHall h : g.plan.vhallsNear(k, x0, z0, x1, z1, 0)) {
                    double hx0 = h.x() - 32, hz0 = h.z() - 32, hx1 = h.x() + 32, hz1 = h.z() + 32, dp = GardensField.DEEP_PAD;
                    List<GardensPlan.DeepSite> near = g.plan.deepSitesNear(hx0 - dp, hz0 - dp, hx1 + dp, hz1 + dp, 0);
                    boolean stands = !firstWhole.resolve(firstWhole.candidates(hx0 - pad, hz0 - pad, hx1 + pad, hz1 + pad, k), near,
                            v -> v.family == 1 && v.k == h.k() && v.i == h.i() && v.kk == h.kk()).isEmpty();
                    assertEquals(stands, first.stackStands(h, near), "whether the stack of the vent hall at " + h.x() + " " + h.z() + " stands");
                    halls++;
                    if (stands) stacks++;
                }
        }
        System.out.printf(Locale.ROOT, "theVentsAskedAsFarAsTheyMatterAreTheWholeRules: %d vents, %d of %d vent halls' stacks stand%n", vents, stacks, halls);
        assertTrue(vents >= 8, vents + " vents");
        assertTrue(stacks > 0 && stacks < halls, stacks + " of " + halls + " stacks");
    }

    /** A standing vent and all it carries. */
    private static String told(GardensSites.Site s) {
        return java.util.Arrays.toString(s.order) + " form " + s.form + " storey " + s.k + " row " + s.ys + " at " + s.x + " " + s.z + " R " + s.R + " " + s.Rf + " H " + s.H
                + " girth " + s.girth + " ceiling " + s.ceilRow + " key " + s.key + " " + s.key24 + " live " + s.live + " twin " + s.twin + " cracks " + s.ncr + " from " + s.a0 + " "
                + java.util.Arrays.toString(s.cracks);
    }

    /**
     * The carve asks its noise only where it could decide (0.45.7, {@link GardensRock#carveColumn}): columns of storeys
     * made up at random come out as the plain rule makes them, which asks both noises at every row; and the noise keeps
     * well within the bound that rests on.
     */
    @Test
    void theCarveIsThePlainRulesWhereItAsksNoNoise() {
        int[] p1 = GardensNoise.perm(SEED + 900), p2 = GardensNoise.perm(SEED + 901);
        Random r = new Random(23);
        double most = 0;
        for (int n = 0; n < 200000; n++) most = Math.max(most, Math.abs(GardensNoise.n3(p1, r.nextDouble() * 256, r.nextDouble() * 256, r.nextDouble() * 256)));
        assertTrue(most > 0.8 && most < 1.1 && most < GardensRock.N3_MAX, "the noise reaches " + most);
        GardensRock.Gates none = new GardensRock.Gates() {
            @Override
            public boolean open(int wx, int y, int wz) { return false; }

            @Override
            public boolean keep(int wx, int y, int wz) { return false; }

            @Override
            public boolean near(int wx, int wz) { return false; }
        };
        int K = GardensPlan.K, SY = GardensPlan.SY, open = 0;
        for (int n = 0; n < 3000; n++) {
            float[] floor = new float[K], ceil = new float[K], rough = new float[K];
            for (int k = 0; k < K; k++) {
                floor[k] = 6 + r.nextFloat() * (SY - 20);
                ceil[k] = floor[k] - 3 + r.nextFloat() * 40;
                rough[k] = n % 5 == 0 ? 0 : r.nextFloat() * 2.7f;
            }
            int wx = r.nextInt(4001) - 2000, wz = r.nextInt(4001) - 2000;
            boolean[] a = new boolean[SY], b = new boolean[SY];
            java.util.Arrays.fill(a, true);
            java.util.Arrays.fill(b, true);
            GardensRock.carveColumn(p1, p2, floor, ceil, rough, wx, wz, none, a, 0);
            for (int k = 0; k < K; k++) {
                if (ceil[k] - floor[k] < 1f) continue;
                for (int y = Math.max(4, (int) floor[k] - 3); y < Math.min(SY - 4, (int) ceil[k] + 6); y++) {
                    double r1 = rough[k] * GardensNoise.n3(p1, wx / 10.0, y / 8.0, wz / 10.0), r2 = 0.5 * rough[k] * GardensNoise.n3(p2, wx / 4.5, y / 4.5, wz / 4.5);
                    if (y > floor[k] + 0.2 * r2 && y < ceil[k] + r1 + r2) b[y] = false;
                }
            }
            for (int y = 0; y < GardensPlan.SEAL; y++) b[y] = b[SY - 1 - y] = true;
            assertArrayEquals(b, a, "the carve at " + wx + " " + wz);
            for (boolean s : a) if (!s) open++;
        }
        assertTrue(open > 50000, open + " blocks open");
    }

    /**
     * A block tile plans only the vent decisions round it (0.38.0): the decided tiles its window reads (3 x 3) and the
     * site tiles round those (5 x 5 at most), worked out side by side on the planners. (A slip that read the window's
     * corner as tile numbers had the planners work out site tiles by the ten thousand, all far off, before the first
     * block tile of the spawn area was made.)
     */
    @Test
    void aBlockTilePlansOnlyTheTilesRoundIt() {
        GardensField g = new Terrain(TerrainSettings.defaults(), -64, SEED).gardens;
        g.tileAt((int) Math.floor(VX), (int) Math.floor(VZ));
        long sites = g.stats.get(GardensField.S_SITES), decided = g.stats.get(GardensField.S_DECIDED);
        System.out.printf(Locale.ROOT, "aBlockTilePlansOnlyTheTilesRoundIt: %d site tiles, %d decided tiles%n", sites, decided);
        assertTrue(decided > 0, "no decided tile");
        assertTrue(decided <= 9, decided + " decided tiles");
        assertTrue(sites <= 25, sites + " site tiles");
    }

    /**
     * The field is a pure function of the seed: the per-block pass, fluid, biome and the blocks' codes and colours
     * answer the same on four threads in shuffled order, from a fresh instance whose caches fill while they ask, as on
     * one (the Deep Gardens' rows over the area, and the rows under the layer round the first way down, whose throat and
     * winding tunnel open them).
     */
    @Test
    void theFieldIsPureOnAnyThread() throws Exception {
        Terrain one = terrain();
        int bot = one.shape.bottom(Terrain.GARDENS), top = one.shape.top(Terrain.GARDENS);
        Random r = new Random(17);
        int n = 20000;
        int[][] pts = new int[n][];
        for (int k = 0; k < n; k++) {
            if (k % 4 == 3) {
                // under the layer, round the first way down (its throat and its winding tunnel)
                int x = (int) DX + r.nextInt(161) - 80, z = (int) DZ + r.nextInt(161) - 80;
                pts[k] = new int[]{x, bot + GardensField.UNDER_LO + r.nextInt(-GardensField.UNDER_LO), z};
            } else pts[k] = new int[]{AX + r.nextInt(AS), bot + r.nextInt(top - bot + 1), AZ + r.nextInt(AS)};
        }
        long[] alone = new long[n];
        for (int k = 0; k < n; k++) alone[k] = probe(one, pts[k]);
        Terrain fresh = new Terrain(TerrainSettings.defaults(), -64, SEED);
        List<Integer> order = new ArrayList<>();
        for (int k = 0; k < n; k++) order.add(k);
        Collections.shuffle(order, new Random(19));
        long[] many = new long[n];
        ExecutorService ex = Executors.newFixedThreadPool(4);
        try {
            List<Future<?>> fs = new ArrayList<>();
            for (int w = 0; w < 4; w++) {
                final int W = w;
                fs.add(ex.submit(() -> {
                    for (int i = W; i < n; i += 4) {
                        int k = order.get(i);
                        many[k] = probe(fresh, pts[k]);
                    }
                }));
            }
            for (Future<?> f : fs) f.get();
        } finally {
            ex.shutdownNow();
        }
        int differ = 0;
        String first = null;
        for (int k = 0; k < n; k++)
            if (alone[k] != many[k]) {
                differ++;
                if (first == null) first = pts[k][0] + " " + pts[k][1] + " " + pts[k][2];
            }
        assertEquals(0, differ, "points that answer differently on four threads, first at " + first);
    }

    /** What the game asks of a block of the Deep Gardens or of the rows under them, hashed. */
    static long probe(Terrain t, int[] p) {
        int x = p[0], y = p[1], z = p[2], row = y - t.shape.bottom(Terrain.GARDENS);
        long h = Double.doubleToLongBits(t.fine(x, y, z, 0.25));
        h = h * 31 + t.fluidAt(x, y, z);
        DeepBiome b = t.biomeAt(x, y, z);
        h = h * 31 + (b == null ? -1 : b.ordinal());
        if (row >= 0) {
            h = h * 31 + t.gardens.packed(x, row, z);
        } else h = h * 31 + (t.gardens.throatUnder(x, row, z) ? 1 : 0);
        return h;
    }
}
