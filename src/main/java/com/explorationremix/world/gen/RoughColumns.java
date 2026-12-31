package com.explorationremix.world.gen;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.function.Supplier;

/**
 * What a building's plan is told of the land while it is worked out for the rough far land ({@link FarBuildings}, 0.50.9): how high
 * the ground stands as its chunk will build it ({@link SurfaceOracle#top}), without the caves that open into it. To know those, all
 * the caves round a column have to be planned, which took nine tenths of a village's time. So the world's own noise is asked only for a
 * building near the player, and there only for the few columns next to a way into the caves.
 */
public final class RoughColumns {
    /** The land, and whether the ways into the caves are looked for. */
    private record Asked(SurfaceOracle land, boolean openings) {}

    private static final ThreadLocal<Asked> ASKED = new ThreadLocal<>();

    private RoughColumns() {}

    /**
     * Works something out on this thread, with the land told by {@code oracle}. Without {@code openings} nothing keeps off the ways into the
     * caves either: to find them round a village takes longer than all else about it.
     */
    static <T> T with(SurfaceOracle oracle, boolean openings, Supplier<T> work) {
        Asked was = ASKED.get();
        ASKED.set(new Asked(oracle, openings));
        try {
            return work.get();
        } finally {
            if (was == null) ASKED.remove();
            else ASKED.set(was);
        }
    }

    /** Whether what is planned on this thread is to be planned as if no caves opened into the land. */
    public static boolean noOpenings() {
        Asked a = ASKED.get();
        return a != null && !a.openings;
    }

    /** Where the ground ends at a column for a building planned without the openings: as the rough land has it, which costs next to nothing there. */
    public static double ground(int x, int z) { return ASKED.get().land.built(x, z) + 1; }

    /** Out to so many blocks from a way into the caves the ground may be another than the pack's own. */
    private static final double BY_AN_OPENING = 4;

    /** Whether the world's own noise is to tell a column. */
    private static boolean itself(@Nullable Asked a, int x, int z) {
        if (a == null) return true;
        UpperShapes caves = a.openings ? DeepWorld.shapes() : null;
        return caves != null && caves.openingOut(x, z) < BY_AN_OPENING;
    }

    /** The first free height over the ground or the water at a column, {@link Integer#MIN_VALUE} where the world's own noise is to tell it. */
    public static int height(int x, int z, Heightmap.Types type) {
        Asked a = ASKED.get();
        if (itself(a, x, z)) return Integer.MIN_VALUE;
        int y = a.land.top(x, z) + 1;
        return type == Heightmap.Types.OCEAN_FLOOR_WG || type == Heightmap.Types.OCEAN_FLOOR ? y : Math.max(y, a.land.seaLevel());
    }

    /** The same as a column of rock, water and air, null where the world's own noise is to tell it. */
    @Nullable
    public static NoiseColumn column(int x, int z, LevelHeightAccessor height) {
        Asked a = ASKED.get();
        if (itself(a, x, z)) return null;
        int low = height.getMinBuildHeight(), n = height.getHeight(), rock = Math.max(0, Math.min(n, a.land.top(x, z) + 1 - low)), sea = Math.max(rock, Math.min(n, a.land.seaLevel() - low));
        BlockState[] all = new BlockState[n];
        Arrays.fill(all, 0, rock, Blocks.STONE.defaultBlockState());
        Arrays.fill(all, rock, sea, Blocks.WATER.defaultBlockState());
        Arrays.fill(all, sea, n, Blocks.AIR.defaultBlockState());
        return new NoiseColumn(low, all);
    }
}
