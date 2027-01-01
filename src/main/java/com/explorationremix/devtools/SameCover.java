package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.gen.GroundCover;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Holds {@link GroundCover} against the game's own way (0.51.0), on a test server started with
 * {@code -Desoterra_depths.dev.checkCover=true}: each new chunk's ground cover is laid by it, looked at, taken back and laid
 * again by the game, and any block or height that differs goes to the log, with a count every 50 chunks. The game's cover
 * is the one that stays. Without the property nothing is done.
 */
public final class SameCover {
    public static final boolean ON = Boolean.getBoolean("esoterra_depths.dev.checkCover");

    private static final Heightmap.Types[] HEIGHTS = {Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG};
    private static final ThreadLocal<Land> OURS = new ThreadLocal<>();
    private static final AtomicLong CHUNKS = new AtomicLong(), OTHER = new AtomicLong(), LEFT = new AtomicLong(), OUR_TIME = new AtomicLong(), GAME_TIME = new AtomicLong();

    /** A chunk's blocks and heights, and when the game set out to lay them. */
    private record Land(BlockState[] blocks, long[][] heights, long since) {
        static Land of(ChunkAccess chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            BlockState[] blocks = new BlockState[sections.length << 12];
            for (int i = 0; i < blocks.length; i++) blocks[i] = sections[i >> 12].getBlockState(i & 15, i >> 8 & 15, i >> 4 & 15);
            long[][] heights = new long[HEIGHTS.length][];
            for (int h = 0; h < heights.length; h++) heights[h] = chunk.getOrCreateHeightmapUnprimed(HEIGHTS[h]).getRawData().clone();
            return new Land(blocks, heights, System.nanoTime());
        }

        void put(ChunkAccess chunk) {
            LevelChunkSection[] sections = chunk.getSections();
            for (int i = 0; i < blocks.length; i++)
                if (sections[i >> 12].getBlockState(i & 15, i >> 8 & 15, i >> 4 & 15) != blocks[i]) sections[i >> 12].setBlockState(i & 15, i >> 8 & 15, i >> 4 & 15, blocks[i], false);
            for (int h = 0; h < heights.length; h++) chunk.setHeightmap(HEIGHTS[h], heights[h]);
        }
    }

    private SameCover() {}

    /** Before the game lays a chunk's cover: ours, and the chunk as it was. */
    public static void ours(SurfaceSystem system, RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean legacy,
                            WorldGenerationContext world, ChunkAccess chunk, NoiseChunk noise, SurfaceRules.RuleSource rules) {
        Land before = Land.of(chunk);
        long from = System.nanoTime();
        if (!GroundCover.lay(system, random, biomes, registry, legacy, world, chunk, noise, rules)) {
            LEFT.incrementAndGet();
            return;
        }
        OUR_TIME.addAndGet(System.nanoTime() - from);
        Land ours = Land.of(chunk);
        before.put(chunk);
        OURS.set(new Land(ours.blocks, ours.heights, System.nanoTime()));
    }

    /** After the game has laid it. */
    public static void game(ChunkAccess chunk) {
        Land ours = OURS.get();
        OURS.remove();
        if (ours == null) return;
        GAME_TIME.addAndGet(System.nanoTime() - ours.since);
        Land game = Land.of(chunk);
        int differ = 0, first = -1;
        for (int i = 0; i < game.blocks.length; i++)
            if (game.blocks[i] != ours.blocks[i] && differ++ == 0) first = i;
        boolean heights = Arrays.deepEquals(game.heights, ours.heights);
        if (differ > 0 || !heights) {
            OTHER.incrementAndGet();
            ExplorationRemix.LOGGER.warn("[same cover] {}: {} blocks differ{}{}", chunk.getPos(), differ, heights ? "" : ", and its heights", first < 0 ? ""
                    : String.format(", the first at %d %d %d: %s, ours %s", chunk.getPos().getMinBlockX() + (first & 15), chunk.getMinBuildHeight() + (first >> 8),
                    chunk.getPos().getMinBlockZ() + (first >> 4 & 15), game.blocks[first], ours.blocks[first]));
        }
        long n = CHUNKS.incrementAndGet();
        if (n % 50 == 0) ExplorationRemix.LOGGER.info("[same cover] {} chunks, {} differ, {} left to the game; ours {} ms a chunk, the game's {}",
                n, OTHER.get(), LEFT.get(), Math.round(OUR_TIME.get() / 1e5 / n) / 10.0, Math.round(GAME_TIME.get() / 1e5 / n) / 10.0);
    }
}
