package com.explorationremix.world.gen;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * A column of rough far land on which something is built, or whose ground was moved for that ({@link FarBuildings}, 0.50.9), made anew from the
 * column as it was: from the world's bottom up the land, the water or ice on it, and over those by turns air and what grows there.
 */
public final class BuiltColumn {
    /** One block from a height up to before another, both told from the world's bottom; null for air. */
    public record Slab(int from, int to, @Nullable BlockState block, int light) {}

    /** The light of the sky in the open, and under a roof or a crown. */
    private static final int OPEN = 15, SHADE = FarTrees.SHADE;

    private final List<Slab> was;
    /** Where the water begins among its slabs, and where what is over that does. */
    private final int water, over;

    public BuiltColumn(List<Slab> was) {
        this.was = was;
        int n = 0;
        while (n < was.size() && isLand(was.get(n).block)) n++;
        water = n;
        while (n < was.size() && isWater(was.get(n).block)) n++;
        over = n;
    }

    private static boolean isLand(@Nullable BlockState b) { return b != null && !isWater(b) && !b.is(BlockTags.LOGS) && !(b.getBlock() instanceof LeavesBlock); }

    private static boolean isWater(@Nullable BlockState b) { return b != null && (b.is(Blocks.WATER) || b.is(Blocks.ICE)); }

    /** Where its first free block over the ground is; 0 where there is none. */
    public int ground() { return water == 0 ? 0 : was.get(water - 1).to; }

    /** Whether a trunk stands on it, and whether it holds leaves at all. */
    public boolean hasTrunk() { return was.stream().skip(over).anyMatch(s -> s.block != null && s.block.is(BlockTags.LOGS)); }

    public boolean hasLeaves() { return was.stream().skip(over).anyMatch(s -> s.block != null && s.block.getBlock() instanceof LeavesBlock); }

    /**
     * The column with what is built on it.
     *
     * @param ground where its first free block over the ground is now
     * @param sea    where the first one over the sea is
     * @param land   what tops land that has come out of the water, or gone under it
     * @param laid   what a building laid on the ground, null for nothing
     * @param runs   the building's blocks from the lowest up ({@link FarBuildings#from}), told from the height {@code bottom}
     * @param trees  whether what grows there stays
     */
    public List<Slab> with(int ground, int sea, BlockState land, @Nullable BlockState laid, long[] runs, int bottom, boolean trees) {
        List<Slab> now = new ArrayList<>();
        BlockState own = was.get(water - 1).block;
        boolean wet = ground < sea, wasWet = over > water, snowy = !wasWet && own.is(Blocks.SNOW_BLOCK);
        // the paths of a snowy village lie under its snow
        now.add(new Slab(0, ground, wet != wasWet ? land : wet || laid == null || snowy ? own : laid, wet ? Math.max(0, OPEN - (sea - ground)) : OPEN));
        if (wet) {
            boolean ice = wasWet ? was.get(over - 1).block.is(Blocks.ICE) : snowy;
            if (ice && sea - ground > 1) now.add(new Slab(ground, sea - 1, Blocks.WATER.defaultBlockState(), OPEN - 1));
            now.add(new Slab(ice ? sea - 1 : ground, sea, (ice ? Blocks.ICE : Blocks.WATER).defaultBlockState(), OPEN));
        }
        int foot = top(now);
        for (long run : runs) lay(now, FarBuildings.from(run) - bottom, FarBuildings.to(run) - bottom, FarBuildings.block(run), SHADE);
        if (top(now) > foot && snowy && !wet) lay(now, top(now), top(now) + 1, Blocks.SNOW_BLOCK.defaultBlockState(), OPEN);
        if (trees)
            for (int k = over, by = ground - ground(); k < was.size() - 1; k++) {
                Slab s = was.get(k);
                if (s.block != null) lay(now, s.from + by, s.to + by, s.block, k > over && was.get(k - 1).block == null ? was.get(k - 1).light : OPEN);
            }
        now.add(new Slab(top(now), Math.max(top(now) + 1, was.get(was.size() - 1).to), null, OPEN));
        return now;
    }

    private static int top(List<Slab> column) { return column.get(column.size() - 1).to; }

    /** Lays as much of a block over a column as is not in it already, with air under it if it begins higher. */
    private static void lay(List<Slab> column, int from, int to, BlockState block, int lightUnder) {
        int up = top(column);
        if (to <= Math.max(from, up)) return;
        if (from > up) column.add(new Slab(up, from, null, lightUnder));
        column.add(new Slab(Math.max(from, up), to, block, OPEN));
    }
}
