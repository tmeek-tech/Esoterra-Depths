package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The surface ruins (0.38.7, {@link SurfaceRuins}, {@link RuinShapes}) on a made-up land: rolling hills round y 72 with a
 * lake, a sinkhole and a steep ridge. Taran's ask: pockets of a fallen civilization, the ruins close together, most of
 * them subtle, few with loot. The cards' first options: 8 to 14 ruins over about 120 blocks, 10 to 30 apart; six in ten
 * low traces, three in ten broken walls, one a taller shell (the centrepiece, under 8 tall); a stone chest in about one
 * ruin in ten; a buried room in about half the pockets; one or two glyph stones.
 */
class SurfaceRuinsTest {
    static final int POCKETS = 120;

    /** Hills, a lake at (300, 0) and a sinkhole's pit at (-260, 140), a steep ridge along x = 600. */
    static final SurfaceRuins.Probe LAND = new SurfaceRuins.Probe() {
        @Override
        public int ground(int x, int z) {
            double h = 72 + 5 * Math.sin(x / 37.0) * Math.cos(z / 41.0) + 3 * Math.sin((x + z) / 19.0);
            if (Math.abs(x - 600) < 30) h += (30 - Math.abs(x - 600)) * 1.5;
            return (int) Math.floor(h);
        }

        @Override
        public int land(int x, int z) {
            if (Math.hypot(x - 300, z) < 40) return -1;
            return x > 2000 ? SurfaceRuins.SANDSTONE | SurfaceRuins.DRY : SurfaceRuins.STONE | (z > 1000 ? SurfaceRuins.LUSH : 0);
        }

        @Override
        public boolean solid(int x, int y, int z) {
            if (Math.hypot(x + 260, z - 140) < 12) return false;
            return y <= ground(x, z);
        }
    };

    static List<SurfaceRuins.Pocket> pockets() {
        List<SurfaceRuins.Pocket> out = new ArrayList<>();
        for (int i = 0; i < POCKETS; i++) {
            int x = (i % 12) * 900 - 4000, z = (i / 12) * 900 - 3000;
            SurfaceRuins.Pocket p = SurfaceRuins.plan(Hashing.mix(1234L, i, 0, 0), x, z, LAND, SurfaceRuins.Settings.DEFAULT);
            if (p != null) out.add(p);
        }
        return out;
    }

    @Test
    void pocketsHoldEightToFourteenRuinsMostlyTraces() {
        List<SurfaceRuins.Pocket> pockets = pockets();
        assertTrue(pockets.size() >= POCKETS * 0.85, "pockets planned: " + pockets.size() + " of " + POCKETS);
        Map<SurfaceRuins.Tier, Integer> tiers = new EnumMap<>(SurfaceRuins.Tier.class);
        int ruins = 0, chests = 0, crypts = 0, glyphs = 0, paths = 0;
        for (SurfaceRuins.Pocket p : pockets) {
            List<SurfaceRuins.Site> r = p.ruins();
            assertTrue(r.size() >= 4 && r.size() <= 14, "ruins in a pocket: " + r.size());
            assertEquals(1, p.count(SurfaceRuins.CENTRE), "one centrepiece");
            assertEquals(SurfaceRuins.Tier.SHELL, r.get(0).kind.tier, "the centrepiece first, a shell");
            assertTrue(p.count(SurfaceRuins.CRYPT) <= 1, "one buried room at most");
            assertTrue(p.count(SurfaceRuins.CHEST) <= 2, "two chests at most");
            int g = p.count(SurfaceRuins.GLYPH);
            assertTrue(g >= 1 && g <= 2, "one or two glyph stones: " + g);
            for (SurfaceRuins.Site s : r) tiers.merge(s.kind.tier, 1, Integer::sum);
            ruins += r.size();
            chests += p.count(SurfaceRuins.CHEST);
            crypts += p.count(SurfaceRuins.CRYPT);
            glyphs += g;
            paths += p.count(SurfaceRuins.Tier.PATH);
        }
        double traces = tiers.getOrDefault(SurfaceRuins.Tier.TRACE, 0) / (double) ruins, walls = tiers.getOrDefault(SurfaceRuins.Tier.WALL, 0) / (double) ruins;
        System.out.printf("%d pockets, %.1f ruins each: %.0f%% traces, %.0f%% walls; a chest in %.1f%% of ruins; buried rooms in %.0f%% of pockets; "
                        + "%.1f glyphs and %.1f paths a pocket%n", pockets.size(), ruins / (double) pockets.size(), 100 * traces, 100 * walls,
                100.0 * chests / ruins, 100.0 * crypts / pockets.size(), glyphs / (double) pockets.size(), paths / (double) pockets.size());
        assertTrue(traces > 0.5 && traces < 0.7, "traces " + traces);
        assertTrue(walls > 0.2 && walls < 0.38, "walls " + walls);
        assertTrue(chests / (double) ruins > 0.05 && chests / (double) ruins < 0.14, "a chest in about one ruin in ten: " + chests + " of " + ruins);
        assertTrue(crypts / (double) pockets.size() > 0.3 && crypts / (double) pockets.size() < 0.65, "buried rooms in about half: " + crypts);
    }

