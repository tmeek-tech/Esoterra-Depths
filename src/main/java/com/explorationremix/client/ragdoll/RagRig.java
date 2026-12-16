package com.explorationremix.client.ragdoll;

import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * A fallen monster's body (client.ragdoll, 0.32.x): its model taken apart into the physics' pieces at the moment of
 * death, and each part's place on its piece, so that every frame the model (and its armour, its held weapon, its eyes
 * and the rest drawn over it) can be put back together wherever the pieces have fallen.
 * <p>
 * Coordinates are blocks from where the mob was drawn when it died (its origin), with the world's axes.
 */
final class RagRig {
    final RagSpec spec;
    final RagSim sim = new RagSim();
    /** The pieces made, and the name of the spec's body each is. */
    final List<RagSim.Body> bodies = new ArrayList<>();
    final List<String> names = new ArrayList<>();
    /** Each part's place on its piece, by its path. */
    final Map<String, Bind> binds = new HashMap<>();
    @Nullable RagSim.Body head;
    /** Which way it faced when it died (flat), and its up then. */
    final Vector3d front = new Vector3d(0, 0, 1), up = new Vector3d(0, 1, 0);
    /** Those two in its middle piece's own frame. */
    final Vector3d ownFront = new Vector3d(0, 0, 1), ownUp = new Vector3d(0, 1, 0);
    /** How big it is (its scale as drawn: 1 for a grown zombie). */
    double scale = 1.0;
    /** A spider's legs' joints, and the turn of each when curled up. */
    final List<RagSim.Joint> legs = new ArrayList<>();
    final List<Quaterniond> curled = new ArrayList<>();
    /** One of this mod's creatures: its pose's corners on their pieces (null for a mob drawn by a model's parts). */
    @Nullable LimpRig limp;
    /** Joints its pose wants pulled round as it dies (a mantis folding its stilts, a giant Skein slumping in loops). */
    final List<Want> wants = new ArrayList<>();

    /**
     * A joint pulled towards {@code to} (b's joint frame in a's), {@code drive} of the way a tick, from {@code from} ticks
     * dead; once its pull has had its time, it holds what it has reached (a mantis's knees stay folded) or lets go of
     * what the rock would not let it reach (its hips, the side it lies on pressing them up).
     */
    static final class Want {
        final RagSim.Joint joint;
        final Quaterniond to;
        final double drive;
        final int from;
        /** Its turn as its pull ended, held from then on (if it got near enough to hold). */
        final Quaterniond hold = new Quaterniond();
        boolean decided, holds;

        Want(RagSim.Joint joint, Quaterniond to, double drive, int from) {
            this.joint = joint;
            this.to = to;
            this.drive = drive;
            this.from = from;
        }

        RagSim.Joint joint() { return joint; }

        Quaterniond to() { return to; }

        int from() { return from; }

        /** How far its bone lies from the way it is pulled (radians). */
        double miss() {
            Quaterniond rel = joint.relative(new Quaterniond());
            Vector3d now = rel.transform(new Vector3d(1, 0, 0)), want = to.transform(new Vector3d(1, 0, 0));
            return now.angle(want);
        }
    }

    /** How long a want pulls at full drive before it holds or lets go (ticks after it starts). */
    static final int WANT_HELD = 30;
    /** How near its pull a want must have got by then to hold what it reached (radians). */
    static final double WANT_KEEP = Math.toRadians(25.0);


    static final class Bind {
        final int body;
        final Xform o = new Xform();

        Bind(int body) { this.body = body; }
    }

    RagRig(RagSpec spec) {
        this.spec = spec;
    }

    // ------------------------------------------------------------------------------------------------ taking it apart

