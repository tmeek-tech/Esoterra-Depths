package com.explorationremix.world.surface;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The biome overhaul's sub-biome stage ({@link SubBiomes}, 0.39.8) on made-up land: parts take their share of their
 * parent in patches a few hundred blocks across (the size card's 300 to 800), edges line only their own side of a
 * border and as far out as told, hidden landscapes are rare, whole and only where their land holds their middle, the
 * height bands keep each to its heights, and all of it is the same for a seed every time.
 */
class SubBiomesTest {
    private static final long SEED = 8675309L;
    private static final FakeBiome PLAINS = new FakeBiome("plains"), FOREST = new FakeBiome("forest"),
            MEADOW = new FakeBiome("meadow"), HEATH = new FakeBiome("pale_heath"), DOWNS = new FakeBiome("boulder_downs"),
            EDGE = new FakeBiome("forest_edge"), HIDDEN = new FakeBiome("hidden"), HIGH = new FakeBiome("high_part");
    private static final List<Holder<Biome>> LANDS = List.of(PLAINS, FOREST, MEADOW);

    private static SubBiome part(FakeBiome b, FakeBiome parent, float weight, HeightBands.Band... bands) {
        return new SubBiome(b, parent, Optional.empty(), SubBiome.Kind.PART, weight, List.of(bands), Optional.empty(),
                SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), false);
    }

    private static SubBiome edge(FakeBiome b, FakeBiome parent, FakeBiome with, int min, int max) {
        return new SubBiome(b, parent, Optional.empty(), SubBiome.Kind.EDGE, 0, List.of(), Optional.of(HolderSet.direct(with)),
                new SubBiome.Range(min, max), 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), false);
    }

    private static SubBiome hidden(FakeBiome b, FakeBiome parent, int spacing, int min, int max) {
        return new SubBiome(b, parent, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, spacing, new SubBiome.Range(min, max), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false);
    }

    private static SubBiome warped(FakeBiome b, FakeBiome parent, int spacing, int min, int max, int warp) {
        return new SubBiome(b, parent, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, spacing, new SubBiome.Range(min, max), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, warp);
    }

    private static SubBiomes subs(long seed, SubBiomes.Land land, SubBiome... entries) {
        return new SubBiomes(seed, land, List.of(entries), LANDS, true);
    }

    @Test
    void snowLineFollowsTheSeedAndTemperatureEvenInsideAHiddenSite() {
        SubBiome cap = new SubBiome(HIGH, MEADOW, Optional.empty(), SubBiome.Kind.BAND, 0,
                List.of(HeightBands.Band.SNOW), Optional.empty(), SubBiome.Range.NONE, 0, SubBiome.Range.NONE,
                List.of(), List.of(SubBiome.Inherit.FEATURES, SubBiome.Inherit.CARVERS, SubBiome.Inherit.SPAWNS), Optional.empty(), false);
        SubBiomes s = subs(SEED, (x, z) -> MEADOW, hidden(HIDDEN, MEADOW, 900, 170, 240), cap);
        int hidden = 0;
        for (int x = -2800; x < 2800; x += 23) for (int z = -1900; z < 1900; z += 31) {
            for (double temp : new double[]{-0.7, 0.0, 0.48}) {
                int line = (int) Math.ceil(s.bands().floorOf(HeightBands.Band.SNOW, x, z, temp));
                Holder<Biome> below = s.resolve(MEADOW, x, z, line - 1, temp);
                if (below == HIDDEN) hidden++;
                assertNotSame(HIGH, below);
                assertSame(HIGH, s.resolve(MEADOW, x, z, line, temp));
                assertSame(FOREST, s.resolve(FOREST, x, z, line + 1, temp));
            }
        }
        assertTrue(hidden > 0);
    }

    @Test
    void withoutSubBiomesEveryColumnKeepsItsBiome() {
        SubBiomes s = new SubBiomes(SEED, (x, z) -> PLAINS, List.of(), LANDS, true);
        assertTrue(s.isEmpty());
        assertTrue(s.all().isEmpty());
        for (int x = -2000; x <= 2000; x += 97) assertSame(PLAINS, s.resolve(PLAINS, x, 13 * x, 30, 0.1));
        SubBiomes off = new SubBiomes(SEED, (x, z) -> PLAINS, List.of(part(HEATH, PLAINS, 0.5F)), LANDS, false);
        assertTrue(off.isEmpty(), "switched off: no parent is split");
        assertSame(PLAINS, off.resolve(PLAINS, 100, 100, 30, 0.1));
    }

    @Test
    void partsTakeTheirShareOfTheirParentOnly() {
        SubBiomes s = subs(SEED, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.2F), part(DOWNS, PLAINS, 0.15F));
        assertEquals(Set.of(HEATH, DOWNS), s.all());
        assertTrue(s.splits(PLAINS));
        assertFalse(s.splits(FOREST));
        Map<Holder<Biome>, Integer> count = new HashMap<>();
        int n = 0;
        for (int x = -6400; x <= 6400; x += 64) {
            for (int z = -6400; z <= 6400; z += 64) {
                count.merge(s.resolve(PLAINS, x, z, 20, 0), 1, Integer::sum);
                n++;
                assertSame(FOREST, s.resolve(FOREST, x, z, 20, 0), "a forest has no parts");
            }
        }
        double heath = count.getOrDefault(HEATH, 0) / (double) n, downs = count.getOrDefault(DOWNS, 0) / (double) n;
        System.out.printf("parts: pale heath %.3f (0.2), boulder downs %.3f (0.15), plains %.3f%n", heath, downs, count.get(PLAINS) / (double) n);
        assertEquals(0.2, heath, 0.06);
        assertEquals(0.15, downs, 0.06);
    }

    @Test
    void patchesAreAFewHundredBlocksAcross() {
        SubBiomes s = subs(SEED, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.3F));
        // the mean chord of a patch along lines through the land
        long runs = 0, length = 0;
        for (int z = -8000; z <= 8000; z += 1000) {
            long cell = s.partCell(-20000, z);
            int run = 0;
            for (int x = -20000; x <= 20000; x += 4) {
                long c = s.partCell(x, z);
                if (c != cell) {
                    if (run > 0) {
                        runs++;
                        length += run;
                    }
                    run = 0;
                    cell = c;
                }
                run += 4;
            }
        }
        double mean = length / (double) runs;
        System.out.printf("patches: a mean chord of %.0f blocks over %d crossings%n", mean, runs);
        assertTrue(mean > 250 && mean < 800, "patches " + mean + " blocks across");
    }

    @Test
    void edgesLineTheirOwnSideOfABorderAsFarAsTold() {
        SubBiomes.Land land = (x, z) -> x < 0 ? FOREST : PLAINS;
        SubBiomes s = subs(SEED, land, edge(EDGE, FOREST, PLAINS, 16, 32));
        for (int z = -3000; z <= 3000; z += 37) {
            for (int x = -12; x <= -1; x++) assertSame(EDGE, s.resolve(FOREST, x, z, 20, 0), "the forest's rim at " + x + " " + z);
            for (int x = -80; x <= -41; x += 3) assertSame(FOREST, s.resolve(FOREST, x, z, 20, 0), "deep in the forest at " + x + " " + z);
            for (int x = 0; x <= 60; x += 5) assertSame(PLAINS, s.resolve(PLAINS, x, z, 20, 0), "the plains' side at " + x + " " + z);
        }
        // between its least and most width the edge wanders
        Set<Integer> reach = new HashSet<>();
        for (int z = -3000; z <= 3000; z += 8) {
            int x = -1;
            while (x > -60 && s.resolve(FOREST, x, z, 20, 0) == EDGE) x--;
            reach.add(-x - 1);
        }
        System.out.println("edge reaches " + new java.util.TreeSet<>(reach));
        assertTrue(reach.size() >= 4, "the edge's width hardly changes: " + reach);
        assertTrue(reach.stream().mapToInt(Integer::intValue).max().getAsInt() >= 26, "the edge never reaches near its most: " + reach);
        assertTrue(reach.stream().mapToInt(Integer::intValue).min().getAsInt() >= 14, "the edge falls short of its least: " + reach);
    }

    @Test
    void edgeDepthFollowsTheNearestBorderInEitherDirection() {
        SubBiome rule = edge(EDGE, FOREST, PLAINS, 32, 32);
        // A 96-block strip of forest. On one side a diagonal ray meets the border before the nearer axial ray is tried.
        SubBiomes s = subs(SEED, (x, z) -> Math.abs(x) < 48 ? FOREST : PLAINS, rule);
        for (int d = 2; d <= 32; d += 2) {
            for (int x : new int[]{-48 + d, 48 - d}) {
                Holder<Biome> biome = s.resolve(FOREST, x, 0, 20, 0);
                assertSame(EDGE, biome);
                assertEquals(d / 32.0, s.edgeDepth(FOREST, biome, x, 0), 1e-9, "x " + x);
            }
        }
        assertEquals(-1, s.edgeDepth(FOREST, FOREST, 0, 0));
        assertEquals(-1, s.edgeDepth(FOREST, HIDDEN, 42, 0));
        assertEquals(-1, s.edgeDepth(PLAINS, PLAINS, 54, 0));
    }

    @Test
    void edgeDepthScalesWithTheWidthThatActuallyTookTheColumn() {
        SubBiome rule = edge(EDGE, FOREST, PLAINS, 16, 48);
        SubBiomes s = subs(SEED, (x, z) -> x < 0 ? FOREST : PLAINS, rule);
        Set<Double> depths = new HashSet<>();
        for (int z = -1000; z <= 1000; z += 20) {
            Holder<Biome> biome = s.resolve(FOREST, -14, z, 20, 0);
            double depth = s.edgeDepth(FOREST, biome, -14, z);
            assertEquals(14.0 / s.edgeWidth(rule, -14, z), depth, 1e-9);
            depths.add(depth);
        }
        assertTrue(depths.size() > 4, "the same distance should differ along a wandering edge");
    }

    @Test
    void treesAndGrassTaperInOppositeDirectionsOnlyOnAnEdge() {
        EdgeDepthFilter.Ramp trees = EdgeDepthFilter.Ramp.CODEC.codec().parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"low\":0.25,\"high\":0.75}")).result().orElseThrow();
        EdgeDepthFilter.Ramp grass = new EdgeDepthFilter.Ramp(0.25, 0.75, true, 0.2);
        assertEquals(0, trees.keep(0.1));
        assertEquals(0.15625, trees.keep(0.375)); // a quarter of the way through a smooth ramp
        assertEquals(0.5, trees.keep(0.5));
        assertEquals(1, trees.keep(0.9));
        assertEquals(1, grass.keep(0.1));
        assertEquals(0.6, grass.keep(0.5), 1e-9);
        assertEquals(0.2, grass.keep(0.9));
        assertEquals(0, grass.keep(-1));
        assertTrue(EdgeDepthFilter.Ramp.CODEC.codec().parse(JsonOps.INSTANCE,
                JsonParser.parseString("{\"low\":0.75,\"high\":0.25}")).error().isPresent());
    }

    @Test
    void hiddenLandscapesAreRareWholeAndOnlyWhereTheirLandHoldsTheirMiddle() {
        SubBiomes.Land land = (x, z) -> Math.floorMod(Math.floorDiv(z, 3000), 2) == 0 ? PLAINS : FOREST;
        SubBiomes s = subs(SEED, land, hidden(HIDDEN, PLAINS, 1024, 160, 240));
        int covered = 0, plains = 0;
        Set<Long> middles = new HashSet<>();
        for (int x = -8192; x < 8192; x += 16) {
            for (int z = -8192; z < 8192; z += 16) {
                Holder<Biome> l = land.land(x, z);
                if (l != PLAINS) continue;
                plains++;
                if (s.resolve(PLAINS, x, z, 20, 0) != HIDDEN) continue;
                covered++;
                int[] m = s.site(s.all().contains(HIDDEN) ? hidden(HIDDEN, PLAINS, 1024, 160, 240) : null, saltOf(s), x, z);
                assertNotNull(m, "a covered column with no site at " + x + " " + z);
                assertSame(PLAINS, land.land(m[0], m[1]), "a site's middle off its land at " + m[0] + " " + m[1]);
                double d = Math.hypot(x - m[0], z - m[1]);
                assertTrue(d <= 120 * 1.25 + 1, "a column " + d + " from its site's middle");
                middles.add(((long) m[0] << 32) ^ (m[1] & 0xffffffffL));
            }
        }
        double share = covered / (double) plains;
        System.out.printf("hidden: %d sites, %.4f of the plains%n", middles.size(), share);
        assertTrue(share > 0.005 && share < 0.08, "hidden share " + share);
        // one site in each 1,024-block cell that holds plains where a try lands: 256 cells, half of them over the plains
        // and a third of them across a border (0.39.9: a site tries a few spots for its land), so about 128 to 210
        assertTrue(middles.size() >= 110 && middles.size() <= 220, middles.size() + " sites");
    }

    @Test
    void aHiddenLandscapeOfARareLandStillFindsItInMostCells() {
        // meadows in 220-block squares every 700 blocks: a tenth of the land, as rare as the pack's meadows
        SubBiomes.Land land = (x, z) -> Math.floorMod(x, 700) < 220 && Math.floorMod(z, 700) < 220 ? MEADOW : PLAINS;
        SubBiome entry = hidden(HIDDEN, MEADOW, 2000, 140, 240);
        SubBiomes s = new SubBiomes(SEED, land, List.of(entry), LANDS, true);
        long salt = saltOf(s);
        int cells = 0, sites = 0;
        for (int i = -10; i < 10; i++) {
            for (int j = -10; j < 10; j++) {
                cells++;
                long[] m = s.middle(entry, salt, i, j);
                if (m.length == 0) continue;
                sites++;
                assertSame(MEADOW, land.land((int) m[0], (int) m[1]), "a site's middle off its land");
            }
        }
        System.out.printf("rare land: %d sites in %d cells%n", sites, cells);
        // one try finds a meadow in a tenth of the cells; eight in more than half
        assertTrue(sites >= cells * 0.4, sites + " sites in " + cells + " cells");
    }

    /** 0.43.3, the reed marshes: small clearings with arms and bays, none of them a disc. */
    @Test
    void aWarpedLandscapeKeepsItsPlaceAndSizeAndLosesItsRoundOutline() {
        SubBiomes round = subs(SEED, (x, z) -> PLAINS, warped(HIDDEN, PLAINS, 340, 80, 140, 0));
        SubBiomes warped = subs(SEED, (x, z) -> PLAINS, warped(HIDDEN, PLAINS, 340, 80, 140, 48));
        double[][] seen = new double[2][];
        int k = 0;
        for (SubBiomes s : List.of(round, warped)) {
            double area = 0, rough = 0;
            List<SubBiomes.Site> sites = s.sitesWithin(HIDDEN, 0, 0, 1700);
            for (SubBiomes.Site site : sites) {
                assertSame(HIDDEN, s.resolve(PLAINS, site.x(), site.z(), 20, 0), "a site off its own middle");
                int n = 0;
                double sum = 0, sum2 = 0;
                for (int dx = -190; dx <= 190; dx += 4) for (int dz = -190; dz <= 190; dz += 4) {
                    SubBiomes.Site at = s.siteOf(HIDDEN, site.x() + dx, site.z() + dz);
                    if (at == null || at.x() != site.x() || at.z() != site.z()) continue;
                    assertTrue(Math.hypot(dx, dz) <= site.radius() * 1.3 + 96, "a column too far from its site");
                    n++;
                }
                // how far the outline lies from the middle, along 32 rays: the last covered step of each
                for (int a = 0; a < 32; a++) {
                    double th = a * Math.PI / 16, last = 0;
                    for (double d = 0; d < 190; d += 2) {
                        SubBiomes.Site at = s.siteOf(HIDDEN, site.x() + (int) Math.round(d * Math.cos(th)), site.z() + (int) Math.round(d * Math.sin(th)));
                        if (at != null && at.x() == site.x() && at.z() == site.z()) last = d;
                    }
                    sum += last;
                    sum2 += last * last;
                }
                double mean = sum / 32;
                area += n * 16.0;
                rough += Math.sqrt(Math.max(0, sum2 / 32 - mean * mean)) / mean;
            }
            seen[k++] = new double[]{sites.size(), area / sites.size(), rough / sites.size()};
        }
        System.out.printf("hidden outlines: round %s, warped %s (sites, mean area, how uneven)%n",
                java.util.Arrays.toString(seen[0]), java.util.Arrays.toString(seen[1]));
        assertEquals(seen[0][0], seen[1][0], "the same sites");
        assertEquals(1, seen[1][1] / seen[0][1], 0.15, "about the same size");
        assertTrue(seen[1][2] > 0.17 && seen[1][2] > 1.8 * seen[0][2], "still round: " + seen[1][2] + " against " + seen[0][2]);
    }

    /** The salt SubBiomes gives a hidden landscape: worked out as it does, from the seed and the biome's id (none here). */
    private static long saltOf(SubBiomes s) {
        return com.explorationremix.world.terrain.Hashing.mix(SEED, 0x41D, 0, 0);
    }

    @Test
    void heightBandsKeepAPartToItsHeights() {
        SubBiomes s = subs(SEED, (x, z) -> MEADOW, part(HIGH, MEADOW, 1.0F, HeightBands.Band.MONTANE));
        HeightBands b = s.bands();
        int low = 0, high = 0;
        for (int x = -3000; x <= 3000; x += 61) {
            for (int z = -3000; z <= 3000; z += 61) {
                if (b.band(x, z, 10, 0) == HeightBands.Band.LOWLAND) {
                    assertSame(MEADOW, s.resolve(MEADOW, x, z, 10, 0));
                    low++;
                }
                if (b.band(x, z, 125, 0) == HeightBands.Band.MONTANE) {
                    assertSame(HIGH, s.resolve(MEADOW, x, z, 125, 0));
                    high++;
                }
            }
        }
        assertTrue(low > 1000 && high > 1000, low + " lowland and " + high + " montane columns");
    }

    @Test
    void aBandCanStartHigherThanItsBandDoes() {
        // the Cloud Forest: a hot land's foothills, but only from a height of its own
        SubBiome cloud = new SubBiome(HIGH, MEADOW, Optional.empty(), SubBiome.Kind.BAND, 0, List.of(HeightBands.Band.FOOTHILLS, HeightBands.Band.MONTANE,
                HeightBands.Band.ALPINE, HeightBands.Band.SNOW), Optional.empty(), SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(),
                SubBiome.Inherit.ALL, Optional.empty(), false, 0, 55);
        SubBiomes s = subs(SEED, (x, z) -> MEADOW, cloud);
        int foothills = 0, up = 0;
        for (int x = -2000; x <= 2000; x += 61) {
            for (int z = -2000; z <= 2000; z += 61) {
                for (int above = 20; above <= 200; above += 6) {
                    double level = s.bands().level(x, z, above, 0.36);
                    Holder<Biome> got = s.resolve(MEADOW, x, z, above, 0.36);
                    assertSame(level >= 55 ? HIGH : MEADOW, got, "at " + above + ", level " + level);
                    if (level >= 55) up++;
                    else if (s.bands().band(x, z, above, 0.36) == HeightBands.Band.FOOTHILLS) foothills++;
                }
            }
        }
        assertTrue(up > 10000 && foothills > 1000, up + " in the clouds, " + foothills + " foothills under them");
    }

    @Test
    void onlyASubBiomeThatSaysSoTakesItsParentsGround() {
        // the Dune Sea is desert sand to the surface rules; a heath keeps the ground an unknown biome gets
        SubBiome dunes = new SubBiome(DOWNS, PLAINS, Optional.empty(), SubBiome.Kind.PART, 0.3F, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), true);
        SubBiomes s = subs(SEED, (x, z) -> PLAINS, dunes, part(HEATH, PLAINS, 0.3F));
        assertTrue(s.sharesGround());
        assertSame(PLAINS, s.ground(DOWNS));
        assertSame(HEATH, s.ground(HEATH));
        assertSame(PLAINS, s.ground(PLAINS));
        assertSame(FOREST, s.ground(FOREST));
        // none asks: the surface rules are left alone
        assertFalse(subs(SEED, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.3F)).sharesGround());
        // and with the sub-biomes switched off nothing is shared, whatever the files say
        SubBiomes off = new SubBiomes(SEED, (x, z) -> PLAINS, List.of(dunes), LANDS, false);
        assertFalse(off.sharesGround());
        assertSame(DOWNS, off.ground(DOWNS));
    }

    /** 0.46.0: a land of its own between the game's, which only the land layout puts somewhere. */
    @Test
    void aZoneTakesNoPartOfItsParentAndMayBeSplitItself() {
        FakeBiome gold = new FakeBiome("goldgrass");
        SubBiome zone = new SubBiome(gold, PLAINS, Optional.empty(), SubBiome.Kind.ZONE, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), false);
        SubBiome downs = new SubBiome(DOWNS, PLAINS, Optional.of(HolderSet.direct(gold)), SubBiome.Kind.PART, 0.4F, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), false);
        SubBiomes s = new SubBiomes(SEED, (x, z) -> x < 0 ? PLAINS : gold, List.of(zone, downs), List.of(PLAINS, FOREST, MEADOW, gold), true);
        assertEquals(Set.of(gold, DOWNS), s.all());
        int split = 0, n = 0;
        for (int x = 8; x < 6000; x += 37) {
            for (int z = -3000; z < 3000; z += 41) {
                assertSame(PLAINS, s.resolve(PLAINS, -x, z, 20, 0), "a zone took a part of its parent's land");
                Holder<Biome> b = s.resolve(gold, x, z, 20, 0);
                assertTrue(b == gold || b == DOWNS, "the zone became " + b);
                if (b == DOWNS) split++;
                n++;
            }
        }
        assertEquals(0.4, split / (double) n, 0.1, "the part of the zone's land");
    }

    /** 0.46.0: a mountain over a savanna gets no snow cap, however high it is. */
    @Test
    void aBandWithAWarmestClimateKeepsOffWarmerLand() {
        SubBiome cap = new SubBiome(HIGH, MEADOW, Optional.empty(), SubBiome.Kind.BAND, 0, List.of(HeightBands.Band.SNOW), Optional.empty(),
                SubBiome.Range.NONE, 0, SubBiome.Range.NONE, List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, Optional.empty(), 0.1F, Optional.empty());
        SubBiomes s = subs(SEED, (x, z) -> MEADOW, cap);
        for (int x = 0; x < 4000; x += 97) {
            assertSame(HIGH, s.resolve(MEADOW, x, 3 * x, 300, 0.09));
            assertSame(MEADOW, s.resolve(MEADOW, x, 3 * x, 300, 0.11));
            assertSame(MEADOW, s.resolve(MEADOW, x, 3 * x, 300, 0.6));
        }
    }

    /** 0.46.0: a red cliff is a stony shore on the badlands' ground. */
    @Test
    void aSubBiomeMayTakeAnotherLandsGround() {
        FakeBiome red = new FakeBiome("red_cliffs"), plain = new FakeBiome("snow_cliffs");
        SubBiome cliff = new SubBiome(red, PLAINS, Optional.empty(), SubBiome.Kind.ZONE, 0, List.of(), Optional.empty(), SubBiome.Range.NONE, 0, SubBiome.Range.NONE,
                List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, Optional.empty(), SubBiome.ANY_WARMTH, Optional.of(MEADOW));
        SubBiome own = new SubBiome(plain, PLAINS, Optional.empty(), SubBiome.Kind.ZONE, 0, List.of(), Optional.empty(), SubBiome.Range.NONE, 0, SubBiome.Range.NONE,
                List.of(), SubBiome.Inherit.ALL, Optional.empty(), true);
        SubBiomes s = subs(SEED, (x, z) -> red, cliff, own);
        assertSame(MEADOW, s.ground(red));
        assertSame(PLAINS, s.ground(plain));
        assertSame(FOREST, s.ground(FOREST));
    }

    @Test
    void theSameSeedGivesTheSameLandAndAnotherSeedOther() {
        SubBiomes a = subs(SEED, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.4F)), b = subs(SEED, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.4F)),
                c = subs(SEED + 1, (x, z) -> PLAINS, part(HEATH, PLAINS, 0.4F));
        int differ = 0;
        for (int x = -5000; x <= 5000; x += 113) {
            for (int z = -5000; z <= 5000; z += 127) {
                assertSame(a.resolve(PLAINS, x, z, 20, 0), b.resolve(PLAINS, x, z, 20, 0));
                if (a.resolve(PLAINS, x, z, 20, 0) != c.resolve(PLAINS, x, z, 20, 0)) differ++;
            }
        }
        assertTrue(differ > 500, "another seed changed only " + differ + " columns");
    }

    @Test
    void aSeatedLandscapeStandsOnlyWhereItsSeatSays() {
        // a shore every 400 blocks: land 20 blocks high and sea 15 deep, by turns, with low ground along half of it
        SubBiomes.Land coast = new SubBiomes.Land() {
            @Override public Holder<Biome> land(int x, int z) { return Math.floorMod(z, 800) < 400 ? PLAINS : FOREST; }
            @Override public int ground(int x, int z) { return land(x, z) == FOREST ? -15 : Math.floorMod(x, 2000) < 1000 ? 20 : 3; }
        };
        SubBiome.Seat seat = new SubBiome.Seat(Optional.of(HolderSet.direct(PLAINS)), Optional.of(HolderSet.direct(FOREST)), 24, 14, SubBiome.Seat.ANY);
        SubBiome cliffs = new SubBiome(HIDDEN, PLAINS, Optional.of(HolderSet.direct(PLAINS, FOREST)), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 900, new SubBiome.Range(200, 260), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, Optional.of(seat));
        SubBiomes s = subs(SEED, coast, cliffs);
        Set<String> middles = new HashSet<>();
        for (int x = -9000; x < 9000; x += 60) {
            for (int z = -9000; z < 9000; z += 60) {
                SubBiomes.Site site = s.siteOf(HIDDEN, x, z);
                if (site == null || !middles.add(site.x() + " " + site.z())) continue;
                assertSame(PLAINS, coast.land(site.x(), site.z()));
                assertTrue(coast.ground(site.x(), site.z()) >= 14, "on low ground at " + site.x() + " " + site.z());
                int in = Math.floorMod(site.z(), 800);
                assertTrue(in <= 25 || in >= 374, "a middle " + Math.min(in, 400 - in) + " blocks from the sea");
            }
        }
        assertTrue(middles.size() > 40, "only " + middles.size() + " of the seated landscape in 18,000 blocks square");
    }

    @Test
    void anAtollsMiddleHasOpenWaterAllRoundIt() {
        // a sea 700 blocks wide, by turns with land as wide, and an island 90 blocks across in every 400 of it
        SubBiomes.Land isles = (x, z) -> {
            if (Math.floorMod(z, 1400) >= 700) return PLAINS;
            double dx = Math.floorMod(x, 400) - 200, dz = Math.floorMod(z, 1400) - 350;
            return dx * dx + dz * dz < 45 * 45 ? PLAINS : FOREST;
        };
        SubBiome.Seat seat = new SubBiome.Seat(Optional.empty(), Optional.empty(), 0, -SubBiome.Seat.ANY, SubBiome.Seat.ANY, 120, 0);
        SubBiome atoll = new SubBiome(HIDDEN, FOREST, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 1200, new SubBiome.Range(300, 360), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, Optional.of(seat));
        SubBiomes s = subs(SEED, isles, atoll);
        Set<String> middles = new HashSet<>();
        for (int x = -9000; x < 9000; x += 80) {
            for (int z = -9000; z < 9000; z += 80) {
                SubBiomes.Site site = s.siteOf(HIDDEN, x, z);
                if (site == null || !middles.add(site.x() + " " + site.z())) continue;
                int dry = 0;
                for (int dx = -110; dx <= 110; dx += 5) {
                    for (int dz = -110; dz <= 110; dz += 5) {
                        if (dx * dx + dz * dz <= 110 * 110 && isles.land(site.x() + dx, site.z() + dz) != FOREST) dry++;
                    }
                }
                assertTrue(dry < 20, dry + " of 1500 columns of land in the ring at " + site.x() + " " + site.z());
            }
        }
        assertTrue(middles.size() > 40, "only " + middles.size() + " atolls in 18,000 blocks square");
    }

    @Test
    void aLandscapeThatWantsLevelGroundKeepsOffSlopes() {
        // hills 60 blocks high that rise and fall over 700 blocks, with a plain 300 wide between every two of them
        SubBiomes.Land hills = new SubBiomes.Land() {
            @Override public Holder<Biome> land(int x, int z) { return PLAINS; }
            @Override public int ground(int x, int z) {
                int in = Math.floorMod(x, 1000);
                return in < 300 ? 5 : 5 + (int) Math.round(60 * Math.sin(Math.PI * (in - 300) / 700.0));
            }
        };
        SubBiome.Seat seat = new SubBiome.Seat(Optional.empty(), Optional.empty(), 0, -SubBiome.Seat.ANY, SubBiome.Seat.ANY, 0, 8);
        SubBiome flats = new SubBiome(HIDDEN, PLAINS, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 1300, new SubBiome.Range(170, 220), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, Optional.of(seat));
        SubBiomes s = subs(SEED, hills, flats);
        Set<String> middles = new HashSet<>();
        for (int x = -9000; x < 9000; x += 80) {
            for (int z = -9000; z < 9000; z += 80) {
                SubBiomes.Site site = s.siteOf(HIDDEN, x, z);
                if (site == null || !middles.add(site.x() + " " + site.z())) continue;
                int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
                for (int dx = (int) -site.radius(); dx <= site.radius(); dx++) {
                    int y = hills.ground(site.x() + dx, site.z());
                    low = Math.min(low, y);
                    high = Math.max(high, y);
                }
                assertTrue(high - low <= 10, high - low + " blocks between the lowest and highest ground of the site at " + site.x() + " " + site.z());
            }
        }
        assertTrue(middles.size() > 60, "only " + middles.size() + " sites on level ground in 18,000 blocks square");
    }

    @Test
    void aLandscapeThatWantsASlopeLeavesOnlyLevelGround() {
        // hills 40 blocks high with a plain 400 wide between every two of them
        SubBiomes.Land hills = new SubBiomes.Land() {
            @Override public Holder<Biome> land(int x, int z) { return PLAINS; }
            @Override public int ground(int x, int z) {
                int in = Math.floorMod(x, 1000);
                return in < 400 ? 5 : 5 + (int) Math.round(40 * Math.sin(Math.PI * (in - 400) / 600.0));
            }
        };
        SubBiome.Seat seat = new SubBiome.Seat(Optional.empty(), Optional.empty(), 0, -SubBiome.Seat.ANY, SubBiome.Seat.ANY, 0, 0, 8);
        Set<SubBiomes.Site> anywhere = sitesOn(hills, Optional.empty()), sloping = sitesOn(hills, Optional.of(seat));
        int level = 0;
        for (SubBiomes.Site site : anywhere) {
            int rise = rise(hills, site);
            if (rise < 8) level++;
            // the rings are looked at every few blocks, so a site just past the least may read a block under it
            if (rise > 10) assertTrue(sloping.contains(site), "the site at " + site.x() + " " + site.z() + " moved off a slope of " + rise + " blocks");
        }
        assertTrue(level > 10, "only " + level + " sites lay on level ground without the seat");
        for (SubBiomes.Site site : sloping) assertTrue(rise(hills, site) >= 8, "level ground under the site at " + site.x() + " " + site.z());
        // one that moved can cross the edge of what is looked at here
        assertTrue(Math.abs(anywhere.size() - sloping.size()) <= 3, anywhere.size() + " sites without the seat, " + sloping.size() + " with it");
    }

    /** Every site within 9,000 blocks of a landscape with this seat, one to a cell of 2,000. */
    private static Set<SubBiomes.Site> sitesOn(SubBiomes.Land land, Optional<SubBiome.Seat> seat) {
        SubBiome terraces = new SubBiome(HIDDEN, PLAINS, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 2000, new SubBiome.Range(140, 240), List.of(), SubBiome.Inherit.ALL, Optional.empty(), false, 0, 0, seat);
        return new HashSet<>(subs(SEED, land, terraces).sitesWithin(HIDDEN, 0, 0, 9000));
    }

    /** How far apart the lowest and highest ground of a site lie, on land that is the same all along z. */
    private static int rise(SubBiomes.Land land, SubBiomes.Site site) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = (int) -site.radius(); dx <= site.radius(); dx++) {
            low = Math.min(low, land.ground(site.x() + dx, site.z()));
            high = Math.max(high, land.ground(site.x() + dx, site.z()));
        }
        return high - low;
    }

    @Test
    void aLandscapeOverTheCavesTakesTheNextStrongPlaceWhereTheStrongestDoesNotFit() {
        // plains 200 wide between hills: most strong pits lie under a slope, and few cells have their strongest on a plain
        SubBiomes.Land hills = new SubBiomes.Land() {
            @Override public Holder<Biome> land(int x, int z) { return PLAINS; }
            @Override public int ground(int x, int z) {
                int in = Math.floorMod(x, 600);
                return in < 200 ? 5 : 5 + (int) Math.round(50 * Math.sin(Math.PI * (in - 200) / 400.0));
            }
        };
        SubBiome.Seat seat = new SubBiome.Seat(Optional.empty(), Optional.empty(), 0, -SubBiome.Seat.ANY, SubBiome.Seat.ANY, 0, 9);
        SubBiome oasis = new SubBiome(HIDDEN, PLAINS, Optional.empty(), SubBiome.Kind.HIDDEN, 0, List.of(), Optional.empty(),
                SubBiome.Range.NONE, 900, new SubBiome.Range(64, 104), List.of(), SubBiome.Inherit.ALL,
                Optional.of(new SubBiome.Tell(CaveFields.Field.PITS, 0.62F)), true, 0, 0, Optional.of(seat));
        SubBiomes s = subs(SEED, hills, oasis);
        CaveFields caves = new CaveFields(SEED);
        int found = 0, cells = 0;
        for (int i = -10; i < 10; i++) {
            for (int j = -10; j < 10; j++, cells++) {
                long[] m = s.middle(oasis, 0, i, j);
                if (m.length == 0) continue;
                found++;
                int x = (int) m[0], z = (int) m[1];
                assertTrue(caves.value(CaveFields.Field.PITS, x, z) >= 0.62, "no strong pit under the site at " + x + " " + z);
                assertTrue(Math.abs(hills.ground(x - 32, z) - hills.ground(x + 32, z)) <= 9, "a slope under the site at " + x + " " + z);
            }
        }
        assertTrue(found > 0.9 * cells, "only " + found + " of " + cells + " cells found a strong pit under level ground");
    }
}
