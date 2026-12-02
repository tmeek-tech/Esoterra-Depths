package com.explorationremix.creature;

/**
 * The Skein's front off its rock (0.33.8, Taran's cards: "rear into an S, jaws wide, half a second", "the head snaps out
 * of the S, the body lunges after", "lifts its head within about ten blocks and watches you"). Its front, from its head
 * back {@link #NECK} blocks along its body (the anchor), comes up off the rock and lies along a smooth curve to its
 * head: coiled into an S over its body, the head drawn up and back and its jaws on what it strikes at; snapped out at
 * that (the body lunging on after it, the anchor going along with the body); drawn back down onto the rock. Watching,
 * only its first {@link #WATCH_NECK} blocks lift, a little, its head turned to what it watches.
 *
 * <p>The strike goes where its aim was as its head snapped out, not where its prey went after: a player who steps
 * aside as it rears is missed.
 *
 * <p>The curve is a cubic leaving the anchor the way the body runs and coming into the head the way the head points,
 * and the plates and the hit boxes along the front lie along it evenly by length, each turned with the curve
 * ({@link Curve}). Positions are in blocks and vectors three doubles. Plain numbers, so that the server (for the bite
 * and the hit boxes) and the client (for the drawing) work it out alike, and the tests on their own.
 */
public final class SkeinStrike {
    private SkeinStrike() {}

    /**
     * What its front is doing: lying on the rock, coiling, striking out, drawing back after a strike, watching, and
     * letting a coil back down that was cut short (its rear stopped, or what it reared at gone).
     */
    public static final int NONE = 0, COIL = 1, OUT = 2, BACK = 3, WATCH = 4, UNCOIL = 5;
    /** How far back along its body its front leaves the rock (blocks): its head and the first eight plates. */
    public static final double NECK = 2.4;
    /** Watching, only this much of it lifts: its head and the first three plates. */
    public static final double WATCH_NECK = 1.05;
    /** Coiled: its head this far off its rock at most, over a point this share of the neck out from the anchor towards the aim. */
    public static final double COIL_RISE = 1.0, COIL_OUT = 0.3;
    /** The least it coils (under a low roof), and the room it leaves over its head. */
    public static final double COIL_LOW = 0.3, HEAD_ROOM = 0.45;
    /** The furthest its head goes from the anchor (blocks): its neck stretched to about one and a quarter times its length. */
    public static final double REACH = 3.0;
    /** Its mandibles' tips are this far ahead of its head's place (blocks). */
    public static final double JAWS = 0.95;
    /** Of the strike out, the share it takes its head to get there (it holds there the rest). */
    public static final double SNAP = 0.4;
    /** Watching: its head lifted this far, and turned no further than this from the way its body runs (radians) nor up or down. */
    public static final double WATCH_RISE = 0.3, WATCH_TURN = Math.toRadians(75), WATCH_TILT = Math.toRadians(50);
    /** How many pieces the curve is measured in. */
    static final int PIECES = 20;
    /** The curve's arms are at least this share of its front's length (see {@link Curve#set}). */
    static final double ARMS = 1.1;

    /** How far back along its body its front leaves the rock in {@code phase}. */
    public static double neck(int phase) {
        return phase == WATCH ? WATCH_NECK : NECK;
    }

    /**
     * How much of its front lies along the curve rather than on the rock at {@code k} (0 to 1) through {@code phase},
     * {@code from} how far it had got when the phase before was cut short (see {@link #head}): coiled within the first
     * half of its rear and held so; all of it striking out; sinking back as it draws back or uncoils.
     */
    public static double weight(int phase, double k, double from) {
        return switch (phase) {
            case COIL -> coiled(k, from);
            case OUT -> 1.0;
            case BACK -> 1.0 - GiantStrike.ease(k);
            case UNCOIL -> from * (1.0 - GiantStrike.ease(k));
            case WATCH -> GiantStrike.ease(k);
            default -> 0.0;
        };
    }

    /** How far coiled it is at {@code k} through its rear, having started from {@code from} (0 lying on the rock). */
    static double coiled(double k, double from) {
        return from + (1.0 - from) * GiantStrike.ease(k * 2.0);
    }

