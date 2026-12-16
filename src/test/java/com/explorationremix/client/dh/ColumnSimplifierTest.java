package com.explorationremix.client.dh;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Far columns of the deep world fitted into Distant Horizons' few slabs (ColumnSimplifier, 0.39.3): caves stay open,
 * rock keeps its own colour, a lava pool or lake keeps its own slab and never grows down over the rock under it.
 */
class ColumnSimplifierTest {
    /** Distant Horizons' point layout (FullDataPointUtil, 3.3.0 to 3.4.1). */
    private static final int HEIGHT_SHIFT = 32, HEIGHT_MASK = 4095, BOTTOM_SHIFT = 44, BOTTOM_MASK = 4095;
    private static final int AIR = 0, STONE = 1, ORE = 2, LAVA = 3, BASALT = 4, MOSS = 5, WATER = 6;

    private final ColumnSimplifier simplifier = new ColumnSimplifier(HEIGHT_SHIFT, HEIGHT_MASK, BOTTOM_SHIFT, BOTTOM_MASK);

    /** A column built top down, each point touching the next. */
    private static final class Column {
        final List<Long> points = new ArrayList<>();
        final List<Byte> kinds = new ArrayList<>();
        final List<Integer> groups = new ArrayList<>();
        int y;

        Column(int top) {
            y = top;
        }

        Column add(int block, int height) {
            return add(block, height, block);
        }

        /** {@code id} is the point's own id (a block in one biome), {@code block} its group (the block in any biome). */
        Column add(int block, int height, int id) {
            y -= height;
            int light = block == LAVA ? 15 : 0;
            points.add(point(id, y, height, light));
            kinds.add(block == AIR ? ColumnSimplifier.OPEN : block == LAVA || block == WATER ? ColumnSimplifier.LIQUID : ColumnSimplifier.SOLID);
            groups.add(block);
            return this;
        }

        long[] in() {
            return points.stream().mapToLong(Long::longValue).toArray();
        }

        byte[] kind() {
            byte[] k = new byte[kinds.size()];
            for (int i = 0; i < k.length; i++) k[i] = kinds.get(i);
            return k;
        }

        int[] group() {
            return groups.stream().mapToInt(Integer::intValue).toArray();
        }
    }

    private static long point(int id, int bottom, int height, int blockLight) {
        return (id & 0x7FFFFFFFL) | ((long) height << HEIGHT_SHIFT) | ((long) bottom << BOTTOM_SHIFT) | ((long) blockLight << 60);
    }

    private static int id(long p) {
        return (int) (p & 0x7FFFFFFFL);
    }

    private static int bottom(long p) {
        return (int) ((p >>> BOTTOM_SHIFT) & BOTTOM_MASK);
    }

    private static int height(long p) {
        return (int) ((p >>> HEIGHT_SHIFT) & HEIGHT_MASK);
    }

    private static int top(long p) {
        return bottom(p) + height(p);
    }

    private long[] run(Column c, int budget) {
        long[] in = c.in();
        long[] out = new long[in.length];
        int w = simplifier.simplify(in, c.kind(), c.group(), in.length, out, budget);
        if (w < 0) return in;
        long[] got = new long[w];
        System.arraycopy(out, 0, got, 0, w);
        return got;
    }

    /** The point drawn at height {@code y}, or -1 when it is open there. */
    private static long at(long[] col, int y, Set<Integer> open) {
        for (long p : col) {
            if (y >= bottom(p) && y < top(p)) return open.contains(id(p)) ? -1 : p;
        }
        throw new AssertionError("nothing at y " + y);
    }

    @Test
    void aColumnThatFitsComesBackAsItIs() {
        Column c = new Column(300).add(STONE, 40).add(AIR, 50).add(STONE, 60);
        long[] in = c.in();
        assertEquals(-1, simplifier.simplify(in, c.kind(), c.group(), in.length, new long[in.length], 4));
    }

