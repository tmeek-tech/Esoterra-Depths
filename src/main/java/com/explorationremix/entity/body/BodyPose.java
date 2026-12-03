package com.explorationremix.entity.body;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import javax.annotation.Nullable;

/**
 * How a player's body lies once it has come to rest (2026-12-03): each of its six pieces' place (blocks from the body's
 * own place) and turn. The game of whoever saw it fall works it out ({@code client.ragdoll}) and tells the server, which
 * keeps it with the body, so the body lies as it fell for everyone who comes by later, and after the world is loaded
 * again. Pure numbers and the tag they are kept in: tested in BodyPoseTest.
 */
public final class BodyPose {
    /** The pieces, in the order they are kept: a humanoid ragdoll's (client.ragdoll.RagSpec.humanoid). */
    public static final String[] PIECES = {"torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"};
    /** Numbers kept for each piece: its place (x y z) and its turn (a quaternion x y z w). */
    public static final int PER = 7;
    /** How far a piece may lie from the body's middle piece (blocks): further, the report is not believed. */
    public static final double REACH = 3.0;

    /** Each piece's place and turn, {@link #PER} numbers a piece in {@link #PIECES}' order. */
    public final float[] v;

    public BodyPose(float[] v) {
        if (v.length != PIECES.length * PER) throw new IllegalArgumentException("a body has " + PIECES.length + " pieces");
        this.v = v;
    }

    /** Where piece {@code i} lies (blocks from the body's place). */
    public double x(int i) { return v[i * PER]; }

    public double y(int i) { return v[i * PER + 1]; }

    public double z(int i) { return v[i * PER + 2]; }

    public static int index(String piece) {
        for (int i = 0; i < PIECES.length; i++) if (PIECES[i].equals(piece)) return i;
        return -1;
    }

    /**
     * A pose as a game reported it, or null if it can't be how a body lies: a number not finite, a turn that is no
     * turn, or a piece further than {@link #REACH} from the middle one. Each turn is made exactly one long.
     */
    @Nullable
    public static BodyPose checked(float[] v) {
        if (v == null || v.length != PIECES.length * PER) return null;
        for (float f : v) if (!Float.isFinite(f)) return null;
        float[] c = v.clone();
        for (int i = 0; i < PIECES.length; i++) {
            int o = i * PER;
            double qx = c[o + 3], qy = c[o + 4], qz = c[o + 5], qw = c[o + 6];
            double len = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw);
            if (len < 0.8 || len > 1.2) return null;
            c[o + 3] = (float) (qx / len);
            c[o + 4] = (float) (qy / len);
            c[o + 5] = (float) (qz / len);
            c[o + 6] = (float) (qw / len);
            double dx = c[o] - c[0], dy = c[o + 1] - c[1], dz = c[o + 2] - c[2];
            if (dx * dx + dy * dy + dz * dz > REACH * REACH) return null;
        }
        return new BodyPose(c);
    }

    /** The same pose seen from a place {@code dx dy dz} from this one's (each piece that much nearer). */
    public BodyPose moved(double dx, double dy, double dz) {
        float[] c = v.clone();
        for (int i = 0; i < PIECES.length; i++) {
            int o = i * PER;
            c[o] = (float) (c[o] - dx);
            c[o + 1] = (float) (c[o + 1] - dy);
            c[o + 2] = (float) (c[o + 2] - dz);
        }
        return new BodyPose(c);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        t.put("p", l);
        return t;
    }

    /** The pose kept in {@code t}, or null if it keeps none (or one that can't be). */
    @Nullable
    public static BodyPose load(@Nullable CompoundTag t) {
        if (t == null || !t.contains("p", Tag.TAG_LIST)) return null;
        ListTag l = t.getList("p", Tag.TAG_FLOAT);
        if (l.size() != PIECES.length * PER) return null;
        float[] v = new float[l.size()];
        for (int i = 0; i < v.length; i++) v[i] = l.getFloat(i);
        return checked(v);
    }
}
