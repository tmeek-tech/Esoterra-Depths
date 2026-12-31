package com.explorationremix.world.surface.land;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A feature that lays the top of whole lands (bare rock on the mountains, scree, limestone pavement), and can tell what it
 * leaves on a column without a world round it: for the rough far land, which stands in until chunks are made there
 * ({@link com.explorationremix.world.gen.FarGround}, 0.50.0). Such a feature runs once a chunk, over all its columns.
 */
public interface LaysGround<C extends FeatureConfiguration> {
    /** What lies on top of a column of dry land once this feature has run, where {@code top} lay before: the same where it leaves it alone. */
    BlockState laid(C config, Holder<Biome> biome, BlockState top, Column at);

    /** Whether it sweeps the snow of a cold land into drifts, and {@link #laid} tells where it lies and where the ground is bare. */
    default boolean drifts(C config, Holder<Biome> biome) { return false; }

    /** A column, {@code y} its top block, the world's seed, and the ground round it. */
    record Column(long seed, int x, int y, int z, Round round) {
        /** How far the ground rises at most {@code reach} blocks off, in the four directions. */
        public double rise(int reach) {
            return Math.max(Math.max(round.over(reach, 0), round.over(-reach, 0)), Math.max(round.over(0, reach), round.over(0, -reach)));
        }

        /** How far it falls at most. */
        public double fall(int reach) {
            return -Math.min(Math.min(round.over(reach, 0), round.over(-reach, 0)), Math.min(round.over(0, reach), round.over(0, -reach)));
        }
    }

    /** The lie of the land round a column. */
    interface Round {
        /** How much higher the ground is so many blocks off. */
        double over(int dx, int dz);
    }
}
