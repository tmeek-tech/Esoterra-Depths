package com.explorationremix.world.compat;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The shorter way down a column ({@link SlabScan}) asks Terrain Slabs about every place it might lay a slab in, in its order, and no other. */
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
    }

    private static boolean open(BlockState s) { return s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty(); }

    private static boolean whole(BlockState s) { return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO); }

    /** Terrain Slabs' own first look at a place, with the world asked for each of its three blocks. */
    private static boolean mayHoldOne(ChunkAccess c, BlockPos p, Set<Block> slabs) {
        BlockState here = c.getBlockState(p), over = c.getBlockState(p.above()), under = c.getBlockState(p.below());
        return (open(here) || here.getBlock() instanceof SlabBlock) && open(over) && slabs.contains(under.getBlock())
                || whole(here) && !whole(under) && slabs.contains(over.getBlock());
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
        for (int round = 0; round < 40; round++) {
            LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
            for (int i = 0; i < sections.length; i++)
                sections[i] = new LevelChunkSection(new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), null);
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) {
                    // runs of one block, short and long, half of the long ones air, so whole sections of it come up
                    for (int y = 0; y < HEIGHT; ) {
                        boolean wide = r.nextInt(3) == 0;
                        BlockState s = wide && r.nextBoolean() || round % 4 == 0 && y < 100 ? some[0] : some[r.nextInt(some.length)];
                        for (int to = Math.min(HEIGHT, y + 1 + r.nextInt(wide ? 90 : 4)); y < to; y++) sections[y >> 4].setBlockState(x, y & 15, z, s, false);
                    }
                }
            ChunkAccess c = new ProtoChunk(new ChunkPos(-3, 5), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                    LevelHeightAccessor.create(FLOOR, HEIGHT), null, null);
            for (int x = -48; x < -32; x++)
                for (int z = 80; z < 96; z++) {
                    int top = r.nextInt(8) == 0 ? FLOOR + HEIGHT : FLOOR + r.nextInt(HEIGHT);
                    List<BlockPos> want = new ArrayList<>(), got = new ArrayList<>();
                    for (int y = top; y >= FLOOR; y--) {
                        BlockPos p = new BlockPos(x, y, z);
                        if (mayHoldOne(c, p, slabs)) want.add(p);
                        places++;
                    }
                    int max = top;
                    scan.column(c, x, z, top, FLOOR, (p, m) -> {
                        assertEquals(max, m);
                        got.add(p);
                    });
                    assertEquals(want, got);
                    asked += got.size();
                }
        }
        assertTrue(asked > 1000 && asked < places / 5, asked + " of " + places);
    }
}
