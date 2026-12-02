package com.explorationremix.creature;

/**
 * The Skein's front off its rock (0.34.1, Taran's cards: "rear into an S, jaws wide, half a second", "the head snaps out
 * of the S, the body lunges after", "lifts its head within about ten blocks and watches you"). Its front, from its head
 * back {@link #NECK} blocks along its body (the anchor), comes up off the rock and lies along a smooth curve to its
 * head: rearing, its head comes up first and then back, its neck drawn into an S over its body, its jaws on what it
 * strikes at; snapped out at that (the body lunging on after it, the anchor going along with the body); drawn on out
 * and back down onto the rock. Watching, only its first {@link #WATCH_NECK} blocks lift, a little, its head turned to
 * what it watches.
 *
 * <p>The strike goes where its aim was as its head snapped out, not where its prey went after: a player who steps
 * aside as it rears is missed.
 *
 * <p>The curve ({@link Curve}) leaves the anchor the way the body runs and comes into the head; with more neck than
 * the way from the anchor to its head takes, the slack goes into an S (round bends, never a kink), as far as the height
 * its head is at lets an S stand. The plates and the hit boxes along the front lie along it evenly by length, each
 * turned with the curve. Positions are in blocks and vectors three doubles. Plain numbers, so that the server (for the
 * bite and the hit boxes) and the client (for the drawing) work it out alike, and the tests on their own.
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
    /**
     * Coiled: its head this far off its rock at most (riding over the floor, about level with a player's eyes; any lower
     * and its plates bunch up in the S's bends), over a point this share of the neck out from the anchor towards the aim.
     */
    public static final double COIL_RISE = 1.45, COIL_OUT = 0.3;
    /** The least it coils (under a low roof), and the room it leaves over its head. */
    public static final double COIL_LOW = 0.3, HEAD_ROOM = 0.45;
    /** Under the lowest roof its head stays this share of its neck out from the anchor (too low for an S to take the slack). */
    public static final double COIL_FAR = 0.8;
    /** The furthest its head goes from the anchor (blocks): its neck stretched to about one and a quarter times its length. */
    public static final double REACH = 3.0;
    /** Its mandibles' tips are this far ahead of its head's place (blocks). */
    public static final double JAWS = 0.95;
    /** Of the strike out, the share it takes its head to get there (it holds there the rest). */
    public static final double SNAP = 0.4;
    /** Watching: its head lifted this far, and turned no further than this from the way its body runs (radians) nor up or down. */
    public static final double WATCH_RISE = 0.3, WATCH_TURN = Math.toRadians(75), WATCH_TILT = Math.toRadians(50);
    /** How many pieces the curve is measured in (even: half along each of its two bends). */
    static final int PIECES = 32;
    /** Slack, the curve is drawn out to at least this share of its front's length (the plates a little closer than lying). */
    static final double TAKE_UP = 0.88;
    /** An S stands from its head this high off its rock (blocks), all of one from this high. */
    static final double S_LOW = 0.35, S_FULL = 0.75;
    /** The S's middle: this share of the way out to its head (and no less than the least, blocks). */
    static final double MIDDLE = 0.55, MIDDLE_LEAST = 0.15;
    /** How deep the S's bends swing past their ends, against a round bend's (1); and the longest arm, against its chord. */
    static final double BEND = 1.15, ARM_MOST = 1.5;
    /** In an S, the curve comes into its head no steeper up nor down than these (radians); the head tilts on from there. */
    static final double ENTER_UP = 0.2, ENTER_DOWN = 0.45;
    /** With its head off to one side, the S stands turned this far back towards the way its body runs (0 none, 1 half way). */
    static final double S_TURN = 0.5;
    /**
     * How far aside a Skein's S leans at its middle, as a share of its head's height: seen from in front (where what it
     * strikes at is) its neck bows out to one side, a coiled spring, rather than standing as a post.
     */
    public static final double LEAN = 0.4;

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
            case COIL -> lay(h0, n, d, c, toT, coiled(k, from), out);
            case UNCOIL -> lay(h0, n, d, c, toT, from * (1.0 - GiantStrike.ease(k)), out);
            case OUT -> {
                set(out, 0, GiantStrike.lerp(c, struck(a, c, t), snapped(k)));
                set(out, 3, toT);
            }
            case BACK -> {
                // on out first, then down: its neck never left bunched low
                double e = GiantStrike.ease(k);
                double[] at = GiantStrike.lerp(c, struck(a, c, t), from);
                move(at, h0, n, e * (2.0 - e), e * e, out);
                set(out, 3, GiantStrike.unit(GiantStrike.lerp(toT, d, e), d));
            }
            default -> {
                set(out, 0, h0);
                set(out, 3, d);
            }
        }
    }

    /**
     * Its head {@code q} of the way from lying at {@code h0} (along {@code d}) to coiled at {@code c} (along
     * {@code toT}): up first, then back, so that there is height for its S by the time its neck is drawn back into one.
     */
    private static void lay(double[] h0, double[] n, double[] d, double[] c, double[] toT, double q, double[] out) {
        move(h0, c, n, q * q, q * (2.0 - q), out);
        set(out, 3, GiantStrike.unit(GiantStrike.lerp(d, toT, q), d));
    }

    /** From {@code p} towards {@code q}: {@code along} of the way along the rock (facing {@code n}) and {@code up} of the way off it. */
    private static void move(double[] p, double[] q, double[] n, double along, double up, double[] out) {
        double[] dl = GiantStrike.sub(q, p);
        double h = GiantStrike.dot(dl, n);
        for (int i = 0; i < 3; i++) out[i] = p[i] + (dl[i] - n[i] * h) * along + n[i] * h * up;
    }

    /**
     * Coiled: {@code rise} off its rock over the anchor, a little way out from it towards the aim along the rock (further
     * out under a low roof, where its neck can't stand in an S).
     */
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
        double low = 1.0 - GiantStrike.clamp01((rise - COIL_LOW) / (COIL_RISE - COIL_LOW));
        double out = NECK * (COIL_OUT + (COIL_FAR - COIL_OUT) * low);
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
     *
     * <p>Two cubics joined at its middle. Taut, they are one bow (out of the anchor along the body, into the head the way
     * it points). With slack, the middle swings round to face back over its body and each half bends right round it: an
     * S, its bends kept round (each cubic's arms set as for a round bend, as deep as the bend swings past its ends), only
     * as far round as takes up the slack ({@link #TAKE_UP}) and its head's height lets an S stand, its middle leaning
     * aside if asked ({@link #LEAN}). Not for more than one thread.
     */
    public static final class Curve {
        /** Control points, xyz: the anchor to the middle (0..3), the middle to the head (4..7). */
        private final double[] cp = new double[24];
        private final double[] acc = new double[PIECES + 1];
        /** The way its back faces at each piece's end, from the head (0) to the anchor (PIECES). */
        private final double[] backs = new double[3 * (PIECES + 1)];
        private final double[] u = new double[3], v = new double[3], tw = new double[3], tw2 = new double[3];
        // set's working values: the anchor, the rock's way out, the body's way, the head and its way; the S's ways
        private final double[] an = new double[3], nn = new double[3], dd = new double[3], hh = new double[3], hd = new double[3];
        private final double[] fw = new double[3], fs = new double[3], mid0 = new double[3], m0 = new double[3], side0 = new double[3];
        private final double[] mid = new double[3], mw = new double[3], into = new double[3], arms = new double[2], aside = new double[3];
        private double hy, hz, th0, plane, floor, bowEnd, bowMid, bend, lean;
        private double length;

        /**
         * Measures the curve from the anchor {@code a} (on its rock facing {@code n}, the body running on along {@code d}
         * towards the head) to the head (from {@link #head}'s out), for a front {@code neck} blocks long.
         */
        public Curve set(double[] a, double[] n, double[] d, double[] head, double neck) {
            return set(a, n, d, head, neck, 0.0);
        }

        /**
         * As {@link #set(double[], double[], double[], double[], double)}, an S's middle leaning {@code lean} of its
         * head's height aside (to its left looking along the S for more than 0, its right for less).
         */
        public Curve set(double[] a, double[] n, double[] d, double[] head, double neck, double lean) {
            this.lean = lean;
            set3(an, a);
            set3(nn, n);
            unitInto(dd, d[0], d[1], d[2], 0.0, 0.0, 1.0);
            hh[0] = head[0]; hh[1] = head[1]; hh[2] = head[2];
            unitInto(hd, head[3], head[4], head[5], dd[0], dd[1], dd[2]);
            double cx = hh[0] - an[0], cy = hh[1] - an[1], cz = hh[2] - an[2];
            double span = Math.sqrt(cx * cx + cy * cy + cz * cz);
            hy = cx * nn[0] + cy * nn[1] + cz * nn[2];
            unitInto(fw, cx - nn[0] * hy, cy - nn[1] * hy, cz - nn[2] * hy, dd[0], dd[1], dd[2]);
            hz = cx * fw[0] + cy * fw[1] + cz * fw[2];
            // never below its rock, unless reaching down for what is below it
            floor = Math.min(0.0, hy);
            // the bow: a cubic with arms a third of the way along, split at its middle
            double al = span / 3.0;
            double b1x = an[0] + dd[0] * al, b1y = an[1] + dd[1] * al, b1z = an[2] + dd[2] * al;
            double b2x = hh[0] - hd[0] * al, b2y = hh[1] - hd[1] * al, b2z = hh[2] - hd[2] * al;
            double lift = floor - ((b2x - an[0]) * nn[0] + (b2y - an[1]) * nn[1] + (b2z - an[2]) * nn[2]);
            if (lift > 0.0) { b2x += nn[0] * lift; b2y += nn[1] * lift; b2z += nn[2] * lift; }
            mid0[0] = (an[0] + 3 * b1x + 3 * b2x + hh[0]) / 8;
            mid0[1] = (an[1] + 3 * b1y + 3 * b2y + hh[1]) / 8;
            mid0[2] = (an[2] + 3 * b1z + 3 * b2z + hh[2]) / 8;
            double qx = (hh[0] + b2x - b1x - an[0]) / 8, qy = (hh[1] + b2y - b1y - an[1]) / 8, qz = (hh[2] + b2z - b1z - an[2]) / 8;
            bowMid = Math.sqrt(qx * qx + qy * qy + qz * qz);
            bowEnd = al / 2.0;
            unitInto(m0, qx, qy, qz, dd[0], dd[1], dd[2]);
            double mf = dot3(m0, fw), mn = dot3(m0, nn);
            th0 = Math.atan2(mn, mf);
            plane = Math.sqrt(mf * mf + mn * mn);
            for (int i = 0; i < 3; i++) side0[i] = m0[i] - fw[i] * mf - nn[i] * mn;
            // the plane the S stands in: towards its head, turned back towards its body's way when its head is well aside
            double turn = Math.max(0.0, S_TURN - dot3(fw, dd));
            unitInto(fs, fw[0] + dd[0] * turn, fw[1] + dd[1] * turn, fw[2] + dd[2] * turn, fw[0], fw[1], fw[2]);
            unitInto(aside, nn[1] * fs[2] - nn[2] * fs[1], nn[2] * fs[0] - nn[0] * fs[2], nn[0] * fs[1] - nn[1] * fs[0], 1.0, 0.0, 0.0);
            // slack: into an S, as far round as takes it up and as its head stands high enough for
            double most = GiantStrike.clamp01((hy - S_LOW) / (S_FULL - S_LOW));
            double want = TAKE_UP * neck;
            bend = 0.0;
            shape();
            if (most > 0.0 && measure() < want) {
                bend = most;
                shape();
                if (measure() >= want) {
                    double lo = 0.0, hi = most;
                    for (int i = 0; i < 12; i++) {
                        bend = (lo + hi) * 0.5;
                        shape();
                        if (measure() < want) lo = bend;
                        else hi = bend;
                    }
                    bend = hi;
                    shape();
                }
            }
            length = measure();
            carry(nn);
            return this;
        }

        /** Its length (blocks). */
        public double length() {
            return length;
        }

        /** How far round into an S it is (0 a bow, 1 all the way). */
        public double bend() {
            return bend;
        }

        /** The two cubics for the S {@link #bend} of the way round from the bow. */
        private void shape() {
            double b = bend;
            // the middle: from the bow's, up to half its head's height and a little way out, facing back over its body
            double zm = Math.max(MIDDLE_LEAST, MIDDLE * hz), hm = hy * 0.5, sm = hy * lean;
            for (int i = 0; i < 3; i++) mid[i] = mid0[i] + (an[i] + fs[i] * zm + nn[i] * hm + aside[i] * sm - mid0[i]) * b;
            double th = th0 + (Math.PI - th0) * b, ct = Math.cos(th) * plane, st = Math.sin(th) * plane, keep = 1.0 - b;
            unitInto(mw, fw[0] * ct + nn[0] * st + side0[0] * keep, fw[1] * ct + nn[1] * st + side0[1] * keep,
                    fw[2] * ct + nn[2] * st + side0[2] * keep, dd[0], dd[1], dd[2]);
            if (b > 0.0) {
                // the S stands in its own plane
                double f = dot3(mw, fw);
                unitInto(mw, mw[0] + (fs[0] - fw[0]) * f, mw[1] + (fs[1] - fw[1]) * f, mw[2] + (fs[2] - fw[2]) * f, dd[0], dd[1], dd[2]);
            }
            // into its head: no steeper than ENTER_UP / ENTER_DOWN in an S, its head tilting on from there
            double hu = dot3(hd, nn);
            double fx = hd[0] - nn[0] * hu, fy = hd[1] - nn[1] * hu, fz = hd[2] - nn[2] * hu;
            double fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (fl > 1.0E-6) { fx /= fl; fy /= fl; fz /= fl; } else { fx = fw[0]; fy = fw[1]; fz = fw[2]; }
            fx += fw[0] * b; fy += fw[1] * b; fz += fw[2] * b;
            double gl = Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (gl > 1.0E-6) { fx /= gl; fy /= gl; fz /= gl; } else { fx = fw[0]; fy = fw[1]; fz = fw[2]; }
            double el = Math.atan2(hu, fl), lim = el + (Math.max(-ENTER_DOWN, Math.min(ENTER_UP, el)) - el) * b;
            double ce = Math.cos(lim), se = Math.sin(lim);
            unitInto(into, fx * ce + nn[0] * se, fy * ce + nn[1] * se, fz * ce + nn[2] * se, hd[0], hd[1], hd[2]);
            // arms: the bow's, turned towards round bends' as it bends
            bendArms(an, dd, mid, mw);
            double a1 = bowEnd + (arms[0] - bowEnd) * b, a2 = bowMid + (arms[1] - bowMid) * b;
            bendArms(mid, mw, hh, into);
            double b1 = bowMid + (arms[0] - bowMid) * b, b2 = bowEnd + (arms[1] - bowEnd) * b;
            for (int i = 0; i < 3; i++) {
                cp[i] = an[i];
                cp[3 + i] = an[i] + dd[i] * a1;
                cp[6 + i] = mid[i] - mw[i] * a2;
                cp[9 + i] = mid[i];
                cp[12 + i] = mid[i];
                cp[15 + i] = mid[i] + mw[i] * b1;
                cp[18 + i] = hh[i] - into[i] * b2;
                cp[21 + i] = hh[i];
            }
            // its control points never under the floor, so neither is the curve
            for (int o : new int[]{3, 6, 15, 18}) {
                double h = (cp[o] - an[0]) * nn[0] + (cp[o + 1] - an[1]) * nn[1] + (cp[o + 2] - an[2]) * nn[2];
                if (h < floor) for (int i = 0; i < 3; i++) cp[o + i] += nn[i] * (floor - h);
            }
        }

        /**
         * The arms (into {@link #arms}) for a cubic from {@code p} leaving along {@code t0} to {@code q} arriving along
         * {@code t1}, as for a round bend: both inner control points as deep past the deeper end as a circle through
         * the turn swings ({@link #BEND} of it), so a U-turn is a U and never a hook; a third of the chord for a turn
         * of nothing, turning smoothly from that over the first sixty degrees.
         */
        private void bendArms(double[] p, double[] t0, double[] q, double[] t1) {
            double cx = q[0] - p[0], cy = q[1] - p[1], cz = q[2] - p[2];
            double c = Math.sqrt(cx * cx + cy * cy + cz * cz), third = c / 3.0;
            double cs = Math.max(-1.0, Math.min(1.0, dot3(t0, t1))), phi = Math.acos(cs);
            arms[0] = third;
            arms[1] = third;
            if (c < 1.0E-9 || phi < 1.0E-3) return;
            double ex = t0[0] - t1[0], ey = t0[1] - t1[1], ez = t0[2] - t1[2], el = Math.sqrt(ex * ex + ey * ey + ez * ez);
            ex /= el; ey /= el; ez /= el;
            double s0 = Math.max(0.2, t0[0] * ex + t0[1] * ey + t0[2] * ez), s1 = Math.max(0.2, -(t1[0] * ex + t1[1] * ey + t1[2] * ez));
            double deep = cx * ex + cy * ey + cz * ez;
            double wx = cx - ex * deep, wy = cy - ey * deep, wz = cz - ez * deep, w = Math.sqrt(wx * wx + wy * wy + wz * wz);
            double k = BEND * (2.0 / 3.0) * Math.tan(phi / 4.0) * w;
            double r0 = deep >= 0.0 ? (deep + k) / s0 : k / s0, r1 = deep >= 0.0 ? k / s1 : (k - deep) / s1;
            r0 = Math.min(r0, ARM_MOST * c);
            r1 = Math.min(r1, ARM_MOST * c);
            double g = Math.min(1.0, phi / (Math.PI / 3.0));
            g = g * g * (3.0 - 2.0 * g);
            arms[0] = third + (r0 - third) * g;
            arms[1] = third + (r1 - third) * g;
        }

        /** Its length along PIECES chords, from the head back, into {@link #acc}. */
        private double measure() {
            acc[0] = 0.0;
            at(1.0, u);
            for (int i = 1; i <= PIECES; i++) {
                at(1.0 - (double) i / PIECES, v);
                acc[i] = acc[i - 1] + Math.sqrt((v[0] - u[0]) * (v[0] - u[0]) + (v[1] - u[1]) * (v[1] - u[1]) + (v[2] - u[2]) * (v[2] - u[2]));
                u[0] = v[0]; u[1] = v[1]; u[2] = v[2];
            }
            return acc[PIECES];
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

        /** The curve's parameter (0 at the anchor, 1 at the head) {@code fraction} of its length back from the head. */
        private double param(double fraction) {
            double want = GiantStrike.clamp01(fraction) * length;
            int i = 1;
            while (i < PIECES && acc[i] < want) i++;
            double seg = acc[i] - acc[i - 1];
            return 1.0 - ((i - 1) + (seg < 1.0E-9 ? 0.0 : (want - acc[i - 1]) / seg)) / PIECES;
        }

        /** The way the curve runs at parameter {@code w}, towards the head (unit), into {@code out}. */
        private void tangent(double w, double[] out) {
            int o = w <= 0.5 ? 0 : 12;
            double t = w <= 0.5 ? w * 2.0 : w * 2.0 - 1.0, m = 1 - t;
            double tx = 3 * m * m * (cp[o + 3] - cp[o]) + 6 * m * t * (cp[o + 6] - cp[o + 3]) + 3 * t * t * (cp[o + 9] - cp[o + 6]);
            double ty = 3 * m * m * (cp[o + 4] - cp[o + 1]) + 6 * m * t * (cp[o + 7] - cp[o + 4]) + 3 * t * t * (cp[o + 10] - cp[o + 7]);
            double tz = 3 * m * m * (cp[o + 5] - cp[o + 2]) + 6 * m * t * (cp[o + 8] - cp[o + 5]) + 3 * t * t * (cp[o + 11] - cp[o + 8]);
            double tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (tl < 1.0E-9) {
                tx = cp[o + 9] - cp[o]; ty = cp[o + 10] - cp[o + 1]; tz = cp[o + 11] - cp[o + 2];
                tl = Math.max(1.0E-9, Math.sqrt(tx * tx + ty * ty + tz * tz));
            }
            out[0] = tx / tl; out[1] = ty / tl; out[2] = tz / tl;
        }

        private void at(double w, double[] out) {
            int o = w <= 0.5 ? 0 : 12;
            double t = w <= 0.5 ? w * 2.0 : w * 2.0 - 1.0, m = 1 - t;
            double b0 = m * m * m, b1 = 3 * m * m * t, b2 = 3 * m * t * t, b3 = t * t * t;
            out[0] = b0 * cp[o] + b1 * cp[o + 3] + b2 * cp[o + 6] + b3 * cp[o + 9];
            out[1] = b0 * cp[o + 1] + b1 * cp[o + 4] + b2 * cp[o + 7] + b3 * cp[o + 10];
            out[2] = b0 * cp[o + 2] + b1 * cp[o + 5] + b2 * cp[o + 8] + b3 * cp[o + 11];
        }

        private static void set3(double[] out, double[] v) {
            out[0] = v[0]; out[1] = v[1]; out[2] = v[2];
        }

        private static double dot3(double[] a, double[] b) {
            return a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        }

        private static void unitInto(double[] out, double x, double y, double z, double fx, double fy, double fz) {
            double l = Math.sqrt(x * x + y * y + z * z);
            if (l < 1.0E-9) { x = fx; y = fy; z = fz; l = Math.max(1.0E-9, Math.sqrt(x * x + y * y + z * z)); }
            out[0] = x / l; out[1] = y / l; out[2] = z / l;
        }
    }

    private static void set(double[] out, int off, double[] v) {
        out[off] = v[0];
        out[off + 1] = v[1];
        out[off + 2] = v[2];
    }
}
