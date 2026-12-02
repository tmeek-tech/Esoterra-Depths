package com.explorationremix.client.ragdoll;

import com.explorationremix.creature.body.Limp;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * One of this mod's own creatures taken apart (client.ragdoll, 0.32.8): its pose's corners as they were the moment it
 * died ({@link Limp}), gathered into the pieces its pose plans, and each corner's place on its piece (or on the two it
 * lies between, for skin over a joint), so that every frame the pose can be put back together wherever the pieces have
 * fallen and drawn as ever.
 * <p>
 * Coordinates are blocks from where the creature was drawn when it died (its origin), with the world's axes, as
 * {@link RagRig}'s are.
 */
final class LimpRig {
    /** Per corner: the piece it rides (-1: its pose places it), the piece it leans towards (-1 none) and how far. */
    private final int[] ca, cb;
    private final float[] ct;
    /** Per corner: its place on its piece and on the other (three each, in the piece's own frame). */
    private final float[] la, lb;
    /** Per group: the same, for its light. */
    private final int[] ga, gb;
    private final float[] gt;
    private final int corners;
    /** What the pose kept of the moment it died. */
    @Nullable private final Object kept;
    /** Each piece's middle as it died, and its turn then undone. */
    private final Vector3d[] from;
    private final Matrix3d[] undo;

    // each frame (the render thread only)
    private final Limp.Moved[] moved;
    private final Matrix3d[] rot;
    private final Vector3d[] at;
    private final int[] pieceLight, light;
    private final Quaterniond q = new Quaterniond();
    /** The body being placed, and the origin of the frame drawn less its own: for {@link #rock}. */
    @Nullable private RagSim placing;
    private double pdx, pdy, pdz;
    private final Vector3d pressed = new Vector3d();
    /** The rock round its middle piece, for the parts its pose places itself. */
    private final Limp.Rock rock = this::press;

    private LimpRig(Planner p, RagRig rig, @Nullable Object kept) {
        this.kept = kept;
        int np = rig.bodies.size();
        from = new Vector3d[np];
        undo = new Matrix3d[np];
        moved = new Limp.Moved[np];
        rot = new Matrix3d[np];
        at = new Vector3d[np];
        pieceLight = new int[np];
        for (int i = 0; i < np; i++) {
            RagSim.Body b = rig.bodies.get(i);
            from[i] = new Vector3d(b.x);
            undo[i] = new Matrix3d().set(b.q).transpose();
            moved[i] = new Limp.Moved();
            rot[i] = new Matrix3d();
            at[i] = new Vector3d();
        }
        int groups = p.groups;
        light = new int[groups];
        ga = new int[groups];
        gb = new int[groups];
        gt = new float[groups];
        for (int g = 0; g < groups; g++) {
            if (p.blendB[g] >= 0 && !p.owned[g]) {
                ga[g] = p.blendA[g];
                gb[g] = p.blendB[g];
                gt[g] = (float) p.blendT[g];
            } else {
                ga[g] = p.rideOf[g] >= 0 ? p.rideOf[g] : p.root;
                gb[g] = -1;
            }
        }
        corners = p.corners;
        ca = new int[corners];
        cb = new int[corners];
        ct = new float[corners];
        la = new float[corners * 3];
        lb = new float[corners * 3];
        Vector3d l = new Vector3d();
        for (int c = 0; c < corners; c++) {
            int g = p.groupOf[c];
            if (p.owned[g]) {
                ca[c] = -1;
                cb[c] = -1;
                continue;
            }
            ca[c] = ga[g];
            cb[c] = gb[g];
            ct[c] = gt[g];
            local(rig.bodies.get(ca[c]), p.xs[c], p.ys[c], p.zs[c], l);
            la[c * 3] = (float) l.x;
            la[c * 3 + 1] = (float) l.y;
            la[c * 3 + 2] = (float) l.z;
            if (cb[c] >= 0) {
                local(rig.bodies.get(cb[c]), p.xs[c], p.ys[c], p.zs[c], l);
                lb[c * 3] = (float) l.x;
                lb[c * 3 + 1] = (float) l.y;
                lb[c * 3 + 2] = (float) l.z;
            }
        }
        // how far round each piece the rock is gathered: as far as anything it carries reaches (the parts its pose
        // places itself round its middle piece, a quarter as far again: a spine laid down reaches further than it stood)
        double[] reach = new double[np];
        Vector3d d = new Vector3d();
        for (int c = 0; c < corners; c++) {
            int g = p.groupOf[c];
            int piece = p.owned[g] ? p.root : ca[c];
            if (piece < 0 || piece >= np) continue;
            double r = d.set(p.xs[c], p.ys[c], p.zs[c]).distance(rig.bodies.get(piece).x) * (p.owned[g] ? 1.25 : 1.0);
            reach[piece] = Math.max(reach[piece], r);
            if (cb[c] >= 0) reach[cb[c]] = Math.max(reach[cb[c]], d.distance(rig.bodies.get(cb[c]).x));
        }
        for (int i = 0; i < np; i++) {
            RagSim.Body b = rig.bodies.get(i);
            b.reach = Math.max(b.radius, reach[i] + 0.05);
        }
    }

