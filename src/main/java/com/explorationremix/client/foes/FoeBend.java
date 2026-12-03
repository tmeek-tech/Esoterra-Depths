package com.explorationremix.client.foes;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;

/**
 * Rotations the way a model part takes them (0.29.3): about Z, then Y, then X ({@code rotationZYX(z, y, x)}, the
 * matrix {@code Rz Ry Rx}), as 3 x 3 matrices that can be put together and taken apart again. Used to keep a mob's
 * legs where they stand while its body bends above them, and to let a limp arm hang straight down from a body that
 * sways.
 */
public final class FoeBend {
    private FoeBend() {}

    /** The matrix (row by row into {@code m}) of the rotation {@code x, y, z}. */
    public static float[] matrix(float x, float y, float z, float[] m) {
        float cx = Mth.cos(x), sx = Mth.sin(x), cy = Mth.cos(y), sy = Mth.sin(y), cz = Mth.cos(z), sz = Mth.sin(z);
        m[0] = cy * cz;
        m[1] = sx * sy * cz - cx * sz;
        m[2] = cx * sy * cz + sx * sz;
        m[3] = cy * sz;
        m[4] = sx * sy * sz + cx * cz;
        m[5] = cx * sy * sz - sx * cz;
        m[6] = -sy;
        m[7] = sx * cy;
        m[8] = cx * cy;
        return m;
    }

    /** {@code a b} into {@code out} (which may not be either of them). */
    public static float[] mul(float[] a, float[] b, float[] out) {
        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 3; c++)
                out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c];
        return out;
    }

    /** The angles {@code x, y, z} (into {@code out}) a part takes for the rotation {@code m}. */
    public static float[] angles(float[] m, float[] out) {
        float sy = Mth.clamp(-m[6], -1.0F, 1.0F);
        if (Math.abs(sy) < 0.99995F) {
            out[0] = (float) Math.atan2(m[7], m[8]);
            out[1] = (float) Math.asin(sy);
            out[2] = (float) Math.atan2(m[3], m[0]);
        } else {
            // straight up or down its middle: the turn about Z is folded into the one about X
            out[0] = (float) Math.atan2(-m[5], m[4]);
            out[1] = sy > 0.0F ? Mth.HALF_PI : -Mth.HALF_PI;
            out[2] = 0.0F;
        }
        return out;
    }

    /**
     * The rotation that undoes a body's bend at its hips (into {@code m}): the bend turns it {@code twist} about its
     * up line, then {@code lean} forward, then {@code roll} (radians, the model's own way round: lean forward is +X, the
     * model's Y points down), so the undoing is {@code Rz(-roll) Rx(-lean) Ry(-twist)}.
     */
    public static float[] unbend(float lean, float twist, float roll, float[] m) {
        float[] a = matrix(0.0F, 0.0F, -roll, new float[9]);
        float[] b = matrix(-lean, 0.0F, 0.0F, new float[9]);
        float[] c = matrix(0.0F, -twist, 0.0F, new float[9]);
        return mul(mul(a, b, new float[9]), c, m);
    }

    private static final float[] PART = new float[9], OUT = new float[9], ANG = new float[3];

    /** Turns part {@code p} by {@code m} before its own rotation (as if it hung from the bend's parent): {@code m R}. */
    public static void turn(ModelPart p, float[] m) {
        matrix(p.xRot, p.yRot, p.zRot, PART);
        angles(mul(m, PART, OUT), ANG);
        p.xRot = ANG[0];
        p.yRot = ANG[1];
        p.zRot = ANG[2];
    }

    /**
     * How far below its pivot the lowest corner of the far end of a part lies now: a part {@code length} long that hangs
     * straight down (the model's +Y) at rest, {@code half} each side of its middle across and front to back (a leg's
     * foot, resting on its toe or its heel as it swings).
     */
    public static float reach(ModelPart p, float length, float half) {
        matrix(p.xRot, p.yRot, p.zRot, PART);
        return length * PART[4] + half * (Math.abs(PART[3]) + Math.abs(PART[5]));
    }
}
