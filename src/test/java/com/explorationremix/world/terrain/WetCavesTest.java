package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.WetCaves.Kind;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The caves close under the wet lands ({@link WetCaves}): under swamps and along rivers only, between the land's own soil and
 * the depth they give out at, in peat and clay or in swirled marble, with nothing lying where it would fall.
 */
class WetCavesTest {
    private static final long[] SEEDS = {8675309L, 12345L, -42L};
    private static final int GROUND = 66, SEA = 63;

    /** A swamp west of x 0, a river from x 300 to x 316, the sea from x 900 on, plains between, all at y 66. */
    private static final Overhead LANDS = new Overhead() {
        @Override
        public Surface at(int x, int z) {
            boolean sea = x >= 900, river = x >= 300 && x < 316;
            return new Surface(sea || river ? 55 : GROUND, RootKind.NONE, sea || river, !sea && !river, Cover.PLAINS, false, sea);
        }

        @Override
        public boolean boggy(int x, int z) { return x < 0; }
    };

    private static WetCaves wet(long seed) { return new WetCaves(seed, LANDS, true, true); }

    /** Each look lies by its own land, never by the sea, never in the land's soil and never deeper than it reaches. */
    @Test
    void onlyByTheirLands() {
        for (long seed : SEEDS) {
            WetCaves wet = wet(seed);
            Random r = new Random(seed);
            int bog = 0, river = 0;
            for (int k = 0; k < 80_000; k++) {
                int x = r.nextInt(1700) - 500, z = r.nextInt(4000) - 2000, y = r.nextInt(100) - 20;
                Kind kind = wet.at(x, y, z);
                String where = "seed " + seed + " at " + x + " " + y + " " + z + ": " + kind;
                if (kind == Kind.BOG) {
                    bog++;
                    assertTrue(x < WetCaves.EDGE_STRAY + 4, where);
                } else if (kind == Kind.RIVER) {
                    river++;
                    double far = WetCaves.BANK + WetCaves.BANK_STRAY + 4;
                    assertTrue(x > 300 - far && x < 316 + far, where);
                }
                if (kind == Kind.NONE) continue;
                assertTrue(y <= GROUND - WetCaves.COVER && y >= SEA - WetCaves.DEEP - 2 * WetCaves.DEEP_STRAY, where);
            }
            assertTrue(bog > 8_000 && river > 500, bog + " and " + river);
        }
    }

    /** Under the middle of a swamp and under a river's own water there is no gap, right down to where all of them reach. */
    @Test
    void wholeUnderTheirLands() {
        WetCaves wet = wet(SEEDS[0]);
        for (int z = -600; z < 600; z += 3) for (int y = SEA - 38; y <= 40; y += 2) {
            assertSame(Kind.BOG, wet.at(-60 + z % 40, y, z));
            assertSame(Kind.RIVER, wet.at(302 + Math.floorMod(z, 12), y, z));
        }
    }

    /** Either can be left out, and a chunk's rows hold every block of it that has a look. */
    @Test
    void settingsAndSpans() {
        WetCaves none = new WetCaves(SEEDS[0], LANDS, false, false), bogs = new WetCaves(SEEDS[0], LANDS, true, false), wet = wet(SEEDS[0]);
        Random r = new Random(3);
        for (int k = 0; k < 4_000; k++) {
            int x = r.nextInt(900) - 400, z = r.nextInt(2000), y = r.nextInt(100) - 20;
            assertSame(Kind.NONE, none.at(x, y, z));
            assertFalse(bogs.at(x, y, z) == Kind.RIVER);
            int[] span = wet.span(x >> 4, z >> 4);
            if (wet.at(x, y, z) != Kind.NONE) assertTrue(y >= span[0] && y <= span[1]);
        }
    }

