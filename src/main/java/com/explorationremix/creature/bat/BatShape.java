package com.explorationremix.creature.bat;

/**
 * How one bat of a {@link BatFlock} is drawn. Its body and head are small boxes with two ears on top; each wing is two
 * panels of membrane, the arm's (shoulder and hip to wrist) and the hand's (wrist out to the tip, swept back), so a
 * beat bends at the wrist as a bat's does: the arm leads and the hand follows a little after, and on the upstroke the
 * wing draws in a little. Flying, the bat's head leads the way it flies, banked into its turns; hanging, it hangs head
 * down from its point under the ceiling, its feet at the point and its wings wrapped round its belly, now and then
 * stretching one out; between the two it turns over by the shortest way round, as one swinging up onto the rock.
 *
 * <p>A bat is about {@link #SIZE} times {@link #SPAN} across the wings (a block and a little more), each its own size
 * ({@link #scale}). Plain numbers and no game
 * classes, so the game's renderer and the offline test pictures draw the very same bat: corners come out through a
 * {@link Sink}, four to a quad, with the texture's coordinates (0 to 1 across its 32 by 32 pixels) and a normal.
 */
public final class BatShape {
    private BatShape() {}

    /** Takes the drawn bat's corners, four to a quad, round it in order. */
    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    // ------------------------------------------------------------------------------------------------ sizes
    // In the bat's own frame: x to its left, y out of its back, z out of its head (so the frame turns into the world's
    // without a mirror: x is y across z); blocks, before its own scale. It is the same either side, so a wing "side 1"
    // is its left and "side -1" its right.
    static final double BODY_W = 0.034, BODY_H = 0.028, BODY_BACK = -0.072, BODY_FRONT = 0.058;
    static final double HEAD_W = 0.027, HEAD_LO = -0.02, HEAD_HI = 0.028, HEAD_BACK = 0.05, HEAD_FRONT = 0.104;
    static final double EAR_X = 0.016, EAR_Z = 0.074, EAR_TALL = 0.044, EAR_WIDE = 0.011, EAR_LEAN = 0.014;
    /** Where the wing joins the body (the shoulder; its trailing edge joins at the hip, behind it). */
    static final double SHOULDER_X = 0.03, SHOULDER_Y = 0.01, SHOULDER_Z = 0.03, HIP_Z = -0.06;
    /** The arm (shoulder to wrist) and the hand (wrist to tip), out from the body. */
    static final double ARM = 0.125, HAND = 0.16;
    /** The wing's trailing edge: at the wrist (behind the shoulder), and halfway out the hand; the tip's sweep back. */
    static final double TRAIL_WRIST = -0.125, TRAIL_HAND = -0.12, TIP_SWEEP = -0.07;
    /** The tail's membrane runs back this far behind the hips. */
    static final double TAIL = -0.115;
    /** Across the wings, tip to tip, at its own size 1. */
    public static final double SPAN = 2.0 * (SHOULDER_X + ARM + HAND);
    /** Hanging, its body's middle is this far under the point its feet grip. */
    static final double HANG_DROP = -BODY_BACK + 0.012;

    // ------------------------------------------------------------------------------------------------ the wingbeat
    /** The arm's angle above level at the middle of its beat, how far it beats either way, and the hand's (degrees). */
    static final double BIAS = 10.0, BEAT_ARM = 52.0, BEAT_HAND = 32.0;
    /** How far behind the arm the hand beats (radians of the beat). */
    static final double HAND_LAG = 0.85;
    /** On the upstroke the wing draws in: the arm to this share of its reach, the hand to this. */
    static final double UP_ARM = 0.9, UP_HAND = 0.62;
    /** Folded: the arm swung down this far past level and the hand on round under the belly, both drawn in to this share. */
    static final double FOLD_ARM = -100.0, FOLD_HAND = -78.0, FOLD_SPAN = 0.3;
    /** A hanging bat's stretch: the wing half out, down and to the side, opened this far at most. */
    static final double STRETCH_ARM = -40.0, STRETCH_HAND = 18.0, STRETCH_OPEN = 0.7;

    // ------------------------------------------------------------------------------------------------ the texture
    // 32 by 32 pixels (tools/cave_bats.py paints it): its back and belly fur, its face and the fur of its head, its
    // ears, and the two halves of a wing's membrane (the arm's on the left, the hand's on the right), each with its
    // leading edge along the top and its trailing edge, scalloped between the fingers, along the bottom.
    static final float[] BACK = px(0, 0, 8, 8), BELLY = px(0, 8, 8, 16), FACE = px(8, 0, 16, 8), HEAD = px(8, 8, 16, 16),
            EAR = px(16, 0, 20, 6), WING_ARM = px(0, 16, 16, 32), WING_HAND = px(16, 16, 32, 32), TAIL_SKIN = px(20, 8, 28, 14);

