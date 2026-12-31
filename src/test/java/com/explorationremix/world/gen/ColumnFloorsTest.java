package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A column's floors ({@link ColumnFloors}) are those the game counts from the ground down, whichever is asked for first and whatever changed since. */
class ColumnFloorsTest {
    private static final int FLOOR = -64, HEIGHT = 192;
    private static final Predicate<BlockState> OPEN = s -> s.isAir() || s.is(Blocks.WATER) || s.is(Blocks.LAVA);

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

    /** The game's own {@code findOnGroundYPosition}. */
    private static int plain(ChunkAccess c, int x, int top, int z, int floor) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
        BlockState over = c.getBlockState(p);
        for (int y = top, passed = 0; y >= FLOOR + 1; y--) {
            BlockState s = c.getBlockState(p.setY(y - 1));
            if (!OPEN.test(s) && OPEN.test(over) && !s.is(Blocks.BEDROCK) && passed++ == floor) return y;
            over = s;
        }
        return Integer.MAX_VALUE;
    }

    @Test
    void theFloorsOfEveryColumn() {
        BlockState[] some = {Blocks.AIR.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.STONE.defaultBlockState(),
                Blocks.DEEPSLATE.defaultBlockState(), Blocks.BEDROCK.defaultBlockState(), Blocks.GRASS.defaultBlockState()};
        Random r = new Random(5);
        int found = 0;
        for (int round = 0; round < 12; round++) {
            LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
            for (int i = 0; i < sections.length; i++) sections[i] = SectionReaderTest.empty();
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++)
                    for (int y = 0; y < HEIGHT; ) {
                        BlockState s = some[y < 40 ? 3 + round % 2 : y < 80 ? round % 3 : r.nextInt(some.length)];
                        for (int to = Math.min(HEIGHT, y + 1 + r.nextInt(12)); y < to; y++) sections[y >> 4].setBlockState(x, y & 15, z, s, false);
                    }
            ChunkAccess c = new ProtoChunk(new ChunkPos(2, -3), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                    LevelHeightAccessor.create(FLOOR, HEIGHT), null, null);
            int[] tops = new int[256];
            for (int i = 0; i < 256; i++) tops[i] = FLOOR + r.nextInt(HEIGHT + 1);
            ColumnFloors.begin();
            for (int i = 0; i < 4000; i++) {
                int x = r.nextInt(16), z = r.nextInt(16), top = tops[x << 4 | z], floor = r.nextInt(20);
                int want = plain(c, 32 + x, top, z - 48, floor);
                assertEquals(want, ColumnFloors.find(c, 32 + x, top, z - 48, floor, FLOOR, OPEN));
                if (want != Integer.MAX_VALUE) found++;
            }
        }
        assertTrue(found > 1000, found + "");
    }

    /** Blocks changed between two searches are seen by the second, however they were changed. */
    @Test
    void eachSearchLooksAnew() {
        BlockState[] some = {Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.BEDROCK.defaultBlockState(),
                Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.TUFF.defaultBlockState(), Blocks.LAVA.defaultBlockState()};
        Random r = new Random(7);
        LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
        for (int i = 0; i < sections.length; i++) sections[i] = SectionReaderTest.empty();
        ChunkAccess c = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                LevelHeightAccessor.create(FLOOR, HEIGHT), null, null);
        ColumnFloors.begin();
        assertEquals(Integer.MAX_VALUE, ColumnFloors.find(c, 3, 100, 4, 0, FLOOR, OPEN));
        sections[2].setBlockState(3, 5, 4, Blocks.STONE.defaultBlockState(), false);
        ColumnFloors.begin();
        assertEquals(FLOOR + 38, ColumnFloors.find(c, 3, 100, 4, 0, FLOOR, OPEN));
        int found = 0;
        for (int round = 0; round < 300; round++) {
            for (int i = r.nextInt(4); i > 0; i--) {
                int y = r.nextInt(HEIGHT);
                BlockState s = some[r.nextInt(round < 100 ? 2 : some.length)];
                if (r.nextBoolean()) sections[y >> 4].setBlockState(3, y & 15, 4, s, false);
                else sections[y >> 4].getStates().getAndSetUnchecked(3, y & 15, 4, s);
            }
            ColumnFloors.begin();
            for (int floor = 0; floor < 12; floor++) {
                int want = plain(c, 3, 120, 4, floor);
                assertEquals(want, ColumnFloors.find(c, 3, 120, 4, floor, FLOOR, OPEN));
                if (want != Integer.MAX_VALUE) found++;
            }
        }
        assertTrue(found > 1000, found + "");
    }
}
