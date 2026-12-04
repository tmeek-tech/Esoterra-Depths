package com.explorationremix.creature.body;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The rock round a body (0.38.1): a patch passes over the faces two whole blocks press together without testing them,
 * and keeps exactly the faces, in the same order and on the same surfaces, that testing every face of every box kept.
 */
class TerrainPatchTest {

    /** What a block of the made-up rock is. */
    private static final int AIR = 0, BLOCK = 1, SLAB = 2, TOP_SLAB = 3, CARPET = 4, FENCE = 5, STAIR = 6;

    /** Rock from a grid of kinds, laid out as the game's collision boxes are (a fence's post a block and a half tall). */
    private record Grid(int x0, int y0, int z0, int[][][] kind) implements Terrain {
        @Override
        public void boxes(int x, int y, int z, BoxSink sink) {
            int i = x - x0, j = y - y0, k = z - z0;
            if (i < 0 || j < 0 || k < 0 || i >= kind.length || j >= kind[0].length || k >= kind[0][0].length) return;
            switch (kind[i][j][k]) {
                case BLOCK -> sink.box(x, y, z, x + 1, y + 1, z + 1);
                case SLAB -> sink.box(x, y, z, x + 1, y + 0.5, z + 1);
                case TOP_SLAB -> sink.box(x, y + 0.5, z, x + 1, y + 1, z + 1);
                case CARPET -> sink.box(x, y, z, x + 1, y + 0.0625, z + 1);
                case FENCE -> sink.box(x + 0.375, y, z + 0.375, x + 0.625, y + 1.5, z + 0.625);
                case STAIR -> {
                    sink.box(x, y, z, x + 1, y + 0.5, z + 1);
                    sink.box(x, y + 0.5, z + 0.5, x + 1, y + 1, z + 1);
                }
                default -> { }
            }
        }
    }

    /** A cave of a sort: a rough floor and roof, pillars, and now and then a slab, a stair, a carpet or a fence. */
    private static Grid cave(Random r, int sx, int sy, int sz) {
        int[][][] k = new int[sx][sy][sz];
        for (int x = 0; x < sx; x++)
            for (int z = 0; z < sz; z++) {
                int floor = 1 + r.nextInt(3), roof = sy - 1 - r.nextInt(3);
                boolean pillar = r.nextInt(12) == 0;
                for (int y = 0; y < sy; y++) {
                    boolean rock = y < floor || y > roof || pillar || r.nextInt(40) == 0;
                    int kind = rock ? BLOCK : AIR;
                    if (!rock && y == floor && r.nextInt(6) == 0) kind = new int[]{SLAB, CARPET, FENCE, STAIR}[r.nextInt(4)];
                    if (!rock && y == roof && r.nextInt(8) == 0) kind = TOP_SLAB;
                    k[x][y][z] = kind;
                }
            }
        return new Grid(100 - r.nextInt(50), -300 + r.nextInt(50), 40 - r.nextInt(50), k);
    }

    @Test
    void keepsTheFacesTestingEveryFaceKept() {
        Random r = new Random(381);
        TerrainPatch patch = new TerrainPatch();
        for (int trial = 0; trial < 200; trial++) {
            Grid g = cave(r, 4 + r.nextInt(9), 4 + r.nextInt(9), 4 + r.nextInt(9));
            // now the whole grid, now a box inside it or reaching past it (empty there)
            int x0 = g.x0 + r.nextInt(3) - 1, y0 = g.y0 + r.nextInt(3) - 1, z0 = g.z0 + r.nextInt(3) - 1;
            int x1 = x0 + 2 + r.nextInt(g.kind.length), y1 = y0 + 2 + r.nextInt(g.kind[0].length), z1 = z0 + 2 + r.nextInt(g.kind[0][0].length);
            patch.build(g, x0, y0, z0, x1, y1, z1);
            List<double[]> want = EveryFace.faces(g, x0, y0, z0, x1, y1, z1);
            assertEquals(want.size(), patch.faceCount(), "faces kept, trial " + trial);
            for (int f = 0; f < want.size(); f++)
                assertArrayEquals(want.get(f), patch.faceAt(f), "face " + f + ", trial " + trial);
        }
    }

