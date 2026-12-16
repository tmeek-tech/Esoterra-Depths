package com.explorationremix.client.ragdoll;

/**
 * A monster's pose as last drawn (client.ragdoll, 0.32.x): every part's fields, its draw frame and where it was drawn.
 * Kept for the living so that the body that falls starts in the very pose the player last saw (mid-stride, mid-flinch),
 * not the dead stance vanilla sets up the frame after.
 */
final class Snap {
    ModelTree tree;
    float[] f = new float[0];
    boolean[] vis = new boolean[0], draw = new boolean[0];
    /** Whether each part's children were drawn at its size (vanilla's always are; Citadel's only when told). */
    boolean[] passes = new boolean[0];
    /** The model's draw frame, from where the mob was drawn (blocks, the world's axes). */
    final Xform frame = new Xform();
    boolean young;
    /** Where the mob was drawn (its place between ticks). */
    double x, y, z;
    /** The frame it was taken in. */
    long when = Long.MIN_VALUE;

    void take(ModelTree t, Xform frame, boolean young, double x, double y, double z, long when) {
        int n = t.size();
        if (f.length != n * ModelTree.FIELDS) {
            f = new float[n * ModelTree.FIELDS];
            vis = new boolean[n];
            draw = new boolean[n];
            passes = new boolean[n];
        }
        tree = t;
        t.read(f, vis, draw, passes);
        this.frame.set(frame);
        this.young = young;
        this.x = x;
        this.y = y;
        this.z = z;
        this.when = when;
    }
}
