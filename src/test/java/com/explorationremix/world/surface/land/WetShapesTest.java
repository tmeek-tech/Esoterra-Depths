package com.explorationremix.world.surface.land;

import com.explorationremix.world.surface.land.MarshPlants.Land;
import com.explorationremix.world.surface.land.MarshPlants.Plant;
import com.explorationremix.world.surface.land.MarshPlants.Site;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The wet lands' shapes (biome overhaul, Phase 5, 0.44.1): the ground of the fens, the open swamp and the Glowcap Isles
 * ({@link WetField}) is part land and part water in every one, its water shallow at the shore and its isles low enough to
 * climb; a giant mushroom ({@link MushroomPlan}) is one whole piece on its stem, closed over the top, inside the chunks a
 * feature may write to; and each land's own plants stand in their own places ({@link MarshPlants}).
 */
class WetShapesTest {
    private static final int WATER = 62, N = 192;

    private static WetField field(WetField.Pattern p, long seed) {
        return new WetField(p, new Perlin(seed), new Perlin(seed + 1), new Perlin(seed + 2), seed, WATER);
    }

    @Test
    void everyWetLandIsPartLandAndPartShallowWater() {
        // the least and the most of each that is land
        double[][] shares = {{.3, .62}, {.28, .6}, {.24, .55}};
        for (WetField.Pattern p : WetField.Pattern.values()) {
            for (long seed = 1; seed <= 4; seed++) {
                WetField f = field(p, seed);
                int dry = 0, steps = 0;
                int[][] top = new int[N][N];
                double[][] land = f.land(0, 0, N);
                // a chunk's own columns are the same whichever square asks for them
                double[][] chunk = f.land(47, 95, 18);
                for (int i = 0; i < 18; i++) for (int j = 0; j < 18; j++) assertEquals(land[47 + i][95 + j], chunk[i][j]);
                for (int x = 0; x < N; x++) {
                    for (int z = 0; z < N; z++) {
                        double d = land[x][z];
                        // the pack's swamps lie a few blocks under the sea, its mushroom fields as many over it
                        int t = top[x][z] = f.top(x, z, d, p == WetField.Pattern.DOMES ? WATER + 6 : WATER - 3, 1);
                        assertEquals(t, field(p, seed).top(x, z, d, p == WetField.Pattern.DOMES ? WATER + 6 : WATER - 3, 1));
                        if (d >= 0) assertTrue(t >= WATER && t <= WATER + 10, p + " stands at " + t);
                        else assertTrue(t < WATER && t >= WATER - 6, p + " lies at " + t);
                        if (d >= 0) dry++;
                        // where the land takes no share the ground stays as it was, and half way in it is half way there
                        assertEquals(WATER + 9, f.top(x, z, d, WATER + 9, 0));
                        assertTrue(Math.abs(f.top(x, z, d, WATER + 6, .5) - (t + WATER + 6) / 2.0) <= 3.5);
                    }
                }
                for (int x = 1; x < N; x++) {
                    for (int z = 0; z < N; z++) {
                        if (Math.abs(top[x][z] - top[x - 1][z]) > 2) steps++;
                        // a bank meets the water at its own level
                        if (top[x][z] >= WATER && top[x - 1][z] < WATER) assertEquals(WATER, top[x][z], p + " stands sheer over the water at " + x + " " + z);
                        if (top[x][z] < WATER && top[x - 1][z] >= WATER) assertEquals(WATER, top[x - 1][z], p + " stands sheer over the water at " + x + " " + z);
                    }
                }
                double share = dry / (double) (N * N);
                double[] want = shares[p.ordinal()];
                assertTrue(share > want[0] && share < want[1], p + " seed " + seed + " is land by " + share);
                assertTrue(steps < N * N / 60, p + " has " + steps + " sheer steps");
                for (int x = 1; x < N - 1; x++) {
                    for (int z = 1; z < N - 1; z++) {
                        if (top[x][z] < WATER) continue;
                        boolean whole = false;
                        for (int i = x - 1; i <= x; i++) for (int j = z - 1; j <= z; j++) whole |= top[i][j] >= WATER && top[i + 1][j] >= WATER && top[i][j + 1] >= WATER && top[i + 1][j + 1] >= WATER;
                        assertTrue(whole, p + " has a sliver of ground at " + x + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void deepWaterAndHighGroundOutsideAreLeftAlone() {
        for (WetField.Pattern p : WetField.Pattern.values()) {
            WetField f = field(p, 7);
            double[][] land = f.land(0, 0, 64);
            for (int x = 0; x < 64; x++)
                for (int z = 0; z < 64; z++) {
                    double d = land[x][z];
                    assertEquals(WATER - 30, f.top(x, z, d, WATER - 30, 1), "raised out of the deep");
                    // open water is never filled up to make a shallow of it
                    if (d < -4) assertTrue(f.top(x, z, d, WATER - 8, 1) <= WATER - 5);
                }
        }
    }

    @Test
    void aGiantMushroomIsOneWholePieceOnItsStem() {
        for (MushroomPlan.Shape shape : MushroomPlan.Shape.values()) {
            for (int radius = 2; radius <= 9; radius++) {
                for (int k = 0; k < 24; k++) {
                    int height = shape == MushroomPlan.Shape.BUTTON ? 1 + k % 3 : 2 + radius / 2 + k % 9;
                    boolean halves = k % 2 == 0;
                    MushroomPlan plan = MushroomPlan.build(shape, height, radius, .3 * (k % 5) / 4, halves, RandomSource.create(31L * k + radius));
                    String what = shape + " radius " + radius + " height " + height + " try " + k;
                    int stem = 0, gills = 0;
                    for (Map.Entry<BlockPos, MushroomPlan.Part> e : plan.blocks.entrySet()) {
                        BlockPos p = e.getKey();
                        assertTrue(Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) <= MushroomPlan.REACH, what + " reaches to " + p);
                        assertTrue(p.getY() >= -5 && p.getY() < height + 17, what + " at " + p);
                        if (e.getValue() == MushroomPlan.Part.STEM) stem++;
                        if (e.getValue() == MushroomPlan.Part.GILLS) gills++;
                        if (!halves) assertNotEquals(MushroomPlan.Part.HALF, e.getValue());
                        // nothing lies on a half block
                        if (e.getValue() == MushroomPlan.Part.HALF) assertFalse(plan.blocks.containsKey(p.above()), what + " has a gap over " + p);
                    }
                    assertTrue(shape == MushroomPlan.Shape.BUTTON || stem > 0, what + " has no stem");
                    assertTrue(radius < 3 || gills > 0, what + " has no flesh");
                    assertTrue(plan.blocks.get(BlockPos.ZERO) == MushroomPlan.Part.STEM || shape == MushroomPlan.Shape.BUTTON, what + " has no foot");
                    assertEquals(plan.blocks.size(), touching(plan, false), what + " is in pieces");
                    int below = 0;
                    for (Map.Entry<BlockPos, MushroomPlan.Part> e : plan.blocks.entrySet()) if (e.getValue() == MushroomPlan.Part.STEM && e.getKey().getY() < plan.rim) below++;
                    if (below > 0) assertEquals(below, touching(plan, true), what + " has a broken stem");
                }
            }
        }
    }

    /**
     * How many blocks hang together, from any one of them: by a side or an edge, as the rings of a steep cap do; or, by
     * their sides alone, of the stem's under the cap.
     */
    private static int touching(MushroomPlan plan, boolean stem) {
        Set<BlockPos> left = new HashSet<>();
        for (Map.Entry<BlockPos, MushroomPlan.Part> e : plan.blocks.entrySet()) if (!stem || e.getValue() == MushroomPlan.Part.STEM && e.getKey().getY() < plan.rim) left.add(e.getKey());
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        BlockPos first = left.iterator().next();
        next.add(first);
        left.remove(first);
        int n = 0;
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            n++;
            for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1)))
                if (q.distManhattan(p) <= (stem ? 1 : 2) && left.remove(q)) next.add(q.immutable());
        }
        return n;
    }

    /** From straight above and from any side a cap shows its skin, and from below its flesh. */
    @Test
    void aCapShowsSkinOutsideAndFleshInside() {
        MushroomPlan dome = MushroomPlan.build(MushroomPlan.Shape.DOME, 7, 5, 0, false, RandomSource.create(5));
        int out = 0;
        for (Map.Entry<BlockPos, MushroomPlan.Part> e : dome.blocks.entrySet()) {
            if (e.getValue() == MushroomPlan.Part.STEM) continue;
            BlockPos p = e.getKey();
            assertTrue(dome.skinned(p, Direction.UP));
            assertFalse(dome.skinned(p, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) {
                // a side that looks away from the cap's middle, with nothing of the cap beyond it
                boolean open = d.getStepX() * (p.getX() - dome.capX) + d.getStepZ() * (p.getZ() - dome.capZ) > .6;
                for (int k = 1; k < 14 && open; k++) open = !dome.blocks.containsKey(p.relative(d, k));
                if (open) {
                    out++;
                    assertTrue(dome.skinned(p, d), "flesh on the outside at " + p + " " + d);
                }
            }
        }
        assertTrue(out > 60);
    }

    @Test
    void eachWetLandGrowsItsOwn() {
        MarshPlants beds = new MarshPlants(8675309L);
        Random r = new Random(4);
        int[][] turf = new int[Land.values().length][Plant.values().length], water = new int[Land.values().length][Plant.values().length];
        for (int x = 0; x < 256; x++)
            for (int z = 0; z < 256; z++)
                for (Land land : Land.values()) {
                    turf[land.ordinal()][beds.pick(x, z, Site.TURF, land, false, r.nextFloat()).ordinal()]++;
                    water[land.ordinal()][beds.pick(x, z, Site.DEEP, land, false, r.nextFloat()).ordinal()]++;
                }
        for (Land land : Land.values()) {
            // the fens' cottongrass stands in the open lands beside them too (0.46.2), in smaller drifts, and not under the cypresses
            int cotton = turf[land.ordinal()][Plant.COTTONGRASS.ordinal()];
            if (land == Land.CYPRESS) assertEquals(0, cotton);
            else if (land != Land.FEN) assertTrue(cotton > 65536 * .02 && cotton < turf[Land.FEN.ordinal()][Plant.COTTONGRASS.ordinal()], land + " cottongrass " + cotton);
            for (Plant p : Plant.values()) {
                boolean floats = p == Plant.DUCKWEED || p == Plant.LILY;
                if (floats) assertEquals(0, turf[land.ordinal()][p.ordinal()], p + " on dry land");
                else if (p != Plant.NONE) assertEquals(0, water[land.ordinal()][p.ordinal()], p + " on open water");
            }
            assertTrue(water[land.ordinal()][Plant.NONE.ordinal()] > 65536 * (land == Land.CYPRESS ? .4 : .6), land + " leaves no open water");
        }
        // drifts of cotton over about a quarter of the fens; lilies in the open swamp, and orchids here and there
        int cotton = turf[Land.FEN.ordinal()][Plant.COTTONGRASS.ordinal()];
        assertTrue(cotton > 65536 * .1 && cotton < 65536 * .35, "cottongrass " + cotton);
        int orchids = turf[Land.SWAMP.ordinal()][Plant.ORCHID.ordinal()];
        assertTrue(orchids > 0 && orchids < 65536 * .04, "orchids " + orchids);
        assertTrue(water[Land.SWAMP.ordinal()][Plant.LILY.ordinal()] > 65536 * .06);
    }
}
