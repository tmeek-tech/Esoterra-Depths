package com.explorationremix.world.surface.land;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * {@code esoterra_depths:fine_sand} (0.50.8): lays the thin layers of sand that {@link DryGroundFeature}'s dunes and {@link BlownSandFeature} left over,
 * once everything has grown and been built: on open sand alone, never on a village's street or in a doorway, and none in the place of a plant.
 */
public final class FineSandFeature extends Feature<NoneFeatureConfiguration> {
    public FineSandFeature() { super(NoneFeatureConfiguration.CODEC); }

    /** From so many eighths on a plant is lifted: it would stand in a hole. A cactus sooner, as sand may not lie against it ({@link #byCactus}). */
    private static final int HOLE = 4, CACTUS = 2;

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        ChunkPos chunk = new ChunkPos(ctx.origin());
        FineSand sand = FineSand.take(chunk);
        if (sand == null || !FineSand.known()) return false;
        WorldGenLevel level = ctx.level();
        boolean laid = false;
        for (int pass = 0; pass < 2; pass++) {
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    int deep = sand.deep(x, z);
                    if (deep == 0) continue;
                    BlockPos on = new BlockPos(x, sand.on(x, z), z), p = on.above();
                    BlockState s = level.getBlockState(on);
                    boolean red = s.is(Blocks.RED_SAND) || sand.rock(x, z) && s.is(BlockTags.TERRACOTTA);
                    if (!red && !s.is(Blocks.SAND)) continue;
                    if (pass == 0) laid |= deep >= (level.getBlockState(p).is(Blocks.CACTUS) ? CACTUS : HOLE) && lift(level, p, red ? Blocks.RED_SAND : Blocks.SAND);
                    else if (free(level, p)) laid |= level.setBlock(p, FineSand.layer(red, deep > 1 && byCactus(level, p) ? 1 : deep), Block.UPDATE_CLIENTS);
                }
            }
        }
        return laid;
    }

    /** Heaps a block of sand under a plant: it holds what blows against it. */
    private static boolean lift(WorldGenLevel level, BlockPos p, Block sand) {
        List<BlockState> plant = new ArrayList<>();
        BlockPos.MutableBlockPos up = p.mutable();
        for (BlockState s = level.getBlockState(up); DryGroundFeature.plant(s); s = level.getBlockState(up.move(Direction.UP))) plant.add(s);
        if (plant.isEmpty() || !level.getBlockState(up).isAir()) return false;
        level.setBlock(p, sand.defaultBlockState(), MOVED);
        // reeds stand by their water or not at all
        if (!plant.get(0).canSurvive(level, p.above())) {
            level.setBlock(p, plant.get(0), MOVED);
            return false;
        }
        for (int k = plant.size(); k > 0; k--) level.setBlock(p.above(k), plant.get(k - 1), MOVED);
        return true;
    }

    private static final int MOVED = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** Air, or the half block that Terrain Slabs laid at the foot of a ledge, if nothing stands on that. */
    private static boolean free(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.isAir() || TerrainSlabsCompat.washable(s) && level.getBlockState(p.above()).isAir();
    }

    /** A cactus breaks where anything firm lies against it, and more than one layer of sand is that. */
    private static boolean byCactus(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(p.relative(d)).is(Blocks.CACTUS)) return true;
        return false;
    }
}
