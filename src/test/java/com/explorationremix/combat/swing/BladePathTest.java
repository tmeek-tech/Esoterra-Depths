package com.explorationremix.combat.swing;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Where a blade goes as it cuts (2026-12-03: the plants it passes through rustle along its path): each swing's cut is
 * the one its first-person keys draw, the slash runs from high on the sword side down across, the backhand back up the
 * other way, the chop from overhead down through the middle, the thrust straight out; every cut stays about within its
 * swing's cone, and the turns come out as the game's own directions (yaw grows to the right, pitch grows looking down).
 */
class BladePathTest {
    @Test
    void eachSwingCutsAsItsKeysDraw() {
        WeaponProfile sword = WeaponProfile.SWORD, axe = WeaponProfile.AXE;
        assertEquals(BladePath.Cut.SLASH, BladePath.of(SwingKind.LIGHT, 0, sword));
        assertEquals(BladePath.Cut.BACKHAND, BladePath.of(SwingKind.LIGHT, 1, sword));
        assertEquals(BladePath.Cut.CHOP, BladePath.of(SwingKind.LIGHT, 2, sword), "the chain's last: the chop");
        assertEquals(BladePath.Cut.SLASH, BladePath.of(SwingKind.LIGHT, 0, axe));
        assertEquals(BladePath.Cut.CHOP, BladePath.of(SwingKind.LIGHT, 1, axe), "an axe's chain is two: slash and chop");
        assertEquals(BladePath.Cut.THRUST, BladePath.of(SwingKind.STRONG, 0, sword));
        assertEquals(BladePath.Cut.CHOP, BladePath.of(SwingKind.STRONG, 0, axe), "the axe's heave comes down overhead");
        assertEquals(BladePath.Cut.CHOP, BladePath.of(SwingKind.JUMP, 0, sword));
        assertEquals(BladePath.Cut.CHOP, BladePath.of(SwingKind.JUMP, 0, axe));
    }

    @Test
    void theSlashRunsFromHighOnTheRightDownToTheLeftAndTheBackhandBack() {
        double[][] slash = BladePath.turns(BladePath.Cut.SLASH, 35.0, 13);
        double[][] back = BladePath.turns(BladePath.Cut.BACKHAND, 35.0, 13);
        assertTrue(slash[0][0] > 20.0 && slash[0][1] > 10.0, "starts high on the right");
        assertTrue(slash[12][0] < -20.0 && slash[12][1] < -10.0, "ends low on the left");
        assertTrue(back[0][0] < -20.0 && back[0][1] < -10.0, "starts low on the left");
        assertTrue(back[12][0] > 20.0 && back[12][1] > 10.0, "ends high on the right");
        for (int i = 1; i < 13; i++) {
            assertTrue(slash[i][0] < slash[i - 1][0] && slash[i][1] < slash[i - 1][1], "one way all along");
        }
    }

    @Test
    void theChopComesDownThroughTheMiddle() {
        double[][] chop = BladePath.turns(BladePath.Cut.CHOP, 30.0, 13);
        assertTrue(chop[0][1] > 25.0, "from overhead: " + chop[0][1]);
        assertTrue(chop[12][1] < -25.0, "down under the line of sight: " + chop[12][1]);
        for (double[] t : chop) assertTrue(Math.abs(t[0]) < 5.0, "through the middle: " + t[0]);
    }

    @Test
    void theThrustDrivesStraightOutWaveringALittle() {
        double[][] thrust = BladePath.turns(BladePath.Cut.THRUST, 24.0, 7);
        assertEquals(0.0, thrust[0][0], 1.0E-9);
        assertEquals(0.0, thrust[0][1], 1.0E-9);
        for (double[] t : thrust) assertTrue(Math.hypot(t[0], t[1]) <= 24.0 * 0.2, "close round the line of sight");
        Vec3[] dirs = new Vec3[thrust.length];
        for (int i = 0; i < dirs.length; i++) dirs[i] = BladePath.direction(0.0F, 0.0F, thrust[i]);
        Vec3 going = BladePath.going(BladePath.Cut.THRUST, dirs, 3);
        assertEquals(1.0, going.z, 1.0E-6, "straight out, south");
    }

    @Test
    void everyCutStaysAboutWithinItsCone() {
        for (BladePath.Cut c : BladePath.Cut.values()) {
            for (double[] t : BladePath.turns(c, 35.0, 13)) {
                assertTrue(Math.hypot(t[0], t[1]) <= 35.0 * 1.15, c + ": " + t[0] + ", " + t[1]);
            }
        }
    }

    /** Looking south (yaw 0) and level: a turn to the right points west (-x), a turn up points up; the slash sweeps right to left. */
    @Test
    void turnsComeOutAsTheGamesDirections() {
        Vec3 right = BladePath.direction(0.0F, 0.0F, new double[]{30.0, 0.0});
        assertTrue(right.x < -0.4 && right.z > 0.8, "right of south is west: " + right);
        Vec3 up = BladePath.direction(0.0F, 0.0F, new double[]{0.0, 30.0});
        assertTrue(up.y > 0.4 && up.z > 0.8, "up: " + up);
        Vec3 down = BladePath.direction(0.0F, 60.0F, new double[]{0.0, 0.0});
        assertTrue(down.y < -0.8, "pitch 60 looks down: " + down);
        double[][] slash = BladePath.turns(BladePath.Cut.SLASH, 35.0, 13);
        Vec3[] dirs = new Vec3[slash.length];
        for (int i = 0; i < dirs.length; i++) dirs[i] = BladePath.direction(0.0F, 0.0F, slash[i]);
        Vec3 going = BladePath.going(BladePath.Cut.SLASH, dirs, 6);
        assertTrue(going.x > 0.5 && going.y < 0.0, "in the middle of the slash the blade goes east (to the left) and down: " + going);
        assertEquals(1.0, going.length(), 1.0E-6);
    }
}
