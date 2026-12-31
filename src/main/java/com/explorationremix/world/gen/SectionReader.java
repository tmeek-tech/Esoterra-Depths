package com.explorationremix.world.gen;

import com.explorationremix.mixin.accessor.PalettedContainerAccessor;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.Arrays;
import java.util.function.Function;

/**
 * Reads what the 4,096 blocks of a chunk's section are, all at once (0.51.0). A section keeps a short list of the block
 * states in it and each block's number in that list, so whatever is wanted of its blocks is asked once per state, and the
 * blocks themselves are only numbers to look up. Asked one by one, as a world is asked for a block, each costs the search
 * for its chunk, its section and its state, and a deep world's chunk has 280,000 of them.
 *
 * <p>One to a thread ({@link #get}): what {@link #read} filled in holds until that thread's next.
 */
public final class SectionReader {
    /** What a caller makes of a block state: a small number, from 0 to 127. */
    @FunctionalInterface
    public interface Kinds { int of(BlockState state); }

    /** The blocks of a section, and the place of the one at (x, y, z) in it: {@code y << 8 | z << 4 | x}. */
    public static final int SIZE = 4096;
    /** {@link #read}'s answer for a section whose blocks are not all of one kind. */
    public static final int MIXED = -1;

    /** Where a section keeps its blocks; a test, which has no mixins, finds that its own way. */
    static Function<PalettedContainer<BlockState>, PalettedContainer.Data<?>> kept = blocks -> ((PalettedContainerAccessor) blocks).er$data();

    private static final ThreadLocal<SectionReader> READERS = ThreadLocal.withInitial(SectionReader::new);

    private final int[] numbers = new int[SIZE];
    private BitStorage blocks;
    private byte[] kindOf = new byte[256];

    private SectionReader() {}

    public static SectionReader get() { return READERS.get(); }

    /**
     * What the blocks of a section are by {@code kinds}: the one kind they all are (nothing is written then), or
     * {@link #MIXED} with each block's own in {@code out}.
     */
    public int read(LevelChunkSection section, Kinds kinds, byte[] out) {
        int all = list(section, kinds);
        if (all == MIXED) readListed(out);
        return all;
    }

    /** Each block's own kind in the section last listed, for a caller that looked at the kinds in it first ({@link #list}). */
    public void readListed(byte[] out) {
        blocks.unpack(numbers);
        int[] n = numbers;
        byte[] k = kindOf;
        for (int i = 0; i < SIZE; i++) out[i] = k[n[i]];
    }

    /**
     * As {@link #read}, but laid out column by column: the block at (x, y, z) of the section goes to
     * {@code out[(x << 4 | z) * rows + from + y]}. A section of one kind is filled in too.
     */
    public void readColumns(LevelChunkSection section, Kinds kinds, byte[] out, int rows, int from) {
        int all = list(section, kinds);
        if (all != MIXED) {
            fillColumns((byte) all, out, rows, from);
            return;
        }
        blocks.unpack(numbers);
        int[] n = numbers;
        byte[] k = kindOf;
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                int to = (x << 4 | z) * rows + from;
                for (int y = 0, i = z << 4 | x; y < 16; y++, i += 256) out[to + y] = k[n[i]];
            }
    }

    /** {@link #readColumns} for a section that is all of one kind. */
    public static void fillColumns(byte kind, byte[] out, int rows, int from) {
        for (int c = 0; c < 256; c++) Arrays.fill(out, c * rows + from, c * rows + from + 16, kind);
    }

    /**
     * As {@link #read} where only some blocks are wanted: the one kind the section's blocks all are, or {@link #MIXED},
     * and then {@link #kindAt} tells any of them.
     */
    @SuppressWarnings("unchecked")
    public int list(LevelChunkSection section, Kinds kinds) {
        PalettedContainer.Data<BlockState> data = (PalettedContainer.Data<BlockState>) kept.apply(section.getStates());
        Palette<BlockState> states = data.palette();
        blocks = data.storage();
        int size = states.getSize();
        if (size > kindOf.length) kindOf = new byte[Math.max(size, 2 * kindOf.length)];
        // past 256 states a section keeps no list but the game's own numbers, and only those in it are asked about
        if (size > SIZE) {
            blocks.unpack(numbers);
            for (int number : numbers) kindOf[number] = (byte) kinds.of(states.valueFor(number));
            return MIXED;
        }
        int first = kinds.of(states.valueFor(0));
        boolean same = true;
        kindOf[0] = (byte) first;
        for (int i = 1; i < size; i++) {
            int k = kinds.of(states.valueFor(i));
            kindOf[i] = (byte) k;
            same &= k == first;
        }
        return same ? first : MIXED;
    }

    /** What the block at a place of the section last listed or read is, where that is {@link #MIXED}. */
    public int kindAt(int place) { return kindOf[blocks.get(place)]; }
}
