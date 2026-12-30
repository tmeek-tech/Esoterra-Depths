package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 0.49.4: houses, towers and the slopes of the land's own ground that run up to them. */
class BuildingGroundTest {
    private static final int SEA = 63;

    private static BuildingGround.Pad pad(int x0, int z0, int x1, int z1, int foot) { return new BuildingGround.Pad(x0, z0, x1, z1, foot, foot + 7); }

    private static BuildingGround ground(BuildingGround.Land land, BuildingGround.Pad... pads) { return new BuildingGround(5, List.of(pads), land, BuildingGround.REACH); }

    /** Where the ground ends with the buildings on the land. */
    private static double top(BuildingGround g, BuildingGround.Land land, int x, int z) { return BuildingGround.top(List.of(g), land, (a, b) -> 1, SEA, x, z); }

    private static int free(BuildingGround g, BuildingGround.Land land, int x, int z) { return BuildingGround.free(top(g, land, x, z)); }

    private static BuildingGround.Piece house(int x0, int z0, int x1, int z1, int foot) {
        return new BuildingGround.Piece(x0, foot - 1, z0, x1, foot + 7, z1, foot, true, false, x0, z0);
    }

    private static int[] heights(BuildingGround.Land land, BuildingGround.Piece... pieces) {
        return BuildingGround.heights(BuildingGround.built(List.of(pieces), land, SEA), land, SEA);
    }

    // ---- the ground

    @Test
    void groundIsLevelRightUpToTheWallsAndTheLandsOwnFurtherOut() {
        BuildingGround.Land land = (x, z) -> 80 + 0.4 * x;
        BuildingGround g = ground(land, pad(0, 0, 10, 8, 88));
        for (int x = -1; x <= 11; x++) for (int z = -1; z <= 9; z++) assertEquals(88, free(g, land, x, z), x + " " + z);
        for (int x = -60; x <= 70; x++) for (int z = -60; z <= 70; z++) {
            double out = Math.hypot(Math.max(0, Math.max(-1 - x, x - 11)), Math.max(0, Math.max(-1 - z, z - 9)));
            if (out >= BuildingGround.REACH) assertEquals(land.top(x, z), top(g, land, x, z), 1e-9, x + " " + z);
        }
    }

    @Test
    void aHouseThatFitsLeavesTheLandAlone() {
        BuildingGround.Land land = (x, z) -> 70.3;
        BuildingGround g = ground(land, pad(0, 0, 10, 8, 70));
        for (int x = -30; x <= 40; x++) for (int z = -30; z <= 40; z++) assertEquals(70, free(g, land, x, z), x + " " + z);
    }

    @Test
    void aTowerOverTheLandStandsOnASlopeNotOnAWall() {
        BuildingGround.Land land = (x, z) -> 72;
        BuildingGround g = ground(land, pad(0, 0, 15, 15, 80));
        int steep = 0, all = 0;
        for (int x = -30; x <= 45; x++) for (int z = -30; z <= 45; z++) {
            int y = free(g, land, x, z), off = Math.max(Math.abs(free(g, land, x + 1, z) - y), Math.abs(free(g, land, x, z + 1) - y));
            assertTrue(y >= 71 && y <= 81, x + " " + z + ": " + y);
            assertTrue(off <= 3, "a wall " + off + " high at " + x + " " + z);
            if (y > 72 && y < 80) { all++; if (off > 1) steep++; }
        }
        assertTrue(all > 400, "a slope of only " + all + " blocks");
        assertTrue(steep < all / 4, steep + " of " + all + " blocks of the slope are steeper than one can walk up");
    }

    @Test
    void aHouseInAHillHasTheHillComeDownToIt() {
        BuildingGround.Land land = (x, z) -> 90;
        BuildingGround g = ground(land, pad(0, 0, 9, 9, 84));
        for (int k = 0; k <= 9; k++) for (int[] at : new int[][] {{-2, k}, {11, k}, {k, -2}, {k, 11}}) {
            int y = free(g, land, at[0], at[1]);
            assertTrue(y >= 84 && y <= 87, "the ground beside the yard ends at " + y);
        }
    }

