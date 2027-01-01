package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The blind-end finder on hand-made grids of 24 x 40 x 24 cells (a window of 3 x 3 chunks). */
class DeadEndsTest {
    private static DeadEnds.Grid grid() { return new DeadEnds.Grid(0, 0, 0, 24, 40, 24); }

    /** A box of open cells, inclusive. */
    private static void open(DeadEnds.Grid g, int i0, int j0, int k0, int i1, int j1, int k1) {
        for (int i = i0; i <= i1; i++) for (int j = j0; j <= j1; j++) for (int k = k0; k <= k1; k++) g.set(i, j, k, DeadEnds.AIR);
    }

    private static List<DeadEnds.Tip> tips(DeadEnds.Grid g) { return DeadEnds.tips(g, 8, 15, 8, 15); }

    @Test
    void aTunnelThatStopsIsABlindEnd() {
        DeadEnds.Grid g = grid();
        // Along x from the window's west edge, two cells wide, ending at cell 12.
        open(g, 0, 20, 11, 12, 21, 12);
        List<DeadEnds.Tip> tips = tips(g);
        assertEquals(1, tips.size(), "tips " + tips);
        DeadEnds.Tip t = tips.get(0);
        assertTrue(t.i() >= 10, "the tip lies at the end: " + t);
        assertTrue(t.fx() > 0.7, "it points on along the tunnel: " + t);
    }

    @Test
    void aTunnelRightThroughIsNot() {
        DeadEnds.Grid g = grid();
        open(g, 0, 20, 11, 23, 21, 12);
        assertTrue(tips(g).isEmpty());
    }

    @Test
    void aLoopHasNoBlindEnd() {
        DeadEnds.Grid g = grid();
        open(g, 6, 20, 6, 17, 21, 7);
        open(g, 6, 20, 16, 17, 21, 17);
        open(g, 6, 20, 6, 7, 21, 17);
        open(g, 16, 20, 6, 17, 21, 17);
        assertTrue(tips(g).isEmpty());
    }

    @Test
    void aRoomIsNotATunnelEnd() {
        DeadEnds.Grid g = grid();
        for (int i = 0; i < 24; i++) for (int j = 0; j < 40; j++) for (int k = 0; k < 24; k++) {
            if ((i - 12) * (i - 12) + (j - 20) * (j - 20) + (k - 12) * (k - 12) <= 49) g.set(i, j, k, DeadEnds.AIR);
        }
        open(g, 0, 20, 11, 12, 21, 12);
        assertTrue(tips(g).isEmpty());
    }

    @Test
    void aMouthToTheSurfaceIsAWayOut() {
        DeadEnds.Grid g = grid();
        // A tunnel up from the window's floor that ends at the ground: its top cells are outside.
        open(g, 11, 0, 11, 12, 30, 12);
        for (int j = 27; j <= 30; j++) for (int i = 11; i <= 12; i++) for (int k = 11; k <= 12; k++) g.set(i, j, k, DeadEnds.OUTSIDE);
        assertTrue(tips(g).isEmpty());
    }

    @Test
    void theLinkGoesOnToTheNextCave() {
        DeadEnds.Grid g = grid();
        open(g, 0, 20, 11, 12, 21, 12);
        // Another cave ahead, along z, 7 cells past the end.
        open(g, 19, 19, 0, 20, 22, 23);
        List<DeadEnds.Tip> tips = tips(g);
        assertEquals(1, tips.size());
        DeadEnds.Link l = DeadEnds.link(g, tips.get(0));
        assertNotNull(l);
        assertTrue(l.i() >= 19 && l.i() <= 20, "joins the cave ahead: " + l);
        assertTrue(l.length() >= 6 && l.length() <= 24, "length " + l.length());
        DeadEnds.open(g, l);
        assertTrue(tips(g).isEmpty(), "no blind end once joined");
    }

    @Test
    void noLinkBackIntoItsOwnTunnel() {
        DeadEnds.Grid g = grid();
        open(g, 0, 20, 11, 12, 21, 12);
        assertNull(DeadEnds.link(g, tips(g).get(0)));
    }

    /** The tips of random caves are those a plain walk finds: every sphere walked to its end, every cell's rock found by steps from the rock (0.51.0). */
    @Test
    void theShortWalksFindWhatPlainOnesDo() {
        Random r = new Random(11);
        int found = 0;
        for (int round = 0; round < 60; round++) {
            DeadEnds.Grid g = grid();
            for (int w = 0, worms = 2 + r.nextInt(9); w < worms; w++) {
                double i = r.nextInt(24), j = r.nextInt(40), k = r.nextInt(24), a = r.nextDouble() * 7, up = r.nextDouble() - 0.5;
                int wide = r.nextInt(3);
                byte kind = r.nextInt(6) == 0 ? DeadEnds.WATER : r.nextInt(12) == 0 ? DeadEnds.OUTSIDE : DeadEnds.AIR;
                for (int s = 0, steps = 3 + r.nextInt(30); s < steps; s++) {
                    for (int x = 0; x <= wide; x++) for (int y = 0; y <= wide; y++) for (int z = 0; z <= wide; z++)
                        if (g.inside((int) i + x, (int) j + y, (int) k + z)) g.set((int) i + x, (int) j + y, (int) k + z, kind);
                    i += Math.cos(a);
                    k += Math.sin(a);
                    j += up;
                    a += r.nextGaussian() * 0.3;
                }
            }
            List<DeadEnds.Tip> tips = tips(g);
            assertEquals(plainTips(g), tips);
            found += tips.size();
        }
        assertTrue(found > 20, found + " blind ends");
    }

