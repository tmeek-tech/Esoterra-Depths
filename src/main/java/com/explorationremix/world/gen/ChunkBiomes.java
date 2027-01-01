package com.explorationremix.world.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The biomes in and right around one chunk, each asked for once (0.45.7). The game finds the biome of a block it dresses
 * by the nearest of the eight stored places round it, and for the blocks along a chunk's edge some of those lie in the
 * next chunk. Distant Horizons makes its chunks in squares of 4 by 4, with nothing around them to read: there the biome
 * was worked out from the climate's noise again for every block, a twelfth of all the work of a far chunk.
 *
 * <p>Which of the eight is nearest takes the game some two hundred sums, and mostly they are all the same biome. So they are
 * looked at first, and the nearest is worked out only where they differ ({@link Near}, 0.51.0).
 */
public final class ChunkBiomes implements BiomeManager.NoiseBiomeSource {
    /** Four places across the chunk, and one on each side. */
    private static final int WIDTH = 6;
    /** Where the eight places round a block lie from the first of them on. */
    private static final int[] EIGHT = {0, 1, WIDTH, WIDTH + 1, WIDTH * WIDTH, WIDTH * WIDTH + 1, WIDTH * WIDTH + WIDTH, WIDTH * WIDTH + WIDTH + 1};
    private final BiomeManager.NoiseBiomeSource source;
    private final int x0, y0, z0;
    private final Holder<Biome>[] known;

    @SuppressWarnings("unchecked")
    private ChunkBiomes(BiomeManager.NoiseBiomeSource source, ChunkAccess chunk) {
        this.source = source;
        this.x0 = QuartPos.fromBlock(chunk.getPos().getMinBlockX()) - 1;
        this.z0 = QuartPos.fromBlock(chunk.getPos().getMinBlockZ()) - 1;
        this.y0 = QuartPos.fromBlock(chunk.getMinBuildHeight()) - 1;
        this.known = new Holder[WIDTH * WIDTH * (QuartPos.fromBlock(chunk.getHeight()) + 2)];
    }

    /** The same biomes, for the blocks of {@code chunk}. */
    public static BiomeManager of(BiomeManager biomes, ChunkAccess chunk) {
        ChunkBiomes kept = new ChunkBiomes(biomes::getNoiseBiomeAtQuart, chunk);
        return new Near(biomes.withDifferentSource(kept), kept);
    }

    /** The one biome of each section of a chunk, null where a section has (or may have) more. */
    @SuppressWarnings("unchecked")
    public static Holder<Biome>[] ofSections(ChunkAccess chunk) {
        Holder<Biome>[] one = new Holder[chunk.getSectionsCount()], met = new Holder[1];
        for (int i = 0; i < one.length; i++) {
            LevelChunkSection section = chunk.getSection(i);
            met[0] = null;
            boolean more = section.getBiomes().maybeHas(b -> {
                if (met[0] == null) met[0] = b;
                return met[0] != b;
            });
            one[i] = more ? null : met[0];
        }
        return one;
    }

    /** The game's own answer, looked for only where the places round a block are not all of one biome. */
    private static final class Near extends BiomeManager {
        private final BiomeManager game;
        private final ChunkBiomes kept;

        Near(BiomeManager game, ChunkBiomes kept) {
            super(kept, 0);
            this.game = game;
            this.kept = kept;
        }

        @Override
        public Holder<Biome> getBiome(BlockPos pos) {
            Holder<Biome> b = kept.only(pos.getX() - 2 >> 2, pos.getY() - 2 >> 2, pos.getZ() - 2 >> 2);
            return b != null ? b : game.getBiome(pos);
        }

        @Override
        public BiomeManager withDifferentSource(NoiseBiomeSource source) { return game.withDifferentSource(source); }
    }

    /** The biome of all eight places from (x, y, z) on, or null where they are not all of one (or not all kept here). */
    private Holder<Biome> only(int x, int y, int z) {
        int i = x - x0, j = y - y0, k = z - z0;
        if (i < 0 || i > WIDTH - 2 || k < 0 || k > WIDTH - 2 || j < 0 || (j + 2) * WIDTH * WIDTH > known.length) return null;
        int first = (j * WIDTH + k) * WIDTH + i;
        Holder<Biome> b = at(first);
        for (int c : EIGHT) if (at(first + c) != b) return null;
        return b;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z) {
        int i = x - x0, j = y - y0, k = z - z0;
        if (i < 0 || i >= WIDTH || k < 0 || k >= WIDTH || j < 0 || j * WIDTH * WIDTH >= known.length) return source.getNoiseBiome(x, y, z);
        return at((j * WIDTH + k) * WIDTH + i);
    }

    private Holder<Biome> at(int place) {
        Holder<Biome> b = known[place];
        if (b == null) known[place] = b = source.getNoiseBiome(x0 + place % WIDTH, y0 + place / (WIDTH * WIDTH), z0 + place / WIDTH % WIDTH);
        return b;
    }
}
