package com.explorationremix.rune.stone;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a rune a creature drops goes as it bursts out of the body (0.34.2, {@link RuneLaunch}): up out of it to a little
 * over its top, under any ceiling, a step towards its killer, and a body's runes side by side across that way.
 */
class RuneLaunchTest {
    /** FreedRune's rise: 12 ticks, each move 0.84 of the last (FreedRune.RISE, RISE_DRAG; the entity can't load in tests). */
    static final int RISE = 12;
    static final double DRAG = 0.84;

    /** Follows a rune's rise tick by tick as FreedRune.tick moves it, from setting off at {@code v}. */
    static Vec3 rise(Vec3 v) {
        Vec3 at = Vec3.ZERO;
        for (int age = 1; age < RISE; age++) {
            v = v.scale(DRAG);
            at = at.add(v);
        }
        return at;
    }

    @Test
    void aRuneSetOffAtTheWorkedOutSpeedEndsWhereItWasMeantTo() {
        double reach = RuneLaunch.reach(RISE, DRAG);
        Vec3 meant = new Vec3(0.3, 1.3, -0.25);
        Vec3 got = rise(meant.scale(1.0 / reach));
        assertEquals(0.0, got.distanceTo(meant), 1.0E-9, "ends at " + got);
        assertEquals(4.479, reach, 0.01);
    }

    @Test
    void itClearsTheBodysTopAndKeepsUnderTheCeiling() {
        // a zombie, 1.95 tall: from its middle to 0.35 over its head
        assertEquals(1.95 * 0.5 + RuneLaunch.OVER, RuneLaunch.rise(1.95), 1.0E-9);
        // a small creature's rune still comes well up out of it
        assertEquals(RuneLaunch.MIN_RISE, RuneLaunch.rise(0.3), 1.0E-9);
        // a ceiling 1 block over a body's middle keeps it 0.4 under the rock; one right on it, a little way all the same
        assertEquals(1.0 - RuneLaunch.CLEAR, RuneLaunch.under(1.3, 1.0), 1.0E-9);
        assertEquals(RuneLaunch.LEAST, RuneLaunch.under(1.3, 0.1), 1.0E-9);
        assertEquals(1.3, RuneLaunch.under(1.3, 5.0), 1.0E-9);
    }

    @Test
    void oneRuneGoesUpAndAStepTowardsItsKiller() {
        Vec3 toKiller = new Vec3(4.0, 0.6, 0.0);
        Vec3 way = RuneLaunch.fromBody(toKiller, 1.2, 0, 1);
        assertEquals(1.2, way.y, 1.0E-9);
        assertEquals(RuneLaunch.TOWARDS, way.x, 1.0E-9);
        assertEquals(0.0, way.z, 1.0E-9);
        // a killer right over it: straight up
        Vec3 up = RuneLaunch.fromBody(new Vec3(0.0, 3.0, 0.0), 1.2, 0, 1);
        assertEquals(0.0, Math.hypot(up.x, up.z), 1.0E-9);
        assertEquals(1.2, up.y, 1.0E-9);
    }

    @Test
    void aBodysRunesHangSideBySideInAShallowArc() {
        Vec3 toKiller = new Vec3(0.0, 0.0, -5.0);
        for (int of = 2; of <= 4; of++) {
            Vec3[] ways = new Vec3[of];
            for (int i = 0; i < of; i++) ways[i] = RuneLaunch.fromBody(toKiller, 1.2, i, of);
            for (int i = 0; i < of; i++) {
                // all the same step towards the killer, none past the rise, mirrored about the middle of the row
                assertEquals(-RuneLaunch.TOWARDS, ways[i].z, 1.0E-9);
                assertTrue(ways[i].y <= 1.2 + 1.0E-9);
                Vec3 twin = ways[of - 1 - i];
                assertEquals(-ways[i].x, twin.x, 1.0E-9);
                assertEquals(ways[i].y, twin.y, 1.0E-9);
            }
            for (int i = 1; i < of; i++) {
                assertEquals(RuneLaunch.APART, Math.abs(ways[i].x - ways[i - 1].x), 1.0E-9, of + " runes, " + i);
            }
            assertTrue(ways[0].y < 1.2, "the outer ones a little lower");
        }
    }
}
