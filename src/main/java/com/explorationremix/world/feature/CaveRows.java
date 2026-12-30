package com.explorationremix.world.feature;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * What is rock, air and water in a chunk and {@value #PAD} blocks round it, as rows of bits: which rock shows in a cave, or
 * which floor would hold a pool, is then asked of a whole row at once (0.49.3). Bit {@code x + PAD} of a row is the block at
 * {@code x}, counted from the chunk's corner.
 *
 * <p>Terrain Slabs has laid its half steps by then. They count as what was there before them, so that a cave reads the same
 * whether the chunk beside it has its slabs yet or not: a step's foot on a floor is open (and kept in {@link #steps}), the
 * lowest block of a step in a ceiling is rock.
 */
final class CaveRows {
    static final int PAD = 2, WIDE = 16 + 2 * PAD, ALL = (1 << WIDE) - 1;
    /** The bits of the chunk's own blocks. */
    static final int OWN = 0xFFFF << PAD;

    final int low, high, minX, minZ;
    final int[] rock, air, water, steps;

    CaveRows(WorldGenLevel level, ChunkPos cp, int low, int high) {
        this.low = low;
        this.high = high;
        minX = cp.getMinBlockX();
        minZ = cp.getMinBlockZ();
        int n = (high - low + 1) * WIDE;
        rock = new int[n];
        air = new int[n];
        water = new int[n];
        steps = new int[n];
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            ChunkAccess chunk = level.getChunk(cp.x + dx, cp.z + dz);
            int x0 = dx < 0 ? 16 - PAD : 0, x1 = dx > 0 ? PAD - 1 : 15, z0 = dz < 0 ? 16 - PAD : 0, z1 = dz > 0 ? PAD - 1 : 15;
            for (int from = low; from <= high; from = (from >> 4 << 4) + 16) {
                int to = Math.min(high, from | 15);
                LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(from));
                if (section.hasOnlyAir()) {
                    int bits = ((1 << x1 - x0 + 1) - 1) << x0 + 16 * dx + PAD;
                    for (int y = from; y <= to; y++) for (int z = z0; z <= z1; z++) air[row(y, z + 16 * dz)] |= bits;
                    continue;
                }
                for (int y = from; y <= to; y++) for (int z = z0; z <= z1; z++) {
                    int i = row(y, z + 16 * dz), r = 0, a = 0, w = 0, foot = 0;
                    for (int x = x0; x <= x1; x++) {
                        BlockState s = section.getBlockState(x, y & 15, z);
                        int bit = 1 << x + 16 * dx + PAD;
                        if (s.isAir()) a |= bit;
                        else if (s.isSolidRender(EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) r |= bit;
                        else {
                            Direction on = TerrainSlabsCompat.stepOf(s);
                            if (on == Direction.UP) {
                                r |= bit;
                                continue;
                            }
                            if (s.getFluidState().is(FluidTags.WATER)) w |= bit;
                            else if (on == Direction.DOWN) a |= bit;
                            if (on == Direction.DOWN) foot |= bit;
                        }
                    }
                    rock[i] |= r;
                    air[i] |= a;
                    water[i] |= w;
                    steps[i] |= foot;
                }
            }
        }
    }

    /** The row at a height and a depth counted from the chunk's corner. */
    int row(int y, int z) { return (y - low) * WIDE + z + PAD; }

    /** The bits of a row whose own block and both neighbours in it are set. */
    static int whole(int r) { return r & r << 1 & r >> 1; }

    /** The bits of a row that are set or lie beside one that is. */
    static int spread(int r) { return (r | r << 1 | r >> 1) & ALL; }
}