    @Test
    void solidRockHasNoFacesButItsRim() {
        int n = 6;
        int[][][] k = new int[n][n][n];
        for (int[][] a : k) for (int[] b : a) Arrays.fill(b, BLOCK);
        TerrainPatch patch = new TerrainPatch();
        patch.build(new Grid(0, 0, 0, k), 0, 0, 0, n - 1, n - 1, n - 1);
        // only the faces on the patch's own rim look out (past it is nothing): six sides of n by n
        assertEquals(6 * n * n, patch.faceCount());
    }

    @Test
    void buildsFasterThanTestingEveryFace() {
        Random r = new Random(7);
        Grid[] caves = new Grid[16];
        for (int i = 0; i < caves.length; i++) caves[i] = cave(r, 11, 9, 11);
        TerrainPatch patch = new TerrainPatch();
        EveryFace every = new EveryFace();
        long sink = 0;
        // warm both up, then time them
        for (int round = 0; round < 2; round++) {
            long t0 = System.nanoTime();
            for (int i = 0; i < 400; i++) {
                Grid g = caves[i % caves.length];
                every.build(g, g.x0, g.y0, g.z0, g.x0 + 10, g.y0 + 8, g.z0 + 10);
                sink += every.faceCount;
            }
            long t1 = System.nanoTime();
            for (int i = 0; i < 400; i++) {
                Grid g = caves[i % caves.length];
                patch.build(g, g.x0, g.y0, g.z0, g.x0 + 10, g.y0 + 8, g.z0 + 10);
                sink += patch.faceCount();
            }
            long t2 = System.nanoTime();
            if (round == 1)
                System.out.printf("TerrainPatch: %d patches of 11 x 9 x 11 blocks: testing every face %.1f ms, now %.1f ms (%d)%n",
                        400, (t1 - t0) / 1.0e6, (t2 - t1) / 1.0e6, sink);
        }
    }

    /**
     * The patch's faces as they were found before 0.38.1 (TerrainPatch.build as it was, laid out the same way): every
     * face of every box tested at its five points.
     */
    private static final class EveryFace {
        private static final double SAME_PLANE = 1.0 / 4096.0;
        private static final int BOX = 6, FACE = 8;
        private int ox, oy, oz, sx, sy, sz;
        private int[] cellStart = new int[0], cellCount = new int[0];
        private double[] boxes = new double[BOX * 256];
        private int boxCount;
        private double[] faces = new double[FACE * 512];
        private int faceCount;
        private long[] groupKeys = new long[64];
        private int groupCount;
        private final Terrain.BoxSink sink = this::addBox;

        static List<double[]> faces(Terrain t, int x0, int y0, int z0, int x1, int y1, int z1) {
            EveryFace p = new EveryFace();
            p.build(t, x0, y0, z0, x1, y1, z1);
            List<double[]> out = new ArrayList<>();
            for (int f = 0; f < p.faceCount; f++) out.add(Arrays.copyOfRange(p.faces, FACE * f, FACE * f + FACE));
            return out;
        }

        void build(Terrain t, int x0, int y0, int z0, int x1, int y1, int z1) {
            ox = x0; oy = y0; oz = z0;
            sx = Math.max(1, x1 - x0 + 1); sy = Math.max(1, y1 - y0 + 1); sz = Math.max(1, z1 - z0 + 1);
            int cells = sx * sy * sz;
            if (cellStart.length < cells) { cellStart = new int[cells]; cellCount = new int[cells]; }
            boxCount = 0;
            for (int x = 0; x < sx; x++)
                for (int y = 0; y < sy; y++)
                    for (int z = 0; z < sz; z++) {
                        int c = (x * sy + y) * sz + z;
                        cellStart[c] = boxCount;
                        t.boxes(ox + x, oy + y, oz + z, sink);
                        cellCount[c] = boxCount - cellStart[c];
                    }
            faceCount = 0;
            groupCount = 0;
            for (int b = 0; b < boxCount; b++) {
                int o = BOX * b;
                double x0b = boxes[o], y0b = boxes[o + 1], z0b = boxes[o + 2], x1b = boxes[o + 3], y1b = boxes[o + 4], z1b = boxes[o + 5];
                face(0, -1, x0b, y0b, y1b, z0b, z1b);
                face(0, 1, x1b, y0b, y1b, z0b, z1b);
                face(1, -1, y0b, x0b, x1b, z0b, z1b);
                face(1, 1, y1b, x0b, x1b, z0b, z1b);
                face(2, -1, z0b, x0b, x1b, y0b, y1b);
                face(2, 1, z1b, x0b, x1b, y0b, y1b);
            }
        }

