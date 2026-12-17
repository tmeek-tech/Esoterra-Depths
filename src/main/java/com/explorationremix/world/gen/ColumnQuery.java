package com.explorationremix.world.gen;

import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/**
 * A search down one column of noise that keeps no column: {@code NoiseBasedChunkGenerator.iterateNoiseColumn} with a
 * block to stop at and nothing to fill, such as Alex's Mobs' search for a pupfish pond, which looks for water down 40
 * far columns as a world starts. Where the block it looks for is none the noise can put in the Deep Gardens' rows, or
 * in the vents' throats under them ({@link #passes}), the search reads those rows as plain deepslate and the throats as
 * the rock round them: it passes them either way and finds the same block, without the vent decisions and block tiles
 * round each column (seconds of work per column in ground not visited yet: the 40 columns of that pupfish search held
 * the server up for 65 s, 0.39.5). Searches for any other block (the heightmaps' probes stop at rock), real chunks and
 * base columns (which keep their blocks) read the layer as it is.
 *
 * <p>The search is told apart by its noise chunk, the one {@code iterateNoiseColumn} makes for it: the density and the
 * aquifer are asked through it, and no chunk the game generates ever uses that one, so a search that ends by an error
 * leaves nothing behind that could change a chunk.
 */
public final class ColumnQuery {
    private static final ThreadLocal<Boolean> ASKING = new ThreadLocal<>();
    private static final ThreadLocal<Object> CHUNK = new ThreadLocal<>();

    /** The last search's block test and default block, and whether it passes (the game's tests are mostly constants). */
    private record Verdict(Predicate<BlockState> stop, BlockState base, boolean passes) {}
    private static volatile Verdict last;

    private ColumnQuery() {}

    /**
     * Whether a search for the first block {@code stop} accepts finds the same block with the Deep Gardens read as
     * rock: it accepts none of the blocks the noise can put, either way, in the rows read differently (the Gardens' own
     * blocks and their rock; in the throats under them air and lava, and the rock round them: each deep rock, or the
     * generator's default block where the aquifer leaves the block to it). Then both searches pass those rows, and read
     * the same blocks above and below them. Alex's Mobs' water search passes; a heightmap's probe does not.
     */
    public static boolean passes(Predicate<BlockState> stop, BlockState defaultBlock) {
        Verdict v = last;
        if (v != null && v.stop == stop && v.base == defaultBlock) return v.passes;
        boolean p = acceptsNone(stop, defaultBlock);
        last = new Verdict(stop, defaultBlock, p);
        return p;
    }

    private static boolean acceptsNone(Predicate<BlockState> stop, BlockState defaultBlock) {
        List<BlockState> gardens = GardensBlocks.palette();
        if (gardens.isEmpty()) return false;            // not resolved yet: read the layer as it is
        if (stop.test(GardensBlocks.rock()) || stop.test(DeepMaterials.AIR) || stop.test(DeepMaterials.CAVE_AIR)
                || stop.test(DeepMaterials.LAVA) || (defaultBlock != null && stop.test(defaultBlock))) return false;
        for (BlockState s : gardens) if (stop.test(s)) return false;
        boolean[] any = new boolean[1];
        DeepMaterials.forEachRock(s -> any[0] |= stop.test(s));
        return !any[0];
    }

    /** At a column search's start: whether it is one that keeps no column and may read the Gardens as rock. */
    public static void begin(boolean keepsNoColumn) {
        ASKING.set(keepsNoColumn);
        CHUNK.remove();
    }

    /** The search's own noise chunk, as it is made. */
    public static void bind(Object noiseChunk) {
        if (Boolean.TRUE.equals(ASKING.get())) CHUNK.set(noiseChunk);
    }

    /** At the search's end. */
    public static void end() {
        ASKING.remove();
        CHUNK.remove();
    }

    /** This thread's searching noise chunk, or null (look once, then compare contexts with {@code ==}). */
    public static Object current() { return CHUNK.get(); }

    /** Whether a density or aquifer context is a column search's that keeps no column. */
    public static boolean asking(Object ctx) {
        Object c = CHUNK.get();
        return c != null && c == ctx;
    }
}