    /** A point of a part its pose places itself (from the origin of the frame drawn) pressed out of the rock round its middle. */
    private boolean press(Vector3d p) {
        RagSim sim = placing;
        if (sim == null || sim.root == null) return false;
        pressed.set(p).sub(pdx, pdy, pdz);
        if (!sim.outOfRock(sim.root, pressed)) return false;
        p.set(pressed).add(pdx, pdy, pdz);
        return true;
    }

    private static void local(RagSim.Body b, double x, double y, double z, Vector3d out) {
        b.q.transformInverse(out.set(x, y, z).sub(b.x));
    }

    /** A creature's body made from its pose as posed now (its corners from its origin), or null if its pose plans none. */
    @Nullable
    static RagRig build(RagSpec spec, Limp limp) {
        Planner p = new Planner(limp);
        Object kept = limp.plan(p);
        return p.make(spec, kept);
    }

    /**
     * Puts the pose's corners where the pieces lie ({@code pt} of the way through this tick), from the origin of the
     * frame drawn: the body's origin less it is ({@code dx dy dz}); {@code ox oy oz} is the body's origin in the world,
     * for the light. Then the pose places the rest and is ready to draw.
     */
    void place(Limp limp, RagRig rig, float pt, double dx, double dy, double dz, double ox, double oy, double oz, Limp.Light lights, double age) {
        int np = rig.bodies.size();
        for (int i = 0; i < np; i++) {
            RagSim.Body b = rig.bodies.get(i);
            b.q0.nlerp(b.q1, pt, q);
            rot[i].set(q);
            Vector3d p = at[i].set(b.x0).lerp(b.x1, pt);
            pieceLight[i] = lights.at(p.x + ox, p.y + oy, p.z + oz);
            p.add(dx, dy, dz);
            Limp.Moved m = moved[i];
            m.from.set(from[i]);
            m.at.set(p);
            m.turn.set(rot[i]).mul(undo[i]);
        }
        float[] xs = limp.xs(), ys = limp.ys(), zs = limp.zs();
        for (int c = 0; c < corners; c++) {
            int a = ca[c];
            if (a < 0) continue;
            Matrix3d r = rot[a];
            Vector3d t = at[a];
            double lx = la[c * 3], ly = la[c * 3 + 1], lz = la[c * 3 + 2];
            double x = t.x + r.m00 * lx + r.m10 * ly + r.m20 * lz;
            double y = t.y + r.m01 * lx + r.m11 * ly + r.m21 * lz;
            double z = t.z + r.m02 * lx + r.m12 * ly + r.m22 * lz;
            int b = cb[c];
            if (b >= 0) {
                Matrix3d s = rot[b];
                Vector3d u = at[b];
                double mx = lb[c * 3], my = lb[c * 3 + 1], mz = lb[c * 3 + 2];
                double w = ct[c];
                x += (u.x + s.m00 * mx + s.m10 * my + s.m20 * mz - x) * w;
                y += (u.y + s.m01 * mx + s.m11 * my + s.m21 * mz - y) * w;
                z += (u.z + s.m02 * mx + s.m12 * my + s.m22 * mz - z) * w;
            }
            // nothing drawn in the rock: a part that has no say in how its piece lies (a fern, a feeler) pressed onto it
            RagSim.Body on = rig.bodies.get(b >= 0 && ct[c] > 0.5F ? b : a);
            if (y - dy < on.nearTop) {
                pressed.set(x - dx, y - dy, z - dz);
                if (rig.sim.outOfRock(on, pressed)) {
                    x = pressed.x + dx;
                    y = pressed.y + dy;
                    z = pressed.z + dz;
                }
            }
            xs[c] = (float) x;
            ys[c] = (float) y;
            zs[c] = (float) z;
        }
        for (int g = 0; g < light.length; g++) light[g] = gb[g] >= 0 ? mix(pieceLight[ga[g]], pieceLight[gb[g]], gt[g]) : pieceLight[ga[g]];
        placing = rig.sim;
        pdx = dx;
        pdy = dy;
        pdz = dz;
        limp.placed(light, kept, moved, rock, age);
        placing = null;
    }

