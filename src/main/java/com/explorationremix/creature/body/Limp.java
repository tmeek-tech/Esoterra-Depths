package com.explorationremix.creature.body;

import org.joml.Matrix3d;
import org.joml.Vector3d;

/**
 * One of this mod's own creatures as the body it falls as when it dies (client.ragdoll, 0.32.8). Its drawn shape is
 * its pose's quads (plain numbers, worked out each frame), so its body is made of those: the corners as posed the
 * moment it died, gathered into groups (a part, a slice of its skin, a plate), the groups into pieces ({@link #plan}).
 * Every frame after, its body moves each corner where its piece now lies (between two pieces, for skin over a joint)
 * and hands the pose back ({@link #placed}) to place what it keeps for itself (spines it lays down round it) and to be
 * drawn as ever, glowing layers and all.
 * <p>
 * Places are blocks from the origin its pose was computed from (where the creature is drawn), with the world's axes.
 */
public interface Limp {
    /** Corners in use, four to a quad. */
    int corners();

    /** The corners as posed: read the moment it dies, written by its body after (from the origin of the frame drawn). */
    float[] xs();

    float[] ys();

    float[] zs();

    /** Which group each corner is in, by corner (may be empty: a creature drawn by its model's parts, placed by piece). */
    int[] groupOf();

    int groups();

    /**
     * How it comes apart, as it is posed now: its pieces and the groups each carries, its joints, and its own touch (a
     * fold, a roll). Returns what it keeps of this moment for {@link #placed} (one body's own; may be null).
     */
    Object plan(Plan plan);

    /**
     * Its body has moved the corners it carries ({@code age} ticks after it died), none left in the rock: the pose
     * places what it keeps for itself ({@link Plan#own}) from where its pieces have gone ({@code pieces}, by piece),
     * pressing those onto the rock too ({@code rock}), lights each group {@code light[group]}, and works out its quads'
     * facings: ready to draw.
     */
    void placed(int[] light, Object kept, Moved[] pieces, Rock rock, double age);

    /** The light at a point of the world. */
    interface Light {
        int at(double x, double y, double z);
    }

    /** The rock round a fallen body (from the origin of the frame drawn). */
    interface Rock {
        /** Nothing: a body lying nowhere. */
        Rock NONE = p -> false;

        /** Moves a point that has come to lie in the rock out onto it (the shortest way); whether it did. */
        boolean out(Vector3d p);

        /** The same for each corner {@code from} to {@code to} of these. */
        default void out(float[] xs, float[] ys, float[] zs, int from, int to, Vector3d scratch) {
            for (int i = from; i < to; i++) {
                if (!out(scratch.set(xs[i], ys[i], zs[i]))) continue;
                xs[i] = (float) scratch.x;
                ys[i] = (float) scratch.y;
                zs[i] = (float) scratch.z;
            }
        }
    }

    /** How a piece has moved since its creature died: a point that was at p is now at {@code at + turn (p - from)}. */
    final class Moved {
        /** Its middle then (from the origin it died at) and now (from the origin of the frame drawn). */
        public final Vector3d from = new Vector3d(), at = new Vector3d();
        /** Its turn since. */
        public final Matrix3d turn = new Matrix3d();

        /** Where a point of it that was at {@code p} is now. */
        public Vector3d place(Vector3d p, Vector3d out) {
            out.set(p).sub(from);
            turn.transform(out);
            return out.add(at);
        }

        /** Which way a way of it that was {@code v} points now. */
        public Vector3d way(Vector3d v, Vector3d out) {
            return turn.transform(out.set(v));
        }
    }

    /** What its pose says of how it comes apart (a body made of it by client.ragdoll). */
    interface Plan {
        /** A new piece weighing {@code density} (water 1), its own axes x and y (z is x cross y) the world's ways given. */
        int piece(double density, Vector3d x, Vector3d y);

        /**
         * A box of {@code piece}'s shape: round these groups' corners as posed now (square with its axes), drawn in by
         * {@code inset} blocks each way. Those groups ride on it.
         */
        void box(int piece, double inset, int... groups);

        /** A box of {@code piece}'s shape given outright: its middle (now) and half its size along its own axes. */
        void box(int piece, Vector3d centre, double hx, double hy, double hz);

        /** These groups ride on {@code piece} (they are part of no box of it: fine parts, frills, wings). */
        void ride(int piece, int... groups);

        /** This group rides between two pieces: {@code t} of the way to {@code b} (skin over a joint). */
        void blend(int group, int a, int b, double t);

        /** These groups the pose places itself, from where the pieces lie ({@link Limp#placed}). */
        void own(int... groups);

        /**
         * Joins {@code child} to {@code parent} at {@code at}, the child's bone running along {@code along} from there
         * and its joint's front {@code toward} (any way across the bone). From the way it lies now the child may swing
         * up to {@code fwd} radians towards that front and {@code back} away from it, {@code side} either way across,
         * and twist {@code twist} either way. Returns the joint.
         */
        int join(int parent, int child, Vector3d at, Vector3d along, Vector3d toward, double fwd, double back, double side, double twist);

        /**
         * From {@code from} ticks after it dies the joint's child is pulled round until its bone runs along
         * {@code along} (as its parent lies now), {@code drive} of the way a tick: a leg folding, a body curling.
         */
        void want(int joint, Vector3d along, double drive, int from);

        /**
         * These pieces pass through each other (thin legs that fold in over each other: pressed apart, two stilts lying
         * across each other on the rock would go on jolting each other for ever). Each call a set of its own.
         */
        void through(int... pieces);

        /** Its middle piece, and which ways its front and its back face as it dies. */
        void root(int piece, Vector3d front, Vector3d up);

        /** Its head's piece (a blow there tips it further). */
        void head(int piece);
    }
}
