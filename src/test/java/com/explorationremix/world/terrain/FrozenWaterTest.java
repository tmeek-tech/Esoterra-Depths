package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The cold caves' frozen lakes and falls (0.27.1, Taran: "Can you make it so that lakes and waterfalls in ice caves are
 * frozen?"), over a cave of known shape decorated as one chunk of a world: a lake in a basin, a spring in a wall high
 * over the floor, a spring pouring onto a ledge, a wall of water open to the room (an aquifer's edge), a spring in the
 * roof of a narrow tunnel, and a spring and a lake in the chunks round it. After the freeze no water is left that could
 * run; the lake's top is ice with its water under it; each fall is ice where it would have poured, its column down to
 * the floor and a cone where it lands; the tunnel stays walkable; nothing is written outside the chunks a chunk may
 * change, nothing twice, nothing floats, icicles hang only into open space under ice; and the same cave freezes the same
 * way every time.
 */
class FrozenWaterTest {
    private static final byte ROCK = 0, AIR = 1, WATER = 2, LAKE = 3, PACKED = 4, BLUE = 5, FALL = 6, ICICLE = 7;
    /** A slab Terrain Slabs laid, dry: rock to a run, but water beside it washes it out. */
    private static final byte SLAB = 8;
    /** The scene: the chunk being decorated and the eight round it, 48 by 48, 40 high. */
    private static final int N = 48, H = 40;
    /** The scene's corner in the world, so the decorated chunk is the world's chunk (2, 2), at 32 to 47. */
    private static final int OX = 16, OZ = 16;
    private static final long SEED = 8675309L;
    /** The room's floor (its first open row) and the narrow tunnel's (one wide, three high, along x at z 25). */
    private static final int FLOOR = 8, TUNNEL_Y = 2, TUNNEL_Z = 25;

    private static int idx(int x, int y, int z) { return (x * H + y) * N + z; }

    private static boolean in(int x, int y, int z) { return x >= 0 && x < N && y >= 0 && y < H && z >= 0 && z < N; }

    private static boolean placed(byte b) { return b >= LAKE && b <= ICICLE; }

    private static void fill(byte[] v, int x0, int x1, int y0, int y1, int z0, int z1, byte b) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) v[idx(x, y, z)] = b;
    }

    /** The cave, in scene coordinates: everything is rock but what is carved. */
    private static byte[] cave() {
        byte[] v = new byte[N * H * N];
        // the room, over the whole decorated chunk and into the chunks round it
        fill(v, 6, 41, FLOOR, 30, 6, 41, AIR);
        // the lake: a basin three deep in the floor, rock round it at the water's levels
        fill(v, 16, 22, 5, 7, 17, 22, WATER);
        // a buttress with a spring in its west face, 14 over the floor
        fill(v, 27, 30, FLOOR, 30, 27, 30, ROCK);
        v[idx(27, 22, 28)] = WATER;
        // a stub of wall with a ledge on its east side, and a spring in the wall just over the ledge's top
        fill(v, 16, 18, FLOOR, 30, 28, 31, ROCK);
        fill(v, 19, 21, 14, 16, 25, 33, ROCK);
        v[idx(18, 17, 29)] = WATER;
        // a mass of rock holding water whose east face is open to the room: an aquifer's edge
        fill(v, 23, 26, FLOOR, 20, 17, 20, ROCK);
        fill(v, 24, 25, FLOOR, 12, 18, 19, WATER);
        fill(v, 26, 26, FLOOR, 12, 18, 19, AIR);
        // the narrow tunnel under the floor, with a spring in its roof
        fill(v, 16, 31, TUNNEL_Y, TUNNEL_Y + 2, TUNNEL_Z, TUNNEL_Z, AIR);
        v[idx(24, TUNNEL_Y + 3, TUNNEL_Z)] = WATER;
        // in a chunk round it: a spring in another buttress, and a lake
        fill(v, 33, 35, FLOOR, 30, 12, 14, ROCK);
        v[idx(33, 20, 13)] = WATER;
        fill(v, 34, 38, 5, 7, 30, 34, WATER);
        // under the stub of wall, a pocket of water held in toward the room only by a laid slab
        v[idx(17, 7, 28)] = WATER;
        v[idx(17, 7, 27)] = SLAB;
        return v;
    }

    /** The cave frozen: the decorated chunk's water, and the water round it given as the feature gives it. */
    private static byte[] frozen(byte[] v, List<int[]> cleared) {
        LongList own = new LongList(), spill = new LongList();
        for (int x = 0; x < N; x++) for (int y = 0; y < H; y++) for (int z = 0; z < N; z++) {
            if (v[idx(x, y, z)] != WATER) continue;
            boolean mine = x >= 16 && x < 32 && z >= 16 && z < 32;
            (mine ? own : spill).add(FrozenWater.key(x + OX, y, z + OZ));
        }
        Set<Long> written = new HashSet<>();
        FrozenWater.World w = new FrozenWater.World() {
            byte at(int x, int y, int z) { return in(x - OX, y, z - OZ) ? v[idx(x - OX, y, z - OZ)] : ROCK; }

            @Override
            public int kind(int x, int y, int z) {
                byte b = at(x, y, z);
                return b == AIR ? FrozenWater.OPEN : b == WATER || b == LAKE ? FrozenWater.WATER : FrozenWater.SOLID;
            }

            @Override
            public boolean icy(int x, int y, int z) { return true; }

            @Override
            public boolean icicles(int x, int y, int z) { return true; }

            @Override
            public double iciness(int x, int y, int z) { return 0.5; }

            @Override
            public boolean washes(int x, int y, int z) { return at(x, y, z) == SLAB; }

            /** A walking corridor across the room south of the first spring, at the floor. */
            @Override
            public boolean way(int x, int z, int y0, int y1) {
                x -= OX;
                z -= OZ;
                return x >= 20 && x <= 34 && z >= 31 && z <= 33 && Math.max(y0, FLOOR) <= Math.min(y1, FLOOR + 3);
            }
        };
        FrozenWater.Sink sink = new FrozenWater.Sink() {
            private void put(int x, int y, int z, byte b, byte... from) {
                x -= OX;
                z -= OZ;
                // a chunk changes only itself and the eight chunks round it: the scene
                assertTrue(in(x, y, z), "ice written outside the chunks round the decorated one at " + x + " " + y + " " + z);
                assertTrue(written.add(FrozenWater.key(x, y, z)), "a block given ice twice at " + x + " " + y + " " + z);
                byte was = v[idx(x, y, z)];
                boolean ok = false;
                for (byte f : from) ok |= was == f;
                assertTrue(ok, "ice " + b + " over " + was + " at " + x + " " + y + " " + z);
                v[idx(x, y, z)] = b;
            }

            @Override
            public void lake(int x, int y, int z, boolean packed) { put(x, y, z, packed ? PACKED : LAKE, WATER); }

            @Override
            public void fall(int x, int y, int z) { put(x, y, z, FALL, WATER, AIR); }

            @Override
            public void rime(int x, int y, int z, boolean blue) { put(x, y, z, blue ? BLUE : PACKED, AIR); }

            @Override
            public void icicle(int x, int y, int z, int index, int length) {
                assertTrue(index >= 0 && index < length && length <= 3, "an icicle's block " + index + " of " + length);
                put(x, y, z, ICICLE, AIR);
            }

            @Override
            public void clear(int x, int y, int z) {
                assertEquals(AIR, v[idx(x - OX, y, z - OZ)], "cleared a block that is not open");
                cleared.add(new int[]{x - OX, y, z - OZ});
            }
        };
        new FrozenWater(SEED).chunk(32, 32, 0, H - 1, own.toArray(), spill.toArray(), w, sink);
        return v;
    }

    @Test
    void noWaterIsLeftThatCouldRun() {
        byte[] v = frozen(cave(), new ArrayList<>());
        int water = 0;
        for (int x = 0; x < N; x++) for (int y = 1; y < H; y++) for (int z = 0; z < N; z++) {
            if (v[idx(x, y, z)] != WATER) continue;
            water++;
            assertTrue(v[idx(x, y - 1, z)] != AIR, "water over open space at " + x + " " + y + " " + z);
            int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            for (int[] d : sides) {
                int nx = x + d[0], nz = z + d[1];
                assertTrue(!in(nx, y, nz) || v[idx(nx, y, nz)] != AIR, "water open to the side at " + x + " " + y + " " + z);
            }
        }
        assertTrue(water > 100, "the lakes' water under the ice is gone: " + water);
    }

    @Test
    void theLakeFreezesOverItsWater() {
        byte[] v = frozen(cave(), new ArrayList<>());
        int packed = 0;
        for (int x = 16; x <= 22; x++) for (int z = 17; z <= 22; z++) {
            byte top = v[idx(x, 7, z)];
            assertTrue(top == LAKE || top == PACKED, "the lake's top not frozen at " + x + " " + z + ": " + top);
            if (top == PACKED) packed++;
            for (int y = 5; y <= 6; y++) assertEquals(WATER, v[idx(x, y, z)], "the lake's water frozen at " + x + " " + y + " " + z);
        }
        // white ice only in patches along the shore, never in the middle
        assertTrue(packed < 7 * 6 / 2, "more than half the lake white: " + packed);
        for (int x = 17; x <= 21; x++) for (int z = 18; z <= 21; z++) assertEquals(LAKE, v[idx(x, 7, z)], "white ice off the shore");
        // the lake in the chunk round it is that chunk's own to freeze, when it is decorated
        for (int x = 34; x <= 38; x++) for (int z = 30; z <= 34; z++) assertEquals(WATER, v[idx(x, 7, z)], "another chunk's lake frozen");
    }

    @Test
    void eachFallFreezesWhereItWouldHavePoured() {
        byte[] v = frozen(cave(), new ArrayList<>());
        // the spring in the buttress: its source, the block it pours out of and the column down to the floor
        assertEquals(FALL, v[idx(27, 22, 28)], "the spring's source");
        assertEquals(FALL, v[idx(26, 22, 28)], "where the spring pours out");
        for (int y = FLOOR; y <= 21; y++) assertEquals(FALL, v[idx(26, y, 28)], "the fall's column at " + y);
        // an ice cone round where it lands, and rime over it
        int cone = 0, rime = 0;
        for (int x = 22; x <= 30; x++) for (int z = 24; z <= 32; z++) for (int y = FLOOR; y <= FLOOR + 4; y++) {
            byte b = v[idx(x, y, z)];
            if (b == PACKED || b == BLUE) cone++;
        }
        for (int x = 25; x <= 27; x++) for (int z = 27; z <= 29; z++) for (int y = FLOOR + 5; y <= 22; y++) {
            byte b = v[idx(x, y, z)];
            if (b == PACKED || b == BLUE) rime++;
        }
        assertTrue(cone >= 6, "no cone where the fall lands: " + cone);
        assertTrue(rime >= 2, "no rime over the fall: " + rime);
        // the spring over the ledge: frozen across the ledge to its edge, and down from there
        assertEquals(FALL, v[idx(18, 17, 29)], "the ledge spring's source");
        for (int x = 19; x <= 21; x++) assertEquals(FALL, v[idx(x, 17, 29)], "the run across the ledge at " + x);
        int column = 0;
        for (int y = FLOOR; y <= 17; y++) if (v[idx(22, y, 29)] == FALL) column++;
        assertTrue(column >= 8, "the ledge's fall not frozen down from its edge: " + column);
        // the aquifer's edge: its face to the room frozen, the water behind it still water
        for (int y = FLOOR; y <= 12; y++) for (int z = 18; z <= 19; z++) {
            assertEquals(FALL, v[idx(25, y, z)], "the water's face to the room at " + y + " " + z);
            assertEquals(WATER, v[idx(24, y, z)], "the water behind the face at " + y + " " + z);
        }
        // the spring in a chunk round it, already decorated, whose water this chunk's feature set pouring
        assertEquals(FALL, v[idx(33, 20, 13)], "the spring over the chunk's edge");
        assertEquals(FALL, v[idx(32, 19, 13)], "its fall");
    }

    @Test
    void waterHeldInByALaidSlabFreezes() {
        byte[] v = frozen(cave(), new ArrayList<>());
        assertEquals(PACKED, v[idx(17, 7, 28)], "the pocket under the wall, which would wash out its slab");
        assertEquals(SLAB, v[idx(17, 7, 27)], "the slab");
    }

    @Test
    void theNarrowTunnelStaysWalkable() {
        byte[] v = frozen(cave(), new ArrayList<>());
        assertEquals(FALL, v[idx(24, TUNNEL_Y + 3, TUNNEL_Z)], "the spring in the tunnel's roof");
        for (int x = 16; x <= 31; x++) for (int y = TUNNEL_Y; y <= TUNNEL_Y + 1; y++) {
            assertEquals(AIR, v[idx(x, y, TUNNEL_Z)], "the tunnel shut at " + x + " " + y);
        }
        // and nothing on the way across the room
        for (int x = 20; x <= 34; x++) for (int z = 31; z <= 33; z++) for (int y = FLOOR; y <= FLOOR + 2; y++) {
            assertEquals(AIR, v[idx(x, y, z)], "ice on the way at " + x + " " + y + " " + z);
        }
    }

    @Test
    void nothingFloatsAndIciclesHangUnderIce() {
        byte[] before = cave();
        List<int[]> cleared = new ArrayList<>();
        byte[] v = frozen(cave(), cleared);
        // every icicle hangs from ice, or from the icicle over it, into what was open space
        int icicles = 0;
        for (int x = 0; x < N; x++) for (int y = 1; y < H - 1; y++) for (int z = 0; z < N; z++) {
            if (v[idx(x, y, z)] != ICICLE) continue;
            icicles++;
            byte up = v[idx(x, y + 1, z)];
            assertTrue(up == ICICLE || up == FALL || up == PACKED || up == BLUE, "an icicle under " + up + " at " + x + " " + y + " " + z);
            assertEquals(AIR, before[idx(x, y, z)], "an icicle where there was no room");
            byte under = v[idx(x, y - 1, z)];
            assertTrue(under == ICICLE || under == AIR, "an icicle's tip touching " + under + " at " + x + " " + y + " " + z);
        }
        assertTrue(icicles > 0, "no icicles");
        // every block of ice holds, through ice, to rock or water
        int[][] d6 = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        boolean[] held = new boolean[v.length];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        int total = 0;
        for (int x = 0; x < N; x++) for (int y = 0; y < H; y++) for (int z = 0; z < N; z++) {
            if (!placed(v[idx(x, y, z)])) continue;
            total++;
            for (int[] d : d6) {
                int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                byte n = in(nx, ny, nz) ? v[idx(nx, ny, nz)] : ROCK;
                if (n == ROCK || n == WATER || n == SLAB) {
                    held[idx(x, y, z)] = true;
                    q.add(new int[]{x, y, z});
                    break;
                }
            }
        }
        while (!q.isEmpty()) {
            int[] c = q.poll();
            for (int[] d : d6) {
                int x = c[0] + d[0], y = c[1] + d[1], z = c[2] + d[2];
                if (in(x, y, z) && placed(v[idx(x, y, z)]) && !held[idx(x, y, z)]) {
                    held[idx(x, y, z)] = true;
                    q.add(new int[]{x, y, z});
                }
            }
        }
        int floating = 0;
        for (int i = 0; i < v.length; i++) if (placed(v[i]) && !held[i]) floating++;
        assertTrue(total > 100, "only " + total + " blocks of ice");
        assertEquals(0, floating, "blocks of ice afloat, of " + total);
        // the open blocks a run went through are handed back to be cleared of any water a feature laid there
        assertTrue(!cleared.isEmpty(), "no open run blocks handed back");
    }

    @Test
    void theSameCaveFreezesTheSameWay() {
        assertArrayEquals(frozen(cave(), new ArrayList<>()), frozen(cave(), new ArrayList<>()));
    }

    /** A growable list of longs. */
    private static final class LongList {
        private long[] a = new long[64];
        private int n;

        void add(long v) {
            if (n == a.length) a = java.util.Arrays.copyOf(a, n * 2);
            a[n++] = v;
        }

        long[] toArray() { return java.util.Arrays.copyOf(a, n); }
    }
}
