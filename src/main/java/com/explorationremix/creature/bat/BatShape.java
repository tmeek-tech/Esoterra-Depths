package com.explorationremix.creature.bat;

/**
 * How one bat of a {@link BatFlock} is drawn: as vanilla's own bat, its boxes cut from its own texture (0.25.6, Taran:
 * "more like cute vanilla bats, especially their face"), moved by the flock's flight. A body box with the feet under
 * it; a head as wide as the body with the two big ears on top and vanilla's face, its two pale eyes at the face's
 * edges; and on each side two flat panels of wing cut from vanilla's, the arm's and the hand's, so a beat bends at the
 * wrist: the arm leads and the hand follows a little after, and on the upstroke the wing draws in a little. Flying, the
 * bat's head leads the way it flies, banked into its turns, its face forward and its ears up; hanging, it hangs head
 * down from its point under the ceiling, its feet at the point and its wings wrapped round it as vanilla's are, its
 * head turned to look out (upside down, as vanilla's does), now and then stretching a wing out; between the two it
 * turns over by the shortest way round, as one swinging up onto the rock.
 *
 * <p>At {@link #SIZE} a bat is vanilla's size, {@link #SPAN} across the wings (a little under a block), each its own
 * size about that ({@link #scale}). Plain numbers and no game classes, so the game's renderer and the offline test
 * pictures draw the very same bat: corners come out through a {@link Sink}, four to a quad, with the texture's
 * coordinates (0 to 1 across vanilla's 64 by 64 bat texture) and a normal.
 */
public final class BatShape {
    private BatShape() {}

