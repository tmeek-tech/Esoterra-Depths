package com.explorationremix.entity.body;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** How a body lies, as a game reports it to the server and the body keeps it (2026-12-03). */
class BodyPoseTest {
    /** A body lying on its back along x: each piece a little way from the torso, none turned. */
    private static float[] lying() {
        float[] v = new float[BodyPose.PIECES.length * BodyPose.PER];
        double[][] at = {{0, 0.15, 0}, {0.55, 0.15, 0}, {0.1, 0.12, 0.35}, {0.1, 0.12, -0.35}, {-0.6, 0.12, 0.12}, {-0.6, 0.12, -0.12}};
        for (int i = 0; i < at.length; i++) {
            int o = i * BodyPose.PER;
            v[o] = (float) at[i][0];
            v[o + 1] = (float) at[i][1];
            v[o + 2] = (float) at[i][2];
            v[o + 6] = 1.0F;
        }
        return v;
    }

    @Test
    void aPoseThatCanBeIsKeptAndItsTurnsMadeWhole() {
        float[] v = lying();
        v[BodyPose.PER + 6] = 1.1F;
        BodyPose p = BodyPose.checked(v);
        assertNotNull(p);
        assertEquals(1.0F, p.v[BodyPose.PER + 6], 1.0E-6F);
        assertEquals(0.55, p.x(1), 1.0E-6);
        assertEquals(1, BodyPose.index("head"));
        assertEquals(-1, BodyPose.index("tail"));
    }

    @Test
    void aPoseThatCantBeIsNotBelieved() {
        assertNull(BodyPose.checked(null));
        assertNull(BodyPose.checked(new float[5]));
        float[] nan = lying();
        nan[3] = Float.NaN;
        assertNull(BodyPose.checked(nan));
        float[] noTurn = lying();
        noTurn[BodyPose.PER * 2 + 6] = 0.0F;
        assertNull(BodyPose.checked(noTurn));
        float[] far = lying();
        far[BodyPose.PER * 5] = (float) (BodyPose.REACH + 1.0);
        assertNull(BodyPose.checked(far));
    }

    @Test
    void aGamesReportIsTakenFromJustUnderItsMiddlePieceAndAFarOneIsNot() {
        // the pieces as a game reports them, in the world: a body come to rest two blocks east of where it died
        double[][] off = {{0, 0.15, 0}, {0.55, 0.15, 0}, {0.1, 0.12, 0.35}, {0.1, 0.12, -0.35}, {-0.6, 0.12, 0.12}, {-0.6, 0.12, -0.12}};
        double[] at = new double[BodyPose.PIECES.length * 3];
        float[] q = new float[BodyPose.PIECES.length * 4];
        for (int i = 0; i < off.length; i++) {
            at[i * 3] = 102.0 + off[i][0];
            at[i * 3 + 1] = 64.0 + off[i][1];
            at[i * 3 + 2] = -30.0 + off[i][2];
            q[i * 4 + 3] = 1.0F;
        }
        BodyPose p = BodyPose.rested(at, q, 100.0, 64.0, -30.0);
        assertNotNull(p);
        double[] to = BodyPose.restsAt(at);
        assertEquals(102.0, to[0], 1.0E-9);
        assertEquals(64.15 - BodyPose.UNDER, to[1], 1.0E-9);
        assertEquals(-30.0, to[2], 1.0E-9);
        // its middle piece lies just over its new place, the head beside it
        assertEquals(0.0, p.x(0), 1.0E-6);
        assertEquals(BodyPose.UNDER, p.y(0), 1.0E-6);
        assertEquals(0.55, p.x(1), 1.0E-6);
        // too far aside, or up from where it died: not believed; down a long drop it is
        assertNull(BodyPose.rested(at, q, 80.0, 64.0, -30.0));
        assertNull(BodyPose.rested(at, q, 102.0, 58.0, -30.0));
        assertNotNull(BodyPose.rested(at, q, 102.0, 120.0, -30.0));
        double[] nan = at.clone();
        nan[4] = Double.NaN;
        assertNull(BodyPose.rested(nan, q, 100.0, 64.0, -30.0));
        assertNull(BodyPose.rested(new double[3], q, 100.0, 64.0, -30.0));
    }

    @Test
    void itIsKeptInItsTagAndMovedWithItsPlace() {
        BodyPose p = BodyPose.checked(lying());
        assertNotNull(p);
        CompoundTag t = p.save();
        BodyPose back = BodyPose.load(t);
        assertNotNull(back);
        assertArrayEquals(p.v, back.v, 1.0E-6F);
        assertNull(BodyPose.load(new CompoundTag()));
        assertNull(BodyPose.load(null));
        BodyPose moved = p.moved(1.0, 0.5, -2.0);
        assertEquals(p.x(1) - 1.0, moved.x(1), 1.0E-6);
        assertEquals(p.y(1) - 0.5, moved.y(1), 1.0E-6);
        assertEquals(p.z(1) + 2.0, moved.z(1), 1.0E-6);
        // the turns don't move
        assertEquals(p.v[6], moved.v[6], 0.0F);
    }
}
