package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.core.IdMapper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A section read all at once ({@link SectionReader}) holds what it holds asked block by block, however many states are in it. */
public class SectionReaderTest {
    @BeforeAll
    static void vanillasBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
        withoutMixins();
    }

    /** Lets the reader look into a section in a test, where no mixin gives it the way in. */
    public static void withoutMixins() {
        try {
            Field data = PalettedContainer.class.getDeclaredField("data");
            data.setAccessible(true);
            SectionReader.kept = blocks -> {
                try {
                    return (PalettedContainer.Data<?>) data.get(blocks);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            };
        } catch (NoSuchFieldException e) {
            throw new AssertionError(e);
        }
    }

    /** Every state of the game's blocks with a number of its own: the game's list of them stays empty without the mod loader. */
    private static IdMapper<BlockState> numbers;

    private static IdMapper<BlockState> numbers() {
        if (numbers == null) {
            IdMapper<BlockState> all = new IdMapper<>();
            for (Block b : BuiltInRegistries.BLOCK) b.getStateDefinition().getPossibleStates().forEach(all::add);
            numbers = all;
        }
        return numbers;
    }

    public static LevelChunkSection empty() {
        return new LevelChunkSection(new PalettedContainer<>(numbers(), Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), null);
    }

    @Test
    void readsWhatTheSectionHolds() {
        Random r = new Random(3);
        int all = numbers().size(), mixed = 0;
        for (int states : new int[]{1, 2, 7, 16, 17, 60, 250, 700}) {
            LevelChunkSection s = empty();
            BlockState[] some = new BlockState[states];
            for (int i = 0; i < states; i++) some[i] = numbers().byId(r.nextInt(all));
            for (int i = 0; i < SectionReader.SIZE; i++) s.setBlockState(i & 15, i >> 8, i >> 4 & 15, some[r.nextInt(states)], false);
            for (int modulo : new int[]{100, 2, 1}) {
                SectionReader.Kinds kinds = b -> numbers().getId(b) % modulo;
                SectionReader reader = SectionReader.get();
                byte[] out = new byte[SectionReader.SIZE], columns = new byte[256 * 40];
                int one = reader.read(s, kinds, out);
                reader.readColumns(s, kinds, columns, 40, 8);
                int listed = reader.list(s, kinds);
                assertEquals(one, listed);
                if (one == SectionReader.MIXED) mixed++;
                for (int i = 0; i < SectionReader.SIZE; i++) {
                    int x = i & 15, y = i >> 8, z = i >> 4 & 15, want = kinds.of(s.getBlockState(x, y, z));
                    assertEquals(want, one == SectionReader.MIXED ? out[i] : one);
                    assertEquals(want, one == SectionReader.MIXED ? reader.kindAt(i) : listed);
                    assertEquals(want, columns[(x << 4 | z) * 40 + 8 + y]);
                }
                if (modulo == 1 && states <= 250) assertEquals(0, one);
            }
        }
        assertTrue(mixed >= 10, mixed + "");
    }
}