    /** How far out its head has snapped at {@code k} through the strike (0 coiled, 1 at the end of its reach). */
    public static double snapped(double k) {
        return GiantStrike.snap(k / SNAP);
    }

    /**
     * Where its head is and the way it points at {@code k} (0 to 1) through {@code phase}: the anchor {@code a} on its
     * rock facing {@code n}, the body running from it towards the head along {@code d} (unit), the head lying at
     * {@code h0} (pointing along {@code d}), the aim at {@code t}, coiling no more than {@code rise} off its rock.
     * {@code from} is how far the phase before had got when it was cut short: for a coil, how far coiled it was then
     * (0 for one from the rock); drawing back, how far out its head had snapped ({@link #snapped}); uncoiling, how far
     * coiled it was. Writes the head's place to out[0..2] and the way it points (unit) to out[3..5]. Not for WATCH (see
     * {@link #watch}).
     */
    public static void head(double[] a, double[] n, double[] d, double[] h0, double[] t, int phase, double k, double from,
                            double rise, double[] out) {
        double[] c = coil(a, n, d, t, rise);
        double[] toT = GiantStrike.unit(GiantStrike.sub(t, c), d);
        switch (phase) {
            case COIL -> lay(h0, d, c, toT, coiled(k, from), out);
            case UNCOIL -> lay(h0, d, c, toT, from * (1.0 - GiantStrike.ease(k)), out);
            case OUT -> {
                set(out, 0, GiantStrike.lerp(c, struck(a, c, t), snapped(k)));
                set(out, 3, toT);
            }
            case BACK -> {
                double e = GiantStrike.ease(k);
                double[] at = GiantStrike.lerp(c, struck(a, c, t), from);
                set(out, 0, GiantStrike.lerp(at, h0, e));
                set(out, 3, GiantStrike.unit(GiantStrike.lerp(toT, d, e), d));
            }
            default -> {
                set(out, 0, h0);
                set(out, 3, d);
            }
        }
    }

    /** Its head {@code q} of the way from lying at {@code h0} (along {@code d}) to coiled at {@code c} (along {@code toT}). */
    private static void lay(double[] h0, double[] d, double[] c, double[] toT, double q, double[] out) {
        set(out, 0, GiantStrike.lerp(h0, c, q));
        set(out, 3, GiantStrike.unit(GiantStrike.lerp(d, toT, q), d));
    }

    /** Coiled: {@code rise} off its rock over the anchor, a little way out from it towards the aim along the rock. */
    static double[] coil(double[] a, double[] n, double[] d, double[] t, double rise) {
        double[] to = GiantStrike.sub(t, a);
        double along = GiantStrike.dot(to, n);
        double[] flat = GiantStrike.unit(new double[]{to[0] - n[0] * along, to[1] - n[1] * along, to[2] - n[2] * along}, d);
        // never further round from the way its body runs than a right angle: it coils over its body, not behind it
        double fd = GiantStrike.dot(flat, d);
        if (fd < 0.0) {
            double[] side = GiantStrike.unit(new double[]{flat[0] - d[0] * fd, flat[1] - d[1] * fd, flat[2] - d[2] * fd}, d);
            flat = GiantStrike.unit(new double[]{side[0] + d[0] * 0.15, side[1] + d[1] * 0.15, side[2] + d[2] * 0.15}, d);
        }
        double out = NECK * COIL_OUT;
        return new double[]{a[0] + n[0] * rise + flat[0] * out, a[1] + n[1] * rise + flat[1] * out, a[2] + n[2] * rise + flat[2] * out};
    }

    /**
     * Struck out: its head where its jaws (pointing from the coil {@code c} at the aim) close on the aim, or as near
     * there as its reach from the anchor lets it go.
     */
    static double[] struck(double[] a, double[] c, double[] t) {
        double[] f = GiantStrike.unit(GiantStrike.sub(t, c), new double[]{0, 0, 0});
        double[] s = {t[0] - f[0] * JAWS, t[1] - f[1] * JAWS, t[2] - f[2] * JAWS};
        double[] to = GiantStrike.sub(s, a);
        double l = GiantStrike.len(to);
        if (l <= REACH) return s;
        return new double[]{a[0] + to[0] / l * REACH, a[1] + to[1] / l * REACH, a[2] + to[2] / l * REACH};
    }

