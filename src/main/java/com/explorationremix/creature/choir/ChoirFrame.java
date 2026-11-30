package com.explorationremix.creature.choir;

import org.joml.Vector3d;

/**
 * Where the Hollow Choir's body lies at a moment (the remake, 0.26.3): the line of its spine through hips, belly and
 * chest, its neck and head, its jaw and its tail, worked out the same way on both sides from where it stands, which way
 * it faces and how its act has it stand ({@link ChoirActs.Pose}). The server places the boxes a sword strikes from
 * this, and the player's game draws the body on it ({@link ChoirPose}), so a box is always where its part is drawn.
 *
 * <p>The spine bends at the waist: rearing lifts the belly half as far as the chest, and tips the hips the other way,
 * so its hind and middle legs stay planted under it while the front comes up. Every segment has its own frame, in the
 * shape's own sense: x to the Choir's left, y down, z back.
 */
public final class ChoirFrame {
    /** One segment: where its joint is, and its own three axes in the world (unit, x cross y is z). */
    public static final class Segment {
        public final Vector3d o = new Vector3d(), x = new Vector3d(), y = new Vector3d(), z = new Vector3d();

        /** A point of the segment given in its own pixels, in the world. */
        public Vector3d point(double px, double py, double pz, Vector3d out) {
            double k = 1 / 16.0;
            return out.set(o).fma(px * k, x).fma(py * k, y).fma(pz * k, z);
        }

        public Vector3d point(double[] p, Vector3d out) { return point(p[0], p[1], p[2], out); }

        void set(Vector3d origin, Vector3d left, Vector3d down, Vector3d back) {
            o.set(origin);
            x.set(left);
            y.set(down);
            z.set(back);
        }
    }

    public final ChoirSpec spec;
    /** The body's own forward, left and up (rolled, not pitched). */
    public final Vector3d f = new Vector3d(), l = new Vector3d(), u = new Vector3d();
    /** The spine's joints, back to front: the root of the tail, the waist, the shoulders, the root of the neck. */
    public final Vector3d j0 = new Vector3d(), j1 = new Vector3d(), j2 = new Vector3d(), j3 = new Vector3d();
    public final Segment hips = new Segment(), belly = new Segment(), chest = new Segment();
    public final Segment neck1 = new Segment(), neck2 = new Segment(), head = new Segment(), jaw = new Segment();
    public final Segment[] tail = {new Segment(), new Segment(), new Segment()};
    /** The tail's end, and the heart's middle. */
    public final Vector3d tailEnd = new Vector3d(), heart = new Vector3d();
    /** The pitch of the chest and the belly over level as laid out this time (radians). */
    public double chestPitch, bellyPitch, hipsPitch;

    // scratch
    private final Vector3d a = new Vector3d(), b = new Vector3d(), c = new Vector3d(), d = new Vector3d();

    public ChoirFrame(ChoirSpec spec) { this.spec = spec; }