    /** A body taken apart from a model's pose, or null if this model cannot be (nothing to stand on). */
    @Nullable
    static RagRig build(RagSpec spec0, ModelTree t, Snap s) {
        int n = t.size();
        Xform[] w = ModelTree.frames(n);
        t.world(s.f, s.passes, s.frame, s.young, w);
        for (Xform x : w) if (!x.finite()) return null;
        boolean[] ev = new boolean[n];
        for (int i = 0; i < n; i++) ev[i] = s.vis[i] && (t.parent[i] < 0 || ev[t.parent[i]]);
        RagSpec spec = spec0.auto ? auto(t, s, w, ev) : spec0;
        if (spec == null) return null;
        // a body made from the model itself still dies as its kind does (0.39.0: a fish of Alex's Mobs floats belly up)
        if (spec != spec0) spec.carry(spec0);
        RagRig rig = new RagRig(spec);
        rig.scale = s.frame.s;
        s.frame.r.transform(rig.front.set(0, 0, -1));
        s.frame.r.transform(rig.up.set(0, -1, 0));
        Vector3d left = s.frame.r.transform(new Vector3d(1, 0, 0));

        int nb = spec.bodies.size();
        Map<String, Integer> listed = new HashMap<>();
        for (int b = 0; b < nb; b++) for (String p : spec.bodies.get(b).paths) listed.put(p, b);
        boolean[] active = new boolean[nb];
        for (int b = 0; b < nb; b++)
            for (String p : spec.bodies.get(b).paths) {
                Integer i = t.find(p);
                if (i != null && ev[i]) active[b] = true;
            }
        int rootDef = spec.bodyIndex(spec.root);
        if (rootDef < 0) return null;
        // a body in one piece (a fish, a slime) takes every part
        if (spec.whole) active[rootDef] = true;
        if (!active[rootDef]) return null;

        // which piece each part rides on: its own, its parent's, or the body's root
        int[] as = new int[n];
        Arrays.fill(as, -1);
        for (int i = 0; i < n; i++) {
            Integer b = listed.get(t.path[i]);
            if (b != null && active[b]) as[i] = b;
            else if (t.parent[i] >= 0 && as[t.parent[i]] >= 0) as[i] = as[t.parent[i]];
            else if (t.cubes[i].length > 0) as[i] = rootDef;
        }

        // each piece's middle: its shown cubes' centres, weighed by their size
        double[] vol = new double[nb];
        Vector3d[] com = new Vector3d[nb];
        for (int b = 0; b < nb; b++) com[b] = new Vector3d();
        Vector3d tmp = new Vector3d();
        boolean[] ghost = new boolean[n];
        for (String g : spec.ghosts) {
            Integer i = t.find(g);
            if (i != null) ghost[i] = true;
        }
        for (int i = 0; i < n; i++) {
            if (as[i] < 0 || !ev[i] || !s.draw[i] || ghost[i]) continue;
            float[] c = t.cubes[i];
            double s3 = w[i].s * w[i].s * w[i].s;
            for (int k = 0; k < c.length; k += 6) {
                double v = (c[k + 3] - c[k]) * (c[k + 4] - c[k + 1]) * (c[k + 5] - c[k + 2]) / 4096.0 * s3;
                double wt = v + 1.0E-6;
                w[i].apply((c[k] + c[k + 3]) / 32.0, (c[k + 1] + c[k + 4]) / 32.0, (c[k + 2] + c[k + 5]) / 32.0, tmp);
                com[as[i]].fma(wt, tmp);
                vol[as[i]] += wt;
            }
        }
        if (vol[rootDef] <= 0.0) return null;
        // a piece with nothing shown is no piece: its parts ride on the nearest one above them that is
        for (int i = 0; i < n; i++) {
            if (as[i] < 0 || vol[as[i]] > 0.0) continue;
            int up = t.parent[i];
            while (up >= 0 && (as[up] < 0 || vol[as[up]] <= 0.0)) up = t.parent[up];
            as[i] = up >= 0 ? as[up] : rootDef;
        }

        // the pieces
        int[] made = new int[nb];
        Arrays.fill(made, -1);
        int[] mainOf = new int[nb];
        Xform[] frame = new Xform[nb];
        for (int b = 0; b < nb; b++) {
            if (vol[b] <= 0.0) continue;
            int main = -1;
            for (String p : spec.bodies.get(b).paths) {
                Integer i = t.find(p);
                if (i != null && as[i] == b) {
                    main = i;
                    break;
                }
            }
            if (main < 0) main = biggest(t, s, as, ev, b);
            if (main < 0) continue;
            com[b].div(vol[b]);
            Xform f = new Xform();
            f.r.set(w[main].r);
            f.t.set(com[b]);
            f.s = 1.0;
            frame[b] = f;
            mainOf[b] = main;
            RagSim.Body body = rig.sim.body();
            body.x.set(f.t);
            body.q.set(f.r);
            Quaterniond inv = new Quaterniond(f.r).conjugate();
            Vector3d p = new Vector3d();
            for (int i = 0; i < n; i++) {
                if (as[i] != b || !ev[i] || !s.draw[i] || ghost[i]) continue;
                float[] c = t.cubes[i];
                double pad = spec.pad / 16.0 * w[i].s;
                for (int k = 0; k < c.length; k += 6) {
                    double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
                    for (int corner = 0; corner < 8; corner++) {
                        double cx = ((corner & 1) == 0 ? c[k] : c[k + 3]) / 16.0;
                        double cy = ((corner & 2) == 0 ? c[k + 1] : c[k + 4]) / 16.0;
                        double cz = ((corner & 4) == 0 ? c[k + 2] : c[k + 5]) / 16.0;
                        w[i].apply(cx, cy, cz, p);
                        inv.transform(p.sub(f.t));
                        x0 = Math.min(x0, p.x); y0 = Math.min(y0, p.y); z0 = Math.min(z0, p.z);
                        x1 = Math.max(x1, p.x); y1 = Math.max(y1, p.y); z1 = Math.max(z1, p.z);
                    }
                    // a flat cube (a wing, a fin, an axolotl's leg) is given a pixel's thickness: a piece with none would twitch
                    double gx = Math.max(pad, THIN - (x1 - x0) / 2.0), gy = Math.max(pad, THIN - (y1 - y0) / 2.0), gz = Math.max(pad, THIN - (z1 - z0) / 2.0);
                    body.box(x0 - gx, y0 - gy, z0 - gz, x1 + gx, y1 + gy, z1 + gz);
                }
            }
            if (body.boxes.isEmpty()) body.box(-0.05, -0.05, -0.05, 0.05, 0.05, 0.05);
            body.finish(spec.bodies.get(b).density, 0.002);
            body.drag = spec.drag;
            made[b] = rig.bodies.size();
            rig.bodies.add(body);
            rig.names.add(spec.bodies.get(b).name);
        }
        if (made[rootDef] < 0) return null;
        rig.sim.root = rig.bodies.get(made[rootDef]);
        rig.sim.root.q.transformInverse(rig.ownFront.set(rig.front));
        rig.sim.root.q.transformInverse(rig.ownUp.set(rig.up));
        rig.sim.gravity = spec.gravity;
        rig.sim.floats = spec.floats ? FLOATS : 0.0;
        for (String h : spec.headNames) {
            int hb = spec.bodyIndex(h);
            if (hb >= 0 && made[hb] >= 0) rig.head = rig.bodies.get(made[hb]);
        }

        // each part's place on its piece
        Xform inv = new Xform();
        for (int i = 0; i < n; i++) {
            if (as[i] < 0 || made[as[i]] < 0) continue;
            Bind bd = new Bind(made[as[i]]);
            inv.invert(frame[as[i]]);
            bd.o.mul(inv, w[i]);
            rig.binds.put(t.path[i], bd);
        }

        // the joints, their reach measured from the rest pose
        if (!spec.loose) {
            Xform[] rest = ModelTree.frames(n);
            if (spec.restAtDeath) {
                for (int i = 0; i < n; i++) rest[i].set(w[i]);
            } else {
                float[] rf = new float[n * ModelTree.FIELDS];
                t.readRest(rf);
                t.world(rf, s.frame, s.young, rest);
            }
            for (RagSpec.JointDef jd : spec.joints) {
                int a = spec.bodyIndex(jd.parent), b = spec.bodyIndex(jd.child);
                if (a < 0 || b < 0 || made[a] < 0 || made[b] < 0) continue;
                joint(rig, jd, rig.bodies.get(made[a]), rig.bodies.get(made[b]), frame[a], frame[b], w[mainOf[a]], w[mainOf[b]],
                        rest[mainOf[a]], rest[mainOf[b]], left);
            }
        }
        if (spec.curl && !rig.legs.isEmpty()) {
            // a spider's legs fold in over each other and under its belly: they meet only the ground
            List<RagSim.Body> legBodies = new ArrayList<>();
            for (RagSim.Joint j : rig.legs) legBodies.add(j.b);
            rig.sim.apart = (a, b) -> legBodies.contains(a) || legBodies.contains(b);
        }
        rig.sim.pair();
        rig.sim.settleDrawing();
        return rig;
    }