    /** Two packed lights mixed, {@code t} of the way to b. */
    static int mix(int a, int b, double t) {
        int ab = a & 0xFFFF, as = (a >>> 16) & 0xFFFF, bb = b & 0xFFFF, bs = (b >>> 16) & 0xFFFF;
        int block = (int) Math.round(ab + (bb - ab) * t), sky = (int) Math.round(as + (bs - as) * t);
        return block | (sky << 16);
    }

    // ------------------------------------------------------------------------------------------------ the plan

    /** What a pose plans, gathered as it says it, then made into a body. */
    private static final class Planner implements Limp.Plan {
        final Limp limp;
        final float[] xs, ys, zs;
        final int[] groupOf;
        final int groups, corners;
        /** Each group's corners. */
        final int[][] members;
        final List<Piece> pieces = new ArrayList<>();
        final int[] rideOf, blendA, blendB;
        final double[] blendT;
        final boolean[] owned;
        final List<Join> joins = new ArrayList<>();
        final List<WantDef> wants = new ArrayList<>();
        /** Sets of pieces that pass through each other. */
        final List<int[]> through = new ArrayList<>();
        int root = -1, head = -1;
        final Vector3d front = new Vector3d(0, 0, 1), up = new Vector3d(0, 1, 0);

        private static final class Piece {
            final double density;
            final Quaterniond q;
            final Quaterniond inv;
            /** Its boxes in its own axes (about the origin, not yet about its middle). */
            final List<double[]> boxes = new ArrayList<>();

            Piece(double density, Quaterniond q) {
                this.density = density;
                this.q = q;
                this.inv = new Quaterniond(q).conjugate();
            }
        }

        private record Join(int parent, int child, Vector3d at, Vector3d along, Vector3d toward, double fwd, double back, double side,
                            double twist) {}

        private record WantDef(int joint, Vector3d along, double drive, int from) {}

        Planner(Limp limp) {
            this.limp = limp;
            xs = limp.xs();
            ys = limp.ys();
            zs = limp.zs();
            groupOf = limp.groupOf();
            groups = limp.groups();
            corners = limp.corners();
            int[] count = new int[groups];
            for (int c = 0; c < corners; c++) count[groupOf[c]]++;
            members = new int[groups][];
            for (int g = 0; g < groups; g++) members[g] = new int[count[g]];
            int[] fill = new int[groups];
            for (int c = 0; c < corners; c++) {
                int g = groupOf[c];
                members[g][fill[g]++] = c;
            }
            rideOf = new int[groups];
            blendA = new int[groups];
            blendB = new int[groups];
            Arrays.fill(rideOf, -1);
            Arrays.fill(blendB, -1);
            blendT = new double[groups];
            owned = new boolean[groups];
        }

        @Override
        public int piece(double density, Vector3d x, Vector3d y) {
            Vector3d ax = new Vector3d(x);
            if (ax.lengthSquared() < 1.0E-12) ax.set(1, 0, 0);
            ax.normalize();
            Vector3d ay = new Vector3d(y).fma(-y.dot(ax), ax);
            if (ay.lengthSquared() < 1.0E-10) {
                ay.set(Math.abs(ax.y) < 0.9 ? 0 : 1, Math.abs(ax.y) < 0.9 ? 1 : 0, 0);
                ay.fma(-ay.dot(ax), ax);
            }
            ay.normalize();
            Vector3d az = new Vector3d(ax).cross(ay);
            Quaterniond q = new Matrix3d(ax.x, ax.y, ax.z, ay.x, ay.y, ay.z, az.x, az.y, az.z).getNormalizedRotation(new Quaterniond());
            pieces.add(new Piece(density, q));
            return pieces.size() - 1;
        }