    @Test
    void theGalleriesLavaKeepsItsSlabAndTheRockUnderItStaysRock() {
        // a Galleries column: the Wasteland's floor rock (stone with ores) over a lava pool on basalt, the hall under it,
        // and rock under the hall; at the far quality's four slabs Distant Horizons would grow the lava down over the
        // basalt, drawing the hall's ceiling as a bright red wall
        Column c = new Column(400)
                .add(STONE, 30).add(ORE, 2).add(STONE, 40).add(ORE, 1).add(STONE, 27) // floor rock, 300..400
                .add(AIR, 50)                                                           // the Wasteland, 250..300
                .add(LAVA, 2).add(BASALT, 20).add(ORE, 3).add(BASALT, 25)               // lava pool on rock, 200..250
                .add(AIR, 120)                                                          // the Galleries' hall, 80..200
                .add(BASALT, 30).add(STONE, 50);                                        // its floor, 0..80
        long[] col = run(c, 4);
        Set<Integer> open = Set.of(AIR);
        assertDrawnAtMost(col, open, 4);
        assertCovers(col, 0, 400);
        // both caves stay open
        for (int y = 250; y < 300; y += 7) assertEquals(-1, at(col, y, open), "the Wasteland open at " + y);
        for (int y = 80; y < 200; y += 7) assertEquals(-1, at(col, y, open), "the hall open at " + y);
        // the lava is its own slab, exactly where it was; the rock under it is basalt down to the hall's ceiling
        long lava = at(col, 249, open);
        assertEquals(LAVA, id(lava));
        assertEquals(248, bottom(lava));
        assertEquals(2, height(lava));
        for (int y = 200; y < 248; y += 3) assertEquals(BASALT, id(at(col, y, open)), "basalt at " + y);
        assertEquals(0, (at(col, 210, open) >>> 60) & 15, "the rock under the lava is not lit");
        // the other rock is its own main rock
        for (int y = 300; y < 400; y += 5) assertEquals(STONE, id(at(col, y, open)), "stone at " + y);
    }

    @Test
    void moreCavesThanSlabsClosesTheSmallestGapsFirst() {
        // five rock runs between four gaps of 30, 2, 40 and 10 blocks; three slabs keep the two biggest caves
        Column c = new Column(500)
                .add(STONE, 50).add(AIR, 30)
                .add(STONE, 40).add(AIR, 2)
                .add(BASALT, 60).add(AIR, 40)
                .add(STONE, 20).add(AIR, 10)
                .add(STONE, 100);
        long[] col = run(c, 3);
        Set<Integer> open = Set.of(AIR);
        assertDrawnAtMost(col, open, 3);
        assertCovers(col, 148, 500);
        for (int y = 420; y < 450; y += 5) assertEquals(-1, at(col, y, open), "the 30 block cave open at " + y);
        for (int y = 278; y < 318; y += 5) assertEquals(-1, at(col, y, open), "the 40 block cave open at " + y);
        assertTrue(at(col, 379, open) >= 0, "the 2 block gap closed");
        assertTrue(at(col, 252, open) >= 0, "the 10 block gap closed");
    }

    @Test
    void aRunsMainRockIsTheBlockThatFillsMostOfItInAnyBiome() {
        // basalt in two biomes (two ids, one group) outweighs one thick stone point
        Column c = new Column(200)
                .add(MOSS, 1).add(BASALT, 25, 40).add(STONE, 30).add(BASALT, 25, 41).add(ORE, 2)
                .add(AIR, 50)
                .add(STONE, 10).add(ORE, 1).add(STONE, 10).add(ORE, 1).add(STONE, 10);
        long[] col = run(c, 2);
        Set<Integer> open = Set.of(AIR);
        assertDrawnAtMost(col, open, 2);
        assertCovers(col, 35, 200);
        int body = id(at(col, 150, open));
        assertTrue(body == 40 || body == 41, "the upper run drawn as basalt, got " + body);
        assertEquals(body, id(at(col, 199, open)), "with two slabs the moss gives way to the run's own rock");
        assertEquals(STONE, id(at(col, 60, open)));
    }

