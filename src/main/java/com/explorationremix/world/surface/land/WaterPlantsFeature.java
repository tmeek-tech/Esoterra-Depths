package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.land.SeaFloor.Sea;
import com.explorationremix.world.surface.land.WaterGroundFeature.Stream;
import com.explorationremix.world.surface.land.WaterGroundFeature.Water;
import com.explorationremix.world.surface.land.WaterPlants.Plant;
import com.explorationremix.world.terrain.Hashing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.TallSeagrassBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.material.Fluids;

/**
 * {@code esoterra_depths:water_plants} (biome overhaul, Phase 6, 0.45.1): one run a chunk over its columns, planting what
 * {@link WaterPlants} says grows at each on the beds that {@link WaterGroundFeature} has shaped.
 */
public final class WaterPlantsFeature extends Feature<WaterGroundFeature.Config> {
    public WaterPlantsFeature() { super(WaterGroundFeature.Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<WaterGroundFeature.Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource()) || oracle.subBiomes() == null) return false;
        return plant(ctx.level(), ctx.config(), new PackLand.World(oracle, oracle.subBiomes()), ctx.random(), ctx.origin().getX() & ~15, ctx.origin().getZ() & ~15);
    }

    static boolean plant(WorldGenLevel level, WaterGroundFeature.Config config, PackLand land, RandomSource random, int x0, int z0) {
        CoastChunk<Stream> river = CoastChunk.of(land, x0, z0, WaterGroundFeature.STREAMS, config::stream);
        long seed = level.getSeed();
        int sea = level.getSeaLevel();
        WaterPlants plants = new WaterPlants(seed);
        SeaFloor floor = new SeaFloor(seed);
        boolean changed = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                BlockPos top = LandBlocks.ground(level, x, z);
                boolean wet = !level.getFluidState(top).isEmpty();
                long h = Hashing.mix(seed, 0x5EA9, x, z);
                double u = Hashing.unit(h);
                if (!wet) {
                    if (config.at(level.getBiome(top)) == Water.ATOLL) {
                        if (level.isEmptyBlock(top.above()) && DryGroundFeature.sandy(level.getBlockState(top)))
                            changed |= stand(level, top.above(), plants.islet(x, z, top.getY() - sea + 1, u), random, false);
                        continue;
                    }
                    if (river == null || top.getY() > sea + 1 || !level.isEmptyBlock(top.above())) continue;
                    BlockState s = level.getBlockState(top);
                    if (!s.isFaceSturdy(level, top, Direction.UP)) continue;
                    double out = -river.inland(x, z);
                    if (river.near(Stream.REEDS, x, z) >= 0.35) {
                        if (LandBlocks.soil(s) || s.is(Blocks.MUD)) changed |= stand(level, top.above(), plants.reeds(x, z, false, false, out, u), random, false);
                    } else {
                        Stream kind = WaterGroundFeature.nearest(river, x, z);
                        if (river.near(kind, x, z) > 0.3 && loose(s)) changed |= stand(level, top.above(), plants.bank(kind, x, z, false, false, out, u), random, false);
                    }
                    continue;
                }
                if (top.getY() != sea - 1 || !level.getFluidState(top).isSource()) continue;
                BlockPos.MutableBlockPos p = top.mutable();
                while (p.getY() > level.getMinBuildHeight() && level.getBlockState(p).is(Blocks.WATER)) p.move(Direction.DOWN);
                BlockState bed = level.getBlockState(p);
                int deep = top.getY() - p.getY();
                if (deep < 1 || !bed.isFaceSturdy(level, p, Direction.UP)) continue;
                BlockPos foot = p.above().immutable();
                Water water = config.at(level.getBiome(foot));
                if (water != null && water.sea != null) {
                    boolean coral = false;
                    for (Block c : WaterGroundFeature.CORAL) coral |= bed.is(c);
                    Plant plant = plants.sea(water.sea, x, z, deep, floor.reef(x, z, water.sea), coral, loose(bed), u);
                    changed |= grow(level, foot, deep, plant, bed, h);
                } else if (river != null) {
                    Stream kind = WaterGroundFeature.nearest(river, x, z);
                    double reeds = river.near(Stream.REEDS, x, z), near = river.near(kind, x, z);
                    if (reeds > 0.35 && reeds >= near - 0.02) {
                        Plant plant = plants.reeds(x, z, true, deep == 1, -river.inland(x, z), u);
                        changed |= stand(level, deep == 1 ? top : top.above(), plant, random, true);
                        if (plant == Plant.NONE && deep > 1) changed |= grow(level, foot, deep, plants.stream(x, z, deep, loose(bed), Hashing.unit(h, 5)), bed, h);
                    } else if (near > 0.2 && kind != Stream.ICY) {
                        Plant plant = plants.bank(kind, x, z, true, deep == 1, -river.inland(x, z), u);
                        // the badlands' water runs over bare sand
                        if (plant != Plant.NONE) changed |= stand(level, deep == 1 ? top : top.above(), plant, random, true);
                        else if (kind != Stream.RED) changed |= grow(level, foot, deep, plants.stream(x, z, deep, loose(bed), u), bed, h);
                    }
                }
            }
        }
        return changed;
    }

    private static boolean loose(BlockState s) {
        return DryGroundFeature.sandy(s) || LandBlocks.soil(s) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.MUD) || s.is(ERBlocks.SHINGLE.get());
    }

    /** Whatever stands or floats at the water's surface or on a bank; {@code p} the water's top block for what stands in it. */
    private static boolean stand(WorldGenLevel level, BlockPos p, Plant plant, RandomSource random, boolean wet) {
        Block b = switch (plant) {
            case CATTAILS -> {
                if (wet ? level.isEmptyBlock(p.above()) : level.isEmptyBlock(p)) WaterholeFeature.cattails(level, p, random, wet);
                yield null;
            }
            case SEDGE -> ERBlocks.SEDGE.get();
            case TALL_SEDGE -> ERBlocks.TALL_SEDGE.get();
            case REED_MAT -> ERBlocks.FLOATING_REED_MAT.get();
            case DUCKWEED -> ERBlocks.DUCKWEED.get();
            case LILY -> Blocks.LILY_PAD;
            case BEACH_GRASS -> ERBlocks.BEACH_GRASS.get();
            case TALL_BEACH_GRASS -> ERBlocks.TALL_BEACH_GRASS.get();
            default -> null;
        };
        if (b == null) return plant == Plant.CATTAILS;
        // what floats lies over the top of the water
        if (wet && !level.getFluidState(p).isEmpty()) p = p.above();
        BlockState s = b.defaultBlockState();
        if (!level.isEmptyBlock(p) || !s.canSurvive(level, p)) return false;
        if (b instanceof DoublePlantBlock) {
            if (!level.isEmptyBlock(p.above())) return false;
            DoublePlantBlock.placeAt(level, s, p, Block.UPDATE_CLIENTS);
            return true;
        }
        return level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    /** Whatever grows under water, from its foot on the bed up. */
    private static boolean grow(WorldGenLevel level, BlockPos foot, int deep, Plant plant, BlockState bed, long h) {
        switch (plant) {
            case KELP -> {
                BlockState stem = Blocks.KELP_PLANT.defaultBlockState();
                int high = WaterPlants.kelp(deep, Hashing.unit(h, 9));
                if (!Blocks.KELP.defaultBlockState().canSurvive(level, foot)) return false;
                for (int k = 0; k < high; k++) {
                    BlockPos p = foot.above(k);
                    if (!level.getBlockState(p).is(Blocks.WATER)) return k > 0;
                    level.setBlock(p, k < high - 1 ? stem : Blocks.KELP.defaultBlockState().setValue(KelpBlock.AGE, 20 + (int) (4 * Hashing.unit(h, 11))), Block.UPDATE_CLIENTS);
                }
                return true;
            }
            case SEAGRASS -> { return set(level, foot, Blocks.SEAGRASS.defaultBlockState()); }
            case TALL_SEAGRASS -> {
                BlockState low = Blocks.TALL_SEAGRASS.defaultBlockState();
                if (!low.canSurvive(level, foot) || !level.getBlockState(foot.above()).is(Blocks.WATER)) return false;
                level.setBlock(foot, low, Block.UPDATE_CLIENTS);
                level.setBlock(foot.above(), low.setValue(TallSeagrassBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
                return true;
            }
            case CORAL, FAN -> {
                int k = 0;
                for (int i = 0; i < WaterGroundFeature.CORAL.length; i++) if (bed.is(WaterGroundFeature.CORAL[i])) k = i;
                return set(level, foot, (plant == Plant.CORAL ? CORALS : FANS)[k].defaultBlockState());
            }
            case PICKLES -> { return set(level, foot, Blocks.SEA_PICKLE.defaultBlockState().setValue(SeaPickleBlock.PICKLES, 1 + (int) (4 * Hashing.unit(h, 13)))); }
            default -> { return false; }
        }
    }

    private static boolean set(WorldGenLevel level, BlockPos p, BlockState s) {
        return level.getFluidState(p).isSourceOfType(Fluids.WATER) && s.canSurvive(level, p) && level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    private static final Block[] CORALS = {Blocks.TUBE_CORAL, Blocks.BRAIN_CORAL, Blocks.BUBBLE_CORAL, Blocks.FIRE_CORAL, Blocks.HORN_CORAL};
    private static final Block[] FANS = {Blocks.TUBE_CORAL_FAN, Blocks.BRAIN_CORAL_FAN, Blocks.BUBBLE_CORAL_FAN, Blocks.FIRE_CORAL_FAN, Blocks.HORN_CORAL_FAN};
}
