package com.explorationremix.world.compat;

import com.explorationremix.world.gen.SectionReader;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Where Terrain Slabs may lay a slab in a new chunk, found without asking the world about every block of it (0.49.6).
 *
 * <p>Terrain Slabs (4.1.2) looks for the steps of floors and ceilings by going down every column of a chunk from the
 * ground to the world's floor, and asks the world for three blocks at each. A deep world is nearly three times as tall as
 * the game's own, so that was 200,000 places a chunk, and a third of all the work of Distant Horizons' far land. But a
 * bottom slab goes only into an open block with open space over it and a block that has a slab under it, a top slab only in
 * place of a whole block with a block that has a slab over it and none that is whole under it, and either only at a step:
 * where the floor or the ceiling goes on a block higher or lower beside it.
 *
 * <p>So the chunk and the two columns round it are read here into rows of bits ({@link SectionReader}, 0.51.0), a whole row
 * of blocks is asked at once whether it has such a place, and Terrain Slabs is asked, as before and in the same order, only
 * about those. (Until 0.50.9 it was asked about every floor and ceiling, thousands of them flat.) It lays the same slabs.
 */
public final class SlabScan {
    /** The version of Terrain Slabs whose rules {@link #look} and {@link #steps} were read from; any other keeps its own way. */
    public static final String VERSION = "4.1.2-beta";

    private static final SlabScan TERRAIN_SLABS = new SlabScan(b -> TerrainSlabsCompat.slabFor(b) != null);

    /** What a block state is to Terrain Slabs. CLEAR: nothing in it to bump into; SLAB: a slab already; WHOLE: a full block; HAS_SLAB: it has one of its own. */
    private static final int CLEAR = 1, SLAB = 2, WHOLE = 4, HAS_SLAB = 8, KNOWN = 16;
    /** By a block's four answers: each as the lowest bit of a row of 16 blocks of its own, the four rows in one number. */
    private static final long[] LANES = new long[16];
    static {
        for (int k = 0; k < 16; k++) for (int b = 0; b < 4; b++) if ((k >> b & 1) != 0) LANES[k] |= 1L << 16 * b;
    }

    private final Predicate<Block> hasSlab;
    /** What each block state is, by the game's number for it, filled in as they are met (every thread finds the same). */
    private volatile byte[] kinds = new byte[0];

    SlabScan(Predicate<Block> hasSlab) { this.hasSlab = hasSlab; }

