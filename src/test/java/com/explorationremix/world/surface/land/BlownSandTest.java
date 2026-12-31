package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.function.IntBinaryOperator;

import static org.junit.jupiter.api.Assertions.*;

/**
 * How the wind lays the dry lands' sand (0.50.8, {@link BlownSand}): in slopes that climb by eighths of a block from one ledge of the ground to the next,
 * and in sheets over the badlands' bare rock, in the hollows first and round a buried city nearly everywhere. What is thinner than a block is kept for the
 * end of a chunk ({@link FineSand}).
 */
class BlownSandTest {
    private static final int M = BlownSand.REACH, N = 96;

    private static int[][] land(IntBinaryOperator height) {
        int[][] h = new int[N][N];
        for (int a = 0; a < N; a++) for (int b = 0; b < N; b++) h[a][b] = height.applyAsInt(a, b);
        return h;
    }

    @Test
    void sandClimbsEvenlyFromLedgeToLedge() {
        // ledges a block high, one after another: every column, every second, and so on
        for (int apart = 1; apart <= 20; apart++) {
            int each = apart;
            int[][] h = land((a, b) -> a / each);
            for (int a = M; a < N - M - 1; a++) {
                double here = h[a][40] + BlownSand.lean(h, a, 40), next = h[a + 1][40] + BlownSand.lean(h, a + 1, 40);
                assertTrue(here >= h[a][40] && here < h[a][40] + 1, "never a whole block: " + here);
                // half a block's room for the slope's own ends: it begins and stops in the middle of a column
                assertTrue(next - here > -1e-9 && next - here <= 1.0 / Math.min(each, M) + 1e-9, "ledges " + each + " apart, a step of " + (next - here) + " at " + a);
            }
            if (each >= 2 * M) assertEquals(0, BlownSand.lean(h, 2 * each, 40), "level ground stays level beyond the slope");
        }
    }

    @Test
    void levelGroundAndBrinksGetNoSlope() {
        int[][] level = land((a, b) -> 70), pit = land((a, b) -> Math.hypot(a - 48, b - 48) < 10 ? 40 : 70);
        for (int a = M; a < N - M; a++) {
            assertEquals(0, BlownSand.lean(level, a, 50));
            assertEquals(0, BlownSand.hollow(level, a, 50), 1e-12);
            if (pit[a][48] == 70) assertEquals(0, BlownSand.lean(pit, a, 48), "no sand heaped up at a pit's brink");
        }
        assertTrue(BlownSand.hollow(pit, 48 - 11, 48) < -0.8, "a brink is swept bare");
        assertTrue(BlownSand.hollow(pit, 48 - 9, 48) > 0.8, "and it gathers under it");
    }

    @Test
    void sheetsLeaveMostOfTheRedRockBare() {
        for (long seed : new long[]{8675309L, 1L, -77L}) {
            BlownSand b = new BlownSand(seed);
            int n = 0, open = 0, hollow = 0, crest = 0, city = 0, far = 0;
            for (int x = -900; x < 900; x += 5) {
                for (int z = -900; z < 900; z += 5) {
                    n++;
                    double sheet = b.sheet(x, z);
                    if (BlownSand.over(sheet, 0, 0) > 0.125) open++;
                    if (BlownSand.over(sheet, 0.4, 0.7) > 0.125) hollow++;
                    if (BlownSand.over(sheet, 0, -0.5) > 0.125) crest++;
                    if (BlownSand.over(sheet + 0.62 * BlownSand.round(20), 0, 0) > 0.125) city++;
                    if (BlownSand.over(sheet + 0.62 * BlownSand.round(BlownSand.CITY), 0, 0) > 0.125) far++;
                }
            }
            System.out.printf("red sand on %.0f%% of level rock, %.0f%% in hollows, %.0f%% on crests, %.0f%% beside a buried city%n", 100.0 * open / n, 100.0 * hollow / n, 100.0 * crest / n, 100.0 * city / n);
            assertTrue(open > 0.15 * n && open < 0.45 * n, "seed " + seed + ": red sand on " + open + " of " + n);
            assertTrue(hollow > 1.5 * open && crest < 0.6 * open, "seed " + seed + ": " + hollow + " in hollows, " + crest + " on crests, " + open + " on the level");
            assertTrue(city > 0.97 * n, "seed " + seed + ": " + city + " of " + n + " beside a city");
            assertEquals(open, far, "and none the more where the city is out of reach");
        }
    }

    @Test
    void aSheetHasNoWallsOfSand() {
        BlownSand b = new BlownSand(8675309L);
        for (int x = -300; x < 300; x++)
            for (int z = -300; z < 300; z += 7) {
                double here = Math.max(0, BlownSand.over(b.sheet(x, z), 0, 0)), next = Math.max(0, BlownSand.over(b.sheet(x + 1, z), 0, 0));
                assertTrue(Math.abs(here - next) < 0.34, "a step of " + (here - next) + " at " + x + " " + z);
            }
        for (int out = 0; out < 130; out++) assertTrue(BlownSand.round(out) >= BlownSand.round(out + 1) && BlownSand.round(out) - BlownSand.round(out + 1) < 0.1);
    }

    @Test
    void thinLayersAreKeptForTheirOwnChunk() {
        ChunkPos chunk = new ChunkPos(-3, 7);
        FineSand.begin(chunk);
        assertEquals(0, FineSand.over(-40, 115));
        FineSand.of(chunk).lay(new BlockPos(-40, 71, 115), 5, false);
        assertEquals(0.625, FineSand.over(-40, 115));
        assertEquals(0, FineSand.over(-41, 115), "none beside it");
        assertEquals(0, FineSand.over(-40 + 16, 115), "nor in the same place of another chunk");
        assertNull(FineSand.take(new ChunkPos(0, 0)), "another chunk does not get them");
        FineSand.of(chunk).lay(new BlockPos(-40, 71, 115), 5, true);
        FineSand sand = FineSand.take(chunk);
        assertTrue(sand != null && sand.deep(-40, 115) == 5 && sand.on(-40, 115) == 71 && sand.rock(-40, 115));
        assertNull(FineSand.take(chunk), "they are laid once");
        FineSand.of(chunk).lay(new BlockPos(-40, 71, 115), 5, false);
        FineSand.begin(chunk);
        assertEquals(0, FineSand.over(-40, 115), "a chunk begun again begins with none");
    }
}