        private void addBox(double x0, double y0, double z0, double x1, double y1, double z1) {
            if (x1 - x0 < 1.0E-6 || y1 - y0 < 1.0E-6 || z1 - z0 < 1.0E-6) return;
            if (boxes.length < BOX * (boxCount + 1)) boxes = Arrays.copyOf(boxes, boxes.length * 2);
            int o = BOX * boxCount++;
            boxes[o] = x0; boxes[o + 1] = y0; boxes[o + 2] = z0; boxes[o + 3] = x1; boxes[o + 4] = y1; boxes[o + 5] = z1;
        }

        private void face(int axis, int sign, double plane, double a0, double a1, double b0, double b1) {
            if (a1 - a0 < 1.0E-6 || b1 - b0 < 1.0E-6) return;
            double out = plane + sign * 1.0E-3;
            double ia = (a1 - a0) * 0.15, ib = (b1 - b0) * 0.15;
            boolean open = false;
            double[] as = {(a0 + a1) * 0.5, a0 + ia, a1 - ia, a0 + ia, a1 - ia};
            double[] bs = {(b0 + b1) * 0.5, b0 + ib, b0 + ib, b1 - ib, b1 - ib};
            for (int i = 0; i < 5 && !open; i++) {
                double px, py, pz;
                switch (axis) {
                    case 0 -> { px = out; py = as[i]; pz = bs[i]; }
                    case 1 -> { px = as[i]; py = out; pz = bs[i]; }
                    default -> { px = as[i]; py = bs[i]; pz = out; }
                }
                if (!solid(px, py, pz)) open = true;
            }
            if (!open) return;
            if (faces.length < FACE * (faceCount + 1)) faces = Arrays.copyOf(faces, faces.length * 2);
            int o = FACE * faceCount++;
            faces[o] = axis; faces[o + 1] = sign; faces[o + 2] = plane;
            faces[o + 3] = a0; faces[o + 4] = a1; faces[o + 5] = b0; faces[o + 6] = b1;
            faces[o + 7] = group(axis, sign, plane);
        }

        private int group(int axis, int sign, double plane) {
            long key = (Math.round(plane / SAME_PLANE) << 3) | ((long) axis << 1) | (sign > 0 ? 1L : 0L);
            for (int g = 0; g < groupCount; g++) if (groupKeys[g] == key) return g;
            if (groupCount == groupKeys.length) groupKeys = Arrays.copyOf(groupKeys, groupKeys.length * 2);
            groupKeys[groupCount] = key;
            return groupCount++;
        }

        private boolean solid(double px, double py, double pz) {
            int cx = (int) Math.floor(px) - ox, cy = (int) Math.floor(py) - oy, cz = (int) Math.floor(pz) - oz;
            for (int dy = 0; dy >= -1; dy--) {
                int y = cy + dy;
                if (cx < 0 || cx >= sx || y < 0 || y >= sy || cz < 0 || cz >= sz) continue;
                int c = (cx * sy + y) * sz + cz;
                for (int b = cellStart[c], e = b + cellCount[c]; b < e; b++) {
                    int o = BOX * b;
                    if (px >= boxes[o] && px < boxes[o + 3] && py >= boxes[o + 1] && py < boxes[o + 4] && pz >= boxes[o + 2] && pz < boxes[o + 5])
                        return true;
                }
            }
            return false;
        }
    }
}
