package com.explorationremix.world.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** The open surfaces of a chunk's still water, for what grows and settles along its edge (0.46.3). */
final class StillWater {
    interface Surface {
        void at(int x, int y, int z);
    }

    private StillWater() {}

    /** Calls {@code surface} for every block of still water with air over it in the chunk's columns, rows lo to hi. */
    static void surfaces(WorldGenLevel level, ChunkPos cp, int lo, int hi, Surface surface) {
        ChunkAccess chunk = level.getChunk(cp.x, cp.z);
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < sections.length; i++) {
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            LevelChunkSection section = sections[i];
            if (y0 > hi || y0 + 15 < lo || section.hasOnlyAir() || !section.maybeHas(StillWater::still)) continue;
            for (int y = Math.max(0, lo - y0); y <= Math.min(15, hi - y0); y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        if (!still(section.getBlockState(x, y, z))) continue;
                        pos.set(cp.getMinBlockX() + x, y0 + y + 1, cp.getMinBlockZ() + z);
                        if (level.getBlockState(pos).isAir()) surface.at(pos.getX(), y0 + y, pos.getZ());
                    }
        }
    }

    private static boolean still(BlockState s) { return s.is(Blocks.WATER) && s.getFluidState().isSource(); }
}