    private static void joint(RagRig rig, RagSpec.JointDef jd, RagSim.Body ba, RagSim.Body bb, Xform ta, Xform tb, Xform wa, Xform wb,
                              Xform restA, Xform restB, Vector3d left) {
        double reach = 0.15 * Math.max(0.25, wb.s);
        Vector3d pivot = new Vector3d(wb.t);
        Vector3d anchor = jd.at != null ? wb.apply(jd.at[0] / 16.0, jd.at[1] / 16.0, jd.at[2] / 16.0, new Vector3d()) : switch (jd.anchor) {
            case PIVOT -> pivot;
            case NEAR -> nearest(bb, ba.x);
            case AUTO -> distanceTo(bb, pivot) < reach && distanceTo(ba, pivot) < reach ? pivot : nearest(bb, ba.x);
        };
        // the two pieces at rest: their frames ride on their main parts as they do now
        Xform ka = new Xform().mul(new Xform().invert(wa), ta), kb = new Xform().mul(new Xform().invert(wb), tb);
        Xform ra = new Xform().mul(restA, ka), rb = new Xform().mul(restB, kb);
        Xform tbInv = new Xform().invert(tb);
        Vector3d inB = tbInv.apply(anchor.x, anchor.y, anchor.z, new Vector3d());
        Vector3d anchorRest = rb.apply(inB.x, inB.y, inB.z, new Vector3d());
        Vector3d bone = new Vector3d(rb.t).sub(anchorRest);
        if (bone.lengthSquared() < 1.0E-8) bone.set(rb.t).sub(ra.t);
        if (bone.lengthSquared() < 1.0E-8) bone.set(0, -1, 0);
        bone.normalize();
        Vector3d ref = Math.abs(bone.dot(rig.front)) < 0.8 ? new Vector3d(rig.front) : new Vector3d(rig.up);
        Vector3d z = ref.fma(-ref.dot(bone), bone).normalize();
        Vector3d y = z.cross(bone, new Vector3d());
        Quaterniond j = new Matrix3d(bone.x, bone.y, bone.z, y.x, y.y, y.z, z.x, z.y, z.z).getNormalizedRotation(new Quaterniond());
        Quaterniond ja = new Quaterniond(ra.r).conjugate().mul(j), jb = new Quaterniond(rb.r).conjugate().mul(j);
        RagSim.Joint jt = rig.sim.join(ba, bb).at(anchor, j).frames(ja, jb);
        double d = Math.PI / 180.0;
        if (jd.cone) {
            jt.swing(-jd.fwd * d, jd.fwd * d, -jd.fwd * d, jd.fwd * d);
        } else {
            // towards the front is a turn about -y; towards the side reference is one about +z if y points that way
            Vector3d side = Math.abs(bone.dot(left)) < 0.8 ? left : rig.up;
            boolean plus = y.dot(side) >= 0.0;
            double zMax = plus ? jd.plus : jd.minus, zMin = plus ? jd.minus : jd.plus;
            jt.swing(-jd.fwd * d, jd.back * d, -zMin * d, zMax * d);
        }
        jt.twist(-jd.twist * d, jd.twist * d);
        jt.fit(0.05);
        jt.breakable = rig.spec.breakApart;
        if (rig.spec.tone > 0.0) jt.holdNow(rig.spec.tone);
        if (rig.spec.curl && jd.parent.equals("thorax") && jd.child.endsWith("_leg")) {
            // curled: the leg up in the air once it lies on its back (its belly to the sky), fanned forward or back as it
            // stood, leaning in a little over the belly, and no two quite alike
            Quaterniond aq = ba.q;
            Vector3d upA = aq.transformInverse(new Vector3d(rig.up));
            Vector3d frontA = aq.transformInverse(new Vector3d(rig.front));
            Vector3d leftA = aq.transformInverse(new Vector3d(left));
            Vector3d dir = aq.transformInverse(new Vector3d(bone));
            int k = rig.legs.size();
            double fa = dir.dot(frontA) + ((k * 5) % 7 - 3) * 0.06, side = Math.signum(dir.dot(leftA));
            Vector3d want = new Vector3d(upA).mul(-1.0).fma(0.6 * fa, frontA).fma(-(0.15 + (k % 3) * 0.05) * side, leftA).normalize();
            Vector3d u = new Quaterniond(ja).conjugate().transform(want);
            rig.legs.add(jt);
            rig.curled.add(new Quaterniond().rotationTo(1, 0, 0, u.x, u.y, u.z));
        }
    }

