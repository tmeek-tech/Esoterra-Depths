package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.SilverCattailsBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * {@code esoterra_depths:waterhole} (biome overhaul, Phase 4, 0.42.0): the Savanna Wetland's pools, each with what
 * grows at its water. Shallow pools on mud and clay, wide in the heart of a wet patch and small toward its edge, none
 * on the dry grass between the patches. Cattails stand in the shallows and on the banks, sedge and tall sedge round them,
 * rafts of dead reed and a few lily pads float on the water.
 *
 * <p>A pool lies flush with the ground on its low side, so no bank is built up to hold it; on a slope it takes the
 * level part of its footprint and its low edge follows the contour ({@link ContourPool}). It is only dug where every
 * column of its bed and its banks is whole ground some way down: never over a cave's roof or into another pool. (The
 * Oasis's own pool is part of its ground: {@link DryGroundFeature}.)
 */
public final class WaterholeFeature extends Feature<NoneFeatureConfiguration> {
    public WaterholeFeature() { super(NoneFeatureConfiguration.CODEC); }

    private static final int R = BasinShape.REACH, W = R * 2 + 1;
    /** Whole ground this far under the water before a pool is dug: its deepest bed and three blocks under it. */
    private static final int SOLID = 6;

    /**
     * Places tried in a chunk for one pool. On a hillside level ground is the rare thing: a wetland that tried each
     * place once held a pool in one chunk in six.
     */
    private static final int SPOTS = 3;