    /**
     * Lays the body out. (x, y, z) is where it stands (its feet's floor), {@code yaw} which way it faces (degrees, as
     * the game turns an entity: 0 faces south), {@code aim} how far its head is turned off that (radians, toward its
     * left), {@code sway} a slow wander for its tail (ticks of its life; 0 on the server).
     */
    public ChoirFrame lay(double x, double y, double z, double yaw, double aim, ChoirActs.Pose p, double sway) {
        double yr = Math.toRadians(yaw);
        f.set(-Math.sin(yr), 0, Math.cos(yr));
        l.set(Math.cos(yr), 0, Math.sin(yr));
        u.set(0, 1, 0);
        double collapse = clamp01(p.collapse), stand = 1 - collapse;
        // rolled about its length: its left side up for a positive roll
        double r = p.roll, cr = Math.cos(r), sr = Math.sin(r);
        a.set(l).mul(cr).fma(sr, u);
        b.set(u).mul(cr).fma(-sr, l);
        l.set(a);
        u.set(b);

        double back = (ChoirSpec.BACK - p.crouch) * stand + ChoirSpec.BACK_DOWN * collapse;
        double rear = p.rear * stand;
        hipsPitch = 0.12 * rear;
        bellyPitch = 0.5 * rear;
        chestPitch = rear;
        // the waist stays where it is as the front rears: the hind and middle legs hold it up
        j1.set(x, y, z).fma(ChoirSpec.SHOULDER - spec.belly, f).fma(back, u);
        fwd(bellyPitch, a);
        j2.set(j1).fma(spec.belly, a);
        fwd(chestPitch, a);
        j3.set(j2).fma(spec.chest, a);
        fwd(hipsPitch, a);
        j0.set(j1).fma(-spec.hips, a);

        frame(hips, j1, hipsPitch);
        frame(belly, j1, bellyPitch);
        frame(chest, j2, chestPitch);
        chest.point(ChoirSpec.HEART, heart);

        // ---- the neck and head: the neck turns a share of the aim, the head the rest of it
        double look = aim + p.look;
        double np = Math.max(NECK_LOW, chestPitch + ChoirSpec.NECK_RISE + p.neck - 0.35 * collapse);
        turned(np, look * 0.35, a);
        segment(neck1, j3, a);
        b.set(j3).fma(spec.neck[0], a);
        double np2 = Math.max(NECK_LOW - 0.25, np + 0.5 * p.neck - 0.2 * collapse);
        double hp = Math.max(HEAD_LOW, np2 - ChoirSpec.HEAD_TIP + p.head);
        double ja = Math.max(0, p.jaw) * 0.7;
        // laid, then lifted off the floor if it would go into it: a head brought low rests its chin on the stone
        for (int k = 0; k < 4; k++) {
            head(b, np2, hp, look, ja);
            double low = Math.min(Math.min(head.point(0, 6.5, -26, d).y, jaw.point(0, 4, -19, d).y), head.point(0, 5, -12, d).y);
            double short_ = y + CHIN - low;
            if (short_ <= 0) break;
            double lift = Math.asin(Math.min(1, short_ / 1.4)) + 0.03;
            hp += lift;
            if (neck2.o.y - y < 1.0 || k > 1) np2 += 0.5 * lift;
        }

        // ---- the tail: each piece droops a little more than the last, and the swing is shared out along it
        fwd(hipsPitch, a);
        d.set(a).negate();                    // straight back along the hips
        c.set(j0);
        double wander = sway == 0 ? 0 : 0.18 * Math.sin(sway * 0.045) + 0.07 * Math.sin(sway * 0.13 + 1.3);
        double yawSum = 0, droop = 0;
        for (int k = 0; k < 3; k++) {
            yawSum += (p.tail + wander * stand) * (k == 0 ? 0.35 : k == 1 ? 0.35 : 0.30);
            droop += ChoirSpec.TAIL_DROOP[k] * (1 - 0.6 * collapse) - p.tailLift * (k == 0 ? 0.6 : 0.25);
            tailDir(d, yawSum, droop, a);
            Segment s = tail[k];
            s.o.set(c);
            s.z.set(a);
            // its down: the world's down made square to its length
            s.y.set(u).negate();
            s.y.fma(-s.y.dot(a), a);
            if (s.y.lengthSquared() < 1.0E-8) s.y.set(f);
            s.y.normalize();
            s.y.cross(s.z, s.x);
            s.x.normalize();
            c.fma(spec.tail[k], a);
        }
        tailEnd.set(c);
        return this;
    }

    // ---- the boxes a blow strikes it by (HollowChoirEntity's parts), placed on the frame so each is where its part is drawn
    public static final int BOX_HEAD = 0, BOX_CHEST = 1, BOX_BELLY = 2, BOX_HIPS = 3, BOX_TAIL = 4, BOX_CREST = 5, BOXES = 6;
    /** Each box's width and height (blocks). */
    public static final float[][] BOX_SIZE = {{1.5F, 1.4F}, {2.8F, 2.4F}, {2.3F, 2.0F}, {2.3F, 2.0F}, {1.3F, 1.2F}, {2.6F, 2.8F}};

