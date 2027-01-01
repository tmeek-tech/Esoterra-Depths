package com.explorationremix.world.feature;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.SectionReader;
import com.explorationremix.world.terrain.CavePools;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.FluidState;

/**
 * What is rock, water and air in a chunk and the eight round it, as rows of bits ({@link CavePools}): which floor would hold a
 * pool, or what may grow on a wall, is then asked of a whole row at once (0.49.3). Bit {@code x + PAD} of a row is the block
 * at {@code x}, counted from the chunk's corner.
 *
 * <p>A chunk beside this one may be finished. Its plants and the half steps Terrain Slabs laid on its floors count as the open
 * space they stand in, the half steps of its ceilings as the rock they were, and the ice on its pools as their water, so that
 * a cave reads the same whichever of its chunks is made first.
 */
final class CaveRows {
    static final int PAD = CavePools.PAD, WIDE = CavePools.WIDE;
    /** The bits of the chunk's own blocks. */
    static final long OWN = 0xFFFFL << PAD;

    private static final byte OPEN = 0, AIR = 1, ROCK = 2, WATER = 3, ODD = 4;

    final int low, high;
    /** Full blocks, still water, air, and what is none of it and no pool may cover. */
    final long[] rock, water, air, odd;

    CaveRows(WetCaveBiomes chunks, int low, int high) {
        this.low = low;
        this.high = high;
        rock = CavePools.rows(low, high);
        water = CavePools.rows(low, high);
        air = CavePools.rows(low, high);
        odd = CavePools.rows(low, high);
        SectionReader reader = SectionReader.get();
        byte[] kinds = new byte[SectionReader.SIZE];
        for (int cz = 0; cz < 3; cz++) for (int cx = 0; cx < 3; cx++) {
            ChunkAccess chunk = chunks.chunk(cx, cz);
            for (int from = low; from <= high; from = (from >> 4 << 4) + 16) {
                int all = reader.read(chunk.getSection(chunk.getSectionIndex(from)), CaveRows::kind, kinds), to = Math.min(high, from | 15);
                for (int y = from; y <= to; y++) for (int z = 0; z < 16; z++) {
                    int i = (y - low) * WIDE + 16 * cz + z;
                    if (all != SectionReader.MIXED) {
                        add(i, all, 0xFFFFL << 16 * cx);
                        continue;
                    }
                    for (int x = 0, at = (y & 15) << 8 | z << 4; x < 16; x++) add(i, kinds[at | x], 1L << 16 * cx + x);
                }
            }
        }
    }

    private void add(int row, int kind, long bits) {
        switch (kind) {
            case AIR -> air[row] |= bits;
            case ROCK -> rock[row] |= bits;
            case WATER -> water[row] |= bits;
            case ODD -> odd[row] |= bits;
            default -> {}
        }
    }

    private static byte kind(BlockState s) {
        if (s.isAir()) return AIR;
        Direction step = TerrainSlabsCompat.stepOf(s);
        if (step == Direction.UP) return ROCK;
        FluidState f = s.getFluidState();
        if (!f.isEmpty()) return f.is(FluidTags.WATER) && f.isSource() ? WATER : ODD;
        if (s.is(Blocks.ICE)) return WATER;
        if (solid(s)) return ROCK;
        return step == null && (s.hasBlockEntity() || s.is(BlockTags.RAILS) || s.is(BlockTags.FENCES) || s.is(Blocks.COBWEB)) ? ODD : OPEN;
    }

    /** Whether a block fills its space, or did before Terrain Slabs made a ceiling's half step of it. */
    static boolean solid(BlockState s) { return s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) || TerrainSlabsCompat.stepOf(s) == Direction.UP; }

    /** The row at a height and a depth counted from the chunk's corner. */
    int row(int y, int z) { return (y - low) * WIDE + z + PAD; }
}
