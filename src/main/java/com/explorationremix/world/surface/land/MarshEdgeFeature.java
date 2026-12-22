package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.SilverCattailsBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.surface.land.MarshPlants.Land;
import com.explorationremix.world.surface.land.MarshPlants.Plant;
import com.explorationremix.world.surface.land.MarshPlants.Site;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/** One pass over the chunk after trees. Each column checks its own biome, support and headroom. */
public final class MarshEdgeFeature extends Feature<NoneFeatureConfiguration> {
    static final ResourceKey<Biome> REED_MARSH = key("reed_marsh");
    private static final ResourceKey<Biome> CYPRESS_SWAMP = key("cypress_swamp");

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, name));
    }

    public MarshEdgeFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        MarshPlants beds = new MarshPlants(level.getSeed());
        int cx = ctx.origin().getX() & ~15, cz = ctx.origin().getZ() & ~15;
        boolean changed = false;
        for (int x = cx; x < cx + 16; x++) {
            for (int z = cz; z < cz + 16; z++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (y < level.getSeaLevel() - 1 || y >= level.getMaxBuildHeight() - 3) continue;
                BlockPos ground = new BlockPos(x, y, z);
                if (!level.isEmptyBlock(ground.above())) continue;
                BlockState top = level.getBlockState(ground);
                boolean water = top.is(Blocks.WATER) && top.getFluidState().isSource();
                if (!water && !soil(top)) continue;
                Holder<Biome> biome = level.getBiome(ground);
                Land land;
                if (biome.is(REED_MARSH)) land = Land.MARSH;
                else if (biome.is(CYPRESS_SWAMP)) land = Land.CYPRESS;
                else if (biome.is(Biomes.SWAMP) || biome.is(Biomes.MANGROVE_SWAMP)) land = Land.PARENT;
                else continue;
                Site site;
                if (water) {
                    BlockPos bottom = ground.below();
                    BlockState support = level.getBlockState(bottom);
                    site = soil(support) && support.isFaceSturdy(level, bottom, Direction.UP) ? Site.SHALLOWS : Site.DEEP;
                } else {
                    if (!top.isFaceSturdy(level, ground, Direction.UP)) continue;
                    site = shore(level, ground) ? Site.BANK : Site.TURF;
                }
                Plant plant = beds.pick(x, z, site, land, ctx.random().nextFloat());
                changed |= grow(level, ground, ctx.random(), site, plant);
            }
        }
        return changed;
    }

    private static boolean soil(BlockState state) {
        return LandBlocks.soil(state) || state.is(Blocks.MUD) || state.is(Blocks.CLAY) || state.is(Blocks.GRAVEL);
    }

    private static boolean shore(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos side = p.relative(d);
            // A reed already placed in the shallows still counts as water for the neighbouring bank.
            if (level.getFluidState(side).isSourceOfType(Fluids.WATER)
                    || !level.getBlockState(side).isFaceSturdy(level, side, Direction.UP)
                    && level.getFluidState(side.below()).isSourceOfType(Fluids.WATER)) return true;
        }
        return false;
    }

    private static boolean grow(WorldGenLevel level, BlockPos ground, RandomSource r, Site site, Plant plant) {
        if (plant == Plant.NONE) return false;
        Block block = switch (plant) {
            case CATTAILS -> ERBlocks.CATTAILS.get();
            case REEDS -> ERBlocks.REEDS.get();
            case DUCKWEED -> ERBlocks.DUCKWEED.get();
            case SEDGE -> ERBlocks.SEDGE.get();
            case LILY -> Blocks.LILY_PAD;
            case ORCHID -> Blocks.BLUE_ORCHID;
            case BLUET -> Blocks.AZURE_BLUET;
            case GRASS -> Blocks.GRASS;
            case FERN -> Blocks.FERN;
            default -> throw new IllegalArgumentException(plant.name());
        };
        BlockPos p = ground.above();
        if (block instanceof SilverCattailsBlock stalk) {
            boolean wet = site == Site.SHALLOWS;
            return WaterholeFeature.reed(level, wet ? ground : p, r, wet, stalk);
        }
        BlockState state = block.defaultBlockState();
        return state.canSurvive(level, p) && level.setBlock(p, state, Block.UPDATE_CLIENTS);
    }
}
