package com.explorationremix.creature.choir;

import com.explorationremix.creature.body.CreatureShape;

/**
 * The Hollow Choir measured (the remake, 0.26.3): its bones' lengths from its shape (geometry/hollow_choir.json, written
 * by tools/hollow_choir.py) and where everything hangs from its body, for the frame both sides pose it by
 * ({@link ChoirFrame}) and the walking body the player's game draws ({@link ChoirBody}).
 *
 * <p>Lengths are in blocks. Places on a body part are given in that part's own pixels, as the shape has them: left
 * (+x), down (+y) and back (+z) of the joint the part is measured from.
 */
public final class ChoirSpec {
    /** The six legs, in the order everything keeps them: front pair, middle pair, hind pair, left before right. */
    public static final String[] LEGS = {"front_left", "front_right", "mid_left", "mid_right", "hind_left", "hind_right"};
    /** How many pipes stand along its back, and how many splay out from each side of its chest. */
    public static final int CREST = 7, SIDE_PIPES = 3;
    /** The ribs: how many down each side of the chest. */
    public static final int RIBS = 4;

    /** Its back stands this high over the floor at rest, and its shoulders (where chest meets belly) this far ahead of its middle. */
    public static final double BACK = 3.6, SHOULDER = 0.3;
    /** Collapsed, its back lies this high over the floor: the chest's keel on the stone. */
    public static final double BACK_DOWN = 1.75;
    /** The neck rises this far over the line of the chest at rest, and the head tips this far down off the neck (radians). */
    public static final double NECK_RISE = 0.42, HEAD_TIP = 0.55;
    /** The tail's three pieces droop this far off the line before them at rest (radians). */
    public static final double[] TAIL_DROOP = {0.30, 0.22, 0.16};

    // ---- the spine (blocks)
    public final double hips, belly, chest;
    public final double[] neck = new double[2], tail = new double[3];
    // ---- the legs (blocks)
    public final double[] femur = new double[6], tibia = new double[6];
    /** Where each leg's hip hangs: on which part (0 chest, 2 hips), and where on it (pixels: left, down, back). */
    public final int[] hipPart = new int[6];
    public final double[][] hip = new double[6][3];
    /** Where each foot stands at rest: forward of its middle and out to its left (blocks; - for the right legs). */
    public final double[][] rest = new double[6][2];
    // ---- the ribs, the heart and the crest
    public final double ribUpper, ribLower;
    /** Each rib's hinge on the chest (pixels): out to the side, down from the back, and back from the neck's root (-z). */
    public static final double RIB_SIDE = 11.5, RIB_DOWN = 1.0;
    public static final double[] RIB_Z = {-29, -22, -15, -8};
    /** The heart hangs in the chest here (pixels). */
    public static final double[] HEART = {0, 18, -20};
    /** The crest's pipes: their lengths (blocks), and each one's root: on the chest (0), the belly (1) or the hips (2), how far back (px). */
    public final double[] crest = new double[CREST];
    public static final int[] CREST_ON = {0, 0, 0, 0, 1, 1, 2};
    public static final double[] CREST_Z = {-32, -24, -16, -8, -15, -6, 7};
    /**
     * How far back each pipe of the crest leans at rest (radians): fanned like a sail, the front one leaning a little
     * forward over its neck and each one behind it further back, so their mouths stand apart.
     */
    public static final double[] CREST_LEAN = {-0.16, -0.02, 0.12, 0.27, 0.43, 0.60, 0.78};
    public final double[] side = new double[SIDE_PIPES];
    public static final double[] SIDE_Z = {-27, -21, -15};
    /** The side pipes splay out and lean back this far (radians). */
    public static final double SIDE_SPLAY = 0.62, SIDE_LEAN = 0.30;
    /** The jaw's hinge on the head (pixels). */
    public static final double[] JAW = {0, 5, -9};

    public ChoirSpec(CreatureShape shape) {
        double k = 1 / 16.0;
        chest = depth(shape, "chest") * k;
        belly = depth(shape, "belly") * k;
        hips = depth(shape, "hips") * k;
        neck[0] = depth(shape, "neck1") * k;
        neck[1] = depth(shape, "neck2") * k;
        for (int i = 0; i < 3; i++) tail[i] = depth(shape, "tail" + (i + 1)) * k;
        for (int i = 0; i < 6; i++) {
            femur[i] = reach(shape, LEGS[i] + "_femur", false) * k;
            tibia[i] = reach(shape, LEGS[i] + "_tibia", true) * k;
            boolean left = left(i);
            int pair = i / 2;
            double side = left ? 1 : -1;
            // the front and middle legs hang from under the chest's sides, the hind legs from the hips' pelvis
            hipPart[i] = pair == 2 ? 2 : 0;
            hip[i][0] = side * (pair == 2 ? 11 : 10);
            hip[i][1] = pair == 2 ? 14 : 18;
            hip[i][2] = pair == 0 ? -30 : pair == 1 ? -5 : 12;
            rest[i][0] = pair == 0 ? 4.3 : pair == 1 ? 0.5 : -3.0;
            rest[i][1] = side * (pair == 0 ? 2.7 : pair == 1 ? 3.6 : 3.1);
        }
        ribUpper = reach(shape, "rib_l0_a", false) * k;
        ribLower = reach(shape, "rib_l0_b", false) * k;
        for (int i = 0; i < CREST; i++) crest[i] = reach(shape, "pipe" + i, false) * k;
        for (int i = 0; i < SIDE_PIPES; i++) side[i] = reach(shape, "side_l" + i, false) * k;
    }

    public static boolean left(int leg) { return leg % 2 == 0; }

    /** 0 the front pair, 1 the middle, 2 the hind. */
    public static int pair(int leg) { return leg / 2; }

    /** The whole reach of a leg, hip to foot. */
    public double reach(int leg) { return femur[leg] + tibia[leg]; }

    /** How deep a part's deepest box runs along z (pixels): its length along the spine. */
    private static double depth(CreatureShape shape, String part) {
        double d = 0;
        for (CreatureShape.Box b : shape.part(part).boxes) d = Math.max(d, b.d());
        return d;
    }

    /** How far a rod reaches along its own y: to the end of its furthest box (the claw's tip), or its first box's length. */
    private static double reach(CreatureShape shape, String part, boolean toTip) {
        double y = 0;
        for (CreatureShape.Box b : shape.part(part).boxes) {
            if (!toTip) return b.h();
            y = Math.max(y, b.y() + b.h());
        }
        return y;
    }

    private static volatile ChoirSpec shared;

    /** The one measure of the Choir every frame and body is laid out by. */
    public static ChoirSpec shared() {
        ChoirSpec s = shared;
        if (s == null) {
            synchronized (ChoirSpec.class) {
                s = shared;
                if (s == null) shared = s = new ChoirSpec(CreatureShape.load("hollow_choir"));
            }
        }
        return s;
    }
}
