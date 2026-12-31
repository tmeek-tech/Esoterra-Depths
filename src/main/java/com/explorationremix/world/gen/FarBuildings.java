package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.structure.BuildingLand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.StrongholdStructure;

import javax.annotation.Nullable;
import java.lang.ref.SoftReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToDoubleFunction;
import java.util.stream.LongStream;

/**
 * The villages, ruins and other buildings of the first rough far land of Distant Horizons (0.50.8), which has none of its own. Where
 * one stands and what it is put together from follows from the seed and the shape of the land alone, so the game's own code tells it
 * without a chunk, and its pieces are built on a level that holds nothing but the rough ground ({@link SiteLand}).
 *
 * <p>A building is worked out once, by the first piece of far land it reaches into, and remembered as what Distant Horizons would keep of it: the
 * blocks of each column, and those joined to columns 2, 4, 8 and 16 blocks wide by its own rule.
 */
public final class FarBuildings {
    /** Places are looked for in squares of so many chunks. */
    private static final int CELL = 16;
    /** How far a building reaches at most from the chunk it starts in: the game looks no farther for one. */
    private static final int REACH = 128;
    /** How many widths of columns a building is remembered in: up to 16 blocks. */
    private static final int WIDTHS = 5;
    /**
     * In columns up to so many blocks wide (within 768 blocks of the player at Distant Horizons' MEDIUM quality) buildings keep off the ways into the
     * caves as they do in the game, so that none jumps once its land is made of chunks. Those farther off are planned as if there were none ({@link
     * RoughColumns}), in a quarter of the time; most of them are the same.
     */
    private static final int CLOSE = 2;
    /** Added to heights where they are packed. */
    private static final int OVER = 1 << 14;

    /** A place where something of a set may be built. */
    public final class Site {
        public final StructureSet set;
        public final ChunkPos at;
        /** What stands here just as the game builds it, and what is as good far off. */
        private final Kept close = new Kept(), far = new Kept();

        Site(StructureSet set, ChunkPos at) {
            this.set = set;
            this.at = at;
        }

        /** What starts here, null where nothing does after all. */
        @Nullable
        public StructureStart start(boolean close) { return FarBuildings.this.start(set, at, close); }

        /** What stands here, null where nothing does, or nothing that shows on the land; {@code close} by, what the game will build to the block. */
        @Nullable
        public synchronized Building building(boolean close) {
            Building b = this.close.get();
            if (b != null || this.close.known) return b;
            Kept its = close ? this.close : far;
            b = its.get();
            if (b != null || its.known) return b;
            StructureStart start = start(close);
            return its.keep(start == null ? null : raise(start, close));
        }
    }

    private static final class Kept {
        private SoftReference<Building> building;
        /** It is known that nothing stands there. */
        private boolean known;

        @Nullable
        Building get() { return building == null ? null : building.get(); }

        @Nullable
        Building keep(@Nullable Building b) {
            known = b == null;
            building = b == null ? null : new SoftReference<>(b);
            return b;
        }
    }

    /**
     * The blocks over the ground in a square of columns, each {@code 1 << width} blocks wide: {@code x0}, {@code z0} is where the first one
     * lies, counted in such columns, {@code first} where each one's blocks begin in {@code runs} (the place over x first), those from the lowest up.
     * {@code top} is what tops the land itself there, null where nothing was laid.
     */
    record Layer(int width, int x0, int z0, int nx, int nz, int[] first, long[] runs, BlockState[] top) {
        boolean holds(int x, int z) { return x >= x0 && z >= z0 && x < x0 + nx && z < z0 + nz; }

        int column(int x, int z) { return x - x0 + nx * (z - z0); }
    }

    /** What a start built, and the ground it stands on. */
    public static final class Building {
        public final StructureStart start;
        final SiteGround ground;
        /** All the columns that are otherwise than without it, from the first to the last one. */
        public final int x0, z0, x1, z1;
        private final Layer[] layers = new Layer[WIDTHS];

        Building(StructureStart start, SiteGround ground, Layer blocks) {
            this.start = start;
            this.ground = ground;
            layers[0] = blocks;
            x0 = Math.min(ground.x0, blocks.x0);
            z0 = Math.min(ground.z0, blocks.z0);
            x1 = Math.max(ground.x1, blocks.x0 + blocks.nx - 1);
            z1 = Math.max(ground.z1, blocks.z0 + blocks.nz - 1);
        }

        synchronized Layer layer(int width) {
            if (layers[width] == null) layers[width] = joined(layer(width - 1));
            return layers[width];
        }