    @Test
    void ruinsStandApartOnDryLevelLandNearTheHeart() {
        for (SurfaceRuins.Pocket p : pockets()) {
            List<SurfaceRuins.Site> r = p.ruins();
            for (int i = 0; i < r.size(); i++) {
                SurfaceRuins.Site a = r.get(i);
                assertTrue(Math.hypot(a.cx() - p.x(), a.cz() - p.z()) <= SurfaceRuins.Settings.DEFAULT.radius(), a.describe() + " far from the heart");
                assertTrue(a.groundMax - a.groundMin <= (a.kind == SurfaceRuins.Kind.STEPS ? 6 : a.kind.tier == SurfaceRuins.Tier.TRACE ? 4 : 3),
                        a.describe() + " on steep ground");
                for (int x = a.x0; x <= a.x1(); x += 3)
                    for (int z = a.z0; z <= a.z1(); z += 3) {
                        assertTrue(LAND.land(x, z) >= 0 || !a.design().used(x - a.x0, z - a.z0) || Math.hypot(x - 300, z) > 38,
                                a.describe() + " in the lake");
                    }
                for (int j = i + 1; j < r.size(); j++) {
                    SurfaceRuins.Site b = r.get(j);
                    boolean apart = a.x1() + 2 < b.x0 || b.x1() + 2 < a.x0 || a.z1() + 2 < b.z0 || b.z1() + 2 < a.z0;
                    assertTrue(apart, a.describe() + " overlaps " + b.describe());
                }
                // a ruin's nearest neighbour lies close: the pocket reads as one place
                double near = Double.MAX_VALUE;
                for (SurfaceRuins.Site b : r) if (b != a) near = Math.min(near, Math.hypot(a.cx() - b.cx(), a.cz() - b.cz()));
                assertTrue(near <= 45, a.describe() + ": nearest ruin " + near + " away");
            }
        }
    }

    @Test
    void theSamePocketEveryTime() {
        for (int i = 0; i < 10; i++) {
            SurfaceRuins.Pocket a = SurfaceRuins.plan(99L + i, i * 700, -i * 300, LAND, SurfaceRuins.Settings.DEFAULT);
            SurfaceRuins.Pocket b = SurfaceRuins.plan(99L + i, i * 700, -i * 300, LAND, SurfaceRuins.Settings.DEFAULT);
            assertEquals(a == null, b == null);
            if (a == null) continue;
            assertEquals(a.sites().stream().map(SurfaceRuins.Site::describe).toList(), b.sites().stream().map(SurfaceRuins.Site::describe).toList());
        }
    }

