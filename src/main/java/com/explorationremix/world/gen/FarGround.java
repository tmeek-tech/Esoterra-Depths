package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.mixin.accessor.SurfaceContextAccessor;
import com.explorationremix.world.DeepWorld;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * The top of the land in a column, for the first rough far land of Distant Horizons (0.49.6): how high it is, and which
 * block lies on it.
 *
 * <p>Left to itself, Distant Horizons looks for the ground eight blocks at a time from the top of the world down, some
 * forty looks at the pack's noise a column, and before it draws a biome new to it, it makes 16 chunks to see which block
 * tops most of it. Together that made the rough land no quicker than the chunks it stands in for. The surface oracle
 * finds the same ground from where the pack's depth says it is, with a handful of looks, and as the pack made it: without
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

    /** The height just above the top block of the land, water not counted. */
    public int above(int x, int z) { return oracle.packGround(x, z) + 1; }

    /** What lies on top of a biome's land, and on the sea's floor where the biome reaches into it (dirt or gravel under plains, not grass). */
    public record Tops(BlockState land, BlockState seaFloor) {}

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
            return new Tops(most(land), most(floor));
        } catch (RuntimeException | LinkageError e) {
            ExplorationRemix.LOGGER.warn("Could not ask the surface rules for the top of {}; Distant Horizons looks for it itself", biome, e);
            return null;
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
