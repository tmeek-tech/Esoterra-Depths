package com.explorationremix.creature.choir;

import com.explorationremix.creature.body.CreatureShape;
import com.explorationremix.creature.body.MossbackRig;

import java.util.ArrayList;
import java.util.List;

/**
 * The Hollow Choir's drawn shape (the remake, 0.26.5), rigged: every part a solid bone, its corners kept in its own
 * frame (pixels) with their place on the texture, for {@link ChoirPose} to lay on the body each frame. Every face keeps
 * the texture vanilla's model boxes give it (ModelPart.Cube's layout), so the painting lands where
 * tools/hollow_choir.py put it. Built once from the shape.
 */
public final class ChoirRig {
    public final CreatureShape shape;
    public final ChoirSpec spec;

    /** Four to a quad: each vertex's part, its place in the part's own frame (pixels) and on the texture (0 to 1). */
    final int vertexCount;
    final int[] vPart;
    final float[] vx, vy, vz, vu, vv;
    final int partCount;

    // the parts, by their index in the shape
    final int chest, belly, hips, neck1, neck2, head, jaw, heart;
    final int[] tail = new int[3];
    /** Per side (left, right), per rib front to back: the upper and the lower bone. */
    final int[][][] rib = new int[2][ChoirSpec.RIBS][2];
    final int[] pipe = new int[ChoirSpec.CREST];
    final int[][] side = new int[2][ChoirSpec.SIDE_PIPES];
    /** Per leg ({@link ChoirSpec#LEGS}): femur and tibia. */
    final int[][] leg = new int[6][2];
    /** What kind of light each part carries, for the glow pass ({@link ChoirPose#glow}). */
    final int[] kind;
    static final int BODY = 0, HEART = 1, HEAD = 2, PIPE = 3, BLADE = 4;

    public ChoirRig(CreatureShape shape, ChoirSpec spec) {
        this.shape = shape;
        this.spec = spec;
        partCount = shape.parts.size();
        chest = shape.part("chest").index;
        belly = shape.part("belly").index;
        hips = shape.part("hips").index;
        neck1 = shape.part("neck1").index;
        neck2 = shape.part("neck2").index;
        head = shape.part("head").index;
        jaw = shape.part("jaw").index;
        heart = shape.part("heart").index;
        for (int i = 0; i < 3; i++) tail[i] = shape.part("tail" + (i + 1)).index;
        for (int s = 0; s < 2; s++)
            for (int k = 0; k < ChoirSpec.RIBS; k++) {
                String n = "rib_" + (s == 0 ? "l" : "r") + k;
                rib[s][k][0] = shape.part(n + "_a").index;
                rib[s][k][1] = shape.part(n + "_b").index;
            }
        for (int k = 0; k < ChoirSpec.CREST; k++) pipe[k] = shape.part("pipe" + k).index;
        for (int s = 0; s < 2; s++)
            for (int k = 0; k < ChoirSpec.SIDE_PIPES; k++) side[s][k] = shape.part("side_" + (s == 0 ? "l" : "r") + k).index;
        for (int i = 0; i < 6; i++) {
            leg[i][0] = shape.part(ChoirSpec.LEGS[i] + "_femur").index;
            leg[i][1] = shape.part(ChoirSpec.LEGS[i] + "_tibia").index;
        }
        kind = new int[partCount];
        kind[heart] = HEART;
        kind[head] = HEAD;
        kind[jaw] = HEAD;
        for (int p : pipe) kind[p] = PIPE;
        for (int[] s : side) for (int p : s) kind[p] = PIPE;
        kind[leg[0][1]] = BLADE;
        kind[leg[1][1]] = BLADE;

        List<double[]> verts = new ArrayList<>();
        List<Integer> parts = new ArrayList<>();
        for (CreatureShape.Part p : shape.parts) {
            for (CreatureShape.Box box : p.boxes) {
                for (double[][] q : MossbackRig.faces(box)) {
                    double ax = q[2][0] - q[0][0], ay = q[2][1] - q[0][1], az = q[2][2] - q[0][2];
                    double bx = q[3][0] - q[1][0], by = q[3][1] - q[1][1], bz = q[3][2] - q[1][2];
                    double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
                    if (Math.sqrt(nx * nx + ny * ny + nz * nz) < 1.0E-6) continue;
                    for (double[] c : q) {
                        verts.add(new double[]{c[0], c[1], c[2], c[3] / shape.texWidth, c[4] / shape.texHeight});
                        parts.add(p.index);
                    }
                }
            }
        }
        vertexCount = verts.size();
        vPart = new int[vertexCount];
        vx = new float[vertexCount]; vy = new float[vertexCount]; vz = new float[vertexCount];
        vu = new float[vertexCount]; vv = new float[vertexCount];
        for (int i = 0; i < vertexCount; i++) {
            double[] v = verts.get(i);
            vPart[i] = parts.get(i);
            vx[i] = (float) v[0]; vy[i] = (float) v[1]; vz[i] = (float) v[2];
            vu[i] = (float) v[3]; vv[i] = (float) v[4];
        }
    }

    public int quadCount() { return vertexCount / 4; }

    private static volatile ChoirRig shared;

    /** The one rig every Choir is drawn with. */
    public static ChoirRig shared() {
        ChoirRig r = shared;
        if (r == null) {
            synchronized (ChoirRig.class) {
                r = shared;
                if (r == null) shared = r = new ChoirRig(CreatureShape.load("hollow_choir"), ChoirSpec.shared());
            }
        }
        return r;
    }
}