    @Test
    void noPocketInTheLakeOrNoRuinOverTheSinkhole() {
        assertTrue(SurfaceRuins.plan(5L, 300, 0, new SurfaceRuins.Probe() {
            public int ground(int x, int z) { return 60; }

            public int land(int x, int z) { return -1; }

            public boolean solid(int x, int y, int z) { return y <= 60; }
        }, SurfaceRuins.Settings.DEFAULT) == null, "a pocket on water");
        for (int i = 0; i < 30; i++) {
            SurfaceRuins.Pocket p = SurfaceRuins.plan(Hashing.mix(7L, i, 0, 0), -260, 140, LAND, SurfaceRuins.Settings.DEFAULT);
            if (p == null) continue;
            for (SurfaceRuins.Site s : p.ruins())
                assertTrue(Math.hypot(s.cx() + 260, s.cz() - 140) > 12, s.describe() + " over the sinkhole");
        }
    }

    // ================================================================================================ the designs

    @Test
    void everyDesignFitsItsCanvasAndHoldsWhatItShould() {
        for (SurfaceRuins.Kind k : SurfaceRuins.Kind.values()) {
            if (k == SurfaceRuins.Kind.PATH) continue;
            int tallest = 0;
            for (int i = 0; i < 300; i++) {
                int flags = (i % 2 == 1 && k.holdsChest() ? SurfaceRuins.CHEST : 0) | (i % 3 == 1 && k.holdsCrypt() ? SurfaceRuins.CRYPT : 0)
                        | (i % 5 == 0 ? SurfaceRuins.GLYPH : 0);
                RuinShapes.Design d = RuinShapes.design(k, Hashing.mix(3L, i, k.ordinal(), 0), i % 4, flags, false);
                assertTrue(d.count() > 2, k + " is empty");
                if ((flags & SurfaceRuins.CHEST) != 0) {
                    assertNotNull(d.chestAt, k + " has no chest");
                    assertTrue(d.in(d.chestAt[0], d.chestAt[2]), k + "'s chest off its canvas");
                }
                if ((flags & SurfaceRuins.GLYPH) != 0 && k.carved()) {
                    int glyphs = 0;
                    for (int x = 0; x < d.w; x++)
                        for (int z = 0; z < d.d; z++) {
                            for (int y = d.lo; y <= d.hi; y++) if (d.rigid(x, y, z) == RuinShapes.GLYPH) glyphs++;
                            for (int r = RuinShapes.DLO; r <= RuinShapes.DHI; r++) if (d.drape(x, r, z) == RuinShapes.GLYPH) glyphs++;
                        }
                    assertTrue(glyphs > 0, k + " " + i + " was to hold a glyph stone and has none");
                }
                if ((flags & SurfaceRuins.CRYPT) != 0) {
                    assertNotNull(d.crypt, k + " has no buried room");
                    assertTrue(d.in(d.crypt[0], d.crypt[1]) && d.in(d.crypt[2], d.crypt[3]), k + "'s buried room off its canvas");
                    assertTrue(d.lo <= RuinShapes.CRYPT_FLOOR, k + "'s canvas does not reach its buried room's floor");
                }
                // the margins stay clear of standing blocks, so rubble and vines have room
                for (int x = 0; x < d.w; x++)
                    for (int z = 0; z < d.d; z++) {
                        if (x > 0 && z > 0 && x < d.w - 1 && z < d.d - 1) continue;
                        for (int y = 1; y <= d.hi; y++)
                            assertTrue(!RuinShapes.solid(d.rigid(x, y, z)), k + " stands on its canvas's edge at " + x + " " + y + " " + z);
                    }
                for (int x = 0; x < d.w; x++) for (int z = 0; z < d.d; z++) tallest = Math.max(tallest, d.top(x, z));
            }
            // (steps climb their slope: their landing, four over their foot, lies in the slope's top)
            int limit = k == SurfaceRuins.Kind.STEPS ? 4 : switch (k.tier) {
                case TRACE -> 3;
                case WALL -> 6;
                default -> 7;
            };
            assertTrue(tallest <= limit, k + " reaches " + tallest + " blocks over the ground");
        }
    }