    /**
     * Watching: its head (lying at {@code h0} on rock facing {@code n}, its body running into it along {@code d}) lifted
     * {@link #WATCH_RISE} off the rock, turned to {@code t} as far as its neck lets it ({@link #WATCH_TURN} either way
     * along the rock, {@link #WATCH_TILT} up or down from it), {@code k} of the way (0 to 1). Writes as {@link #head}.
     */
    public static void watch(double[] n, double[] d, double[] h0, double[] t, double k, double[] out) {
        double e = GiantStrike.ease(k);
        double[] h = {h0[0] + n[0] * WATCH_RISE * e, h0[1] + n[1] * WATCH_RISE * e, h0[2] + n[2] * WATCH_RISE * e};
        double[] to = GiantStrike.sub(t, h);
        double up = GiantStrike.dot(to, n);
        double[] flat = {to[0] - n[0] * up, to[1] - n[1] * up, to[2] - n[2] * up};
        double fl = GiantStrike.len(flat);
        double[] dir;
        if (fl < 1.0E-6) dir = d;
        else {
            // along the rock: no further round from its body's way than its neck turns
            double[] side = {n[1] * d[2] - n[2] * d[1], n[2] * d[0] - n[0] * d[2], n[0] * d[1] - n[1] * d[0]};
            double yaw = Math.atan2(GiantStrike.dot(flat, side) / fl, GiantStrike.dot(flat, d) / fl);
            yaw = Math.max(-WATCH_TURN, Math.min(WATCH_TURN, yaw));
            double tilt = Math.max(-WATCH_TILT, Math.min(WATCH_TILT, Math.atan2(up, fl)));
            double cy = Math.cos(yaw), sy = Math.sin(yaw), ct = Math.cos(tilt), st = Math.sin(tilt);
            dir = new double[]{(d[0] * cy + side[0] * sy) * ct + n[0] * st, (d[1] * cy + side[1] * sy) * ct + n[1] * st,
                    (d[2] * cy + side[2] * sy) * ct + n[2] * st};
        }
        set(out, 0, h);
        set(out, 3, GiantStrike.unit(GiantStrike.lerp(d, dir, e), d));
    }

    /** Its jaws: ahead of its head's place (from {@link #head}'s out) along the way it points. */
    public static void jaws(double[] head, double[] out) {
        out[0] = head[0] + head[3] * JAWS;
        out[1] = head[1] + head[4] * JAWS;
        out[2] = head[2] + head[5] * JAWS;
    }

    /**
     * How far its head may coil off its rock with {@code room} blocks of open air straight out from the anchor (as a
     * clip finds it): {@link #COIL_RISE} at most, {@link #COIL_LOW} at least.
     */
    public static double rise(double room) {
        return Math.max(COIL_LOW, Math.min(COIL_RISE, room - HEAD_ROOM));
    }

    /**
     * The curve its front lies along, from the anchor to its head, measured once and read at any share of the way
     * along it: the point, the way it runs, and the way its back faces there (carried along from the rock's at the
     * anchor, turning only as the curve turns, so the plates of an S face back and up the way a rearing snake's do).
     * Not for more than one thread.
     */
    public static final class Curve {
        private final double[] p0 = new double[3], p1 = new double[3], p2 = new double[3], p3 = new double[3];
        private final double[] acc = new double[PIECES + 1];
        /** The way its back faces at each piece's end, from the head (0) to the anchor (PIECES). */
        private final double[] backs = new double[3 * (PIECES + 1)];
        private final double[] u = new double[3], v = new double[3], tw = new double[3], tw2 = new double[3];
        private double length;

