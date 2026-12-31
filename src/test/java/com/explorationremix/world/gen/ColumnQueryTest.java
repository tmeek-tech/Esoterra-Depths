package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.OptionalInt;
import java.util.Random;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

/** A search down a column that ends at a row (0.50.5) tells what the whole search would, but for what lies under that row. */
class ColumnQueryTest {
    private static final Predicate<BlockState> WATER = s -> s.is(Blocks.WATER);

    @BeforeAll
    static void vanillasBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
    }

    /** As the game goes down a column: once a row, from the top, until the test accepts; one over that row. */
    private static OptionalInt search(BlockState[] rows, int bottom, Predicate<BlockState> stop, int[] looked) {
        for (int i = rows.length - 1; i >= 0; i--) {
            looked[0]++;
            if (stop.test(rows[i])) return OptionalInt.of(bottom + i + 1);
        }
        return OptionalInt.empty();
    }

    @Test
    void endsAtItsRow() {
        Random random = new Random(505);
        BlockState[] kinds = {Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.CAVE_AIR.defaultBlockState()};
        int bottom = -64, lowest = 31, found = 0, turnedAway = 0;
        for (int i = 0; i < 2000; i++) {
            BlockState[] rows = new BlockState[384];
            for (int y = 0; y < rows.length; y++) rows[y] = kinds[random.nextInt(kinds.length)];
            for (int waters = random.nextInt(4); waters > 0; waters--) rows[random.nextInt(rows.length)] = Blocks.WATER.defaultBlockState();
            if (i % 100 == 0) rows[lowest - bottom - i / 100 % 2] = Blocks.WATER.defaultBlockState();
            int[] looked = new int[1];
            OptionalInt whole = search(rows, bottom, WATER, looked);
            ColumnQuery.Down down = new ColumnQuery.Down(WATER, bottom + rows.length, lowest);
            looked[0] = 0;
            OptionalInt end = search(rows, bottom, down, looked);
            boolean over = whole.isPresent() && whole.getAsInt() > lowest;
            assertEquals(over ? whole : OptionalInt.empty(), down.under ? OptionalInt.empty() : end);
            assertTrue(looked[0] <= bottom + rows.length - lowest + 1, "looked on under its row");
            if (over) found++;
            else if (whole.isPresent()) turnedAway++;
        }
        assertTrue(found > 100 && turnedAway > 100, found + " " + turnedAway);
    }

    @Test
    void itsRowsAreItsOwn() {
        // the check whether a search passes the Deep Gardens tries the test on many blocks, which would count as rows here
        ColumnQuery.Down down = new ColumnQuery.Down(WATER, 320, 31);
        assertFalse(ColumnQuery.passes(down, Blocks.STONE.defaultBlockState()));
        assertEquals(320, down.y);
    }
}
