package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.mixin.accessor.SurfaceContextAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.surface.land.LaysGround;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The top of the land in a column, for the first rough far land of Distant Horizons (0.49.6): how high it is, and which
 * block lies on it.
 *
 * <p>Left to itself, Distant Horizons looks for the ground eight blocks at a time from the top of the world down, some
 * forty looks at the pack's noise a column, and before it draws a biome new to it, it makes 16 chunks to see which block
 * tops most of it. Together that made the rough land no quicker than the chunks it stands in for. The surface oracle
 * finds the ground from where the pack's depth says it is, with a handful of looks, and as the pack made it: without
 * the caves that open into it, so a far hill has no single columns sunk to a cave's floor. And the pack's own surface
 * rules tell the block without any chunk.
 */
public final class FarGround {
    /** How far apart the columns are that tell a biome's top block, and how many of them each way from the middle. */
    private static final int STEP = 8, EACH_WAY = 3;
    /** The rules can put air or water on top of the land (a swamp's puddles): then the block under it is asked for, so often. */
    private static final int DOWN = 4;

    private final SurfaceOracle oracle;
    private final ServerLevel level;

    private FarGround(SurfaceOracle oracle, ServerLevel level) {
        this.oracle = oracle;
        this.level = level;
    }

    /** For a level whose land this mod knows, else null: Distant Horizons then finds the ground its own way. */
    @Nullable
    public static FarGround of(@Nullable ServerLevel level) {
        SurfaceOracle o = level != null && DeepWorld.installed() ? DeepWorld.oracle() : null;
        return o != null && o.isSourceOf(level.getChunkSource().getGenerator().getBiomeSource()) ? new FarGround(o, level) : null;
    }

    /** The height just above the top block of the land as its chunk will build it, water not counted. */
    public int above(int x, int z) { return oracle.built(x, z) + 1; }

    /** A piece of rough land. */
    public RoughPiece piece(int x0, int z0, int step, int width) { return RoughPiece.of(x0, z0, step, width, (x, z) -> oracle.built(x, z, step > 1) + 1); }

    /**
     * The lands of a piece's columns, the place over x first: where they are a block wide those that their chunks will have, else
     * what belongs to the height shown (0.50.1). Where the ground was looked at its climate is known, and so is the land there;
     * to ask each column's own climate was half of what a piece cost (0.50.3).
     */
    @SuppressWarnings("unchecked")
    public Holder<Biome>[] lands(RoughPiece piece) {
        int step = piece.step();
        return piece.lands(oracle.seaLevel(), c -> step == 1 ? oracle.biome(piece.x(c), piece.z(c)) : oracle.biome(piece.x(c), piece.ground()[c] - 1, piece.z(c), step),
                new Holder[piece.width() * piece.width()]);
    }

    /**
     * What lies on top of a biome's land, and on the sea's floor where the biome reaches into it (dirt or gravel under
     * plains, not grass). The mountains' bare rock and scree and some lands' pavement are laid by features, which run after
     * the rules: {@code laid} are those of the biome, in the order they run in (0.50.0). {@code snowed}: all of it lies
     * under snow, the features' own ground too.
     */
    public record Tops(Holder<Biome> biome, BlockState land, BlockState seaFloor, List<Laid<?>> laid, boolean snowed) {
        /** What lies on a column of its land. */
        public BlockState land(LaysGround.Column at) {
            if (snowed) return Blocks.SNOW_BLOCK.defaultBlockState();
            BlockState top = land;
            for (Laid<?> l : laid) top = l.on(biome, top, at);
            return top;
        }

        /** The ground its trees grow on, before any snow falls. */
        public BlockState soil(LaysGround.Column at) {
            BlockState top = land;
            for (Laid<?> l : laid) if (!l.drifts(biome)) top = l.on(biome, top, at);
            return top;
        }
    }

    /** Colder than this, a land is under snow at any height ({@link Biome#getBaseTemperature}). */
    private static final float SNOWS = 0.1f;

    private record Laid<C extends FeatureConfiguration>(LaysGround<C> feature, C config) {
        BlockState on(Holder<Biome> biome, BlockState top, LaysGround.Column at) { return feature.laid(config, biome, top, at); }

        boolean drifts(Holder<Biome> biome) { return feature.drifts(config, biome); }

        /** The biome's features that lay ground, one for each of its steps' order. */
        @SuppressWarnings("unchecked")
        static List<Laid<?>> of(Holder<Biome> biome) {
            List<Laid<?>> laid = new ArrayList<>();
            for (HolderSet<PlacedFeature> step : biome.value().getGenerationSettings().features())
                for (Holder<PlacedFeature> placed : step) {
                    ConfiguredFeature<?, ?> f = placed.value().feature().value();
                    if (f.feature() instanceof LaysGround<?> g) laid.add(new Laid<>((LaysGround<FeatureConfiguration>) g, f.config()));
                }
            return List.copyOf(laid);
        }
    }

