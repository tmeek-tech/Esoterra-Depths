package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Overhead.Paint;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The layers in the rock under the dry lands ({@link PaintedRock}): only there, only over their contact with the
 * deepslate, uneven, folded and never one stone for long.
 */
class PaintedRockTest {
    private static final long[] SEEDS = {8675309L, 12345L, -42L};
    private static final int PACK_FLOOR = -64;

    /** Flat ground at y 80: desert west of x 0, badlands from there to x 400, plains beyond. */
    static final Overhead LANDS = (x, z) -> new Overhead.Surface(80, RootKind.NONE, false, true,
            x < 0 ? Overhead.Cover.DESERT : x < 400 ? Overhead.Cover.BADLANDS : Overhead.Cover.PLAINS, false, false);

    private static final Set<Rock> SAND = EnumSet.of(Rock.SMOOTH_SANDSTONE, Rock.SANDSTONE, Rock.WHITE_TERRACOTTA, Rock.OCHRUM,
            Rock.ORANGE_TERRACOTTA, Rock.TERRACOTTA, Rock.PINK_TERRACOTTA, Rock.LIGHT_BLUE_TERRACOTTA);
    private static final Set<Rock> RED = EnumSet.of(Rock.SMOOTH_SANDSTONE, Rock.WHITE_TERRACOTTA, Rock.TERRACOTTA, Rock.ORANGE_TERRACOTTA,
            Rock.SMOOTH_RED_SANDSTONE, Rock.PINK_TERRACOTTA, Rock.MAGENTA_TERRACOTTA, Rock.LIGHT_BLUE_TERRACOTTA);

    /** Every block of a dry land's rock over the contact is one of its layers, and nothing anywhere else is. */
    @Test
    void onlyUnderDryLandsAndOverTheContact() {
        for (long seed : SEEDS) {
            PaintedRock rock = new PaintedRock(seed, PACK_FLOOR, LANDS);
            Random r = new Random(seed);
            for (int k = 0; k < 60_000; k++) {
                int x = r.nextInt(1600) - 800, z = r.nextInt(4000) - 2000, y = PACK_FLOOR + r.nextInt(144);
                int contact = rock.contact(x, z);
                assertTrue(Math.abs(contact - PACK_FLOOR - PaintedRock.CONTACT) <= PaintedRock.CONTACT_SWING + 1, "contact at " + contact);
                Rock at = rock.at(x, y, z);
                String where = "seed " + seed + " at " + x + " " + y + " " + z + ": " + at;
                if (y < contact) assertNull(at, where);
                else if (y > contact) {
                    // an edge strays, and never by more than STRAY blocks
                    if (x < -PaintedRock.STRAY) assertTrue(SAND.contains(at), where);
                    else if (x >= PaintedRock.STRAY && x < 400 - PaintedRock.STRAY) assertTrue(RED.contains(at), where);
                    else if (x >= 400 + PaintedRock.STRAY) assertNull(at, where);
                }
            }
        }
    }

    /** The edges between lands are ragged: along each both rocks reach across the straight line. */
    @Test
    void edgesStray() {
        PaintedRock rock = new PaintedRock(SEEDS[0], PACK_FLOOR, LANDS);
        int in = 0, out = 0, all = 0;
        for (int z = -400; z < 400; z += 2) for (int y = 0; y < 60; y += 3) {
            all++;
            if (rock.paint(397, y, z) == Paint.NONE) in++;
            if (rock.paint(402, y, z) != Paint.NONE) out++;
        }
        assertTrue(in > all / 12 && out > all / 12, in + " and " + out + " of " + all);
        assertTrue(in < all * 2 / 3 && out < all * 2 / 3, in + " and " + out + " of " + all);
    }

    /**
     * Up a wall the layers change every few blocks, no two walls alike: seams of one block and beds of six and more both
     * come up, and a cave thirty blocks high shows at least four rocks nearly everywhere.
     */
    @Test
    void layersAreUneven() {
        for (long seed : SEEDS) {
            PaintedRock rock = new PaintedRock(seed, PACK_FLOOR, LANDS);
            for (int side = 0; side < 2; side++) {
                Random r = new Random(5);
                Map<Rock, Integer> seen = new EnumMap<>(Rock.class);
                int thin = 0, thick = 0, layers = 0, poor = 0, walls = 400;
                for (int k = 0; k < walls; k++) {
                    int x = side == 0 ? -20 - r.nextInt(3000) : 20 + r.nextInt(360), z = r.nextInt(6000) - 3000;
                    Set<Rock> here = EnumSet.noneOf(Rock.class);
                    Rock last = null;
                    int run = 0;
                    for (int y = -10; y < 20; y++) {
                        Rock at = rock.at(x, y, z);
                        assertNotNull(at);
                        seen.merge(at, 1, Integer::sum);
                        here.add(at);
                        if (at == last) run++;
                        else {
                            if (last != null) {
                                layers++;
                                if (run <= 1) thin++;
                                if (run >= 6) thick++;
                            }
                            last = at;
                            run = 1;
                        }
                    }
                    if (here.size() < 4) poor++;
                }
                String who = "seed " + seed + (side == 0 ? " sand " : " red ") + seen + ", " + layers + " layers, " + thin + " thin, " + thick + " thick, "
                        + poor + " poor walls";
                System.out.println(who);
                assertTrue(poor < walls / 12, who);
                assertTrue(thin > layers / 12 && thick > layers / 60, who);
                assertTrue(layers / (double) walls > 5 && layers / (double) walls < 16, who);
                // the pale rocks lead, and even the palest leaves two walls in five to the colours
                for (int n : seen.values()) assertTrue(n < walls * 30 * 0.6, who);
                assertTrue(seen.getOrDefault(Rock.SMOOTH_SANDSTONE, 0) + seen.getOrDefault(Rock.WHITE_TERRACOTTA, 0) > walls * 30 / 4, who);
                // light blue is a seam in it, no more
                assertTrue(seen.getOrDefault(Rock.LIGHT_BLUE_TERRACOTTA, 0) < walls * 30 * 0.15, who);
            }
        }
    }