    @Test
    void theHillKeepsItsShapeDownToTheWalls() {
        // a hillside with small bumps: beside a house that sits right the bumps are still there
        BuildingGround.Land land = (x, z) -> 80 + 0.5 * x + 2 * Math.sin(z / 3.0);
        BuildingGround g = ground(land, pad(0, 0, 9, 9, 83));
        double least = 1e9, most = -1e9;
        for (int z = -12; z <= 21; z++) { double y = top(g, land, 16, z); least = Math.min(least, y); most = Math.max(most, y); }
        assertTrue(most - least > 2, "bumps of 4 have come down to " + (most - least));
    }

    @Test
    void noNeedleIsHeapedUpBesideACliff() {
        // a ridge as high as the tower, and a drop of 40 right beside it that one corner of the tower hangs over
        BuildingGround.Land land = (x, z) -> z > 12 && x < 14 ? 100 + 0.2 * (z - 12) : 100 - 40 * UpperShapes.clamp((x - 6) / 6.0, 0, 1);
        BuildingGround g = ground(land, pad(0, 0, 15, 15, 100));
        for (int x = -10; x <= 40; x++) for (int z = -10; z <= 40; z++)
            assertTrue(top(g, land, x, z) <= Math.max(land.top(x, z), 100) + 4, x + " " + z + ": " + top(g, land, x, z));
        // and none is cut into a pit where the hill over the tower ends in a hollow
        BuildingGround.Land hollow = (x, z) -> x > 22 ? 98 : 112;
        BuildingGround h = ground(hollow, pad(0, 0, 15, 15, 100));
        for (int x = -10; x <= 40; x++) for (int z = -10; z <= 40; z++)
            assertTrue(top(h, hollow, x, z) >= Math.min(hollow.top(x, z), 100) - 5, x + " " + z + ": " + top(h, hollow, x, z));
    }

    @Test
    void noGroundIsMadeUpOverATallCave() {
        // (one stands open there, and the land has no ground near)
        BuildingGround.Land land = (x, z) -> x >= 13 && x <= 20 ? Double.NaN : 80;
        for (int x1 : new int[]{10, 16}) {
            BuildingGround g = ground(land, pad(0, 0, x1, 8, 84));
            for (int x = -30; x < 50; x++) for (int z = -30; z < 40; z++) {
                double y = top(g, land, x, z);
                if (x >= 13 && x <= 20 && g.on(x, z) == null) assertTrue(Double.isNaN(y), y + " at " + x + " " + z);
                else assertTrue(y > 79 && y < 85, y + " at " + x + " " + z);
            }
            assertTrue(top(g, land, -2, 4) > 82);
            assertTrue(x1 > 13 || top(g, land, 12, 4) > 82);
        }
        BuildingGround.Built b = BuildingGround.built(List.of(house(12, 0, 20, 8, 80)), land, SEA).get(0);
        assertTrue(!b.sheer(land, SEA));
        assertEquals(0, BuildingGround.heights(List.of(b), land, SEA)[0]);
    }

    @Test
    void theLevelGroundEndsInNoStraightLine() {
        // on a cliff's edge: how far out the ground is still level with the tower
        BuildingGround.Land land = (x, z) -> x < 10 ? 100 : 60;
        BuildingGround g = ground(land, pad(0, 0, 9, 40, 100));
        int least = 99, most = 0;
        for (int z = 2; z <= 38; z++) {
            int out = 1;
            while (free(g, land, 9 + out, z) > 97) out++;
            least = Math.min(least, out);
            most = Math.max(most, out);
        }
        assertTrue(least >= 2 && most - least >= 2 && most <= 6, "level for " + least + " to " + most + " blocks");
    }

    @Test
    void aSlopeIsNoFlightOfEvenSteps() {
        // along the middle of a long wall the line where the ground has come down by half is no straight one
        BuildingGround.Land land = (x, z) -> 70;
        BuildingGround g = ground(land, pad(0, 0, 9, 40, 78));
        int least = 99, most = 0;
        for (int z = 5; z <= 35; z++) {
            int out = 1;
            while (free(g, land, 9 + out, z) > 74) out++;
            least = Math.min(least, out);
            most = Math.max(most, out);
        }
        assertTrue(most - least >= 3 && least >= 3 && most <= 20, "half way down from " + least + " to " + most + " blocks out");
    }

    @Test
    void betweenTwoHousesTheGroundGoesFromOneToTheOther() {
        BuildingGround.Land land = (x, z) -> 75;
        BuildingGround g = ground(land, pad(0, 0, 9, 9, 73), pad(22, 0, 31, 9, 79));
        assertEquals(73, free(g, land, 10, 5));
        assertEquals(79, free(g, land, 21, 5));
        for (int x = 10; x < 21; x++) assertTrue(Math.abs(free(g, land, x + 1, 5) - free(g, land, x, 5)) <= 3, "a step at " + x);
    }