    /** Takes the drawn bat's corners, four to a quad, round it in order. */
    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz);
    }

    /**
     * Every bat is drawn this much bigger than the frame's numbers below: vanilla's size (its model's pixels drawn at
     * 0.35 of a sixteenth of a block), so a colony hanging on a far ceiling reads as the bats players know.
     */
    public static final double SIZE = 1.75;

    // ------------------------------------------------------------------------------------------------ sizes
    // In the bat's own frame: x to its left, y out of its back, z out of its head (so the frame turns into the world's
    // without a mirror: x is y across z); blocks, before its own scale, counted in vanilla's model pixels (PX). It is
    // the same either side, so a wing "side 1" is its left and "side -1" its right.
    /** One of vanilla's model pixels, in the frame's blocks: at {@link #SIZE}, vanilla's 0.35 of a sixteenth of a block. */
    static final double PX = 0.35 / 16.0 / SIZE;
    /**
     * Vanilla's bat model in its own space (pixels; x to the bat's left, y down from its head to its feet, z out of its
     * back): the head a 6 cube about (0, 0, 0), the body 6 by 12 by 6 under it from y 4, the feet a plate under that,
     * the ears on top of the head. The frame's middle is the body's, vanilla's y {@link #BODY_MID}; the head sits a
     * pixel nearer the body than vanilla's model has it ({@link #HEAD_Z}, closing the gap a level body would show from
     * the side), and the wings a pixel back with it, so hanging, the eyes still just clear the wrapped wings.
     */
    static final double BODY_MID = 10.0, HEAD_Z = 9.0;
    /** The wings' root, along the body near its back (pixels from its middle), and the arm and the hand, out from it. */
    static final double WING_X = 2.0, WING_Y = 2.0, ARM = 10.0, HAND = 8.0;
    /** Each panel's leading and trailing edge along the body (pixels, z): vanilla's wing, a pixel back. */
    static final double ARM_LEAD = 8.0, ARM_TRAIL = -8.0, HAND_LEAD = 7.0, HAND_TRAIL = -5.0;
    /** Across the wings, tip to tip, at its own size 1. */
    public static final double SPAN = 2.0 * (WING_X + ARM + HAND) * PX;
    /**
     * No corner of a bat lies further than this from its body's middle ({@link #centre}), at its own size 1: a wing's tip
     * at full reach is at most 21 pixels out from its root's corner and 8 along the body (22.3 in all), the ears' tips
     * under 17 (BatShapeTest flies, turns and hangs a flock to check). The game culls each bat by a box this far round
     * it, times its size (0.38.1).
     */
    public static final double REACH = 24.0 * PX;
    /** Hanging, its body's middle is this far under the point its feet grip (its feet at the point). */
    static final double HANG_DROP = 12.0 * PX;
    /** Hanging, the tips of its ears (the lowest of it) are this far under its body's middle. */
    static final double HANG_EARS = (HEAD_Z + 6.0) * PX;

    // ------------------------------------------------------------------------------------------------ the wingbeat
    /** The arm's angle above level at the middle of its beat, how far it beats either way, and the hand's (degrees). */
    static final double BIAS = 10.0, BEAT_ARM = 52.0, BEAT_HAND = 32.0;
    /** How far behind the arm the hand beats (radians of the beat). */
    static final double HAND_LAG = 0.85;
    /** On the upstroke the wing draws in: the arm to this share of its reach, the hand to this. */
    static final double UP_ARM = 0.92, UP_HAND = 0.78;
    /**
     * Folded, as vanilla's resting bat: the arm swung round past the body's side to in front of its belly, the hand on
     * round across the belly to the other side (degrees; the wings stay their full size, wrapped round it).
     */
    static final double FOLD_ARM = -72.0, FOLD_HAND = -99.0;
    /** A hanging bat's stretch: the wing half out, down and to the side, opened this far at most. */
    static final double STRETCH_ARM = -40.0, STRETCH_HAND = 18.0, STRETCH_OPEN = 0.7;
    /** The head's turn about its middle (radians): flying, a quarter turn up so its face looks ahead; hanging, none. */
    static final double HEAD_FLYING = -Math.PI / 2.0;

    // ------------------------------------------------------------------------------------------------ the texture
    // Vanilla's bat texture, 64 by 64 pixels: the boxes are cut from it as vanilla's model cuts them (cube), the wing
    // panels from the front faces of vanilla's wing boxes, each with its root at the leading edge's start.
    /** The arm's panel (root at the leading edge first, then the wrist) and the hand's (the wrist, then the tip). */
    static final float[] WING_ARM = tx(53, 1, 43, 17), WING_HAND = tx(33, 17, 25, 29);

    private static float[] tx(int u0, int v0, int u1, int v1) {
        return new float[]{u0 / 64.0F, v0 / 64.0F, u1 / 64.0F, v1 / 64.0F};
    }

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
    public static void draw(BatFlock f, int i, double t, double scale, long seed, double ox, double oy, double oz, Sink out) {
        draw(f, i, t, scale, seed, ox, oy, oz, false, out);
    }

    /**
     * As {@link #draw(BatFlock, int, double, double, long, double, double, double, Sink)}; {@code simple} (0.38.2, the
     * lightest creature detail, for a bat far off) leaves out its feet and draws its ears flat, their front and back
     * only: nine of its twenty-nine faces fewer.
     */
    public static synchronized void draw(BatFlock f, int i, double t, double scale, long seed, double ox, double oy, double oz,
                                         boolean simple, Sink out) {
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

        // the body and the feet under it, as vanilla's model has them
        part(0.0, BODY_MID);
        cube(cx, cy, cz, s, -3, 4, -3, 6, 12, 6, 0, 16, false, ALL, out);
        if (!simple) cube(cx, cy, cz, s, -5, 16, 0, 10, 6, 1, 0, 34, false, NORTH, out);
        // the head and its ears: flying, turned a quarter up so its face looks ahead and its ears stand up; hanging, as
        // vanilla's hangs, its face looking out from its belly's side, upside down, its ears down
        part(HEAD_FLYING * (1.0 - h), HEAD_Z);
        cube(cx, cy, cz, s, -3, -3, -3, 6, 6, 6, 0, 0, false, ALL, out);
        int ears = simple ? NORTH | SOUTH : ALL;
        cube(cx, cy, cz, s, -4, -6, -2, 3, 4, 1, 24, 0, false, ears, out);
        cube(cx, cy, cz, s, 1, -6, -2, 3, 4, 1, 24, 0, true, ears, out);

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
    }

    /**
     * One bat on its own, not of a flock (0.25.7: the catch a Mossback carries home in its jaws): its frame turned by
     * {@code r} (row by row; its columns are where the bat's left, its back and its head point), its body's middle at
     * (cx, cy, cz), {@code scale} times its size, its head up as in flight so its face looks along its head's way, and
     * its wings out at the shoulder {@code arm} degrees above level (below it when negative: a limp bat's droop) and
     * at the wrist {@code hand} degrees further round, both at their full reach.
     */
    public static synchronized void drawHeld(double[] r, double cx, double cy, double cz, double scale, double arm, double hand, Sink out) {
        System.arraycopy(r, 0, M, 0, 9);
        double s = scale;
        part(0.0, BODY_MID);
        cube(cx, cy, cz, s, -3, 4, -3, 6, 12, 6, 0, 16, false, ALL, out);
        cube(cx, cy, cz, s, -5, 16, 0, 10, 6, 1, 0, 34, false, NORTH, out);
        part(HEAD_FLYING, HEAD_Z);
        cube(cx, cy, cz, s, -3, -3, -3, 6, 6, 6, 0, 0, false, ALL, out);
        cube(cx, cy, cz, s, -4, -6, -2, 3, 4, 1, 24, 0, false, ALL, out);
        cube(cx, cy, cz, s, 1, -6, -2, 3, 4, 1, 24, 0, true, ALL, out);
        double a = Math.toRadians(arm), h = a + Math.toRadians(hand);
        for (int side = -1; side <= 1; side += 2) panels(cx, cy, cz, s, side, a, h, ARM, HAND, out);
    }

    /**
     * One wing ({@code side} 1 its left, -1 its right), as vanilla's two flat panels: the arm's from its root along the
     * body out to the wrist, the hand's from the wrist out to the tip, each as long along the body as vanilla's (the
     * texture's cut-out gives the wing its shape). How far up each is comes from the beat, blended to the folded pose as
     * the wing closes ({@code open} 0) and, hanging ({@code hang}), to the stretched pose rather than the beat.
     */
    private static void wing(double cx, double cy, double cz, double s, int side, double beat, double open, double hang, Sink out) {
        double sin = Math.sin(beat), up = Math.max(0.0, Math.cos(beat));
        // spread: the beat in flight, the stretch hanging
        double armSpread = lerp(BIAS + BEAT_ARM * sin, STRETCH_ARM, hang);
        double handSpread = lerp(BEAT_HAND * Math.sin(beat - HAND_LAG), STRETCH_HAND, hang);
        double armReach = lerp(1.0 - (1.0 - UP_ARM) * up, 1.0, hang), handReach = lerp(1.0 - (1.0 - UP_HAND) * up, 1.0, hang);
        double arm = Math.toRadians(lerp(FOLD_ARM, armSpread, open));
        double hand = arm + Math.toRadians(lerp(FOLD_HAND, handSpread, open));
        double ar = ARM * lerp(1.0, armReach, open), hr = HAND * lerp(1.0, handReach, open);
        panels(cx, cy, cz, s, side, arm, hand, ar, hr, out);
    }

    /**
     * A wing's two panels, the arm {@code arm} radians above level across the body (its reach {@code ar} pixels) and
     * the hand {@code hand} radians (its reach {@code hr}).
     */
    private static void panels(double cx, double cy, double cz, double s, int side, double arm, double hand, double ar, double hr, Sink out) {
        // the root, the wrist and the tip, across the body
        double rx = WING_X, ry = WING_Y;
        double wx = rx + Math.cos(arm) * ar, wy = ry + Math.sin(arm) * ar;
        double tx = wx + Math.cos(hand) * hr, ty = wy + Math.sin(hand) * hr;
        set(0, side * rx * PX, ry * PX, ARM_LEAD * PX);
        set(1, side * wx * PX, wy * PX, ARM_LEAD * PX);
        set(2, side * wx * PX, wy * PX, ARM_TRAIL * PX);
        set(3, side * rx * PX, ry * PX, ARM_TRAIL * PX);
        quad(cx, cy, cz, s, 0, 1, 2, 3, WING_ARM, side < 0, out);
        set(4, side * wx * PX, wy * PX, HAND_LEAD * PX);
        set(5, side * tx * PX, ty * PX, HAND_LEAD * PX);
        set(6, side * tx * PX, ty * PX, HAND_TRAIL * PX);
        set(7, side * wx * PX, wy * PX, HAND_TRAIL * PX);
        quad(cx, cy, cz, s, 4, 5, 6, 7, WING_HAND, side < 0, out);
    }

    // ------------------------------------------------------------------------------------------------ corners

    private static void set(int k, double x, double y, double z) {
        P[k][0] = x; P[k][1] = y; P[k][2] = z;
    }

    // the part being drawn: vanilla's model space (pixels) into the bat's frame (blocks), row by row (x, y, z, 1)
    private static final double[] T = new double[12];

    /**
     * Sets the part being drawn: vanilla's model space into the bat's frame (its x the frame's, its z out of the back the
     * frame's y, its y down from the head the frame's -z), turned {@code turn} radians about x round vanilla's (0, 0, 0),
     * which then lies {@code z} pixels along the frame's z.
     */
    private static void part(double turn, double z) {
        double c = Math.cos(turn), sn = Math.sin(turn);
        T[0] = PX; T[1] = 0.0; T[2] = 0.0; T[3] = 0.0;
        T[4] = 0.0; T[5] = sn * PX; T[6] = c * PX; T[7] = 0.0;
        T[8] = 0.0; T[9] = -c * PX; T[10] = sn * PX; T[11] = z * PX;
    }

    /** Corner k at (x, y, z) in vanilla's model space, into the bat's frame by the part being drawn. */
    private static void corner(int k, double x, double y, double z) {
        set(k, T[0] * x + T[1] * y + T[2] * z + T[3], T[4] * x + T[5] * y + T[6] * z + T[7], T[8] * x + T[9] * y + T[10] * z + T[11]);
    }

    /** A box's faces, as vanilla names them (its y runs down, its north is the front). */
    static final int DOWN = 1, UP = 2, WEST = 4, NORTH = 8, EAST = 16, SOUTH = 32, ALL = 63;

    /**
     * One of vanilla's boxes, laid out and cut from its texture as vanilla's model does it: from (x0, y0, z0) in its
     * model space, w by h by d pixels, its texture's corner at (u, v), mirrored as vanilla's left ear is; only the faces
     * in {@code faces}.
     */
    private static void cube(double cx, double cy, double cz, double s, double x0, double y0, double z0, double w, double h, double d,
                             int u, int v, boolean mirror, int faces, Sink out) {
        double xa = mirror ? x0 + w : x0, xb = mirror ? x0 : x0 + w, y1 = y0 + h, z1 = z0 + d;
        corner(0, xa, y0, z0);
        corner(1, xb, y0, z0);
        corner(2, xb, y1, z0);
        corner(3, xa, y1, z0);
        corner(4, xa, y0, z1);
        corner(5, xb, y0, z1);
        corner(6, xb, y1, z1);
        corner(7, xa, y1, z1);
        if ((faces & DOWN) != 0) quad(cx, cy, cz, s, 5, 4, 0, 1, u + d + w, v, u + d, v + d, mirror, out);
        if ((faces & UP) != 0) quad(cx, cy, cz, s, 2, 3, 7, 6, u + d + w + w, v + d, u + d + w, v, mirror, out);
        if ((faces & WEST) != 0) quad(cx, cy, cz, s, 0, 4, 7, 3, u + d, v + d, u, v + d + h, mirror, out);
        if ((faces & NORTH) != 0) quad(cx, cy, cz, s, 1, 0, 3, 2, u + d + w, v + d, u + d, v + d + h, mirror, out);
        if ((faces & EAST) != 0) quad(cx, cy, cz, s, 5, 1, 2, 6, u + d + d + w, v + d, u + d + w, v + d + h, mirror, out);
        if ((faces & SOUTH) != 0) quad(cx, cy, cz, s, 4, 5, 6, 7, u + d + d + w + w, v + d, u + d + d + w, v + d + h, mirror, out);
    }

    /** As {@link #quad(double, double, double, double, int, int, int, int, float[], boolean, Sink)}, cut from texture pixels. */
    private static void quad(double cx, double cy, double cz, double s, int a, int b, int c, int d,
                             double u0, double v0, double u1, double v1, boolean flip, Sink out) {
        UV[0] = (float) (u0 / 64.0); UV[1] = (float) (v0 / 64.0); UV[2] = (float) (u1 / 64.0); UV[3] = (float) (v1 / 64.0);
        quad(cx, cy, cz, s, a, b, c, d, UV, flip, out);
    }

    private static final float[] UV = new float[4];

    /**
     * The quad on the frame points a, b, c, d (in the bat's frame, {@code s} times its size, about its body's middle
     * at (cx, cy, cz)), cut from the texture's {@code uv} (u0, v0, u1, v1) with a at (u0, v0), b at (u1, v0), c at
     * (u1, v1), d at (u0, v1); its normal from its corners, turned over when {@code flip}: a sheet (a wing) lit from the
     * side it shows outward whichever way round its corners run, so the wing mirrored across the body is lit as the
     * other is, and a mirrored box's faces outward as the other's are.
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