    /** The middle of a box as the body lies now. */
    public Vector3d boxCentre(int box, Vector3d out) {
        return switch (box) {
            case BOX_HEAD -> head.point(0, 1, -13, out);
            case BOX_CHEST -> chest.point(0, 8, -18, out);
            case BOX_BELLY -> belly.point(0, 7, -11, out);
            case BOX_HIPS -> hips.point(0, 7.5, 12, out);
            case BOX_TAIL -> tail[1].point(0, 0, spec.tail[1] * 8, out);
            default -> chest.point(0, -21, -8, out);
        };
    }

    /** The neck and head never pitch further down than this (radians): a head bowed to the floor, not into it. */
    static final double NECK_LOW = -0.8, HEAD_LOW = -1.4;
    /** The lowest of its mask and jaw stays this high over the floor (blocks). */
    static final double CHIN = 0.12;

    /** Lays the second piece of neck from {@code from} at {@code np2}, the head on it at {@code hp}, and the jaw open {@code ja}. */
    private void head(Vector3d from, double np2, double hp, double look, double ja) {
        turned(np2, look * 0.7, a);
        segment(neck2, from, a);
        c.set(from).fma(spec.neck[1], a);
        turned(hp, look, a);
        segment(head, c, a);
        // the jaw hangs from its hinge under the mask, swung down by its opening
        head.point(ChoirSpec.JAW, d);
        jaw.o.set(d);
        jaw.x.set(head.x);
        double cj = Math.cos(ja), sj = Math.sin(ja);
        // turned about its own x: its forward (-z) tips toward down (+y)
        jaw.z.set(head.z).mul(cj).fma(-sj, head.y);
        jaw.y.set(head.y).mul(cj).fma(sj, head.z);
    }

    /** The body's forward pitched up by {@code pitch}. */
    private Vector3d fwd(double pitch, Vector3d out) {
        return out.set(f).mul(Math.cos(pitch)).fma(Math.sin(pitch), u);
    }

    /** A body segment's frame: its joint, pitched up by {@code pitch} (its x the body's left, its z backward). */
    private void frame(Segment s, Vector3d origin, double pitch) {
        double cp = Math.cos(pitch), sp = Math.sin(pitch);
        s.o.set(origin);
        s.x.set(l);
        // down: minus the pitched up; back: minus the pitched forward
        s.y.set(u).mul(-cp).fma(sp, f);
        s.z.set(f).mul(-cp).fma(-sp, u);
    }

    /** Forward pitched up by {@code pitch} and turned toward the left by {@code yaw}. */
    private Vector3d turned(double pitch, double yaw, Vector3d out) {
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        out.set(f).mul(cy).fma(sy, l).mul(Math.cos(pitch)).fma(Math.sin(pitch), u);
        return out.normalize();
    }

    /** A segment running forward along {@code along} from {@code origin}: its x left, its y down, both square to it. */
    private void segment(Segment s, Vector3d origin, Vector3d along) {
        s.o.set(origin);
        s.z.set(along).negate();
        s.y.set(u).negate();
        s.y.fma(-s.y.dot(along), along);
        if (s.y.lengthSquared() < 1.0E-8) s.y.set(f);
        s.y.normalize();
        // left = down x back (so that left x down = back)
        s.y.cross(s.z, s.x);
        s.x.normalize();
    }

    /** Straight back turned by {@code yaw} toward the Choir's left about its up, and tipped down by {@code droop}. */
    private Vector3d tailDir(Vector3d back, double yaw, double droop, Vector3d out) {
        double cy = Math.cos(yaw), sy = Math.sin(yaw);
        // a positive swing carries the tail's end toward the Choir's left (+l)
        out.set(back).mul(cy).fma(sy, l);
        out.normalize();
        return out.mul(Math.cos(droop)).fma(-Math.sin(droop), u).normalize();
    }

    private static double clamp01(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
}