    private static List<DeadEnds.Tip> plainTips(DeadEnds.Grid g) {
        int n = g.nx * g.ny * g.nz;
        int[] rock = new int[n];
        for (int c = 0; c < n; c++) {
            rock[c] = 7;
            int i = c % g.nx, k = c / g.nx % g.nz, j = c / (g.nx * g.nz);
            for (int a = -6; a <= 6; a++) for (int b = -6; b <= 6; b++) for (int e = -6; e <= 6; e++) {
                int steps = Math.abs(a) + Math.abs(b) + Math.abs(e);
                if (steps < rock[c] && g.inside(i + a, j + b, k + e) && g.get(i + a, j + b, k + e) == DeadEnds.ROCK) rock[c] = steps;
            }
        }
        List<double[]> ends = new ArrayList<>();
        for (int j = 1; j < g.ny - 1; j++) for (int k = 8; k <= 15; k++) for (int i = 8; i <= 15; i++) {
            if (g.get(i, j, k) != DeadEnds.AIR) continue;
            boolean middle = true;
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++)
                middle &= rock[g.index(i + a, j + b, k + c)] <= rock[g.index(i, j, k)];
            if (!middle) continue;
            Set<Integer> cells = walk(g, i, j, k), rim = new HashSet<>();
            double x = 0, y = 0, z = 0;
            for (int c : cells) {
                int a = c % g.nx, b = c / (g.nx * g.nz), e = c / g.nx % g.nz;
                x += a;
                y += b;
                z += e;
                int far = (a - i) * (a - i) + (b - j) * (b - j) + (e - k) * (e - k);
                if (far >= 25 || out(g, a, b, e)) rim.add(c);
            }
            int exits = 0;
            while (!rim.isEmpty()) {
                exits++;
                Deque<Integer> group = new ArrayDeque<>(List.of(rim.iterator().next()));
                rim.remove(group.peek());
                while (!group.isEmpty()) {
                    int c = group.pop(), a = c % g.nx, b = c / (g.nx * g.nz), e = c / g.nx % g.nz;
                    for (int da = -1; da <= 1; da++) for (int db = -1; db <= 1; db++) for (int de = -1; de <= 1; de++)
                        if (g.inside(a + da, b + db, e + de) && rim.remove(g.index(a + da, b + db, e + de))) group.push(g.index(a + da, b + db, e + de));
                }
            }
            if (exits != 1 || cells.size() > DeadEnds.NARROW * DeadEnds.Ball.FULL) continue;
            double ox = i - x / cells.size(), oy = j - y / cells.size(), oz = k - z / cells.size(), off = Math.sqrt(ox * ox + oy * oy + oz * oz);
            if (off >= 1) ends.add(new double[]{g.index(i, j, k), off, ox / off, oy / off, oz / off});
        }
        ends.sort((a, b) -> Double.compare(b[1], a[1]));
        Set<Integer> claimed = new HashSet<>();
        List<DeadEnds.Tip> tips = new ArrayList<>();
        for (double[] e : ends) {
            int c = (int) e[0], i = c % g.nx, j = c / (g.nx * g.nz), k = c / g.nx % g.nz;
            if (claimed.contains(c)) continue;
            claimed.addAll(walk(g, i, j, k));
            tips.add(new DeadEnds.Tip(i, j, k, e[2], e[3], e[4]));
        }
        return tips;
    }

    private static boolean out(DeadEnds.Grid g, int i, int j, int k) {
        return g.get(i, j, k) == DeadEnds.OUTSIDE || i == 0 || j == 0 || k == 0 || i == g.nx - 1 || j == g.ny - 1 || k == g.nz - 1;
    }

    private static Set<Integer> walk(DeadEnds.Grid g, int i, int j, int k) {
        Set<Integer> seen = new HashSet<>(List.of(g.index(i, j, k)));
        Deque<Integer> next = new ArrayDeque<>(seen);
        while (!next.isEmpty()) {
            int c = next.pop(), a = c % g.nx, b = c / (g.nx * g.nz), e = c / g.nx % g.nz;
            if (out(g, a, b, e)) continue;
            for (int[] o : DeadEnds.SIX) {
                int x = a + o[0], y = b + o[1], z = e + o[2];
                if ((x - i) * (x - i) + (y - j) * (y - j) + (z - k) * (z - k) > 36 || g.get(x, y, z) == DeadEnds.ROCK) continue;
                if (seen.add(g.index(x, y, z))) next.push(g.index(x, y, z));
            }
        }
        return seen;
    }
}
