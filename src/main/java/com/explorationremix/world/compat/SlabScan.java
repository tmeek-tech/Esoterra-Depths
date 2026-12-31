package com.explorationremix.world.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Where Terrain Slabs may lay a slab in a new chunk, found without asking the world about every block of it (0.49.6).
 *
 * <p>Terrain Slabs (4.1.2) looks for the steps of floors and ceilings by going down every column of a chunk from the
 * ground to the world's floor, and asks the world for three blocks at each. A deep world is nearly three times as tall as
 * the game's own, so that was 200,000 places a chunk, and a third of all the work of Distant Horizons' far land. But a
 * bottom slab goes only into an open block with open space over it and a block that has a slab under it, a top slab only in
 * place of a whole block with a block that has a slab over it and none that is whole under it. So the columns are read
 * straight from the chunk here, and Terrain Slabs is asked, as before and in the same order, only about the few hundred
 * places where that is so. It lays the same slabs.
 */
public final class SlabScan {
    /** The version of Terrain Slabs whose rules {@link #look} was read from; any other keeps its own way. */
    public static final String VERSION = "4.1.2-beta";

    private static final SlabScan TERRAIN_SLABS = new SlabScan(b -> TerrainSlabsCompat.slabFor(b) != null);

    /** What a block state is to Terrain Slabs. OPEN: a bottom slab may go in its place; CLEAR: nothing in it to bump into. */
    private static final int KNOWN = 1, OPEN = 2, CLEAR = 4, WHOLE = 8, HAS_SLAB = 16;

    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), OUTSIDE = Blocks.VOID_AIR.defaultBlockState();

    private final Predicate<Block> hasSlab;
    /** What each block state is, by the game's number for it, filled in as they are met (every thread finds the same). */
    private volatile byte[] kinds = new byte[0];

    SlabScan(Predicate<Block> hasSlab) { this.hasSlab = hasSlab; }

    /** Terrain Slabs' {@code FeatureUtil.forEachChunkBlock} for its {@code SlabFeature}, without the places it always passes over. */
    public static void run(LevelAccessor level, ChunkAccess chunk, Heightmap.Types ground, int around, BiConsumer<BlockPos, Integer> ask) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ(), floor = level.getMinBuildHeight();
        for (int x = x0 - around; x < x0 + 16 + around; x++)
            for (int z = z0 - around; z < z0 + 16 + around; z++) {
                boolean here = x >> 4 == x0 >> 4 && z >> 4 == z0 >> 4;
                TERRAIN_SLABS.column(here ? chunk : level.getChunk(x >> 4, z >> 4), x, z, level.getHeight(ground, x, z), floor, ask);
            }
    }

    /** One column from {@code top} down to the world's floor. */
    void column(ChunkAccess chunk, int x, int z, int top, int floor, BiConsumer<BlockPos, Integer> ask) {
        BlockState here = at(chunk, x, top, z);
        int over = kind(at(chunk, x, top + 1, z)), kind = kind(here), air = kind(AIR);
        for (int y = top; y >= floor; y--) {
            // in the air: on down over the sections that hold nothing else, to the foot of the last
            if (over == air && kind == air && (y & 15) == 0 && y <= chunk.getMaxBuildHeight())
                while (y - 16 >= floor && chunk.getSection(chunk.getSectionIndex(y - 16)).hasOnlyAir()) y -= 16;
            BlockState under = at(chunk, x, y - 1, z);
            int next = under == here ? kind : kind(under);
            if (asks(over, kind, next)) ask.accept(new BlockPos(x, y, z), top);
            over = kind;
            here = under;
            kind = next;
        }
    }

    /** Whether Terrain Slabs could lay a slab in a block, by what it and the blocks over and under it are. */
    private static boolean asks(int over, int here, int under) {
        return (here & OPEN) != 0 && (over & CLEAR) != 0 && (under & HAS_SLAB) != 0
                || (here & WHOLE) != 0 && (under & WHOLE) == 0 && (over & HAS_SLAB) != 0;
    }

    private static BlockState at(ChunkAccess chunk, int x, int y, int z) {
        if (y < chunk.getMinBuildHeight() || y >= chunk.getMaxBuildHeight()) return OUTSIDE;
        LevelChunkSection s = chunk.getSection(chunk.getSectionIndex(y));
        return s.hasOnlyAir() ? AIR : s.getBlockState(x & 15, y & 15, z & 15);
    }

    private int kind(BlockState s) {
        int id = Block.BLOCK_STATE_REGISTRY.getId(s);
        if (id < 0) return look(s);
        byte[] known = kinds;
        if (id >= known.length) kinds = known = new byte[Math.max(id + 1, Block.BLOCK_STATE_REGISTRY.size())];
        int k = known[id];
        if (k == 0) known[id] = (byte) (k = look(s));
        return k;
    }

    /** As its {@code SlabFeature.isPosUpDownValid} and {@code shouldPlaceTopSlab} judge a block. */
    private int look(BlockState s) {
        boolean clear = s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        return KNOWN | (clear ? CLEAR | OPEN : 0) | (s.getBlock() instanceof SlabBlock ? OPEN : 0)
                | (s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? WHOLE : 0) | (hasSlab.test(s.getBlock()) ? HAS_SLAB : 0);
    }
}
