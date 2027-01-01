package com.explorationremix.world.gen;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.density.GroundBeard;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.LandCaves;
import com.explorationremix.world.terrain.UpperShapes;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.PlantCaves;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.WetCaves;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.TagKey;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

/**
 * Below the pack's floor the biome comes from the terrain. Above it: the Silver Fern Rift and the Ivory Root Cavern
 * take the spaces carved for them (the Lush Fern Rift and the Lush Root Cavern under jungles), and the entrances theirs (the Root Vaults, frozen near their mouths under snowy
 * forests, the sinkholes and the oasis hollows). Elsewhere the pack's own choice stands, with these changes: where it
 * would put the deep dark (which moved down into the Blue Reaches) it gets what the pack would have chosen without the
 * deep dark; lush caves under cold ground become the Frost Fern Grotto; and the pack's ordinary caves (its surface
 * biome carried underground) become plant caves wherever the growth field says so ({@link PlantCaves}), lush caves or,
 * under cold ground, the Frost Fern Grotto, never within 18 blocks of the ground. Under the dry lands they and the lush
 * caves become the Painted Caves instead, but for the hearts of the plant caves, and in the dark rock under every warm
 * land what stays bare the Glowworm Caverns ({@link LandCaves}, 0.46.3). Close under the swamps the Root Vaults, the lush and
 * dripstone caves and the pack's ordinary ones are the Foxfire Hollows ({@link WetCaves}, 0.49.3), but for the grottoes
 * under cold ground; and close under the rivers what the pack leaves bare takes the caves of the climate (0.51.3, see
 * {@link #riverside}). The pack's other cave biomes (dripstone caves) keep their places elsewhere. Tectonic's underground rivers keep the biome the pack gives them: no plant cave in or near one,
 * and the pack's own lush caves there take the surface biome ({@link PlantCaves#nearRiver}).
 */
public final class DeepBiomeResolver implements BiomeResolver {
    private static final TagKey<Biome> FORGE_CAVE = TagKey.create(Registries.BIOME, new ResourceLocation("forge", "is_cave"));
    private static final TagKey<Biome> FORGE_UNDERGROUND = TagKey.create(Registries.BIOME, new ResourceLocation("forge", "is_underground"));

    private final BiomeResolver inner;
    private final Terrain terrain;
    private final Entrances entrances;
    private final UpperShapes shapes;
    private final Overhead overhead;
    private final PlantCaves plants;
    private final LandCaves lands;
    private final WetCaves wet;
    private final Holder<Biome> frost, lush, lushRift, lushCavern, painted, glowworms, hollows;
    private final boolean replace;
    /** The ground round the buildings near the chunk, null where none stands in its land. */
    @javax.annotation.Nullable
    private final GroundBeard ground;

    /** For places asked about on their own (tools): as if no building stood there. */
    public DeepBiomeResolver(BiomeResolver inner, Terrain terrain) { this(inner, terrain, null); }