    @Test
    void theSameGroundWhicheverWayItIsAskedFor() {
        BuildingGround.Land land = (x, z) -> 80 + 0.3 * x - 0.2 * z;
        BuildingGround a = ground(land, pad(0, 0, 9, 9, 86)), b = ground(land, pad(0, 0, 9, 9, 86));
        for (int x = -20; x <= 30; x += 3) for (int z = -20; z <= 30; z += 3) assertEquals(top(a, land, x, z), top(b, land, x, z), 0);
        assertNull(a.on(11, 5));
        assertNotNull(a.on(10, 5));
    }

    @Test
    void noSlopeRunsOnFartherThanIsKnown() {
        BuildingGround.Land land = (x, z) -> 60;
        BuildingGround g = new BuildingGround(5, List.of(pad(0, 0, 9, 9, 75)), land, 6);
        for (int d = 30; d >= 14; d--) assertEquals(60, free(g, land, 10 + d, 5), "moved " + d + " blocks out");
    }

    // ---- the heights

    @Test
    void aHouseOnItsPlotStaysWhereTheGamePutIt() {
        assertEquals(0, heights((x, z) -> 80, house(0, 0, 9, 9, 80))[0]);
        // a gentle hillside is evened out by its slopes
        assertEquals(0, heights((x, z) -> 80 + 0.4 * x, house(0, 0, 9, 9, 80))[0]);
    }

    @Test
    void aDoorInACleftDoesNotPullTheHouseDown() {
        // a cleft 12 deep at the door, all else at 90
        int up = heights((x, z) -> x < 3 && z < 3 ? 78 : 90, house(0, 0, 12, 12, 78))[0];
        assertTrue(up >= 8 && up <= 12, "went up by " + up);
        // and one on a crag comes down
        int down = heights((x, z) -> x < 3 && z < 3 ? 99 : 88, house(0, 0, 12, 12, 99))[0];
        assertTrue(down <= -7 && down >= -11, "came down by " + -down);
    }

    @Test
    void neighboursMeetEachOther() {
        // two houses 3 blocks apart, on either side of a step of 7
        BuildingGround.Land land = (x, z) -> x < 11 ? 80 : 87;
        int[] up = heights(land, house(0, 0, 9, 9, 80), house(13, 0, 22, 9, 87));
        int apart = 87 + up[1] - 80 - up[0];
        assertTrue(apart >= 2 && apart <= 4, apart + " blocks apart");
        assertTrue(up[0] > 0 && up[1] < 0);
        // with room between them they stay as they are
        up = heights(land, house(-20, 0, -11, 9, 80), house(13, 0, 22, 9, 87));
        assertEquals(0, up[0]);
        assertEquals(0, up[1]);
    }

    @Test
    void nothingSinksUnderTheSea() {
        int[] up = heights((x, z) -> 50, house(0, 0, 9, 9, 66));
        assertTrue(66 + up[0] >= SEA, "stands at " + (66 + up[0]));
    }

    // ---- what goes with what

    @Test
    void whoLivesInAHouseGoesWithIt() {
        BuildingGround.Land land = (x, z) -> 80;
        BuildingGround.Piece street = new BuildingGround.Piece(-8, 79, 3, -1, 80, 5, 80, false, false, 0, 0);
        BuildingGround.Piece house = new BuildingGround.Piece(0, 79, 0, 9, 87, 9, 80, true, false, 0, 4);
        BuildingGround.Piece villager = new BuildingGround.Piece(4, 80, 4, 4, 81, 4, 80, true, true, 4, 4);
        BuildingGround.Piece lamp = new BuildingGround.Piece(-4, 80, 7, -4, 83, 7, 80, true, false, -4, 6);
        List<BuildingGround.Built> built = BuildingGround.built(List.of(street, house, villager, lamp), land, SEA);
        assertEquals(2, built.size());
        assertEquals(List.of(1, 2), built.get(0).pieces());
        assertEquals(1, built.get(0).pads().size());
        assertEquals(List.of(3), built.get(1).pieces());
        assertTrue(built.get(1).pads().isEmpty(), "a lamp needs no yard");
    }

