package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.land.CoastGroundFeature.Land;
import com.explorationremix.world.terrain.Hashing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * {@code esoterra_depths:coast_plants} (biome overhaul, Phase 6, 0.45.0): one run a chunk over its columns, planting what
 * {@link CoastPlants} says grows at each on the ground {@link CoastGroundFeature} has shaped.
 */
public final class CoastPlantsFeature extends Feature<CoastGroundFeature.Config> {
    public CoastPlantsFeature() { super(CoastGroundFeature.Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<CoastGroundFeature.Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource()) || oracle.subBiomes() == null) return false;
        return plant(ctx.level(), ctx.config(), new PackLand.World(oracle, oracle.subBiomes()), ctx.origin().getX() & ~15, ctx.origin().getZ() & ~15);
    }

    /** Plants a chunk; false where nothing grew. */
    static boolean plant(WorldGenLevel level, CoastGroundFeature.Config config, PackLand land, int x0, int z0) {
        CoastChunk<Land> coast = CoastChunk.of(land, x0, z0, Land.values().length, config::at);
        if (coast == null) return false;
        long seed = level.getSeed();
        CoastPlants plants = new CoastPlants(seed);
        boolean changed = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                BlockPos ground = LandBlocks.ground(level, x, z), at = ground.above();
                Land here = config.at(level.getBiome(ground));
                if (here == null || !level.getBlockState(at).isAir()) continue;
                BlockState top = level.getBlockState(ground);
                if (!top.getFluidState().isEmpty() || !top.isFaceSturdy(level, ground, Direction.UP)) continue;
                CoastPlants.Soil soil = LandBlocks.soil(top) ? CoastPlants.Soil.TURF : top.is(Blocks.GRAVEL) || top.is(ERBlocks.SHINGLE.get()) ? CoastPlants.Soil.SHINGLE
                        : DryGroundFeature.sandy(top) ? CoastPlants.Soil.SAND : CoastGroundFeature.natural(top) ? CoastPlants.Soil.ROCK : null;
                if (soil == null) continue;
                long h = Hashing.mix(seed, 0x9A55, x, z);
                changed |= grow(level, at, h, plants.pick(here, soil, x, z, coast.inland(x, z), at.getY() - level.getSeaLevel(), coast.high(x, z), Hashing.unit(h)));
            }
        }
        return changed;
    }

    private static boolean grow(WorldGenLevel level, BlockPos p, long h, CoastPlants.Plant plant) {
        BlockState s = switch (plant) {
            case NONE -> null;
            case BEACH_GRASS -> ERBlocks.BEACH_GRASS.get().defaultBlockState();
            case TALL_BEACH_GRASS -> ERBlocks.TALL_BEACH_GRASS.get().defaultBlockState();
            case THRIFT -> ERBlocks.SEA_THRIFT.get().defaultBlockState();
            case GRASS -> Blocks.GRASS.defaultBlockState();
            case HEATHER -> Blocks.PINK_PETALS.defaultBlockState().setValue(PinkPetalsBlock.AMOUNT, 1 + (int) (4 * Hashing.unit(h, 0x3D)))
                    .setValue(PinkPetalsBlock.FACING, Direction.from2DDataValue((int) (4 * Hashing.unit(h, 0x5B))));
            case POPPY -> Blocks.POPPY.defaultBlockState();
            case CORNFLOWER -> Blocks.CORNFLOWER.defaultBlockState();
            case DAISY -> Blocks.OXEYE_DAISY.defaultBlockState();
            case FERN -> Blocks.FERN.defaultBlockState();
            case LARGE_FERN -> Blocks.LARGE_FERN.defaultBlockState();
            case TALL_GRASS -> Blocks.TALL_GRASS.defaultBlockState();
            case DEAD_BUSH -> Blocks.DEAD_BUSH.defaultBlockState();
        };
        if (s == null || !s.canSurvive(level, p)) return false;
        if (s.getBlock() instanceof DoublePlantBlock) {
            if (!level.getBlockState(p.above()).isAir()) {
                return grow(level, p, h, plant == CoastPlants.Plant.LARGE_FERN ? CoastPlants.Plant.FERN : plant == CoastPlants.Plant.TALL_GRASS ? CoastPlants.Plant.GRASS
                        : CoastPlants.Plant.BEACH_GRASS);
            }
            DoublePlantBlock.placeAt(level, s, p, Block.UPDATE_CLIENTS);
            return true;
        }
        return level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }
}
