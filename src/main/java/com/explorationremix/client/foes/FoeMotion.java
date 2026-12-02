package com.explorationremix.client.foes;

import com.explorationremix.combat.foes.FoeMove;

/**
 * One mob's body between frames (0.29.3): the springs its parts ride on, what it was last doing (to catch a fresh
 * blow or a landing as it happens), and its own ways ({@link Traits}: how it limps or lurches, how it holds its arms,
 * its breath). Kept per mob while it is drawn; see {@link FoePoses}.
 */
final class FoeMotion {
    /** The parts a model is posed by, by their part in the body. */
    static final int HEAD = 0, BODY = 1, R_ARM = 2, L_ARM = 3, R_LEG = 4, L_LEG = 5, ARMS = 6;
    /** A spider's or a creeper's legs: front to back, right then left. */
    static final int LEG0 = 6;
    static final int SLOTS = 14;
    /** A part's channels: its turn about X, Y and Z, and its height. */
    static final int CH = 4, X = 0, Y = 1, Z = 2, H = 3;

    final Traits traits;
    final FoePoses.Drive d = new FoePoses.Drive();

    // ------------------------------------------------------------------------------------------------ the whole body
    /** The bend at its hips (degrees: forward, to its right, to its left), a sway about its feet, a dip, a squash. */
    final FoeSpring lean = new FoeSpring(), twist = new FoeSpring(), roll = new FoeSpring();
    final FoeSpring swayX = new FoeSpring(), swayZ = new FoeSpring(), lift = new FoeSpring();
    final FoeSpring wide = new FoeSpring(), tall = new FoeSpring();
    /** A blow's jolt through the head and the arms (radians, settling back to nothing). */
    final FoeSpring headKickX = new FoeSpring(), headKickZ = new FoeSpring(), armKick = new FoeSpring();
    /** How much its feet are held to the ground (0 in the air, in water or riding). */
    final FoeSpring ground = new FoeSpring();
    float coreAt = Float.NaN;
    int lastHurt;
    FoeMove lastMove = FoeMove.NONE;
    FoeMove.Phase lastPhase = FoeMove.Phase.IDLE;

    // ------------------------------------------------------------------------------------------------ the parts
    /** Each part's channels as drawn, and vanilla's under them as last seen (to move along with vanilla's own walk). */
    final FoeSpring[] part = new FoeSpring[SLOTS * CH];
    final float[] lastVanilla = new float[SLOTS * CH];
    final boolean[] seen = new boolean[SLOTS * CH];
    float partsAt = Float.NaN, partsDt;
    boolean partsStep, partsSnap;
    /** How far its body was let down to keep its feet on the ground (model pixels), as last drawn. */
    float drop;
    /**
     * An armed mob's blade turned in its fist as last posed (0.33.4): this much of its arm's raise (radians a radian), so
     * a thrust drives the point forward and a cut reaches out along its sweep, and this much besides.
     */
    float gripK, gripAdd;
    /**
     * Its blade's wrist turn (about its arm's length: an axe heaved in both hands points down the middle) and its roll
     * about its own length (its edge leading the move, 2026-12-02), where its move aims them (radians, mirrored for a
     * left-handed mob), and as drawn: on springs, so a move cut short never snaps the blade round.
     */
    float wristAim, rollAim;
    final FoeSpring wrist = new FoeSpring(), bladeRoll = new FoeSpring();

    FoeMotion(Traits traits) {
        this.traits = traits;
        for (int i = 0; i < part.length; i++) part[i] = new FoeSpring();
    }

    /**
     * A mob's own ways, from its UUID (so every game shows it the same): how it walks (a limp on one leg, a lurch, a
     * drag), how it holds its arms and head, which arm leads a two-armed blow, and the rhythm of its breath and of its
     * shifts of weight.
     */
    static final class Traits {
        final long seed;
        /** How badly it limps (0 to 1), and on which leg (+1 its right). */
        final float limp;
        final int limpSide;
        /** Degrees it leans into its walk. */
        final float lurch;
        /** Degrees it rolls from leg to leg as it walks, and its shoulders swing against its steps. */
        final float sway, swing;
        /** Its head's tilt to a side (radians), and how much it lolls as it walks. */
        final float headTilt, loll;
        /** How much lower than vanilla's each arm is held (radians), and how far out. */
        final float armR, armL, spreadR, spreadL;
        /** Its left arm leads in a two-armed blow (else its right). */
        final boolean leftLead;
        /** Its own time (radians) and the length of its breath and between its shifts of weight (ticks). */
        final float phase, breath, shift;

        Traits(long seed) {
            this.seed = seed;
            long s = seed;
            float gait = unit(s = next(s));
            if (gait < 0.35F) {
                // a bad leg
                limp = 0.55F + 0.35F * unit(s = next(s));
                lurch = 3.0F + 3.0F * unit(s = next(s));
            } else if (gait < 0.6F) {
                // a lurch, bent over its own feet
                limp = 0.1F * unit(s = next(s));
                lurch = 9.0F + 5.0F * unit(s = next(s));
            } else if (gait < 0.8F) {
                // a drag: a foot that won't keep up, bent a little
                limp = 0.3F + 0.2F * unit(s = next(s));
                lurch = 5.0F + 3.0F * unit(s = next(s));
            } else {
                // steady
                limp = 0.12F * unit(s = next(s));
                lurch = 2.0F + 3.0F * unit(s = next(s));
            }
            limpSide = unit(s = next(s)) < 0.5F ? 1 : -1;
            sway = 2.0F + 4.0F * unit(s = next(s));
            swing = 2.0F + 3.0F * unit(s = next(s));
            float tilt = 0.05F + 0.23F * unit(s = next(s));
            headTilt = unit(s = next(s)) < 0.5F ? tilt : -tilt;
            loll = 0.06F + 0.1F * unit(s = next(s));
            armR = -0.1F + 0.45F * unit(s = next(s));
            armL = -0.1F + 0.45F * unit(s = next(s));
            spreadR = -0.12F + 0.24F * unit(s = next(s));
            spreadL = -0.12F + 0.24F * unit(s = next(s));
            leftLead = unit(s = next(s)) < 0.5F;
            phase = (float) (Math.PI * 2.0) * unit(s = next(s));
            breath = 55.0F + 30.0F * unit(s = next(s));
            shift = 90.0F + 80.0F * unit(s = next(s));
        }

        /** A mob's ways from its UUID's two halves. */
        static Traits of(long most, long least) { return new Traits(mix(most * 31L + least)); }

        /** A number from 0 to 1 for the {@code k}th spell of this mob's (its shifts of weight). */
        float roll(int k) { return unit(next(seed ^ (k * 0xD1B54A32D192ED03L))); }

        /** The next of a run of numbers (SplitMix64's step). */
        static long next(long s) { return mix(s + 0x9E3779B97F4A7C15L); }

        static long mix(long z) {
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }

        private static float unit(long z) { return (z >>> 40) / (float) (1L << 24); }
    }
}