    private static float[] px(int x0, int y0, int x1, int y1) {
        return new float[]{x0 / 32.0F, y0 / 32.0F, x1 / 32.0F, y1 / 32.0F};
    }

    /**
     * Every bat is drawn this much bigger than the frame's numbers above (a small bat's, a span of {@link #SPAN}): about
     * a vanilla bat's size, so a colony hanging on a far ceiling still reads as bats, not specks.
     */
    public static final double SIZE = 1.75;

    /** A bat's own size: {@link #SIZE} times 0.9 to 1.1, from its number. */
    public static double scale(long seed, int id) {
        return SIZE * (0.9 + 0.2 * Roosts.unit(seed, id, 40));
    }

    /** Which of its wings a hanging bat stretches: its right (true) or its left. */
    static boolean stretchesRight(long seed, int id) {
        return Roosts.unit(seed, id, 41) < 0.5;
    }

    /**
     * Where a bat's body is drawn, between ticks ({@code t} 0 to 1): its place in the flight, or under its point as it
     * hangs. Into {@code out} (x, y, z).
     */
    public static void centre(BatFlock f, int i, double t, double scale, double[] out) {
        double h = smooth(f.hang(i, t));
        out[0] = f.x(i, t);
        out[1] = f.y(i, t) - HANG_DROP * scale * h;
        out[2] = f.z(i, t);
    }

    // a bat's frame and the corners worked out for it (one bat at a time: the drawing is single-threaded)
    private static final double[] Q_FLY = new double[4], Q_HANG = new double[4], Q = new double[4], M = new double[9];
    private static final double[] C = new double[3];
    private static final double[][] P = new double[16][3];

    /**
     * Draws bat i of the flock as it is between ticks ({@code t} 0 to 1), {@code scale} times its size, its corners
     * given less (ox, oy, oz).
     */
    public static synchronized void draw(BatFlock f, int i, double t, double scale, long seed, double ox, double oy, double oz, Sink out) {
        double h = smooth(f.hang(i, t));
        centre(f, i, t, scale, C);
        // the frame: in flight from its heading and bank, hanging head down facing its way; in between, turning over
        double hx = f.fx(i, t), hy = f.fy(i, t), hz = f.fz(i, t);
        flyingFrame(hx, hy, hz, f.roll(i, t), Q_FLY);
        hangingFrame(f.hangYaw(i), Q_HANG);
        if (h <= 0.0) System.arraycopy(Q_FLY, 0, Q, 0, 4);
        else if (h >= 1.0) System.arraycopy(Q_HANG, 0, Q, 0, 4);
        else slerp(Q_FLY, Q_HANG, h, Q);
        matrix(Q, M);
        double s = scale;
        double cx = C[0] - ox, cy = C[1] - oy, cz = C[2] - oz;

        // the body and the head
        box(cx, cy, cz, s, -BODY_W, -BODY_H, BODY_BACK, BODY_W, BODY_H, BODY_FRONT, BACK, BELLY, BACK, out);
        box(cx, cy, cz, s, -HEAD_W, HEAD_LO, HEAD_BACK, HEAD_W, HEAD_HI, HEAD_FRONT, HEAD, HEAD, FACE, out);
        // the ears, leaning back a little
        for (int side = -1; side <= 1; side += 2) {
            set(0, side * (EAR_X - EAR_WIDE), HEAD_HI, EAR_Z + 0.006);
            set(1, side * (EAR_X + EAR_WIDE), HEAD_HI, EAR_Z - 0.006);
            set(2, side * (EAR_X + EAR_WIDE * 0.35), HEAD_HI + EAR_TALL, EAR_Z - EAR_LEAN);
            set(3, side * (EAR_X - EAR_WIDE * 0.25), HEAD_HI + EAR_TALL * 0.92, EAR_Z - EAR_LEAN + 0.004);
            quad(cx, cy, cz, s, 0, 1, 2, 3, EAR, side < 0, out);
        }

        // the wings
        double beat = f.flap(i, t);
        double open = smooth(f.open(i, t));
        double stretch = f.stretch(i);
        boolean right = stretchesRight(seed, f.id(i));
        for (int side = -1; side <= 1; side += 2) {
            double o = open;
            // hanging, the stretching wing comes half out
            if (stretch > 0.0 && (side < 0) == right) o = Math.max(o, STRETCH_OPEN * stretch * h);
            wing(cx, cy, cz, s, side, beat, o, h, out);
        }
        // the tail's membrane between the legs
        set(0, SHOULDER_X * 0.8, SHOULDER_Y - 0.004, HIP_Z);
        set(1, -SHOULDER_X * 0.8, SHOULDER_Y - 0.004, HIP_Z);
        set(2, -0.006, SHOULDER_Y - 0.008, TAIL);
        set(3, 0.006, SHOULDER_Y - 0.008, TAIL);
        quad(cx, cy, cz, s, 0, 1, 2, 3, TAIL_SKIN, true, out);
    }

