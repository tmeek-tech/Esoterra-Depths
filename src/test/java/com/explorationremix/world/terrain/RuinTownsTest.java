package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The ruin sites (0.39.1, {@link RuinTowns}, {@link RuinRoads}, {@link SurfaceRuins}'s towns) on a made-up land: rolling
 * hills with a winding river and a few lakes. Taran's ask: ruin sites wider, laid out "more like connected towns rather
 * than one big city". The cards' first options: a main town of 7 to 10 ruins round a tall tower and two or three hamlets
 * of 4 to 7, 150 to 220 blocks apart, a site to about every 1,000 blocks; old roads between them that bend round hills
 * and water, gone in stretches, with milestones and fallen columns beside them.
 */
class RuinTownsTest {
    static final long SEED = 8675309L;
    static final int SALT = 1783920451, SPACING = 64;

    /** Hills round y 72, a river winding along z = 0 (about 14 wide) and lakes on a grid. */
    static final SurfaceRuins.Probe LAND = new SurfaceRuins.Probe() {
        @Override
        public int ground(int x, int z) {
            double h = 72 + 7 * Math.sin(x / 53.0) * Math.cos(z / 47.0) + 3 * Math.sin((x - z) / 23.0) + 2 * Math.cos(x / 11.0 + z / 17.0);
            if (river(x, z) < 12) h = Math.min(h, 60 + river(x, z) * 0.5);
            return (int) Math.floor(h);
        }

        @Override
        public int land(int x, int z) {
            if (river(x, z) < 7 || lake(x, z)) return -1;
            return SurfaceRuins.STONE;
        }

        @Override
        public boolean solid(int x, int y, int z) { return y <= ground(x, z); }
    };

    static double river(int x, int z) { return Math.abs(z - 40 * Math.sin(x / 90.0)); }

    static boolean lake(int x, int z) {
        int gx = Math.floorDiv(x + 300, 600), gz = Math.floorDiv(z + 300, 600);
        return Math.hypot(x - gx * 600 - 160, z - gz * 600 + 210) < 34;
    }

    static List<RuinTowns.Site> sites(int n) {
        List<RuinTowns.Site> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(RuinTowns.layout(SEED, SALT, SPACING, i % 20 - 10, i / 20 - 10, RuinTowns.Avoid.NONE));
        return out;
    }

    @Test
    void sitesHoldThreeOrFourTownsApartJoinedByRoads() {
        int towns = 0, roads = 0, loops = 0, threePlus = 0;
        List<RuinTowns.Site> sites = sites(400);
        for (RuinTowns.Site s : sites) {
            assertFalse(s.towns().isEmpty(), "a site with no town");
            assertTrue(s.main().main() && s.main().index() == 0, "the main town first");
            int inset = RuinTowns.INSET, x0 = s.cellX() * SPACING + inset, z0 = s.cellZ() * SPACING + inset, x1 = (s.cellX() + 1) * SPACING - inset;
            for (RuinTowns.Town t : s.towns()) {
                assertTrue(t.chunkX() >= x0 && t.chunkX() < x1 && t.chunkZ() >= z0 && t.chunkZ() < (s.cellZ() + 1) * SPACING - inset, "a town off its cell's inset");
                for (RuinTowns.Town o : s.towns())
                    if (o != t) assertTrue(RuinTowns.dist(t, o) >= RuinTowns.NEAR, "two towns " + RuinTowns.dist(t, o) + " apart");
            }
            for (RuinTowns.Road r : s.roads()) {
                double d = RuinTowns.dist(s.towns().get(r.a()), s.towns().get(r.b()));
                assertTrue(d >= RuinTowns.APART_MIN - 12 && d <= RuinTowns.APART_MAX + 12, "a road " + d + " long");
            }
            // every town is reached from the main town
            boolean[] seen = new boolean[s.towns().size()];
            seen[0] = true;
            for (int pass = 0; pass < 4; pass++)
                for (RuinTowns.Road r : s.roads()) if (seen[r.a()] || seen[r.b()]) seen[r.a()] = seen[r.b()] = true;
            for (boolean b : seen) assertTrue(b, "a town no road reaches");
            int extra = s.roads().size() - (s.towns().size() - 1);
            assertTrue(extra == 0 || extra == 1, "roads beyond a tree: " + extra);
            towns += s.towns().size();
            roads += s.roads().size();
            loops += extra;
            if (s.towns().size() >= 3) threePlus++;
        }
        System.out.printf("%d sites: %.2f towns and %.2f roads each, a loop in %.0f%%, three towns or more in %.0f%%%n", sites.size(),
                towns / (double) sites.size(), roads / (double) sites.size(), 100.0 * loops / sites.size(), 100.0 * threePlus / sites.size());
        assertTrue(threePlus >= sites.size() * 0.9, "sites with three towns or more: " + threePlus);
    }

    @Test
    void townsKeepOutOfForbiddenChunks() {
        // a village's surroundings: every chunk with chunkX mod 34 within 8 of 17
        RuinTowns.Avoid avoid = (x, z) -> Math.abs(Math.floorMod(x, 34) - 17) <= 8;
        int towns = 0;
        for (int i = 0; i < 200; i++) {
            RuinTowns.Site s = RuinTowns.layout(SEED, SALT, SPACING, i % 20 - 10, i / 20 - 5, avoid);
            for (RuinTowns.Town t : s.towns()) assertFalse(avoid.forbidden(t.chunkX(), t.chunkZ()), "a town in a forbidden chunk");
            towns += s.towns().size();
        }
        assertTrue(towns >= 200 * 2.5, "towns where half the land is forbidden: " + towns);
    }

    // ================================================================================================ the towns and roads

    /** A site's towns planned as the game plans them: each with its halves of the roads to the towns that stand. */
    static Map<Integer, SurfaceRuins.Pocket> plan(RuinTowns.Site site) { return plan(site, LAND); }

    static Map<Integer, SurfaceRuins.Pocket> plan(RuinTowns.Site site, SurfaceRuins.Probe land) {
        Map<Integer, SurfaceRuins.Pocket> out = new HashMap<>();
        for (RuinTowns.Town t : site.towns()) {
            List<SurfaceRuins.RoadEnd> ends = new ArrayList<>();
            for (RuinTowns.Road r : site.roads(t.index())) {
                RuinTowns.Town o = site.towns().get(r.other(t.index()));
                if (SurfaceRuins.stands(seed(o), o.x(), o.z(), land)) ends.add(new SurfaceRuins.RoadEnd(o.x(), o.z(), r.seed()));
            }
            SurfaceRuins.Pocket p = SurfaceRuins.plan(seed(t), t.x(), t.z(), land, t.main() ? SurfaceRuins.Settings.MAIN : SurfaceRuins.Settings.HAMLET, ends);
            assertEquals(p != null, SurfaceRuins.stands(seed(t), t.x(), t.z(), land), "a town planned where it does not stand, or the other way");
            if (p != null) out.put(t.index(), p);
        }
        return out;
    }

    static long seed(RuinTowns.Town t) { return Hashing.mix(SEED, 0x5255494e53L, t.chunkX(), t.chunkZ()); }

    @Test
    void roadHalvesMeetAndKeepOffWaterAndRuins() {
        int halves = 0, met = 0, pieces = 0, waysides = 0, milestones = 0;
        double length = 0;
        for (RuinTowns.Site site : sites(60)) {
            Map<Integer, SurfaceRuins.Pocket> towns = plan(site);
            for (RuinTowns.Road r : site.roads()) {
                SurfaceRuins.Pocket a = towns.get(r.a()), b = towns.get(r.b());
                if (a == null || b == null) continue;
                int[] ea = end(a, site, r.a(), r.b()), eb = end(b, site, r.b(), r.a());
                if (ea != null) halves++;
                if (eb != null) halves++;
                if (ea != null && eb != null && ea[0] == eb[0] && ea[1] == eb[1]) met++;
            }
            for (Map.Entry<Integer, SurfaceRuins.Pocket> e : towns.entrySet()) {
                SurfaceRuins.Pocket p = e.getValue();
                RuinTowns.Town t = site.towns().get(e.getKey());
                if (t.main()) assertTrue(p.town().get(0).tall, "the main town's centrepiece is the tall tower");
                for (SurfaceRuins.Site s : p.sites()) {
                    // every piece within the eight chunks round its start the game lets a structure reach
                    assertTrue(s.x0 >= t.chunkX() * 16 - 128 && s.x1() <= t.chunkX() * 16 + 15 + 128
                            && s.z0 >= t.chunkZ() * 16 - 128 && s.z1() <= t.chunkZ() * 16 + 15 + 128, s.describe() + " out of its start's reach");
                    if (s.kind == SurfaceRuins.Kind.ROAD) {
                        pieces++;
                        length += Math.hypot(s.bx - s.ax, s.bz - s.az);
                        for (int q = 0; q <= 8; q++) {
                            int x = (int) Math.round(s.ax + (s.bx - s.ax) * q / 8.0), z = (int) Math.round(s.az + (s.bz - s.az) * q / 8.0);
                            // (it may graze a shore by a block, where the game lays no stone in the water)
                            boolean open = LAND.land(x, z) < 0 && LAND.land(x + 1, z) < 0 && LAND.land(x - 1, z) < 0 && LAND.land(x, z + 1) < 0
                                    && LAND.land(x, z - 1) < 0;
                            assertFalse(open, "a road over water at " + x + " " + z + ": " + s.describe());
                        }
                        for (SurfaceRuins.Site o : p.sites())
                            if (!o.kind.way() && !o.has(SurfaceRuins.WAYSIDE))
                                assertFalse(crosses(s, o), "a road through " + o.describe());
                    }
                    if (s.has(SurfaceRuins.WAYSIDE)) {
                        waysides++;
                        if (s.kind == SurfaceRuins.Kind.MILESTONE) milestones++;
                    }
                }
            }
        }
        System.out.printf("%d road halves, %d roads met in the middle; %d pieces, %.0f blocks of road (%.1f a piece); %d remains by them (%.1f per 100 blocks), "
                + "%d milestones%n", halves, met, pieces, length, length / Math.max(1, pieces), waysides, 100 * waysides / Math.max(1, length), milestones);
        assertTrue(halves > 40, "road halves planned: " + halves);
        assertTrue(met >= halves / 2 * 0.6, "roads whose halves meet: " + met + " of " + halves / 2);
        double per100 = 100 * waysides / Math.max(1, length);
        assertTrue(per100 > 0.8 && per100 < 3.2, "remains per 100 blocks of road: " + per100);
        assertTrue(milestones > waysides * 0.25 && milestones < waysides * 0.6, "milestones among the remains: " + milestones + " of " + waysides);
    }

    /** For land seen from afar a town is planned without its paths and roads, which are most of the work (0.50.9): its ruins are the very same. */
    @Test
    void aTownWithoutItsRoadsIsTheSame() {
        SurfaceRuins.Probe afar = new SurfaceRuins.Probe() {
            @Override public int ground(int x, int z) { return LAND.ground(x, z); }
            @Override public int land(int x, int z) { return LAND.land(x, z); }
            @Override public boolean solid(int x, int y, int z) { return LAND.solid(x, y, z); }
            @Override public boolean ways() { return false; }
        };
        int ways = 0;
        for (RuinTowns.Site site : sites(20)) {
            Map<Integer, SurfaceRuins.Pocket> near = plan(site), far = plan(site, afar);
            assertEquals(near.keySet(), far.keySet());
            for (int t : near.keySet()) {
                ways += near.get(t).sites().size() - near.get(t).town().size();
                assertEquals(near.get(t).town().stream().map(SurfaceRuins.Site::describe).toList(), far.get(t).sites().stream().map(SurfaceRuins.Site::describe).toList());
            }
        }
        assertTrue(ways > 100, "paths, roads and what stands by them, planned for those near by: " + ways);
    }

    /** How far a place lies from the nearest way into the caves of a land full of them: a pit or a long mouth to about every 100 chunks. */
    static double opening(int x, int z) {
        double best = SurfaceRuins.Probe.FAR;
        int gx = Math.floorDiv(x, 160), gz = Math.floorDiv(z, 160);
        for (int i = gx - 1; i <= gx + 1; i++) for (int j = gz - 1; j <= gz + 1; j++) {
            long h = Hashing.mix(77L, i, j, 0);
            double cx = i * 160 + 80 + 50 * Math.sin(h % 1000), cz = j * 160 + 80 + 50 * Math.cos(h % 1000), a = h % 777, r = 6 + (h & 3);
            double half = (h & 4) == 0 ? 0 : 14, dx = half * Math.cos(a), dz = half * Math.sin(a);
            best = Math.min(best, RuinTowns.toSegment(x + 0.5, z + 0.5, cx - dx, cz - dz, cx + dx, cz + dz) - r);
        }
        return best;
    }

    /** Ruins and roads stop a few blocks short of the ways into the caves (0.45.9), and as many towns stand as without any. */
    @Test
    void nothingIsBuiltAtTheEdgeOfAWayIntoTheCaves() {
        SurfaceRuins.Probe land = new SurfaceRuins.Probe() {
            @Override public int ground(int x, int z) { return LAND.ground(x, z); }
            @Override public int land(int x, int z) { return LAND.land(x, z); }
            @Override public boolean solid(int x, int y, int z) { return LAND.solid(x, y, z); }
            @Override public double opening(int x, int z) { return RuinTownsTest.opening(x, z); }
        };
        int towns = 0, townsWas = 0, ruins = 0, ruinsWas = 0, nearWas = 0, roads = 0, roadsWas = 0, overWas = 0;
        for (RuinTowns.Site site : sites(60)) {
            for (SurfaceRuins.Pocket p : plan(site).values()) {
                townsWas++;
                for (SurfaceRuins.Site s : p.sites()) {
                    if (s.kind == SurfaceRuins.Kind.ROAD) {
                        roadsWas++;
                        if (opening((s.ax + s.bx) / 2, (s.az + s.bz) / 2) < RimGap.GAP) overWas++;
                    } else if (!s.kind.way()) {
                        ruinsWas++;
                        if (!RimGap.clear(RuinTownsTest::opening, s.x0, s.z0, s.x1(), s.z1())) nearWas++;
                    }
                }
            }
            for (SurfaceRuins.Pocket p : plan(site, land).values()) {
                towns++;
                for (SurfaceRuins.Site s : p.sites()) {
                    if (s.kind == SurfaceRuins.Kind.ROAD) {
                        roads++;
                        for (int q = 0; q <= 8; q++) {
                            int x = (int) Math.round(s.ax + (s.bx - s.ax) * q / 8.0), z = (int) Math.round(s.az + (s.bz - s.az) * q / 8.0);
                            assertTrue(opening(x, z) > RimGap.GAP - 1, "a road " + opening(x, z) + " from an opening at " + x + " " + z + ": " + s.describe());
                        }
                    } else if (!s.kind.way()) {
                        ruins++;
                        for (int x = s.x0; x <= s.x1(); x++) for (int z = s.z0; z <= s.z1(); z++)
                            assertTrue(opening(x, z) >= RimGap.GAP, s.describe() + ": " + opening(x, z) + " from an opening at " + x + " " + z);
                    }
                }
            }
        }
        System.out.printf("%d towns with %d ruins and %d pieces of road; where nothing keeps off, %d with %d and %d, %d ruins and %d pieces of road too near an opening%n", towns,
                ruins, roads, townsWas, ruinsWas, roadsWas, nearWas, overWas);
        assertTrue(nearWas > 20 && overWas > 20, "a land with too few openings to tell: " + nearWas + ", " + overWas);
        assertTrue(towns >= 0.97 * townsWas && ruins >= 0.95 * ruinsWas && roads >= 0.9 * roadsWas, "towns, ruins or roads lost");
    }

    /** Where a town's half of a road ends: the end of its last piece nearest the road's middle, or null without one. */
    static int[] end(SurfaceRuins.Pocket p, RuinTowns.Site site, int town, int other) {
        RuinTowns.Town t = site.towns().get(town), o = site.towns().get(other);
        double mx = (t.x() + o.x()) / 2.0, mz = (t.z() + o.z()) / 2.0;
        int[] best = null;
        double bd = 40;
        for (SurfaceRuins.Site s : p.of(SurfaceRuins.Kind.ROAD)) {
            double d = Math.hypot(s.bx - mx, s.bz - mz);
            if (d < bd) {
                bd = d;
                best = new int[]{s.bx, s.bz};
            }
        }
        return best;
    }

    /** Whether a road piece's band crosses a ruin's footprint. */
    static boolean crosses(SurfaceRuins.Site road, SurfaceRuins.Site ruin) {
        for (int x = ruin.x0; x <= ruin.x1(); x++)
            for (int z = ruin.z0; z <= ruin.z1(); z++)
                if (RuinTowns.toSegment(x + 0.5, z + 0.5, road.ax + 0.5, road.az + 0.5, road.bx + 0.5, road.bz + 0.5) <= RuinRoads.HALF_WIDTH) return true;
        return false;
    }

    @Test
    void theSameSiteEveryTime() {
        RuinTowns.Site a = RuinTowns.layout(SEED, SALT, SPACING, 3, -2, RuinTowns.Avoid.NONE), b = RuinTowns.layout(SEED, SALT, SPACING, 3, -2, RuinTowns.Avoid.NONE);
        assertEquals(a, b);
        Map<Integer, SurfaceRuins.Pocket> pa = plan(a), pb = plan(b);
        assertEquals(pa.keySet(), pb.keySet());
        for (int k : pa.keySet())
            assertEquals(pa.get(k).sites().stream().map(SurfaceRuins.Site::describe).toList(), pb.get(k).sites().stream().map(SurfaceRuins.Site::describe).toList());
    }

    @Test
    void aRouteGoesRoundALake() {
        // flat land with a round lake between the ends: the route bends round it, and goes no further than it must
        RuinRoads.Way way = (x, z) -> Math.hypot(x, z) < 30 ? Integer.MIN_VALUE : 64;
        List<int[]> pts = RuinRoads.route(-80, 0, 80, 0, way, -120, -120, 120, 120);
        assertNotNull(pts);
        int[] last = pts.get(pts.size() - 1);
        assertEquals(80, last[0]);
        assertEquals(0, last[1]);
        for (int[] p : pts) assertTrue(Math.hypot(p[0], p[1]) >= 30, "the route crosses the lake");
        double len = RuinRoads.length(RuinRoads.straighten(pts, way, 40));
        assertTrue(len < 160 + 40, "the way round is " + len + " long");
    }

    // ================================================================================================ a picture

    /** A site's plan from above, for a look at its layout (build/ruin-towns/site-*.png): land, water, roads, ruins. */
    @Test
    void sitePictures() throws IOException {
        File dir = new File("build/ruin-towns");
        dir.mkdirs();
        int drawn = 0;
        for (RuinTowns.Site site : sites(40)) {
            if (site.towns().size() < 4 && drawn < 2) continue;
            if (drawn >= 3) break;
            Map<Integer, SurfaceRuins.Pocket> towns = plan(site);
            int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
            for (RuinTowns.Town t : site.towns()) {
                minX = Math.min(minX, t.x() - 140);
                minZ = Math.min(minZ, t.z() - 140);
                maxX = Math.max(maxX, t.x() + 140);
                maxZ = Math.max(maxZ, t.z() + 140);
            }
            int w = maxX - minX, h = maxZ - minZ;
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < w; x++)
                for (int z = 0; z < h; z++) {
                    int wx = minX + x, wz = minZ + z;
                    int g = LAND.ground(wx, wz);
                    int shade = Math.max(0, Math.min(255, 70 + (g - 60) * 6));
                    img.setRGB(x, z, LAND.land(wx, wz) < 0 ? 0x2a4f7a : (shade / 3) << 16 | shade << 8 | (shade / 3));
                }
            for (SurfaceRuins.Pocket p : towns.values())
                for (SurfaceRuins.Site s : p.sites()) {
                    int colour = s.kind == SurfaceRuins.Kind.ROAD ? 0xb8b8b8 : s.kind == SurfaceRuins.Kind.PATH ? 0x8a8a8a
                            : s.has(SurfaceRuins.WAYSIDE) ? 0xffffff : s.has(SurfaceRuins.CENTRE) ? 0xffffff : 0xdedede;
                    if (s.kind.way()) {
                        double len = Math.hypot(s.bx - s.ax, s.bz - s.az);
                        for (double t = 0; t <= len; t += 0.5)
                            for (int o = -1; o <= 1; o++) {
                                double nx = len > 0 ? -(s.bz - s.az) / len : 0, nz = len > 0 ? (s.bx - s.ax) / len : 0;
                                int x = (int) Math.round(s.ax + (s.bx - s.ax) * t / Math.max(len, 1) + nx * o) - minX;
                                int z = (int) Math.round(s.az + (s.bz - s.az) * t / Math.max(len, 1) + nz * o) - minZ;
                                if (x >= 0 && z >= 0 && x < w && z < h && (s.kind == SurfaceRuins.Kind.ROAD || o == 0)) img.setRGB(x, z, colour);
                            }
                    } else {
                        for (int x = s.x0; x <= s.x1(); x++)
                            for (int z = s.z0; z <= s.z1(); z++) {
                                int ix = x - minX, iz = z - minZ;
                                boolean edge = x == s.x0 || x == s.x1() || z == s.z0 || z == s.z1();
                                if (ix >= 0 && iz >= 0 && ix < w && iz < h && (edge || s.has(SurfaceRuins.CENTRE))) img.setRGB(ix, iz, colour);
                            }
                    }
                }
            ImageIO.write(img, "png", new File(dir, "site-" + drawn + ".png"));
            drawn++;
        }
        assertTrue(drawn > 0);
    }
}
