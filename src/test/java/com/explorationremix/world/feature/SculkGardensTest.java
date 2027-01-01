package com.explorationremix.world.feature;

import com.explorationremix.world.feature.SculkGardens.Growth;
import com.explorationremix.world.feature.SculkGardens.Rock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.explorationremix.world.feature.SculkGardens.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The Deep Dark's plants (0.51.1), planned over a made-up hall that repeats every 48 blocks: a floor half taken by sculk,
 * with a sensor and a pool in it; a wall and a wide overhang of sculk; a low passage; and a bank of steps a block wide.
 * Everything has its root in sculk and room to stand in, what listens stands free, and a place is planted alike whichever
 * chunk comes to it, and only once.
 */
class SculkGardensTest {
    private static final int ROWS = 48, FLOOR = 6, ROOF = 40, CELL = 48, CHUNKS = 9;
    private static final long SEED = 8675309L;

    // ------------------------------------------------------------------------------------------ the made-up hall
    private static byte kind(int x, int y, int z) {
        int a = Math.floorMod(x, CELL), c = Math.floorMod(z, CELL);
        if (y < 2 || y >= ROOF + 3) return SOLID;
        boolean taken = a < 34;     // the sculk's side; the rest is bare rock
        byte rock = taken ? SCULK : SOLID;
        if (y == FLOOR - 1 && Math.hypot(a - 8, c - 8) < 3) return WATER;
        if (y == FLOOR && a == 20 && c == 8) return HEARS;
        // a wall, with a passage under it three blocks high
        if (c >= 20 && c < 24) return y >= FLOOR && y < FLOOR + 3 && a >= 12 && a < 20 ? OPEN : y < ROOF ? rock : SOLID;
        // steps a block wide and two high, up to the roof
        if (c >= 24 && c < 36 && a < 12) return y < FLOOR + 2 * (12 - a) ? SCULK : y > ROOF ? SOLID : OPEN;
        // an overhang over the floor
        if (y >= 22 && y < 26 && c >= 36 && a < 30) return SCULK;
        return y < FLOOR || y > ROOF ? rock : OPEN;
    }

    private record Grown(Growth what, int x, int y, int z, int with) {
        /** The blocks it fills. */
        List<int[]> blocks() {
            List<int[]> out = new ArrayList<>();
            int n = what == Growth.TALL_FEELERS || what == Growth.SHROUD ? with : 1;
            for (int k = 0; k < n; k++) out.add(new int[]{x, what == Growth.SHROUD ? y - k : y + k, z});
            return out;
        }
    }

    private static String key(int x, int y, int z) { return x + " " + y + " " + z; }

    /** A chunk's plan, its neighbours' nearest {@code strip} blocks with it, over the hall with {@code there} standing in it already. */
    private static List<Grown> plan(int cx, int cz, int strip, Set<String> there) {
        int round = strip + REACH, x0 = cx * 16 - round, z0 = cz * 16 - round;
        Rock r = new Rock(x0, 0, z0, 16 + 2 * round, ROWS);
        for (int x = x0; x < x0 + r.side; x++) for (int z = z0; z < z0 + r.side; z++) for (int y = 0; y < ROWS; y++)
            r.set(x, y, z, there.contains(key(x, y, z)) ? TAKEN : kind(x, y, z));
        List<Grown> out = new ArrayList<>();
        SculkGardens.plan(r, SEED, (x, z) -> x >= x0 + REACH && x < x0 + r.side - REACH && z >= z0 + REACH && z < z0 + r.side - REACH,
                (what, x, y, z, with) -> out.add(new Grown(what, x, y, z, with)));
        return out;
    }

    private static final List<Grown> GROWN = new ArrayList<>();
    private static final Map<String, Grown> AT = new HashMap<>();

    @BeforeAll
    static void plantTheHall() {
        for (int cx = 0; cx < CHUNKS; cx++) for (int cz = 0; cz < CHUNKS; cz++) GROWN.addAll(plan(cx, cz, 0, Set.of()));
        for (Grown g : GROWN) for (int[] b : g.blocks()) assertNull(AT.put(key(b[0], b[1], b[2]), g), () -> "two in one block: " + g);
    }

    // ------------------------------------------------------------------------------------------ the tests
    @Test
    void everythingHasItsRootInSculkAndRoomToStandIn() {
        for (Grown g : GROWN) {
            for (int[] b : g.blocks()) assertEquals(OPEN, kind(b[0], b[1], b[2]), g::toString);
            switch (g.what()) {
                case SHROUD -> assertEquals(SCULK, kind(g.x(), g.y() + 1, g.z()), g::toString);
                case EARS -> {
                    int[][] side = {null, null, {0, -1}, {0, 1}, {-1, 0}, {1, 0}};    // Direction's north, south, west, east
                    assertEquals(SCULK, kind(g.x() - side[g.with()][0], g.y(), g.z() - side[g.with()][1]), g::toString);
                }
                default -> assertEquals(SCULK, kind(g.x(), g.y() - 1, g.z()), g::toString);
            }
        }
    }