    /** Each look shows all its rocks, peat the most by far under swamps, and most walls more than one of them. */
    @Test
    void rocksInBeds() {
        for (long seed : SEEDS) for (Kind kind : new Kind[]{Kind.BOG, Kind.RIVER}) {
            WetCaves wet = wet(seed);
            Random r = new Random(seed);
            Map<Rock, Integer> seen = new EnumMap<>(Rock.class);
            int walls = 1500, plain = 0, turns = 0;
            for (int k = 0; k < walls; k++) {
                int x = r.nextInt(4000) - 2000, z = r.nextInt(4000) - 2000, from = 18 + r.nextInt(30);
                Set<Rock> here = EnumSet.noneOf(Rock.class);
                Rock last = null;
                for (int y = from; y < from + 14; y++) {
                    Rock at = wet.bed(kind, x, y, z);
                    here.add(at);
                    seen.merge(at, 1, Integer::sum);
                    if (last != null && at != last) turns++;
                    last = at;
                }
                if (here.size() == 1) plain++;
            }
            double all = walls * 14.0;
            String who = "seed " + seed + " " + kind + " " + seen + ", " + plain + " plain walls, " + turns / (double) walls + " turns a wall";
            System.out.println(who);
            if (kind == Kind.BOG) {
                assertEquals(EnumSet.of(Rock.CLAY, Rock.MUD, Rock.PEAT), seen.keySet(), who);
                assertTrue(seen.get(Rock.PEAT) > all * 0.5 && seen.get(Rock.PEAT) < all * 0.8, who);
                assertTrue(seen.get(Rock.CLAY) > all * 0.15, who);
                assertTrue(plain < walls * 0.45, who);
            } else {
                assertEquals(EnumSet.of(Rock.CALCITE, Rock.PALE_RIVER_MARBLE, Rock.RIVER_MARBLE, Rock.DARK_RIVER_MARBLE), seen.keySet(), who);
                for (int n : seen.values()) assertTrue(n > all * 0.09 && n < all * 0.4, who);
                assertTrue(plain < walls * 0.12, who);
            }
        }
    }

    /** What falls lies only on level floors; what shows behind and on ledges is the look's own rock. */
    @Test
    void nothingLiesWhereItFalls() {
        WetCaves wet = wet(SEEDS[1]);
        Random r = new Random(8);
        Set<Rock> loose = EnumSet.of(Rock.SAND, Rock.GRAVEL);
        int bars = 0;
        for (int k = 0; k < 60_000; k++) {
            int x = r.nextInt(3000), y = r.nextInt(60), z = r.nextInt(3000), floor = 1 + r.nextInt(9);
            boolean under = r.nextBoolean();
            for (Kind kind : new Kind[]{Kind.BOG, Kind.RIVER}) {
                assertFalse(loose.contains(wet.skin(kind, x, y, z, floor, false, under)));
                if (floor > 2) assertSame(wet.bed(kind, x, y, z), wet.skin(kind, x, y, z, floor, true, under));
                if (loose.contains(wet.skin(kind, x, y, z, floor, true, under))) bars++;
            }
        }
        assertTrue(bars > 1000, "" + bars);
    }

    /** The pools are up to three deep, and there are floors with and without them. */
    @Test
    void poolsOfEveryDepth() {
        WetCaves wet = wet(SEEDS[2]);
        Random r = new Random(2);
        int[] deep = new int[4];
        for (int k = 0; k < 40_000; k++) deep[wet.pool(k % 2 == 0 ? Kind.BOG : Kind.RIVER, r.nextInt(4000), r.nextInt(60), r.nextInt(4000))]++;
        for (int n : deep) assertTrue(n > 1500, IntStream.of(deep).boxed().toList().toString());
        assertTrue(deep[0] > 8_000 && deep[0] < 24_000, IntStream.of(deep).boxed().toList().toString());
    }

    /** The same block answers the same whatever was asked before it, on any thread. */
    @Test
    void sameWhateverTheOrder() {
        WetCaves a = wet(SEEDS[1]), b = wet(SEEDS[1]);
        Random r = new Random(9);
        int[][] at = new int[20_000][];
        Kind[] want = new Kind[at.length];
        for (int i = 0; i < at.length; i++) {
            at[i] = new int[]{r.nextInt(900) - 300, r.nextInt(80) - 10, r.nextInt(600)};
            want[i] = a.at(at[i][0], at[i][1], at[i][2]);
        }
        IntStream.range(0, at.length).parallel().map(i -> at.length - 1 - i).forEach(i -> {
            assertSame(want[i], b.at(at[i][0], at[i][1], at[i][2]));
            assertSame(a.bed(Kind.RIVER, at[i][0], at[i][1], at[i][2]), b.bed(Kind.RIVER, at[i][0], at[i][1], at[i][2]));
        });
    }
}