    /**
     * The blocks on top of most of a biome round a column, before anything grows on it, or null where this world's rules
     * cannot be asked without a chunk.
     */
    @Nullable
    public Tops tops(Holder<Biome> biome, int x, int z) {
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) return null;
        NoiseGeneratorSettings settings = generator.generatorSettings().value();
        RandomState random = level.getChunkSource().randomState();
        try {
            SurfaceRules.Context context = SurfaceContextAccessor.er$create(random.surfaceSystem(), random, null, null, pos -> biome, null,
                    new WorldGenerationContext(generator, level));
            SurfaceContextAccessor at = (SurfaceContextAccessor) (Object) context;
            at.er$steep(() -> false);
            at.er$abovePreliminarySurface(() -> true);
            SurfaceRules.SurfaceRule rule = settings.surfaceRule().apply(context);
            Map<BlockState, Integer> land = new HashMap<>(), floor = new HashMap<>();
            for (int i = -EACH_WAY; i <= EACH_WAY; i++)
                for (int j = -EACH_WAY; j <= EACH_WAY; j++) {
                    int cx = x + i * STEP, cz = z + j * STEP;
                    if ((i | j) != 0 && !oracle.biome(cx, cz).equals(biome)) continue;
                    int y = oracle.packGround(cx, cz);
                    (sunk(y) ? floor : land).merge(top(rule, at, cx, y, cz, settings.defaultBlock()), 1, Integer::sum);
                }
            // where all of it there is land, or all sea, the other as it would be a little lower or higher
            if (land.isEmpty()) land.put(top(rule, at, x, oracle.seaLevel() + 2, z, settings.defaultBlock()), 1);
            if (floor.isEmpty()) floor.put(top(rule, at, x, oracle.seaLevel() - 8, z, settings.defaultBlock()), 1);
            List<Laid<?>> laid = Laid.of(biome);
            return new Tops(biome, most(land), most(floor), laid, biome.value().getBaseTemperature() < SNOWS && laid.stream().noneMatch(l -> l.drifts(biome)));
        } catch (RuntimeException | LinkageError e) {
            ExplorationRemix.LOGGER.warn("Could not ask the surface rules for the top of {}; Distant Horizons looks for it itself", biome, e);
            return null;
        }
    }

    /** What tells the top of the land column by column (0.50.7), or null where this world's rules cannot be asked without a chunk. */
    @Nullable
    public Columns columns() {
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) return null;
        try {
            return new Columns(generator);
        } catch (RuntimeException | LinkageError e) {
            ExplorationRemix.LOGGER.warn("Could not ask the surface rules what lies on top of the land", e);
            return null;
        }
    }

    /**
     * What lies on top of the land at single columns, each by its own biome and height, where {@link Tops} tells what lies on most of a biome. Before
     * anything grows there and before any snow falls. One thread at a time.
     */
    public final class Columns {
        private final BlockState rock;
        private final SurfaceContextAccessor at;
        private final SurfaceRules.SurfaceRule rule;
        private final Map<Holder<Biome>, List<Laid<?>>> laid = new HashMap<>();
        private Holder<Biome> here;

        private Columns(NoiseBasedChunkGenerator generator) {
            NoiseGeneratorSettings settings = generator.generatorSettings().value();
            RandomState random = level.getChunkSource().randomState();
            SurfaceRules.Context context = SurfaceContextAccessor.er$create(random.surfaceSystem(), random, null, null, pos -> here, null, new WorldGenerationContext(generator, level));
            this.rock = settings.defaultBlock();
            this.at = (SurfaceContextAccessor) (Object) context;
            at.er$steep(() -> false);
            at.er$abovePreliminarySurface(() -> true);
            this.rule = settings.surfaceRule().apply(context);
        }

        public BlockState top(int x, int z) {
            here = oracle.biome(x, z);
            int y = oracle.packGround(x, z);
            BlockState top = FarGround.this.top(rule, at, x, y, z, rock);
            if (sunk(y)) return top;
            LaysGround.Column c = new LaysGround.Column(level.getSeed(), x, y, z, (dx, dz) -> oracle.packGround(x + dx, z + dz) - y);
            for (Laid<?> l : laid.computeIfAbsent(here, Laid::of)) if (!l.drifts(here)) top = l.on(here, top, c);
            return top;
        }
    }

    /** Whether the sea stands over ground this high. */
    public boolean sunk(int y) { return y < oracle.seaLevel() - 1; }

    private static BlockState most(Map<BlockState, Integer> seen) {
        return seen.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }

    private BlockState top(SurfaceRules.SurfaceRule rule, SurfaceContextAccessor at, int x, int y, int z, BlockState rock) {
        int water = sunk(y) ? oracle.seaLevel() : Integer.MIN_VALUE;
        at.er$updateXZ(x, z);
        for (int above = 1; above <= DOWN; above++, y--) {
            at.er$updateY(above, y - level.getMinBuildHeight() + 1, water, x, y, z);
            BlockState b = rule.tryApply(x, y, z);
            if (b == null) return rock;
            if (!b.isAir() && b.getFluidState().isEmpty()) return b;
            if (!b.isAir() && water == Integer.MIN_VALUE) water = y + 1;
        }
        return rock;
    }
}