    /** Terrain Slabs' {@code FeatureUtil.forEachChunkBlock} for its {@code SlabFeature}, without the places it always passes over. */
    public static void run(LevelAccessor level, ChunkAccess chunk, Heightmap.Types ground, int around, BiConsumer<BlockPos, Integer> ask) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), wide = 16 + 2 * around;
        int[] tops = new int[wide * wide];
        for (int i = 0, x = x0 - around; x < x0 + 16 + around; x++)
            for (int z = z0 - around; z < z0 + 16 + around; z++) tops[i++] = level.getHeight(ground, x, z);
        ChunkAccess[] nine = new ChunkAccess[9];
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++)
                nine[(dz + 1) * 3 + dx + 1] = dx == 0 && dz == 0 ? chunk : level.getChunk(chunk.getPos().x + dx, chunk.getPos().z + dz);
        TERRAIN_SLABS.steps(nine, tops, around, level.getMinBuildHeight(), ask);
    }

    /**
     * Asks about every place Terrain Slabs may lay a slab in, in the columns of a chunk and {@code around} blocks round it:
     * by x, then z, then from the top of each column ({@code tops}) down to {@code floor}. {@code nine} are the chunk and
     * those round it, by z and then x.
     */
    void steps(ChunkAccess[] nine, int[] tops, int around, int floor, BiConsumer<BlockPos, Integer> ask) {
        Rows rows = new Rows(nine, around + 1);
        int highest = Integer.MIN_VALUE, wide = 16 + 2 * around, mask = (1 << wide) - 1;
        for (int t : tops) highest = Math.max(highest, t);
        // the places found, each a number that sorts them as they are asked about
        int[] found = new int[256];
        int n = 0;
        int from = Math.min(highest, rows.high);
        for (int y = from; y >= floor; y--) {
            int at = rows.at(y) + 1;
            for (int z = 0; z < wide; z++) {
                for (int may = rows.places(at + z) & mask; may != 0; may &= may - 1) {
                    int x = Integer.numberOfTrailingZeros(may);
                    if (y > tops[x * wide + z]) continue;
                    if (n == found.length) found = Arrays.copyOf(found, 2 * n);
                    found[n++] = (x * wide + z) << 16 | from - y;
                }
            }
        }
        Arrays.sort(found, 0, n);
        int x0 = nine[4].getPos().getMinBlockX() - around, z0 = nine[4].getPos().getMinBlockZ() - around;
        for (int i = 0; i < n; i++) {
            int c = found[i] >> 16;
            ask.accept(new BlockPos(x0 + c / wide, from - (found[i] & 0xFFFF), z0 + c % wide), tops[c]);
        }
    }

    private int kind(BlockState s) {
        int id = Block.BLOCK_STATE_REGISTRY.getId(s);
        if (id < 0) return look(s) & ~KNOWN;
        byte[] known = kinds;
        if (id >= known.length) kinds = known = new byte[Math.max(id + 1, Block.BLOCK_STATE_REGISTRY.size())];
        int k = known[id];
        if (k == 0) known[id] = (byte) (k = look(s));
        return k & ~KNOWN;
    }

    /** As its {@code SlabFeature.isPosUpDownValid} and {@code shouldPlaceTopSlab} judge a block. */
    private int look(BlockState s) {
        return KNOWN | (s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() ? CLEAR : 0) | (s.getBlock() instanceof SlabBlock ? SLAB : 0)
                | (s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? WHOLE : 0) | (hasSlab.test(s.getBlock()) ? HAS_SLAB : 0);
    }

    /**
     * What the blocks of a chunk and some round it are to Terrain Slabs, a row along x as the bits of a number; under the
     * world and over it there is only air.
     */
    private final class Rows {
        /** The blocks read round the chunk, a row's length, and the rows of one height. */
        final int pad, wide, low, high;
        final int[] clear, slab, whole, has;

        Rows(ChunkAccess[] nine, int pad) {
            this.pad = pad;
            wide = 16 + 2 * pad;
            ChunkAccess chunk = nine[4];
            low = chunk.getMinBuildHeight();
            high = chunk.getMaxBuildHeight();
            int n = (high - low + 3) * wide;
            clear = new int[n];
            slab = new int[n];
            whole = new int[n];
            has = new int[n];
            // a row of air under the world, two over it
            for (int i : new int[]{low - 1, high, high + 1}) Arrays.fill(clear, at(i), at(i) + wide, (1 << wide) - 1);
            SectionReader reader = SectionReader.get();
            byte[] own = new byte[SectionReader.SIZE];
            int[] shared = new int[2];                                      // what all of a section's blocks are, and what any is
            SectionReader.Kinds kinds = s -> {
                int k = kind(s);
                shared[0] &= k;
                shared[1] |= k;
                return k;
            };
            for (int s = 0; s < chunk.getSectionsCount(); s++)
                for (int c = 0; c < 9; c++) {
                    int dx = c % 3 - 1, dz = c / 3 - 1;
                    int xa = dx < 0 ? 16 - pad : 0, xb = dx > 0 ? pad : 16, za = dz < 0 ? 16 - pad : 0, zb = dz > 0 ? pad : 16;
                    LevelChunkSection section = nine[c].getSection(s);
                    shared[0] = ~0;
                    shared[1] = 0;
                    int all = reader.list(section, kinds);
                    boolean mixed = all == SectionReader.MIXED;
                    // in rock through and through a slab can lie only in the first row or the last, or over or under it: which
                    // of its blocks have a slab of their own is asked of the rows that touch those
                    boolean rock = mixed && (shared[0] & WHOLE) != 0 && (shared[1] & SLAB) == 0, read = mixed && !rock && c == 4;
                    if (read) reader.readListed(own);
                    int row = at(low + s * 16) + (za + 16 * dz + pad), shift = 16 * dx + pad;
                    long across = (1L << xb) - (1L << xa), same = rock ? LANES[WHOLE] * across : mixed ? 0 : LANES[all] * across;
                    for (int y = 0; y < 16; y++, row += wide)
                        for (int z = za; z < zb; z++) {
                            long lanes = same;
                            if (mixed && (!rock || y < 2 || y == 15)) {
                                int i = y << 8 | z << 4;
                                if (read) for (int x = 0; x < 16; x++) lanes |= LANES[own[i | x]] << x;
                                else for (int x = xa; x < xb; x++) lanes |= LANES[reader.kindAt(i | x)] << x;
                            }
                            int r = row + z - za;
                            clear[r] |= shift(lanes, shift);
                            slab[r] |= shift(lanes >>> 16, shift);
                            whole[r] |= shift(lanes >>> 32, shift);
                            has[r] |= shift(lanes >>> 48, shift);
                        }
                }
        }

        private static int shift(long lane, int by) {
            int bits = (int) lane & 0xFFFF;
            return by >= 0 ? bits << by : bits >>> -by;
        }

        /** Where the rows of a height begin. */
        int at(int y) { return (y - low + 1) * wide; }

        /**
         * The blocks of a row that Terrain Slabs may lay a slab in, from the second column that was read on. Its own rules,
         * {@code isPosUpDownValid} and {@code validSurroundingBottom} for a bottom slab, {@code shouldPlaceTopSlab} and
         * {@code validSurroundingTop} for a top slab, but for what they ask of lava, water, powder snow and the biome.
         */
        int places(int r) {
            int up = r + wide, down = r - wide;
            int bottom = (clear[r] | slab[r]) & clear[up] & has[down], top = whole[r] & ~whole[down] & has[up];
            if ((bottom | top) == 0) return 0;
            int found = 0;
            if (bottom != 0) {
                // beside it a block to bump into with nothing over it, and across from that one under its own floor's height
                int step = ~clear[r] & ~slab[r] & clear[up], foot = ~clear[down] & ~slab[down];
                int north = ~clear[r - 1] & ~slab[r - 1] & clear[up - 1], south = ~clear[r + 1] & ~slab[r + 1] & clear[up + 1];
                int footNorth = ~clear[down - 1] & ~slab[down - 1], footSouth = ~clear[down + 1] & ~slab[down + 1];
                found = bottom & (step << 1 & foot >>> 1 | step >>> 1 & foot << 1 | north & footSouth | south & footNorth);
            }
            if (top != 0) {
                int edge = (whole[r] | slab[r]) & ~whole[down], gap = whole[up] & ~whole[r] & ~slab[r];
                int north = (whole[r - 1] | slab[r - 1]) & ~whole[down - 1], south = (whole[r + 1] | slab[r + 1]) & ~whole[down + 1];
                int gapNorth = whole[up - 1] & ~whole[r - 1] & ~slab[r - 1], gapSouth = whole[up + 1] & ~whole[r + 1] & ~slab[r + 1];
                found |= top & (edge << 1 & gap >>> 1 | edge >>> 1 & gap << 1 | north & gapSouth | south & gapNorth);
            }
            return found >>> 1;
        }
    }
}
