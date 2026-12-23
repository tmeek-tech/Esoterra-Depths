package com.explorationremix.world.gen;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * The biomes in and right around one chunk, each asked for once (0.45.3). The game finds the biome of a block it dresses
 * by the nearest of the eight stored places round it, and for the blocks along a chunk's edge some of those lie in the
 * next chunk. Distant Horizons makes its chunks in squares of 4 by 4, with nothing around them to read: there the biome
 * was worked out from the climate's noise again for every block, a twelfth of all the work of a far chunk.
 */
public final class ChunkBiomes implements BiomeManager.NoiseBiomeSource {
    /** Four places across the chunk, and one on each side. */
    private static final int WIDTH = 6;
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
        return biomes.withDifferentSource(new ChunkBiomes(biomes::getNoiseBiomeAtQuart, chunk));
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z) {
        int i = x - x0, j = y - y0, k = z - z0;
        if (i < 0 || i >= WIDTH || k < 0 || k >= WIDTH || j < 0 || j * WIDTH * WIDTH >= known.length) return source.getNoiseBiome(x, y, z);
        int at = (j * WIDTH + k) * WIDTH + i;
        Holder<Biome> b = known[at];
        if (b == null) known[at] = b = source.getNoiseBiome(x, y, z);
        return b;
    }
}
