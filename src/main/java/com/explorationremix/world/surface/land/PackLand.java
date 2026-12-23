package com.explorationremix.world.surface.land;

import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.SubBiomes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.List;

/**
 * What the coasts' shapes read of the land the pack makes (biome overhaul, Phase 6, 0.45.0), apart from the blocks that
 * stand in a chunk: a world's {@link SurfaceOracle}, or a coast painted for a test or a preview.
 */
interface PackLand {
    int seaLevel();

    /** The pack's ground at a column, in blocks over the sea. */
    int ground(int x, int z);

    /** The land at a column, sub-biomes and all. */
    Holder<Biome> biome(int x, int z);

    /** How warm a column's land is, -1 to 1 (the climate its biomes are chosen by). */
    float temperature(int x, int z);

    /** The pack's density at a point: over 0 in its rock. */
    double density(int x, int y, int z);

    /** Every site of a hidden landscape whose middle lies within reach of a column. */
    List<SubBiomes.Site> sites(Holder<Biome> landscape, int x, int z, double reach);

    /** The site of a hidden landscape that a column lies in, or null. */
    @Nullable
    SubBiomes.Site site(Holder<Biome> landscape, int x, int z);

    /** A world's. */
    record World(SurfaceOracle oracle, SubBiomes subs) implements PackLand {
        @Override
        public int seaLevel() { return oracle.seaLevel(); }

        @Override
        public int ground(int x, int z) { return oracle.at(x, z).y() - oracle.seaLevel(); }

        @Override
        public Holder<Biome> biome(int x, int z) { return oracle.biome(x, z); }

        @Override
        public float temperature(int x, int z) { return oracle.temperature(x, z); }

        @Override
        public double density(int x, int y, int z) { return oracle.packDensity(x, y, z); }

        @Override
        public List<SubBiomes.Site> sites(Holder<Biome> landscape, int x, int z, double reach) { return subs.sitesWithin(landscape, x, z, reach); }

        @Override
        public SubBiomes.Site site(Holder<Biome> landscape, int x, int z) { return subs.siteOf(landscape, x, z); }
    }
}