    @Test
    void theTallTowerIsALandmark() {
        int tallest = 0;
        for (int i = 0; i < 50; i++) {
            RuinShapes.Design d = RuinShapes.design(SurfaceRuins.Kind.TOWER, i, 0, 0, true);
            for (int x = 0; x < d.w; x++) for (int z = 0; z < d.d; z++) tallest = Math.max(tallest, d.top(x, z));
        }
        assertTrue(tallest >= 12 && tallest <= 18, "the tall tower reaches " + tallest);
    }

    @Test
    void aTurnedDesignIsTheSameRuin() {
        for (SurfaceRuins.Kind k : SurfaceRuins.Kind.values()) {
            if (k == SurfaceRuins.Kind.PATH) continue;
            RuinShapes.Design a = RuinShapes.design(k, 77L, 0, SurfaceRuins.CHEST | SurfaceRuins.CRYPT, false);
            for (int t = 1; t < 4; t++) {
                RuinShapes.Design b = RuinShapes.design(k, 77L, t, SurfaceRuins.CHEST | SurfaceRuins.CRYPT, false);
                assertEquals(a.count(), b.count(), k + " turned " + t);
                assertEquals(t % 2 == 0 ? a.w : a.d, b.w, k + " turned " + t);
            }
        }
    }

    @Test
    void theBuriedRoomIsReachedByItsStair() {
        for (SurfaceRuins.Kind k : new SurfaceRuins.Kind[]{SurfaceRuins.Kind.ROOM, SurfaceRuins.Kind.SHRINE, SurfaceRuins.Kind.TOWER,
                SurfaceRuins.Kind.HALL, SurfaceRuins.Kind.RING})
            for (int i = 0; i < 40; i++) {
                RuinShapes.Design d = RuinShapes.design(k, i, 0, SurfaceRuins.CRYPT | SurfaceRuins.CHEST, false);
                // walk from the opening: open air two high over ground, step by step down to the chest's room
                int[] c = d.crypt;
                int ex = -1, ez = -1;
                for (int x = c[0]; x <= c[2] && ex < 0; x++)
                    for (int z = c[1]; z <= c[3] && ex < 0; z++)
                        if (d.rigid(x, 0, z) == RuinShapes.AIR && d.rigid(x, 1, z) == RuinShapes.AIR && RuinShapes.stairs(d.rigid(x, -1, z))) {
                            ex = x;
                            ez = z;
                        }
                assertTrue(ex >= 0, k + " " + i + ": no opening");
                // and out again where the ground lies a block over the base: a landing beside the top step, its floor at
                // the base and open over it (the writer clears the ground over an opening)
                boolean landing = false;
                for (int[] q : new int[][]{{ex - 1, ez}, {ex + 1, ez}, {ex, ez - 1}})
                    landing |= d.rigid(q[0], 0, q[1]) != RuinShapes.NONE && d.rigid(q[0], 0, q[1]) != RuinShapes.AIR
                            && d.rigid(q[0], 1, q[1]) == RuinShapes.AIR && d.rigid(q[0], 2, q[1]) == RuinShapes.AIR;
                assertTrue(landing, k + " " + i + ": no landing beside the top step");
                int y = -1;
                for (int z = ez; z < ez + 4; z++, y--) {
                    assertTrue(RuinShapes.stairs(d.rigid(ex, y, z)), k + " " + i + ": no step at " + ex + " " + y + " " + z);
                    assertEquals(RuinShapes.AIR, d.rigid(ex, y + 1, z), k + " " + i + ": no headroom over the step at " + z);
                }
                // the doorway at the stair's foot, then the room
                assertEquals(RuinShapes.AIR, d.rigid(ex, RuinShapes.CRYPT_FLOOR + 1, ez + 4), k + " " + i + ": no doorway");
                assertEquals(RuinShapes.AIR, d.rigid(ex, RuinShapes.CRYPT_FLOOR + 2, ez + 4), k + " " + i + ": a low doorway");
                assertNotNull(d.chestAt);
                assertEquals(RuinShapes.CRYPT_FLOOR + 1, d.chestAt[1], k + " " + i + ": the chest is not on the room's floor");
            }
    }
}
