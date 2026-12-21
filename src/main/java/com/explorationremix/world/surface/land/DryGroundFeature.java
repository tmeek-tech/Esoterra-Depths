package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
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
 *     <li>{@link Land#OASIS}: turf round the hollow's mouth, thinning out into the sand;</li>
 *     <li>{@link Land#MONOLITH}, the Lone Monoliths: the rock itself ({@link MonolithShape}) and red sand at its foot.</li>
 * </ul>
 * Every shape is worked out from the world's seed and a column's own place, never from what a neighbouring chunk has
 * built, so the dunes, the flats and the rock run on over chunk borders whichever chunk is made first. Ground is only
 * ever raised where it rests on ground, and it keeps away from structures (known before any chunk near them is made),
 * from water, and from the mouths of pits and the feet of cliffs, so no sand hangs over a hole or buries a village.
 */
public final class DryGroundFeature extends Feature<DryGroundFeature.Config> {
    public enum Land implements StringRepresentable {
        DUNES, PAVEMENT, SALT, OASIS, MONOLITH;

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
    private static final int M = 8, W = 16 + 2 * M;
    /** The lattice the lands' shares are read on: every 8 blocks, three points out from the chunk on every side. */
    private static final int STEP = 8, OUT = 3, LAT = 2 + 2 * OUT + 1;
    /** The Salt Flats level ground within this many blocks of their floor, and reach full within this far of their rim. */
    static final int FLATTEN = 7, FADE = 22;
    /** The pools' field: water over this, the crusts and pans round it under it. */
    static final double POOL = 0.28;

    private static volatile DuneField dunes;
    private static volatile long dunesSeed;
    private static final Map<Long, MonolithShape> ROCKS = new ConcurrentHashMap<>();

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
        final boolean[][] wet = new boolean[W][W];
        final Land[][] lat = new Land[LAT][LAT];
        final Perlin wide, narrow, wide2, narrow2;
        List<BoundingBox> built;
        boolean rough;
        int[][] saltLevel;
        double[][] saltIn;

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
                    h[a][b] = p.getY();
                    wet[a][b] = !level.getFluidState(p).isEmpty();
                    rough |= wet[a][b];
                    low = Math.min(low, h[a][b]);
                    high = Math.max(high, h[a][b]);
                }
            }
            rough |= high - low >= 5;
            built = structures(level, x0, z0);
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
                    double pick = Hashing.unit(Hashing.mix(seed, 0xD27, x, z));
                    switch (land) {
                        case DUNES -> changed |= dune(top, state, i, j);
                        case PAVEMENT -> changed |= pavement(top, state, i, j, pick);
                        case SALT -> changed |= salt(top, i, j, pick);
                        case OASIS -> changed |= oasis(top, state, pick);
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

        /** How far a column may be raised so near a pit, a cliff's foot or water, so nothing spills into them. */
        double room(int i, int j) {
            if (!rough) return Double.MAX_VALUE;
            int a0 = i + M, b0 = j + M, y = h[a0][b0];
            double room = Double.MAX_VALUE;
            for (int da = -7; da <= 7; da++) {
                for (int db = -7; db <= 7; db++) {
                    if (!wet[a0 + da][b0 + db] && h[a0 + da][b0 + db] > y - 5) continue;
                    room = Math.min(room, 0.8 * Math.max(0, Math.hypot(da, db) - 1.5));
                }
            }
            return room;
        }

        /** 0 beside a structure that reaches the ground here, 1 from 28 blocks off it. */
        double shelter(int x, int y, int z) {
            double s = 1;
            for (BoundingBox b : built) {
                if (b.maxY() < y - 10) continue;
                double dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX())), dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
                double d = Math.hypot(dx, dz);
                if (d < 28) s = Math.min(s, DuneField.smooth((d - 5) / 23.0));
            }
            return s;
        }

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

        /** Lays up to n blocks on a column, stopping under anything that is no plant, and clears what grew on it. */
        int raise(BlockPos top, int n, BlockState with) {
            int done = 0;
            for (int k = 1; k <= n; k++) {
                BlockPos p = top.above(k);
                if (!gives(level.getBlockState(p))) break;
                level.setBlock(p, with, Block.UPDATE_CLIENTS);
                done++;
            }
            if (done > 0) clearPlants(top.above(done));
            return done;
        }

        /** What stood on the old ground and now hangs over the new: a cactus or cane's stem, a plant's other half. */
        void clearPlants(BlockPos support) {
            BlockPos p = support.above();
            for (int k = 0; k < 4; k++, p = p.above()) {
                BlockState s = level.getBlockState(p);
                if (s.isAir() || !plant(s) || s.canSurvive(level, p)) break;
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }

        // ------------------------------------------------------------------------------------------ the Dune Sea

        boolean dune(BlockPos top, BlockState state, int i, int j) {
            if (!sandy(state)) return false;
            double m = DuneField.smooth((share(Land.DUNES, i, j) - 0.42) / 0.43);
            if (m <= 0) return false;
            double height = dunes(seed).height(top.getX(), top.getZ()) * m * shelter(top.getX(), top.getY(), top.getZ());
            int n = (int) Math.round(Math.min(height, room(i, j)));
            if (n <= 0) return false;
            return raise(top, n, Blocks.SAND.defaultBlockState()) > 0;
        }

        // ------------------------------------------------------------------------------------------ the Rocky Desert

        boolean pavement(BlockPos top, BlockState state, int i, int j, double pick) {
            if (!sandy(state)) return false;
            int x = top.getX(), z = top.getZ();
            double bench = wide.noise2(x / 52.0, z / 52.0) + 0.28 * narrow.noise2(x / 11.0, z / 11.0);
            int lift = bench > 0.16 ? Math.min(4, 1 + (int) ((bench - 0.16) * 10)) : 0;
            if (lift > 0) {
                double m = DuneField.smooth((share(Land.PAVEMENT, i, j) - 0.42) / 0.43);
                lift = (int) Math.floor(Math.min(lift * m * shelter(x, top.getY(), z), room(i, j)));
            }
            double plate = wide2.noise2(x / 34.0, z / 34.0) + 0.3 * narrow.noise2(x / 8.0 + 50, z / 8.0);
            // open sand between the plates
            if (lift <= 0 && plate < -0.08) return false;
            double joint = Math.abs(narrow2.noise2(x / 12.0, z / 12.0));
            if (lift <= 0 && joint < 0.05) return false;
            if (lift > 0) top = top.above(raise(top, lift, Blocks.SANDSTONE.defaultBlockState()));
            BlockState surface;
            double tone = wide.noise2(x / 19.0 + 200, z / 19.0) + 0.5 * (pick - 0.5);
            if (pick < 0.03 && lift <= 0) surface = Blocks.GRAVEL.defaultBlockState();
            else if (tone > 0.3) surface = config.pale().getState(random, top);
            else if (tone < -0.3) surface = Blocks.SMOOTH_SANDSTONE.defaultBlockState();
            else surface = Blocks.SANDSTONE.defaultBlockState();
            level.setBlock(top, surface, Block.UPDATE_CLIENTS);
            // a plate is stone a block or two down, so a step in the ground shows rock and not loose sand
            for (int k = 1; k <= 2; k++) {
                BlockPos q = top.below(k);
                if (level.getBlockState(q).is(BlockTags.SAND)) level.setBlock(q, Blocks.SANDSTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            LandBlocks.checkPlants(level, top);
            return true;
        }

        // ------------------------------------------------------------------------------------------ the Salt Flats

        /** Each column round the chunk: the level its site's floor lies at where the column is flat salt ground, and how far inside the rim. */
        void prepareSalt() {
            saltLevel = new int[W][W];
            saltIn = new double[W][W];
            Map<Long, Integer> floors = new HashMap<>();
            for (int a = 0; a < W; a++) {
                for (int b = 0; b < W; b++) {
                    int x = x0 + a - M, z = z0 + b - M;
                    saltLevel[a][b] = Integer.MIN_VALUE;
                    SubBiomes.Site site = site(Land.SALT, x, z);
                    if (site == null) continue;
                    int floor = floors.computeIfAbsent(((long) site.x() << 32) ^ (site.z() & 0xffffffffL), k -> floor(site));
                    saltIn[a][b] = site.inside();
                    BlockState s = level.getBlockState(new BlockPos(x, h[a][b], z));
                    // a pool a chunk next door has already filled lies level too
                    boolean brine = wet[a][b] && h[a][b] == floor && s.getFluidState().is(FluidTags.WATER);
                    if (brine || !wet[a][b] && Math.abs(h[a][b] - floor) <= FLATTEN && ground(s)) saltLevel[a][b] = floor;
                }
            }
        }

        /** A site's floor: the middle height of the pack's own ground at its heart. */
        int floor(SubBiomes.Site site) {
            int[] ys = new int[5];
            int[][] at = {{0, 0}, {14, 0}, {-14, 0}, {0, 14}, {0, -14}};
            for (int k = 0; k < 5; k++) ys[k] = oracle.at(site.x() + at[k][0], site.z() + at[k][1]).y();
            java.util.Arrays.sort(ys);
            return ys[2];
        }

        boolean level(int a, int b, int floor) { return saltLevel[a][b] == floor && saltIn[a][b] >= FADE; }

        boolean salt(BlockPos top, int i, int j, double pick) {
            if (saltLevel == null) prepareSalt();
            int a = i + M, b = j + M, floor = saltLevel[a][b];
            if (floor == Integer.MIN_VALUE) return false;
            int x = top.getX(), z = top.getZ(), y = top.getY();
            if (shelter(x, y, z) < 1) return false;
            double w = DuneField.smooth(saltIn[a][b] / FADE);
            int t = (int) Math.round(floor + (y - floor) * (1 - w));
            for (int yy = y; yy > t; yy--) level.setBlock(top.atY(yy), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (t > y) raise(top, t - y, Blocks.SAND.defaultBlockState());
            BlockPos at = top.atY(t);
            if (t < y) clearPlants(at);
            double pool = 0.8 * wide.noise2(x / 30.0 + 400, z / 30.0) + 0.3 * narrow.noise2(x / 8.0 + 400, z / 8.0)
                    + 0.3 * wide2.noise2(x / 77.0 + 300, z / 77.0);
            boolean flat = w >= 1 && level(a - 1, b, floor) && level(a + 1, b, floor) && level(a, b - 1, floor) && level(a, b + 1, floor);
            if (pool > POOL && flat) {
                // brine, flush with the crust, on a bed of smooth salt
                int deep = pool > POOL + 0.2 ? 2 : 1;
                for (int k = 0; k < deep; k++) level.setBlock(at.below(k), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(at.below(deep), ERBlocks.SALT_PAN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                LandBlocks.checkPlants(level, at.below());
                clearPlants(at.below());
                return true;
            }
            // toward the rim the crust breaks up into the sand
            if (pick > w * 1.2) {
                if (t != y) level.setBlock(at, Blocks.SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
                return t != y;
            }
            Block surface = ERBlocks.SALT_CRUST.get();
            boolean ringed = wide2.noise2(x / 120.0 + 700, z / 120.0) > 0.04;
            if (flat && pool > POOL - 0.07 + 0.03 * (pick - 0.5)) surface = ringed ? ERBlocks.YELLOW_SALT_CRUST.get() : ERBlocks.SALT_PAN.get();
            else if (flat && pool > POOL - 0.13 + 0.04 * (pick - 0.5)) surface = ringed ? ERBlocks.ORANGE_SALT_CRUST.get() : ERBlocks.SALT_PAN.get();
            else if (pool > POOL - 0.2 || narrow2.noise2(x / 21.0 + 900, z / 21.0) > 0.33) surface = ERBlocks.SALT_PAN.get();
            level.setBlock(at, surface.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (w > 0.5 && level.getBlockState(at.below()).is(BlockTags.SAND))
                level.setBlock(at.below(), ERBlocks.SALT_PAN.get().defaultBlockState(), Block.UPDATE_CLIENTS);
            LandBlocks.checkPlants(level, at);
            return true;
        }

        // ------------------------------------------------------------------------------------------ the Oasis

        boolean oasis(BlockPos top, BlockState state, double pick) {
            if (!sandy(state)) return false;
            int x = top.getX(), z = top.getZ();
            SubBiomes.Site site = site(Land.OASIS, x, z);
            if (site == null) return false;
            double d = Math.hypot(x - site.x(), z - site.z());
            // turf to about three quarters of the way out, ragged, then tufts of it in the sand
            double lush = 1 - d / (0.78 * site.radius()) + 0.3 * wide.noise2(x / 17.0 + 600, z / 17.0) + 0.12 * narrow.noise2(x / 5.0, z / 5.0);
            if (lush < 0.04 || lush < 0.24 && pick > (lush - 0.04) / 0.2) return false;
            level.setBlock(top, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int k = 1; k <= 2; k++) {
                BlockPos q = top.below(k);
                if (level.getBlockState(q).is(BlockTags.SAND)) level.setBlock(q, Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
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
                        if (shape.standing && Math.hypot(site.x() - x0 - 8, site.z() - z0 - 8) <= shape.reach() + 24) out.add(shape);
                    }
                }
            }
            return out;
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

    private static BlockState stone(MonolithShape.Rock rock) {
        return (switch (rock) {
            case SMOOTH -> Blocks.SMOOTH_RED_SANDSTONE;
            case BANDED -> Blocks.RED_SANDSTONE;
            case RED -> Blocks.RED_TERRACOTTA;
            case ORANGE -> Blocks.ORANGE_TERRACOTTA;
        }).defaultBlockState();
    }

    /** Every piece of the surface structures that could stand within reach of a chunk: their starts are known 8 chunks round it. */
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
                    if (!start.isValid() || type == StructureType.MINESHAFT || type == StructureType.STRONGHOLD) continue;
                    BoundingBox all = start.getBoundingBox();
                    if (all.maxX() < x0 - 30 || all.minX() > x0 + 45 || all.maxZ() < z0 - 30 || all.minZ() > z0 + 45) continue;
                    for (StructurePiece piece : start.getPieces()) out.add(piece.getBoundingBox());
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

    private static boolean plant(BlockState s) {
        return s.is(Blocks.CACTUS) || s.is(Blocks.SUGAR_CANE) || s.getBlock() instanceof BushBlock;
    }

    /** What gives way to raised ground: air and whatever grows. */
    static boolean gives(BlockState s) { return LandBlocks.open(s) || plant(s); }
}
