package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** What the biome overhaul's land features share (Phase 2, 0.39.9): the ground, soil, and seeded noise. */
final class LandBlocks {
    private LandBlocks() {}

    /** Soil a feature may cover or cut: grass, dirt, podzol, coarse and rooted dirt, moss (not mud, sand or clay). */
    static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) && !s.is(Blocks.MUD) && !s.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    /** Open to a feature: air, or a plant that gives way (grass, ferns, flowers, snow). */
    static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    /** The top block of the ground at a column, leaves, logs' crowns and plants left out (vanilla's no-leaves heightmap). */
    static BlockPos ground(LevelReader level, int x, int z) {
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
    }

    private static volatile Perlin[] cache;
    private static volatile long cacheSeed;

    /** A noise field of the world's seed (salt 0 to 7), made once a world. */
    static Perlin noise(long seed, int salt) {
        Perlin[] c = cache;
        if (c == null || cacheSeed != seed) {
            c = new Perlin[8];
            for (int i = 0; i < 8; i++) c[i] = new Perlin(seed ^ (0x1A4D_5EEDL * (i + 1)) ^ 0x7E3A11L);
            cacheSeed = seed;
            cache = c;
        }
        return c[salt & 7];
    }
}
