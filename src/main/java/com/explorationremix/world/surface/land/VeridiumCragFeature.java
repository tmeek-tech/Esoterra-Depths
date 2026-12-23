package com.explorationremix.world.surface.land;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.DeepMaterials;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.Rock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@code esoterra_depths:veridium_crags} (biome overhaul, Phase 5, 0.44.0): the crags of the Veridium Crags
 * ({@link CragShape}), a run a chunk over its own columns. Moss lies on their shelves, where the jungle's own plants
 * take root later, and vines hang from the shelves' edges down over the faces and the overhangs. A crag stands only
 * where its whole foot lies in the land, and away from structures.
 */
public final class VeridiumCragFeature extends Feature<VeridiumCragFeature.Config> {
    public record Config(HolderSet<Biome> biomes) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Config::biomes)
        ).apply(i, Config::new));
    }

    public VeridiumCragFeature() { super(Config.CODEC); }

    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    private static final CragShape NONE = null;
    /** The crags near the chunks being made: each is asked for by every chunk it reaches. */
    private static final Map<Long, java.util.Optional<CragShape>> CRAGS = new ConcurrentHashMap<>();

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        LandChunk land = LandChunk.of(ctx, ctx.config().biomes());
        if (land == null) return false;
        List<CragShape> near = near(land, ctx.config().biomes());
        if (near.isEmpty()) return false;
        WorldGenLevel level = land.level;
        RandomSource r = ctx.random();
        Perlin moss = LandBlocks.noise(land.seed, 37);
        BlockState rock = DeepMaterials.state(Rock.VERIDIUM);
        Shelter shelter = Shelter.round(level, land.x0, land.z0);
        List<BlockPos> edges = new ArrayList<>();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = land.x0 + i, z = land.z0 + j;
                BlockPos ground = LandBlocks.ground(level, x, z);
                int y0 = ground.getY(), high = near.stream().mapToInt(c -> c.top).max().orElse(y0);
                if (!DryGroundFeature.ground(level.getBlockState(ground)) || high + 4 >= level.getMaxBuildHeight() || high <= y0) continue;
                if (shelter.at(x, y0, z) < 0.6) continue;
                boolean[] solid = new boolean[high - y0 + 3];
                for (int y = y0; y <= high; y++) {
                    for (CragShape c : near) if (c.rock(x, y, z)) {
                        solid[y - y0] = true;
                        break;
                    }
                }
                for (int y = y0; y <= high; y++) {
                    if (!solid[y - y0]) continue;
                    BlockState old = level.getBlockState(p.set(x, y, z));
                    if (y > y0 && !DryGroundFeature.gives(old) && !TerrainSlabsCompat.washable(old)) continue;
                    // whole shelves of moss, and whole faces of bare rock between
                    boolean shelf = !solid[y - y0 + 1];
                    boolean green = shelf && moss.noise3(x / 13.0, y / 9.0, z / 13.0) + 0.25 * moss.noise3(x / 3.0 + 60, y / 3.0, z / 3.0) > -0.02;
                    level.setBlock(p, green ? Blocks.MOSS_BLOCK.defaultBlockState() : rock, Block.UPDATE_CLIENTS);
                    any = true;
                    if (shelf) {
                        LandBlocks.checkPlants(level, p.immutable());
                        if (y >= y0 + 3) edges.add(p.immutable());
                    }
                }
                if (!solid[0] && foot(near, x, y0 + 1, z) && r.nextInt(5) == 0) {
                    level.setBlock(ground, r.nextInt(3) == 0 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : rock, Block.UPDATE_CLIENTS);
                    LandBlocks.checkPlants(level, ground);
                }
            }
        }
        for (BlockPos e : edges) if (r.nextFloat() < 0.36F) vines(land, r, e);
        return any;
    }

    /** Broken rock lies within three blocks of a crag's foot. */
    private static boolean foot(List<CragShape> near, int x, int y, int z) {
        for (CragShape c : near) for (Direction d : SIDES) if (c.rock(x + 3 * d.getStepX(), y, z + 3 * d.getStepZ())) return true;
        return false;
    }

    /** Vines hung from a shelf's edge, down the face under it and on past an overhang. */
    private static void vines(LandChunk land, RandomSource r, BlockPos shelf) {
        Direction d = SIDES[r.nextInt(4)], back = d.getOpposite();
        BlockPos p = shelf.relative(d);
        if (p.getX() >> 4 != land.x0 >> 4 || p.getZ() >> 4 != land.z0 >> 4) return;
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(back), true);
        WorldGenLevel level = land.level;
        int length = 3 + r.nextInt(10);
        for (int k = 0; k < length; k++, p = p.below()) {
            if (!level.isEmptyBlock(p)) return;
            if (!VineBlock.isAcceptableNeighbour(level, p.relative(back), back) && (k == 0 || !level.getBlockState(p.above()).is(Blocks.VINE))) return;
            if (k == 0 && !level.isEmptyBlock(p.below())) return;
            level.setBlock(p, vine, Block.UPDATE_CLIENTS);
        }
    }

    /** The crags that may reach into the chunk, each only where its whole foot stands in the land. */
    private static List<CragShape> near(LandChunk land, HolderSet<Biome> biomes) {
        List<CragShape> out = new ArrayList<>();
        int s = CragShape.SPACING, far = CragShape.REACH;
        Perlin strike = LandBlocks.noise(land.seed, 38);
        for (int i = Math.floorDiv(land.x0 - far, s); i <= Math.floorDiv(land.x0 + 15 + far, s); i++) {
            for (int j = Math.floorDiv(land.z0 - far, s); j <= Math.floorDiv(land.z0 + 15 + far, s); j++) {
                int a = i, b = j;
                if (CRAGS.size() > 256) CRAGS.clear();
                java.util.Optional<CragShape> c = CRAGS.computeIfAbsent(Hashing.mix(land.seed, 0xC4A6, i, j), k -> {
                    CragShape made = CragShape.of(land.seed, a, b, strike, land::ground);
                    return java.util.Optional.ofNullable(made != null && stands(land, biomes, made) ? made : NONE);
                });
                c.filter(k -> Math.abs(k.x - land.x0 - 8) <= far + 8 && Math.abs(k.z - land.z0 - 8) <= far + 8).ifPresent(out::add);
            }
        }
        return out;
    }

    private static boolean stands(LandChunk land, HolderSet<Biome> biomes, CragShape c) {
        for (int k = 0; k < 9; k++) {
            double a = k * Math.PI / 4, d = k == 8 ? 0 : 19;
            if (!biomes.contains(land.biome((int) (c.x + d * Math.cos(a)), (int) (c.z + d * Math.sin(a))))) return false;
        }
        return true;
    }
}
