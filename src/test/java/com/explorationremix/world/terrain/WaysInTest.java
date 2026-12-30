package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.UpperShapes.Col;
import net.minecraft.util.Mth;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the ways into the caves as the land meets them (0.45.8, Taran: "tune cave entrances to each biome so that caves
 * fit naturally into the landscape"), in the made-up world of {@link EntrancesTest} with rims as soft as they get and with
 * none soft:
 * <ul>
 *     <li>{@link UpperShapes#wayIn} finds every column whose ground is open to the sky, and only those;</li>
 *     <li>the land's own biome runs down an open way to its floor, and the Root Vaults begin under the roof; whichever cell
 *     round a floor in the open the game reads, it is the land's;</li>
 *     <li>a rim is measured the same from either side: under 0 over an opening, over 0 beside it, without jumps;</li>
 *     <li>slumped rims and banks are slopes: open to the sky all the way up, never under the way's floor, and a soft
 *     world has many of them where a sheer one has none;</li>
 *     <li>a slope runs out level with the land also where the pack's real ground lies higher or lower than the shapes take it
 *     for, and what lies on it is the land's right to its edge;</li>
 *     <li>how far something built stands off a way in counts the slopes too, so {@code KeepOff} leaves whole ground between;</li>
 *     <li>a way lies open to the sky or has a thick roof, also where the pack's ground lies higher than the shapes take it
 *     for, and the game's blend between its noise cells cuts all of it as worked out.</li>
 * </ul>
 */
class WaysInTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, HALF = 560;
    private static final Overhead SHEER = new EntrancesTest.World(), SOFT = new Soft(1);

    /** {@link EntrancesTest.World} with rims this soft, its land so many blocks lower. */
    record Soft(double softness, int lower) implements Overhead {
        private static final EntrancesTest.World W = new EntrancesTest.World();

        Soft(double softness) { this(softness, 0); }

        @Override
        public Surface at(int x, int z) {
            Surface s = W.at(x, z);
            return lower == 0 ? s : new Surface(s.y() - lower, s.trees(), s.wet(), s.ravineOk(), s.cover(), s.cold(), s.sea());
        }

        @Override public double packDensity(int x, int y, int z) { return W.packDensity(x, y + lower, z); }

        @Override public double softRims(int x, int z) { return softness; }
    }

    /** The top block of rock at a column under open sky, or MIN_VALUE where its ground is whole. */
    private static int sunkenTop(UpperShapes s, int x, int z) {
        int y = (int) Math.floor(s.column(x, z).gF) + 1;
        if (s.carve(x, y, z) >= 0) return Integer.MIN_VALUE;
        while (s.carve(x, y - 1, z) < 0) y--;
        return y - 1;
    }

    @Test
    void everyOpeningIsAWayIn() {
        for (long seed : SEEDS) {
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, SOFT);
            int mouths = 0, pits = 0, sunken = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                int way = s.wayIn(x, z), top = sunkenTop(s, x, z);
                if (way == UpperShapes.NO_WAY_IN) {
                    assertEquals(Integer.MIN_VALUE, top, "open to the sky at " + x + " " + z + " but no way in: " + s.describe(x, z));
                    continue;
                }
                assertNotEquals(Integer.MIN_VALUE, top, "a way in at " + x + " " + z + " with whole ground: " + s.describe(x, z));
                if (way == UpperShapes.MOUTH) mouths++;
                else pits++;
                if (s.sunken(x, z, top)) sunken++;
            }
            System.out.printf("seed %d: %d columns of mouths and %d of pits in %d x %d, %d of them more than a step down%n", seed, mouths, pits, 2 * HALF,
                    2 * HALF, sunken);
            assertTrue(mouths > 1500 && pits > 1500, mouths + " and " + pits);
            assertTrue(sunken > 0.8 * (mouths + pits), sunken + " of " + (mouths + pits));
        }
    }

    @Test
    void theLandRunsDownTheOpenWays() {
        for (long seed : SEEDS) {
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, SOFT);
            int ways = 0, roofed = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                if (s.wayIn(x, z) != UpperShapes.MOUTH) continue;
                ways++;
                int top = sunkenTop(s, x, z);
                for (int y = top; y <= (int) s.column(x, z).gF + 1; y++)
                    assertNull(s.areaAt(x, y, z), "the caves' biome in the open at " + x + " " + y + " " + z + ": " + s.describe(x, z));
                assertTrue(s.landReaches(x, z) <= top, "the land's ground stops at " + s.landReaches(x, z) + " over the floor " + top + " at " + x + " " + z);
                double shade = s.wayShade(x, z);
                assertTrue(shade >= 0 && shade <= 1);
                if (shade > 0.9) roofed++;
            }
            assertTrue(ways > 1500, "only " + ways);
            assertTrue(roofed > 0, "no way ever nears its roof");
        }
    }

    /**
     * What biome the game may read for a floor under the open sky is the land's (0.48.9): it takes one of the eight cells of four
     * blocks round the block. Until then the cave's came up to one floor in six, and there lay its turf and not the land's ground.
     */
    @Test
    void theLandsBiomeHoldsDownToTheFloors() {
        for (long seed : SEEDS) {
            UpperShapes s = new UpperShapes(seed, PACK_FLOOR, SOFT);
            int floors = 0, caves = 0, deep = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                int reach = s.landReaches(x, z);
                if (reach == Integer.MIN_VALUE) continue;
                int top = sunkenTop(s, x, z);
                // (in a sinkhole's shaft, beside its slopes, the ground lies at its foot)
                if (top < reach) continue;
                floors++;
                boolean land = true;
                for (int k = 0; k < 8; k++)
                    land &= s.landHolds(((x - 2 >> 2) + (k & 1)) * 4 + 2, ((top - 2 >> 2) + (k >> 1 & 1)) * 4 + 2, ((z - 2 >> 2) + (k >> 2)) * 4 + 2);
                if (!land) caves++;
                if (s.landHolds(x, reach - 12, z)) deep++;
            }
            System.out.printf("seed %d: %d floors in the open, %d of them may read a cave's biome%n", seed, floors, caves);
            assertTrue(floors > 3000, "only " + floors);
            assertTrue(caves < 0.005 * floors, caves + " of " + floors + " floors in the open may read a cave's biome");
            assertTrue(deep < 0.02 * floors, "the land's biome runs far under " + deep + " of " + floors + " floors");
        }
    }

    @Test
    void rimsMeasureTheWayOut() {
        for (Overhead w : new Overhead[]{SHEER, SOFT}) {
            UpperShapes s = new UpperShapes(8675309L, PACK_FLOOR, w);
            int in = 0, whole = 0, near = 0, jumps = 0, steps = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                double d = s.rimOut(x, z);
                int way = s.wayIn(x, z);
                if (d < -1.5) {
                    in++;
                    // (the roughness of a way's roof can close it where it only just comes through the ground)
                    if (way == UpperShapes.NO_WAY_IN) whole++;
                }
                // past the widest slope the ground is whole
                if (d > UpperShapes.SLUMP_WIDTH + 3) assertEquals(UpperShapes.NO_WAY_IN, way, "open " + d + " out from the rim at " + x + " " + z + ": " + s.describe(x, z));
                if (d < 8) {
                    near++;
                    double e = s.rimOut(x + 1, z);
                    if (e < 8) {
                        steps++;
                        if (Math.abs(e - d) > 3) jumps++;
                    }
                }
            }
            System.out.printf("%d columns inside a rim (%d of them whole ground), %d within 8 of one, %d of %d steps jump over 3%n", in, whole, near, jumps,
                    steps);
            assertTrue(in > 1000 && near > 1.5 * in, in + " and " + near);
            assertTrue(whole < 0.02 * in, whole + " columns of whole ground inside a rim, of " + in);
            assertTrue(jumps < 0.03 * steps, jumps + " of " + steps);
        }
    }

    /** What is built keeps a few blocks off by {@link UpperShapes#openingOut} (0.45.9): whatever is open lies inside it, slopes and all. */
    @Test
    void whatIsBuiltStandsOnWholeGround() {
        for (Overhead w : new Overhead[]{SHEER, SOFT}) {
            UpperShapes s = new UpperShapes(12345L, PACK_FLOOR, w);
            int open = 0, near = 0, jumps = 0, slopes = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                double d = s.openingOut(x, z);
                assertTrue(d <= s.rimOut(x, z));
                if (sunkenTop(s, x, z) != Integer.MIN_VALUE) {
                    open++;
                    if (s.rimOut(x, z) >= 1.5) slopes++;
                    assertTrue(d < 1.5, "open to the sky " + d + " blocks out at " + x + " " + z + ": " + s.describe(x, z));
                }
                if (d < 6) {
                    near++;
                    double e = s.openingOut(x + 1, z);
                    if (e < UpperShapes.SOLID && Math.abs(e - d) > 4) jumps++;
                }
            }
            System.out.printf("%d columns open, %d of them slopes past the rim itself, %d within 6 of them; %d steps jump over 4%n", open, slopes, near, jumps);
            assertTrue(open > 3000 && near > 1.5 * open, open + " and " + near);
            assertTrue(jumps < 0.03 * near, jumps + " of " + near);
        }
    }

    @Test
    void softRimsLieInSlopes() {
        for (long seed : SEEDS) {
            UpperShapes sheer = new UpperShapes(seed, PACK_FLOOR, SHEER), soft = new UpperShapes(seed, PACK_FLOOR, SOFT);
            int opened = 0, deep = 0, more = 0, walls = 0, lowered = 0;
            for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
                int a = sunkenTop(sheer, x, z), b = sunkenTop(soft, x, z);
                if (a != Integer.MIN_VALUE) {
                    // a slope may take down a ledge or a lip over what was open already, or the side of a way as low as its floor
                    if (b == a) continue;
                    Col c = soft.column(x, z);
                    assertTrue(b < a && (sheer.carve(x, b + 1, z) < 0 || b >= Math.floor(c.wYc[0] - 0.6 * c.wHh[0]) - 1), "a soft rim changed the floor of a way in at " + x + " " + z + ": " + a
                            + " to " + b + "; " + soft.describe(x, z));
                    lowered++;
                    continue;
                }
                if (b == Integer.MIN_VALUE) continue;
                opened++;
                Col c = soft.column(x, z);
                double drop = c.gF + UpperShapes.REAL_GROUND - b;
                // no slope digs deeper than the deepest slump: under that it only took the lip off a shaft or a way
                if (drop > UpperShapes.SLUMP_DEPTH + UpperShapes.REAL_GROUND + 2) {
                    assertTrue(sheer.carve(x, b + 1, z) < 0, "a slope " + drop + " deep at " + x + " " + z + ": " + soft.describe(x, z));
                    deep++;
                    continue;
                }
                // a slope, not a stair of cliffs: how far it rises or falls to the next block
                int e = sunkenTop(soft, x + 1, z);
                if (e != Integer.MIN_VALUE && e > b - 6 && sunkenTop(sheer, x + 1, z) == Integer.MIN_VALUE) {
                    more++;
                    if (Math.abs(e - b) > 2) walls++;
                }
            }
            System.out.printf("seed %d: %d columns of slopes (and %d where the way in is lower), %d where only a lip came down, %d of %d steps along them "
                    + "over 2 blocks%n", seed, opened, lowered, deep, walls, more);
            assertTrue(opened > 1200, "only " + opened + " columns slumped");
            assertTrue(deep < 0.15 * opened, deep + " of " + opened);
            assertTrue(walls < 0.05 * more, walls + " of " + more);
        }
    }

    /** Over land that lies low beside its rivers: no slope runs down to their water, where they would break in over it. */
    @Test
    void slopesStayOverTheSea() {
        UpperShapes sheer = new UpperShapes(8675309L, PACK_FLOOR, new Soft(0, 24)), soft = new UpperShapes(8675309L, PACK_FLOOR, new Soft(1, 24));
        int slopes = 0, low = 0;
        for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
            int b = sunkenTop(soft, x, z);
            if (b == Integer.MIN_VALUE || sunkenTop(sheer, x, z) != Integer.MIN_VALUE) continue;
            slopes++;
            if (soft.column(x, z).gF < 70) low++;
            // (but where only a lip came down)
            assertTrue(b >= 63 || sheer.carve(x, b + 1, z) < 0, "a slope down to " + b + " at " + x + " " + z + ": " + soft.describe(x, z));
        }
        System.out.printf("%d columns of slopes in low land, %d where it lies under 70%n", slopes, low);
        assertTrue(slopes > 500 && low > 100, slopes + " and " + low);
    }

    /** A pack whose real ground lies from 3 blocks under to 7 over what the shapes take it for, as smooth as the game's own. */
    private static double realGround(int x, int z) {
        return 92 + 6 * Math.sin(x / 47.0) + 5 * Math.cos(z / 39.0) + 2 * Math.sin((x + z) / 13.0) + 4 * Math.sin(x / 31.0) * Math.cos(z / 27.0) + Math.sin((x - z) / 9.0);
    }

    /** How many blocks of the real ground's top are gone at a column. */
    private static int cut(UpperShapes s, int x, int z) {
        int y = (int) Math.ceil(realGround(x, z)) - 1, n = 0;
        while (n < 40 && s.carve(x, y - n, z) < 0) n++;
        return n;
    }

    /**
     * A slope runs out level with the land wherever that lies (0.49.0): the ground the shapes follow is a guess, and until then a
     * step of bare soil as high as the guess was off ran all round the slopes of sinkholes and sunken ways. What lies on the slope is
     * the land's own right to where it breaks off over a shaft, never the cave's floor.
     */
    @Test
    void slopesRunOutAtTheRealGround() {
        UpperShapes.Pack land = (x, y, z) -> Mth.clamp((realGround(x, z) - y) / 8, -1, 1);
        UpperShapes sheer = new UpperShapes(8675309L, PACK_FLOOR, SHEER, null, land), soft = new UpperShapes(8675309L, PACK_FLOOR, SOFT, null, land);
        int slopes = 0, edge = 0, steps = 0, high = 0, floors = 0;
        for (int x = -HALF; x < HALF; x++) for (int z = -HALF; z < HALF; z++) {
            assertEquals(realGround(x, z) - 0.5, soft.openingOut(x, z) < 6 ? soft.landLevel(x, z) : realGround(x, z) - 0.5, 1e-6);
            if (soft.openingOut(x, z) > 1.5) continue;
            int b = cut(soft, x, z);
            if (b == 0 || cut(sheer, x, z) > 0) continue;
            // (over a way or a shaft the last of its roof comes down with the slope: there the land ends in a brow)
            Col c = soft.column(x, z);
            int top = (int) Math.ceil(realGround(x, z)) - 1 - b;
            if (top + 1 < (c.sNear && c.slOut < 0 ? c.slY : c.bkY) - 1) continue;
            slopes++;
            for (int y = top; y > top - 2; y--) if (soft.openWall(x, y, z)) floors++;
            for (int k = 0; k < 4; k++) {
                if (cut(soft, x + (k == 0 ? 1 : k == 1 ? -1 : 0), z + (k == 2 ? 1 : k == 3 ? -1 : 0)) > 0) continue;
                edge++;
                if (b > 1) steps++;
                if (b > 2) high++;
            }
        }
        System.out.printf("%d columns of slopes, their edge %d blocks long: %d of it a step of 2 blocks or more, %d of 3 or more; %d blocks of a cave's floor on them%n",
                slopes, edge, steps, high, floors);
        assertTrue(slopes > 5000 && edge > 1000, slopes + " and " + edge);
        assertTrue(steps < 0.2 * edge, steps + " of " + edge);
        assertTrue(high < 0.08 * edge, high + " of " + edge);
        assertEquals(0, floors);
    }

    /**
     * What is built stands on the land as it is seen from above (0.49.4): on the roof of a cave that runs close under it and not on that cave's floor,
     * on a crag's top and on the floor of a tall open cave, however far off the guess lies, and nowhere where there is no ground.
     */
    @Test
    void theGroundSeenFromAboveIsTheRealOne() {
        UpperShapes.Pack land = (x, y, z) -> {
            double under = realGround(x, z) + shift(x) - y;
            // a cave 9 blocks high under 3 of rock
            return Mth.clamp((x < 0 ? Math.min(under, Math.abs(under - 7.5) - 4.5) : under) / 8, -1, 1);
        };
        UpperShapes s = new UpperShapes(8675309L, PACK_FLOOR, SOFT, null, land);
        int floors = 0;
        for (int x = -HALF; x < HALF; x += 3) for (int z = -HALF; z < HALF; z += 3) {
            if (shift(x) < -100) assertTrue(Double.isNaN(s.groundTop(x, z)), "ground at " + x + " " + z);
            else assertEquals(realGround(x, z) + shift(x) + 0.5, s.groundTop(x, z), 1e-6, "at " + x + " " + z);
            if (x < 0 && s.landLevel(x, z) < realGround(x, z) - 2) floors++;
        }
        System.out.printf("%d of %d columns took the cave's floor for the land before%n", floors, (HALF / 3) * (2 * HALF / 3));
        assertTrue(floors > 100, floors + "");
    }

    /** How far over the land the ground lies there: as it is, up a crag, down in a tall cave, none at all. */
    private static double shift(int x) { return x < 100 ? 0 : x < 200 ? 25 : x < 300 ? -40 : -200; }

    /**
     * Over a mouth's open way nothing is left up to {@link UpperShapes#WAY_SKY} blocks over the ground the shapes follow, as
     * the pack's own often lies higher, but for a lip of turf along its edge, and where the way has a roof it is a thick one:
     * skins of turf hung over the ways before. And the game cuts the ways, the banks and the slumps as they are worked out here: it blends the cut between
     * every fourth block and every eighth height, and works it out block by block only where the blend is within {@code far}
     * of an opening (less where the shapes don't merge with the pack's caves).
     */
    @Test
    void theWaysLieOpenToTheSky() {
        UpperShapes s = new UpperShapes(8675309L, PACK_FLOOR, SOFT);
        double[] far = {0.999, 0.6};
        int ways = 0, roofs = 0, lips = 0, thin = 0, blocks = 0;
        String skin = null;
        int[] odd = new int[2];
        String[] first = new String[2];
        for (int cx = -HALF; cx < HALF; cx += 16) for (int cz = -HALF; cz < HALF; cz += 16) {
            boolean any = false;
            int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            for (int x = cx; x < cx + 16; x++) for (int z = cz; z < cz + 16; z++) {
                Col c = s.column(x, z);
                int ground = (int) Math.floor(c.gF), way = s.wayIn(x, z);
                low = Math.min(low, ground);
                high = Math.max(high, ground);
                any |= way != UpperShapes.NO_WAY_IN;
                if (way == UpperShapes.PIT || c.mouth <= 0 || !c.wOn[0]) continue;
                if (roofed(s, x, z)) roofs++;
                else if (openToTheSky(s, x, z)) ways++;
                else {
                    // a lip of turf, which thick ground close by holds
                    lips++;
                    boolean held = false;
                    for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) held |= dx * dx + dz * dz <= 4 && roofed(s, x + dx, z + dz);
                    if (!held) {
                        thin++;
                        if (skin == null) skin = x + " " + z + ": " + s.describe(x, z);
                    }
                }
            }
            if (!any) continue;
            int y0 = Math.floorDiv(low - 10, 8) * 8, rows = (high + 5 - y0) / 8 + 1;
            double[][][] corner = new double[5][rows + 1][5];
            for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) for (int j = 0; j <= rows; j++)
                corner[i][j][k] = density(s, cx + 4 * i, y0 + 8 * j, cz + 4 * k);
            for (int i = 0; i < 16; i++) for (int k = 0; k < 16; k++) for (int y = y0; y < s.column(cx + i, cz + k).gF + 4; y++) {
                int a = i >> 2, b = (y - y0) >> 3, c = k >> 2;
                double blend = Mth.lerp3((i & 3) / 4.0, ((y - y0) & 7) / 8.0, (k & 3) / 4.0, corner[a][b][c], corner[a + 1][b][c],
                        corner[a][b + 1][c], corner[a + 1][b + 1][c], corner[a][b][c + 1], corner[a + 1][b][c + 1], corner[a][b + 1][c + 1], corner[a + 1][b + 1][c + 1]);
                boolean open = density(s, cx + i, y, cz + k) < 0;
                blocks++;
                for (int m = 0; m < 2; m++) {
                    if (blend <= far[m] && blend >= -0.6 || blend < 0 == open) continue;
                    if (odd[m]++ == 0) first[m] = (cx + i) + " " + y + " " + (cz + k) + (open ? " is left whole, " : " is cut, ") + blend + ": " + s.describe(cx + i, cz + k);
                }
            }
        }
        System.out.printf("%d columns of open ways, %d of lips over them (%d held by nothing thick, the first %s), %d roofed; of %d blocks round the ways in %d are not cut "
                + "as worked out, %d in worlds that don't merge%n", ways, lips, thin, skin, roofs, blocks, odd[0], odd[1]);
        assertTrue(ways > 1500 && roofs > 1500, ways + " and " + roofs);
        assertTrue(thin < 0.01 * lips, thin + " of " + lips + ", the first " + skin);
        // (11 of 2.2 million since 0.48.9, 9 before: tops of spurs of rock over the ground the shapes follow, so nothing hangs over them)
        assertTrue(odd[0] < 15, odd[0] + ", the first " + first[0]);
        assertTrue(odd[1] < 200, odd[1] + ", the first " + first[1]);
    }

    /** Whether nothing is left over a column from a block over the ground up. */
    private static boolean openToTheSky(UpperShapes s, int x, int z) {
        int ground = (int) Math.floor(s.column(x, z).gF);
        for (int y = ground + 1; y < ground + UpperShapes.WAY_SKY - 1; y++) if (s.carve(x, y, z) >= 0) return false;
        return true;
    }

    /** Whether a column's ground is whole for ROOF_LEAST blocks down from where the pack's lies. */
    private static boolean roofed(UpperShapes s, int x, int z) {
        double ground = s.column(x, z).gF;
        for (int y = (int) Math.ceil(ground + UpperShapes.REAL_GROUND - UpperShapes.ROOF_LEAST); y <= Math.floor(ground) + 1; y++) if (s.carve(x, y, z) < 0) return false;
        return true;
    }

    /** The cut at a block on the game's scale: -1 open to 1 solid. */
    private static double density(UpperShapes s, int x, int y, int z) { return Math.max(-1, Math.min(1, s.carve(x, y, z) / 8)); }

    /**
     * Hardly any ground is left loose over the ways in, with sheer rims or soft ones: a tooth between two banks, the tip of a
     * lip now and then (which the rims' feature takes away in the game, as it does what the pack's own ground leaves).
     */
    @Test
    void nothingFloatsOverTheBanks() {
        int sheer = loose(new UpperShapes(8675309L, PACK_FLOOR, SHEER)), soft = loose(new UpperShapes(8675309L, PACK_FLOOR, SOFT));
        assertTrue(sheer < 40 && soft < 40, soft + " loose blocks over soft rims, " + sheer + " over sheer ones");
    }

    private static int loose(UpperShapes s) {
        int boxes = 0, loose = 0;
        String first = null;
        for (int cx = -HALF; cx < HALF; cx += 48) for (int cz = -HALF; cz < HALF; cz += 48) {
            boolean any = false;
            for (int x = cx; x < cx + 48 && !any; x += 3) for (int z = cz; z < cz + 48 && !any; z += 3) any = s.wayIn(x, z) == UpperShapes.MOUTH;
            if (!any) continue;
            boxes++;
            int n = 49, ground = Integer.MIN_VALUE, low = Integer.MAX_VALUE;
            for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) {
                int g = (int) Math.floor(s.column(cx + i, cz + k).gF);
                ground = Math.max(ground, g);
                low = Math.min(low, g);
            }
            int y0 = low - 14, h = ground + 3 - y0;
            boolean[] solid = new boolean[n * n * h], held = new boolean[n * n * h];
            ArrayDeque<Integer> q = new ArrayDeque<>();
            for (int i = 0; i < n; i++) for (int k = 0; k < n; k++) for (int j = 0; j < h; j++) {
                int v = (j * n + k) * n + i;
                solid[v] = y0 + j <= Math.floor(s.column(cx + i, cz + k).gF) + 1 && s.carve(cx + i, y0 + j, cz + k) >= 0;
                if (solid[v] && (i == 0 || k == 0 || i == n - 1 || k == n - 1 || j == 0)) {
                    held[v] = true;
                    q.add(v);
                }
            }
            int[][] sides = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
            while (!q.isEmpty()) {
                int v = q.poll(), i = v % n, k = (v / n) % n, j = v / n / n;
                for (int[] d : sides) {
                    int ii = i + d[0], jj = j + d[1], kk = k + d[2];
                    if (ii < 0 || kk < 0 || jj < 0 || ii >= n || kk >= n || jj >= h) continue;
                    int w = (jj * n + kk) * n + ii;
                    if (solid[w] && !held[w]) {
                        held[w] = true;
                        q.add(w);
                    }
                }
            }
            for (int v = 0; v < solid.length; v++) if (solid[v] && !held[v]) {
                int x = cx + v % n, y = y0 + v / n / n, z = cz + (v / n) % n;
                if (s.formation(x, y, z) != 0) continue; // a root or a stone of the vaults' own
                loose++;
                if (first == null) first = x + " " + y + " " + z + ": " + s.describe(x, z);
            }
        }
        System.out.printf("%d boxes with a mouth in them, %d blocks of loose ground (first: %s)%n", boxes, loose, first);
        assertTrue(boxes > 10, "only " + boxes);
        return loose;
    }
}