    @Test
    void eachOfTheSixGrowsAndTheDriftsLeaveGroundBetweenThem() {
        int[] n = new int[Growth.values().length];
        for (Grown g : GROWN) n[g.what().ordinal()]++;
        for (Growth g : Growth.values()) assertTrue(n[g.ordinal()] > 20, () -> g + " " + n[g.ordinal()]);
        int ground = 0, covered = 0;
        for (int x = 0; x < CHUNKS * 16; x++) for (int z = 0; z < CHUNKS * 16; z++) {
            if (kind(x, FLOOR, z) != OPEN || kind(x, FLOOR - 1, z) != SCULK) continue;
            ground++;
            if (AT.containsKey(key(x, FLOOR, z))) covered++;
        }
        double share = covered / (double) ground;
        assertTrue(share > 0.2 && share < 0.6, "covered " + share);
    }

    @Test
    void whatListensStandsFree() {
        int short_ = 0;
        for (Grown g : GROWN) {
            if (g.what() == Growth.SHROUD || g.what() == Growth.EARS || Math.abs(g.y() - FLOOR) > 1) continue;
            int d = Math.max(Math.abs(Math.floorMod(g.x(), CELL) - 20), Math.abs(Math.floorMod(g.z(), CELL) - 8));
            assertTrue(d > 1, () -> "beside a sensor: " + g);
            if (d == 2) {
                assertSame(Growth.FEELERS, g.what(), () -> "hides a sensor: " + g);
                short_++;
            }
        }
        assertTrue(short_ > 0, "no feelers came near one");
    }

    @Test
    void feetHaveGroundAndStrandsEndOverAPlayersHead() {
        for (Grown g : GROWN) {
            int a = Math.floorMod(g.x(), CELL), c = Math.floorMod(g.z(), CELL);
            // the bank's steps are no ground for a flower, a fern or a grove
            if (c >= 26 && c < 34 && a < 9) assertFalse(g.what() == Growth.LILY || g.what() == Growth.RIBFERN || g.what() == Growth.TALL_FEELERS, g::toString);
            if (g.what() == Growth.TALL_FEELERS) assertTrue(g.with() >= 1 && g.with() <= TALLEST, g::toString);
            if (g.what() == Growth.RIBFERN)
                for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                    Grown o = AT.get(key(g.x() + dx, g.y(), g.z() + dz));
                    assertTrue(o == null || o == g || o.what() != Growth.RIBFERN, () -> "side by side: " + g);
                }
            if (g.what() == Growth.SHROUD) {
                assertTrue(g.with() >= 1 && g.with() <= LONGEST, g::toString);
                int under = 0;
                while (kind(g.x(), g.y() - g.with() - under, g.z()) == OPEN) under++;
                int room = g.with() + under;
                if (room > 4) assertTrue(under >= 3, () -> "hangs in the way: " + g);
            }
        }
    }

    @Test
    void liliesStandInGroups() {
        List<Grown> lilies = GROWN.stream().filter(g -> g.what() == Growth.LILY && g.y() == FLOOR).toList();
        long company = lilies.stream().filter(g -> lilies.stream().anyMatch(o -> o != g && Math.hypot(o.x() - g.x(), o.z() - g.z()) < 4)).count();
        assertTrue(company > 0.8 * lilies.size(), company + " of " + lilies.size());
    }

    /** A chunk plans the edges of those beside it again, over what they planted: nothing is added and nothing would be other than it is. */
    @Test
    void aPlaceIsPlantedAlikeFromEitherSideAndOnlyOnce() {
        Set<String> there = new HashSet<>(AT.keySet());
        for (int cx = 2; cx < 5; cx++) for (int cz = 2; cz < 5; cz++) {
            Set<Grown> mine = new HashSet<>(plan(cx, cz, STRIP, Set.of())), own = new HashSet<>();
            int x0 = cx * 16 - STRIP, z0 = cz * 16 - STRIP, side = 16 + 2 * STRIP;
            for (Grown g : GROWN) if (g.x() >= x0 && g.x() < x0 + side && g.z() >= z0 && g.z() < z0 + side) own.add(g);
            assertEquals(own, mine);
            assertEquals(List.of(), plan(cx, cz, STRIP, there));
        }
    }
}
