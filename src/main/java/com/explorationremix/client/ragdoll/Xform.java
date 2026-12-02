package com.explorationremix.client.ragdoll;

import org.joml.Matrix4d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/**
 * Where a thing is, which way it is turned and how big it is: a turn, then a uniform scale, then a move (a point p goes
 * to {@code t + s * r(p)}). A model part's frame is one of these (the game's own are the same but for the odd stretched
 * one, which is kept as near as uniform can).
 */
final class Xform {
    final Quaterniond r = new Quaterniond();
    final Vector3d t = new Vector3d();
    double s = 1.0;

    Xform set(Xform o) {
        r.set(o.r);
        t.set(o.t);
        s = o.s;
        return this;
    }

    Xform identity() {
        r.identity();
        t.zero();
        s = 1.0;
        return this;
    }

    /** {@code a} then {@code b} within it ({@code a * b}) into this (this may be either). */
    Xform mul(Xform a, Xform b) {
        // t = a.t + a.s * a.r(b.t), computed before r is overwritten
        double bx = b.t.x, by = b.t.y, bz = b.t.z, bs = b.s;
        Vector3d v = a.r.transform(new Vector3d(bx, by, bz)).mul(a.s).add(a.t);
        Quaterniond q = new Quaterniond(a.r).mul(b.r);
        double sc = a.s * bs;
        r.set(q).normalize();
        t.set(v);
        s = sc;
        return this;
    }

    /** The inverse of {@code a} into this. */
    Xform invert(Xform a) {
        Quaterniond inv = new Quaterniond(a.r).conjugate();
        double si = 1.0 / a.s;
        Vector3d v = inv.transform(new Vector3d(a.t)).mul(-si);
        r.set(inv);
        t.set(v);
        s = si;
        return this;
    }

    Vector3d apply(double x, double y, double z, Vector3d out) {
        return r.transform(out.set(x, y, z)).mul(s).add(t);
    }

    /** A model part's own move within its parent, from its fields (pixels and radians, as the game keeps them). */
    Xform part(float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale, float zScale) {
        r.rotationZYX(zRot, yRot, xRot);
        t.set(x / 16.0, y / 16.0, z / 16.0);
        s = (xScale + yScale + zScale) / 3.0;
        return this;
    }

    /**
     * From a draw matrix: the turn as its columns give it (each brought back to unit length, so a renderer's stretch is
     * left out of the turn), the scale as the stretch's volume would have it, and the move.
     */
    Xform from(Matrix4d m) {
        m.getNormalizedRotation(r);
        r.normalize();
        double det = m.determinant3x3();
        s = Math.cbrt(Math.abs(det));
        if (!(s > 1.0E-9)) s = 1.0;
        m.getTranslation(t);
        return this;
    }

    /**
     * The turn as a model part's three angles (x, y, z radians in the order the game applies them: x first, then y,
     * then z), into {@code out}.
     */
    static Vector3d eulerZYX(Quaterniond q, Vector3d out) {
        double x = q.x, y = q.y, z = q.z, w = q.w;
        // the rotation matrix's entries that are needed
        double m00 = 1.0 - 2.0 * (y * y + z * z);
        double m10 = 2.0 * (x * y + w * z);
        double m20 = 2.0 * (x * z - w * y);
        double m21 = 2.0 * (y * z + w * x);
        double m22 = 1.0 - 2.0 * (x * x + y * y);
        double m01 = 2.0 * (x * y - w * z);
        double m11 = 1.0 - 2.0 * (x * x + z * z);
        double sy = -m20;
        if (sy > 0.999999) {
            // straight up: x and z turn about the same axis, put it all in z
            out.set(0.0, Math.PI * 0.5, Math.atan2(-m01, m11));
        } else if (sy < -0.999999) {
            out.set(0.0, -Math.PI * 0.5, Math.atan2(-m01, m11));
        } else {
            out.set(Math.atan2(m21, m22), Math.asin(sy), Math.atan2(m10, m00));
        }
        return out;
    }

    boolean finite() {
        return Double.isFinite(t.x) && Double.isFinite(t.y) && Double.isFinite(t.z) && Double.isFinite(r.x) && Double.isFinite(r.y)
                && Double.isFinite(r.z) && Double.isFinite(r.w) && Double.isFinite(s);
    }
}
