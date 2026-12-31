package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.structure.BuiltLand;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.IntBinaryOperator;

/** What the biome overhaul's land features share (Phase 2, 0.39.9): the ground, soil, and seeded noise. */
final class LandBlocks {
    private LandBlocks() {}

    /** Soil a feature may cover or cut: grass, dirt, podzol, coarse and rooted dirt, moss (not mud, sand or clay). */
    static boolean soil(BlockState s) {
        return s.is(BlockTags.DIRT) && !s.is(Blocks.MUD) && !s.is(Blocks.MUDDY_MANGROVE_ROOTS);
    }

    /** Natural ground that can take a cliff face or a pool. Keep ores, trunks, powder snow,
     * liquids and blocks of structures out of the cut. */
    static boolean earth(BlockState s) {
        return soil(s) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF);
    }

    /** Open to a feature: air, or a plant that gives way (grass, ferns, flowers, snow). */
    static boolean open(BlockState s) {
        return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
    }

    /**
     * A neighbouring chunk can already have grown flowers or tall grass here. Worldgen writes do not send
     * neighbour updates, so check both halves when a feature has changed their support.
     */
    static void checkPlants(WorldGenLevel level, BlockPos support) {
        BlockPos p = support.above();
        for (int i = 0; i < 2; i++, p = p.above()) {
            BlockState state = level.getBlockState(p);
            if (!(state.getBlock() instanceof BushBlock) || state.canSurvive(level, p)) break;
            level.setBlock(p, state.getFluidState().createLegacyBlock(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * The top block of the ground at a column (or of the water on it): vanilla's no-leaves heightmap, then down through
     * whatever trees left there, logs, leaves, huge mushrooms, bee nests and the plants and shelves on them. A tree a
     * chunk next door grew over the column reaches the heightmap before this chunk's own features run, so the heightmap
     * alone stands on its branches (0.39.9: the steep ground then took the ground round every such crown for a cliff).
     * Where a town of another mod's stands in the chunk next door (0.50.7) it is the land's ground and not a roof.
     */
    static BlockPos ground(LevelReader level, int x, int z) {
        int under = BuiltLand.beside(x, z);
        if (under != Integer.MIN_VALUE) return new BlockPos(x, under, z);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
        int bottom = level.getMinBuildHeight();
        if (p.getY() < bottom) {
            return p.setY(beyond(x, z, bottom, (a, b) -> level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, a, b),
                    (a, b) -> ground(level, a, b).getY())).immutable();
        }
        for (int k = 0; k < 64 && p.getY() > bottom; k++) {
            BlockState s = level.getBlockState(p);
            if (!s.getFluidState().isEmpty() || !growth(s) && s.isFaceSturdy(level, p, Direction.UP)) break;
            p.move(Direction.DOWN);
        }
        return p.immutable();
    }

    /**
     * How high the land lay at a column next door before any feature touched it (0.50.7), where that chunk still knows: the same whether it is done already or
     * not. A dune that looked at the raised ground there found no pit to stop short of, and ended in a straight line at the chunk's edge.
     *
     * @param now how high it lies by now, for a chunk that has forgotten: one read from a file, or finished
     */
    static int before(WorldGenLevel level, int x, int z, int now) {
        ChunkAccess chunk = level.getChunk(x >> 4, z >> 4);
        if (!chunk.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE_WG)) return now;
        int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x & 15, z & 15);
        return y < level.getMinBuildHeight() ? now : y;
    }

    /** The same for any column, its own chunk's too (0.50.8). */
    static int before(WorldGenLevel level, int x, int z) {
        int y = before(level, x, z, Integer.MIN_VALUE);
        return y == Integer.MIN_VALUE ? ground(level, x, z).getY() : y;
    }

    /**
     * How high the ground of a column lies whose chunk is not made yet: as high as that of the nearest column beside it
     * that is (0.49.7). Distant Horizons makes the chunks of its far land three by three, with nothing round them, and each
     * rule that looks about a column took the edge of what was made for a drop to the world's floor: straight grey strips
     * of bare rock along the edges of every such square, two blocks wide and six in the cold lands, over a fifth of the
     * grass near the player, and trenches as straight through the dunes.
     *
     * @param height the heightmap's first free block over a column, no higher than {@code bottom} where nothing is made
     */
    static int beyond(int x, int z, int bottom, IntBinaryOperator height, IntBinaryOperator ground) {
        int west = x >> 4 << 4, north = z >> 4 << 4, best = Integer.MAX_VALUE, y = bottom - 1;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int nx = dx == 0 ? x : dx < 0 ? west - 1 : west + 16, nz = dz == 0 ? z : dz < 0 ? north - 1 : north + 16;
                int far = Math.abs(nx - x) + Math.abs(nz - z);
                if (far == 0 || far >= best || height.applyAsInt(nx, nz) <= bottom) continue;
                best = far;
                y = ground.applyAsInt(nx, nz);
            }
        }
        return y;
    }

    /** What a tree leaves over the ground: logs and wood, leaves, huge mushrooms' blocks and bee nests. */
    static boolean growth(BlockState s) {
        return s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.BEEHIVES) || s.is(Blocks.MUSHROOM_STEM)
                || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(ERBlocks.GIANT_GLOWCAP.get()) || s.is(ERBlocks.GIANT_GLOWCAP_STEM.get());
    }

    private static volatile Perlin[] cache;
    private static volatile long cacheSeed;

    /** How many noise fields a world has. */
    private static final int FIELDS = 75;

    /**
     * A noise field of the world's seed, made once a world: salt 0 to 7 the land features', 8 to 31 the groves' and more of
     * the land features', 32 on the jungles' ravines and crags (0.44.0), 48 on the coasts' (0.45.0), 60 on the rivers'
     * and the seas' (0.45.1), 68 on the cave mouths' rims (0.45.8), 71 the caves' in the mountains' cliffs and 72 the
     * swamps' pools (0.45.9), 73 where one land's ground runs over into the next (0.46.0).
     */
    static Perlin noise(long seed, int salt) {
        Perlin[] c = cache;
        if (c == null || cacheSeed != seed) {
            c = new Perlin[FIELDS];
            for (int i = 0; i < FIELDS; i++) c[i] = new Perlin(seed ^ (0x1A4D_5EEDL * (i + 1)) ^ 0x7E3A11L);
            cacheSeed = seed;
            cache = c;
        }
        return c[salt];
    }

    /** The value that a share of the ground lies under in two octaves of such a field: share by share, as measured over 4,000 blocks square. */
    private static final double[] SHARES = {0, 0.05, 0.1, 0.2, 0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 0.95, 1},
            VALUES = {-0.75, -0.371, -0.293, -0.197, -0.124, -0.061, -0.002, 0.058, 0.123, 0.198, 0.298, 0.377, 0.75};

    /** The field's value with this share of the ground under it (tools/surface_temperate.py's QUANTILES). */
    static double under(double share) {
        int i = 1;
        while (i < SHARES.length - 1 && share > SHARES[i]) i++;
        double t = Math.max(0, Math.min(1, (share - SHARES[i - 1]) / (SHARES[i] - SHARES[i - 1])));
        return VALUES[i - 1] + t * (VALUES[i] - VALUES[i - 1]);
    }
}
