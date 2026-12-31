package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.mixin.accessor.ChunkGeneratorAccessor;
import com.explorationremix.mixin.accessor.PlacementFilterAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.surface.land.LaysGround;
import com.explorationremix.world.surface.tree.TreeBuilderFeature;
import com.explorationremix.world.surface.tree.TreeConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The trees of the first rough far land of Distant Horizons (0.50.4), which has none of its own: by the lands' own
 * features, chunk by chunk and by the same dice as in the finished chunks, on a level that holds nothing but the rough
 * ground ({@link TreeLand}). Only what grows trees is run, a small part of what a chunk costs.
 *
 * <p>In the pieces near by the features grow their trees, so they are the same ones at the same places as far as the
 * ground is, and none jumps when the chunks are made. In the wide pieces far away ({@link #CLOSE}) only their places are
 * looked for. At the first few of them each feature grows its tree on the ground as it is there, and at all later ones on
 * land like that stands one of those, or none where it found no room.
 */
public final class FarTrees {
    /** A feature that grows trees, or strews the petals that keep some from coming up; and its place in the order in which a chunk's are run, which decides its dice. */
    private static final class Grower implements Comparable<Grower> {
        private final int step, index;
        private final PlacedFeature feature;
        /** What it grows; null for petals. */
        @Nullable private final Wood wood;
        /** It failed once, and is left out from then on. */
        private volatile boolean broken;

        Grower(int step, int index, PlacedFeature feature, @Nullable Wood wood) {
            this.step = step;
            this.index = index;
            this.feature = feature;
            this.wood = wood;
        }

        boolean petals() { return wood == null; }

        @Override
        public int compareTo(Grower o) { return step != o.step ? Integer.compare(step, o.step) : Integer.compare(index, o.index); }
    }

    /**
     * What stands on a piece's columns: a bit for each block over the ground, the lowest first, and which leaves and which
     * wood they are. As Distant Horizons lets a wide column show what any of the land in it has, a column has what stands
     * anywhere on it: so a wood seen from afar is as closed as it will be once it is made of chunks. And the columns' own
     * lands, by which that was told.
     */
    public record Trees(Holder<Biome>[] lands, long[] leaves, long[] wood, BlockState[] leaf, BlockState[] log) {
        @SuppressWarnings("unchecked")
        Trees(int columns) { this(new Holder[columns], new long[columns], new long[columns], new BlockState[columns], new BlockState[columns]); }

        private void add(int column, long leaves, long wood, BlockState leaf, BlockState log) {
            if (leaves != 0) {
                this.leaves[column] |= leaves;
                if (this.leaf[column] == null) this.leaf[column] = leaf;
            }
            if (wood != 0) {
                this.wood[column] |= wood;
                if (this.log[column] == null) this.log[column] = log;
            }
        }
    }

    /** One tree grown alone: its blocks over the ground it stands on, and to each side the leaves that are so many blocks from its trunk and more. */
    private record Tree(long leaves, long wood, BlockState leaf, BlockState log, long[] west, long[] east, long[] north, long[] south) {
        /** The leaves over land that begins so many blocks east and south of the trunk, less than none to its west and north; 0 for land it stands on. */
        long over(int x, int z) {
            if (x == 0 && z == 0) return leaves;
            // round the corner a crown reaches less far
            int off = x == 0 || z == 0 ? Math.abs(x + z) : (int) Math.round(Math.sqrt(x * x + z * z));
            return leaves & (x == 0 ? -1 : past(x < 0 ? west : east, off)) & (z == 0 ? -1 : past(z < 0 ? north : south, off));
        }

        private static long past(long[] side, int blocks) { return blocks < side.length ? side[blocks] : 0; }
    }

    /** What stands at a corner of a piece's columns stands on this: the land, the soil, and how steep the ground is ({@link #STEEP}). */
    record Footing(Holder<Biome> land, BlockState soil, int steep) {}

    /** The trees that some features grow, in one land or in many: by the soils they tell apart, and by how steep the ground is. */
    private final class Wood {
        private final ConfiguredFeature<?, ?> tree;
        /** What its trees may stand on, and whether any of them stand on anything, as the game's own do unless a rule keeps them off. */
        private final List<TagKey<Block>> soils;
        private final boolean anywhere;
        private final Map<Integer, Stock> stocks = new ConcurrentHashMap<>();

        Wood(ConfiguredFeature<?, ?> tree) {
            this.tree = tree;
            soils = tree.getFeatures().filter(f -> f.config() instanceof TreeConfig).map(f -> ((TreeConfig) f.config()).ground()).distinct().toList();
            anywhere = tree.getFeatures().anyMatch(f -> f.feature() instanceof TreeFeature);
        }

        /** A tree for a place, null where none grows. */
        @Nullable
        Tree at(Footing foot, RandomSource random, int x, int z) {
            int holds = anywhere ? 1 : 0;
            for (int k = 0; k < soils.size(); k++) if (foot.soil.is(soils.get(k))) holds |= 2 << k;
            return holds == 0 ? null : stocks.computeIfAbsent(holds * (STEEP.length + 1) + foot.steep, k -> new Stock()).at(tree, foot, random, x, z);
        }
    }

    /** Trees that were grown to stand for all that are like them: four times as many are asked for before the next one is grown, so that new land does not wait for all of them. */
    private final class Stock {
        private final Tree[] trees = new Tree[TRIES];
        private volatile int n;
        /** How often one was asked for while there were not all. */
        private int asked;
        /** Where the last of them grew: they come from as many places, so that no one hillside tells of all. */
        private long last;

        /** One of them, null where that one found no room. */
        @Nullable
        Tree at(ConfiguredFeature<?, ?> tree, Footing foot, RandomSource random, int x, int z) {
            if (n < TRIES) synchronized (this) {
                long here = ChunkPos.asLong(x >> 5, z >> 5);
                if (n < TRIES && (n == 0 || ++asked >= 1 << 2 * n && here != last)) {
                    last = here;
                    Tree t = trees[n] = grown(tree, foot, x, z);
                    n++;
                    return t;
                }
            }
            return trees[random.nextInt(n)];
        }
    }

    /** The light of the sky under them. */
    public static final int SHADE = 12;
    /** The features grow their trees where the columns are at most so far apart. */
    private static final int CLOSE = 1;
    /** How far apart the columns are of the ground on which the trees of the wide pieces grow. */
    private static final int LAID = 4;
    /** Columns this wide mostly stay bare in Distant Horizons where a tree reaches only one block into them; narrower ones show any leaf. */
    private static final int COARSE = 16;
    /** How far trees reach into the land next door. */
    private static final int REACH = 16;
    /** How many trees of each kind are grown for the wide pieces, how wide the ground is that each grows on, and how far from its trunk that is as it lies there: to look at it is most of what they cost. */
    private static final int TRIES = 8, BED = 48, FOOT = 4;
    /** Where hillsides begin to be steep, and steeper, in blocks a block. */
    private static final double[] STEEP = {0.3, 0.8};

    private final ServerLevel level;
    private final ChunkGenerator generator;
    private final SurfaceOracle oracle;
    private final FarGround ground;
    private final Map<Holder<Biome>, List<Grower>> growers = new ConcurrentHashMap<>();
    private final Map<Holder<Biome>, FarGround.Tops> tops = new ConcurrentHashMap<>();
    private final Map<ConfiguredFeature<?, ?>, Wood> woods = Collections.synchronizedMap(new IdentityHashMap<>());

    private FarTrees(ServerLevel level, FarGround ground, SurfaceOracle oracle) {
        this.level = level;
        this.ground = ground;
        this.generator = level.getChunkSource().getGenerator();
        this.oracle = oracle;
    }

    /** For a level whose land this mod knows, else null. */
    @Nullable
    public static FarTrees of(ServerLevel level) {
        FarGround ground = FarGround.of(level);
        return ground == null ? null : new FarTrees(level, ground, DeepWorld.oracle());
    }

    /** The trees on a piece, none where something is {@code built}. */
    public Trees over(RoughPiece piece, @Nullable FarBuildings.Standing built) {
        int step = piece.step(), n = piece.width();
        boolean close = step <= CLOSE;
        int out = close ? (REACH + step - 1) / step : 0;
        Trees trees = new Trees(n * n);
        RoughPiece all = close ? ground.piece(piece.x0() - out * step, piece.z0() - out * step, step, n + 2 * out) : piece;
        if (close && built != null) built.settle(all);
        TreeLand land = new TreeLand(level, oracle, all, ground.lands(all), (corner, biome) -> footing(all, corner, biome), close, built);
        for (int j = 0; j < n; j++) System.arraycopy(land.biomes, out + land.side * (j + out), trees.lands, n * j, n);
        if (close) land.layGround();
        run(land, trees);
        if (close)
            for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
                int c = land.block(piece.x0() + i * step, piece.z0() + j * step), y = land.rough[i + out + land.side * (j + out)];
                for (int b = 0; b < step; b++, c += land.width) for (int a = 0; a < step; a++)
                    trees.add(i + n * j, raised(land.leaves[c + a], land.ground[c + a] - y), raised(land.wood[c + a], land.ground[c + a] - y), land.leavesOf(c + a), land.woodOf(c + a));
            }
        return trees;
    }

    /** What a land's trees stand on at a corner of a piece's columns. */
    private Footing footing(RoughPiece piece, int corner, Holder<Biome> land) {
        LaysGround.Column at = piece.column(level.getSeed(), corner);
        FarGround.Tops t = tops.get(land);
        if (t == null && (t = ground.tops(land, at.x(), at.z())) != null) tops.put(land, t);
        BlockState soil = t == null ? Blocks.STONE.defaultBlockState() : piece.ground()[corner] < oracle.seaLevel() ? t.seaFloor() : t.soil(at);
        double most = Math.max(at.rise(4), at.fall(4)) / 4;
        int steep = 0;
        while (steep < STEEP.length && most > STEEP[steep]) steep++;
        return new Footing(land, soil, steep);
    }

    /** Blocks told from one height up, told from another that lies so much lower. */
    private static long raised(long blocks, int up) { return Math.abs(up) >= Long.SIZE ? 0 : up < 0 ? blocks >>> -up : blocks << up; }

    /**
     * Runs what grows trees in each chunk of a land and round a wide one, or in one of each column where those are wider: such
     * pieces only stand in for finer ones that come within seconds, and are to look like them. All their chunks would show
     * closed woods first.
     */
    private void run(TreeLand land, Trees trees) {
        WorldgenRandom random = dice();
        int apart = Math.max(1, land.step >> 4), out = land.holdsTrees() || apart > 1 ? 0 : REACH;
        for (int cx = land.x0 - out >> 4; cx << 4 < land.x0 + land.width + out; cx += apart)
            for (int cz = land.z0 - out >> 4; cz << 4 < land.z0 + land.width + out; cz += apart) {
                Collection<Grower> here = growersIn(land, cx, cz);
                if (here.isEmpty()) continue;
                long seed = random.setDecorationSeed(level.getSeed(), cx << 4, cz << 4);
                BlockPos corner = new BlockPos(cx << 4, level.getMinBuildHeight(), cz << 4);
                for (Grower g : here) {
                    if (g.broken || g.petals() && !land.holdsTrees()) continue;
                    random.setFeatureSeed(seed, g.index, g.step);
                    try {
                        PlacementContext at = new PlacementContext(land, generator, Optional.of(g.feature));
                        follow(g.feature.placement(), 0, at, random, corner, land.holdsTrees()
                                ? p -> g.feature.feature().value().place(land, generator, random, p) : p -> stand(land, trees, g.wood, random, p));
                    } catch (RuntimeException | LinkageError e) {
                        g.broken = true;
                        ExplorationRemix.LOGGER.warn("A feature that grows trees needs more of the world than the rough far land has, so that shows them only once it is made of chunks", e);
                    }
                }
            }
    }

    /**
     * Follows a place through the rest of a feature's rules, each that they make of it to its end before the next, so that the
     * dice fall as they do in the game ({@link PlacedFeature#placeWithBiomeCheck}). That packs each rule into a stream, though most
     * places end at the first few: here only those are that make many places of one.
     */
    private static void follow(List<PlacementModifier> rules, int from, PlacementContext at, RandomSource random, BlockPos p, Consumer<BlockPos> found) {
        for (int k = from; k < rules.size(); k++) {
            PlacementModifier rule = rules.get(k);
            if (!(rule instanceof PlacementFilterAccessor lets)) {
                int next = k + 1;
                rule.getPositions(at, random, p).forEach(q -> follow(rules, next, at, random, q, found));
                return;
            }
            if (!lets.er$shouldPlace(at, random, p)) return;
        }
        found.accept(p);
    }

    /** What grows trees in the lands of a chunk, in the order in which it is run there. */
    private Collection<Grower> growersIn(TreeLand land, int cx, int cz) {
        Collection<Grower> here = List.of();
        Holder<Biome> last = null;
        int apart = Math.max(4, land.step);
        for (int j = 0; j < 16; j += apart) for (int i = 0; i < 16; i += apart) {
            Holder<Biome> b = land.biomes[land.column((cx << 4) + i, (cz << 4) + j)];
            if (b == last) continue;
            List<Grower> its = growers.computeIfAbsent(b, this::growersOf);
            if (last == null) here = its;
            else if (its != here) {
                if (!(here instanceof TreeSet)) here = new TreeSet<>(here);
                here.addAll(its);
            }
            last = b;
        }
        return here;
    }

    private static WorldgenRandom dice() { return new WorldgenRandom(new XoroshiroRandomSource(0)); }

    /** Puts a tree at a place, on each rough column that it reaches over. */
    private void stand(TreeLand land, Trees trees, Wood wood, RandomSource random, BlockPos p) {
        if (land.built(p.getX(), p.getZ())) return;
        Tree t = wood.at(land.footing(p.getX(), p.getZ()), random, p.getX(), p.getZ());
        if (t == null) return;
        int x = p.getX() - land.x0, z = p.getZ() - land.z0, y = land.piece.at(x, z), step = land.step, bare = step >= COARSE ? 1 : 0;
        int foot = x >= 0 && z >= 0 && x < land.width && z < land.width ? land.column(p.getX(), p.getZ()) : -1;
        for (int j = Math.max(0, Math.floorDiv(z - t.north.length + 1, step)), j1 = Math.min(land.side - 1, Math.floorDiv(z + t.south.length - 1, step)); j <= j1; j++)
            for (int i = Math.max(0, Math.floorDiv(x - t.west.length + 1, step)), i1 = Math.min(land.side - 1, Math.floorDiv(x + t.east.length - 1, step)); i <= i1; i++) {
                int q = i + land.side * j, up = y - land.rough[q];
                trees.add(q, raised(t.over(off(x, i * step, step, bare), off(z, j * step, step, bare)), up), q == foot ? raised(t.wood, up) : 0, t.leaf, t.log);
            }
    }

    /** How far a column of so many blocks from {@code from} on lies off a place, and {@code more}: 0 where that is in it, less than none where the column ends before it. */
    private static int off(int at, int from, int blocks, int more) { return at < from ? from - at + more : at < from + blocks ? 0 : from + blocks - 1 - at - more; }

    /** One tree, grown alone at a place; null where it finds no room, as where its trunk meets a step of the ground. */
    @Nullable
    private Tree grown(ConfiguredFeature<?, ?> tree, Footing foot, int x, int z) {
        int side = BED / LAID, n = side + 1, from = (BED / 2 - FOOT) / LAID, to = (BED / 2 + FOOT) / LAID + 1;
        int x0 = (x & -LAID) - BED / 2, z0 = (z & -LAID) - BED / 2;
        int[] corners = new int[n * n];
        for (int j = from; j <= to; j++) for (int i = from; i <= to; i++) corners[i + n * j] = ground.above(x0 + i * LAID, z0 + j * LAID);
        for (int c = 0; c < n * n; c++) corners[c] = corners[Mth.clamp(c % n, from, to) + n * Mth.clamp(c / n, from, to)];
        @SuppressWarnings("unchecked") Holder<Biome>[] lands = new Holder[side * side];
        Arrays.fill(lands, foot.land);
        TreeLand bed = new TreeLand(level, oracle, new RoughPiece(x0, z0, LAID, side, corners), lands, (corner, biome) -> foot, true, null);
        bed.layGround();
        WorldgenRandom random = dice();
        for (Grower g : growers.computeIfAbsent(foot.land, this::growersOf)) {
            if (!g.petals()) continue;
            for (int cx = x - FOOT >> 4; cx <= x + FOOT >> 4; cx++) for (int cz = z - FOOT >> 4; cz <= z + FOOT >> 4; cz++) {
                random.setFeatureSeed(random.setDecorationSeed(level.getSeed(), cx << 4, cz << 4), g.index, g.step);
                g.feature.placeWithBiomeCheck(bed, generator, random, new BlockPos(cx << 4, level.getMinBuildHeight(), cz << 4));
            }
        }
        random.setDecorationSeed(level.getSeed(), x, z);
        tree.place(bed, generator, random, new BlockPos(x, bed.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), z));
        long leaves = 0, wood = 0;
        BlockState leaf = null, log = null;
        long[][] sides = new long[4][BED];
        int low = bed.ground[x - x0 + BED * (z - z0)];
        for (int c = 0; c < BED * BED; c++) {
            if ((bed.leaves[c] | bed.wood[c]) == 0) continue;
            wood |= raised(bed.wood[c], bed.ground[c] - low);
            if (log == null) log = bed.woodOf(c);
            if (bed.leaves[c] == 0) continue;
            if (leaf == null) leaf = bed.leavesOf(c);
            long over = raised(bed.leaves[c], bed.ground[c] - low);
            leaves |= over;
            int dx = x0 + c % BED - x, dz = z0 + c / BED - z;
            sides[dx < 0 ? 0 : 1][Math.abs(dx)] |= over;
            sides[dz < 0 ? 2 : 3][Math.abs(dz)] |= over;
        }
        return (leaves | wood) == 0 ? null : new Tree(leaves, wood, leaf, log, outward(sides[0]), outward(sides[1]), outward(sides[2]), outward(sides[3]));
    }

    /** From what is so many blocks off to what is that far or farther, as long as there is any. */
    private static long[] outward(long[] side) {
        int far = side.length - 1;
        while (far > 0 && side[far] == 0) far--;
        for (int d = far; d > 0; d--) side[d - 1] |= side[d];
        return Arrays.copyOf(side, far + 1);
    }

    private List<Grower> growersOf(Holder<Biome> biome) {
        List<FeatureSorter.StepFeatureData> order = ((ChunkGeneratorAccessor) generator).er$featuresPerStep().get();
        List<Grower> found = new ArrayList<>();
        List<HolderSet<PlacedFeature>> steps = biome.value().getGenerationSettings().features();
        for (int k = 0; k < steps.size() && k < order.size(); k++)
            for (Holder<PlacedFeature> placed : steps.get(k)) {
                PlacedFeature f = placed.value();
                boolean trees = f.getFeatures().anyMatch(c -> c.feature() instanceof TreeBuilderFeature || c.feature() instanceof TreeFeature);
                if (trees || f.getFeatures().anyMatch(FarTrees::strewsPetals))
                    found.add(new Grower(k, order.get(k).indexMapping().applyAsInt(f), f, trees ? woods.computeIfAbsent(f.feature().value(), Wood::new) : null));
            }
        // petals that fall after the last trees are up are in nobody's way
        found.removeIf(p -> p.petals() && found.stream().noneMatch(g -> !g.petals() && g.compareTo(p) > 0));
        return found.stream().sorted().toList();
    }

    /** Pink petals: vanilla's trees do not come up through them, and they cover most of a cherry grove before its trees come. */
    private static boolean strewsPetals(ConfiguredFeature<?, ?> feature) {
        return feature.config() instanceof RandomPatchConfiguration patch && patch.feature().value().getFeatures().anyMatch(f ->
                f.config() instanceof SimpleBlockConfiguration block && block.toPlace().getState(RandomSource.create(0), BlockPos.ZERO).is(Blocks.PINK_PETALS));
    }
}
