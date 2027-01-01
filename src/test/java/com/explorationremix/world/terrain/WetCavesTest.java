package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.WetCaves.Kind;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The caves close under the wet lands ({@link WetCaves}): under swamps and along rivers only, between the land's own soil and
 * the depth they give out at, and what their ponds and shores go by ({@link CavePoolsTest} has those themselves).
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

    /** On open floors a pond every dozen blocks or two, none within three blocks of another, and shores of every width. */
    @Test
    void pondsApartAndShoresOfEveryWidth() {
        for (long seed : SEEDS) {
            WetCaves wet = wet(seed);
            int side = 400, near = 11, reach = WetCaves.POND;
            double[][] ranks = new double[side][side];
            for (int z = 0; z < side; z++) for (int x = 0; x < side; x++) ranks[z][x] = wet.pondRank(x, z);
            int[][] whose = new int[side][side];
            int ponds = 0, water = 0, smallest = 999, largest = 0;
            for (int z = near; z < side - near; z++) for (int x = near; x < side - near; x++) {
                boolean first = true;
                for (int dz = -near; dz <= near && first; dz++) for (int dx = -near; dx <= near && first; dx++)
                    first = dx * dx + dz * dz >= near * near || ranks[z + dz][x + dx] <= ranks[z][x];
                if (!first) continue;
                int size = 0;
                ponds++;
                for (int dz = -reach - 1; dz <= reach + 1; dz++) for (int dx = -reach - 1; dx <= reach + 1; dx++) {
                    if (!wet.pondReaches(x, z, x + dx, z + dz)) continue;
                    assertTrue(Math.max(Math.abs(dx), Math.abs(dz)) <= reach);
                    size++;
                    for (int oz = -2; oz <= 2; oz++) for (int ox = -2; ox <= 2; ox++) {
                        int other = whose[z + dz + oz][x + dx + ox];
                        assertTrue(other == 0 || other == ponds, "seed " + seed + ": two ponds within two blocks at " + (x + dx) + " " + (z + dz));
                    }
                    whose[z + dz][x + dx] = ponds;
                }
                water += size;
                smallest = Math.min(smallest, size);
                largest = Math.max(largest, size);
            }
            Random r = new Random(seed);
            double least = 1, most = 0;
            for (int k = 0; k < 40_000; k++) {
                int x = r.nextInt(4000), y = r.nextInt(60), z = r.nextInt(4000);
                double w = wet.shoreWidth(x, y, z);
                least = Math.min(least, w);
                most = Math.max(most, w);
                assertTrue(wet.shoreGround(x, y, z) >= 0 && wet.shoreGround(x, y, z) <= 1);
            }
            double ground = (side - 2.0 * near) * (side - 2.0 * near);
            String who = "seed " + seed + ": " + ponds + " ponds, one to " + Math.round(ground / ponds) + " blocks, of " + smallest + " to " + largest + " blocks, " + Math.round(100 * water / ground)
                    + " % of the ground, shores " + least + " to " + most;
            System.out.println(who);
            assertTrue(ground / ponds > 150 && ground / ponds < 450 && smallest < 25 && largest > 38, who);
            assertTrue(least > 0.1 && least < 0.25 && most > 0.55 && most < 0.8, who);
        }
    }

    /** Under open ground and under that of other caves the Root Vaults there look as a root hall. */
    @Test
    void rootHallsUnderAnyGround() {
        for (int look : new int[]{-1, Entrances.SINKHOLE, Entrances.HOLLOW, Entrances.HALL}) assertEquals(Entrances.HALL, WetCaves.look(look));
        for (int look = 0; look < 6; look++) if (look != Entrances.SINKHOLE && look != Entrances.HOLLOW) assertEquals(look, WetCaves.look(look));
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
            assertEquals(a.pondRank(at[i][0], at[i][2]), b.pondRank(at[i][0], at[i][2]));
        });
    }
}
