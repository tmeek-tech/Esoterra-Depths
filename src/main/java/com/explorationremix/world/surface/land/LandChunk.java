package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import javax.annotation.Nullable;

/**
 * A chunk of a land whose ground is shaped as a whole (0.44.0, the jungles' ravines and crags): how far a column lies
 * inside the land, and the pack's own ground there, smoothed. Both come from the oracle, never from what stands in the
 * world, so two chunks side by side give a column of either the same answer whichever is made first.
 */
final class LandChunk {
    /** The lattice the land's share is read on: every 8 blocks, three points out from the chunk on every side. */
    private static final int STEP = 8, OUT = 3, LAT = 2 + 2 * OUT + 1;
    /** How far round a column its share of the land is taken. */
    private static final double ROUND = 22;

    final WorldGenLevel level;
    final int x0, z0, sea;
    final long seed;
    private final SurfaceOracle oracle;
    private final boolean[][] lat = new boolean[LAT][LAT];
    private final Long2DoubleOpenHashMap knots = new Long2DoubleOpenHashMap();
    private Shelter shelter;

    private LandChunk(WorldGenLevel level, SurfaceOracle oracle, int x0, int z0) {
        this.level = level;
        this.oracle = oracle;
        this.x0 = x0;
        this.z0 = z0;
        sea = level.getSeaLevel();
        seed = level.getSeed();
        knots.defaultReturnValue(Double.NaN);
    }

    /** The chunk being decorated, or null where none of the land lies near it or the world has no oracle. */
    @Nullable
    static LandChunk of(FeaturePlaceContext<?> ctx, HolderSet<Biome> land) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource())) return null;
        LandChunk c = new LandChunk(ctx.level(), oracle, ctx.origin().getX() & ~15, ctx.origin().getZ() & ~15);
        boolean any = false;
        for (int a = 0; a < LAT; a++)
            for (int b = 0; b < LAT; b++) any |= c.lat[a][b] = land.contains(oracle.biome(c.x0 + (a - OUT) * STEP, c.z0 + (b - OUT) * STEP));
        return any ? c : null;
    }

    /**
     * How far inside its land a column of the chunk (or one just outside it) lies: 1 well inside, falling to nothing at
     * the border and beside a structure.
     */
    double share(int x, int z) {
        double sum = 0, hit = 0;
        for (int a = 0; a < LAT; a++) {
            for (int b = 0; b < LAT; b++) {
                double dx = x0 + (a - OUT) * STEP - x, dz = z0 + (b - OUT) * STEP - z, d2 = dx * dx + dz * dz;
                if (d2 > ROUND * ROUND) continue;
                double weight = 1 - Math.sqrt(d2) / (ROUND + 2);
                sum += weight;
                if (lat[a][b]) hit += weight;
            }
        }
        double in = sum == 0 ? 0 : DuneField.smooth((hit / sum - 0.42) / 0.43);
        if (in <= 0) return 0;
        if (shelter == null) shelter = Shelter.round(level, x0, z0);
        return in * shelter.at(x, (int) ground(x, z), z);
    }

    /** The biome a column's land has. */
    Holder<Biome> biome(int x, int z) { return oracle.biome(x, z); }

    /** The pack's ground, smoothed over some 16 blocks. */
    double ground(double x, double z) {
        double fx = x / STEP, fz = z / STEP;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        double u = fx - i, v = fz - j;
        return (knot(i, j) * (1 - u) + knot(i + 1, j) * u) * (1 - v) + (knot(i, j + 1) * (1 - u) + knot(i + 1, j + 1) * u) * v;
    }

    private double knot(int i, int j) {
        long key = BlockPos.asLong(i, 0, j);
        double k = knots.get(key);
        if (Double.isNaN(k)) knots.put(key, k = (2 * raw(i, j) + raw(i - 1, j) + raw(i + 1, j) + raw(i, j - 1) + raw(i, j + 1)) / 6.0);
        return k;
    }

    /** Under the sea its bed counts as lying just under the water: a ravine near the shore is no pit. */
    private int raw(int i, int j) { return Math.max(sea - 3, oracle.at(i * STEP, j * STEP).y()); }

    /** How steep that ground is: blocks up per block along. */
    double steepness(double x, double z) {
        return Math.hypot(ground(x + 5, z) - ground(x - 5, z), ground(x, z + 5) - ground(x, z - 5)) / 10;
    }
}
