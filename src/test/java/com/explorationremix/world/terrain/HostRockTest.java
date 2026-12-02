package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the host rock's blobs ({@link HostRock}) against the made-up world of {@link EntrancesTest}: each ground's
 * own rock in its blobs (ochrum under deserts since 0.33.1, Taran: "put blobs of ochrum in desert rootvaults in the same
 * way that tropical rootvaults get veridium"; veridium under jungles), none under a river's middle, about a tenth of the
 * rock blob under every ground, and the desert's warrens (the Root Vaults' tunnels under it) showing ochrum in their
 * walls about as often as the jungle's show veridium.
 */
class HostRockTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64;
    private static final EntrancesTest.World WORLD = new EntrancesTest.World();
    /** The made-up world's strips ({@link EntrancesTest.World#strip}): 160 wide, seven to a round of 1,120 blocks. */
    private static final int STRIP = 160, ROUND = 7 * STRIP;
    private static final int JUNGLE = 3, DESERT = 4;
    /** The rock of each strip's blobs: oak, snowy spruce, plains, jungle, desert, snowy plains, badlands. */
    private static final Rock[] STRIP_ROCK = {Rock.LIMESTONE, Rock.LIMESTONE, Rock.LIMESTONE, Rock.VERIDIUM, Rock.OCHRUM,
            Rock.LIMESTONE, Rock.TERRACOTTA};
    /**
     * How far inside its strip a block must lie for every blob reaching it to have its middle in the strip too: a blob
     * reaches at most {@link HostRock#R_MAX} times one and a lump out from its middle, under 18.
     */
    private static final int INSIDE = 24;

    /** Whether z lies at least 18 blocks clear of the made-up world's rivers (40 wide, every 700 blocks). */
    private static boolean dry(int z) { int m = Math.floorMod(z, 700); return m >= 58 && m < 682; }

    /** Every blob is of its own ground's rock: ochrum under the desert, veridium under the jungle, and so on. */
    @Test
    void eachGroundItsOwnRock() {
        for (long seed : SEEDS) {
            HostRock host = new HostRock(seed, WORLD);
            int[] blob = new int[7];
            for (int round = -1; round <= 1; round++)
                for (int s = 0; s < 7; s++)
                    for (int x = round * ROUND + s * STRIP + INSIDE; x < round * ROUND + (s + 1) * STRIP - INSIDE; x += 3)
                        for (int z = -700; z < 700; z += 3) {
                            if (!dry(z)) continue;
                            int g = EntrancesTest.World.ground(x, z);
                            for (int y = HostRock.MIN_Y; y <= g; y += 2) {
                                Rock r = host.at(x, y, z);
                                if (r == null) continue;
                                assertEquals(STRIP_ROCK[s], r, "seed " + seed + " at " + x + " " + y + " " + z);
                                blob[s]++;
                            }
                        }
            for (int s = 0; s < 7; s++) assertTrue(blob[s] > 1000, "seed " + seed + ": strip " + s + " holds only " + blob[s] + " blob blocks");
        }
    }

    /** No blob reaches the middle of a river: no blob grows under water, and none reaches 18 blocks in. */
    @Test
    void noneUnderRivers() {
        for (long seed : SEEDS) {
            HostRock host = new HostRock(seed, WORLD);
            for (int x = -ROUND; x < ROUND; x += 2)
                for (int z = 18; z <= 22; z++) {
                    int g = EntrancesTest.World.ground(x, z);
                    for (int y = HostRock.MIN_Y; y <= g + 16; y++)
                        assertNull(host.at(x, y, z), "seed " + seed + " at " + x + " " + y + " " + z);
                }
        }
    }

    /**
     * About a tenth of the rock is blob under the desert, as under the jungle (the same blobs, only their rock differs),
     * between 20 and the ground.
     */
    @Test
    void aboutATenthOfTheRock() {
        for (long seed : SEEDS) {
            HostRock host = new HostRock(seed, WORLD);
            double desert = share(host, DESERT), jungle = share(host, JUNGLE);
            assertTrue(desert > 0.06 && desert < 0.13, "seed " + seed + ": ochrum is " + desert + " of the desert's rock");
            assertTrue(jungle > 0.06 && jungle < 0.13, "seed " + seed + ": veridium is " + jungle + " of the jungle's rock");
            assertTrue(Math.abs(desert - jungle) < 0.035, "seed " + seed + ": ochrum " + desert + " against veridium " + jungle);
        }
    }

    private static double share(HostRock host, int strip) {
        long all = 0, blob = 0;
        for (int round = -2; round <= 2; round++)
            for (int x = round * ROUND + strip * STRIP + INSIDE; x < round * ROUND + (strip + 1) * STRIP - INSIDE; x += 2)
                for (int z = -700; z < 700; z += 2) {
                    if (!dry(z)) continue;
                    int g = EntrancesTest.World.ground(x, z);
                    for (int y = 20; y <= g; y += 2) {
                        all++;
                        if (host.at(x, y, z) != null) blob++;
                    }
                }
        return (double) blob / all;
    }

    /**
     * The desert's Root Vaults show ochrum: of the rock faces round the warrens' open space under the desert, a share
     * about the jungle's veridium share is ochrum (Taran's "in the same way"), and none is any other blob's rock.
     */
    @Test
    void desertWarrensShowOchrum() {
        for (long seed : SEEDS) {
            HostRock host = new HostRock(seed, WORLD);
            UpperShapes sh = new UpperShapes(seed, PACK_FLOOR, WORLD);
            double[] desert = wallShare(host, sh, DESERT, Rock.OCHRUM), jungle = wallShare(host, sh, JUNGLE, Rock.VERIDIUM);
            assertTrue(desert[1] > 2000, "seed " + seed + ": only " + desert[1] + " warren wall faces under the desert");
            assertTrue(desert[0] > 0.04, "seed " + seed + ": ochrum on " + desert[0] + " of the desert warrens' walls");
            assertTrue(desert[0] > 0.5 * jungle[0] && desert[0] < 2 * jungle[0],
                    "seed " + seed + ": ochrum on " + desert[0] + " of the desert warrens' walls, veridium on " + jungle[0] + " of the jungle's");
        }
    }

    /** {share of the strip's warren wall faces in a blob of the rock, wall faces counted} over one strip of the round at 0. */
    private static double[] wallShare(HostRock host, UpperShapes sh, int strip, Rock rock) {
        long faces = 0, of = 0;
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (int x = strip * STRIP + INSIDE; x < (strip + 1) * STRIP - INSIDE; x++)
            for (int z = 60; z < 680; z += 2) {
                int g = EntrancesTest.World.ground(x, z);
                for (int y = g - 50; y <= g - 3; y++) {
                    if (sh.carve(x, y, z) >= 0 || sh.kindAt(x, y, z) != UpperShapes.WARRENS) continue;
                    for (int[] d : dirs) {
                        int wx = x + d[0], wy = y + d[1], wz = z + d[2];
                        if (sh.carve(wx, wy, wz) < 0) continue;
                        faces++;
                        Rock r = host.at(wx, wy, wz);
                        if (r == null) continue;
                        assertEquals(rock, r, "at " + wx + " " + wy + " " + wz);
                        of++;
                    }
                }
            }
        return new double[]{faces == 0 ? 0 : (double) of / faces, faces};
    }
}