    /** @param ground the ground round the buildings near the chunk that is made, null for none */
    public DeepBiomeResolver(BiomeResolver inner, Terrain terrain, @javax.annotation.Nullable GroundBeard ground) {
        this.inner = inner;
        this.ground = ground;
        this.terrain = terrain;
        this.entrances = DeepWorld.entrances();
        this.shapes = DeepWorld.shapes();
        this.overhead = DeepWorld.oracle();
        this.plants = DeepWorld.plants();
        this.frost = DeepBiomes.frostGrotto();
        this.lush = DeepBiomes.lushCaves();
        this.lushRift = DeepBiomes.lushRift();
        this.lushCavern = DeepBiomes.lushCavern();
        this.lands = DeepWorld.landCaves();
        this.painted = DeepBiomes.paintedCaves();
        this.glowworms = DeepBiomes.glowwormCaverns();
        this.wet = DeepWorld.wetCaves();
        this.hollows = DeepBiomes.foxfireHollows();
        this.replace = DeepBiomes.rootvaults() != null;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        int x = QuartPos.toBlock(qx) + 2, y = QuartPos.toBlock(qy) + 2, z = QuartPos.toBlock(qz) + 2;
        if (y < terrain.shape.packFloor) return DeepBiomes.holder(terrain.biomeAt(x, y, z));
        DeepBiome upper = terrain.upperBiome(x, y, z);
        if (upper != null) return DeepBiomes.holder(upper);
        if (entrances != null) {
            Entrances.Area a = entrances.areaAt(x, y, z);
            if (a != null) {
                Holder<Biome> h = DeepBiomes.area(a);
                if (h != null) return h;
            }
        }
        if (swampSkin(x, y, z) || shapes != null && DeepWorld.oracle() != null && (shapes.landHolds(x, y, z) || ground != null && ground.landHolds(x, y, z)))
            return DeepWorld.oracle().biome(x, z);
        if (shapes != null && replace) {
            // The noise shapes: a rift takes the Silver Fern Rift's biome, a hall the Ivory Root Cavern's (the Frost Fern
            // Grotto's under cold ground, their lush kin under jungles, 0.44.2); the warrens and sinkholes their
            // entrance's, by what covers the ground.
            int p = shapes.piece(x, y, z);
            // The rift keeps its ledges and stream. In the cold the grotto biome gives it its shell,
            // frozen water, frost moss and icicles. The den routes above take precedence as before.
            if (p == UpperShapes.PIECE_RIFT) {
                if (frost != null && shapes.cold(x, z)) return frost;
                return lushRift != null && shapes.underJungle(x, z) ? lushRift : DeepBiomes.holder(DeepBiome.SILVER_FERN_RIFT);
            }
            if (p == UpperShapes.PIECE_HALL)
                return lushCavern != null && shapes.underJungle(x, z) ? lushCavern : DeepBiomes.holder(DeepBiome.IVORY_ROOT_CAVERN);
            if (p == UpperShapes.PIECE_COLD_HALL && frost != null) return frost;
            Entrances.Area a = shapes.areaAt(x, y, z);
            if (a != null) {
                Holder<Biome> h = a == Entrances.Area.ROOTVAULTS && wet(x, y, z) == WetCaves.Kind.BOG ? hollows : null;
                if (h == null) h = DeepBiomes.area(a);
                if (h != null) return h;
            }
        }
        if (replace) {
            WetCaves.Kind kind = wet(x, y, z);
            boolean bog = kind == WetCaves.Kind.BOG && hollows != null;
            if (bog && !overhead.at(x, z).cold()) return hollows;
            Holder<Biome> b = ordinary(qx, qy, qz, sampler, x, y, z);
            if (bog) return b == frost ? b : hollows; // under cold land the frost keeps its grottoes
            return kind == WetCaves.Kind.RIVER ? riverside(b, x, y, z) : b;
        }
        return ordinary(qx, qy, qz, sampler, x, y, z);
    }

    /** The biome of what the noise shapes and the wet lands leave to the pack. */
    private Holder<Biome> ordinary(int qx, int qy, int qz, Climate.Sampler sampler, int x, int y, int z) {
        Holder<Biome> b = inner.getNoiseBiome(qx, qy, qz, sampler);
        if (!replace) return b;
        if (b.is(Biomes.DEEP_DARK)) {
            b = DeepBiomes.withoutDeepDark(b, qx, qy, qz, sampler, x, z);
            // what the pack would have put there, as the biome source puts it: its sub-biome where one takes its place
            SurfaceOracle o = DeepWorld.subBiomeOracle();
            if (o != null) b = o.resolve(b, x, z);
        }
        return plants(b, x, y, z);
    }

    /**
     * Whether the pack's caves and the Root Vaults' tunnels at a block lie close under a swamp or along a river (0.49.3).
     * The rifts, halls and sinkholes keep their own looks, as do Tectonic's underground rivers and the glowworms' halls under
     * the dark rock's contact.
     */
    private WetCaves.Kind wet(int x, int y, int z) {
        WetCaves.Kind kind = wet == null || overhead == null ? WetCaves.Kind.NONE : wet.at(x, y, z);
        if (kind == WetCaves.Kind.NONE || lands != null && glowworms != null && lands.at(x, y, z, false, y) == LandCaves.Kind.GLOWWORM) return WetCaves.Kind.NONE;
        return plants != null && plants.nearRiver(x, y, z) ? WetCaves.Kind.NONE : kind; // last, as it is the dearest
    }

