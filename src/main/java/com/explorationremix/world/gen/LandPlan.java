package com.explorationremix.world.gen;

import com.explorationremix.world.surface.HeightBands;
import com.explorationremix.world.surface.SubBiomes;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/**
 * What the rules of features ask of the world's plan at a place, and round it where no chunk is made yet: the world's own
 * answers ({@link SurfaceOracle}), or those of a level that has some for less (0.50.4). In the rough far land
 * ({@link TreeLand}) looking for the real ground under each tree would cost more than all else about them.
 */
public interface LandPlan {
    /** What lies on a column: a sub-biome, or the land itself. */
    Holder<Biome> biome(int x, int z);

    /** The land of a column, whichever of its sub-biomes lies there. */
    Holder<Biome> land(int x, int z);

    /** The height band of a column. */
    HeightBands.Band band(int x, int z, HeightBands bands);

    /** How deep a column lies in an edge of its land ({@link SubBiomes#edgeDepth}), -1 where it lies in none. */
    double edgeDepth(int x, int z);

    /** The plan that a level's features go by. */
    static LandPlan of(Object level, SurfaceOracle oracle) { return level instanceof LandPlan own ? own : oracle; }
}