        @Override
        public void box(int piece, double inset, int... gs) {
            Piece p = pieces.get(piece);
            double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
            Vector3d l = new Vector3d();
            boolean any = false;
            for (int g : gs) {
                rideOf[g] = piece;
                for (int c : members[g]) {
                    p.inv.transform(l.set(xs[c], ys[c], zs[c]));
                    x0 = Math.min(x0, l.x); y0 = Math.min(y0, l.y); z0 = Math.min(z0, l.z);
                    x1 = Math.max(x1, l.x); y1 = Math.max(y1, l.y); z1 = Math.max(z1, l.z);
                    any = true;
                }
            }
            if (!any) return;
            double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, cz = (z0 + z1) / 2;
            double hx = Math.max(RagRig.THIN, (x1 - x0) / 2 - inset), hy = Math.max(RagRig.THIN, (y1 - y0) / 2 - inset),
                    hz = Math.max(RagRig.THIN, (z1 - z0) / 2 - inset);
            p.boxes.add(new double[]{cx - hx, cy - hy, cz - hz, cx + hx, cy + hy, cz + hz});
        }

        @Override
        public void box(int piece, Vector3d centre, double hx, double hy, double hz) {
            Piece p = pieces.get(piece);
            Vector3d l = p.inv.transform(new Vector3d(centre));
            p.boxes.add(new double[]{l.x - hx, l.y - hy, l.z - hz, l.x + hx, l.y + hy, l.z + hz});
        }

        @Override
        public void ride(int piece, int... gs) {
            for (int g : gs) rideOf[g] = piece;
        }

        @Override
        public void blend(int group, int a, int b, double t) {
            blendA[group] = a;
            blendB[group] = b;
            blendT[group] = Math.max(0.0, Math.min(1.0, t));
        }

        @Override
        public void own(int... gs) {
            for (int g : gs) owned[g] = true;
        }

        @Override
        public void through(int... ps) {
            through.add(ps.clone());
        }

        @Override
        public int join(int parent, int child, Vector3d at, Vector3d along, Vector3d toward, double fwd, double back, double side, double twist) {
            joins.add(new Join(parent, child, new Vector3d(at), new Vector3d(along), new Vector3d(toward), fwd, back, side, twist));
            return joins.size() - 1;
        }

        @Override
        public void want(int joint, Vector3d along, double drive, int from) {
            wants.add(new WantDef(joint, new Vector3d(along), drive, from));
        }

        @Override
        public void root(int piece, Vector3d front, Vector3d up) {
            root = piece;
            if (front.lengthSquared() > 1.0E-12) this.front.set(front).normalize();
            if (up.lengthSquared() > 1.0E-12) this.up.set(up).normalize();
        }

        @Override
        public void head(int piece) {
            head = piece;
        }