    @Test
    void aSpareSlabKeepsAFloorCoverOnTop() {
        // moss on a cave floor keeps its colour when there is room, and the rock under it stays rock
        Column c = new Column(300)
                .add(STONE, 40).add(ORE, 1).add(STONE, 9)
                .add(AIR, 50)
                .add(MOSS, 1).add(STONE, 30).add(ORE, 2).add(STONE, 67);
        long[] col = run(c, 3);
        Set<Integer> open = Set.of(AIR);
        assertDrawnAtMost(col, open, 3);
        assertCovers(col, 100, 300);
        long moss = at(col, 199, open);
        assertEquals(MOSS, id(moss));
        assertEquals(1, height(moss));
        for (int y = 100; y < 199; y += 4) assertEquals(STONE, id(at(col, y, open)), "stone at " + y);
    }

    @Test
    void anyColumnStaysWholeAndWithinItsBudget() {
        Random random = new Random(8675309);
        int[] blocks = {AIR, STONE, ORE, LAVA, BASALT, MOSS, WATER};
        for (int t = 0; t < 4000; t++) {
            int n = 1 + random.nextInt(40);
            Column c = new Column(4000);
            int last = -1;
            for (int i = 0; i < n; i++) {
                int b;
                do b = blocks[random.nextInt(blocks.length)]; while (b == last && b == AIR);
                last = b;
                c.add(b, 1 + random.nextInt(60), b * 10 + random.nextInt(3));
            }
            // a group per block: ids b*10+k all belong to block b
            int budget = 1 + random.nextInt(10);
            long[] in = c.in();
            byte[] kind = c.kind();
            int[] group = c.group();
            long[] out = new long[in.length];
            int w = simplifier.simplify(in, kind, group, in.length, out, budget);
            Set<Integer> open = new HashSet<>();
            for (int i = 0; i < n; i++) if (kind[i] == ColumnSimplifier.OPEN) open.add(id(in[i]));
            if (w < 0) {
                int drawn = 0;
                for (byte k : kind) if (k != ColumnSimplifier.OPEN) drawn++;
                assertTrue(drawn <= budget, "said it fits with " + drawn + " drawn points over " + budget);
                continue;
            }
            long[] col = new long[w];
            System.arraycopy(out, 0, col, 0, w);
            assertDrawnAtMost(col, open, budget);
            assertCovers(col, bottom(in[n - 1]), top(in[0]));
            Set<Long> ids = new HashSet<>();
            for (long p : in) ids.add(p & ~(((long) HEIGHT_MASK << HEIGHT_SHIFT) | ((long) BOTTOM_MASK << BOTTOM_SHIFT)));
            Set<Long> openPoints = new HashSet<>();
            for (int i = 0; i < n; i++) if (kind[i] == ColumnSimplifier.OPEN) openPoints.add(in[i]);
            for (long p : col) {
                assertTrue(ids.contains(p & ~(((long) HEIGHT_MASK << HEIGHT_SHIFT) | ((long) BOTTOM_MASK << BOTTOM_SHIFT))),
                        "every point is one of the column's own blocks with its own light");
                if (open.contains(id(p))) assertTrue(openPoints.contains(p), "an open point is one of the column's own, unmoved");
            }
        }
    }

    private static void assertDrawnAtMost(long[] col, Set<Integer> open, int budget) {
        int drawn = 0;
        for (long p : col) if (!open.contains(id(p))) drawn++;
        assertTrue(drawn <= budget, drawn + " drawn points over a budget of " + budget);
    }

    /** Top down, each point touching the next, from {@code top} down to {@code bottom}. */
    private static void assertCovers(long[] col, int bottom, int top) {
        int y = top;
        for (long p : col) {
            assertEquals(y, top(p), "points touch");
            assertTrue(height(p) > 0, "no empty points");
            y = bottom(p);
        }
        assertEquals(bottom, y, "the column reaches its bottom");
    }
}
