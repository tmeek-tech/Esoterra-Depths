package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.surface.land.MarshPlants.Land;
import com.explorationremix.world.surface.land.MarshPlants.Plant;
import com.explorationremix.world.surface.land.MarshPlants.Site;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.SwampPools;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.registries.ForgeRegistries;

/** One pass over the chunk after trees. Each column checks its own biome, support and headroom. */
public final class MarshEdgeFeature extends Feature<NoneFeatureConfiguration> {
    static final ResourceKey<Biome> REED_MARSH = key("reed_marsh");
    private static final ResourceKey<Biome> CYPRESS_SWAMP = key("cypress_swamp"), MISTFENS = key("mistfens");

    private static final ResourceLocation MOSS = new ResourceLocation("immersive_weathering", "moss");
    /** What stands this many blocks over the ground is a tree's crown. */
    private static final int SHADE = 3;
    /** A bed no deeper than this shows through the water. */
    private static final int CLEAR = 6;

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, name));
    }

    public MarshEdgeFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        MarshPlants beds = new MarshPlants(level.getSeed());
        Perlin skin = LandBlocks.noise(level.getSeed(), WetLandFeature.SKIN);
        UpperShapes shapes = CaveMouths.shapes(level);
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        boolean changed = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = cx; x < cx + 16; x++) {
            for (int z = cz; z < cz + 16; z++) {
                changed |= bed(level, p.set(x, level.getSeaLevel() - 1, z), skin);
                // Looked for under the trees' boughs, or their shapes would show as bare lines on the floor.
                BlockPos ground = LandBlocks.ground(level, x, z);
                int y = ground.getY();
                if (y < level.getSeaLevel() - 1 || y >= level.getMaxBuildHeight() - 3) continue;
                if (!level.isEmptyBlock(ground.above())) continue;
                BlockState top = level.getBlockState(ground);
                boolean water = top.is(Blocks.WATER) && top.getFluidState().isSource();
                if (!water && !soil(top)) continue;
                Land land = land(level.getBiome(ground));
                if (land == null) continue;
                Site site;
                if (water) {
                    BlockPos bottom = ground.below();
                    BlockState support = level.getBlockState(bottom);
                    site = soil(support) && support.isFaceSturdy(level, bottom, Direction.UP) ? Site.SHALLOWS : Site.DEEP;
                    // the middle of a pool that leads to the caves stays clear, so the deep water shows (0.45.9)
                    SwampPools.At pool = shapes == null ? null : shapes.poolAt(x, z);
                    if (pool != null && pool.out() < -1.4) continue;
                } else {
                    if (!top.isFaceSturdy(level, ground, Direction.UP)) continue;
                    site = shore(level, ground) ? Site.BANK : Site.TURF;
                }
                // under a crown the shade decides what grows, as under the cypresses (0.46.2)
                boolean shade = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) > y + SHADE;
                Plant plant = beds.pick(x, z, site, land, shade, ctx.random().nextFloat());
                if (land == Land.CYPRESS && beds.mud(x, z, site)) changed |= level.setBlock(ground, Blocks.MUD.defaultBlockState(), Block.UPDATE_CLIENTS);
                changed |= grow(level, ground, ctx.random(), site, plant);
            }
        }
        return changed;
    }

    /** Which of the swamps a column lies in, or null outside them. */
    private static Land land(Holder<Biome> biome) {
        if (biome.is(REED_MARSH)) return Land.MARSH;
        if (biome.is(CYPRESS_SWAMP)) return Land.CYPRESS;
        if (biome.is(MISTFENS)) return Land.FEN;
        return biome.is(Biomes.SWAMP) ? Land.SWAMP : null;
    }

    /**
     * Lays the swamps' own bed under a column's water (0.46.2), whatever floats on it or arches over it. The cypress swamps'
     * and the marshes' was the pack's dirt and Immersive Weathering's brown silt, and the shallows over it looked like bare
     * earth beside the next swamp's dark water. Moves {@code p} down from the water's top.
     */
    private static boolean bed(WorldGenLevel level, BlockPos.MutableBlockPos p, Perlin skin) {
        if (!level.getFluidState(p).isSourceOfType(Fluids.WATER) || land(level.getBiome(p)) == null) return false;
        for (int k = 0; k < CLEAR && !level.getFluidState(p).isEmpty(); k++) p.move(Direction.DOWN);
        BlockState was = level.getBlockState(p);
        if (!LandBlocks.soil(was) && !was.is(Blocks.GRAVEL) && !was.is(Blocks.CLAY)) return false;
        Block bed = WetLandFeature.swampBed(WetLandFeature.grain(skin, p.getX(), p.getZ()));
        return !was.is(bed) && level.setBlock(p, bed.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** The trees' own moss, Immersive Weathering's, lying on the ground: ragged where vanilla's carpet is square. */
    private static BlockState moss() {
        Block moss = ForgeRegistries.BLOCKS.getValue(MOSS);
        return moss instanceof MultifaceBlock ? moss.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(Direction.DOWN), true)
                : Blocks.MOSS_CARPET.defaultBlockState();
    }

    private static boolean soil(BlockState state) {
        return LandBlocks.soil(state) || state.is(Blocks.MUD) || state.is(Blocks.CLAY) || state.is(Blocks.GRAVEL);
    }

    private static boolean shore(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = p.relative(d);
            // A cattail already placed in the shallows still counts as water for the neighbouring bank.
            if (level.getFluidState(side).isSourceOfType(Fluids.WATER)
                    || !level.getBlockState(side).isFaceSturdy(level, side, Direction.UP)
                    && level.getFluidState(side.below()).isSourceOfType(Fluids.WATER)) return true;
        }
        return false;
    }

    private static boolean grow(WorldGenLevel level, BlockPos ground, RandomSource r, Site site, Plant plant) {
        if (plant == Plant.NONE) return false;
        if (plant == Plant.CATTAILS) {
            boolean wet = site == Site.SHALLOWS;
            return WaterholeFeature.cattails(level, wet ? ground : ground.above(), r, wet);
        }
        BlockPos p = ground.above();
        if (plant == Plant.LARGE_FERN || plant == Plant.TALL_SEDGE) {
            BlockState tall = (plant == Plant.LARGE_FERN ? Blocks.LARGE_FERN : ERBlocks.TALL_SEDGE.get()).defaultBlockState();
            if (!tall.canSurvive(level, p) || !level.isEmptyBlock(p.above())) return false;
            DoublePlantBlock.placeAt(level, tall, p, Block.UPDATE_CLIENTS);
            return true;
        }
        if (plant == Plant.MOSS) {
            BlockState moss = moss();
            return moss.canSurvive(level, p) && level.setBlock(p, moss, Block.UPDATE_CLIENTS);
        }
        Block block = switch (plant) {
            case DUCKWEED -> ERBlocks.DUCKWEED.get();
            case SEDGE -> ERBlocks.SEDGE.get();
            case LILY -> Blocks.LILY_PAD;
            case COTTONGRASS -> ERBlocks.COTTONGRASS.get();
            case ORCHID -> Blocks.BLUE_ORCHID;
            case GRASS -> Blocks.GRASS;
            case FERN -> Blocks.FERN;
            case MUSHROOM -> Blocks.BROWN_MUSHROOM;
            default -> throw new IllegalArgumentException(plant.name());
        };
        BlockState state = block.defaultBlockState();
        return state.canSurvive(level, p) && level.setBlock(p, state, Block.UPDATE_CLIENTS);
    }
}
