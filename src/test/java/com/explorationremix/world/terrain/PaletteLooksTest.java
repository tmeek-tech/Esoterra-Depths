package com.explorationremix.world.terrain;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The looks of the two bottom layers (Palette.shell): natural stone only, and no made block anywhere in them (palette,
 * features); the Galleries basalt and smooth basalt, scorchia sparingly, never blackstone, scoria or ember crust (0.20.4);
 * no stripe at the high-water mark, and a tide that only darkens a column, once; every face of a column its
 * column's stone, top to underside; the Wasteland's and the Galleries' looks blended over ragged rows at the join; in the
 * Galleries magma only on rock the lava touches, checked on the blocks the real fields build; the Caldera's cinders on its
 * cones, not on the walls and vault over them; crying obsidian sparingly;
 * columns that read one by one; no magma shore where the Wasteland keeps its lava off an opening; and the rock of layers
 * 0 and 1 and of the upper caves exactly as 0.5.0 made it (but where the Blue Reaches' ways moved, where main's den
 * gates brought their landings and moved the rift for them, and where band 1's band stone came back in 0.27.4).
 */
// Too heavy for the test map: under JaCoCo's agent it took 12 minutes on Fizywig against 52 s plain (9 Dec 2026),
// so -PtestMap runs leave it out and tools/quicktest.py runs it without the agent.
@Tag("unrecorded")
class PaletteLooksTest {
    private static final long SEED = 8675309L;
    private static Terrain terrain;

    private static synchronized Terrain terrain() {
        if (terrain == null) terrain = new Terrain(TerrainSettings.defaults(), -64, SEED);
        return terrain;
    }

    /**
     * Stand-in look queries: 3x3 columns, clusters, tube walls, cones (their ground over every place) and kept lava in
     * fixed patterns; {@code hang} and {@code cone}, when set, put every place in (or out of) a cluster or on (or off) a
     * cone, and {@code metal} every place in a hall of that metal (0.47.0).
     */
    static final class Stand implements LookQueries {
        boolean kept;
        Double hang, cone;
        int metal = GalleriesLandscape.NO_REEF;
        @Override public long columnCell(int x, int z) { return Hashing.mix(77, Math.floorDiv(x, 3), 0, Math.floorDiv(z, 3)) | 1; }
        @Override public double columnEdge(int x, int z) { return Math.min(Math.min(Math.floorMod(x, 3), 2 - Math.floorMod(x, 3)), Math.min(Math.floorMod(z, 3), 2 - Math.floorMod(z, 3))) + 0.5; }
        @Override public double hang(int x, int y, int z) { return hang != null ? hang : ((x ^ z) & 8) == 0 ? 0.5 : 0; }
        @Override public double tube(int x, int y, int z) { return Math.floorMod(x * 7 + z * 13, 5) - 0.5; }
        @Override public double tubeShellDepth(int x, int y, int z) { return Math.max(0, tube(x, y, z)); }
        @Override public boolean tubeRib(int x, int y, int z) { return (x & 7) == 0; }
        @Override public double cone(int x, int z) { return cone != null ? cone : Math.floorMod(x, 40) / 20.0; }
        @Override public double coneTop(int x, int z) { return 1e9; }
        @Override public boolean lavaKept(int x, int y, int z) { return kept; }
        @Override public int reef(int x, int z) { return metal; }
    }

    private static final DeepBiome[] GALLERIES = {DeepBiome.BASALT_GALLERIES, DeepBiome.CALDERA, DeepBiome.CAUSEWAY,
            DeepBiome.SCORIA_CANYONS, DeepBiome.OBSIDIAN_TUBES};
    /** The Galleries' biomes and their three halls of metal (0.47.0), whose rock is ore. */
    private static final DeepBiome[] WITH_REEFS = {DeepBiome.BASALT_GALLERIES, DeepBiome.CALDERA, DeepBiome.CAUSEWAY,
            DeepBiome.SCORIA_CANYONS, DeepBiome.OBSIDIAN_TUBES, DeepBiome.CHROMITE_REEFS, DeepBiome.NICKEL_FALLS, DeepBiome.COBALT_GARDENS};

    @Test
    void layersZeroAndOneAndTheUpperCavesKeepTheirRock() {
        // 0.5.0's answers (IdentityHash over a2c3d73's classes, seed 8675309; the same for seed 12345 against its own),
        // but for the public path's: there the shell follows the plan's biomes, and in 0.5.1 the Blue Reaches' ways and
        // deep dark doors kept off the rift's void and the caverns' air, which changes the rock at 22 of layer 0's 60,000
        // samples (layer 1's and the bands' are 0.5.0's). Pinned again with main's den gates (0.8.0): each cell plans the
        // lower landings of its den gates past the first, with their courts and ways, and the rift keeps clear of them;
        // the geodes move with the rift, which changes the rock by biome at 1,475 of layer 0's 400,000 samples, all in
        // the Asurine Geodes (the answer is 0.6.1's), and through the public path at 608 of layer 0's 60,000 samples.
        // Against 0.6.1 the public path differs at 44 samples, all where the ways keep off the void. The interior,
        // layer 1, the bands and the upper caves answer as before. With the den gates past the first switched off all
        // four answers are the last pin's; with the void rules switched off they are 0.6.1's (the pillar drop changes
        // none of them). They held when this merge landed on the reshape's fixes (0.8.0): a49a88c answers 94a4dea's
        // four (the last pin's), 1dd7375 and the merge these. Split over the same draws into one running hash per layer
        // (by biome, interior, public path), per band and for the upper caves, every part of the merge's answers is
        // 1dd7375's; they differ from a49a88c's only in layer 0's by-biome and public parts, and every other part, band
        // 3's (the band over the noise layers) among them, is the same on all three. None of the four reaches the
        // Wasteland or the Galleries. Pinned again for 0.14.3 (Taran, 2026-11-17): the ancient cities' new sites move the
        // rift (it takes the strand on the far side from the city) and the Asurine Geodes with it, which changes the rock
        // by biome at 1,336 of layer 0's 400,000 samples, all in the geodes, and through the public path at 985 of layer
        // 0's 60,000; the interior, layer 1 and the bands answer as before. The upper caves change only in the Silver Fern
        // Rift, whose ledges are deep moss two blocks deep: 64,172 of the 400,000 samples, every one of them now deep moss
        // (32,308 were moss on the top block, 31,864 deepslate or asurine on the second). Pinned again for 0.14.5
        // (Taran, 2026-11-17): the Silver Fern Rift is redone in depth bands (moss up top, deep moss through the silver
        // middle, more asurine towards the floor), which changes 161,260 of its 400,000 samples (78,639 are now moss,
        // 58,511 deepslate, 21,634 asurine, 2,476 cobbled deepslate); every other part of the upper caves, both layers
        // and the bands answer as before. Pinned again for 0.14.6 (Taran, 2026-11-17: "Deep moss can just be moss"):
        // the silver band's ledges are vanilla's moss, which changes the 5,913 samples that were deep moss and no other
        // (put deep moss back at them and the hash is 0.14.5's). Pinned again for 0.19.1 (the Deep Gardens' vent field):
        // the public path no longer samples layer 1, whose blocks are the vent field's and whose biomes are its bands,
        // and keeps the same draws, so only the two public-path answers move; by biome, the interior and the upper caves
        // answer as before. Pinned again for round 3 of the Deep Gardens (Taran, 2026-11-19: "Reduce the layer height"):
        // layer 1's samples are drawn over its 192 rows from -480 (240 rows from -528 before) on the same draws, so only
        // the by-biome and interior answers move. Split per layer, layer 0's parts of them are as before
        // (418a4f091e1880f8 by biome, 562253bbeee39b4d interior) and layer 1's moved; the public path, the bands (band
        // stone all through, band 3 now 48 higher) and the upper caves answer as before.
        // Split for 0.20.1 (Taran, 2026-11-20: the Frost Fern Grotto sparser and icier with depth, the frozen Root
        // Vaults snowier and still icy): the cold caves' rock (frozen Root Vaults and grotto) has a hash of its own,
        // and the rest of the upper caves answer exactly as before (the split hash over the same draws from 0.19.3's
        // classes is d903f5c9057642af; the combined one was 0.14.6's b287cdd84507762d). The frozen Root Vaults' chill
        // now ranges over -4 to 28, the same draw scaled, so their deep insides are sampled too, and the grotto's ice
        // and glow are taken from x and z, so no draw is added. Pinned again for 0.20.7 (Taran, 2026-11-23: "Remove glow
        // ice"): the grotto's ice floors are packed ice specked with blue all through, never glow ice, and its glow is no
        // longer taken from z; the draws are the same, so only the cold caves' hash moves. Pinned again for 0.21.7
        // (Taran, 2026-11-25: the Blue Reaches polished; the geodes in "Neat bands, tidy crystals", and noise rifts): the
        // Asurine Geodes' rock lies in clean bands (asurine, calcite, smooth basalt, then plain deepslate) round a hollow
        // whose wobble is smoother, which changes the rock by biome at 96,429 of layer 0's 400,000 samples, all in the
        // geodes (96,341 cobbled deepslate now plain deepslate, the rest the floors' patchwork gone and the bands moved
        // a block by the wobble), and through the public path at 53 of layer 0's 60,000 (43 in the geodes, 10 where the
        // geodes' edge or a noise rift's own biome moved the biome); the interior, layer 1, the bands and the upper caves
        // answer as before. Pinned again for 0.23.3 (Esoterra: Core's real ores): the Lantern Lake's and the Ember
        // Gardens' gold is gold quartz in the rock round it, the Silver Fern Rift's copper chalcopyrite and the Ivory Root
        // Cavern's iron hematite (in its stone, limestone or calcite), so the by-biome and upper caves answers move.
        // Hashed with every gold, copper and iron ore, vanilla's or the new, as one token for each metal, both answer the
        // same before and after (bcebb7668b40a196 by biome, b9b9c94cad6dddc0 upper caves): only which ore block an ore is
        // changed. The interior, the public path and the cold caves answer as before. Pinned again for 0.27.2 (Taran,
        // 2026-11-30: "Can you make the asurine geode sapphire instead ...?"): the Sapphire Geodes' lining is sapphire,
        // budding in patches, where it was asurine, which changes the rock by biome at 618 of layer 0's 400,000 samples
        // (550 sapphire, 68 budding) and through the public path at 190 of its 60,000 (174 and 16), all of them in the
        // geodes' lining; hashed with sapphire as the asurine it replaced, all six answer as before. Pinned again for
        // 0.27.4 (Taran, 2026-11-30: "add band stone back between the upper caves and blue reaches"): where the den
        // gates are rifts band 1 is band stone again (Palette.bandStoneAt), its top and bottom edges wandering up to three
        // rows past its own, which changes 1,930 of band 1's 2,000 samples (1,909 now band stone, 21 the old floor's
        // deepslate where its top edge stops short) and, through the public path, 94 of layer 0's 60,000, every one in
        // the Blue Reaches' seal at -81 and -82, where the bottom edge reaches down into it. With band 1 plain rock
        // (Terrain.bandOne off) both public answers are 0.27.2's; by biome, the interior, the upper caves and the cold
        // caves answer as before. Pinned again for 0.47.0 (Taran, 2026-12-28: "Can you add the new cave biomes to Depths
        // based around elements?"): the Kunzite Halls, Lepidolite Grottoes and Pitchblende Hollows lie in rock of their own,
        // which changes the interior at 1,492 of layer 0's 400,000 samples, every one of them now their stone (none of layer
        // 1's), and the public path at 1,181 of its 60,000: 315 in the three caves, the rest where the deep dark's caverns
        // and the ways that moved for them moved the biome. By biome, the upper caves and the cold caves answer as before.
        // Pinned again for 0.48.0 (Taran, 2026-12-28: "Can you please move the Pitchblende Hollow to the Deep Gardens?"): the
        // hollows' rock and room left layer 0, and what is planned after them moved; the rest answers as before.
        Terrain t = terrain();
        Palette p = t.palette;
        Shape s = t.shape;
        Random r = new Random(SEED);
        long hBiome = 17, hInterior = 17, hPublic = 17, hUpper = 17, hCold = 17;
        DeepBiome[][] byLayer = {{DeepBiome.DEEP_BLUE_RIFT, DeepBiome.DEEP_DARK, DeepBiome.ASURINE_GEODES},
                {DeepBiome.LANTERN_LAKE, DeepBiome.EMBER_GARDENS, DeepBiome.RUST_SPRINGS}};
        for (int li = 0; li < 2; li++) {
            for (int k = 0; k < 400000; k++) {
                int x = r.nextInt(4000) - 2000, z = r.nextInt(4000) - 2000;
                int y = s.bottom(li) + r.nextInt(s.height(li));
                int above = 1 + r.nextInt(8), below = 1 + r.nextInt(8);
                boolean wet = r.nextInt(4) == 0;
                for (DeepBiome b : byLayer[li]) hBiome = hBiome * 31 + p.shell(b, li, x, y, z, above, below, wet).name().hashCode();
                hInterior = hInterior * 31 + p.interior(li, x, y, z).name().hashCode();
            }
            for (int k = 0; k < 60000; k++) {
                int x = r.nextInt(1200) - 600, z = r.nextInt(600) - 300;
                int y = s.bottom(li) + r.nextInt(s.height(li));
                int above = 1 + r.nextInt(8), below = 1 + r.nextInt(8);
                boolean wet = r.nextInt(4) == 0;
                // 0.19.1: the Deep Gardens' blocks are the vent field's (GardensBlocks) and its biomes the field's bands,
                // which a sample here would build over these 1200 x 600 blocks (minutes of work): GardensFieldTest's.
                // The draws stay, so every other part answers on the same samples as before.
                if (li == Terrain.GARDENS) continue;
                hPublic = hPublic * 31 + p.shell(x, y, z, above, below, wet).name().hashCode();
            }
        }
        // 0.14 to 0.27.3: band 1 was the Blue Reaches' deep rock where the den gates are rifts (Terrain.denRifts); from
        // 0.27.4 it is band stone there again, with wandering edges (Terrain.bandOne). With the den rifts off it is band
        // stone row for row, as before 0.14, so the bands' part of the first answer is the last pin's
        long hPublicOld = hPublic;
        for (int b = 1; b <= 3; b++) for (int k = 0; k < 2000; k++) {
            int y = s.bandBottom(b) + r.nextInt(Math.max(1, s.bandTop(b) - s.bandBottom(b) + 1));
            int x = r.nextInt(2000), z = r.nextInt(2000);
            t.denRifts = false;
            hPublicOld = hPublicOld * 31 + p.shell(x, y, z, 3, 3, false).name().hashCode();
            t.denRifts = true;
            hPublic = hPublic * 31 + p.shell(x, y, z, 3, 3, false).name().hashCode();
        }
        DeepBiome[] upper = {DeepBiome.SILVER_FERN_RIFT, DeepBiome.IVORY_ROOT_CAVERN};
        for (int k = 0; k < 400000; k++) {
            int x = r.nextInt(4000) - 2000, z = r.nextInt(4000) - 2000, y = -64 + r.nextInt(120);
            int above = 1 + r.nextInt(8), below = 1 + r.nextInt(8);
            boolean wet = r.nextInt(4) == 0;
            double shell = r.nextDouble() * 8;
            for (DeepBiome b : upper) hUpper = hUpper * 31 + nz(p.upperShell(b, x, y, z, above, below, wet));
            hUpper = hUpper * 31 + nz(p.rootvaults(r.nextInt(3), r.nextBoolean(), x, y, z, above, below, wet));
            hCold = hCold * 31 + nz(p.frozenVaults(r.nextInt(3), r.nextDouble() * 32 - 4, x, y, z, above, below, wet, (a, b, c) -> shell));
            hUpper = hUpper * 31 + nz(p.sinkhole(x, y, z, above, below, wet, (a, b, c) -> shell, r.nextBoolean()));
            hUpper = hUpper * 31 + nz(p.oasis(x, y, z, above, below, wet, r.nextBoolean()));
            hCold = hCold * 31 + nz(p.frostGrotto(x, y, z, above, below, wet, Math.floorMod(x, 11) / 10.0));
        }
        // all six at once, so a re-pin sees every part that moved
        final long fBiome = hBiome, fInterior = hInterior, fPublicOld = hPublicOld, fPublic = hPublic, fUpper = hUpper, fCold = hCold;
        assertAll(
                () -> assertEquals("912c98881109d76c", String.format("%016x", fBiome), "layers 0 and 1, by biome"),
                () -> assertEquals("41c49fe9cdc0953c", String.format("%016x", fInterior), "layers 0 and 1, interior"),
                () -> assertEquals("d8eaf8fccc2d9523", String.format("%016x", fPublicOld), "layer 0 through the public path, and the bands (den rifts off)"),
                () -> assertEquals("ab3b9c923b9728d1", String.format("%016x", fPublic), "layer 0 through the public path, and the bands"),
                // 0.33.6: the Ivory Root Cavern's cream treads and layered walls; 0.37.9: a sinkhole's bare floor is its walls'
                // rock with gravel, not cobblestone
                () -> assertEquals("5905033a290cc5fb", String.format("%016x", fUpper), "the upper caves but the cold ones"),
                () -> assertEquals("ac2a7d75882ff5c5", String.format("%016x", fCold), "the frozen Root Vaults and the Frost Fern Grotto"));
    }

    private static int nz(Rock q) { return q == null ? 0 : q.name().hashCode(); }

    /**
     * The Wasteland's stones (and the Galleries' top rows', which may take its look at the join). No calcite or dripstone
     * since 0.29.9 (Taran, 2026-11-30: "Can you remove calcite and dripstone from the Wasteland's refuges and add some dead
     * corral in patches?"): the Ash Hollows were the only place either grew.
     */
    private static final Set<Rock> WASTELAND_STONE = EnumSet.of(Rock.BASALT, Rock.SMOOTH_BASALT, Rock.BLACKSTONE,
            Rock.GILDED_BLACKSTONE, Rock.MAGMA, Rock.OBSIDIAN, Rock.CRYING_OBSIDIAN, Rock.TUFF,
            Rock.SCORIA, Rock.SCORCHIA, Rock.BASALT_GOLD_QUARTZ, Rock.SMOOTH_BASALT_GOLD_QUARTZ);
    /**
     * The Galleries' stones under the join's blend (Taran, 2026-11-23: "Blackstone could be replaced with smooth basalt.
     * Don't use scoria but scorchia could be used sparingly. Remove ember crust."): no blackstone, gilded blackstone or
     * scoria. The ember crust came back in 0.22.9 as basalt and smooth basalt with a glowing crack in them (Taran,
     * 2026-11-25: "re-add ember crust to light up the lower Galleries but give it a texture that blends in better with
     * the basalt"). No gold since 0.25.9 (Taran, 2026-11-30: "Can you get rid of gold / gold quartz generating in the
     * lower Basalt Galleries?").
     */
    private static final Set<Rock> GALLERIES_STONE = EnumSet.of(Rock.BASALT, Rock.SMOOTH_BASALT, Rock.MAGMA, Rock.OBSIDIAN,
            Rock.CRYING_OBSIDIAN, Rock.TUFF, Rock.SCORCHIA, Rock.EMBER_CRUST, Rock.SMOOTH_EMBER_CRUST);
    /** What the halls of metal's rock is made of besides (0.47.0): the rock goes on for a few blocks past their walls. */
    private static final Set<Rock> REEF_STONE = EnumSet.of(Rock.CHROMITITE, Rock.ANORTHOSITE, Rock.PLATINUM_REEF, Rock.PENTLANDITE, Rock.COBALTITE_ORE);
    /** Every gold-bearing block the palette can name: the gold quartz in each rock, vanilla's gold ores, gilded blackstone. */
    private static final Set<Rock> GOLD = EnumSet.of(Rock.GILDED_BLACKSTONE, Rock.GOLD_ORE, Rock.DEEPSLATE_GOLD_ORE,
            Rock.LIMESTONE_GOLD_QUARTZ, Rock.DEEPSLATE_GOLD_QUARTZ, Rock.BLACKSTONE_GOLD_QUARTZ, Rock.BASALT_GOLD_QUARTZ,
            Rock.SMOOTH_BASALT_GOLD_QUARTZ, Rock.SCORCHIA_GOLD_QUARTZ);
    /**
     * The rows either side of the join (Palette.lookLayer), where a block of either layer takes either layer's look: the
     * Wasteland's stones or the Galleries' (until 0.22.9 the Galleries' were all among the Wasteland's; the ember crust is
     * the Galleries' alone).
     */
    private static final Set<Rock> JOIN_STONE = EnumSet.copyOf(WASTELAND_STONE);
    static {
        JOIN_STONE.addAll(GALLERIES_STONE);
    }

    /**
     * The Ash Hollows, the Wasteland's refuge, without calcite or dripstone (0.29.9; Taran, 2026-11-30: "Can you remove
     * calcite and dripstone from the Wasteland's refuges and add some dead corral in patches?"). Tuff took the calcite's
     * flecks, seams and floors and smooth basalt the dripstone's floors, so over the join's rows their dry floor tops and
     * their walls are those two stones alone, each a fair share of them, with every look the noise fields can give.
     */
    @Test
    void ashHollowsWithoutCalciteOrDripstone() {
        Terrain t = terrain();
        Shape s = t.shape;
        int lo = s.top(Terrain.GALLERIES) + Palette.JOIN_BLEND + 1, hi = s.top(Terrain.WASTELAND);
        Random r = new Random(29);
        Map<Rock, Integer> tops = new EnumMap<>(Rock.class), walls = new EnumMap<>(Rock.class);
        for (Palette p : new Palette[]{new Palette(t, SEED, LookQueries.NONE), new Palette(t, SEED, new Stand()), t.palette}) {
            for (int k = 0; k < 60000; k++) {
                int x = r.nextInt(4000) - 2000, z = r.nextInt(4000) - 2000, y = s.bottom(Terrain.WASTELAND) + r.nextInt(s.height(Terrain.WASTELAND));
                int above = 1 + r.nextInt(8), below = 1 + r.nextInt(8);
                boolean wet = r.nextInt(4) == 0;
                Rock q = p.shell(DeepBiome.ASH_HOLLOWS, Terrain.WASTELAND, x, y, z, above, below, wet);
                assertFalse(q == Rock.CALCITE || q == Rock.DRIPSTONE, q + " in the Ash Hollows at " + x + " " + y + " " + z);
                if (y < lo || y > hi) continue;
                if (above == 1 && !wet) tops.merge(q, 1, Integer::sum);
                if (above > 3 && below > 2) walls.merge(q, 1, Integer::sum);
            }
        }
        for (Map<Rock, Integer> m : List.of(tops, walls)) {
            String what = (m == tops ? "floor tops " : "walls ") + m;
            int n = m.values().stream().mapToInt(Integer::intValue).sum();
            assertEquals(EnumSet.of(Rock.TUFF, Rock.SMOOTH_BASALT), m.keySet(), what);
            assertTrue(m.get(Rock.TUFF) > n / 4 && m.get(Rock.SMOOTH_BASALT) > n / 8, what);
        }
    }

    @Test
    void naturalStoneOnly() {
        Terrain t = terrain();
        Shape s = t.shape;
        int blend = s.top(Terrain.GALLERIES) - Palette.JOIN_BLEND;   // over it a Galleries block may take the Wasteland's look
        int wasteland = s.top(Terrain.GALLERIES) + Palette.JOIN_BLEND;   // and up to it a Wasteland block the Galleries'
        Random r = new Random(5);
        // no look queries, stand-ins that put columns, tubes and cones everywhere, and the noise fields' own (t.palette)
        for (Palette p : new Palette[]{new Palette(t, SEED, LookQueries.NONE), new Palette(t, SEED, new Stand()), t.palette}) {
            // columns in 40 clusters anywhere in the square (Spread): the noise fields resolve the Galleries' openings
            // round an area once, where columns at random over it would make every query pay for that again
            Spread spread = new Spread(r, 4000, 512, 5000);
            for (int k = 0; k < 200000; k++) {
                boolean gal = r.nextBoolean();
                int li = gal ? Terrain.GALLERIES : Terrain.WASTELAND;
                DeepBiome b = gal ? GALLERIES[r.nextInt(GALLERIES.length)] : r.nextBoolean() ? DeepBiome.WASTELAND : DeepBiome.ASH_HOLLOWS;
                int[] at = spread.next();
                int x = at[0], z = at[1], y = s.bottom(li) + r.nextInt(s.height(li));
                Rock q = p.shell(b, li, x, y, z, 1 + r.nextInt(8), 1 + r.nextInt(8), r.nextInt(4) == 0);
                Set<Rock> allowed = y <= blend ? GALLERIES_STONE : y > wasteland ? WASTELAND_STONE : JOIN_STONE;
                assertTrue(allowed.contains(q), q + " in " + b + " at " + x + " " + y + " " + z);
                Rock i = p.interior(li, x, y, z);
                // a Pitchblende Hollow's walls (0.48.6) are its own ore, and nothing but it
                Rock ore = li == Terrain.WASTELAND ? t.wasteland.hollowStone(x, y, z) : null;
                assertTrue(ore != null ? i == ore : allowed.contains(i) || gal && p == t.palette && REEF_STONE.contains(i) && byReef(t, x, z), i + " deep in " + b + " at " + x + " " + y + " " + z);
            }
        }
    }

    /** Whether a hall of metal lies here or within the three blocks a block in the rock may take its look from. */
    private static boolean byReef(Terrain t, int x, int z) {
        for (int dx = -3; dx <= 3; dx++) for (int dz = -3; dz <= 3; dz++) if (t.looks.reef(x + dx, z + dz) != GalleriesLandscape.NO_REEF) return true;
        return false;
    }

    @Test
    void scorchiaSparingly() {
        // Taran, 2026-11-23: "Don't use scoria but scorchia could be used sparingly." On the real fields' looks, over the
        // Galleries under the join's blend: a column in forty in the halls and the Causeway, the Basalt Rifts' thin flow
        // tops, the Caldera's cinder cones (its one big show), none in the Obsidian Tubes; and no blackstone or scoria
        // anywhere.
        Terrain t = terrain();
        Shape s = t.shape;
        int lo = s.bottom(Terrain.GALLERIES), hi = s.top(Terrain.GALLERIES) - Palette.JOIN_BLEND;
        Random r = new Random(23);
        Map<DeepBiome, int[]> count = new EnumMap<>(DeepBiome.class);
        Spread spread = new Spread(r, 4000, 512, 5000);
        for (int k = 0; k < 300000; k++) {
            DeepBiome b = GALLERIES[r.nextInt(GALLERIES.length)];
            int[] at = spread.next();
            int x = at[0], z = at[1], y = lo + r.nextInt(hi - lo + 1);
            Rock q = t.palette.shell(b, Terrain.GALLERIES, x, y, z, 1 + r.nextInt(12), 1 + r.nextInt(12), r.nextInt(4) == 0);
            assertTrue(GALLERIES_STONE.contains(q), q + " in " + b + " at " + x + " " + y + " " + z);
            int[] c = count.computeIfAbsent(b, key -> new int[2]);
            c[0]++;
            if (q == Rock.SCORCHIA) c[1]++;
        }
        double[] most = new double[DeepBiome.values().length];
        most[DeepBiome.BASALT_GALLERIES.ordinal()] = 0.04;
        most[DeepBiome.CAUSEWAY.ordinal()] = 0.05;
        most[DeepBiome.SCORIA_CANYONS.ordinal()] = 0.14;
        most[DeepBiome.CALDERA.ordinal()] = 0.12;
        most[DeepBiome.OBSIDIAN_TUBES.ordinal()] = 0;
        StringBuilder shares = new StringBuilder();
        for (Map.Entry<DeepBiome, int[]> e : count.entrySet())
            shares.append(String.format(" %s %.4f", e.getKey(), e.getValue()[1] / (double) e.getValue()[0]));
        for (Map.Entry<DeepBiome, int[]> e : count.entrySet()) {
            double share = e.getValue()[1] / (double) e.getValue()[0];
            assertTrue(share <= most[e.getKey().ordinal()] + 1e-9, "scorchia in " + e.getKey() + ":" + shares);
        }
        double halls = count.get(DeepBiome.BASALT_GALLERIES)[1] / (double) count.get(DeepBiome.BASALT_GALLERIES)[0];
        assertTrue(halls > 0.003, "a scorchia column now and then in the halls:" + shares);
    }

    @Test
    void noStripeAtTheHighWaterMark() {
        Terrain t = terrain();
        Palette p = new Palette(t, SEED, new Stand());   // columns, as the Galleries' field always has
        int W = t.shape.waterY(Terrain.GALLERIES), high = W + Terrain.surge(Terrain.GALLERIES);
        int rows = 16, n = 20000;
        double[] dark = new double[rows];
        for (int i = 0; i < rows; i++) {
            int y = high - 12 + i, magma = 0, black = 0;
            for (int k = 0; k < n; k++) {
                Rock q = p.shell(DeepBiome.BASALT_GALLERIES, Terrain.GALLERIES, k * 7 - 70000, y, (k * 13) % 4001 - 2000, 12, 12, false);
                if (q == Rock.MAGMA) magma++;
                if (q == Rock.SMOOTH_BASALT) black++;   // 0.20.4: the tide turns columns smooth basalt, not blackstone
            }
            assertTrue(magma <= n / 100, "magma on " + magma + " of " + n + " walls at W+" + (y - W));
            dark[i] = black / (double) n;
        }
        double fall = dark[0] - dark[rows - 1];
        assertTrue(fall > 0.1, "the scorched walls under the mark are darker: " + fall);
        for (int i = 0; i + 1 < rows; i++)
            assertTrue(Math.abs(dark[i + 1] - dark[i]) < 0.5 * fall, "a step of " + (dark[i] - dark[i + 1]) + " of " + fall + " at W+" + (high - 12 + i - W));
    }

    /**
     * 0 basalt (grey), 1 smooth basalt (dark: since 0.20.4 the Galleries' dark stone, which the tide turns columns to,
     * as it turned them blackstone before), -1 a speck of anything else.
     */
    private static int shade(Rock q) {
        if (q == Rock.BASALT) return 0;
        if (q == Rock.SMOOTH_BASALT) return 1;
        return -1;
    }

    @Test
    void theTideOnlyDarkensWholeColumns() {
        // The flood scorches what it covers, but the columns still read one by one (picture 1): under the mark a column
        // keeps its stone or turns smooth basalt, once, at its own height, and never turns from dark to grey.
        Terrain t = terrain();
        Stand looks = new Stand();
        Palette p = new Palette(t, SEED, looks);
        int W = t.shape.waterY(Terrain.GALLERIES), n = 20000;
        Object[][] faces = {{DeepBiome.BASALT_GALLERIES, 0.0, 12, "Galleries walls"}, {DeepBiome.BASALT_GALLERIES, 0.6, 1, "cluster undersides"},
                {DeepBiome.CAUSEWAY, 0.0, 12, "Causeway walls"}, {DeepBiome.CALDERA, 0.0, 12, "Caldera walls"}};
        looks.cone = 9.0;
        for (Object[] f : faces) {
            DeepBiome b = (DeepBiome) f[0];
            looks.hang = (Double) f[1];
            int below = (Integer) f[2];
            String what = (String) f[3];
            int changed = 0, both = 0, dark45 = 0, dark12 = 0, twice = 0, lighter = 0;
            for (int k = 0; k < n; k++) {
                int x = k * 7 - 70000, z = Math.floorMod(k * 13, 4001) - 2000;
                int a = shade(p.shell(b, Terrain.GALLERIES, x, W + 45, z, 12, below, false));
                int c = shade(p.shell(b, Terrain.GALLERIES, x, W + 12, z, 12, below, false));
                if (a >= 0 && c >= 0) {
                    both++;
                    if (a != c) changed++;
                    dark45 += a;
                    dark12 += c;
                }
                // the column from W+50 down to W+8, specks skipped
                int last = -1, changes = 0;
                for (int y = W + 50; y >= W + 8; y--) {
                    int q = shade(p.shell(b, Terrain.GALLERIES, x, y, z, 12, below, false));
                    if (q < 0) continue;
                    if (last >= 0 && q != last) {
                        changes++;
                        if (q < last) lighter++;
                    }
                    last = q;
                }
                if (changes > 1) twice++;
            }
            assertEquals(0, lighter, what + ": columns that turn from dark to grey going down");
            assertEquals(0, twice, what + ": columns that change more than once");
            assertTrue(changed < 0.4 * both, what + ": " + changed + " of " + both + " places change between W+45 and W+12");
            if (b != DeepBiome.CALDERA)   // the Caldera's walls are smooth-basalt-led already
                assertTrue(dark12 - dark45 >= 0.25 * both, what + ": smooth basalt " + dark45 + " at W+45, " + dark12 + " at W+12, of " + both);
        }
    }

    @Test
    void theJoinBlendsOverRaggedRows() {
        Terrain t = terrain();
        Shape s = t.shape;
        int gal = Terrain.GALLERIES, was = Terrain.WASTELAND, join = s.top(gal);
        assertEquals(join + 1, s.bottom(was), "the Wasteland stands right on the Galleries (no band between them)");
        Palette p = t.palette;
        double last = -1;
        for (int d = -Palette.JOIN_BLEND - 2; d <= Palette.JOIN_BLEND + 2; d++) {
            int y = join + d, li = d > 0 ? was : gal, up = 0, n = 20000;
            for (int k = 0; k < n; k++) if (p.lookLayer(li, k * 11 - 110000, y, (k * 17) % 3001 - 1500) == was) up++;
            double share = up / (double) n;
            if (d <= -Palette.JOIN_BLEND) assertEquals(0, share, 1e-9, "Wasteland look at join" + d);
            if (d > Palette.JOIN_BLEND) assertEquals(1, share, 1e-9, "Galleries look at join+" + d);
            if (d == 0 || d == 1) assertTrue(share > 0.1 && share < 0.9, "both looks at join+" + d + ": " + share);
            assertTrue(share >= last - 0.02, "the Wasteland's share grows upward: " + share + " after " + last);
            last = share;
        }
    }

    /**
     * The surface pass over one column of a box of blocks, as Minecraft's SurfaceSystem walks it top down: how deep each
     * block lies under the top of its run of rock (reset by air only, not by a fluid), how far over the run's bottom,
     * and whether a fluid rests on the run. Rows ylo..yhi; {@code out[y - ylo]} is {above, below, wet}, or null off rock.
     */
    private static int[][] surfacePass(NoiseVox v, int x, int z, int ylo, int yhi) {
        int[][] out = new int[yhi - ylo + 1][];
        int above = 0, runBottom = Integer.MAX_VALUE;
        boolean wet = false;
        for (int y = yhi; y >= ylo; y--) {
            int m = v.mat(x, y, z);
            if (m == NoiseVox.AIR) {
                above = 0;
                wet = false;
                continue;
            }
            if (m != NoiseVox.ROCK) {
                wet = true;
                continue;
            }
            if (runBottom >= y) {
                runBottom = ylo;
                for (int yy = y - 1; yy >= ylo; yy--) if (v.mat(x, yy, z) != NoiseVox.ROCK) { runBottom = yy + 1; break; }
            }
            above++;
            out[y - ylo] = new int[]{above, y - runBottom + 1, wet ? 1 : 0};
        }
        return out;
    }

    @Test
    void magmaOnlyOnRockTheLavaTouches() {
        // Crisp dark banks (picture 1), on the blocks as the game builds them from the real fields: in the Galleries
        // every magma block that shows to the air has lava on one of its faces (the bank's edge, not the dry column tops
        // level with the lava a few blocks back from it, which a player walks across), the Caldera's craters aside; magma
        // on about one in eight of the blocks the lava touches; none over W.
        Terrain t = terrain();
        int W = t.shape.waterY(Terrain.GALLERIES), ylo = W - 14, yhi = W + 14, n = 160;
        // seed 8675309: a lake's shore with dry ground round it, and a hall's river. The first box was the interim
        // Galleries' Causeway banks at -2240,-2752, where the v2 field (0.8.0) leaves 22 lava blocks in these rows and no
        // shore; this one is among the ten boxes with the most shore a scan of v2's lava found (569 dry tops, 37 magma
        // blocks showing; no magma off the lava in any of the 18 boxes measured)
        int[][] boxes = {{320, -960}, {-1728, 1088}};
        int[][] faces = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        int allTouched = 0, allMagma = 0;
        for (int[] box : boxes) {
            NoiseVox v = NoiseVox.build(t, box[0], box[1], n, n, ylo, yhi);
            int shown = 0, touched = 0, touchedMagma = 0, dryTops = 0;
            List<String> bad = new ArrayList<>();
            for (int x = box[0] + 1; x < box[0] + n - 1; x++) for (int z = box[1] + 1; z < box[1] + n - 1; z++) {
                int[][] col = surfacePass(v, x, z, ylo, yhi);
                for (int y = W - 6; y <= W + 6; y++) {
                    int[] c = col[y - ylo];
                    if (c == null) continue;
                    Rock q = t.palette.shell(x, y, z, c[0], c[1], c[2] != 0);
                    boolean air = false, lava = false;
                    for (int[] d : faces) {
                        int m = v.mat(x + d[0], y + d[1], z + d[2]);
                        air |= m == NoiseVox.AIR;
                        lava |= m == NoiseVox.LAVA;
                    }
                    if (y == W - 1 && c[0] == 1 && !lava) dryTops++;
                    if (q == Rock.MAGMA && t.looks.cone(x, z) >= Palette.CRATER) {
                        if (y > W || air && !lava) bad.add(x + " " + y + " " + z + (air ? " (shows)" : ""));
                        if (air) shown++;
                    }
                    if (lava) {
                        touched++;
                        if (q == Rock.MAGMA) touchedMagma++;
                    }
                }
            }
            String where = "box " + box[0] + " " + box[1];
            assertTrue(bad.isEmpty(), where + ": " + bad.size() + " magma blocks off the lava, e.g. " + bad.subList(0, Math.min(5, bad.size())));
            assertTrue(dryTops > 500, where + ": dry column tops level with the lava, to test: " + dryTops);
            assertTrue(shown >= 15, where + ": magma showing at the lava's edge: " + shown);
            // the heat's clumps make one box's share wander a little round the whole's
            assertTrue(touchedMagma >= 0.07 * touched && touchedMagma <= 0.17 * touched,
                    where + ": magma on " + touchedMagma + " of " + touched + " blocks the lava touches");
            allTouched += touched;
            allMagma += touchedMagma;
        }
        assertTrue(allMagma >= 0.10 * allTouched && allMagma <= 0.15 * allTouched, "magma on " + allMagma + " of " + allTouched + " blocks the lava touches");
    }

    @Test
    void theConesStoneStaysOnTheCones() {
        // The Caldera's cones (the field's cone floors, seed 8675309): cinders (scorchia since 0.20.4, never scoria) and
        // the craters' throats on the cone's own ground, but the walls, hanging masses, ledges and vault over a cone's
        // foot are the hall's, never scoria, scorchia or magma (round 1's palette dressed the whole height over a cone's
        // foot as the cone)
        Terrain t = terrain();
        Palette p = t.palette;
        LookQueries q = t.looks;
        int W = t.shape.waterY(Terrain.GALLERIES);
        Random r = new Random(11);
        // round the Calderas nearest the middle (0.47.0): over the whole map one column in 250 was a cone's, and finding 300
        // of them had come to take half an hour
        List<Network.Place> calderas = t.places(DeepBiome.CALDERA, 0, 0);
        assertTrue(calderas.size() >= 4, "Calderas found: " + calderas.size());
        int cones = 0, flank = 0, cinders = 0, over = 0;
        for (int k = 0; k < 400000 && cones < 300; k++) {
            Network.Place hall = calderas.get(k % calderas.size());
            int x = (int) hall.x + r.nextInt(240) - 120, z = (int) hall.z + r.nextInt(240) - 120;
            double d = q.cone(x, z), h = q.coneTop(x, z);
            if (d >= 1 || h < W) continue;   // a cone's foot over a cone standing out of the lava
            cones++;
            int g = (int) Math.floor(h);
            if (d >= Palette.CRATER && d <= 0.8) {
                // the top block of a flank: cinders, but for its cooling cracks
                Rock a = p.shell(DeepBiome.CALDERA, Terrain.GALLERIES, x, g, z, 1, 12, false);
                flank++;
                assertTrue(a != Rock.SCORIA, "scoria on a cone at " + x + " " + g + " " + z);
                if (a == Rock.SCORCHIA) cinders++;
            }
            for (int y = Math.max(W + 1, g + Palette.CONE_OVER + 1); y <= W + 130; y += 3) {
                for (int[] ab : new int[][]{{12, 12}, {12, 1}, {1, 12}}) {   // a wall, an underside, a ledge's top
                    Rock b = p.shell(DeepBiome.CALDERA, Terrain.GALLERIES, x, y, z, ab[0], ab[1], false);
                    over++;
                    assertTrue(b != Rock.SCORIA && b != Rock.SCORCHIA && b != Rock.MAGMA,
                            b + " over a cone's ground at " + x + " " + y + " " + z + " (ground W" + (g - W >= 0 ? "+" : "") + (g - W) + ", d " + d + ")");
                }
            }
        }
        assertTrue(cones >= 300, "cone feet found: " + cones);
        assertTrue(over > 20000, "places over the cones tested: " + over);
        assertTrue(cinders > 0.7 * flank, "cinders on " + cinders + " of " + flank + " flank tops");
    }

    @Test
    void aColumnIsOneStoneFromEndToEnd() {
        // Decision 3 and picture 1: every face of a basalt column, its top and the two blocks under it, its sides and its
        // underside, in a hanging cluster or not, is the column's stone, so it reads as one stone from end to end. Under
        // the tide's mark it may turn smooth basalt, once, going down, and never back: a top is never darker than the side
        // 4 to 6 blocks under it, an underside never lighter than the side over it. Over the tide's reach, no change.
        Terrain t = terrain();
        Stand looks = new Stand();
        looks.cone = 9.0;
        Palette p = new Palette(t, SEED, looks);
        int W = t.shape.waterY(Terrain.GALLERIES), high = W + Terrain.surge(Terrain.GALLERIES);
        Random r = new Random(11);
        for (DeepBiome b : new DeepBiome[]{DeepBiome.BASALT_GALLERIES, DeepBiome.CALDERA, DeepBiome.CAUSEWAY}) {
            for (double hang : new double[]{0, 0.6}) {
                looks.hang = hang;
                int runs = 0, lighter = 0, twice = 0, dryChanged = 0, darkTop = 0, tide = 0;
                for (int k = 0; k < 6000; k++) {
                    int x = r.nextInt(8000) - 4000, z = r.nextInt(8000) - 4000;
                    // runs over the table: under it the lava hides the rock (and covers every face of it)
                    int top = W + 20 + r.nextInt(80), bottom = top - 7 - r.nextInt(12);
                    int last = -1, changes = 0, topShade = -1, side = -1;
                    for (int y = top; y >= bottom; y--) {
                        int q = shade(p.shell(b, Terrain.GALLERIES, x, y, z, top - y + 1, y - bottom + 1, false));
                        if (q < 0) continue;
                        if (y == top) topShade = q;
                        if (y <= top - 4 && y >= top - 6 && side < 0) side = q;
                        if (last >= 0 && q != last) {
                            changes++;
                            if (q < last) lighter++;
                        }
                        last = q;
                    }
                    runs++;
                    if (changes > 1) twice++;
                    if (changes > 0 && bottom >= high) dryChanged++;
                    if (changes > 0) tide++;
                    if (topShade == 1 && side == 0) darkTop++;
                }
                String what = b + (hang > 0 ? " in a hanging cluster" : "");
                assertEquals(0, lighter, what + ": runs that turn lighter going down, of " + runs);
                assertEquals(0, twice, what + ": runs that change stone more than once, of " + runs);
                assertEquals(0, darkTop, what + ": dark tops over grey sides, of " + runs);
                assertEquals(0, dryChanged, what + ": runs over the tide's reach that change stone, of " + runs);
                if (b != DeepBiome.CALDERA) assertTrue(tide > runs / 20, what + ": the tide darkens some runs: " + tide + " of " + runs);
            }
        }
    }

    /** A block id that names a made thing rather than natural rock: cut, polished, layered or dressed stone, a chain. */
    private static final Pattern MADE = Pattern.compile(
            "polished|bricks?\\b|tiles?\\b|chiseled|cut_|_cut\\b|layered|smooth_stone|_slab|_stairs|_wall\\b|chain|lantern|planks|glass|casing|cogwheel|pipe");

    @Test
    void noMadeBlockInTheBottomLayers() throws IOException {
        // Taran, 2026-11-02: "Polished blackstone doesn't fit. It looks too unnatural." Every block the two bottom layers
        // can show: what the palette lays (as DeepMaterials turns rocks into blocks, Create's stones and their stand-ins
        // both), what their biomes' features place (block tags expanded), and what those features' code names. The
        // Galleries' ruins (GalleriesRuinsFeature, 0.22.4; Taran, 2026-11-25: "Can you make some scattered ruins in the
        // lower Basalt Galleries?") are built things, so their stones are kept apart: none of them is blackstone.
        Set<String> found = new TreeSet<>(), ruins = new TreeSet<>();
        // 1. the palette, over both layers, with every look the noise fields can give
        Terrain t = terrain();
        Shape s = t.shape;
        Set<Rock> rocks = EnumSet.noneOf(Rock.class);
        Random r = new Random(17);
        for (Palette p : new Palette[]{new Palette(t, SEED, LookQueries.NONE), new Palette(t, SEED, new Stand()), t.palette}) {
            // the game's own looks the landscape up, which takes it milliseconds in a chunk it has not been in and nothing in one it
            // has: forty blocks from each chunk (0.47.0; all of them far apart had come to take a quarter of an hour)
            int cx = 0, cz = 0;
            for (int k = 0; k < 200000; k++) {
                boolean gal = r.nextBoolean();
                int li = gal ? Terrain.GALLERIES : Terrain.WASTELAND;
                DeepBiome b = gal ? WITH_REEFS[r.nextInt(WITH_REEFS.length)] : r.nextBoolean() ? DeepBiome.WASTELAND : DeepBiome.ASH_HOLLOWS;
                if (p != t.palette || k % 40 == 0) {
                    cx = r.nextInt(250) - 125;
                    cz = r.nextInt(250) - 125;
                }
                int x = cx * 16 + r.nextInt(16), z = cz * 16 + r.nextInt(16), y = s.bottom(li) + r.nextInt(s.height(li));
                rocks.add(p.shell(b, li, x, y, z, 1 + r.nextInt(12), 1 + r.nextInt(12), r.nextInt(4) == 0));
                rocks.add(p.interior(li, x, y, z));
            }
        }
        Map<String, List<String>> blocks = rockBlocks();
        for (Rock q : rocks) {
            List<String> ids = blocks.get(q.name());
            assertTrue(ids != null && !ids.isEmpty(), "DeepMaterials has no block for " + q);
            found.addAll(ids);
        }
        // 2. the bottom biomes' features: every block id their JSON names, block tags expanded, and their code's blocks
        Path data = Path.of("src/main/resources/data/esoterra_depths");
        Map<String, String> featureClasses = featureClasses();
        for (String biome : new String[]{"wasteland", "ash_hollows", "basalt_galleries", "obsidian_tubes", "caldera", "causeway", "scoria_canyons",
                "chromite_reefs", "nickel_falls", "cobalt_gardens"}) {
            JsonObject bj = json(data.resolve("worldgen/biome/" + biome + ".json"));
            for (JsonElement step : bj.getAsJsonArray("features")) for (JsonElement f : step.getAsJsonArray()) {
                String id = f.getAsString();
                assertTrue(id.startsWith("esoterra_depths:"), biome + " places a feature that is not the mod's: " + id);
                JsonObject placed = json(data.resolve("worldgen/placed_feature/" + id.substring("esoterra_depths:".length()) + ".json"));
                List<JsonElement> parts = new ArrayList<>(List.of(placed));
                JsonElement feature = placed.get("feature");
                if (feature.isJsonPrimitive()) parts.add(json(data.resolve("worldgen/configured_feature/" + feature.getAsString().substring("esoterra_depths:".length()) + ".json")));
                for (JsonElement part : parts) {
                    Set<String> named = new TreeSet<>();
                    names(part, named);
                    for (String n : named) {
                        if (n.startsWith("#esoterra_depths:")) found.addAll(tag(data, n.substring("#esoterra_depths:".length())));
                        else if (!n.startsWith("#")) found.add(n);
                    }
                    Set<String> types = new TreeSet<>();
                    types(part, types);
                    for (String type : types) {
                        if (!type.startsWith("esoterra_depths:")) continue;
                        String cls = featureClasses.get(type.substring("esoterra_depths:".length()));
                        if (cls != null) (type.equals("esoterra_depths:galleries_ruins") ? ruins : found).addAll(codeBlocks(cls));
                    }
                }
            }
        }
        List<String> made = new ArrayList<>();
        for (String b : found) if (MADE.matcher(b.substring(b.indexOf(':') + 1)).find()) made.add(b);
        assertTrue(made.isEmpty(), "made blocks in the two bottom layers: " + made + " (of " + found + ")");
        assertTrue(ruins.contains("minecraft:deepslate_bricks") && ruins.stream().noneMatch(b -> b.contains("blackstone")), "the ruins' stones: " + ruins);
        assertTrue(found.contains("minecraft:basalt") && found.contains("minecraft:magma_block"), "the scan found the layers' rock: " + found);
    }

    private static JsonObject json(Path p) throws IOException { return JsonParser.parseString(Files.readString(p)).getAsJsonObject(); }

    /**
     * Every block id or tag a feature's JSON may place or match: block states' "Name", and "block", "blocks" and "fluid"
     * values. Not "on" or "rock": those name the rock a feature grows on or pours out of, which it does not place.
     */
    private static void names(JsonElement e, Set<String> out) {
        if (e.isJsonObject()) {
            for (Map.Entry<String, JsonElement> en : e.getAsJsonObject().entrySet()) {
                JsonElement v = en.getValue();
                if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isString() && v.getAsString().contains(":")
                        && List.of("Name", "block", "blocks", "fluid").contains(en.getKey())) out.add(v.getAsString());
                if (v.isJsonArray() && List.of("blocks", "values").contains(en.getKey()))
                    for (JsonElement a : v.getAsJsonArray()) if (a.isJsonPrimitive() && a.getAsString().contains(":")) out.add(a.getAsString());
                names(v, out);
            }
        } else if (e.isJsonArray()) {
            for (JsonElement a : e.getAsJsonArray()) names(a, out);
        }
    }

    /** Every feature type a feature's JSON names (nested features too). */
    private static void types(JsonElement e, Set<String> out) {
        if (e.isJsonObject()) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("type") && o.get("type").isJsonPrimitive()) out.add(o.get("type").getAsString());
            for (Map.Entry<String, JsonElement> en : o.entrySet()) types(en.getValue(), out);
        } else if (e.isJsonArray()) {
            for (JsonElement a : e.getAsJsonArray()) types(a, out);
        }
    }

    /** A mod block tag's blocks, nested mod tags expanded (vanilla tags are left out: none of them names a made block). */
    private static Set<String> tag(Path data, String name) throws IOException {
        Set<String> out = new TreeSet<>();
        for (JsonElement v : json(data.resolve("tags/blocks/" + name + ".json")).getAsJsonArray("values")) {
            String id = v.isJsonObject() ? v.getAsJsonObject().get("id").getAsString() : v.getAsString();
            if (id.startsWith("#esoterra_depths:")) out.addAll(tag(data, id.substring("#esoterra_depths:".length())));
            else if (!id.startsWith("#")) out.add(id);
        }
        return out;
    }

    /** Each rock's blocks as DeepMaterials.resolve maps it, read from its source: the block, or Create's and its stand-in. */
    private static Map<String, List<String>> rockBlocks() throws IOException {
        String src = Files.readString(Path.of("src/main/java/com/explorationremix/world/gen/DeepMaterials.java"));
        Map<String, List<String>> out = new HashMap<>();
        Matcher m = Pattern.compile("case ([A-Z_]+) -> ([^;]+);").matcher(src);
        while (m.find()) out.put(m.group(1), codeIds(m.group(2)));
        return out;
    }

    /** The blocks a piece of code names: Blocks.X, ERBlocks.X and ERElements.X, create("x", ...) and "namespace:path" strings. */
    private static List<String> codeIds(String code) {
        List<String> ids = new ArrayList<>();
        Matcher b = Pattern.compile("\\b(ERElements|ERBlocks|Blocks)\\.([A-Z_]+)").matcher(code);
        while (b.find()) ids.add((b.group(1).startsWith("ER") ? "esoterra_depths:" : "minecraft:") + b.group(2).toLowerCase());
        Matcher c = Pattern.compile("create\\(\"([a-z_]+)\"").matcher(code);
        while (c.find()) ids.add("create:" + c.group(1));
        Matcher q = Pattern.compile("\"([a-z0-9_]+:[a-z0-9_]+)\"").matcher(code);
        while (q.find()) ids.add(q.group(1));
        return ids;
    }

    /** The mod's feature types and their classes, from ERWorldgen's registrations. */
    private static Map<String, String> featureClasses() throws IOException {
        String src = Files.readString(Path.of("src/main/java/com/explorationremix/registry/ERWorldgen.java"));
        Map<String, String> out = new HashMap<>();
        Matcher m = Pattern.compile("FEATURES\\.register\\(\"([a-z_]+)\",\\s*\\(\\)\\s*->\\s*new\\s+([A-Za-z]+)\\(").matcher(src);
        while (m.find()) out.put(m.group(1), m.group(2));
        return out;
    }

    /** The blocks a feature's code names (ClimbVinesFeature's vines, TerracePoolsFeature's fluids and so on). */
    private static List<String> codeBlocks(String cls) throws IOException {
        Path p = Path.of("src/main/java/com/explorationremix/world/feature/" + cls + ".java");
        assertTrue(Files.exists(p), "the source of feature class " + cls);
        return codeIds(Files.readString(p));
    }

    @Test
    void noMagmaShoreWhereTheWastelandKeepsItsLavaOff() {
        Terrain t = terrain();
        Stand looks = new Stand();
        looks.kept = true;
        Palette p = new Palette(t, SEED, looks);
        int W = t.shape.waterY(Terrain.WASTELAND), magma = 0;
        for (int k = 0; k < 40000; k++) {
            int y = W - 1 + k % 4;
            if (p.shell(DeepBiome.WASTELAND, Terrain.WASTELAND, k * 7 - 140000, y, (k * 29) % 3001 - 1500, 1, 8, false) == Rock.MAGMA) magma++;
        }
        assertEquals(0, magma, "magma on dry shore floors by an opening");
    }

    @Test
    void cryingObsidianSparingly() {
        Terrain t = terrain();
        Palette p = new Palette(t, SEED, new Stand());
        int W = t.shape.waterY(Terrain.GALLERIES), obsidian = 0, crying = 0;
        Random r = new Random(3);
        for (int k = 0; k < 200000; k++) {
            Rock q = p.shell(DeepBiome.OBSIDIAN_TUBES, Terrain.GALLERIES, r.nextInt(4000) - 2000, W + 45 + r.nextInt(60), r.nextInt(4000) - 2000,
                    1 + r.nextInt(8), 1 + r.nextInt(8), false);
            if (q == Rock.OBSIDIAN) obsidian++;
            if (q == Rock.CRYING_OBSIDIAN) crying++;
        }
        assertTrue(obsidian > 10000, "the tubes are lined with obsidian: " + obsidian);
        assertTrue(crying < 0.05 * (obsidian + crying), "crying obsidian " + crying + " of " + (obsidian + crying));
    }

    @Test
    void veinsAreRealOresInTheRockRoundThem() {
        // 0.23.3: gold, copper and iron are Esoterra: Core's real ores, each in the rock round it (vanilla's ores when it
        // is not installed), and no vanilla gold, copper or iron ore is chosen anywhere any more; 0.23.5: diamonds too
        assertEquals(Rock.LIMESTONE_GOLD_QUARTZ, Palette.goldIn(Rock.LIMESTONE));
        assertEquals(Rock.BLACKSTONE_GOLD_QUARTZ, Palette.goldIn(Rock.BLACKSTONE));
        assertEquals(Rock.BASALT_GOLD_QUARTZ, Palette.goldIn(Rock.BASALT));
        assertEquals(Rock.SMOOTH_BASALT_GOLD_QUARTZ, Palette.goldIn(Rock.SMOOTH_BASALT));
        assertEquals(Rock.SCORCHIA_GOLD_QUARTZ, Palette.goldIn(Rock.SCORCHIA));
        assertEquals(Rock.DEEPSLATE_GOLD_QUARTZ, Palette.goldIn(Rock.DEEPSLATE));
        Terrain t = terrain();
        Palette p = new Palette(t, SEED, new Stand());   // the Galleries' looks stood in for: their field is slow to build
        Shape s = t.shape;
        Set<Rock> old = EnumSet.of(Rock.GOLD_ORE, Rock.DEEPSLATE_GOLD_ORE, Rock.DEEPSLATE_COPPER_ORE, Rock.DEEPSLATE_IRON_ORE,
                Rock.IRON_ORE, Rock.DEEPSLATE_DIAMOND_ORE);
        Set<Rock> seen = EnumSet.noneOf(Rock.class);
        Random r = new Random(SEED);
        DeepBiome[] gardens = {DeepBiome.LANTERN_LAKE, DeepBiome.EMBER_GARDENS};
        for (int k = 0; k < 100000; k++) {
            int x = r.nextInt(4000) - 2000, z = r.nextInt(4000) - 2000;
            int above = 1 + r.nextInt(8), below = 1 + r.nextInt(8);
            boolean wet = r.nextInt(4) == 0;
            int y = s.bottom(Terrain.GARDENS) + r.nextInt(s.height(Terrain.GARDENS));
            seen.add(p.shell(gardens[k % 2], Terrain.GARDENS, x, y, z, above, below, wet));
            boolean gal = r.nextBoolean();
            int li = gal ? Terrain.GALLERIES : Terrain.WASTELAND;
            y = s.bottom(li) + r.nextInt(s.height(li));
            seen.add(p.shell(gal ? DeepBiome.BASALT_GALLERIES : DeepBiome.WASTELAND, li, x, y, z, above, below, wet));
            y = -64 + r.nextInt(120);
            seen.add(p.upperShell(DeepBiome.SILVER_FERN_RIFT, x, y, z, above, below, wet));
            seen.add(p.upperShell(DeepBiome.IVORY_ROOT_CAVERN, x, y, z, above, below, wet));
            // 0.23.5: the Deep Blue Rift's diamonds are Esoterra: Core's, in kimberlite
            y = s.bottom(Terrain.BLUE) + r.nextInt(s.height(Terrain.BLUE));
            seen.add(p.shell(DeepBiome.DEEP_BLUE_RIFT, Terrain.BLUE, x, y, z, above, below, false));
        }
        for (Rock q : old) assertFalse(seen.contains(q), q + " is still placed");
        for (Rock q : EnumSet.of(Rock.LIMESTONE_GOLD_QUARTZ, Rock.DEEPSLATE_GOLD_QUARTZ, Rock.BLACKSTONE_GOLD_QUARTZ,
                Rock.BASALT_GOLD_QUARTZ, Rock.SMOOTH_BASALT_GOLD_QUARTZ, Rock.ASURINE_CHALCOPYRITE,
                Rock.DEEPSLATE_CHALCOPYRITE, Rock.HEMATITE, Rock.LIMESTONE_HEMATITE, Rock.CALCITE_HEMATITE,
                Rock.KIMBERLITE_DIAMOND))
            assertTrue(seen.contains(q), q + " never placed");
    }

    @Test
    void noGoldInTheLowerGalleries() {
        // Taran, 2026-11-30: "Can you get rid of gold / gold quartz generating in the lower Basalt Galleries?" Every row of
        // the Galleries, the join's blend included (where a block may take the Wasteland's look), in every Galleries
        // biome, with no look queries, with stand-ins and with the noise fields' own: no gold quartz, gold ore or gilded
        // blackstone near open space or deep in the rock. The Wasteland over the join's rows keeps both.
        Terrain t = terrain();
        Shape s = t.shape;
        int lo = s.bottom(Terrain.GALLERIES), hi = s.top(Terrain.GALLERIES), blend = hi - Palette.JOIN_BLEND;
        int wasteland = hi + Palette.JOIN_BLEND, wTop = s.top(Terrain.WASTELAND);
        Random r = new Random(41);
        int wastelandLook = 0, wastelandBlack = 0;
        Set<Rock> wastelandGold = EnumSet.noneOf(Rock.class);
        for (Palette p : new Palette[]{new Palette(t, SEED, LookQueries.NONE), new Palette(t, SEED, new Stand()), t.palette}) {
            Spread spread = new Spread(r, 4000, 512, 5000);
            for (int k = 0; k < 120000; k++) {
                int[] at = spread.next();
                int x = at[0], z = at[1];
                // a third of the samples in the join's blend, where the Wasteland's look reaches down into the Galleries
                int y = k % 3 == 0 ? blend + 1 + r.nextInt(hi - blend) : lo + r.nextInt(hi - lo + 1);
                DeepBiome b = WITH_REEFS[r.nextInt(WITH_REEFS.length)];
                Rock q = p.shell(b, Terrain.GALLERIES, x, y, z, 1 + r.nextInt(8), 1 + r.nextInt(8), r.nextInt(4) == 0);
                assertFalse(GOLD.contains(q), q + " in " + b + " at " + x + " " + y + " " + z);
                Rock i = p.interior(Terrain.GALLERIES, x, y, z);
                assertFalse(GOLD.contains(i), i + " deep in the Galleries at " + x + " " + y + " " + z);
                if (b != DeepBiome.OBSIDIAN_TUBES && p.lookLayer(Terrain.GALLERIES, x, y, z) == Terrain.WASTELAND) {
                    wastelandLook++;
                    if (q == Rock.BLACKSTONE) wastelandBlack++;
                }
                int wy = wasteland + 1 + r.nextInt(wTop - wasteland);
                Rock w = p.shell(DeepBiome.WASTELAND, Terrain.WASTELAND, x, wy, z, 1 + r.nextInt(8), 1 + r.nextInt(8), r.nextInt(4) == 0);
                if (GOLD.contains(w)) wastelandGold.add(w);
            }
        }
        // the blend was sampled: Galleries blocks with the Wasteland's look, its blackstone kept
        assertTrue(wastelandLook > 1000 && wastelandBlack > 100, "Wasteland look in the Galleries' top rows: " + wastelandLook
                + " samples, " + wastelandBlack + " of them blackstone");
        assertTrue(wastelandGold.containsAll(EnumSet.of(Rock.GILDED_BLACKSTONE, Rock.BASALT_GOLD_QUARTZ, Rock.SMOOTH_BASALT_GOLD_QUARTZ)),
                "the Wasteland keeps its gold: " + wastelandGold);
    }

    @Test
    void columnsReadOneByOne() {
        // over rows either side of the tide's mark: a block is in its column's stone, or smooth basalt where the tide
        // turned it
        Terrain t = terrain();
        Palette p = new Palette(t, SEED, new Stand());
        int W = t.shape.waterY(Terrain.GALLERIES), same = 0, all = 0;
        for (int c = 0; c < 2000; c++) {
            int x0 = Math.floorDiv(c * 3 * 37 - 100000, 3) * 3, z0 = (c * 3 * 53) % 6000 - 3000;   // the corner of a 3x3 column
            Map<Rock, Integer> count = new EnumMap<>(Rock.class);
            for (int y = W + 20; y < W + 70; y++) for (int dx = 0; dx < 3; dx++) for (int dz = 0; dz < 3; dz++) {
                // (until 0.25.9 a speck of gold quartz in the walls, left out of the count)
                count.merge(p.shell(DeepBiome.BASALT_GALLERIES, Terrain.GALLERIES, x0 + dx, y, z0 + dz, 12, 12, false), 1, Integer::sum);
            }
            int best = 0;
            for (Map.Entry<Rock, Integer> e : count.entrySet())
                best = Math.max(best, e.getValue() + (e.getKey() == Rock.SMOOTH_BASALT ? 0 : count.getOrDefault(Rock.SMOOTH_BASALT, 0)));
            same += best;
            all += count.values().stream().mapToInt(Integer::intValue).sum();
        }
        assertTrue(same > 0.95 * all, "blocks of a column in its column's stone or smooth basalt: " + same + " of " + all);
    }
}
