package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.structure.BuiltLand;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.CliffCaves;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;

/**
 * {@code esoterra_depths:dry_ground} (biome overhaul, Phase 4, 0.42.0): the dry lands' ground, shaped before anything
 * grows on it. One run a chunk over the chunk's own 16 by 16 columns, each column by the land it lies in:
 * <ul>
 *     <li>{@link Land#DUNES}, the Dune Sea: sand raised into dunes ({@link DuneField}). Tectonic has no dunes of its
 *     own and lays its deserts nearly level;</li>
 *     <li>{@link Land#PAVEMENT}, the Rocky Desert: plates of pale stone with sand in their joints, stepping up into low
 *     benches, open sand between the plates;</li>
 *     <li>{@link Land#SALT}, the Salt Flats: the site's floor made level, white crust over it, smooth pans in its lows,
 *     shallow pools flush with the crust, some of them ringed with yellow and then orange crust;</li>
 *     <li>{@link Land#OASIS}: a shallow basin at the site's heart with a pool in it, cattails in its shallows and on its
 *     banks, and turf round it that thins out into the sand;</li>
 *     <li>{@link Land#MONOLITH}, the Lone Monoliths: the rock itself ({@link MonolithShape}) and red sand at its foot;</li>
 *     <li>{@link Land#WOODED} (0.45.4), the wooded badlands where they lie low: soil under their groves of oaks.</li>
 * </ul>
 * Every shape is worked out from the world's seed and a column's own place, never from what a neighbouring chunk has
 * built, so the dunes, the flats and the rock run on over chunk borders whichever chunk is made first. Ground is only
 * ever raised where it rests on ground, and it keeps away from structures (known before any chunk near them is made),
 * from water, and from the mouths of pits and the feet of cliffs, so no sand hangs over a hole or buries a village.
 */
