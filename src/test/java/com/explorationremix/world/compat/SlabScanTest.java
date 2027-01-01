package com.explorationremix.world.compat;

import com.explorationremix.world.gen.SectionReaderTest;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

/** The reading of a chunk by rows ({@link SlabScan}) asks Terrain Slabs about every place it might lay a slab in, in its order, and no other. */
class SlabScanTest {
    private static final int FLOOR = -64, HEIGHT = 192;

    @BeforeAll
    static void vanillasBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
        SectionReaderTest.withoutMixins();
    }

    private static boolean open(BlockState s) { return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(); }

    private static boolean whole(BlockState s) { return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    private static boolean slab(BlockState s) { return s.getBlock() instanceof SlabBlock; }

    /**
     * Terrain Slabs' own look at a place, with the world asked for each block, but for what it asks of lava, water, powder
     * snow and the biome: {@code isPosUpDownValid} with {@code validSurroundingBottom}, and {@code shouldPlaceTopSlab} with
     * {@code validSurroundingTop}.
     */
    private static boolean mayHoldOne(Function<BlockPos, BlockState> world, BlockPos p, Set<Block> slabs) {
        BlockState here = world.apply(p), over = world.apply(p.above()), under = world.apply(p.below());
        boolean bottom = (open(here) || slab(here)) && open(over) && slabs.contains(under.getBlock());
        boolean top = whole(here) && !whole(under) && slabs.contains(over.getBlock());
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos beside = p.relative(d), across = p.relative(d.getOpposite());
            BlockState a = world.apply(beside), b = world.apply(across.below());
            if (bottom && !open(a) && !slab(a) && !slab(b) && !open(b) && open(world.apply(beside.above()))) return true;
            BlockState c = world.apply(across);
            if (top && (whole(a) || slab(a)) && whole(world.apply(across.above())) && !whole(c) && !slab(c) && !whole(world.apply(beside.below()))) return true;
        }
        return false;
    }

    @Test
    void asksWhereASlabMightGoAndNowhereElse() {
        BlockState[] some = {Blocks.AIR.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.LAVA.defaultBlockState(),
                Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(), Blocks.DIRT.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.BEDROCK.defaultBlockState(), Blocks.GRASS.defaultBlockState(), Blocks.POWDER_SNOW.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(),
                Blocks.OAK_FENCE.defaultBlockState(), Blocks.SNOW.defaultBlockState(), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 8),
                Blocks.STONE_SLAB.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP)};
        Set<Block> slabs = Set.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.DIRT, Blocks.GRASS_BLOCK, Blocks.SNOW);
        SlabScan scan = new SlabScan(slabs::contains);
        Random r = new Random(7);
        int asked = 0, places = 0;
        for (int round = 0; round < 12; round++) {
            ChunkAccess[] nine = new ChunkAccess[9];
            for (int c = 0; c < 9; c++) nine[c] = chunk(new ChunkPos(-4 + c % 3, 4 + c / 3), some, r, round % 3 == 0 ? 100 : 0, round % 2 == 0);
            Function<BlockPos, BlockState> world = p -> nine[((p.getZ() >> 4) - 4) * 3 + (p.getX() >> 4) + 4].getBlockState(p);
            for (int around = 0; around <= 1; around++) {
                int wide = 16 + 2 * around, x0 = -48 - around, z0 = 80 - around;
                int[] tops = new int[wide * wide];
                List<BlockPos> want = new ArrayList<>(), got = new ArrayList<>();
                for (int i = 0; i < tops.length; i++) {
                    tops[i] = r.nextInt(8) == 0 ? FLOOR + HEIGHT : FLOOR + r.nextInt(HEIGHT);
                    for (int y = tops[i]; y >= FLOOR; y--, places++) {
                        BlockPos p = new BlockPos(x0 + i / wide, y, z0 + i % wide);
                        if (mayHoldOne(world, p, slabs)) want.add(p);
                    }
                }
                scan.steps(nine, tops, around, FLOOR, (p, top) -> {
                    assertEquals(tops[(p.getX() - x0) * wide + p.getZ() - z0], top);
                    got.add(p);
                });
                assertEquals(want, got);
                asked += got.size();
            }
        }
        assertTrue(asked > 1000 && asked < places / 5, asked + " of " + places);
    }

    /**
     * A chunk of runs of one block, short and long, half of the long ones air, so whole sections of it come up; bare up to a
     * height. Each column has runs of its own, or all the same ones a block or two up or down, so that they end in steps.
     * Some of the sections are rock through and through, of blocks that have a slab and blocks that have none.
     */
    private static ChunkAccess chunk(ChunkPos at, BlockState[] some, Random r, int bare, boolean alike) {
        LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
        for (int i = 0; i < sections.length; i++) sections[i] = SectionReaderTest.empty();
        BlockState[] runs = alike ? runs(some, r, bare) : null;
        for (int x = 0; x < 16; x++)
            for (int z = 0; z < 16; z++) {
                BlockState[] own = alike ? runs : runs(some, r, bare);
                for (int y = 0, up = alike ? r.nextInt(3) : 0; y < HEIGHT; y++) sections[y >> 4].setBlockState(x, y & 15, z, own[y + up], false);
            }
        // full blocks, two with slabs of their own and two without; a double slab, which is one too, comes last
        BlockState[] full = {Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState(), Blocks.BEDROCK.defaultBlockState(),
                Blocks.IRON_ORE.defaultBlockState(), Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE)};
        for (LevelChunkSection rock : sections) {
            if (r.nextInt(3) != 0) continue;
            int of = r.nextInt(4) == 0 ? full.length : full.length - 1;
            for (int i = 0; i < 4096; i++) rock.setBlockState(i & 15, i >> 8, i >> 4 & 15, full[r.nextInt(of)], false);
        }
        return new ProtoChunk(at, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), LevelHeightAccessor.create(FLOOR, HEIGHT), null, null);
    }

    private static BlockState[] runs(BlockState[] some, Random r, int bare) {
        BlockState[] runs = new BlockState[HEIGHT + 2];
        for (int y = 0; y < runs.length; ) {
            boolean wide = r.nextInt(3) == 0;
            BlockState s = wide && r.nextBoolean() || y < bare ? some[0] : some[r.nextInt(some.length)];
            for (int to = Math.min(runs.length, y + 1 + r.nextInt(wide ? 90 : 4)); y < to; y++) runs[y] = s;
        }
        return runs;
    }
}
