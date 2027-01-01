package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.UpperShapes;
import com.explorationremix.world.terrain.WetCaves;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Which of the caves in a chunk and the eight round it have pools with shores (0.51.3), and what land they lie in: {@link
 * WetCaves} says where they may be, close under swamps and along rivers, and the biome stored for a block's cell which caves
 * those are. The rifts, halls and sinkholes have water of their own, and Tectonic's underground rivers, whose caves keep the
 * surface's biome, stay as they are.
 */
final class WetCaveBiomes {
    /** What the caves' ground is made of by the water, by the land over them: {@code NONE} where they have no pools. */
    enum Land { NONE, BOG, GREEN, LUSH, DRY, COLD }

    private static final Land[] LANDS = Land.values();

    private final WetCaves wet;
    private final ChunkAccess[] chunks = new ChunkAccess[9];
    private final int chunkX, chunkZ, low;
    /** Each cell's land, one more than its place in {@link #LANDS}, 0 until it is asked for. */
    private final byte[] lands;

    /** For the rows from {@code low} to {@code high}. */
    WetCaveBiomes(WorldGenLevel level, WetCaves wet, ChunkPos cp, int low, int high) {
        this.wet = wet;
        this.low = low >> 2;
        chunkX = cp.x - 1;
        chunkZ = cp.z - 1;
        for (int i = 0; i < 9; i++) chunks[i] = level.getChunk(chunkX + i % 3, chunkZ + i / 3);
        lands = new byte[((high >> 2) - this.low + 1) * 144];
    }

    /** The chunk so many chunks (0 to 2) from the corner of the nine. */
    ChunkAccess chunk(int dx, int dz) { return chunks[dz * 3 + dx]; }

    /** Whether any cell of the chunk in the middle has pools. */
    boolean any() {
        int x0 = chunkX + 1 << 4, z0 = chunkZ + 1 << 4;
        for (int i = 0; i < lands.length / 144; i++) for (int z = 0; z < 16; z += 4) for (int x = 0; x < 16; x += 4)
            if (has(x0 + x, low + i << 2, z0 + z) || has(x0 + x, (low + i << 2) + 3, z0 + z)) return true;
        return false;
    }

    boolean has(int x, int y, int z) { return at(x, y, z) != Land.NONE; }

    /** The land of the caves at a block of the nine chunks. */
    Land at(int x, int y, int z) {
        if (wet.at(x, y, z) == WetCaves.Kind.NONE) return Land.NONE;
        int qx = x >> 2, qy = y >> 2, qz = z >> 2, i = ((qy - low) * 12 + qz - (chunkZ << 2)) * 12 + qx - (chunkX << 2);
        if (lands[i] == 0) lands[i] = (byte) (1 + land(chunks[((qz >> 2) - chunkZ) * 3 + (qx >> 2) - chunkX].getNoiseBiome(qx, qy, qz), x, z).ordinal());
        return LANDS[lands[i] - 1];
    }

    private static Land land(Holder<Biome> b, int x, int z) {
        if (b == null) return Land.NONE;
        if (b == DeepBiomes.foxfireHollows()) return Land.BOG;
        if (b == DeepBiomes.paintedCaves()) return Land.DRY;
        if (b == DeepBiomes.frostGrotto() || b == DeepBiomes.area(Entrances.Area.FROZEN_ROOTVAULTS)) return Land.COLD;
        if (b == DeepBiomes.lushCaves()) return Land.LUSH;
        if (b != DeepBiomes.rootvaults() && b != DeepBiomes.riverwornCaves() && !b.is(Biomes.DRIPSTONE_CAVES)) return Land.NONE;
        UpperShapes shapes = DeepWorld.shapes();
        return shapes != null && shapes.underJungle(x, z) ? Land.LUSH : Land.GREEN;
    }
}