    private static final ResourceKey<Biome> WETLAND = ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "savanna_wetland"));
    /** How far round a place the border of the wetland is felt. */
    private static final int NEAR = 22;

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource r = ctx.random();
        BlockPos origin = ctx.origin();
        Biome land = level.getBiome(origin).value();
        int cx = origin.getX() & ~15, cz = origin.getZ() & ~15;
        for (int spot = 0; spot < SPOTS; spot++) {
            BlockPos at = origin;
            if (spot > 0) {
                int x = cx + r.nextInt(16), z = cz + r.nextInt(16);
                at = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), z);
                if (level.getBiome(at).value() != land) continue;
            }
            if (pool(level, r, at)) return true;
        }
        return false;
    }

    /** One pool at a place, of the size its wet patch gives it there, or a small one where the ground has no room for that. */
    private static boolean pool(WorldGenLevel level, RandomSource r, BlockPos origin) {
        int ox = origin.getX(), oz = origin.getZ();
        long seed = level.getSeed();
        // wet patches some 90 blocks across with dry grass between them: the widest pools in a patch's heart, and small
        // ones among them and out to its edge, so no two neighbours are a match
        double wet = LandBlocks.noise(seed, 28).noise2(ox / 44.0, oz / 44.0);
        // The Reed Marsh fills dry shelves even between wet patches. Its shoreline grows in a later pass.
        boolean marsh = level.getBiome(origin).is(MarshEdgeFeature.REED_MARSH);
        if (marsh) wet = Math.max(wet, 0.17);
        // toward the wetland's border the pools grow small and few, and one or two lie past it in the savanna (0.46.2)
        else wet -= 0.2 * outside(level, origin);
        if (wet < -0.06) return false;
        int radius = Math.max(3, Math.min(9, 3 + (int) Math.round((wet + 0.06) * 15) + r.nextInt(3) - 1));
        if (r.nextFloat() < 0.35F) radius = 3 + r.nextInt(2);
        // a village's houses are set down after this: no pool where one will stand, or at its door
        for (net.minecraft.world.level.levelgen.structure.BoundingBox box : DryGroundFeature.structures(level, ox & ~15, oz & ~15)) {
            if (box.maxY() < origin.getY() - 12) continue;
            if (ox >= box.minX() - 20 && ox <= box.maxX() + 20 && oz >= box.minZ() - 20 && oz <= box.maxZ() + 20) return false;
        }
        // where the ground is too uneven for a wide pool a small one may still fit
        return dig(level, r, origin, radius, marsh) || radius > 4 && dig(level, r, origin, 3, marsh);
    }

    /** The share of the land some way round a place that is no part of the wetland: 0 well inside it, 1 far out in the savanna. */
    private static double outside(WorldGenLevel level, BlockPos p) {
        int out = 0;
        for (int k = 0; k < 8; k++) {
            double a = Math.PI * k / 4;
            if (!level.getBiome(p.offset((int) Math.round(NEAR * Math.cos(a)), 0, (int) Math.round(NEAR * Math.sin(a)))).is(WETLAND)) out++;
        }
        return out / 8.0;
    }

    /** What gives way to a pool and its banks: air, whatever grows, and a slab Terrain Slabs laid on a step of the ground. */
    private static boolean gives(BlockState s) { return LandBlocks.open(s) || TerrainSlabsCompat.washable(s); }

    /** How far past a footprint's edge the ground is read: the shore's reach and the banks of a pool cut short by a slope. */
    private static final double READ = 5.8;

    /**
     * Digs one pool of a size if the ground can hold it; nothing is changed where it cannot. On a slope the pool takes
     * the level part of its footprint ({@link ContourPool}): a wetland on a hillside held only puddles while a pool
     * needed its whole footprint level.
     */
    private static boolean dig(WorldGenLevel level, RandomSource r, BlockPos origin, int radius, boolean marsh) {
        int ox = origin.getX(), oz = origin.getZ();
        long seed = level.getSeed();
        BasinShape shape = new BasinShape(radius, 0.6 + r.nextDouble() * 0.36, r.nextDouble() * Math.PI,
                r.nextDouble() * 6.28, LandBlocks.noise(seed, 16), ox, oz);
        int[][] top = new int[W][W];
        boolean[][] firm = new boolean[W][W], inside = new boolean[W][W];
        int footprint = 0;
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double d = shape.distance(i - R, j - R);
                top[i][j] = ContourPool.NONE;
                if (d > READ) continue;
                BlockPos p = LandBlocks.ground(level, ox + i - R, oz + j - R);
                BlockState at = level.getBlockState(p);
                // never into another pool, a river or the sea, nor onto their banks
                if (d <= 1.6 && !at.getFluidState().isEmpty()) return false;
                top[i][j] = p.getY();
                firm[i][j] = DryGroundFeature.ground(at) && gives(level.getBlockState(p.above()));
                if (d < 0) {
                    inside[i][j] = true;
                    footprint++;
                }
            }
        }
        // a wide pool is dug two blocks into a slope at its high side, a small one a single block
        ContourPool pool = ContourPool.fit(top, firm, inside, radius >= 5 ? 2 : 1, Math.max(10, footprint / 3));
        if (pool == null || pool.water < level.getSeaLevel() || pool.water + 12 >= level.getMaxBuildHeight()) return false;
        int water = pool.water;
        double[][] dist = pool.distance;
        boolean[][] bank = new boolean[W][W];
        for (int i = 1; i < W - 1; i++) {
            for (int j = 1; j < W - 1; j++) {
                if (dist[i][j] < 0) continue;
                bank[i][j] = dist[i - 1][j] < 0 || dist[i + 1][j] < 0 || dist[i][j - 1] < 0 || dist[i][j + 1] < 0;
            }
        }
        // whole ground under the bed and behind the banks: never over a cave's roof
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                if (dist[i][j] >= 0 && !bank[i][j]) continue;
                int x = ox + i - R, z = oz + j - R;
                for (int y = water - SOLID; y <= top[i][j]; y++)
                    if (!DryGroundFeature.ground(level.getBlockState(new BlockPos(x, y, z)))) return false;
            }
        }
        for (int i = 0; i < W; i++) {
            for (int j = 0; j < W; j++) {
                double d = dist[i][j];
                if (d > 3.5 || !firm[i][j]) continue;
                int x = ox + i - R, z = oz + j - R, ground = top[i][j];
                BlockPos old = new BlockPos(x, ground, z);
                BlockState was = level.getBlockState(old);
                // One field across both sides of the waterline. Dense stands give way to a
                // low bank with a clear view of the water, even round the smallest pools.
                double ripple = LandBlocks.noise(seed, 17).noise3(x / 6.0, 0, z / 6.0);
                if (d < 0) {
                    int depth = shape.depth(d, 2), bed = water - depth;
                    clear(level, old, water);
                    for (int y = water - 3; y <= water; y++) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (y > bed) put(level, p, Blocks.WATER);
                        else if (y == bed) put(level, p, bed(ripple, r));
                        else if (level.getBlockState(p).is(net.minecraft.tags.BlockTags.SAND)) put(level, p, Blocks.CLAY);
                    }
                    if (marsh) continue;
                    BlockPos surface = new BlockPos(x, water, z);
                    float f = r.nextFloat();
                    if (depth == 1 && ripple > 0.07 && f < 0.51F) cattails(level, surface, r, true);
                    else if (d < -1.3 && level.isEmptyBlock(surface.above())) {
                        if (ripple < 0.05 && f < 0.09) put(level, surface.above(), ERBlocks.FLOATING_REED_MAT.get());
                        else if (ripple > 0.12 && f < 0.1) put(level, surface.above(), Blocks.LILY_PAD);
                    }
                    continue;
                }
                if (!bank[i][j] && (d > 2.6 + ripple || ground > water + 6)) continue;
                if (ground < water) {
                    // under the lip of a pool on a slope the ground is left as it lies, and wet enough for sedge
                    if (!marsh && ground >= water - 2) grow(level, old, r, d + 1, ripple);
                    continue;
                }
                if (!bank[i][j] && !whole(level, old, water)) continue;
                // the bank lies flush with the water, the ground behind it a step up at a time
                int h = ContourPool.bankHeight(ground, water, d, bank[i][j], y -> besideFluid(level, x, y, z));
                clear(level, old, h);
                BlockPos at = new BlockPos(x, h, z);
                boolean turf = LandBlocks.soil(was);
                Block surface = d < 1.1 + ripple && ripple < -0.1 ? Blocks.MUD : turf ? Blocks.GRASS_BLOCK : was.getBlock();
                if (h < ground || bank[i][j]) {
                    put(level, at, surface);
                    BlockPos under = at.below();
                    if (turf && level.getBlockState(under).is(net.minecraft.tags.BlockTags.SAND)) put(level, under, Blocks.DIRT);
                }
                if (!marsh) grow(level, at, r, d, ripple);
            }
        }
        return true;
    }

    private static boolean besideFluid(WorldGenLevel level, int x, int y, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if ((dx != 0 || dz != 0) && !level.getFluidState(pos.set(x + dx, y, z + dz)).isEmpty()) return true;
            }
        }
        return false;
    }

    /** A pool's bed: mud, with clay and a little bare earth in it. */
    private static Block bed(double ripple, RandomSource r) {
        return ripple > 0.15 ? Blocks.CLAY : ripple < -0.2 && r.nextBoolean() ? Blocks.DIRT : Blocks.MUD;
    }

    /** What grows on the ground at a pool: thickest at the water, thinning a few blocks out. */
    private static void grow(WorldGenLevel level, BlockPos ground, RandomSource r, double d, double ripple) {
        BlockPos p = ground.above();
        if (!level.isEmptyBlock(p) || !level.getBlockState(ground).isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) return;
        float f = r.nextFloat();
        boolean near = d < 1.3;
        if (near && ripple > 0.07 && f < 0.43F) cattails(level, p, r, false);
        else if (ripple > -0.04 && f < (near ? 0.56F : 0.18F)) tall(level, p, ERBlocks.TALL_SEDGE.get());
        else if (ripple < -0.16 && f < 0.22F && level.getBlockState(ground).is(Blocks.GRASS_BLOCK)) {
            // A few flowers on the grassy lip, in small patches of one kind, white like the savanna's own. Never on mud.
            Block flower = LandBlocks.noise(level.getSeed(), 29).noise2(p.getX() / 12.0, p.getZ() / 12.0) > 0
                    ? Blocks.OXEYE_DAISY : Blocks.AZURE_BLUET;
            put(level, p, flower);
        } else if (f < (near ? 0.8F : 0.5F)) level.setBlock(p, ERBlocks.SEDGE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        else if (!near && f < 0.7F && Blocks.GRASS.defaultBlockState().canSurvive(level, p)) put(level, p, Blocks.GRASS);
    }

    /** Place a whole stand at once. All parts share the height and appearance selected at the foot. */
    static boolean cattails(WorldGenLevel level, BlockPos foot, RandomSource r, boolean wet) {
        SilverCattailsBlock plant = (SilverCattailsBlock) ERBlocks.CATTAILS.get();
        int height = r.nextInt(5) < 2 ? 3 : 2;
        for (int k = 1; k < height; k++) if (!level.isEmptyBlock(foot.above(k))) return false;
        if (!wet && !level.isEmptyBlock(foot)) return false;
        for (int k = 0; k < height; k++) level.setBlock(foot.above(k), plant.state(height, k, wet && k == 0), Block.UPDATE_CLIENTS);
        return true;
    }

    private static void tall(WorldGenLevel level, BlockPos p, Block plant) {
        if (level.isEmptyBlock(p.above())) DoublePlantBlock.placeAt(level, plant.defaultBlockState(), p, Block.UPDATE_CLIENTS);
    }

    /** Whole ground from the water up to a shore column's top, so cutting it into a step opens nothing. */
    private static boolean whole(WorldGenLevel level, BlockPos old, int water) {
        for (int y = water - 1; y <= old.getY(); y++) if (!DryGroundFeature.ground(level.getBlockState(old.atY(y)))) return false;
        return true;
    }

    private static void clear(WorldGenLevel level, BlockPos old, int height) {
        for (int y = old.getY() + 1; y > height; y--) {
            BlockPos p = old.atY(y);
            if (!level.isEmptyBlock(p)) put(level, p, Blocks.AIR);
        }
        LandBlocks.checkPlants(level, old.atY(height + 1));
    }

    private static void put(WorldGenLevel level, BlockPos p, Block b) {
        level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS);
    }
}