    /**
     * The caves along a river (0.51.3, Taran: "Riverworn Caves should mostly look like the caves of the climate they're in"):
     * what grows there stays, and what the pack leaves bare are the Root Vaults, frozen ones under cold land, the Painted
     * Caves wherever a dry land's rock is painted, and lush caves deep enough under a jungle. Until then a biome of their own,
     * in marble.
     */
    private Holder<Biome> riverside(Holder<Biome> b, int x, int y, int z) {
        if (b.is(Biomes.LUSH_CAVES) || b.is(Biomes.DRIPSTONE_CAVES) || b.is(FORGE_CAVE) || b.is(FORGE_UNDERGROUND)) return b;
        Holder<Biome> h;
        if (overhead.at(x, z).cold()) h = DeepBiomes.area(Entrances.Area.FROZEN_ROOTVAULTS);
        else if (lands != null && lands.dry(x, z)) h = lands.paintedRock().paint(x, y, z) != Overhead.Paint.NONE ? painted : null;
        else if (lush != null && shapes != null && overhead.low(x, z) - (y + 1) >= PlantCaves.MIN_DEPTH && shapes.underJungle(x, z)) h = lush;
        else h = DeepBiomes.area(Entrances.Area.ROOTVAULTS);
        return h != null ? h : b;
    }

    /** How far under the sea a swamp keeps its own biome, in blocks: its water and all that shows of its bed. */
    private static final int SWAMP_SKIN = 8;

    /**
     * True from the skin of a swamp up, where the land's own biome holds (0.46.2). Its ground is laid out at the water's own
     * level ({@code WetLandFeature}), ten blocks and more under what the pack left at a hill's foot, which is the ground the
     * caves' biomes go by: there the Root Vaults came out into the open, or the pack's dripstone caves, and a band of
     * turquoise or bright blue water lay across the swamp's.
     */
    private boolean swampSkin(int x, int y, int z) {
        return overhead != null && y > overhead.seaLevel() - SWAMP_SKIN && DeepWorld.oracle() != null && overhead.boggy(x, z);
    }

    /**
     * Lush caves under cold ground become the Frost Fern Grotto; ordinary caves become plant caves where they grow. Both
     * only where the cell's top lies {@link PlantCaves#MIN_DEPTH} or more under the lowest ground of its column: the
     * pack's lush caves that come up nearer to cold ground take the surface biome, as its other caves do. Neither in or
     * near one of Tectonic's underground rivers, where the pack's lush caves take the surface biome too. The surface
     * biome's own ores still go into their rock (see {@code BiomeFilterMixin}). The caves that take the look of their land
     * (0.46.3) likewise: the dry lands' painted caves, and the glowworms' halls wherever nothing else grows in them.
     */
    private Holder<Biome> plants(Holder<Biome> b, int x, int y, int z) {
        if (overhead == null || plants == null) return b;
        boolean isLush = b.is(Biomes.LUSH_CAVES);
        if (!isLush && (b.is(FORGE_CAVE) || b.is(FORGE_UNDERGROUND) || b.is(Biomes.DRIPSTONE_CAVES))) return b;
        Overhead.Surface s = overhead.at(x, z);
        int low = overhead.low(x, z);
        LandCaves.Kind land = lands == null ? LandCaves.Kind.NONE : lands.at(x, y, z, s.cold(), low);
        boolean paint = land == LandCaves.Kind.PAINTED && painted != null, glow = land == LandCaves.Kind.GLOWWORM && glowworms != null;
        // under a dry land only the hearts of the plant caves stay green, gardens in the painted rock; the rest of its caves
        // are the painted ones, with the dark halls below
        boolean dry = lands != null && lands.dry(x, z);
        if (isLush) {
            if (plants.nearRiver(x, y, z)) return surface(b, x, z);
            if (paint) return plants.heart(x, y, z, s.y(), low) ? b : painted;
            if (dry) return glow ? glowworms : surface(b, x, z);
            if (!s.cold() || frost == null) return b;
            if (low - (y + 1) >= PlantCaves.MIN_DEPTH) return frost;
            return surface(b, x, z);
        }
        // the river test last, as it is the dearest
        if (paint) {
            if (plants.nearRiver(x, y, z)) return b;
            return lush != null && plants.heart(x, y, z, s.y(), low) ? lush : painted;
        }
        if (!dry && y >= terrain.shape.packFloor + 10 && plants.grows(x, y, z, s.y(), low) && !plants.nearRiver(x, y, z)) {
            if (s.cold()) return frost != null ? frost : b;
            return lush != null ? lush : b;
        }
        // (Tectonic's rivers lie far over these halls)
        return glow ? glowworms : b;
    }

    /** The biome of the ground over a column, as the pack's ordinary caves under it have; {@code b} without the oracle. */
    private static Holder<Biome> surface(Holder<Biome> b, int x, int z) {
        SurfaceOracle o = DeepWorld.oracle();
        return o != null ? o.biome(x, z) : b;
    }
}
