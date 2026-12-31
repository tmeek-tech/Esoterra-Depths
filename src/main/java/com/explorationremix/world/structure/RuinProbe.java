package com.explorationremix.world.structure;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.RoughColumns;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.UpperShapes;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraftforge.common.Tags;

import javax.annotation.Nullable;

/**
 * What the surface ruins' planner asks of the land, as the game answers it while a pocket's start is made. In the deep
 * world, from the {@link SurfaceOracle} (the pack's own ground and surface biome, cheap and cached) and the Upper Caves'
 * carving (so no ruin stands over a sinkhole's pit, a ravine or a cave's mouth). Elsewhere (the deep world off, or a
 * world whose generator is not the deep world's) from the generator's own heights, biomes and columns, slower but asked
 * only a few hundred times a pocket. A probe serves one start, on one thread.
 */
final class RuinProbe implements SurfaceRuins.Probe {
    private static final TagKey<Biome> DESERT = TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "upper/desert"));

    private final Structure.GenerationContext ctx;
    @Nullable private final SurfaceOracle oracle;
    @Nullable private final Terrain terrain;
    @Nullable private final Entrances entrances;
    @Nullable private final UpperShapes shapes;
    private final int sea;
    /** For those seen from far off no caves are looked for under them, nor any roads, which take half of all the work ({@link RoughColumns}). */
    private final boolean blind = RoughColumns.noOpenings();
    private final Long2IntOpenHashMap grounds = new Long2IntOpenHashMap();
    private final Long2ObjectOpenHashMap<NoiseColumn> columns = new Long2ObjectOpenHashMap<>();

    RuinProbe(Structure.GenerationContext ctx) {
        this.ctx = ctx;
        boolean deep = DeepWorld.installed() && ctx.chunkGenerator() instanceof NoiseBasedChunkGenerator g && DeepWorld.isDeepGenerator(g)
                && DeepWorld.oracle() != null;
        this.oracle = deep ? DeepWorld.oracle() : null;
        this.terrain = deep ? DeepWorld.terrain() : null;
        this.entrances = deep ? DeepWorld.entrances() : null;
        this.shapes = deep ? DeepWorld.shapes() : null;
        this.sea = oracle != null ? oracle.seaLevel() : ctx.chunkGenerator().getSeaLevel();
    }

    @Override
    public int seaLevel() { return sea; }

    @Override
    public int ground(int x, int z) {
        if (oracle != null) return oracle.at(x, z).y();
        long k = BlockPos.asLong(x, 0, z);
        if (grounds.containsKey(k)) return grounds.get(k);
        int g = ctx.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, ctx.heightAccessor(), ctx.randomState()) - 1;
        grounds.put(k, g);
        return g;
    }

    @Override
    public int land(int x, int z) {
        Holder<Biome> b;
        int look;
        boolean cold;
        if (oracle != null) {
            Overhead.Surface s = oracle.at(x, z);
            if (s.wet()) return -1;
            b = oracle.biome(x, z);
            look = s.cover() == Overhead.Cover.DESERT ? SurfaceRuins.SANDSTONE : s.cover() == Overhead.Cover.BADLANDS ? SurfaceRuins.RED_SANDSTONE
                    : SurfaceRuins.STONE;
            cold = s.cold();
        } else {
            int g = ground(x, z);
            b = ctx.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(g + 1), QuartPos.fromBlock(z), ctx.randomState().sampler());
            if (b.is(BiomeTags.IS_OCEAN) || b.is(BiomeTags.IS_DEEP_OCEAN) || b.is(BiomeTags.IS_RIVER) || b.is(BiomeTags.IS_BEACH)) return -1;
            // water over the ground: a lake, a swamp's pools
            if (ctx.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, ctx.heightAccessor(), ctx.randomState()) - 1 > g) return -1;
            look = b.is(BiomeTags.IS_BADLANDS) ? SurfaceRuins.RED_SANDSTONE : b.is(DESERT) || b.is(Tags.Biomes.IS_DESERT) ? SurfaceRuins.SANDSTONE
                    : SurfaceRuins.STONE;
            cold = b.value().coldEnoughToSnow(new BlockPos(x, g + 1, z));
        }
        if (!ctx.validBiome().test(b)) return -1;
        if (cold) look |= SurfaceRuins.COLD;
        // lush: the wet woods (jungles, swamps, the damp forests and taigas); dry: where no rain falls (deserts, badlands, savannas)
        boolean woods = b.is(BiomeTags.IS_JUNGLE) || b.is(BiomeTags.IS_FOREST) || b.is(BiomeTags.IS_TAIGA) || b.is(Tags.Biomes.IS_SWAMP);
        if (!cold && woods && b.value().getModifiedClimateSettings().downfall() >= 0.8F) look |= SurfaceRuins.LUSH;
        if (!b.value().hasPrecipitation()) look |= SurfaceRuins.DRY;
        return look;
    }

    @Override
    public double opening(int x, int z) { return shapes != null && !blind && !KeepOff.IDLE.get() ? shapes.openingOut(x, z) : FAR; }

    @Override
    public boolean ways() { return !blind; }

    @Override
    public boolean solid(int x, int y, int z) {
        if (oracle != null) {
            if (oracle.packDensity(x, y, z) <= 0) return false;
            if (blind) return true;
            // the Upper Caves' carving, as UpperCarve takes it out of the pack's rock
            double d = terrain != null ? terrain.upperCarve(x, y, z) : 1;
            if (entrances != null) d = Math.min(d, entrances.carve(x, y, z));
            if (shapes != null) d = Math.min(d, shapes.carve(x, y, z));
            return d > 0;
        }
        long k = BlockPos.asLong(x, 0, z);
        NoiseColumn c = columns.get(k);
        if (c == null) columns.put(k, c = ctx.chunkGenerator().getBaseColumn(x, z, ctx.heightAccessor(), ctx.randomState()));
        BlockState s = c.getBlock(y);
        return !s.isAir() && s.getFluidState().isEmpty();
    }
}
