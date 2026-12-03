package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of the Upper Caves against Tectonic's underground rivers ({@link RiverField}, {@link UpperShapes#RIVER_KEEP},
 * 0.30.3: sealed off from a river's water, open into its air over the water line) in the made-up world of
 * {@link EntrancesTest} with the caves of {@link UpperMergeTest}, cut through by tall river tunnels every 96 blocks whose
 * term is blended between the corners of noise cells and added to the terrain as Tectonic's is, flooded to the sea's
 * level ({@link #SEA}):
 * <ul>
 *     <li>the river field's distances are the exact Euclidean ones up to {@link RiverField#REACH};</li>
 *     <li>under the water line the rivers stay the pack's: no block of a river is a shape's there, and no shape's open
 *     space, nor rock fallen away by one, comes within {@link UpperShapes#RIVER_KEEP} of a river; over it the shapes open
 *     into the river's air (run on through, they cross the rivers on both sides of the water line);</li>
 *     <li>no block of a river is sealed or filled by a shape, and no thin rock is left between a shape and the river's air
 *     over the water line, one over the other;</li>
 *     <li>no still water, spring, formation or biome of the shapes' near a river, and still water still sits in rock;</li>
 *     <li>away from the rivers the shapes are as they were;</li>
 *     <li>no block of a river can be a plant cave (0.34.9, {@link PlantCaves#RIVER_KEEP}), whichever of the biome cells
 *     round it the game's blur gives it, while away from the rivers the plant caves grow as before.</li>
 * </ul>
 */
class RiverKeepTest {
    private static final long[] SEEDS = {8675309L, 12345L};
    private static final int PACK_FLOOR = -64, R = 128, SEAM = UpperShapes.SEAM;
    /** The made-up world's sea level: the rivers' water fills them up to one under it. */
    static final int SEA = 63, WATER_TOP = SEA - 1;
    private static final EntrancesTest.World WORLD = new EntrancesTest.World();

    /**
     * The made-up rivers' term before blending: tall tunnels winding along x every 96 blocks in z, -1 at their middle, about
     * 26 blocks tall round the sea's level (as Tectonic's are), so their lower half is water and their upper half air.
     */
    static double riverRaw(int x, int y, int z) {
        double zc = Math.round((z - 40) / 96.0) * 96.0 + 40 + 9 * Math.sin(x / 41.0);
        double yc = 61 + 3 * Math.sin(x / 67.0 + z / 300.0);
        double t = Math.hypot(z - zc, (y - yc) / 2.0) - 6.5;
        return Math.max(-1, Math.min(0.2, t / 8.0));
    }

    /** The term as a noise chunk reads it: straight between the corners of its noise cell, 4 blocks across and 8 up. */
    static double river(int x, int y, int z) {
        int cx = Math.floorDiv(x, 4), cy = Math.floorDiv(y, 8), cz = Math.floorDiv(z, 4);
        double fx = (x - cx * 4) / 4.0, fy = (y - cy * 8) / 8.0, fz = (z - cz * 4) / 4.0;
        double v = 0;
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = (i >> 1) & 1, dz = (i >> 2) & 1;
            double w = (dx == 1 ? fx : 1 - fx) * (dy == 1 ? fy : 1 - fy) * (dz == 1 ? fz : 1 - fz);
            v += w * riverRaw((cx + dx) * 4, (cy + dy) * 8, (cz + dz) * 4);
        }
        return v;
    }

    /**
     * The pack's density: the made-up caves with the rivers' term added as Tectonic adds it ({@code min(0.0002, term)})
     * to terrain squeezed under 0.45, so a river opens where its term is deep or where the pack's caves run into it.
     */
    static double pack(int x, int y, int z) {
        return Math.min(0.45, UpperMergeTest.pack(x, y, z)) + Math.min(0.0002, river(x, y, z));
    }

    private static RiverField field() { return new RiverField(RiverKeepTest::river, RiverKeepTest::pack, SEA); }

    private static UpperShapes shapes(long seed, RiverField f, boolean keep) {
        return new UpperShapes(seed, PACK_FLOOR, WORLD, null, RiverKeepTest::pack, f, keep, true, true, true, true, false);
    }

    /** A block of a river's open space, by the field's own rule. */
    private static boolean riverOpen(int x, int y, int z) {
        double r = river(x, y, z);
        return r < RiverField.OPEN && (r < RiverField.OPEN_SURE || pack(x, y, z) < 0);
    }

    /** Open in the world as the deep world builds it: a shape's open space, or the pack's where nothing of ours seals it. */
    private static boolean open(UpperShapes s, int x, int y, int z) {
        return s.carve(x, y, z) < 0 || pack(x, y, z) < 0 && s.formation(x, y, z) == 0 && !s.rim(x, y, z);
    }

    /** Over six chunks round the rivers, every block from y 20 to 110: the field's distance is the exact one to the block. */
    @Test
    void distancesAreExactUpToReach() {
        RiverField f = field();
        int reach = RiverField.REACH, y0 = 20, y1 = 110;
        // the river's open blocks over the chunks and REACH round them, then each block's nearest by brute force
        int ax = -16 - reach, az = 16 - reach, nx = 48 + 2 * reach, nz = 32 + 2 * reach, ny = y1 - y0 + 1 + 2 * reach;
        boolean[] open = new boolean[nx * nz * ny];
        int count = 0;
        for (int i = 0; i < nx; i++) for (int k = 0; k < nz; k++) for (int j = 0; j < ny; j++) {
            if (riverOpen(ax + i, y0 - reach + j, az + k)) {
                open[(i * nz + k) * ny + j] = true;
                count++;
            }
        }
        assertTrue(count > 1000, "the made-up river misses the test chunks: " + count + " open blocks");
        List<int[]> offsets = new ArrayList<>();
        for (int dx = -reach; dx <= reach; dx++) for (int dy = -reach; dy <= reach; dy++) for (int dz = -reach; dz <= reach; dz++)
            if (dx * dx + dy * dy + dz * dz <= reach * reach) offsets.add(new int[]{dx, dy, dz, dx * dx + dy * dy + dz * dz});
        offsets.sort((p, q) -> Integer.compare(p[3], q[3]));
        int checked = 0, inside = 0, near = 0;
        for (int x = -16; x < 32; x++) for (int z = 16; z < 48; z++) for (int y = y0; y <= y1; y++) {
            double exact = RiverField.FAR;
            for (int[] o : offsets) {
                int i = x + o[0] - ax, k = z + o[2] - az, j = y + o[1] - (y0 - reach);
                if (open[(i * nz + k) * ny + j]) {
                    exact = Math.sqrt(o[3]);
                    break;
                }
            }
            double got = f.dist(x, y, z);
            if (exact == 0) inside++;
            else if (exact <= reach) near++;
            assertEquals(exact, got, 1 / 32.0 + 1e-9, "distance at " + x + " " + y + " " + z);
            checked++;
        }
        System.out.printf("river field: %d blocks checked, %d in the river, %d within %d of it, every distance exact%n", checked, inside, near, reach);
        assertTrue(inside > 0 && near > 0);
    }

    /**
     * Over 256 x 256 columns: under the water line the rivers stay whole and the pack's. No shape is open in a river there
     * or within {@link UpperShapes#RIVER_KEEP} of one, and no rock falls away there; over the water line the shapes open
     * into the rivers' air. No river block is sealed by ours or filled, or given a fluid of ours under the water line; no
     * still water, spring or formation of ours within {@link UpperShapes#RIVER_DRY}, and no biome of the shapes within
     * {@link UpperShapes#RIVER_BIOME}. Run on through, the same shapes are open in the rivers on both sides of the line.
     */
    @Test
    void sealedUnderTheWaterOpenOverIt() {
        for (long seed : SEEDS) {
            RiverField f = field();
            assertEquals(WATER_TOP, f.waterTop());
            UpperShapes s = shapes(seed, f, true);
            int crossUnder = 0, crossOver = 0, riverBlocks = 0, ways = 0, taken = 0, near = 0, fallen = 0, wet = 0, formed = 0, biomes = 0;
            String first = null;
            for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) {
                UpperShapes.Col c = s.column(x, z);
                if (c.lo > c.hi) continue;
                for (int y = Math.max(RiverField.Y_MIN, (int) c.lo - 6); y <= Math.min(RiverField.Y_MAX, (int) Math.ceil(c.hi) + 6); y++) {
                    double r = f.dist(x, y, z);
                    if (r >= RiverField.FAR) continue;
                    boolean under = y <= WATER_TOP, ours = s.openKind(x, y, z) >= 0;
                    String bad = null;
                    if (r == 0) {
                        riverBlocks++;
                        if (s.openUnkept(x, y, z)) {
                            if (under) crossUnder++;
                            else crossOver++;
                        }
                        if (!under && ours) ways++;
                        if (s.formation(x, y, z) != 0 || s.rim(x, y, z) || !open(s, x, y, z) || under && s.fluid(x, y, z) != -1) {
                            taken++;
                            bad = "river block taken";
                        }
                    }
                    if (under && ours && r < UpperShapes.RIVER_KEEP) {
                        near++;
                        bad = "ours " + r + " from the river under the water line";
                    }
                    if (under && !ours && r > 0 && r < UpperShapes.RIVER_KEEP && s.carve(x, y, z) < 0) {
                        fallen++;
                        bad = "rock fallen away " + r + " from the river under the water line";
                    }
                    int fl = s.fluid(x, y, z);
                    if ((fl == UpperShapes.WATER || fl == UpperShapes.SPRING) && r < UpperShapes.RIVER_DRY) {
                        wet++;
                        bad = "water of ours " + r + " from the river";
                    }
                    if (s.formation(x, y, z) != 0 && r < UpperShapes.RIVER_DRY) {
                        formed++;
                        bad = "formation " + r + " from the river";
                    }
                    if ((s.piece(x, y, z) != 0 || s.areaAt(x, y, z) != null) && r < UpperShapes.RIVER_BIOME) {
                        biomes++;
                        bad = "biome of ours " + r + " from the river";
                    }
                    if (bad != null && first == null) first = bad + " at " + x + " " + y + " " + z;
                }
            }
            System.out.printf("seed %d: %d river blocks near the shapes; run on through, a shape is open in %d under the water line and %d over it; "
                            + "now %d over it are ours (ways in); %d taken, %d of ours within %.0f under the water line, %d fallen away there, %d wet, %d formations, %d biomes (first: %s)%n",
                    seed, riverBlocks, crossUnder, crossOver, ways, taken, near, UpperShapes.RIVER_KEEP, fallen, wet, formed, biomes, first);
            assertTrue(crossUnder > 200 && crossOver > 100, "the made-up rivers hardly cross the shapes on one side of the water line: nothing to test");
            assertTrue(ways > crossOver / 3, "the shapes hardly open into the rivers over the water line");
            assertEquals(0, taken + near + fallen + wet + formed + biomes, "first " + first);
        }
    }

    /**
     * Over 256 x 256 columns, over the water line: every run of rock, straight up and down, with a shape's own open space
     * at one end and a river's air at the other is more than {@link UpperShapes#SEAM} thick (the thin ones fall away, as
     * they do by the pack's other caves), so no shape keeps a crust of floor over a river's drop.
     */
    @Test
    void noThinRockOverTheRiversAir() {
        for (long seed : SEEDS) {
            RiverField f = field();
            UpperShapes s = shapes(seed, f, true);
            int thin = 0, runs = 0;
            String first = null;
            for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) {
                UpperShapes.Col c = s.column(x, z);
                if (c.lo > c.hi) continue;
                int lo = Math.max(SEA, (int) c.lo - 6), hi = Math.min(RiverField.Y_MAX, (int) Math.ceil(c.hi) + 6);
                // 1 ours, 2 the river's air (not ours, and not within 6 of the ground, where the merge leaves the rock),
                // 0 anything else open; the rock between as the world has it
                int prev = -1;
                boolean inRock = false;
                int rockFrom = 0;
                for (int y = lo; y <= hi; y++) {
                    boolean o = open(s, x, y, z);
                    if (!o) {
                        if (!inRock) {
                            inRock = true;
                            rockFrom = y;
                        }
                        continue;
                    }
                    int end = s.openKind(x, y, z) >= 0 ? 1 : f.dist(x, y, z) == 0 && y <= c.low - 6 ? 2 : 0;
                    if (inRock && prev > 0 && end > 0 && prev != end) {
                        runs++;
                        int len = y - rockFrom;
                        if (len <= SEAM) {
                            thin++;
                            if (first == null) first = len + " thick at " + x + " " + rockFrom + " " + z;
                        }
                    }
                    inRock = false;
                    prev = end;
                }
            }
            System.out.printf("seed %d: %d runs of rock between ours and a river's air over the water line, %d of them %d or less thick (first: %s)%n",
                    seed, runs, thin, SEAM, first);
            assertTrue(runs > 0, "no shape lies over or under a river's air: nothing to test");
            assertEquals(0, thin, "first " + first);
        }
    }

    /** Still water of ours keeps water or rock beside and under it, the rivers included (the same rule as without them). */
    @Test
    void stillWaterSitsInRock() {
        int[][] around = {{1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};
        for (long seed : SEEDS) {
            UpperShapes s = shapes(seed, field(), true);
            int still = 0, spill = 0;
            String first = null;
            for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) {
                UpperShapes.Col c = s.column(x, z);
                if (c.lo > c.hi) continue;
                for (int y = (int) c.lo; y <= c.hi; y++) {
                    if (s.fluid(x, y, z) != UpperShapes.WATER) continue;
                    still++;
                    for (int[] d : around) {
                        int nx = x + d[0], ny = y + d[1], nz = z + d[2];
                        if (s.fluid(nx, ny, nz) == UpperShapes.WATER || !open(s, nx, ny, nz)) continue;
                        spill++;
                        if (first == null) first = "open " + nx + " " + ny + " " + nz + " beside water at " + x + " " + y + " " + z;
                    }
                }
            }
            System.out.printf("seed %d: %d blocks of still water, %d open blocks beside them (first: %s)%n", seed, still, spill, first);
            assertTrue(still > 0, "no still water in the test area");
            assertEquals(0, spill, "first " + first);
        }
    }

    /**
     * Where no river lies within {@link RiverField#REACH}, the shapes kept off the rivers are block for block the shapes
     * run on through them (the keep changes nothing away from a river); and those run on through are open in the rivers,
     * as before 0.30.3.
     */
    @Test
    void unchangedAwayFromTheRivers() {
        for (long seed : SEEDS) {
            RiverField f = field();
            UpperShapes kept = shapes(seed, f, true), through = shapes(seed, f, false);
            int compared = 0, differ = 0, throughInRiver = 0;
            String first = null;
            for (int x = -R; x < R; x += 2) for (int z = -R; z < R; z += 2) {
                UpperShapes.Col c = through.column(x, z);
                if (c.lo > c.hi) continue;
                for (int y = (int) c.lo - 2; y <= c.hi + 2; y++) {
                    double r = f.dist(x, y, z);
                    if (r == 0 && through.openKind(x, y, z) >= 0) throughInRiver++;
                    if (r < RiverField.FAR) continue;
                    compared++;
                    if (kept.carve(x, y, z) != through.carve(x, y, z) || kept.fluid(x, y, z) != through.fluid(x, y, z)
                            || kept.formation(x, y, z) != through.formation(x, y, z)) {
                        differ++;
                        if (first == null) first = x + " " + y + " " + z;
                    }
                }
            }
            System.out.printf("seed %d: %d blocks away from the rivers compared, %d differ (first %s); run on through, %d blocks of ours lie in a river%n",
                    seed, compared, differ, first, throughInRiver);
            assertTrue(throughInRiver > 0, "run on through, the shapes never reach a river: nothing to compare");
            assertEquals(0, differ, "first " + first);
        }
    }

    /**
     * The plant caves keep out of the rivers (0.34.9): every block of the made-up rivers takes its biome from one of the 8
     * biome cells round it (the game's blur between cells, centres 4 blocks apart, the block's own cell among them), and
     * the plant caves see a river near every one of them, so none is a plant cave. Cells whose centre lies
     * {@link PlantCaves#RIVER_KEEP} or more off a river, and every cell with no rivers given, are as they were.
     */
    @Test
    void plantCavesStayOutOfTheRivers() {
        RiverField f = field();
        PlantCaves kept = new PlantCaves(SEEDS[0], f), free = new PlantCaves(SEEDS[0]);
        int riverBlocks = 0, cellsChecked = 0, far = 0, nearCells = 0;
        String first = null;
        for (int x = -R; x < R; x++) for (int z = -R; z < R; z++) for (int y = 20; y <= 110; y++) {
            if (f.dist(x, y, z) > 0) continue;
            riverBlocks++;
            int qx = (x - 2) >> 2, qy = (y - 2) >> 2, qz = (z - 2) >> 2;
            for (int i = 0; i < 8; i++) {
                int cx = ((qx + (i & 1)) << 2) + 2, cy = ((qy + ((i >> 1) & 1)) << 2) + 2, cz = ((qz + ((i >> 2) & 1)) << 2) + 2;
                cellsChecked++;
                if (!kept.nearRiver(cx, cy, cz) && first == null) first = x + " " + y + " " + z + " takes the cell at " + cx + " " + cy + " " + cz;
            }
        }
        // every cell centre over the area: near a river by the field's distance, and never with no rivers given
        for (int cx = -R + 2; cx < R; cx += 4) for (int cz = -R + 2; cz < R; cz += 4) for (int cy = 2; cy <= 130; cy += 4) {
            boolean near = f.dist(cx, cy, cz) < PlantCaves.RIVER_KEEP;
            assertEquals(near, kept.nearRiver(cx, cy, cz), "cell at " + cx + " " + cy + " " + cz);
            assertFalse(free.nearRiver(cx, cy, cz));
            if (near) nearCells++;
            else far++;
        }
        System.out.printf("%d river blocks, %d biome cells they can take checked, first a plant cave could reach: %s; %d cells near a river, %d away%n",
                riverBlocks, cellsChecked, first, nearCells, far);
        assertTrue(riverBlocks > 10000, "the made-up rivers miss the area: " + riverBlocks);
        assertNull(first);
        assertTrue(far > nearCells, "the plant caves keep off too much: " + nearCells + " cells near a river, " + far + " away");
        assertTrue(kept.keepsOffRivers() && !free.keepsOffRivers());
    }
}