    /**
     * One wing ({@code side} 1 its left, -1 its right): the arm's panel from the shoulder and hip out to the wrist, the
     * hand's from the wrist out to the tip. How far up each is comes from the beat, blended to the folded pose as the
     * wing closes ({@code open} 0) and, hanging ({@code hang}), to the stretched pose rather than the beat.
     */
    private static void wing(double cx, double cy, double cz, double s, int side, double beat, double open, double hang, Sink out) {
        double sin = Math.sin(beat), up = Math.max(0.0, Math.cos(beat));
        // spread: the beat in flight, the stretch hanging
        double armSpread = lerp(BIAS + BEAT_ARM * sin, STRETCH_ARM, hang);
        double handSpread = lerp(BEAT_HAND * Math.sin(beat - HAND_LAG), STRETCH_HAND, hang);
        double armReach = lerp(1.0 - (1.0 - UP_ARM) * up, 1.0, hang), handReach = lerp(1.0 - (1.0 - UP_HAND) * up, 1.0, hang);
        double arm = Math.toRadians(lerp(FOLD_ARM, armSpread, open));
        double hand = arm + Math.toRadians(lerp(FOLD_HAND, handSpread, open));
        double ar = ARM * lerp(FOLD_SPAN, armReach, open), hr = HAND * lerp(FOLD_SPAN, handReach, open);
        double ax = Math.cos(arm), ay = Math.sin(arm), hx = Math.cos(hand), hy = Math.sin(hand);
        // shoulder, wrist, the trailing edge at the wrist, the hip
        double sx = SHOULDER_X, sy = SHOULDER_Y, sz = SHOULDER_Z;
        double wx = sx + ax * ar, wy = sy + ay * ar, wz = sz + 0.006 * (ar / ARM);
        double fold = 0.45 + 0.55 * (ar / ARM);           // a closing wing's chord bunches up too
        double px = sx + ax * ar * 0.9, py = sy + ay * ar * 0.9, pz = sz + TRAIL_WRIST * fold;
        double k = hr / HAND;
        // the tip, and the trailing edge halfway out the hand
        double tx = wx + hx * hr, ty = wy + hy * hr, tz = wz + TIP_SWEEP * k;
        double mx = wx + hx * hr * 0.55, my = wy + hy * hr * 0.55, mz = wz + TRAIL_HAND * fold * (0.5 + 0.5 * k);
        set(0, side * sx, sy, sz);
        set(1, side * wx, wy, wz);
        set(2, side * px, py, pz);
        set(3, side * sx, sy, HIP_Z);
        set(4, side * tx, ty, tz);
        set(5, side * mx, my, mz);
        quad(cx, cy, cz, s, 0, 1, 2, 3, WING_ARM, side < 0, out);
        quad(cx, cy, cz, s, 1, 4, 5, 2, WING_HAND, side < 0, out);
    }

    // ------------------------------------------------------------------------------------------------ corners

    private static void set(int k, double x, double y, double z) {
        P[k][0] = x; P[k][1] = y; P[k][2] = z;
    }

    /**
     * The quad on the frame points a, b, c, d (in the bat's frame, {@code s} times its size, about its body's middle
     * at (cx, cy, cz)), cut from the texture's {@code uv} with a's corner at its top left; its normal from its corners.
     */
    private static void quad(double cx, double cy, double cz, double s, int a, int b, int c, int d, float[] uv, Sink out) {
        quad(cx, cy, cz, s, a, b, c, d, uv, false, out);
    }

