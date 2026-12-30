package com.explorationremix.world.feature;

import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.WetCaves;
import net.minecraft.core.Holder;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;

/** Which look a block of a chunk's caves has, by the biome stored for its cell (0.49.3): {@link WetCaves} says where one may be, the biome where it is. */
final class WetCaveBiomes {
    private final WorldGenLevel level;
    private final ChunkAccess chunk;
    private final int minX, minZ;
    private final long seed;
    private final Holder<Biome> bog = DeepBiomes.foxfireHollows(), river = DeepBiomes.riverwornCaves();

    WetCaveBiomes(WorldGenLevel level, ChunkAccess chunk) {
        this.level = level;
        this.chunk = chunk;
        this.seed = level.getSeed();
        minX = chunk.getPos().getMinBlockX();
        minZ = chunk.getPos().getMinBlockZ();
    }

    /** Whether any cell of the chunk between two heights has one of the looks. */
    boolean any(int low, int high) {
        for (int y = low & ~3; y <= high; y += 4) for (int z = 0; z < 16; z += 4) for (int x = 0; x < 16; x += 4)
            if (kind(chunk.getNoiseBiome(minX + x >> 2, y >> 2, minZ + z >> 2)) != WetCaves.Kind.NONE) return true;
        return false;
    }

    /** The look of the cell a block lies in, in the chunk or beside it. */
    WetCaves.Kind at(int x, int y, int z) {
        boolean own = x >= minX && x < minX + 16 && z >= minZ && z < minZ + 16;
        return kind(own ? chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2) : level.getNoiseBiome(x >> 2, y >> 2, z >> 2));
    }

    /** The same read one or two blocks off, in the chunk, so that a look ends raggedly: exactly as the caves' floors are laid ({@code DeepSurfaceRules}). */
    WetCaves.Kind ragged(int x, int y, int z) {
        long h = Hashing.mix(seed, x, y, z);
        int bx = Math.max(minX, Math.min(minX + 15, x + (int) (h & 3) - 1)), bz = Math.max(minZ, Math.min(minZ + 15, z + (int) (h >>> 4 & 3) - 1));
        return kind(chunk.getNoiseBiome(bx >> 2, y + (int) (h >>> 2 & 3) - 1 >> 2, bz >> 2));
    }

    private WetCaves.Kind kind(Holder<Biome> b) {
        return b == null ? WetCaves.Kind.NONE : b == bog ? WetCaves.Kind.BOG : b == river ? WetCaves.Kind.RIVER : WetCaves.Kind.NONE;
    }
}
