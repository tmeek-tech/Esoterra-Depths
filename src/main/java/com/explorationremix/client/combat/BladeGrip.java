package com.explorationremix.client.combat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Quaternionf;

/**
 * A held blade turned in the fist, seen from outside: players' swings (SwingPoses) and armed mobs' (FoePoses), applied
 * where vanilla's ItemInHandLayer has put the hand, before the item's own transform. Three turns, in this order: about
 * the arm's own length (the wrist: an axe held in both hands points down the middle between them); about the arm's
 * side axis (the blade brought round toward the line of the arm, as since 0.22.7); and about the blade's own length,
 * through its handle (Taran 2026-12-02: its edge turned to lead the swing, so a cut sweeps edge first and not flat on).
 */
public final class BladeGrip {
    private BladeGrip() {}

    /**
     * A handheld item's blade runs along its sprite's diagonal, which item/handheld's third-person transform (turned 0,
     * -90 and 55 degrees) lays 10 degrees off the layer's y toward its -z; the same in either hand, as vanilla mirrors the
     * left hand's transform back to the right's.
     */
    static final float AXIS_Y = 0.98481F, AXIS_Z = -0.17365F;
    /** The middle of the handle (the sprite's pixel 3.5, 11.5), in the layer's frame (blocks). */
    static final float HANDLE_Y = -0.05248F, HANDLE_Z = 0.04644F;

    /** The grip worked out for the item about to be drawn, wrist, turn and roll (the render thread's only). */
    public static final float[] GRIP = new float[3];

    /** Turns the item about to be drawn in {@code pose}: {@code wrist}, {@code turn}, {@code roll} (radians, as above). */
    public static void apply(PoseStack pose, float wrist, float turn, float roll) {
        if (wrist != 0.0F) pose.mulPose(Axis.ZP.rotation(wrist));
        if (turn != 0.0F) pose.mulPose(Axis.XP.rotation(turn));
        if (roll != 0.0F) {
            pose.translate(0.0F, HANDLE_Y, HANDLE_Z);
            pose.mulPose(new Quaternionf().rotationAxis(roll, 0.0F, AXIS_Y, AXIS_Z));
            pose.translate(0.0F, -HANDLE_Y, -HANDLE_Z);
        }
    }
}