        /** The blocks over the ground on a block's column, from the lowest up. */
        public LongStream runs(int x, int z) {
            Layer l = layers[0];
            return l.holds(x, z) ? Arrays.stream(l.runs, l.first[l.column(x, z)], l.first[l.column(x, z) + 1]) : LongStream.empty();
        }

        /** Whether anything of it stands or lies on a block's column. */
        boolean on(int x, int z) {
            Layer l = layers[0];
            if (!l.holds(x, z)) return false;
            int c = l.column(x, z);
            return l.first[c + 1] > l.first[c] || l.top[c] != null;
        }
    }

    /** What stands on a piece of rough land. */
    public static final class Standing {
        private final List<Building> all;
        /** By column, the place over x first: in which layer what stands there is, null where nothing does, and in which of its columns. */
        private final Layer[] of;
        private final int[] at;

        private Standing(RoughPiece piece, List<Building> all) {
            this.all = all;
            int n = piece.width(), k = Integer.numberOfTrailingZeros(piece.step()), x0 = piece.x0() >> k, z0 = piece.z0() >> k;
            of = new Layer[n * n];
            at = new int[n * n];
            for (Building b : all) {
                Layer l = b.layer(k);
                for (int z = Math.max(z0, l.z0); z < Math.min(z0 + n, l.z0 + l.nz); z++) for (int x = Math.max(x0, l.x0); x < Math.min(x0 + n, l.x0 + l.nx); x++) {
                    int c = l.column(x, z), q = x - x0 + n * (z - z0);
                    if (l.first[c + 1] == l.first[c] && l.top[c] == null) continue;
                    of[q] = l;
                    at[q] = c;
                }
            }
        }

        /** Whether anything stands on a column, or lies there. */
        public boolean on(int column) { return of[column] != null; }

        /** What tops the ground of a column in place of the land's own, null where that does. */
        @Nullable
        public BlockState top(int column) { return of[column] == null ? null : of[column].top[at[column]]; }

        /** The blocks over the ground of a column, from the lowest up ({@link #from}, {@link #to}, {@link #block}); some may lie in it, where that is higher elsewhere in the column. */
        public LongStream runs(int column) {
            Layer l = of[column];
            return l == null ? LongStream.empty() : Arrays.stream(l.runs, l.first[at[column]], l.first[at[column] + 1]);
        }

        /** Whether anything stands on a block's column, or lies there. */
        boolean on(int x, int z) {
            for (Building b : all) if (b.on(x, z)) return true;
            return false;
        }

        /** Moves the ground of a piece as it was moved for them. */
        void settle(RoughPiece piece) {
            int[] g = piece.ground();
            for (Building b : all) for (int c = 0; c < g.length; c++) g[c] = b.ground.above(piece.x(c), piece.z(c), g[c]);
        }
    }

    /**
     * What stands on a piece of rough land, whose ground is moved for it; null where nothing does. In columns wider than 16 blocks a house is no
     * more than a speck, so none are looked for.
     */
    @Nullable
    public Standing over(RoughPiece piece) {
        int blocks = piece.width() * piece.step();
        if (piece.step() >= 1 << WIDTHS) return null;
        List<Building> here = near(piece.x0(), piece.z0(), piece.x0() + blocks, piece.z0() + blocks, piece.step() <= CLOSE);
        if (here.isEmpty()) return null;
        Standing all = new Standing(piece, here);
        all.settle(piece);
        return all;
    }

    /** Blocks of one kind one over another, from the first to before the last. */
    static long run(int from, int to, BlockState b) { return (long) Block.getId(b) << 32 | (long) (from + OVER) << 16 | to + OVER; }

    public static int from(long run) { return (int) (run >> 16 & 0xFFFF) - OVER; }

    public static int to(long run) { return (int) (run & 0xFFFF) - OVER; }

    public static BlockState block(long run) { return Block.stateById((int) (run >>> 32)); }

    private final ServerLevel level;
    private final ChunkGenerator generator;
    private final ChunkGeneratorStructureState state;
    private final FarGround ground;
    private final SurfaceOracle oracle;
    private final List<StructureSet> sets;
    private final Map<Long, List<Site>> cells = new ConcurrentHashMap<>();
    private final Map<Holder<Biome>, FarGround.Tops> tops = new ConcurrentHashMap<>();
    /** What needs more of the world than there is here, and is left out from then on. */
    private final Set<Structure> broken = ConcurrentHashMap.newKeySet();