    @Test
    void nobodyBuildsOnTheFaceOfACliff() {
        BuildingGround.Piece house = house(0, 0, 9, 9, 100);
        java.util.function.Predicate<BuildingGround.Land> sheer = land -> BuildingGround.built(List.of(house), land, SEA).get(0).sheer(land, SEA);
        assertTrue(sheer.test((x, z) -> x < 5 ? 120 : 92));
        // but on a hillside as steep as a stair, and by the water over a deep bay
        assertEquals(false, sheer.test((x, z) -> 95 + x));
        assertEquals(false, sheer.test((x, z) -> 95 + 0.7 * x + 0.7 * z));
        BuildingGround.Land bay = (x, z) -> x < 5 ? SEA + 2 : 20;
        assertEquals(false, BuildingGround.built(List.of(house(0, 0, 9, 9, SEA)), bay, SEA).get(0).sheer(bay, SEA));
    }

    @Test
    void aSavedVillageHasTheSameGround() {
        // the game saves the pieces where they were put: worked out again from those, nothing is taken for something else
        BuildingGround.Land land = (x, z) -> 80 + 0.7 * x + 6 * Math.sin(z / 7.0);
        List<BuildingGround.Piece> pieces = new java.util.ArrayList<>();
        for (int i = 0; i < 6; i++) {
            int x = -40 + 15 * i, z = 9 * (i % 3), foot = BuildingGround.free(land.top(x, z)) + (i % 2 == 0 ? 11 : -9);
            pieces.add(house(x, z, x + 9, z + 7, foot));
            pieces.add(new BuildingGround.Piece(x + 4, foot, z + 4, x + 4, foot + 1, z + 4, foot, true, true, x + 4, z + 4));
        }
        List<BuildingGround.Built> built = BuildingGround.built(pieces, land, SEA);
        int[] up = BuildingGround.heights(built, land, SEA);
        List<BuildingGround.Pad> pads = new java.util.ArrayList<>(), again = new java.util.ArrayList<>();
        for (int i = 0; i < up.length; i++) {
            pads.addAll(built.get(i).moved(up[i]).pads());
            for (int k : built.get(i).pieces()) {
                BuildingGround.Piece p = pieces.get(k);
                pieces.set(k, new BuildingGround.Piece(p.x0(), p.y0() + up[i], p.z0(), p.x1(), p.y1() + up[i], p.z1(), p.foot() + up[i], p.rigid(), p.held(), p.jx(), p.jz()));
            }
        }
        assertTrue(java.util.Arrays.stream(up).anyMatch(u -> u != 0));
        for (BuildingGround.Built b : BuildingGround.built(pieces, land, SEA)) again.addAll(b.pads());
        assertEquals(pads, again);
    }

    @Test
    void neitherAnUpperFloorNorACellarNeedsLevelGround() {
        BuildingGround.Land land = (x, z) -> 80;
        BuildingGround.Piece hall = new BuildingGround.Piece(0, 79, 0, 15, 90, 15, 80, true, false, 0, 0);
        BuildingGround.Piece loft = new BuildingGround.Piece(2, 91, 2, 13, 97, 13, 91, true, true, 4, 4);
        BuildingGround.Piece cellar = new BuildingGround.Piece(2, 70, 2, 13, 78, 13, 71, true, true, 4, 4);
        List<BuildingGround.Built> built = BuildingGround.built(List.of(hall, loft, cellar), land, SEA);
        assertEquals(1, built.size());
        assertEquals(List.of(0, 1, 2), built.get(0).pieces());
        assertEquals(List.of(hall.pad()), built.get(0).pads());
    }

    @Test
    void whatLiesDeepUnderTheLandHasNoGroundOfItsOwn() {
        assertTrue(BuildingGround.built(List.of(house(0, 0, 9, 9, 40)), (x, z) -> 80, SEA).get(0).pads().isEmpty());
        // nor what hangs high over it
        assertTrue(BuildingGround.built(List.of(house(0, 0, 9, 9, 120)), (x, z) -> 80, SEA).get(0).pads().isEmpty());
    }

    @Test
    void aHouseOnTheWaterOrACliffsEdgeStandsOnGround() {
        // at the water's height over a deep bay
        assertEquals(1, BuildingGround.built(List.of(house(0, 0, 9, 9, SEA)), (x, z) -> 30, SEA).get(0).pads().size());
        // most of it over a drop of 40
        assertEquals(1, BuildingGround.built(List.of(house(0, 0, 9, 9, 100)), (x, z) -> x < 3 ? 100 : 60, SEA).get(0).pads().size());
    }
}