    /** The shown part riding on piece {@code b} with the most to it: the frame of a piece no part is named for (a fish in one piece). */
    private static int biggest(ModelTree t, Snap s, int[] as, boolean[] ev, int b) {
        int best = -1;
        double most = -1.0;
        for (int i = 0; i < t.size(); i++) {
            if (as[i] != b || !ev[i] || !s.draw[i]) continue;
            float[] c = t.cubes[i];
            double v = 0.0;
            for (int k = 0; k < c.length; k += 6) v += (c[k + 3] - c[k]) * (c[k + 4] - c[k + 1]) * (c[k + 5] - c[k + 2]);
            if (c.length > 0 && v > most) {
                most = v;
                best = i;
            }
        }
        return best;
    }

    /** How far a point (the body's coordinates) lies outside a piece's boxes (0 inside). */
    static double distanceTo(RagSim.Body b, Vector3d p) {
        Vector3d l = b.q.transformInverse(new Vector3d(p).sub(b.x));
        double best = Double.MAX_VALUE;
        for (double[] o : b.boxes) {
            double dx = Math.max(0.0, Math.max(o[0] - l.x, l.x - o[3]));
            double dy = Math.max(0.0, Math.max(o[1] - l.y, l.y - o[4]));
            double dz = Math.max(0.0, Math.max(o[2] - l.z, l.z - o[5]));
            best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        return best;
    }

    /** The point of a piece's boxes nearest a world point (world). */
    private static Vector3d nearest(RagSim.Body b, Vector3d p) {
        Vector3d l = b.q.transformInverse(new Vector3d(p).sub(b.x));
        Vector3d best = new Vector3d();
        double bd = Double.MAX_VALUE;
        for (double[] o : b.boxes) {
            double x = Math.max(o[0], Math.min(o[3], l.x)), y = Math.max(o[1], Math.min(o[4], l.y)), z = Math.max(o[2], Math.min(o[5], l.z));
            double d = (x - l.x) * (x - l.x) + (y - l.y) * (y - l.y) + (z - l.z) * (z - l.z);
            if (d < bd) {
                bd = d;
                best.set(x, y, z);
            }
        }
        return b.q.transform(best).add(b.x);
    }

    /**
     * A model this does not know: each top part with cubes a piece (and each child part big enough to swing on its
     * own), joined to the biggest piece, or to the piece above it.
     */
    @Nullable
    private static RagSpec auto(ModelTree t, Snap s, Xform[] w, boolean[] ev) {
        int n = t.size();
        int[] owner = new int[n];
        Arrays.fill(owner, -1);
        List<String[]> groups = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<List<String>> lists = new ArrayList<>();
        List<Integer> parentGroup = new ArrayList<>();
        List<Double> volume = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            if (!ev[i]) continue;
            double v = 0.0;
            float[] c = t.cubes[i];
            double longest = 0.0;
            for (int k = 0; k < c.length; k += 6) {
                v += (c[k + 3] - c[k]) * (c[k + 4] - c[k + 1]) * (c[k + 5] - c[k + 2]);
                longest = Math.max(longest, Math.max(c[k + 3] - c[k], Math.max(c[k + 4] - c[k + 1], c[k + 5] - c[k + 2])));
            }
            int up = t.parent[i] >= 0 ? owner[t.parent[i]] : -1;
            boolean own = c.length > 0 && (up < 0 || v >= 0.25 * volume.get(up) || longest >= 6.0);
            if (own) {
                owner[i] = groups.size();
                List<String> l = new ArrayList<>();
                l.add(t.path[i]);
                lists.add(l);
                groups.add(null);
                names.add("p" + groups.size());
                parentGroup.add(up);
                volume.add(v);
            } else {
                owner[i] = up;
            }
        }
        if (groups.isEmpty()) return null;
        int root = 0;
        for (int g = 1; g < groups.size(); g++) if (volume.get(g) > volume.get(root)) root = g;
        List<String[]> joints = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++) {
            groups.set(g, lists.get(g).toArray(new String[0]));
            if (g == root) continue;
            int up = parentGroup.get(g);
            joints.add(new String[]{names.get(up >= 0 ? up : root), names.get(g)});
        }
        return RagSpec.auto(groups, names, names.get(root), joints);
    }

    /** Half the least thickness of a piece's box (blocks): a pixel through. */
    static final double THIN = 1.0 / 32.0;

    /**
     * Set down in the world it fell in: lifted out of the ground its model was drawn into (a squid's tentacles hang well
     * below its feet). False if it is stuck deeper in the rock than that (it died in a wall: left to vanilla).
     */
    boolean place(RagSim.World w) {
        boolean ok = true;
        if (spec.heavy) sim.liftEach(w, 1.5);
        else ok = sim.lift(w, 1.5);
        sim.settleDrawing();
        return ok;
    }

    // ------------------------------------------------------------------------------------------------ what befalls it

    /**
     * How far a blow has turned a body by the time it would come down again (radians): an upright one tipped over
     * backwards (further from a blow to the head), a four-legged one rolled onto its side. Its landing finishes the turn.
     */
    static final double TIP = 1.1, TIP_HEAD = 1.3, ROLL = 1.2;

    /**
     * The killing blow: every piece moves with the game's knockback {@code v} (blocks a second; across times {@code scale}
     * for a crit or a blast, up by less), the whole body turns as a blow above its middle turns it (an upright body tips
     * over backwards, the more from a blow to the head; a four-legged one rolls onto its side away from the blow), and the
     * piece struck (nearest {@code at}, or the middle) is pushed on along {@code dir} (or the knockback's way).
     */
    void blow(Vector3d v0, double scale, @Nullable Vector3d dir0, @Nullable Vector3d at, net.minecraft.util.RandomSource rnd) {
        Vector3d v = new Vector3d(v0.x * scale, v0.y * Math.sqrt(scale) * 0.85, v0.z * scale);
        for (RagSim.Body b : bodies) b.v.add(v);
        Vector3d dir = dir0 != null ? new Vector3d(dir0.x, 0.0, dir0.z) : new Vector3d(v.x, 0.0, v.z);
        if (dir.lengthSquared() < 1.0E-6) {
            sim.wake();
            return;
        }
        dir.normalize();
        RagSim.Body struck = struck(at);
        boolean toHead = struck == head && head != sim.root;
        Vector3d p = at != null ? new Vector3d(at) : new Vector3d(struck.x);
        double flat = Math.sqrt(v.x * v.x + v.z * v.z);
        // how long the hop keeps it off the ground: the turn is given so much a second that it has turned so far by then
        // (a crit's longer hop turns it no further, so it lands on its back, not its head)
        double aloft = Math.max(0.25, 2.0 * Math.max(0.0, v.y) / (RagSim.GRAVITY * Math.max(0.1, sim.gravity)));
        Vector3d turn = new Vector3d();
        // tipped over backwards: its top along the blow (about up x dir)
        if (spec.tip > 0.0) turn.set(dir.z, 0.0, -dir.x).mul(spec.tip * Math.min(4.5, Math.max(2.0, (toHead ? TIP_HEAD : TIP) / aloft)));
        if (spec.roll > 0.0) {
            // rolled onto its side: its top towards the blow's side of its front (either side if struck head on)
            Vector3d f = new Vector3d(front.x, 0.0, front.z);
            if (f.lengthSquared() < 1.0E-6) f.set(0, 0, 1);
            f.normalize();
            Vector3d side = new Vector3d(dir).fma(-dir.dot(f), f);
            if (side.length() < 0.35) side.set(f.z, 0.0, -f.x).mul(rnd.nextBoolean() ? 1.0 : -1.0);
            side.normalize();
            double r = spec.roll * Math.min(4.0, Math.max(1.5, ROLL / aloft));
            turn.add(side.z * r, 0.0, -side.x * r);
        }
        if (turn.lengthSquared() > 0.0) spin(turn);
        double push = (1.6 + 0.12 * flat) * scale * Math.sqrt(Math.max(0.25, this.scale));
        // a blow to the head snaps it back (a body that tips over as a whole has less of it left to give)
        if (toHead) push *= spec.tip > 0.0 ? 1.25 : 1.7;
        sim.kick(struck, p, dir.mul(push).add(0.0, 0.2, 0.0));
        sim.wake();
    }

    /** Sets the whole body turning as one about its middle at {@code w} (radians a second about the world's axes). */
    void spin(Vector3d w) {
        Vector3d c = new Vector3d();
        double m = 0.0;
        for (RagSim.Body b : bodies) {
            c.fma(b.mass, b.x);
            m += b.mass;
        }
        c.div(m);
        Vector3d r = new Vector3d();
        for (RagSim.Body b : bodies) {
            r.set(b.x).sub(c);
            b.v.add(w.y * r.z - w.z * r.y, w.z * r.x - w.x * r.z, w.x * r.y - w.y * r.x);
            b.w.add(w);
        }
    }

    /** The piece nearest a point (the body's coordinates), or the middle if there is none. */
    RagSim.Body struck(@Nullable Vector3d at) {
        if (at == null) return sim.root;
        RagSim.Body best = sim.root;
        double bd = Double.MAX_VALUE;
        for (RagSim.Body b : bodies) {
            double d = distanceTo(b, at);
            if (d < bd) {
                bd = d;
                best = b;
            }
        }
        return best;
    }

    /** A body that died with no blow (burning, a fall, a potion) sags over where it stands: mostly forwards. */
    void slump(net.minecraft.util.RandomSource rnd) {
        double a = (rnd.nextDouble() - 0.5) * Math.PI * 0.8;
        Vector3d f = new Vector3d(front.x, 0.0, front.z);
        if (f.lengthSquared() < 1.0E-6) f.set(1, 0, 0);
        f.normalize();
        if (rnd.nextFloat() < 0.3F) f.negate();
        Vector3d dir = new Vector3d(f.x * Math.cos(a) - f.z * Math.sin(a), 0.0, f.x * Math.sin(a) + f.z * Math.cos(a));
        RagSim.Body top = head != null ? head : sim.root;
        sim.kick(top, top.x, dir.mul(1.1 * Math.sqrt(Math.max(0.25, scale))));
        sim.wake();
    }

    /** A blaze's rods fly a little apart as they drop, spinning. */
    void burst(net.minecraft.util.RandomSource rnd) {
        RagSim.Body mid = sim.root;
        for (RagSim.Body b : bodies) {
            if (b == mid) continue;
            Vector3d out = new Vector3d(b.x).sub(mid.x);
            out.y = 0.0;
            if (out.lengthSquared() < 1.0E-6) out.set(rnd.nextGaussian(), 0, rnd.nextGaussian());
            out.normalize().mul(1.2 + rnd.nextDouble() * 1.2);
            b.v.add(out.x, 0.6 + rnd.nextDouble(), out.z);
            b.w.set(rnd.nextGaussian() * 6.0, rnd.nextGaussian() * 6.0, rnd.nextGaussian() * 6.0);
        }
        sim.wake();
    }

    /** How strongly a dead fish floats: held up by a quarter more than its weight when all under. */
    static final double FLOATS = 1.25;

    /**
     * Rolls onto its back over its {@code right} side or its left (a spider, a frog, a bee, a fish in water): its
     * middle's up (as it died) wanted pointing down.
     */
    void rollOver(boolean right) {
        RagSim.Body t = sim.root;
        t.q.transformInverse(sim.rootUp.set(up));
        Vector3d f = new Vector3d(front.x, 0.0, front.z);
        if (f.lengthSquared() < 1.0E-6) f.set(0, 0, 1);
        f.normalize();
        if (!right) f.negate();
        t.q.transformInverse(sim.rootRollAxis.set(f));
        sim.rootUpWant.set(0, -1, 0);
    }

    /** When a fish was first in water (it turns belly up from then), or -1 while it has not been. */
    private int wetAt = -1;

    /**
     * A frog or a bee {@code age} ticks dead rolls onto its back (from its third tick, over eight); a fish only once it
     * lies in water (on land it stays on its side).
     */
    void turnOver(int age) {
        int from = 3;
        if (spec.floats) {
            if (wetAt < 0 && (sim.root.fluid != 0 || !Double.isNaN(sim.root.surface))) wetAt = age;
            if (wetAt < 0) return;
            from = Math.max(from, wetAt);
        }
        if (age < from) return;
        if (spec.limp) {
            // one of ours, come to lie near enough on its back, is left as it lies: driven on, its legs and tail propping
            // it a little off square, it would be turned against them for good and never lie still (and two seconds
            // of it is all it gets)
            if (!over) {
                double uy = sim.root.q.transform(new Vector3d(sim.rootUp)).y;
                over = (uy < -0.9 && sim.root.w.lengthSquared() < 4.0) || age > from + 40;
            }
            if (over) {
                sim.rootTurnDrive = 0.0;
                return;
            }
        }
        sim.rootTurnDrive = 0.3 * Math.min(1.0, (age - from) / 8.0);
        if (age < from + 20) sim.wake();
    }

    /** One of ours has come to lie on its back (near enough), or has been turned long enough: not turned further. */
    private boolean over;

    /** A spider {@code age} ticks dead: rolling onto its back, its legs curling in (from its third tick, over eight). */
    void curl(int age) {
        if (age < 3) return;
        double ramp = Math.min(1.0, Math.max(0.0, (age - 3) / 8.0));
        sim.rootTurnDrive = 0.3 * ramp;
        for (int i = 0; i < legs.size(); i++) {
            RagSim.Joint j = legs.get(i);
            j.driveTo.set(curled.get(i));
            j.drive = 0.3 * ramp;
        }
        if (age < 20) sim.wake();
    }

    /** How many times a body left sitting or standing up has been tipped over, and the way it went last. */
    private int tippedOver;
    private final Vector3d tipped = new Vector3d();

    /**
     * A body {@code age} ticks dead that has come to rest still sitting or standing up (a villager's robe makes a flat
     * seat; a cow can stand square on its four legs; a squid leans on its tentacles against a pond's side) is tipped over
     * the first way that is open: an upright one onto its back by choice, a four-legged one onto its side. Twice at most,
     * the second time another way. A dead body does not sit up.
     */
    void layDown(RagSim.World w, int age, net.minecraft.util.RandomSource rnd) {
        if (tippedOver >= 2 || age < 10 || (age - 10) % 6 != 0) return;
        RagSim.Body t = sim.root;
        Vector3d u = t.q.transform(new Vector3d(ownUp));
        // only once it has stopped (not while it sinks through water on its tentacles)
        if (u.y < 0.75 || t.v.lengthSquared() > 0.25 || t.w.lengthSquared() > 1.0) return;
        boolean down = false;
        for (RagSim.Body b : bodies) down |= b.grounded;
        if (!down) return;
        Vector3d f = t.q.transform(new Vector3d(ownFront));
        f.y = 0.0;
        if (f.lengthSquared() < 1.0E-6) return;
        f.normalize();
        // the side it leans to (either if neither)
        Vector3d side = new Vector3d(f.z, 0.0, -f.x);
        double lean = side.x * u.x + side.z * u.z;
        if (lean < -0.05 || (Math.abs(lean) <= 0.05 && rnd.nextBoolean())) side.negate();
        Vector3d back = new Vector3d(f).negate(), other = new Vector3d(side).negate();
        Vector3d[] ways = spec.tip > 0.0 ? new Vector3d[]{back, side, other, f} : new Vector3d[]{side, other, back, f};
        // how high it stands, and its middle
        Vector3d p = new Vector3d(), mid = new Vector3d();
        double low = Double.MAX_VALUE, top = -Double.MAX_VALUE, m = 0.0;
        for (RagSim.Body b : bodies) {
            mid.fma(b.mass, b.x);
            m += b.mass;
            for (double[] x : b.boxes)
                for (int c = 0; c < 8; c++) {
                    double y = b.toWorld((c & 1) == 0 ? x[0] : x[3], (c & 2) == 0 ? x[1] : x[4], (c & 4) == 0 ? x[2] : x[5], p).y;
                    low = Math.min(low, y);
                    top = Math.max(top, y);
                }
        }
        mid.div(m);
        Vector3d way = null;
        for (Vector3d d : ways) {
            if (tippedOver > 0 && d.dot(tipped) > 0.7) continue;
            if (open(w, mid, d, low, top)) {
                way = d;
                break;
            }
        }
        if (way == null) {
            // walled in all round: the way it has not tried
            way = tippedOver > 0 && ways[0].dot(tipped) > 0.7 ? ways[1] : ways[0];
        }
        tipped.set(way);
        // lying on its belly already (a turtle, an axolotl): left as it lies
        tippedOver = topple(way, tippedOver == 0 ? 1.35 : 1.8) ? tippedOver + 1 : 2;
    }

    /** Nothing standing in the way of a body {@code low} to {@code top} high falling over along {@code d} from {@code mid}. */
    private static boolean open(RagSim.World w, Vector3d mid, Vector3d d, double low, double top) {
        double reach = top - low, half = 0.25;
        double ex = mid.x + d.x * reach, ez = mid.z + d.z * reach;
        double hx = half * Math.abs(d.z), hz = half * Math.abs(d.x);
        boolean[] hit = new boolean[1];
        // a wall above its middle's height stops it; a step or a slab it falls onto does not
        w.boxes(Math.min(mid.x, ex) - hx, (low + top) / 2.0, Math.min(mid.z, ez) - hz, Math.max(mid.x, ex) + hx, top, Math.max(mid.z, ez) + hz,
                (x0, y0, z0, x1, y1, z1) -> hit[0] = true);
        return !hit[0];
    }

    /** The furthest a body may have to be turned to come over its edge and still be standing (radians): further, it lies. */
    static final double STANDS = 0.9;

    /**
     * Sets the whole body turning over its lowest edge on side {@code dir} (flat), as fast as lifts its middle over that
     * edge, times {@code margin}: it falls that way as a body pushed over does, nothing driven into the ground. False (and
     * left be) if it is not standing: its middle so low over so broad a footing that it lies already.
     */
    boolean topple(Vector3d dir, double margin) {
        // the edge: the lowest corners, the farthest of them along dir
        Vector3d p = new Vector3d(), best = new Vector3d();
        double low = Double.MAX_VALUE;
        for (RagSim.Body b : bodies)
            for (double[] x : b.boxes)
                for (int c = 0; c < 8; c++) low = Math.min(low, b.toWorld((c & 1) == 0 ? x[0] : x[3], (c & 2) == 0 ? x[1] : x[4], (c & 4) == 0 ? x[2] : x[5], p).y);
        double far = -Double.MAX_VALUE;
        for (RagSim.Body b : bodies)
            for (double[] x : b.boxes)
                for (int c = 0; c < 8; c++) {
                    b.toWorld((c & 1) == 0 ? x[0] : x[3], (c & 2) == 0 ? x[1] : x[4], (c & 4) == 0 ? x[2] : x[5], p);
                    if (p.y > low + 0.1) continue;
                    double d = p.x * dir.x + p.z * dir.z;
                    if (d > far) {
                        far = d;
                        best.set(p);
                    }
                }
        Vector3d axis = new Vector3d(dir.z, 0.0, -dir.x);
        // its middle, and how it turns about that edge
        Vector3d mid = new Vector3d(), r = new Vector3d(), a = new Vector3d();
        double m = 0.0, inertia = 0.0;
        for (RagSim.Body b : bodies) {
            mid.fma(b.mass, b.x);
            m += b.mass;
            r.set(b.x).sub(best);
            r.fma(-r.dot(axis), axis);
            b.q.transformInverse(a.set(axis));
            inertia += b.mass * r.lengthSquared() + a.x * a.x / b.invI.x + a.y * a.y / b.invI.y + a.z * a.z / b.invI.z;
        }
        mid.div(m);
        r.set(mid).sub(best);
        r.fma(-r.dot(axis), axis);
        // how far its middle must rise to come over the edge, and turn to come over it
        double rise = Math.max(0.0, r.length() - r.y), over = Math.atan2(Math.max(0.0, -(r.x * dir.x + r.z * dir.z)), Math.max(0.0, r.y));
        if (over > STANDS) return false;
        boolean wet = sim.root.fluid != 0;
        double g = RagSim.GRAVITY * Math.max(0.1, sim.gravity) * (wet ? RagSim.WATER_GRAVITY : 1.0);
        double rate = margin * Math.sqrt(2.0 * g * m * rise / Math.max(1.0E-6, inertia));
        // in water its turn dies away (a fifth of it a tick), so it must start fast enough to get over all the same
        if (wet) rate = Math.max(rate, margin * over * 20.0 * (1.0 - RagSim.WATER_SPIN_DRAG));
        rate += 0.5;
        Vector3d w = axis.mul(rate);
        for (RagSim.Body b : bodies) {
            r.set(b.x).sub(best);
            b.v.set(w.y * r.z - w.z * r.y, w.z * r.x - w.x * r.z, w.x * r.y - w.y * r.x);
            b.w.set(w);
        }
        sim.wake();
        return true;
    }

    /** Its bones have come apart (a skeleton's, once it has landed). */
    boolean broke;

    /**
     * One tick of a body {@code age} ticks dead: the tone it died with fading, a spider rolling over and curling (a frog
     * or a fish turning belly up), the physics, and a skeleton's bones (a snow golem's snow) coming apart the moment it
     * lands hard (true then).
     */
    boolean tick(RagSim.World w, int age, net.minecraft.util.RandomSource rnd) {
        for (RagSim.Joint j : sim.joints) if (j.drive > 0.0) j.drive = j.drive < 0.01 ? 0.0 : j.drive * 0.8;
        if (spec.writhe > 0.0 && !wants.isEmpty()) {
            // its grip on the rock gone while it writhes into its loops, back as they let go
            int from = Integer.MAX_VALUE;
            for (Want x : wants) from = Math.min(from, x.from());
            double k = Math.max(0.0, Math.min(1.0, (age - from - WANT_HELD) / 10.0));
            double grip = spec.writhe + (RagSim.Body.FRICTION - spec.writhe) * k;
            for (RagSim.Body b : bodies) b.friction = grip;
        }
        for (Want x : wants) {
            if (age < x.from) continue;
            RagSim.Joint j = x.joint;
            int since = age - x.from;
            if (since >= WANT_HELD && !x.decided) {
                // what it has reached it keeps, as it is (no pushing on into the rock); what it has not, it lets go
                x.decided = true;
                x.holds = x.miss() < WANT_KEEP;
                if (x.holds) j.relative(x.hold);
            }
            if (x.holds) {
                j.driveTo.set(x.hold);
                j.drive = x.drive;
                continue;
            }
            // eased in over 8 ticks, held while it falls and lands, then let go over 10 (a fold the rock will not let it
            // finish must not go on pushing it about for ever)
            double k = Math.min(1.0, (since + 1) / 8.0) * Math.max(0.0, Math.min(1.0, (WANT_HELD + 10 - since) / 10.0));
            j.driveTo.set(x.to);
            j.drive = x.drive * k;
            if (since < 24) sim.wake();
        }
        if (spec.pieceRoll > 0.0 && age >= 4) {
            sim.pieceRoll = spec.pieceRoll * Math.min(1.0, (age - 3) / 8.0);
            if (age < 30) sim.wake();
        }
        if (spec.curl) curl(age);
        else if (spec.bellyUp) turnOver(age);
        else if ((spec.tip > 0.0 || spec.roll >= 0.5) && !spec.whole && !spec.loose && !broke) layDown(w, age, rnd);
        sim.tick(w);
        if (spec.breakApart && !broke && age >= 2 && sim.impact > 2.5) {
            broke = true;
            comeApart(rnd);
            return true;
        }
        return false;
    }

    /** A skeleton's bones come apart, scattering a little. */
    void comeApart(net.minecraft.util.RandomSource rnd) {
        sim.breakJoints();
        for (RagSim.Body b : bodies) {
            b.v.add(rnd.nextGaussian() * 0.9, 0.6 + rnd.nextDouble() * 0.9, rnd.nextGaussian() * 0.9);
            b.w.add(rnd.nextGaussian() * 4.0, rnd.nextGaussian() * 4.0, rnd.nextGaussian() * 4.0);
        }
        sim.wake();
    }

    /** The ground heaves under it: tossed up ({@code up} blocks a second) and out, turning a little. */
    void toss(double up, Vector3d out, net.minecraft.util.RandomSource rnd) {
        double f = Math.min(1.0, up / 9.0);
        for (RagSim.Body b : bodies) {
            b.v.add(out.x, up, out.z);
            b.w.add(rnd.nextGaussian() * 2.5 * f, rnd.nextGaussian() * 2.5 * f, rnd.nextGaussian() * 2.5 * f);
        }
        sim.wake();
    }

    // ------------------------------------------------------------------------------------------------ putting it back

    /** A part's fields as they were before the body posed them (part {@code i} of {@code t}), to be put back once it is drawn. */
    interface Saver {
        void save(ModelTree t, int i);
    }

    private final Map<ModelTree, Xform[]> scratch = new IdentityHashMap<>();
    private Xform[] now = new Xform[0];

    /**
     * Poses a model's parts where the pieces are ({@code pt} of the way through this tick): the model's draw frame is
     * {@code frame} (from the mob's place now; {@code dx dy dz} is the origin less that place).
     */
    void pose(ModelTree t, Xform frame, boolean young, double dx, double dy, double dz, float pt, Saver saver) {
        if (now.length < bodies.size()) now = ModelTree.frames(bodies.size());
        for (int b = 0; b < bodies.size(); b++) {
            RagSim.Body body = bodies.get(b);
            Xform x = now[b];
            body.q0.nlerp(body.q1, pt, x.r);
            x.t.set(body.x0).lerp(body.x1, pt).add(dx, dy, dz);
            x.s = 1.0;
        }
        Xform[] wn = scratch.computeIfAbsent(t, k -> ModelTree.frames(k.size()));
        if (own.length < t.size()) own = new double[t.size()];
        Xform up = new Xform(), local = new Xform();
        Vector3d e = new Vector3d();
        float[] f = fields;
        ModelTree.PartIo io = t.io;
        for (int i = 0; i < t.size(); i++) {
            if (t.parent[i] < 0) t.top(i, frame, young, up);
            else {
                int q = t.parent[i];
                up.set(wn[q]);
                // a part that draws its children at the size it was drawn in, not its own (Citadel's)
                if (io != ModelTree.VANILLA && !io.passes(t.node[q])) up.s /= own[q];
            }
            Object p = t.node[i];
            Bind bd = binds.get(t.path[i]);
            if (bd != null) {
                wn[i].mul(now[bd.body], bd.o);
                local.invert(up).mul(local, wn[i]);
                if (local.finite()) {
                    saver.save(t, i);
                    Xform.eulerZYX(local.r, e);
                    float sc = (float) local.s;
                    f[0] = (float) (local.t.x * 16.0);
                    f[1] = (float) (local.t.y * 16.0);
                    f[2] = (float) (local.t.z * 16.0);
                    f[3] = (float) e.x;
                    f[4] = (float) e.y;
                    f[5] = (float) e.z;
                    f[6] = sc;
                    f[7] = sc;
                    f[8] = sc;
                    io.set(p, f, 0, true);
                    own[i] = Math.abs(local.s) > 1.0E-4 ? local.s : 1.0E-4;
                    continue;
                }
            }
            io.get(p, f, 0);
            local.part(f[0], f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8]);
            own[i] = ModelTree.ownScale(f, 0);
            wn[i].mul(up, local);
        }
    }

    /** One part's fields, read or to be set, while posing. */
    private final float[] fields = new float[ModelTree.FIELDS];
    /** Each part's own size as posed (for children drawn at the size their parent was drawn in). */
    private double[] own = new double[0];

    /** Where piece {@code b} is drawn now (origin-relative), into {@code out}. */
    Vector3d at(int b, float pt, Vector3d out) {
        RagSim.Body body = bodies.get(b);
        return out.set(body.x0).lerp(body.x1, pt);
    }
}