        /** The body planned: its pieces where the pose has them, joined as it said, every corner on its piece. */
        @Nullable
        RagRig make(RagSpec spec, @Nullable Object kept) {
            int np = pieces.size();
            if (np == 0 || root < 0 || root >= np) return null;
            for (Join j : joins) if (j.parent < 0 || j.parent >= np || j.child < 0 || j.child >= np || j.parent == j.child) return null;
            RagRig rig = new RagRig(spec);
            rig.scale = spec.size;
            Vector3d l = new Vector3d();
            for (int i = 0; i < np; i++) {
                Piece d = pieces.get(i);
                if (d.boxes.isEmpty()) {
                    // nothing to its shape: a small box at the middle of what rides on it
                    Vector3d c = new Vector3d();
                    int n = 0;
                    for (int g = 0; g < groups; g++) {
                        if (rideOf[g] != i && !(blendB[g] >= 0 && blendA[g] == i)) continue;
                        for (int k : members[g]) {
                            c.add(d.inv.transform(l.set(xs[k], ys[k], zs[k])));
                            n++;
                        }
                    }
                    if (n > 0) c.div(n);
                    d.boxes.add(new double[]{c.x - 0.05, c.y - 0.05, c.z - 0.05, c.x + 0.05, c.y + 0.05, c.z + 0.05});
                }
                // its middle: its boxes' middles weighed by their size
                Vector3d c = new Vector3d();
                double vol = 0.0;
                for (double[] b : d.boxes) {
                    double v = (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]) + 1.0E-9;
                    c.fma(v, l.set((b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2));
                    vol += v;
                }
                c.div(vol);
                RagSim.Body body = rig.sim.body();
                body.q.set(d.q);
                d.q.transform(body.x.set(c));
                for (double[] b : d.boxes) body.box(b[0] - c.x, b[1] - c.y, b[2] - c.z, b[3] - c.x, b[4] - c.y, b[5] - c.z);
                if (spec.heavy) {
                    // a giant's plates are big and many: fewer points on them, or it would cost as much as a crowd
                    body.spacing = 0.45;
                    body.maxCells = 3;
                }
                body.finish(d.density, 0.002);
                // a stilt, a spine or a thin plate as hard to spin about its length as half across it (no twitching)
                body.evenInertia(0.5);
                body.drag = spec.drag;
                rig.bodies.add(body);
                rig.names.add("piece" + i);
            }
            RagSim.Body rootBody = rig.bodies.get(root);
            rig.sim.root = rootBody;
            rig.front.set(front);
            rig.up.set(up);
            rootBody.q.transformInverse(rig.ownFront.set(front));
            rootBody.q.transformInverse(rig.ownUp.set(up));
            rig.sim.gravity = spec.gravity;
            rig.sim.groundSpinStop = spec.groundSpinStop;
            rig.sim.jointStop = spec.jointStop;
            rig.sim.floats = spec.floats ? RagRig.FLOATS : 0.0;
            if (head >= 0 && head < np) rig.head = rig.bodies.get(head);

            // the joints, their reach measured from the way it lies now
            RagSim.Joint[] made = new RagSim.Joint[joins.size()];
            for (int i = 0; i < joins.size(); i++) {
                Join j = joins.get(i);
                Vector3d x = new Vector3d(j.along);
                if (x.lengthSquared() < 1.0E-12) x.set(0, -1, 0);
                x.normalize();
                Vector3d z = new Vector3d(j.toward).fma(-j.toward.dot(x), x);
                if (z.lengthSquared() < 1.0E-10) {
                    z.set(Math.abs(x.y) < 0.9 ? 0 : 1, Math.abs(x.y) < 0.9 ? 1 : 0, 0);
                    z.fma(-z.dot(x), x);
                }
                z.normalize();
                Vector3d y = new Vector3d(z).cross(x);
                Quaterniond f = new Matrix3d(x.x, x.y, x.z, y.x, y.y, y.z, z.x, z.y, z.z).getNormalizedRotation(new Quaterniond());
                RagSim.Joint jt = rig.sim.join(rig.bodies.get(j.parent), rig.bodies.get(j.child)).at(j.at, f);
                jt.swing(-j.fwd, j.back, -j.side, j.side);
                jt.twist(-j.twist, j.twist);
                if (spec.tone > 0.0) jt.holdNow(spec.tone);
                made[i] = jt;
            }
            for (WantDef w : wants) {
                if (w.joint < 0 || w.joint >= made.length) continue;
                RagSim.Joint jt = made[w.joint];
                Vector3d inA = jt.a.q.transformInverse(new Vector3d(w.along).normalize());
                Vector3d u = new Quaterniond(jt.ja).conjugate().transform(inA);
                Quaterniond to = new Quaterniond().rotationTo(1, 0, 0, u.x, u.y, u.z);
                rig.wants.add(new RagRig.Want(jt, to, w.drive, w.from));
            }
            rig.limp = new LimpRig(this, rig, kept);
            if (!through.isEmpty()) {
                // which sets each piece is in (a bit each)
                Map<RagSim.Body, Long> sets = new IdentityHashMap<>();
                for (int s = 0; s < through.size() && s < 64; s++)
                    for (int i : through.get(s)) if (i >= 0 && i < np) sets.merge(rig.bodies.get(i), 1L << s, (a, b) -> a | b);
                rig.sim.apart = (a, b) -> (sets.getOrDefault(a, 0L) & sets.getOrDefault(b, 0L)) != 0L;
            }
            rig.sim.pair();
            rig.sim.settleDrawing();
            return rig;
        }
    }
}