    /** No world's caves lie in one thick pale bed: at any depth the palest rock is a fifth to three fifths of the walls. */
    @Test
    void everyWorldHasItsColours() {
        double sum = 0;
        for (int seed = 1; seed <= 40; seed++) {
            PaintedRock rock = new PaintedRock(seed * 7919L, PACK_FLOOR, LANDS);
            Random r = new Random(seed);
            int pale = 0, all = 0;
            for (int k = 0; k < 60; k++) {
                int x = -20 - r.nextInt(4000), z = r.nextInt(4000);
                for (int y = -10; y < 20; y++, all++) if (rock.at(x, y, z) == Rock.SMOOTH_SANDSTONE) pale++;
            }
            double share = pale / (double) all;
            assertTrue(share > 0.16 && share < 0.62, "world " + seed + ": " + share);
            sum += share;
        }
        assertTrue(sum / 40 > 0.34 && sum / 40 < 0.46, "mean " + sum / 40);
    }

    /** The layers fold: followed sideways, a layer leaves its height within a hall's length nearly everywhere. */
    @Test
    void neverLevelForLong() {
        PaintedRock rock = new PaintedRock(SEEDS[0], PACK_FLOOR, LANDS);
        int level = 0, all = 0;
        for (int z = -3000; z < 3000; z += 53) {
            all++;
            int same = 0, n = 0;
            for (int y = -10; y < 20; y++) {
                n++;
                if (rock.at(-900, y, z) == rock.at(-840, y, z)) same++;
            }
            if (same > n * 3 / 4) level++;
        }
        assertTrue(level < all / 10, level + " of " + all + " walls lie level");
    }

    /** The same block answers the same whatever was asked before it. */
    @Test
    void sameWhateverTheOrder() {
        PaintedRock a = new PaintedRock(SEEDS[1], PACK_FLOOR, LANDS), b = new PaintedRock(SEEDS[1], PACK_FLOOR, LANDS);
        Random r = new Random(9);
        int[][] at = new int[20_000][];
        Rock[] want = new Rock[at.length], dark = new Rock[at.length];
        for (int i = 0; i < at.length; i++) {
            at[i] = new int[]{r.nextInt(120) - 60, r.nextInt(120) - 50, r.nextInt(120)};
            want[i] = a.at(at[i][0], at[i][1], at[i][2]);
            dark[i] = a.dark(at[i][0], at[i][1], at[i][2]);
        }
        for (int i = at.length - 1; i >= 0; i--) {
            assertEquals(want[i], b.at(at[i][0], at[i][1], at[i][2]));
            assertEquals(dark[i], b.dark(at[i][0], at[i][1], at[i][2]));
        }
    }

    /** The dark rock's layers keep to dark stones, whatever land they lie under. */
    @Test
    void theDarkRockIsDark() {
        PaintedRock rock = new PaintedRock(SEEDS[2], PACK_FLOOR, LANDS);
        Set<Rock> dark = EnumSet.of(Rock.DEEPSLATE, Rock.TUFF, Rock.SMOOTH_BASALT);
        Map<Rock, Integer> seen = new EnumMap<>(Rock.class);
        Random r = new Random(4);
        for (int k = 0; k < 40_000; k++) {
            Rock at = rock.dark(r.nextInt(4000) - 2000, PACK_FLOOR + r.nextInt(40), r.nextInt(4000) - 2000);
            assertTrue(dark.contains(at), "" + at);
            seen.merge(at, 1, Integer::sum);
        }
        assertEquals(dark, seen.keySet());
        assertTrue(seen.get(Rock.DEEPSLATE) > 20_000, "" + seen);
    }

    /** A blob of ochrum keeps pale seams through it, and stays ochrum for the most part. */
    @Test
    void ochreBlobsKeepSeams() {
        PaintedRock rock = new PaintedRock(SEEDS[0], PACK_FLOOR, LANDS);
        int pale = 0, all = 40_000;
        Random r = new Random(6);
        for (int k = 0; k < all; k++) {
            Rock at = rock.ochre(-20 - r.nextInt(3000), r.nextInt(60) - 10, r.nextInt(4000));
            assertTrue(at == Rock.OCHRUM || at == Rock.SMOOTH_SANDSTONE, "" + at);
            if (at != Rock.OCHRUM) pale++;
        }
        assertTrue(pale > all / 20 && pale < all / 3, pale + " of " + all);
        assertNotEquals(0, pale);
        assertFalse(SAND.contains(Rock.DEEPSLATE));
    }
}