    private FarBuildings(ServerLevel level, FarGround ground, SurfaceOracle oracle) {
        this.level = level;
        this.ground = ground;
        this.oracle = oracle;
        generator = level.getChunkSource().getGenerator();
        state = level.getChunkSource().getGeneratorState();
        sets = state.possibleStructureSets().stream().map(Holder::value).filter(s -> s.structures().stream().anyMatch(e -> shows(e.structure().value()))).toList();
    }

    /** For a level whose land this mod knows, else null. */
    @Nullable
    public static FarBuildings of(ServerLevel level) {
        FarGround ground = FarGround.of(level);
        return ground == null || !level.getServer().getWorldData().worldGenOptions().generateStructures() ? null : new FarBuildings(level, ground, DeepWorld.oracle());
    }

    /** Whether a level is one that a building is built on only to be looked at from afar. */
    public static boolean only(LevelAccessor level) { return level instanceof SiteLand; }

    /** Whether a structure stands on the land: strongholds do not, though the game counts them among those that do, nor does what stands only in the sea. */
    public static boolean shows(Structure s) {
        return s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES && !(s instanceof StrongholdStructure)
                && !s.biomes().stream().allMatch(b -> b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN));
    }

    /** The places in a square of chunks. */
    private List<Site> sites(int cx, int cz) {
        return cells.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> {
            List<Site> found = new ArrayList<>();
            for (StructureSet set : sets)
                for (int x = cx * CELL; x < (cx + 1) * CELL; x++) for (int z = cz * CELL; z < (cz + 1) * CELL; z++)
                    if (set.placement().isStructureChunk(state, x, z)) found.add(new Site(set, new ChunkPos(x, z)));
            return List.copyOf(found);
        });
    }

    /** The places within {@code radius} blocks of a column, the nearest first. */
    public List<Site> round(int x, int z, int radius) {
        List<Site> found = new ArrayList<>();
        for (int cx = Math.floorDiv(x - radius >> 4, CELL); cx <= Math.floorDiv(x + radius >> 4, CELL); cx++)
            for (int cz = Math.floorDiv(z - radius >> 4, CELL); cz <= Math.floorDiv(z + radius >> 4, CELL); cz++) found.addAll(sites(cx, cz));
        ToDoubleFunction<Site> off = s -> Math.hypot(s.at.getMiddleBlockX() - x, s.at.getMiddleBlockZ() - z);
        return found.stream().filter(s -> off.applyAsDouble(s) <= radius).sorted(Comparator.comparingDouble(off)).toList();
    }

    /** What stands anywhere in a square of blocks, both ends counted. */
    private List<Building> near(int x0, int z0, int x1, int z1, boolean close) {
        List<Building> found = new ArrayList<>();
        int a = Math.floorDiv(x0 - REACH - 15 >> 4, CELL), b = Math.floorDiv(x1 + REACH >> 4, CELL), c = Math.floorDiv(z0 - REACH - 15 >> 4, CELL), d = Math.floorDiv(z1 + REACH >> 4, CELL);
        for (int cx = a; cx <= b; cx++) for (int cz = c; cz <= d; cz++)
            for (Site s : sites(cx, cz)) {
                if (s.at.getMaxBlockX() + REACH < x0 || s.at.getMinBlockX() - REACH > x1 || s.at.getMaxBlockZ() + REACH < z0 || s.at.getMinBlockZ() - REACH > z1) continue;
                Building it = s.building(close);
                if (it != null && it.x1 >= x0 && it.x0 <= x1 && it.z1 >= z0 && it.z0 <= z1) found.add(it);
            }
        return found;
    }

    /** What of a set starts in a chunk, picked as the game does ({@link ChunkGenerator#createStructures}). */
    @Nullable
    private StructureStart start(StructureSet set, ChunkPos at, boolean close) {
        List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
        if (left.size() == 1) return start(left.get(0).structure().value(), at, close);
        WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0));
        random.setLargeFeatureSeed(state.getLevelSeed(), at.x, at.z);
        int all = left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum();
        while (!left.isEmpty()) {
            int die = random.nextInt(all), k = 0;
            while ((die -= left.get(k).weight()) >= 0) k++;
            StructureSet.StructureSelectionEntry picked = left.remove(k);
            Structure s = picked.structure().value();
            StructureStart start = shows(s) ? start(s, at, close) : null;
            if (start != null) return start;
            if (!shows(s) && RoughColumns.with(oracle, close, () -> s.findValidGenerationPoint(context(s, at)).isPresent())) return null;
            all -= picked.weight();
        }
        return null;
    }

    private Structure.GenerationContext context(Structure s, ChunkPos at) {
        return new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(), state.randomState(), level.getStructureManager(), state.getLevelSeed(),
                at, level, s.biomes()::contains);
    }

    @Nullable
    private StructureStart start(Structure s, ChunkPos at, boolean close) {
        StructureStart start = RoughColumns.with(oracle, close, () -> s.generate(level.registryAccess(), generator, generator.getBiomeSource(), state.randomState(),
                level.getStructureManager(), state.getLevelSeed(), at, 0, level, s.biomes()::contains));
        return start.isValid() ? start : null;
    }

    /** Builds what a start plans; null where nothing of it shows. */
    @Nullable
    private Building raise(StructureStart start, boolean close) {
        Structure s = start.getStructure();
        if (!shows(s) || broken.contains(s)) return null;
        try {
            BuildingLand.Slopes slopes = RoughColumns.with(oracle, close, () -> BuildingLand.slopes(start, generator));
            SiteGround moved = new SiteGround(slopes, start.getBoundingBox(), oracle, close);
            SiteLand land = new SiteLand(level, oracle, moved, this::soil);
            WorldgenRandom random = new WorldgenRandom(new XoroshiroRandomSource(0));
            random.setDecorationSeed(level.getSeed(), start.getChunkPos().getMinBlockX(), start.getChunkPos().getMinBlockZ());
            BoundingBox box = start.getBoundingBox(), all = new BoundingBox(box.minX() - 16, level.getMinBuildHeight() + 1, box.minZ() - 16, box.maxX() + 16, level.getMaxBuildHeight() - 1, box.maxZ() + 16);
            BoundingBox first = start.getPieces().get(0).getBoundingBox();
            BlockPos middle = first.getCenter(), pivot = new BlockPos(middle.getX(), first.minY(), middle.getZ());
            for (StructurePiece piece : start.getPieces()) piece.postProcess(land, level.structureManager(), generator, random, all, start.getChunkPos(), pivot);
            s.afterPlace(land, level.structureManager(), generator, random, all, start.getChunkPos(), new PiecesContainer(start.getPieces()));
            Layer blocks = blocks(land);
            return blocks == null ? null : new Building(start, moved, blocks);
        } catch (RuntimeException | LinkageError e) {
            broken.add(s);
            ExplorationRemix.LOGGER.warn("{} needs more of the world than the rough far land has, so that shows it only once it is made of chunks", level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(s), e);
            return null;
        }
    }

    private BlockState soil(int x, int above, int z) {
        Holder<Biome> land = oracle.biome(x, above - 1, z, 16);
        FarGround.Tops t = tops.get(land);
        if (t == null && (t = ground.tops(land, x, z)) != null) tops.put(land, t);
        return t == null ? Blocks.STONE.defaultBlockState() : ground.sunk(above - 1) ? t.seaFloor() : t.land();
    }

    /** What shows of all that was set on a level. */
    @Nullable
    private static Layer blocks(SiteLand land) {
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (SiteLand.Tile t : land.tiles()) {
            if (Arrays.stream(t.set).allMatch(s -> s == null)) continue;
            x0 = Math.min(x0, t.x0);
            z0 = Math.min(z0, t.z0);
            x1 = Math.max(x1, t.x0 + 15);
            z1 = Math.max(z1, t.z0 + 15);
        }
        if (x0 > x1) return null;
        int nx = x1 - x0 + 1, nz = z1 - z0 + 1, n = 0, low = land.getMinBuildHeight();
        long[][] columns = new long[nx * nz][];
        BlockState[] top = new BlockState[nx * nz];
        long[] runs = new long[64];
        for (SiteLand.Tile t : land.tiles())
            for (int c = 0; c < 256; c++) {
                int g = t.ground[c], m = 0, q = t.x0 - x0 + (c & 15) + nx * (t.z0 - z0 + (c >> 4)), from = 0;
                BlockState it = null;
                for (int k = Math.max(0, g - low >> 4); k <= t.set.length; k++) {
                    if (m + 18 > runs.length) runs = Arrays.copyOf(runs, 2 * runs.length);
                    if (k == t.set.length || t.set[k] == null) {
                        if (it != null) runs[m++] = run(from, low + (k << 4), it);
                        it = null;
                        continue;
                    }
                    for (int y = Math.max(g, low + (k << 4)), end = low + (k + 1 << 4); y < end; y++) {
                        BlockState b = t.set[k][c | (y & 15) << 8];
                        if (b != null && b.isAir()) b = null;
                        if (b == it) continue;
                        if (it != null) runs[m++] = run(from, y, it);
                        it = b;
                        from = y;
                    }
                }
                BlockState on = t.at(c, g - 1);
                if (on != null && !on.isAir()) top[q] = on;
                if (m > 0) columns[q] = Arrays.copyOf(runs, m);
                n += m;
            }
        return n == 0 && Arrays.stream(top).allMatch(b -> b == null) ? null : layer(0, x0, z0, nx, nz, columns, n, top);
    }

    static Layer layer(int width, int x0, int z0, int nx, int nz, long[][] columns, int n, BlockState[] top) {
        int[] first = new int[nx * nz + 1];
        long[] all = new long[n];
        for (int q = 0; q < columns.length; q++) {
            int m = columns[q] == null ? 0 : columns[q].length;
            if (m > 0) System.arraycopy(columns[q], 0, all, first[q], m);
            first[q + 1] = first[q] + m;
        }
        return new Layer(width, x0, z0, nx, nz, first, all, top);
    }

    /**
     * Four columns joined into one each, as Distant Horizons joins finished land: at each height what most of the four have there, but
     * anything before air, and the first of them where none has more. The first is the one in the west and north, then the one south of it.
     */
    static Layer joined(Layer l) {
        int x0 = l.x0 >> 1, z0 = l.z0 >> 1, nx = (l.x0 + l.nx - 1 >> 1) - x0 + 1, nz = (l.z0 + l.nz - 1 >> 1) - z0 + 1, n = 0;
        long[][] columns = new long[nx * nz][];
        BlockState[] top = new BlockState[nx * nz];
        int[] at = new int[4], end = new int[4], cuts = new int[64], has = new int[4];
        long[] runs = new long[64];
        for (int j = 0; j < nz; j++) for (int i = 0; i < nx; i++) {
            int c = 0, m = 0;
            BlockState[] tops = new BlockState[4];
            for (int k = 0; k < 4; k++) {
                int x = (x0 + i << 1) + (k >> 1), z = (z0 + j << 1) + (k & 1);
                at[k] = end[k] = 0;
                if (!l.holds(x, z)) continue;
                int q = l.column(x, z);
                tops[k] = l.top[q];
                at[k] = l.first[q];
                end[k] = l.first[q + 1];
                if (c + 2 * (end[k] - at[k]) > cuts.length) cuts = Arrays.copyOf(cuts, 2 * (c + 2 * (end[k] - at[k])));
                for (int r = at[k]; r < end[k]; r++) {
                    cuts[c++] = from(l.runs[r]);
                    cuts[c++] = to(l.runs[r]);
                }
            }
            top[i + nx * j] = most(tops);
            if (c == 0) continue;
            Arrays.sort(cuts, 0, c);
            int from = 0, it = 0;
            for (int h = 0; h < c; h++) {
                int y = cuts[h];
                if (h + 1 < c && cuts[h + 1] == y) continue;
                for (int k = 0; k < 4; k++) {
                    while (at[k] < end[k] && to(l.runs[at[k]]) <= y) at[k]++;
                    has[k] = at[k] < end[k] && from(l.runs[at[k]]) <= y ? (int) (l.runs[at[k]] >>> 32) : 0;
                }
                int b = most(has);
                if (b == it) continue;
                if (it != 0) runs[m++] = (long) it << 32 | (long) (from + OVER) << 16 | y + OVER;
                if (m == runs.length) runs = Arrays.copyOf(runs, 2 * m);
                it = b;
                from = y;
            }
            columns[i + nx * j] = Arrays.copyOf(runs, m);
            n += m;
        }
        return layer(l.width + 1, x0, z0, nx, nz, columns, n, top);
    }

    /** What most of four blocks are, 0 (air) only where all are, the first of them where none is there more often. */
    private static int most(int[] four) {
        int best = 0, times = 0;
        for (int k = 0; k < 4; k++) {
            if (four[k] == 0) continue;
            int n = 0;
            for (int o = 0; o < 4; o++) if (four[o] == four[k]) n++;
            if (n > times) {
                times = n;
                best = four[k];
            }
        }
        return best;
    }

    /** What tops most of four columns, null for the land itself. */
    @Nullable
    private static BlockState most(BlockState[] four) {
        BlockState best = four[0];
        int times = 0;
        for (int k = 0; k < 4; k++) {
            int n = 0;
            for (int o = 0; o < 4; o++) if (four[o] == four[k]) n++;
            if (n > times) {
                times = n;
                best = four[k];
            }
        }
        return best;
    }
}
