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
