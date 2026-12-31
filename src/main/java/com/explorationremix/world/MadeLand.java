package com.explorationremix.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;

/**
 * Whether land is there to be looked at (0.50.5). On the server the game's own {@code isLoaded} and {@code hasChunk} go by
 * what the players' view lets in, and say yes long before a chunk is made. Whoever then asks for its blocks or its biome
 * waits for it, and the whole server with them: in fast flight over new land the look for a Skein's place held a world up
 * for 39 seconds. So the mod's creatures and all that watches over them ask here, and leave land alone that is still
 * being made. Off the server's thread, on the client and while a world is generated, it is the game's own answer.
 */
public final class MadeLand {
    private MadeLand() {}

    public static boolean chunk(LevelReader level, int cx, int cz) {
        if (level instanceof ServerLevel s && s.getServer().isSameThread()) return s.getChunkSource().getChunkNow(cx, cz) != null;
        return level.hasChunk(cx, cz);
    }

    /** At a block column. */
    public static boolean at(LevelReader level, int x, int z) { return chunk(level, x >> 4, z >> 4); }

    /** At the column of a block, whatever its height. */
    public static boolean column(LevelReader level, BlockPos pos) { return chunk(level, pos.getX() >> 4, pos.getZ() >> 4); }

    /** At a block of the world. */
    public static boolean at(LevelReader level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos.getY()) && chunk(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** At every block column from one corner to the other. */
    public static boolean within(LevelReader level, int x0, int z0, int x1, int z1) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) if (!chunk(level, cx, cz)) return false;
        return true;
    }

    public static boolean within(LevelReader level, BlockPos from, BlockPos to) {
        return to.getY() >= level.getMinBuildHeight() && from.getY() < level.getMaxBuildHeight() && within(level, from.getX(), from.getZ(), to.getX(), to.getZ());
    }
}
