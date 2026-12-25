package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The gap that buildings keep from the ways into the caves (0.45.9, {@link RimGap}): what it lets stand has whole ground all round, it refuses
 * nothing that stands far enough off, and the room it takes from a village is that ground and little more.
 */
class RimGapTest {
    /** Pits and long mouths strewn over a land. */
    private static RimGap.Out openings(Random r) {
        List<double[]> all = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            double x = r.nextInt(200), z = r.nextInt(200), a = Math.PI * r.nextDouble(), half = r.nextBoolean() ? 0 : 6 + r.nextInt(12);
            all.add(new double[]{x - half * Math.cos(a), z - half * Math.sin(a), x + half * Math.cos(a), z + half * Math.sin(a), 0.6 + 8 * r.nextDouble()});
        }
        return (x, z) -> all.stream().mapToDouble(o -> RuinTowns.toSegment(x, z, o[0], o[1], o[2], o[3]) - o[4]).min().orElseThrow();
    }

    @Test
    void whatIsClearHasWholeGroundAllRoundAndNothingElseIsRefused() {
        Random r = new Random(5);
        int clear = 0, refused = 0;
        for (int land = 0; land < 20; land++) {
            RimGap.Out out = openings(r);
            for (int i = 0; i < 400; i++) {
                int x0 = r.nextInt(200), z0 = r.nextInt(200), x1 = x0 + r.nextInt(24), z1 = z0 + r.nextInt(24);
                double least = 99;
                for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) least = Math.min(least, out.at(x, z));
                boolean is = RimGap.clear(out, x0, z0, x1, z1);
                assertEquals(least >= RimGap.GAP, is, "a building from " + x0 + " " + z0 + " to " + x1 + " " + z1 + ", " + least + " from an opening");
                if (is) clear++;
                else refused++;
            }
        }
        System.out.println(clear + " buildings clear, " + refused + " refused");
        assertTrue(clear > 1000 && refused > 1000);
    }

    @Test
    void theRoomTakenFromAVillageIsTheOpeningsAndTheGapRoundThem() {
        Random r = new Random(6);
        for (int land = 0; land < 20; land++) {
            RimGap.Out out = openings(r);
            int x0 = r.nextInt(9) - 20, z0 = r.nextInt(9) - 20, x1 = x0 + 200 + r.nextInt(9), z1 = z0 + 200 + r.nextInt(9);
            List<int[]> taken = RimGap.openings(out, x0, z0, x1, z1);
            int[][] times = new int[x1 - x0 + 8][z1 - z0 + 8];
            for (int[] b : taken) for (int x = b[0]; x < b[2]; x++) for (int z = b[1]; z < b[3]; z++) times[x - x0][z - z0]++;
            for (int x = x0; x < x1; x++) for (int z = z0; z < z1; z++) {
                int n = times[x - x0][z - z0];
                assertTrue(n <= 1, "taken twice at " + x + " " + z);
                if (out.at(x, z) < RimGap.GAP) assertEquals(1, n, out.at(x, z) + " from an opening at " + x + " " + z + " and free");
                if (n == 1) assertTrue(out.at(x, z) < RimGap.GAP + 4.5, out.at(x, z) + " from an opening at " + x + " " + z + " and taken");
            }
            assertTrue(taken.size() < 160, taken.size() + " rectangles");
        }
    }
}
