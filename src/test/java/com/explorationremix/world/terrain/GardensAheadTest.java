package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Deep Gardens' tiles made in good time (0.50.6): which, in what order, and what chunks that wait for one are told. */
class GardensAheadTest {
    /** Tiles that are made when the test says so. */
    private static final class Hand implements GardensAhead.Tiles {
        final List<String> begun = new ArrayList<>();
        final Map<String, CompletableFuture<Object>> making = new HashMap<>();
        final Set<String> kept = new HashSet<>();

        @Override
        public boolean made(int bx, int bz) { return kept.contains(bx + " " + bz); }

        @Override
        public CompletableFuture<?> tile(int bx, int bz) {
            begun.add(bx + " " + bz);
            return making.computeIfAbsent(bx + " " + bz, k -> new CompletableFuture<>());
        }

        void make(String tile) {
            kept.add(tile);
            making.get(tile).complete(tile);
        }
    }

    @Test
    void onlyTilesAViewComesToAreMadeAheadTheNearestFirst() {
        Hand hand = new Hand();
        GardensAhead ahead = new GardensAhead(hand, 1);
        assertFalse(ahead.sees());
        for (int bx = 0; bx < 6; bx++) ahead.comes(bx * 8 + 3, 4);
        assertEquals(List.of(), hand.begun, "nothing is made where no view is");
        ahead.views(new int[][]{{20, 4, 17}});
        assertTrue(ahead.sees());
        // the chunks lie at 3, 11, 19, 27, 35 and 43: 1, 7, 9, 15 and 17 from the view, the last one 23
        for (String next : List.of("2 0", "3 0", "1 0", "4 0", "0 0")) {
            assertEquals(next, hand.begun.get(hand.begun.size() - 1), "one at a time, the nearest first");
            hand.make(next);
        }
        assertEquals(5, hand.begun.size(), "and not the one past the view");
    }

    @Test
    void aTileThatChunksWaitForGoesFirstAndTellsThem() {
        Hand hand = new Hand();
        GardensAhead ahead = new GardensAhead(hand, 1);
        ahead.views(new int[][]{{4, 4, 100}});
        for (int bx = 0; bx < 4; bx++) ahead.comes(bx * 8, 0);
        assertEquals(List.of("0 0"), hand.begun);
        CompletableFuture<?> far = ahead.whenMade(3 * 8 + 1, 5), same = ahead.whenMade(3 * 8 + 7, 6);
        assertNotNull(far);
        assertFalse(far.isDone());
        hand.make("0 0");
        assertEquals(List.of("0 0", "3 0"), hand.begun, "the one waited for, not the nearest");
        assertFalse(far.isDone());
        hand.make("3 0");
        assertTrue(far.isDone() && same.isDone());
        assertNull(ahead.whenMade(3 * 8 + 1, 5), "nothing to wait for once it is made");
        assertEquals("1 0", hand.begun.get(2));
    }

    @Test
    void chunksGoOnWhenTheirTileFails() {
        Hand hand = new Hand();
        GardensAhead ahead = new GardensAhead(hand, 2);
        CompletableFuture<?> wait = ahead.whenMade(-1, -1);
        assertEquals(List.of("-1 -1"), hand.begun, "waited for, so made wherever the views are");
        hand.making.get("-1 -1").completeExceptionally(new IllegalStateException("no"));
        assertTrue(wait.isDone() && !wait.isCompletedExceptionally());
        assertEquals(1, hand.begun.size(), "nobody has it made again");
        assertNotNull(ahead.whenMade(-1, -1), "but the next chunk to ask");
        assertEquals(2, hand.begun.size());
    }

    @Test
    void noMoreLieMadeAheadThanAreKept() {
        Hand hand = new Hand();
        GardensAhead ahead = new GardensAhead(hand, 1);
        ahead.views(new int[][]{{0, 0, 1000}});
        int many = GardensAhead.SPARE + 5;
        for (int bx = 0; bx < many; bx++) ahead.comes(bx * 8, 0);
        for (int bx = 0; bx < GardensAhead.SPARE; bx++) hand.make(bx + " 0");
        assertEquals(GardensAhead.SPARE, hand.begun.size(), "it stops there");
        assertNull(ahead.whenMade(0, 0), "a chunk comes to the first");
        ahead.comes(8 * many, 0);
        assertEquals(GardensAhead.SPARE + 1, hand.begun.size(), "which makes room for one more");
        hand.make(GardensAhead.SPARE + " 0");
        assertEquals(GardensAhead.SPARE + 1, hand.begun.size());
        // the view goes to where none of those made lie
        ahead.views(new int[][]{{8 * many, 0, 20}});
        assertEquals(GardensAhead.SPARE + 2, hand.begun.size(), "those left behind no longer count");
        assertEquals(many + " 0", hand.begun.get(GardensAhead.SPARE + 1));
    }

    @Test
    void theGamesOwnFieldMakesThemOnItsPlanners() throws Exception {
        GardensPlan plan = new GardensPlan(GardensPlan.foldSeed(8675309L), GardensGates.fixed(List.of()));
        GardensField g = new GardensField(plan, noGates()), other = new GardensField(plan, noGates());
        g.ahead.views(new int[][]{{4, 4, 6}});
        g.ahead.comes(3, 3);
        CompletableFuture<?> made = g.ahead.whenMade(3, 3);
        if (made != null) made.get(120, java.util.concurrent.TimeUnit.SECONDS);
        assertNull(g.ahead.whenMade(3, 3));
        assertTrue(java.util.Arrays.equals(other.tileAt(5, 5).blocks, g.tileAt(5, 5).blocks), "the very same blocks");
        assertEquals(1, g.stats.get(GardensField.S_TILE));
    }

    private static GardensRock.Gates noGates() {
        return new GardensRock.Gates() {
            @Override
            public boolean open(int wx, int y, int wz) { return false; }

            @Override
            public boolean keep(int wx, int y, int wz) { return false; }

            @Override
            public boolean near(int wx, int wz) { return false; }
        };
    }
}