public final class DryGroundFeature extends Feature<DryGroundFeature.Config> implements LaysGround<DryGroundFeature.Config> {
    public enum Land implements StringRepresentable {
        DUNES, PAVEMENT, SALT, OASIS, MONOLITH, WOODED;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Region(HolderSet<Biome> biomes, Land land) {
        static final Codec<Region> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Region::biomes),
                StringRepresentable.fromEnum(Land::values).fieldOf("land").forGetter(Region::land)
        ).apply(i, Region::new));
    }

    /**
     * @param regions which biomes are which land
     * @param pale    the Rocky Desert's pale stone
     */
    public record Config(List<Region> regions, BlockStateProvider pale) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Region.CODEC.listOf().fieldOf("regions").forGetter(Config::regions),
                BlockStateProvider.CODEC.fieldOf("pale").forGetter(Config::pale)
        ).apply(i, Config::new));

        @Nullable
        Land at(Holder<Biome> biome) {
            for (Region region : regions) if (region.biomes().contains(biome)) return region.land();
            return null;
        }
    }

    public DryGroundFeature() { super(Config.CODEC); }

    /** How far round the chunk the ground is read: far enough to see a pit or a pool a dune must stop short of. */
    private static final int M = Math.max(DuneField.NEAR, BlownSand.REACH), W = 16 + 2 * M;
    /** The lattice the lands' shares are read on: every 8 blocks, three points out from the chunk on every side. */
    private static final int STEP = 8, OUT = 3, LAT = 2 + 2 * OUT + 1;
    /** The Salt Flats are level this far in from their rim. */
    static final int FADE = 22;
    /** The pools' field: water over this, the crusts and pans round it under it. */
    static final double POOL = 0.28;
    /** An Oasis: level ground to this share of its radius from its middle, eased into the desert over FADE_SHARE more; its pool's share. */
    static final double BASIN_SHARE = 0.5, FADE_SHARE = 0.3, POOL_SHARE = 0.3;

    private static volatile DuneField dunes;
    private static volatile long dunesSeed;
    private static final Map<Long, MonolithShape> ROCKS = new ConcurrentHashMap<>();

    /** Over this, the Rocky Desert steps up into a bench. */
    private static final double BENCH = 0.16;

    private static double bench(long seed, int x, int z) {
        return LandBlocks.noise(seed, 24).noise2(x / 52.0, z / 52.0) + 0.28 * LandBlocks.noise(seed, 25).noise2(x / 11.0, z / 11.0);
    }

    /** How far inside a plate of the Rocky Desert's stone a column lies. */
    private static double inPlate(long seed, int x, int z) {
        return LandBlocks.noise(seed, 26).noise2(x / 34.0, z / 34.0) + 0.3 * LandBlocks.noise(seed, 25).noise2(x / 8.0 + 50, z / 8.0);
    }

    /** The sand between those plates and in their joints, on ground no bench stands on. */
    private static boolean openSand(long seed, int x, int z) {
        // a slice of the 3D field: the 2D field is zero along whole edges of its lattice, which drew joints ruler straight
        return inPlate(seed, x, z) < -0.08 || Math.abs(LandBlocks.noise(seed, 27).noise3(x / 12.0, 0, z / 12.0)) < 0.05;
    }

    /**
     * The stone of a plate: whole patches of each kind with edges a little ragged, not a speckle of single blocks. The pale
     * stone is the harder: it caps the benches more than it lies on the level ground. Grit gathers along some plates' rims,
     * where the open sand begins, and only on level ground: on a hillside it showed as grey spots in the pale rock.
     */
    private static BlockState plate(Config config, RandomSource random, BlockPos top, long seed, double bench, boolean lifted, BooleanSupplier gentle, double pick) {
        int x = top.getX(), z = top.getZ();
        double tone = LandBlocks.noise(seed, 24).noise2(x / 19.0 + 200, z / 19.0) + 0.12 * (pick - 0.5) + 0.5 * Math.max(-0.3, Math.min(0.5, bench - BENCH));
        if (!lifted && inPlate(seed, x, z) < 0.0 && LandBlocks.noise(seed, 27).noise2(x / 9.0 + 310, z / 9.0) > 0.12 && gentle.getAsBoolean()) return Blocks.GRAVEL.defaultBlockState();
        if (tone > (lifted ? 0.16 : 0.29)) return config.pale().getState(random, top);
        return (tone < -0.3 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
    }

    /** The Salt Flats' lows: pools over {@link #POOL}, crusts and pans round them. */
    private static double brine(long seed, int x, int z) {
        return 0.8 * LandBlocks.noise(seed, 24).noise2(x / 30.0 + 400, z / 30.0) + 0.3 * LandBlocks.noise(seed, 25).noise2(x / 8.0 + 400, z / 8.0)
                + 0.3 * LandBlocks.noise(seed, 26).noise2(x / 77.0 + 300, z / 77.0);
    }

    /** Whether an oak grove of the wooded badlands stands on a column (over 0), and how far inside it that lies. */
    private static double grove(long seed, int x, int z) {
        return LandBlocks.noise(seed, 8).fbm2(x / 56.0, z / 56.0, 2) + 0.09 * LandBlocks.noise(seed, 25).noise3(x / 7.0 + 60, 0, z / 7.0);
    }

    private static Block soil(double grove, double pick) { return grove + 0.05 * (pick - 0.5) > 0.05 ? Blocks.GRASS_BLOCK : Blocks.COARSE_DIRT; }

    private static double pick(long seed, int x, int z) { return Hashing.unit(Hashing.mix(seed, 0xD27, x, z)); }

    /** The Rocky Desert's plates, the Salt Flats' crust with the smooth pans in its lows, and the soil under the wooded badlands' groves. */
    @Override
    public BlockState laid(Config config, Holder<Biome> biome, BlockState top, Column at) {
        Land land = config.at(biome);
        if (land == null || !sandy(top)) return top;
        int x = at.x(), z = at.z();
        long seed = at.seed();
        return switch (land) {
            case PAVEMENT -> {
                double bench = bench(seed, x, z);
                yield bench <= BENCH && openSand(seed, x, z) ? top
                        : plate(config, RandomSource.create(seed), new BlockPos(x, at.y(), z), seed, bench, bench > BENCH, () -> Math.max(at.rise(2), at.fall(2)) <= 1, pick(seed, x, z));
            }
            case SALT -> (brine(seed, x, z) > POOL - 0.2 ? ERBlocks.SALT_PAN : ERBlocks.SALT_CRUST).get().defaultBlockState();
            case WOODED -> {
                double grove = top.is(BlockTags.SAND) ? grove(seed, x, z) : -1;
                yield grove < 0 ? top : soil(grove, pick(seed, x, z)).defaultBlockState();
            }
            default -> top;
        };
    }

    static DuneField dunes(long seed) {
        DuneField d = dunes;
        if (d == null || dunesSeed != seed) {
            d = new DuneField(seed);
            dunesSeed = seed;
            dunes = d;
        }
        return d;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource()) || oracle.subBiomes() == null) return false;
        FineSand.begin(new ChunkPos(ctx.origin()));
        return new Work(ctx, oracle).run();
    }

    /** One chunk's run. */
    private static final class Work {
        final WorldGenLevel level;
        final Config config;
        final RandomSource random;
        final SurfaceOracle oracle;
        final SubBiomes subs;
        final int x0, z0;
        final long seed;
        final int[][] h = new int[W][W];
        /** The same, but next door without that chunk's own dunes: what a dune goes by, or it would depend on which chunk came first (0.50.7). */
        final int[][] lay = new int[W][W];
        final boolean[][] wet = new boolean[W][W];
        final Land[][] lat = new Land[LAT][LAT];
        final Perlin wide, narrow, wide2, narrow2;
        Shelter shelter;
        boolean rough;
        Flat salt, basin;

        Work(FeaturePlaceContext<Config> ctx, SurfaceOracle oracle) {
            level = ctx.level();
            config = ctx.config();
            random = ctx.random();
            this.oracle = oracle;
            subs = oracle.subBiomes();
            x0 = ctx.origin().getX() & ~15;
            z0 = ctx.origin().getZ() & ~15;
            seed = level.getSeed();
            wide = LandBlocks.noise(seed, 24);
            narrow = LandBlocks.noise(seed, 25);
            wide2 = LandBlocks.noise(seed, 26);
            narrow2 = LandBlocks.noise(seed, 27);
        }

        boolean run() {
            // most chunks of the dry lands hold none of these grounds: look at the lands first, and stop there
            boolean any = false;
            for (int a = 0; a < LAT; a++) {
                for (int b = 0; b < LAT; b++) {
                    lat[a][b] = config.at(oracle.biome(x0 + (a - OUT) * STEP, z0 + (b - OUT) * STEP));
                    any |= lat[a][b] != null && lat[a][b] != Land.MONOLITH;
                }
            }
            List<MonolithShape> rocks = rocks();
            if (!any && rocks.isEmpty()) return false;
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int a = 0; a < W; a++) {
                for (int b = 0; b < W; b++) {
                    BlockPos p = LandBlocks.ground(level, x0 + a - M, z0 + b - M);
                    boolean ours = a >= M && a < M + 16 && b >= M && b < M + 16;
                    h[a][b] = p.getY();
                    lay[a][b] = ours ? h[a][b] : Math.min(h[a][b], LandBlocks.before(level, p.getX(), p.getZ(), h[a][b]));
                    wet[a][b] = !level.getFluidState(p).isEmpty();
                    rough |= wet[a][b];
                    low = Math.min(low, lay[a][b]);
                    high = Math.max(high, lay[a][b]);
                }
            }
            rough |= high - low >= 5;
            shelter = Shelter.round(level, x0, z0);
            boolean changed = false;
            for (int i = 0; i < 16; i++) {
                for (int j = 0; j < 16; j++) {
                    int x = x0 + i, z = z0 + j, y = h[i + M][j + M];
                    if (y + DuneField.MAX + 48 >= level.getMaxBuildHeight() || y <= level.getMinBuildHeight() + 8) continue;
                    BlockPos top = new BlockPos(x, y, z);
                    boolean rock = false;
                    for (MonolithShape m : rocks) rock |= monolith(m, top, i, j);
                    changed |= rock;
                    if (rock || wet[i + M][j + M]) continue;
                    Land land = config.at(level.getBiome(top.above()));
                    if (land == null) continue;
                    BlockState state = level.getBlockState(top);
                    double pick = pick(seed, x, z);
                    switch (land) {
                        case DUNES -> changed |= dune(top, state, i, j);
                        case PAVEMENT -> changed |= pavement(top, state, i, j, pick);
                        case SALT -> changed |= salt(top, i, j, pick);
                        case OASIS -> changed |= oasis(top, state, i, j, pick);
                        case WOODED -> changed |= wooded(top, state, pick);
                        case MONOLITH -> { }
                    }
                }
            }
            return changed;
        }

        // ------------------------------------------------------------------------------------------ shared

        /** How much of the ground within 22 blocks of a column is a land, by the lattice: a half on a straight border. */
        double share(Land land, int i, int j) {
            double sum = 0, hit = 0;
            for (int a = 0; a < LAT; a++) {
                for (int b = 0; b < LAT; b++) {
                    double dx = (a - OUT) * STEP - i, dz = (b - OUT) * STEP - j, d2 = dx * dx + dz * dz;
                    if (d2 > 22 * 22) continue;
                    double weight = 1 - Math.sqrt(d2) / 24.0;
                    sum += weight;
                    if (lat[a][b] == land) hit += weight;
                }
            }
            return sum == 0 ? 0 : hit / sum;
        }

        @Nullable
        private boolean[][] bare;

        /** Where the ground round the chunk is none that a dune lies on: the same before a chunk next door has its dunes and after. */
        boolean[][] bare() {
            if (bare == null) {
                bare = new boolean[W][W];
                for (int a = 0; a < W; a++) for (int b = 0; b < W; b++) bare[a][b] = !sandy(level.getBlockState(new BlockPos(x0 + a - M, h[a][b], z0 + b - M)));
            }
            return bare;
        }

        /** How far a column may be raised so near a pit, a cliff's foot or water, so nothing spills into them. */
        double room(int i, int j) {
            if (!rough) return Double.MAX_VALUE;
            int a0 = i + M, b0 = j + M, y = h[a0][b0];
            double room = Double.MAX_VALUE;
            for (int da = -7; da <= 7; da++) {
                for (int db = -7; db <= 7; db++) {
                    if (!wet[a0 + da][b0 + db] && lay[a0 + da][b0 + db] > y - 5) continue;
                    room = Math.min(room, 0.8 * Math.max(0, Math.hypot(da, db) - 1.5));
                }
            }
            return room;
        }

        double shelter(int x, int y, int z) { return shelter.at(x, y, z); }

        @Nullable
        SubBiomes.Site site(Land land, int x, int z) {
            for (Region region : config.regions()) {
                if (region.land() != land) continue;
                for (Holder<Biome> b : region.biomes()) {
                    SubBiomes.Site s = subs.siteOf(b, x, z);
                    if (s != null) return s;
                }
            }
            return null;
        }

        int raise(BlockPos top, int n, BlockState with) { return DryGroundFeature.raise(level, top, n, with); }

        void clearPlants(BlockPos support) { DryGroundFeature.clearPlants(level, support); }

        // ------------------------------------------------------------------------------------------ the Dune Sea

        boolean dune(BlockPos top, BlockState state, int i, int j) {
            if (!sandy(state)) return false;
            double m = DuneField.smooth((share(Land.DUNES, i, j) - 0.42) / 0.43);
            if (m <= 0) return false;
            double height = dunes(seed).height(top.getX(), top.getZ()) * m * shelter(top.getX(), top.getY(), top.getZ());
            if (height > 0 && rough) height = DuneField.beside(height, lay, wet, bare(), i + M, j + M);
            if (height <= 0) return false;
            int n = (int) Math.round(height), over = 0;
            if (FineSand.known()) {
                // 0.50.8: a dune's slope climbs by eighths of a block, and so do the ledges of the ground under it
                int eighths = (int) Math.floor(8 * (height + BlownSand.lean(lay, i + M, j + M)));
                n = eighths >> 3;
                over = eighths & 7;
            }
            int done = raise(top, n, Blocks.SAND.defaultBlockState());
            if (over > 0 && done == n) FineSand.of(new ChunkPos(top)).lay(top.above(n), over, false);
            return done > 0;
        }

        // ------------------------------------------------------------------------------------------ the Rocky Desert

        boolean pavement(BlockPos top, BlockState state, int i, int j, double pick) {
            if (!sandy(state)) return false;
            int x = top.getX(), z = top.getZ();
            double bench = bench(seed, x, z);
            int lift = bench > BENCH ? Math.min(4, 1 + (int) ((bench - BENCH) * 10)) : 0;
            if (lift > 0) {
                double m = DuneField.smooth((share(Land.PAVEMENT, i, j) - 0.42) / 0.43);
                lift = (int) Math.floor(Math.min(lift * m * shelter(x, top.getY(), z), room(i, j)));
            }
            if (lift <= 0 && openSand(seed, x, z)) return false;
            if (lift > 0) top = top.above(raise(top, lift, Blocks.SANDSTONE.defaultBlockState()));
            BlockState surface = plate(config, random, top, seed, bench, lift > 0, () -> gentle(i, j), pick);
            level.setBlock(top, surface, Block.UPDATE_CLIENTS);
            // a plate is stone a block or two down, so a step in the ground shows rock and not loose sand
            for (int k = 1; k <= 2; k++) {
                BlockPos q = top.below(k);
                if (level.getBlockState(q).is(BlockTags.SAND)) level.setBlock(q, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            LandBlocks.checkPlants(level, top);
            return true;
        }

        /** Nearly level ground two blocks round a column. Looks at the own chunk alone, as the ground next door may be done already. */
        boolean gentle(int i, int j) {
            int y = h[i + M][j + M];
            return Math.abs(h[Math.max(0, i - 2) + M][j + M] - y) <= 1 && Math.abs(h[Math.min(15, i + 2) + M][j + M] - y) <= 1
                    && Math.abs(h[i + M][Math.max(0, j - 2) + M] - y) <= 1 && Math.abs(h[i + M][Math.min(15, j + 2) + M] - y) <= 1;
        }

        // ------------------------------------------------------------------------------------------ level ground

        /** A kind of site's level ground, for every column round the chunk. */
        final class Flat {
            /** The height its site's floor lies at where a column is level ground or will be made so, else Integer.MIN_VALUE. */
            final int[][] floor = new int[W][W];
            /** How level a column is made: 0 at the site's rim, where the ground keeps its own height, 1 where it lies at the floor. */
            final double[][] share = new double[W][W];

            Flat(Land land) {
                Map<Long, Integer> floors = new HashMap<>();
                for (int a = 0; a < W; a++) {
                    for (int b = 0; b < W; b++) {
                        int x = x0 + a - M, z = z0 + b - M;
                        floor[a][b] = Integer.MIN_VALUE;
                        SubBiomes.Site site = site(land, x, z);
                        if (site == null) continue;
                        // the Salt Flats lie level to their ragged rim, an Oasis only at its heart
                        double in = land == Land.SALT ? site.inside() / FADE
                                : ((BASIN_SHARE + FADE_SHARE) * site.radius() - Math.hypot(x - site.x(), z - site.z())) / (FADE_SHARE * site.radius());
                        if (in <= 0) continue;
                        share[a][b] = DuneField.smooth(in);
                        int f = floors.computeIfAbsent(((long) site.x() << 32) ^ (site.z() & 0xffffffffL), k -> floorOf(site, land));
                        BlockState s = level.getBlockState(new BlockPos(x, h[a][b], z));
                        // a pool a chunk next door has already filled lies level too
                        boolean pool = wet[a][b] && h[a][b] == f && s.getFluidState().is(FluidTags.WATER);
                        if (pool || !wet[a][b] && Math.abs(h[a][b] - f) < LevelGround.FAR && ground(s)) floor[a][b] = f;
                    }
                }
            }

            /**
             * Whether a column lies at the floor once its chunk is done. A chunk next door may be done already and its
             * ground moved, so for its columns the pack's own ground tells: the same answer whichever chunk came first.
             */
            boolean level(int a, int b, int f) {
                if (floor[a][b] != f || share[a][b] < 1) return false;
                boolean ours = a >= M && a < M + 16 && b >= M && b < M + 16;
                return Math.abs((ours ? h[a][b] : oracle.at(x0 + a - M, z0 + b - M).y()) - f) <= LevelGround.NEAR;
            }

            /** Level ground on all four sides: water here spills nowhere. */
            boolean held(int a, int b, int f) {
                return level(a, b, f) && level(a - 1, b, f) && level(a + 1, b, f) && level(a, b - 1, f) && level(a, b + 1, f);
            }
        }

        /**
         * A site's floor: the middle height of the pack's own ground at its heart; an Oasis lies a block lower, in a
         * hollow. Never under the sea's own level: a flat on the coast stands a block clear of the water beside it.
         */
        int floorOf(SubBiomes.Site site, Land land) {
            int[] ys = new int[5];
            int[][] at = {{0, 0}, {14, 0}, {-14, 0}, {0, 14}, {0, -14}};
            for (int k = 0; k < 5; k++) ys[k] = oracle.at(site.x() + at[k][0], site.z() + at[k][1]).y();
            java.util.Arrays.sort(ys);
            return Math.max(level.getSeaLevel(), land == Land.OASIS ? ys[2] - 1 : ys[2]);
        }

        /** Brings a column's ground to its share of the way to the floor, and returns its new top. */
        BlockPos ease(BlockPos top, int floor, double share) {
            int y = top.getY(), t = LevelGround.settled(y, floor, share);
            if (t < y) {
                // what grew on the old ground goes with it
                for (int k = 1; k <= 4; k++) {
                    BlockPos p = top.above(k);
                    if (!plant(level.getBlockState(p))) break;
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                for (int yy = y; yy > t; yy--) level.setBlock(top.atY(yy), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                // the desert's sand lies a few blocks deep: where the cut goes through it, sand again and not a bare
                // patch of the rock underneath
                BlockPos at = top.atY(t);
                BlockState under = level.getBlockState(at);
                if (!sandy(under) && ground(under)) level.setBlock(at, Blocks.SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
            } else if (t > y) raise(top, t - y, Blocks.SAND.defaultBlockState());
            return top.atY(t);
        }

        /**
         * Water flush with level ground: up to {@code depth} blocks of it from a column's top down, on a bed. Only as
         * deep as the ground under it is whole and no side opens on a cave. Returns how deep it lies, 0 for none.
         */
        int fill(BlockPos at, int depth, BlockState bed) {
            int done = 0;
            for (; done < depth; done++) {
                BlockPos p = at.below(done);
                if (!ground(level.getBlockState(p.below()))) break;
                if (done > 0 && !closed(p)) break;
            }
            if (done == 0) return 0;
            for (int k = 0; k < done; k++) level.setBlock(at.below(k), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(at.below(done), bed, Block.UPDATE_CLIENTS);
            // what grew on the ground here has nothing under it now
            LandBlocks.checkPlants(level, at);
            clearPlants(at);
            return done;
        }

        /** Ground or water on all four sides of a block. */
        boolean closed(BlockPos p) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState s = level.getBlockState(p.relative(d));
                if (!ground(s) && !s.getFluidState().is(FluidTags.WATER)) return false;
            }
            return true;
        }

        // ------------------------------------------------------------------------------------------ the Salt Flats

        boolean salt(BlockPos top, int i, int j, double pick) {
            if (salt == null) salt = new Flat(Land.SALT);
            int a = i + M, b = j + M, floor = salt.floor[a][b];
            if (floor == Integer.MIN_VALUE) return false;
            int x = top.getX(), z = top.getZ(), y = top.getY();
            double safe = shelter(x, y, z);
            // the crust goes on through a town that stands on the flat (0.50.7), on the ground as it is there: without the levelling and the brine
            boolean town = safe < 1 && shelter.town(x, z);
            if (safe < 1 && !town) return false;
            BlockPos at = ease(top, floor, salt.share[a][b] * safe);
            int t = at.getY();
            // the crust thins out where the ground climbs away from the flat, as it does toward the rim
            double w = salt.share[a][b] * (1 - LevelGround.climb(y - floor));
            double pool = brine(seed, x, z);
            boolean flat = !town && salt.held(a, b, floor);
            // brine, flush with the crust, on a bed of smooth salt
            if (pool > POOL && flat && fill(at, pool > POOL + 0.2 ? 2 : 1, ERBlocks.SALT_PAN.get().defaultBlockState()) > 0) return true;
            // toward the rim the crust breaks up into the sand, in patches
            if (pick > w * 1.25 + 0.3 * narrow2.noise2(x / 6.0 + 30, z / 6.0)) {
                if (t != y) level.setBlock(at, Blocks.SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
                return t != y;
            }
            Block surface = ERBlocks.SALT_CRUST.get();
            // the rings' edges wander a little, block by block, but as one line
            double edge = 0.022 * narrow.noise2(x / 3.3 + 77, z / 3.3);
            boolean ringed = wide2.noise2(x / 120.0 + 700, z / 120.0) > 0.04;
            if (flat && pool > POOL - 0.045 + edge) surface = ringed ? ERBlocks.YELLOW_SALT_CRUST.get() : ERBlocks.SALT_PAN.get();
            else if (flat && pool > POOL - 0.085 + edge) surface = ringed ? ERBlocks.ORANGE_SALT_CRUST.get() : ERBlocks.SALT_PAN.get();
            else if (pool > POOL - 0.2 || narrow2.noise2(x / 21.0 + 900, z / 21.0) > 0.33) surface = ERBlocks.SALT_PAN.get();
            level.setBlock(at, surface.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (w > 0.5 && level.getBlockState(at.below()).is(BlockTags.SAND))
                level.setBlock(at.below(), ERBlocks.SALT_PAN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            // pressure ridges: the crust heaved up a block along the seams of plates some thirty blocks across, well
            // away from the pools, so the flat is no bare sheet
            if (flat && surface == ERBlocks.SALT_CRUST.get() && pool < POOL - 0.26 && level.isEmptyBlock(at.above())) {
                // slices of the 3D fields, whose zero lines wander: the 2D fields' run straight along their lattices
                double seam = Math.min(Math.abs(wide.noise3(x / 31.0 + 150, 0, z / 31.0)), Math.abs(wide2.noise3(x / 27.0 - 150, 0, z / 27.0)));
                if (seam < 0.026 + 0.012 * narrow.noise2(x / 9.0 + 150, z / 9.0))
                    level.setBlock(at.above(), ERBlocks.SALT_CRUST.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            LandBlocks.checkPlants(level, at);
            return true;
        }

        // ------------------------------------------------------------------------------------------ the Oasis

        boolean oasis(BlockPos top, BlockState state, int i, int j, double pick) {
            int x = top.getX(), z = top.getZ();
            SubBiomes.Site site = site(Land.OASIS, x, z);
            if (site == null) return false;
            if (basin == null) basin = new Flat(Land.OASIS);
            int a = i + M, b = j + M, floor = basin.floor[a][b];
            double d = Math.hypot(x - site.x(), z - site.z());
            // under a town (0.50.7) an oasis is only green ground
            double safe = shelter.town(x, z) ? shelter(x, top.getY(), z) : 1;
            BlockPos at = top;
            boolean changed = false;
            if (floor != Integer.MIN_VALUE) {
                at = ease(top, floor, basin.share[a][b] * safe);
                if (at.getY() != top.getY()) {
                    changed = true;
                    state = level.getBlockState(at);
                }
            }
            // the pool at the basin's heart, its shore wandering in and out
            double pool = 1 - d / (POOL_SHARE * site.radius()) + 0.50 * wide.noise3(x / 16.0 + 900, 0, z / 16.0)
                    + 0.1 * narrow.noise2(x / 5.0 + 900, z / 5.0);
            double clump = narrow2.noise3(x / 7.0 + 500, 0, z / 7.0);
            // Broad sandy breaks continue into the shallows. Keep those approaches clear of cattails.
            double cove = wide2.noise3(x / 15.0 + 400, 0, z / 15.0) + 0.24 * clump;
            if (safe == 1 && pool > 0 && floor != Integer.MIN_VALUE && basin.held(a, b, floor)) {
                BlockState bed = (clump > 0.2 ? Blocks.CLAY : Blocks.SAND).defaultBlockState();
                int deep = fill(at, pool > 0.5 ? 3 : pool > 0.2 ? 2 : 1, bed);
                if (deep > 0) {
                    float f = random.nextFloat();
                    // cattails stand in the shallows in clumps, lily pads lie on the deeper water
                    if (deep == 1 && cove > -0.1 && clump > -0.06 && f < 0.42F) WaterholeFeature.cattails(level, at, random, true);
                    else if (deep > 1 && clump < -0.1 && f < 0.08F && level.isEmptyBlock(at.above()))
                        level.setBlock(at.above(), Blocks.LILY_PAD.defaultBlockState(), Block.UPDATE_CLIENTS);
                    return true;
                }
            }
            if (!sandy(state)) return changed;
            // turf to about three quarters of the way out, ragged, then tufts of it in the sand
            if (pool > -0.32 && cove < -0.14 - 0.65 * Math.abs(pool)) return changed;
            double lush = 1 - d / (0.74 * site.radius()) + 0.48 * cove + 0.20 * narrow.noise2(x / 6.0, z / 6.0);
            if (lush < 0.04 || lush < 0.24 && pick > (lush - 0.04) / 0.2) return changed;
            level.setBlock(at, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int k = 1; k <= 2; k++) {
                BlockPos q = at.below(k);
                if (level.getBlockState(q).is(BlockTags.SAND)) level.setBlock(q, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            // cattails on the bank too, a step or two from the water
            if (safe == 1 && pool > -0.16 && cove > -0.1 && clump > -0.06 && random.nextFloat() < 0.3F && level.isEmptyBlock(at.above()))
                WaterholeFeature.cattails(level, at.above(), random, false);
            return true;
        }

        // ------------------------------------------------------------------------------------------ the wooded badlands

        /**
         * Soil on the red sand where the oaks' groves stand (their placement's own field, {@link GroveFilter}), grass with
         * coarse dirt along its edge. The surface rules lay soil in these lands over y 97 only, and in the pack four tenths
         * of them lie lower: red sand, on which no oak grew.
         */
        boolean wooded(BlockPos top, BlockState state, double pick) {
            if (!state.is(BlockTags.SAND)) return false;
            int x = top.getX(), z = top.getZ();
            double grove = grove(seed, x, z);
            // the ground in the hollow before a cave is that of the land it opens on: turf or red sand all over (0.48.9; strips of
            // turf lay across the red sand before a mouth). None in the other ways in
            UpperShapes sh = CaveMouths.shapes(level);
            CliffCaves.At by = null;
            if (sh != null) for (CliffCaves.At at = sh.cliffAt(x, z); at != null; at = at.next()) if (at.out() < 1.5 && (by == null || at.out() < by.out())) by = at;
            if (by != null) grove = config.at(oracle.biome(by.beforeX(), by.beforeZ())) == Land.WOODED ? grove(seed, by.beforeX(), by.beforeZ()) : -1;
            else if (sh != null && sh.sunken(x, z, top.getY())) return false;
            if (grove < 0) return false;
            level.setBlock(top, soil(grove, pick).defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int k = 1; k <= 2; k++) {
                BlockPos q = top.below(k);
                if (level.getBlockState(q).is(BlockTags.SAND)) level.setBlock(q, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            LandBlocks.checkPlants(level, top);
            return true;
        }

        // ------------------------------------------------------------------------------------------ the Lone Monoliths

        /** The rocks whose sites lie near enough to stand in this chunk. */
        List<MonolithShape> rocks() {
            List<MonolithShape> out = new ArrayList<>();
            for (Region region : config.regions()) {
                if (region.land() != Land.MONOLITH) continue;
                for (Holder<Biome> b : region.biomes()) {
                    for (SubBiomes.Site site : subs.sitesWithin(b, x0 + 8, z0 + 8, 200)) {
                        long key = Hashing.mix(seed, 0x5A17E, site.x(), site.z());
                        if (ROCKS.size() > 48) ROCKS.clear();
                        MonolithShape shape = ROCKS.computeIfAbsent(key, k -> new MonolithShape(seed, site.x(), site.z(), site.radius(),
                                (gx, gz) -> oracle.at(gx, gz).y(), (lx, lz) -> region.biomes().contains(oracle.biome(lx, lz))));
                        // nor does a rock stand where a town would cut it in two (0.50.7): asked at the rock, so every chunk of it hears the same
                        if (shape.standing && Math.hypot(shape.midX - x0 - 8, shape.midZ - z0 - 8) <= shape.reach() + 24 && !crowded(shape)) out.add(shape);
                    }
                }
            }
            return out;
        }

        /** Whether a town stands so near a rock that part of the rock would have to give way to it. */
        boolean crowded(MonolithShape m) {
            int x = m.midX, z = m.midZ, r = (int) Math.ceil(m.reach()) + Shelter.FAR;
            BuiltLand.Town t = BuiltLand.near(level, x - r, z - r, x + r, z + r);
            return t != null && t.outside(x, z) < r;
        }

        /** Builds a column of a rock, or lays its skirt of red sand; true when the column is the rock's. */
        boolean monolith(MonolithShape m, BlockPos top, int i, int j) {
            int x = top.getX(), y = top.getY(), z = top.getZ();
            int cap = m.top(x, z);
            BlockState ground = level.getBlockState(top);
            if (cap == Integer.MIN_VALUE || cap <= y) {
                // sand blown against its foot, and round its smaller domes
                double out = m.outside(x, z);
                if (out >= 0 && out < 5 + 5 * wide.noise2(x / 13.0 + 800, z / 13.0) && !wet[i + M][j + M] && skirt(ground)
                        && Math.abs(h[i + M][j + M] - m.base) <= 6) {
                    level.setBlock(top, Blocks.RED_SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
                    if (level.getBlockState(top.below()).isAir())
                        level.setBlock(top, Blocks.RED_SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                return false;
            }
            if (wet[i + M][j + M] || ground.isAir() || shelter(x, y, z) < 1 || cap + 2 >= level.getMaxBuildHeight()) return false;
            for (int yy = y; yy <= cap; yy++) {
                BlockPos p = top.atY(yy);
                if (yy > y && !gives(level.getBlockState(p))) break;
                level.setBlock(p, stone(m.rock(x, yy, z)), Block.UPDATE_CLIENTS);
            }
            return true;
        }
    }

    /** Lays up to n blocks on a column, stopping under anything that is no plant, and clears what grew on it. */
    static int raise(WorldGenLevel level, BlockPos top, int n, BlockState with) {
        int done = 0;
        for (int k = 1; k <= n; k++) {
            BlockPos p = top.above(k);
            if (!gives(level.getBlockState(p))) break;
            level.setBlock(p, with, Block.UPDATE_CLIENTS);
            done++;
        }
        if (done > 0) {
            clearPlants(level, top.above(done));
            LandBefore.raised(level, top);
        }
        return done;
    }

    /** What stood on the old ground and now hangs over the new: a cactus or cane's stem, a plant's other half. */
    private static void clearPlants(WorldGenLevel level, BlockPos support) {
        BlockPos p = support.above();
        for (int k = 0; k < 4; k++, p = p.above()) {
            BlockState s = level.getBlockState(p);
            if (s.isAir() || !plant(s) || s.canSurvive(level, p)) break;
            level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static BlockState stone(MonolithShape.Rock rock) {
        return (switch (rock) {
            case SMOOTH -> Blocks.SMOOTH_RED_SANDSTONE;
            case BANDED -> Blocks.RED_SANDSTONE;
            case RED -> Blocks.RED_TERRACOTTA;
            case ORANGE -> Blocks.ORANGE_TERRACOTTA;
            case OCHRE -> Blocks.YELLOW_TERRACOTTA;
        }).defaultBlockState();
    }

    /** The room of every piece of the surface structures that could stand within reach of a chunk ({@link Shelter#room}): their starts are known 8 chunks round it. */
    static List<BoundingBox> structures(WorldGenLevel level, int x0, int z0) {
        List<BoundingBox> out = new ArrayList<>();
        int cx = x0 >> 4, cz = z0 >> 4;
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                if (!level.hasChunk(cx + dx, cz + dz)) continue;
                ChunkAccess chunk = level.getChunk(cx + dx, cz + dz, ChunkStatus.STRUCTURE_STARTS, false);
                if (chunk == null) continue;
                for (Map.Entry<Structure, StructureStart> e : chunk.getAllStarts().entrySet()) {
                    StructureStart start = e.getValue();
                    StructureType<?> type = e.getKey().type();
                    if (!start.isValid() || type == StructureType.MINESHAFT || type == StructureType.STRONGHOLD || BuiltLand.told(type)) continue;
                    BoundingBox all = start.getBoundingBox();
                    if (all.maxX() < x0 - 30 || all.minX() > x0 + 45 || all.maxZ() < z0 - 30 || all.minZ() > z0 + 45) continue;
                    for (StructurePiece piece : start.getPieces()) out.add(Shelter.room(piece));
                }
            }
        }
        return out;
    }

    /** Loose desert ground: sand, sandstone, gravel and soil. */
    static boolean sandy(BlockState s) {
        return s.is(BlockTags.SAND) || s.is(Blocks.SANDSTONE) || s.is(Blocks.SMOOTH_SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.GRAVEL) || LandBlocks.soil(s);
    }

    /** Natural ground a flat or a pool may take: desert ground, rock, clay, terracotta and the salt itself. */
    static boolean ground(BlockState s) {
        return sandy(s) || LandBlocks.earth(s) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.CLAY) || s.is(Blocks.MUD) || s.is(Blocks.PACKED_MUD)
                || s.is(ERBlocks.SALT_CRUST.get()) || s.is(ERBlocks.SALT_PAN.get()) || s.is(ERBlocks.YELLOW_SALT_CRUST.get())
                || s.is(ERBlocks.ORANGE_SALT_CRUST.get());
    }

    private static boolean skirt(BlockState s) {
        return s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SAND) || LandBlocks.soil(s) || s.is(Blocks.GRAVEL) || s.is(Blocks.SANDSTONE);
    }

    static boolean plant(BlockState s) {
        return s.is(Blocks.CACTUS) || s.is(Blocks.SUGAR_CANE) || s.getBlock() instanceof BushBlock;
    }

    /** What gives way to raised ground: air and whatever grows. */
    static boolean gives(BlockState s) { return LandBlocks.open(s) || plant(s); }
}