        /**
         * Measures the curve from the anchor {@code a} (on its rock facing {@code n}, the body running on along {@code d}
         * towards the head) to the head (from {@link #head}'s out), for a front {@code neck} blocks long.
         */
        public Curve set(double[] a, double[] n, double[] d, double[] head, double neck) {
            double hx = head[0], hy = head[1], hz = head[2];
            double span = Math.sqrt((hx - a[0]) * (hx - a[0]) + (hy - a[1]) * (hy - a[1]) + (hz - a[2]) * (hz - a[2]));
            // out of the anchor along the body, bowed up off the rock; into the head the way it points. Coiled, its
            // head drawn back near the anchor, the arms stay long: the curve swings forward, up and back into the head
            // (an S near as long as its front), never a short hook with the plates bunched on it
            double out = Math.max(span, neck * ARMS);
            p0[0] = a[0]; p0[1] = a[1]; p0[2] = a[2];
            p1[0] = a[0] + d[0] * out * 0.55 + n[0] * out * 0.2;
            p1[1] = a[1] + d[1] * out * 0.55 + n[1] * out * 0.2;
            p1[2] = a[2] + d[2] * out * 0.55 + n[2] * out * 0.2;
            p2[0] = hx - head[3] * out * 0.6;
            p2[1] = hy - head[4] * out * 0.6;
            p2[2] = hz - head[5] * out * 0.6;
            p3[0] = hx; p3[1] = hy; p3[2] = hz;
            // its length along PIECES chords, from the head back
            acc[0] = 0.0;
            at(1.0, u);
            for (int i = 1; i <= PIECES; i++) {
                at(1.0 - (double) i / PIECES, v);
                acc[i] = acc[i - 1] + Math.sqrt((v[0] - u[0]) * (v[0] - u[0]) + (v[1] - u[1]) * (v[1] - u[1]) + (v[2] - u[2]) * (v[2] - u[2]));
                u[0] = v[0]; u[1] = v[1]; u[2] = v[2];
            }
            length = acc[PIECES];
            carry(n);
            return this;
        }

        /** Its length (blocks). */
        public double length() {
            return length;
        }

        /**
         * The way its back faces along it: the rock's way out {@code n} at the anchor, carried piece by piece to the
         * head, each time turned only as much as the way the curve runs turns (a rotation-minimising frame).
         */
        private void carry(double[] n) {
            tangent(0.0, tw);
            double d = n[0] * tw[0] + n[1] * tw[1] + n[2] * tw[2];
            double bx = n[0] - tw[0] * d, by = n[1] - tw[1] * d, bz = n[2] - tw[2] * d;
            double bl = Math.sqrt(bx * bx + by * by + bz * bz);
            if (bl < 1.0E-6) { bx = n[0]; by = n[1]; bz = n[2]; bl = 1.0; }
            int o = 3 * PIECES;
            backs[o] = bx / bl; backs[o + 1] = by / bl; backs[o + 2] = bz / bl;
            for (int i = PIECES - 1; i >= 0; i--) {
                // from the piece end nearer the anchor (its way along the curve in tw) to this one (tw2)
                tangent(1.0 - (double) i / PIECES, tw2);
                int from = 3 * (i + 1), to = 3 * i;
                double x = backs[from], y = backs[from + 1], z = backs[from + 2];
                // turned about the axis square to both ways (Rodrigues), by the angle between them
                double kx = tw[1] * tw2[2] - tw[2] * tw2[1], ky = tw[2] * tw2[0] - tw[0] * tw2[2], kz = tw[0] * tw2[1] - tw[1] * tw2[0];
                double s = Math.sqrt(kx * kx + ky * ky + kz * kz), c = tw[0] * tw2[0] + tw[1] * tw2[1] + tw[2] * tw2[2];
                if (s > 1.0E-9) {
                    kx /= s; ky /= s; kz /= s;
                    double ang = Math.atan2(s, c), cs = Math.cos(ang), sn = Math.sin(ang);
                    double kd = kx * x + ky * y + kz * z;
                    double cx = ky * z - kz * y, cy = kz * x - kx * z, cz = kx * y - ky * x;
                    double nx = x * cs + cx * sn + kx * kd * (1 - cs), ny = y * cs + cy * sn + ky * kd * (1 - cs), nz = z * cs + cz * sn + kz * kd * (1 - cs);
                    x = nx; y = ny; z = nz;
                }
                // kept square to the way it runs here
                double dd = x * tw2[0] + y * tw2[1] + z * tw2[2];
                x -= tw2[0] * dd; y -= tw2[1] * dd; z -= tw2[2] * dd;
                double l = Math.sqrt(x * x + y * y + z * z);
                if (l < 1.0E-9) { x = backs[from]; y = backs[from + 1]; z = backs[from + 2]; l = 1.0; }
                backs[to] = x / l; backs[to + 1] = y / l; backs[to + 2] = z / l;
                tw[0] = tw2[0]; tw[1] = tw2[1]; tw[2] = tw2[2];
            }
        }

