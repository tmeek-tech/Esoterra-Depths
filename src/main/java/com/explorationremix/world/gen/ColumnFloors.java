package com.explorationremix.world.gen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.Arrays;
import java.util.function.Predicate;

/**
 * The floors of a chunk's columns, for the features that go on every one of them (mixin.CountOnEveryLayerPlacementMixin).
 * The game tries some columns for their first floor, some for their second and so on until none has any left, and goes down
 * from the ground block by block each time, four hundred times a chunk. Here sixteen blocks of a column are one number, a
 * bit for each open one, so a column is gone down in as many steps as the chunk has sections (0.51.0).
 *
 * <p>Those numbers are kept from one search to the next. A feature that is laid between two may have changed blocks, so
 * each search first holds every section against the copy it was read from ({@link #begin}), whoever wrote in it and
 * however, and reads those anew that are no longer the same.
 */
public final class ColumnFloors {
    private static final int OPEN = 1, BEDROCK = 2;
    private static final long[] NONE = {};
    private static final ThreadLocal<ColumnFloors> HERE = ThreadLocal.withInitial(ColumnFloors::new);

    /** One section: its blocks as they were when it was read, and what its columns are. */
    private static final class Rows {
        /** Whether the current search has made sure of it. */
        boolean sure;
        PalettedContainer.Data<?> data;
        int states = -1;
        long[] blocks = NONE;
        /** The columns' blocks from the bottom (bit 0) up: which are open, which are bedrock. */
        final short[] open = new short[256], bedrock = new short[256];
        boolean anyBedrock;
    }

    private ChunkAccess chunk;
    private Rows[] rows = {};
    private final byte[] kinds = new byte[SectionReader.SIZE];

    private ColumnFloors() {}

    /** A search begins or ends on this thread: before the next one any block may change. */
    public static void begin() { HERE.get().chunk = null; }

    /**
     * The block over the floor with the given number of a column (0 the first under {@code top}), or
     * {@link Integer#MAX_VALUE} where it has no such floor. {@code open} tells the blocks a floor may lie under.
     */
    public static int find(ChunkAccess chunk, int x, int top, int z, int floor, int bottom, Predicate<BlockState> open) {
        ColumnFloors here = HERE.get();
        if (here.chunk != chunk) here.look(chunk);
        return here.floor((z & 15) << 4 | x & 15, top, floor, bottom, open);
    }

    private void look(ChunkAccess chunk) {
        this.chunk = chunk;
        int n = chunk.getSectionsCount();
        if (rows.length != n) {
            rows = new Rows[n];
            for (int i = 0; i < n; i++) rows[i] = new Rows();
        }
        for (Rows r : rows) r.sure = false;
    }

    private int floor(int column, int top, int floor, int bottom, Predicate<BlockState> open) {
        int low = chunk.getMinBuildHeight(), at = top - low;
        // over the world, or under it, is open air
        int over = at < 0 || at >> 4 >= rows.length || (rows(at >> 4, open).open[column] >> (at & 15) & 1) != 0 ? 1 : 0;
        for (int s = Math.min(at - 1 >> 4, rows.length - 1), end = Math.max(bottom - low, 0); s >= end >> 4; s--) {
            Rows r = rows(s, open);
            int air = r.open[column] & 0xFFFF;
            // a floor: a block that is not open, under one that is
            int floors = ~air & (air >> 1 | over << 15) & 0xFFFF;
            if (s == at - 1 >> 4) {
                int first = at - 1 & 15;                                   // the first block looked at lies in here
                floors = ~air & (air >> 1 | over << first) & (2 << first) - 1;
            }
            if (r.anyBedrock) floors &= ~r.bedrock[column];
            if (s == end >> 4) floors &= -1 << (end & 15);
            int here = Integer.bitCount(floors);
            if (floor < here) {
                for (; floor > 0; floor--) floors &= ~Integer.highestOneBit(floors);
                return low + (s << 4) + 31 - Integer.numberOfLeadingZeros(floors) + 1;
            }
            floor -= here;
            over = air & 1;
        }
        return Integer.MAX_VALUE;
    }

    /** What a section's columns are, as its blocks are now. */
    private Rows rows(int section, Predicate<BlockState> open) {
        Rows r = rows[section];
        if (r.sure) return r;
        r.sure = true;
        LevelChunkSection s = chunk.getSection(section);
        boolean air = s.hasOnlyAir();                                      // then the game doesn't look at its blocks either
        PalettedContainer.Data<?> data = air ? null : SectionReader.kept.apply(s.getStates());
        long[] blocks = air ? NONE : data.storage().getRaw();
        int states = air ? 0 : data.palette().getSize();
        if (r.data == data && r.states == states && Arrays.equals(r.blocks, blocks)) return r;
        r.data = data;
        r.states = states;
        if (r.blocks.length != blocks.length) r.blocks = new long[blocks.length];
        System.arraycopy(blocks, 0, r.blocks, 0, blocks.length);
        read(r, s, air, open);
        return r;
    }

    private void read(Rows r, LevelChunkSection section, boolean air, Predicate<BlockState> open) {
        int all = air ? OPEN : SectionReader.get().read(section, state -> open.test(state) ? OPEN : state.is(Blocks.BEDROCK) ? BEDROCK : 0, kinds);
        r.anyBedrock = false;
        Arrays.fill(r.open, all == OPEN ? (short) -1 : 0);
        Arrays.fill(r.bedrock, all == BEDROCK ? (short) -1 : 0);
        if (all != SectionReader.MIXED) {
            r.anyBedrock = all == BEDROCK;
            return;
        }
        for (int y = 0, at = 0; y < 16; y++)
            for (int column = 0; column < 256; column++, at++) {
                int kind = kinds[at];
                r.open[column] |= (short) ((kind & 1) << y);
                if (kind == BEDROCK) {
                    r.bedrock[column] |= (short) (1 << y);
                    r.anyBedrock = true;
                }
            }
    }
}