    /**
     * As {@link #quad(double, double, double, double, int, int, int, int, float[], Sink)}, its normal turned over when
     * {@code flip}: a sheet (a wing, an ear, the tail) lit from the side it shows outward whichever way round its
     * corners run, so the wing mirrored across the body is lit as the other is.
     */
    private static void quad(double cx, double cy, double cz, double s, int a, int b, int c, int d, float[] uv, boolean flip, Sink out) {
        int base = 8;
        for (int j = 0; j < 4; j++) {
            int k = j == 0 ? a : j == 1 ? b : j == 2 ? c : d;
            double[] q = P[k], w = P[base + j];
            w[0] = cx + s * (M[0] * q[0] + M[1] * q[1] + M[2] * q[2]);
            w[1] = cy + s * (M[3] * q[0] + M[4] * q[1] + M[5] * q[2]);
            w[2] = cz + s * (M[6] * q[0] + M[7] * q[1] + M[8] * q[2]);
        }
        double[] w0 = P[base], w1 = P[base + 1], w2 = P[base + 2], w3 = P[base + 3];
        // the normal: across the quad's two diagonals
        double ex = w2[0] - w0[0], ey = w2[1] - w0[1], ez = w2[2] - w0[2];
        double gx = w3[0] - w1[0], gy = w3[1] - w1[1], gz = w3[2] - w1[2];
        double nx = ey * gz - ez * gy, ny = ez * gx - ex * gz, nz = ex * gy - ey * gx;
        double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1.0E-12) { nx = 0.0; ny = 1.0; nz = 0.0; } else { nx /= l; ny /= l; nz /= l; }
        if (flip) { nx = -nx; ny = -ny; nz = -nz; }
        emit(out, w0, uv[0], uv[1], nx, ny, nz);
        emit(out, w1, uv[2], uv[1], nx, ny, nz);
        emit(out, w2, uv[2], uv[3], nx, ny, nz);
        emit(out, w3, uv[0], uv[3], nx, ny, nz);
    }

    private static void emit(Sink out, double[] w, float u, float v, double nx, double ny, double nz) {
        out.vertex((float) w[0], (float) w[1], (float) w[2], u, v, (float) nx, (float) ny, (float) nz);
    }

    /**
     * A box in the bat's frame from (x0, y0, z0) to (x1, y1, z1): its top (out of the back) cut from {@code top}, its
     * underside from {@code under}, its front from {@code front}, the rest from {@code top}.
     */
    private static void box(double cx, double cy, double cz, double s, double x0, double y0, double z0, double x1, double y1, double z1,
                            float[] top, float[] under, float[] front, Sink out) {
        // +y, -y
        set(0, x0, y1, z1); set(1, x1, y1, z1); set(2, x1, y1, z0); set(3, x0, y1, z0);
        quad(cx, cy, cz, s, 0, 1, 2, 3, top, out);
        set(0, x0, y0, z0); set(1, x1, y0, z0); set(2, x1, y0, z1); set(3, x0, y0, z1);
        quad(cx, cy, cz, s, 0, 1, 2, 3, under, out);
        // +z (its face or chest, top edge up), -z
        set(0, x1, y1, z1); set(1, x0, y1, z1); set(2, x0, y0, z1); set(3, x1, y0, z1);
        quad(cx, cy, cz, s, 0, 1, 2, 3, front, out);
        set(0, x0, y1, z0); set(1, x1, y1, z0); set(2, x1, y0, z0); set(3, x0, y0, z0);
        quad(cx, cy, cz, s, 0, 1, 2, 3, top, out);
        // +x, -x
        set(0, x1, y1, z0); set(1, x1, y1, z1); set(2, x1, y0, z1); set(3, x1, y0, z0);
        quad(cx, cy, cz, s, 0, 1, 2, 3, top, out);
        set(0, x0, y1, z1); set(1, x0, y1, z0); set(2, x0, y0, z0); set(3, x0, y0, z1);
        quad(cx, cy, cz, s, 0, 1, 2, 3, top, out);
    }

    // ------------------------------------------------------------------------------------------------ frames

    /**
     * The flying frame as a quaternion (w, x, y, z): its head along (hx, hy, hz) (never straight up or down, see
     * BatFlock's face), its back up as near as square to that allows, rolled {@code roll} radians to its right.
     */
    static void flyingFrame(double hx, double hy, double hz, double roll, double[] q) {
        double l = Math.sqrt(hx * hx + hy * hy + hz * hz);
        if (l < 1.0E-9) { hx = 1.0; hy = 0.0; hz = 0.0; l = 1.0; }
        double fx = hx / l, fy = hy / l, fz = hz / l;
        // up, square to the heading
        double ux = -fy * fx, uy = 1.0 - fy * fy, uz = -fy * fz;
        double ul = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (ul < 1.0E-6) { ux = 1.0; uy = 0.0; uz = 0.0; ul = 1.0; }
        ux /= ul; uy /= ul; uz /= ul;
        // right = forward x up
        double rx = fy * uz - fz * uy, ry = fz * ux - fx * uz, rz = fx * uy - fy * ux;
        // the bank: up tips towards the right, the right wing goes down
        double c = Math.cos(roll), sn = Math.sin(roll);
        double ux2 = ux * c + rx * sn, uy2 = uy * c + ry * sn, uz2 = uz * c + rz * sn;
        double rx2 = rx * c - ux * sn, ry2 = ry * c - uy * sn, rz2 = rz * c - uz * sn;
        // the bat's own x runs to its left
        fromAxes(-rx2, -ry2, -rz2, ux2, uy2, uz2, fx, fy, fz, q);
    }

    /** The hanging frame: head straight down, its back towards {@code yaw} (radians about the vertical). */
    static void hangingFrame(double yaw, double[] q) {
        double ux = Math.cos(yaw), uz = Math.sin(yaw);
        double fx = 0.0, fy = -1.0, fz = 0.0;
        double rx = fy * uz, ry = fz * ux - fx * uz, rz = -fy * ux;   // its right: forward x up, with up flat
        fromAxes(-rx, -ry, -rz, ux, 0.0, uz, fx, fy, fz, q);
    }

    /**
     * The quaternion (w, x, y, z) of the rotation taking the bat's x, y, z to l, u, f: three square unit axes with l
     * equal to u x f (a turn, not a mirror; its left, as its own x runs).
     */
    static void fromAxes(double rx, double ry, double rz, double ux, double uy, double uz, double fx, double fy, double fz, double[] q) {
        // the matrix's columns are l, u, f
        double m00 = rx, m01 = ux, m02 = fx, m10 = ry, m11 = uy, m12 = fy, m20 = rz, m21 = uz, m22 = fz;
        double trace = m00 + m11 + m22;
        double w, x, y, z;
        if (trace > 0.0) {
            double s = 0.5 / Math.sqrt(trace + 1.0);
            w = 0.25 / s; x = (m21 - m12) * s; y = (m02 - m20) * s; z = (m10 - m01) * s;
        } else if (m00 > m11 && m00 > m22) {
            double s = 2.0 * Math.sqrt(1.0 + m00 - m11 - m22);
            w = (m21 - m12) / s; x = 0.25 * s; y = (m01 + m10) / s; z = (m02 + m20) / s;
        } else if (m11 > m22) {
            double s = 2.0 * Math.sqrt(1.0 + m11 - m00 - m22);
            w = (m02 - m20) / s; x = (m01 + m10) / s; y = 0.25 * s; z = (m12 + m21) / s;
        } else {
            double s = 2.0 * Math.sqrt(1.0 + m22 - m00 - m11);
            w = (m10 - m01) / s; x = (m02 + m20) / s; y = (m12 + m21) / s; z = 0.25 * s;
        }
        double l = Math.sqrt(w * w + x * x + y * y + z * z);
        q[0] = w / l; q[1] = x / l; q[2] = y / l; q[3] = z / l;
    }

    /** The rotation matrix (row by row) of the quaternion (w, x, y, z). */
    static void matrix(double[] q, double[] m) {
        double w = q[0], x = q[1], y = q[2], z = q[3];
        m[0] = 1 - 2 * (y * y + z * z); m[1] = 2 * (x * y - z * w);     m[2] = 2 * (x * z + y * w);
        m[3] = 2 * (x * y + z * w);     m[4] = 1 - 2 * (x * x + z * z); m[5] = 2 * (y * z - x * w);
        m[6] = 2 * (x * z - y * w);     m[7] = 2 * (y * z + x * w);     m[8] = 1 - 2 * (x * x + y * y);
    }

    /** The turn from a to b, {@code t} of the way (the shortest way round). */
    static void slerp(double[] a, double[] b, double t, double[] out) {
        double bw = b[0], bx = b[1], by = b[2], bz = b[3];
        double dot = a[0] * bw + a[1] * bx + a[2] * by + a[3] * bz;
        if (dot < 0.0) { dot = -dot; bw = -bw; bx = -bx; by = -by; bz = -bz; }
        double k0, k1;
        if (dot > 0.9995) { k0 = 1.0 - t; k1 = t; }
        else {
            double th = Math.acos(dot), sn = Math.sin(th);
            k0 = Math.sin((1.0 - t) * th) / sn;
            k1 = Math.sin(t * th) / sn;
        }
        double w = a[0] * k0 + bw * k1, x = a[1] * k0 + bx * k1, y = a[2] * k0 + by * k1, z = a[3] * k0 + bz * k1;
        double l = Math.sqrt(w * w + x * x + y * y + z * z);
        out[0] = w / l; out[1] = x / l; out[2] = y / l; out[3] = z / l;
    }

    static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    static double smooth(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * (3.0 - 2.0 * t);
    }
}