        /**
         * The point {@code fraction} of the way from the head (0) to the anchor (1) along it, by length, to
         * o[off..off+2], and to o[off+3..off+5] the way the curve runs there towards the head (unit).
         */
        public void sample(double fraction, double[] o, int off) {
            double w = param(fraction);
            at(w, u);
            o[off] = u[0]; o[off + 1] = u[1]; o[off + 2] = u[2];
            tangent(w, v);
            o[off + 3] = v[0]; o[off + 4] = v[1]; o[off + 5] = v[2];
        }

        /**
         * As {@link #sample}, and to o[off+6..off+8] the way its back faces there (unit, square to the way it runs).
         */
        public void sampleBack(double fraction, double[] o, int off) {
            double want = GiantStrike.clamp01(fraction) * length;
            int i = 1;
            while (i < PIECES && acc[i] < want) i++;
            double seg = acc[i] - acc[i - 1];
            double f = seg < 1.0E-9 ? 0.0 : (want - acc[i - 1]) / seg;
            sample(fraction, o, off);
            int a = 3 * (i - 1), b = 3 * i;
            double x = backs[a] + (backs[b] - backs[a]) * f, y = backs[a + 1] + (backs[b + 1] - backs[a + 1]) * f,
                    z = backs[a + 2] + (backs[b + 2] - backs[a + 2]) * f;
            double tx = o[off + 3], ty = o[off + 4], tz = o[off + 5];
            double d = x * tx + y * ty + z * tz;
            x -= tx * d; y -= ty * d; z -= tz * d;
            double l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1.0E-9) { x = backs[a]; y = backs[a + 1]; z = backs[a + 2]; l = 1.0; }
            o[off + 6] = x / l; o[off + 7] = y / l; o[off + 8] = z / l;
        }

        /** The cubic's parameter (0 at the anchor, 1 at the head) {@code fraction} of its length back from the head. */
        private double param(double fraction) {
            double want = GiantStrike.clamp01(fraction) * length;
            int i = 1;
            while (i < PIECES && acc[i] < want) i++;
            double seg = acc[i] - acc[i - 1];
            return 1.0 - ((i - 1) + (seg < 1.0E-9 ? 0.0 : (want - acc[i - 1]) / seg)) / PIECES;
        }

        /** The way the curve runs at parameter {@code w}, towards the head (unit), into {@code out}. */
        private void tangent(double w, double[] out) {
            double m = 1 - w;
            double tx = 3 * m * m * (p1[0] - p0[0]) + 6 * m * w * (p2[0] - p1[0]) + 3 * w * w * (p3[0] - p2[0]);
            double ty = 3 * m * m * (p1[1] - p0[1]) + 6 * m * w * (p2[1] - p1[1]) + 3 * w * w * (p3[1] - p2[1]);
            double tz = 3 * m * m * (p1[2] - p0[2]) + 6 * m * w * (p2[2] - p1[2]) + 3 * w * w * (p3[2] - p2[2]);
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1.0E-9) { tx = p3[0] - p0[0]; ty = p3[1] - p0[1]; tz = p3[2] - p0[2]; tl = Math.max(1.0E-9, Math.sqrt(tx * tx + ty * ty + tz * tz)); }
            out[0] = tx / tl; out[1] = ty / tl; out[2] = tz / tl;
        }

        private void at(double w, double[] out) {
            double m = 1 - w, b0 = m * m * m, b1 = 3 * m * m * w, b2 = 3 * m * w * w, b3 = w * w * w;
            out[0] = b0 * p0[0] + b1 * p1[0] + b2 * p2[0] + b3 * p3[0];
            out[1] = b0 * p0[1] + b1 * p1[1] + b2 * p2[1] + b3 * p3[1];
            out[2] = b0 * p0[2] + b1 * p1[2] + b2 * p2[2] + b3 * p3[2];
        }
    }

    private static void set(double[] out, int off, double[] v) {
        out[off] = v[0];
        out[off + 1] = v[1];
        out[off + 2] = v[2];
    }
}
