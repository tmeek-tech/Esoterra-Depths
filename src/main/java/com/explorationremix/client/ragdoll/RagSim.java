package com.explorationremix.client.ragdoll;

import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;

/**
 * The physics of one fallen body (0.32.x, Taran's "ragdoll physics for when you kill a monster"): a handful of rigid
 * boxes (a mob's head, chest, arms and legs, each with its own cubes) joined where the model's parts meet, falling,
 * tumbling and coming to rest on the blocks round it.
 * <p>
 * It is extended position-based dynamics (XPBD, Müller et al. 2020) with many small substeps and one pass of the
 * constraints in each: a joint holds its two pieces together at one point (a ball joint) and lets the child piece turn
 * only as far as a body can (a cone for the swing, a range for the twist, both measured from the model's own rest pose
 * where it has one); a piece's sample points (a grid over its faces) are pushed out of any block's collision boxes they
 * have sunk into, by the shortest way out that does not lead into another block, with friction that holds a piece still
 * on the ground (static) or drags it (dynamic); pieces that are not joined push each other apart the same way. A body
 * that has stopped moving sleeps until something wakes it.
 * <p>
 * Plain numbers only (JOML), in blocks and seconds, in coordinates relative to where the mob died, so it can be tested
 * without the game (the game hands it the blocks through {@link World}).
 */
public final class RagSim {
    /** Gravity as the game has it: 0.08 blocks a tick, every tick. */
    public static final double GRAVITY = 32.0;
    /** Substeps in a tick (20 a second): small steps keep the joints tight and the pieces out of the rock. */
    public static final int SUBSTEPS = 16;
    /** A body sleeps once every piece has moved slower than this (blocks a second, at its edge) for {@link #SLEEP_TICKS}. */
    static final double SLEEP_SPEED = 0.25;
    static final int SLEEP_TICKS = 12;
    /** How far a piece's sample points lie apart on its faces, at most (blocks). */
    static final double POINT_SPACING = 0.2;
    static final int MAX_CELLS = 6;
    /**
     * Air drag on the pieces each tick: the game's own for a mob in the air (0.91 across, 0.98 up and down, so a body
     * knocked back flies as far as a living mob would), and on their spin.
     */
    static final double AIR_DRAG = 0.91, AIR_DRAG_UP = 0.98, SPIN_DRAG = 0.96;
    /** In water a body sinks slowly and turns slowly; lava holds it a little more. */
    static final double WATER_GRAVITY = 0.18, WATER_DRAG = 0.8, WATER_SPIN_DRAG = 0.78;

    /** What the body lies in: the blocks' collision boxes and the fluids, in the body's own coordinates. */
    public interface World {
        /** Hands {@code sink} every solid box that overlaps the given box (body coordinates). */
        void boxes(double x0, double y0, double z0, double x1, double y1, double z1, BoxSink sink);

        /** 0 nothing, 1 water, 2 lava, at a point (body coordinates). */
        int fluid(double x, double y, double z);

        /** Where the top of the water a point is in lies (its height, body coordinates), or NaN if it is in none. */
        default double surface(double x, double y, double z) { return Double.NaN; }
    }

    public interface BoxSink {
        void box(double x0, double y0, double z0, double x1, double y1, double z1);
    }

    /** Something that moves through the body and pushes its pieces aside (a player or a mob walking into it). */
    public static final class Pusher {
        /** Its box at the start of the tick and at the end (body coordinates). */
        public final double[] from = new double[6], to = new double[6];
    }

    // ------------------------------------------------------------------------------------------------ pieces

    /** One rigid piece: its shape in its own frame (origin at its centre of mass), its mass and its motion. */
    public static final class Body {
        /** Its boxes (x0 y0 z0 x1 y1 z1 each), in its own frame. */
        final List<double[]> boxes = new ArrayList<>();
        /** Points on its faces that touch the world (x y z each), in its own frame. */
        double[] points = new double[0];
        double mass = 1.0, invMass = 1.0;
        /** Inverse inertia about its own axes. */
        final Vector3d invI = new Vector3d(1, 1, 1);
        /** Reach from its centre to its farthest corner. */
        double radius;
        /**
         * How far from its middle anything it carries reaches (its boxes, and parts riding it that touch nothing: a
         * Mossback's ferns, a mantis's feelers): the rock is gathered that far round it, to press those onto it.
         */
        double reach;
        /** The top of the highest block gathered round it (nothing above it can lie in the rock). */
        double nearTop = -Double.MAX_VALUE;
        /** How it slides and bounces. */
        /** A piece's grip on the rock as ever. */
        static final double FRICTION = 0.75;
        public double friction = FRICTION, restitution = 0.08;
        /** Air drag of its own each tick, on top of the game's (1 none): a ghast's gas bag drifting down. */
        public double drag = 1.0;
        /**
         * How far its sample points lie apart at most, and how many cells along a side at most: coarser for the big
         * plates of a giant Skein, thirty blocks of it, so it costs no more than a few zombies.
         */
        public double spacing = POINT_SPACING;
        public int maxCells = MAX_CELLS;

        public final Vector3d x = new Vector3d(), v = new Vector3d(), w = new Vector3d();
        public final Quaterniond q = new Quaterniond();
        /** Where it was at the end of the last tick and of this one, for drawing between ticks. */
        public final Vector3d x0 = new Vector3d(), x1 = new Vector3d();
        public final Quaterniond q0 = new Quaterniond(), q1 = new Quaterniond();

        // substep scratch
        final Vector3d px = new Vector3d();
        final Quaterniond pq = new Quaterniond();
        int fluid;
        /** For a body that floats: the top of the water it is in (NaN if none), and how far it reaches up and down from its middle. */
        double surface = Double.NaN, halfY;
        /** The blocks' boxes near it this tick (indices into the body's list). */
        int[] near = new int[8];
        int nearCount;
        /** The fastest it struck the ground this tick (blocks a second along the push), and where. */
        double impact;
        final Vector3d impactAt = new Vector3d();
        /** On the ground (any point touched rock) this tick. */
        boolean grounded;

        /** Adds a box to its shape (its own frame). */
        public void box(double x0, double y0, double z0, double x1, double y1, double z1) {
            boxes.add(new double[]{x0, y0, z0, x1, y1, z1});
        }

        /**
         * Its mass from its boxes' volumes (scaled by {@code density}), its inertia as one solid box over all of them,
         * and its sample points: a grid over each box's faces.
         */
        public void finish(double density, double minMass) {
            double vol = 0.0;
            double lx = Double.MAX_VALUE, ly = Double.MAX_VALUE, lz = Double.MAX_VALUE, hx = -Double.MAX_VALUE, hy = -Double.MAX_VALUE, hz = -Double.MAX_VALUE;
            for (double[] b : boxes) {
                vol += (b[3] - b[0]) * (b[4] - b[1]) * (b[5] - b[2]);
                lx = Math.min(lx, b[0]); ly = Math.min(ly, b[1]); lz = Math.min(lz, b[2]);
                hx = Math.max(hx, b[3]); hy = Math.max(hy, b[4]); hz = Math.max(hz, b[5]);
            }
            mass = Math.max(minMass, vol * density);
            invMass = 1.0 / mass;
            double dx = Math.max(0.05, hx - lx), dy = Math.max(0.05, hy - ly), dz = Math.max(0.05, hz - lz);
            // as one solid box (and never thinner than a pixel or so about any axis, which would let it spin wildly)
            double ix = mass / 12.0 * (dy * dy + dz * dz), iy = mass / 12.0 * (dx * dx + dz * dz), iz = mass / 12.0 * (dx * dx + dy * dy);
            double floor = mass / 12.0 * 0.02;
            invI.set(1.0 / Math.max(ix, floor), 1.0 / Math.max(iy, floor), 1.0 / Math.max(iz, floor));
            radius = 0.0;
            List<double[]> pts = new ArrayList<>();
            for (double[] b : boxes) {
                for (int c = 0; c < 8; c++) {
                    double cx = (c & 1) == 0 ? b[0] : b[3], cy = (c & 2) == 0 ? b[1] : b[4], cz = (c & 4) == 0 ? b[2] : b[5];
                    radius = Math.max(radius, Math.sqrt(cx * cx + cy * cy + cz * cz));
                }
                grid(b, pts, spacing, maxCells);
            }
            reach = radius;
            points = new double[pts.size() * 3];
            for (int i = 0; i < pts.size(); i++) {
                double[] p = pts.get(i);
                points[i * 3] = p[0];
                points[i * 3 + 1] = p[1];
                points[i * 3 + 2] = p[2];
            }
        }

        /** The points of a lattice over the box that lie on its faces. */
        private static void grid(double[] b, List<double[]> out, double spacing, int most) {
            int nx = cells(b[3] - b[0], spacing, most), ny = cells(b[4] - b[1], spacing, most), nz = cells(b[5] - b[2], spacing, most);
            for (int i = 0; i <= nx; i++)
                for (int j = 0; j <= ny; j++)
                    for (int k = 0; k <= nz; k++) {
                        boolean face = i == 0 || i == nx || j == 0 || j == ny || k == 0 || k == nz;
                        if (!face) continue;
                        out.add(new double[]{b[0] + (b[3] - b[0]) * i / nx, b[1] + (b[4] - b[1]) * j / ny, b[2] + (b[5] - b[2]) * k / nz});
                    }
        }

        /** Cells along a side: no wider than the spacing, but never more than a handful (a ghast's body is four blocks across). */
        private static int cells(double len, double spacing, int most) { return Math.max(1, Math.min(most, (int) Math.ceil(len / spacing - 1.0E-6))); }

        /** Where a point of its own frame is in the world now. */
        public Vector3d toWorld(double lx, double ly, double lz, Vector3d out) {
            return q.transform(out.set(lx, ly, lz)).add(x);
        }

        /** Its world box (about its sphere). */
        void bounds(double[] out, double grow) {
            double r = Math.max(radius, reach) + grow;
            out[0] = x.x - r; out[1] = x.y - r; out[2] = x.z - r;
            out[3] = x.x + r; out[4] = x.y + r; out[5] = x.z + r;
        }

        /**
         * Its turn about any axis made no less than {@code share} of its turn about its hardest one: a long thin piece (a
         * stilt) spins so easily about its own length that the rock's push and drag at its corners set it twitching.
         */
        void evenInertia(double share) {
            double ix = 1.0 / invI.x, iy = 1.0 / invI.y, iz = 1.0 / invI.z, least = Math.max(ix, Math.max(iy, iz)) * share;
            invI.set(1.0 / Math.max(ix, least), 1.0 / Math.max(iy, least), 1.0 / Math.max(iz, least));
        }

        /** Applies {@code I^-1 u} (world) into {@code out}, and hands it back. */
        Vector3d invInertia(Vector3d u, Vector3d out) {
            q.transformInverse(out.set(u));
            out.mul(invI);
            return q.transform(out);
        }

        public double speed() { return v.length() + w.length() * radius; }
    }

    // ------------------------------------------------------------------------------------------------ joints

    /** Two pieces held together at one point, and how far the child may turn from its rest against the parent. */
    public static final class Joint {
        public final Body a, b;
        /** The point they meet at, in each one's own frame. */
        final Vector3d ra = new Vector3d(), rb = new Vector3d();
        /** The joint's frame in each one's own frame (x along the child's bone, z towards the front). */
        final Quaterniond ja = new Quaterniond(), jb = new Quaterniond();
        /** Swing about the joint's y and z axes, and twist about its x (radians). */
        public double yMin = -1, yMax = 1, zMin = -1, zMax = 1, twistMin = -0.5, twistMax = 0.5;
        public boolean limited = true;
        /** Comes apart (a skeleton's bones). */
        public boolean breakable, broken;
        /** A pull towards a rest of its own (relative turn of b's joint frame in a's), and how hard: the share of the way it comes in a tick (0 none). */
        final Quaterniond driveTo = new Quaterniond();
        public double drive;
        /** How quickly the two pieces' spin is evened out (a body's own stiffness), per second. */
        public double damping = 5.0;

        public Joint(Body a, Body b) {
            this.a = a;
            this.b = b;
        }

        /** The point they meet at (body coordinates), and the joint's frame in the world (both pieces as they are now). */
        public Joint at(Vector3d anchor, Quaterniond frame) {
            a.q.transformInverse(ra.set(anchor).sub(a.x));
            b.q.transformInverse(rb.set(anchor).sub(b.x));
            a.q.conjugate(new Quaterniond()).mul(frame, ja);
            b.q.conjugate(new Quaterniond()).mul(frame, jb);
            return this;
        }

        /**
         * The joint's frame in each piece's own frame given apart: for limits measured from a rest pose the pieces are not
         * in now (each frame is the world frame as it would be with both pieces at their rest).
         */
        public Joint frames(Quaterniond inA, Quaterniond inB) {
            ja.set(inA);
            jb.set(inB);
            return this;
        }

        public Joint swing(double yMin, double yMax, double zMin, double zMax) {
            this.yMin = yMin; this.yMax = yMax; this.zMin = zMin; this.zMax = zMax;
            return this;
        }

        public Joint twist(double min, double max) {
            this.twistMin = min; this.twistMax = max;
            return this;
        }

        /** Pulls b towards its turn now against a (a body's tone at the moment of death), {@code stiff} of the way a tick. */
        public void holdNow(double stiff) {
            relative(driveTo);
            drive = stiff;
        }

        /** The turn of b's joint frame in a's, now. */
        Quaterniond relative(Quaterniond out) {
            Quaterniond fa = a.q.mul(ja, new Quaterniond());
            return fa.conjugate().mul(b.q.mul(jb, new Quaterniond()), out);
        }

        /** How far it is turned now: swing about y and z, and twist (radians). */
        public double[] bend() {
            return swingTwist(relative(new Quaterniond()), new double[3]);
        }

        /**
         * Widens its reach to take in the way it is turned now, and {@code margin} more (radians), so that a body that
         * died in a pose past its usual reach does not snap back into it.
         */
        public void fit(double margin) {
            double[] st = bend();
            double ry = st[0], rz = st[1], tw = st[2];
            double ly = ry >= 0.0 ? yMax : -yMin, lz = rz >= 0.0 ? zMax : -zMin;
            ly = Math.max(ly, 1.0E-3);
            lz = Math.max(lz, 1.0E-3);
            double e = (ry / ly) * (ry / ly) + (rz / lz) * (rz / lz);
            if (e > 1.0) {
                double k = Math.sqrt(e);
                if (ry >= 0.0) yMax = yMax * k + margin; else yMin = yMin * k - margin;
                if (rz >= 0.0) zMax = zMax * k + margin; else zMin = zMin * k - margin;
            }
            if (tw < twistMin) twistMin = tw - margin;
            if (tw > twistMax) twistMax = tw + margin;
        }
    }

    /**
     * A joint's turn taken apart: the twist about its x axis (along the bone) and the swing that is left, as a turn
     * about y and z (radians). Into {@code out} (y, z, twist).
     */
    static double[] swingTwist(Quaterniond rel, double[] out) {
        double tw = Math.sqrt(rel.w * rel.w + rel.x * rel.x);
        Quaterniond twist = new Quaterniond();
        if (tw < 1.0E-9) twist.identity();
        else twist.set(rel.x / tw, 0, 0, rel.w / tw);
        Quaterniond swing = rel.mul(twist.conjugate(new Quaterniond()), new Quaterniond());
        double sv = Math.sqrt(swing.y * swing.y + swing.z * swing.z);
        double sAngle = 2.0 * Math.atan2(sv, Math.abs(swing.w));
        double sign = swing.w < 0.0 ? -1.0 : 1.0;
        out[0] = sv < 1.0E-12 ? 0.0 : sAngle * sign * swing.y / sv;
        out[1] = sv < 1.0E-12 ? 0.0 : sAngle * sign * swing.z / sv;
        double tAngle = 2.0 * Math.atan2(twist.x, twist.w);
        if (tAngle > Math.PI) tAngle -= 2.0 * Math.PI;
        if (tAngle < -Math.PI) tAngle += 2.0 * Math.PI;
        out[2] = tAngle;
        return out;
    }

    // ------------------------------------------------------------------------------------------------ the body

    public final List<Body> bodies = new ArrayList<>();
    public final List<Joint> joints = new ArrayList<>();
    /** Pairs of pieces that may not pass through each other (by index), found once the joints are made. */
    private int[] pairs = new int[0];
    /** Something pushing through it this tick. */
    public final List<Pusher> pushers = new ArrayList<>();
    /**
     * The whole body rolled so that the root's {@link #rootUp} (its own frame) points along {@link #rootUpWant} (the
     * world), {@link #rootTurnDrive} of the way a tick (0 none), over about {@link #rootRollAxis} (its own frame) when it
     * has the whole way to go: a spider rolling onto its back.
     */
    public final Vector3d rootUp = new Vector3d(0, 1, 0), rootUpWant = new Vector3d(0, -1, 0), rootRollAxis = new Vector3d(0, 0, 1);
    public double rootTurnDrive;
    public Body root;
    /**
     * Every piece rolled on its own about its own {@link #pieceAxis} until its {@link #pieceUp} (both its own frame)
     * points down, {@link #pieceRoll} of the way a tick (0 none), all the same way round ({@link #pieceRollSign}): a
     * Skein's plates turning over one by one down its length as it dies, as it did before it fell limp.
     */
    public final Vector3d pieceUp = new Vector3d(0, 1, 0), pieceAxis = new Vector3d(0, 0, 1);
    public double pieceRoll, pieceRollSign = 1.0;
    /** Gravity as a share of the game's (a ghast drifts down). */
    public double gravity = 1.0;
    /**
     * How fast a piece lying on the rock stops turning (radians a second, each second): the rock's grip on a long thin
     * stilt that would otherwise go on rolling about its own length like a pencil (0 none).
     */
    public double groundSpinStop;
    /**
     * How fast the swing at a joint dies away on its own, however slow (radians a second, each second): a dead creature's
     * stiffening joints, so a leg hanging free does not sway on like a pendulum (0 none).
     */
    public double jointStop;
    /**
     * How a body that floats is held up in water, as a share of gravity when it is all under (0: it sinks, as most do);
     * it comes to rest as far under as that takes, a dead fish with its belly just out of the water.
     */
    public double floats;

    public boolean asleep;
    private int still;
    /**
     * As it fell asleep: which pieces lay on a block (the rest lay on its other pieces, or stood off the floor held by
     * its joints: a dead spider's curled legs), and the fluid each was in. Only a change to these wakes it.
     */
    private boolean[] laidOn = new boolean[0];
    private int[] laidIn = new int[0];
    /** Ticks it has been simulated. */
    public int age;
    /** The hardest landing this tick (blocks a second) and where, for a thud. */
    public double impact;
    public final Vector3d impactAt = new Vector3d();

    // the blocks near it this tick
    private final List<double[]> world = new ArrayList<>();
    /** A body spread wider than this (blocks) gathers the blocks piece by piece rather than in one sweep. */
    static final double WIDE = 14.0;
    private final double[] region = new double[6], bb = new double[6];

    public Body body() {
        Body b = new Body();
        bodies.add(b);
        return b;
    }

    public Joint join(Body a, Body b) {
        Joint j = new Joint(a, b);
        joints.add(j);
        return j;
    }

    /**
     * Finds the pairs of pieces that must not pass through each other: any two not joined, that do not already overlap
     * (the legs of a humanoid touch at the hips; leave those be).
     */
    public void pair() {
        List<int[]> l = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++)
            for (int j = i + 1; j < bodies.size(); j++) {
                Body a = bodies.get(i), b = bodies.get(j);
                if (joined(a, b) || overlap(a, b) || nextButOne(a, b)) continue;
                if (apart != null && apart.test(a, b)) continue;
                l.add(new int[]{i, j});
            }
        pairs = new int[l.size() * 2];
        for (int i = 0; i < l.size(); i++) {
            pairs[i * 2] = l.get(i)[0];
            pairs[i * 2 + 1] = l.get(i)[1];
        }
    }

    /** Pairs of pieces that are let pass through each other (a spider's legs, which fold in over each other). */
    @javax.annotation.Nullable
    public java.util.function.BiPredicate<Body, Body> apart;

    /**
     * Whether two pieces are joined through one other (a tail's first piece and its third, a body and its tail's
     * second): such a pair, turned as far as their joints let them, would be pressed into each other with nowhere to go.
     */
    private boolean nextButOne(Body a, Body b) {
        for (Joint j : joints) {
            if (j.broken) continue;
            Body mid = j.a == a ? j.b : j.b == a ? j.a : null;
            if (mid != null && mid != b && joined(mid, b)) return true;
        }
        return false;
    }

    private boolean joined(Body a, Body b) {
        for (Joint j : joints) if (!j.broken && ((j.a == a && j.b == b) || (j.a == b && j.b == a))) return true;
        return false;
    }

    /** Whether any point of either lies inside the other (shrunk a little). */
    private boolean overlap(Body a, Body b) {
        Vector3d p = new Vector3d(), l = new Vector3d();
        for (int pass = 0; pass < 2; pass++) {
            Body s = pass == 0 ? a : b, o = pass == 0 ? b : a;
            for (int i = 0; i < s.points.length; i += 3) {
                s.toWorld(s.points[i], s.points[i + 1], s.points[i + 2], p);
                o.q.transformInverse(l.set(p).sub(o.x));
                for (double[] bx : o.boxes) if (inside(bx, l.x, l.y, l.z, SELF_MARGIN)) return true;
            }
        }
        return false;
    }

    /** Pieces come apart: every breakable joint lets go, and the pairs are found again. */
    public void breakJoints() {
        boolean any = false;
        for (Joint j : joints)
            if (j.breakable && !j.broken) {
                j.broken = true;
                any = true;
            }
        if (any) pair();
    }

    /** A push on a piece at a point (world velocity change it would give a free point there, in blocks a second). */
    public void kick(Body b, Vector3d at, Vector3d dv) {
        Vector3d r = new Vector3d(at).sub(b.x);
        double len = dv.length();
        if (len < 1.0E-9) return;
        Vector3d n = new Vector3d(dv).div(len);
        double w = generalized(b, r, n);
        Vector3d p = new Vector3d(n).mul(len / w);
        b.v.fma(b.invMass, p);
        Vector3d t = r.cross(p, new Vector3d());
        b.invInertia(t, t);
        b.w.add(t);
        wake();
    }

    public void wake() {
        asleep = false;
        still = 0;
    }

    /**
     * Lifts the whole body out of the ground it was drawn into as it died (a squid's tentacles hang below its feet, a
     * sitting cat's tail lies in the floor), by as much as its deepest point lies under a block's top, if that is no more
     * than {@code most}: moved there, not thrown (the rock would otherwise fling it out). False if some of it lies
     * deeper in the rock than that.
     */
    public boolean lift(World w, double most) {
        gather(w);
        Vector3d p = new Vector3d();
        double[] out = new double[4];
        double up = 0.0, deepest = 0.0;
        for (Body b : bodies)
            for (int i = 0; i < b.points.length; i += 3) {
                b.toWorld(b.points[i], b.points[i + 1], b.points[i + 2], p);
                if (!exit(b, p.x, p.y, p.z, out)) continue;
                // straight up through the blocks over it to the air
                double y = p.y;
                for (int guard = 0; guard < 8; guard++) {
                    boolean in = false;
                    for (int k = 0; k < b.nearCount; k++) {
                        double[] o = world.get(b.near[k]);
                        if (inside(o, p.x, y, p.z, 0.0)) {
                            y = o[4] + 1.0E-5;
                            in = true;
                        }
                    }
                    if (!in) break;
                }
                up = Math.max(up, y - p.y);
                deepest = Math.max(deepest, Math.min(out[3], y - p.y));
            }
        // deep in the rock (it died in a wall): the rock would fling it out
        if (deepest > most || up > most) return false;
        if (up > 1.0E-4) for (Body b : bodies) b.x.y += up + 1.0E-3;
        return true;
    }

    /**
     * As {@link #lift}, but piece by piece, each by as much as it lies in the rock (no more than {@code most}): a body so
     * long that it lay along rock that rises and falls under it (a giant Skein on a rift's terraces). Its joints pull
     * the pieces back together.
     */
    public void liftEach(World w, double most) {
        gather(w);
        Vector3d p = new Vector3d();
        double[] out = new double[4];
        for (Body b : bodies) {
            double up = 0.0;
            for (int i = 0; i < b.points.length; i += 3) {
                b.toWorld(b.points[i], b.points[i + 1], b.points[i + 2], p);
                if (!exit(b, p.x, p.y, p.z, out)) continue;
                double y = p.y;
                for (int guard = 0; guard < 8; guard++) {
                    boolean in = false;
                    for (int k = 0; k < b.nearCount; k++) {
                        double[] o = world.get(b.near[k]);
                        if (inside(o, p.x, y, p.z, 0.0)) {
                            y = o[4] + 1.0E-5;
                            in = true;
                        }
                    }
                    if (!in) break;
                }
                up = Math.max(up, y - p.y);
            }
            if (up > 1.0E-4 && up <= most) b.x.y += up + 1.0E-3;
        }
    }

    /**
     * Puts it to sleep where it lies now, as if it had come to rest there (a player's body laid as it was told it lies):
     * still, and woken as any sleeping body is, by a block going from under it, water coming or going, or a push.
     */
    public void sleepNow(World w) {
        gather(w);
        asleep = true;
        still = SLEEP_TICKS;
        laidOn = new boolean[bodies.size()];
        laidIn = new int[bodies.size()];
        for (int i = 0; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            b.v.zero();
            b.w.zero();
            b.fluid = w.fluid(b.x.x, b.x.y, b.x.z);
            laidOn[i] = onBlock(b);
            laidIn[i] = b.fluid;
        }
        settleDrawing();
    }

    /** Marks where each piece is now as where it was at the end of the last tick too (nothing to draw between). */
    public void settleDrawing() {
        for (Body b : bodies) {
            b.x0.set(b.x);
            b.x1.set(b.x);
            b.q0.set(b.q);
            b.q1.set(b.q);
        }
    }

    // ------------------------------------------------------------------------------------------------ a tick

    /** One game tick (1/20 s). */
    public void tick(World w) {
        for (Body b : bodies) {
            b.x0.set(b.x1);
            b.q0.set(b.q1);
        }
        age++;
        impact = 0.0;
        if (asleep) {
            if (age % 20 == 0 && !supported(w)) wake();
            if (asleep) {
                for (Body b : bodies) {
                    b.x1.set(b.x);
                    b.q1.set(b.q);
                }
                return;
            }
        }
        gather(w);
        double h = 0.05 / SUBSTEPS;
        for (int s = 0; s < SUBSTEPS; s++) {
            substep(h, (s + 1.0) / SUBSTEPS);
        }
        // how far any piece has got over the tick (blocks a second at its edge): a piece trembling in place has got nowhere
        double fastest = 0.0;
        for (Body b : bodies) {
            fastest = Math.max(fastest, edgeMoved(b) * 20.0);
            if (b.impact > impact) {
                impact = b.impact;
                impactAt.set(b.impactAt);
            }
            b.x1.set(b.x);
            b.q1.set(b.q);
        }
        if (fastest < SLEEP_SPEED && pushers.isEmpty()) {
            if (++still >= SLEEP_TICKS) {
                asleep = true;
                laidOn = new boolean[bodies.size()];
                laidIn = new int[bodies.size()];
                for (int i = 0; i < bodies.size(); i++) {
                    Body b = bodies.get(i);
                    b.v.zero();
                    b.w.zero();
                    laidOn[i] = onBlock(b);
                    laidIn[i] = b.fluid;
                }
            }
        } else {
            still = 0;
        }
    }

    /**
     * How far the corner of its boxes that has moved most has got since the tick began (blocks): a long thin stilt
     * rolling a little about its own length has barely moved, for all its length.
     */
    private double edgeMoved(Body b) {
        if (b.boxes.isEmpty()) return b.x.distance(b.x1) + angle(b.q1, b.q) * b.radius;
        double most = 0.0;
        for (double[] o : b.boxes)
            for (int c = 0; c < 8; c++) {
                g1.set((c & 1) == 0 ? o[0] : o[3], (c & 2) == 0 ? o[1] : o[4], (c & 4) == 0 ? o[2] : o[5]);
                b.q.transform(g2.set(g1)).add(b.x);
                b.q1.transform(g1).add(b.x1);
                most = Math.max(most, g1.distanceSquared(g2));
            }
        return Math.sqrt(most);
    }

    /** The angle between two turns (radians). */
    static double angle(Quaterniond a, Quaterniond b) {
        double d = Math.abs(a.x * b.x + a.y * b.y + a.z * b.z + a.w * b.w);
        return 2.0 * Math.acos(Math.min(1.0, d));
    }

    /** The blocks near the body this tick, and each piece's share of them and the fluid it is in. */
    private void gather(World w) {
        double[] r = region;
        r[0] = r[1] = r[2] = Double.MAX_VALUE;
        r[3] = r[4] = r[5] = -Double.MAX_VALUE;
        for (Body b : bodies) {
            // as far as it could move this tick, and a little more for the way out of a block
            b.bounds(bb, 0.35 + b.v.length() * 0.05);
            for (int i = 0; i < 3; i++) {
                r[i] = Math.min(r[i], bb[i]);
                r[i + 3] = Math.max(r[i + 3], bb[i + 3]);
            }
        }
        world.clear();
        boolean wide = r[3] - r[0] > WIDE || r[4] - r[1] > WIDE || r[5] - r[2] > WIDE;
        if (!wide)
            w.boxes(r[0], r[1], r[2], r[3], r[4], r[5], (x0, y0, z0, x1, y1, z1) -> world.add(new double[]{x0, y0, z0, x1, y1, z1}));
        for (Body b : bodies) {
            b.bounds(bb, 0.35 + b.v.length() * 0.05);
            b.nearCount = 0;
            int from = 0;
            if (wide) {
                // a long body (a giant Skein lies thirty blocks long): each piece gathers the blocks round it alone
                from = world.size();
                w.boxes(bb[0], bb[1], bb[2], bb[3], bb[4], bb[5], (x0, y0, z0, x1, y1, z1) -> world.add(new double[]{x0, y0, z0, x1, y1, z1}));
            }
            b.nearTop = -Double.MAX_VALUE;
            for (int i = from; i < world.size(); i++) {
                double[] o = world.get(i);
                if (o[3] < bb[0] || o[0] > bb[3] || o[4] < bb[1] || o[1] > bb[4] || o[5] < bb[2] || o[2] > bb[5]) continue;
                if (b.nearCount == b.near.length) b.near = java.util.Arrays.copyOf(b.near, b.near.length * 2);
                b.near[b.nearCount++] = i;
                b.nearTop = Math.max(b.nearTop, o[4]);
            }
            b.fluid = w.fluid(b.x.x, b.x.y, b.x.z);
            if (floats > 0.0) {
                double hy = 0.0;
                for (double[] o : b.boxes)
                    for (int c = 0; c < 8; c++) {
                        double cx = (c & 1) == 0 ? o[0] : o[3], cy = (c & 2) == 0 ? o[1] : o[4], cz = (c & 4) == 0 ? o[2] : o[5];
                        hy = Math.max(hy, Math.abs(b.q.transform(g1.set(cx, cy, cz)).y));
                    }
                b.halfY = Math.max(0.03, hy);
                b.surface = w.surface(b.x.x, b.x.y - b.halfY, b.x.z);
            }
            b.impact = 0.0;
            b.grounded = false;
        }
    }

    /** How much of a body that floats is under water now (0 to 1), or -1 if it is in none or does not float. */
    private double under(Body b) {
        if (floats <= 0.0 || Double.isNaN(b.surface)) return -1.0;
        return Math.max(0.0, Math.min(1.0, (b.surface - b.x.y) / (2.0 * b.halfY) + 0.5));
    }

    /**
     * Whether it still lies as it fell asleep (checked now and then while it sleeps): each piece that lay on a block
     * still does (the block may have gone) and none has had water come or go round it. A piece that lay on another
     * piece, or stood off the floor held by its joints, is left out: it never lay on a block to lose.
     */
    private boolean supported(World w) {
        gather(w);
        for (int i = 0; i < bodies.size(); i++) {
            Body b = bodies.get(i);
            if (i >= laidOn.length) return false;
            if (b.fluid != laidIn[i]) return false;
            if (laidOn[i] && !onBlock(b) && !(under(b) > 0.0)) return false;
        }
        return true;
    }

    /** Whether a piece lies on a block (one of its points just over a block's box), from the blocks gathered near it. */
    private boolean onBlock(Body b) {
        Vector3d p = new Vector3d();
        for (int i = 0; i < b.points.length; i += 3) {
            b.toWorld(b.points[i], b.points[i + 1], b.points[i + 2], p);
            p.y -= 0.04;
            for (int k = 0; k < b.nearCount; k++) if (inside(world.get(b.near[k]), p.x, p.y, p.z, 0.0)) return true;
        }
        return false;
    }

    // scratch
    private final Vector3d t1 = new Vector3d(), t2 = new Vector3d(), t3 = new Vector3d(), t4 = new Vector3d(), t5 = new Vector3d();
    private final Quaterniond qa = new Quaterniond(), qb = new Quaterniond(), qc = new Quaterniond();
    private final List<Contact> contacts = new ArrayList<>();
    private int used;

    /** A point pushed out of the rock (or out of another piece) this substep, for the speed pass after. */
    private static final class Contact {
        Body b, o;
        final Vector3d rb = new Vector3d(), ro = new Vector3d(), n = new Vector3d();
        double depth, vnBefore, friction, restitution;
    }

    private Contact contact() {
        if (used == contacts.size()) contacts.add(new Contact());
        Contact c = contacts.get(used++);
        c.o = null;
        return c;
    }

    private void substep(double h, double frac) {
        // move
        for (Body b : bodies) {
            b.px.set(b.x);
            b.pq.set(b.q);
            double under = under(b);
            boolean wet = under >= 0.0 ? under > 0.0 : b.fluid != 0;
            // held up as much as it is under, if it floats; else sinking slowly in water (lava holds it a little more)
            double g = GRAVITY * gravity * (under >= 0.0 ? 1.0 - floats * under : wet ? (b.fluid == 2 ? WATER_GRAVITY * 0.7 : WATER_GRAVITY) : 1.0);
            b.v.y -= g * h;
            double drag = Math.pow(wet ? WATER_DRAG : AIR_DRAG, h * 20.0), spin = Math.pow(wet ? WATER_SPIN_DRAG : SPIN_DRAG, h * 20.0);
            b.v.mul(drag, wet ? drag : Math.pow(AIR_DRAG_UP, h * 20.0), drag);
            if (b.drag < 1.0 && !wet) {
                double own = Math.pow(b.drag, h * 20.0);
                b.v.mul(own);
                b.w.mul(own);
            }
            b.w.mul(spin);
            b.x.fma(h, b.v);
            integrate(b.q, b.w, h);
        }
        used = 0;
        // joints: held together, turned no further than a body can
        for (Joint j : joints) {
            if (j.broken) continue;
            anchor(j);
            if (j.limited) limit(j, h);
            if (j.drive > 0.0) drive(j);
        }
        if (rootTurnDrive > 0.0 && root != null) turnRoot();
        if (pieceRoll > 0.0) rollPieces();
        // pieces apart from each other, then out of the rock, so the rock has the last word
        selfContacts();
        for (Body b : bodies) worldContacts(b);
        for (Pusher p : pushers) push(p, frac);
        // and held together once more where a hard landing has pushed one piece well away from those joined to it
        // (the last little gap is left for the next substep, so a body at rest is not pulled into the rock)
        for (Joint j : joints) if (!j.broken) anchor(j, GAP_SLACK);
        // speeds from the moves
        for (Body b : bodies) {
            b.v.set(b.x).sub(b.px).div(h);
            Quaterniond dq = b.q.mul(b.pq.conjugate(qa), qa);
            b.w.set(dq.x, dq.y, dq.z).mul(2.0 / h);
            if (dq.w < 0.0) b.w.negate();
        }
        for (int i = 0; i < used; i++) contactSpeed(contacts.get(i), h);
        for (Joint j : joints) if (!j.broken) damp(j, h);
        if (groundSpinStop > 0.0) {
            double cut = groundSpinStop * h;
            for (Body b : bodies) {
                if (!b.grounded) continue;
                double wl = b.w.length();
                if (wl > 1.0E-9) b.w.mul(Math.max(0.0, wl - cut) / wl);
            }
        }
    }

    private static void integrate(Quaterniond q, Vector3d w, double h) {
        double hx = 0.5 * h * w.x, hy = 0.5 * h * w.y, hz = 0.5 * h * w.z;
        // q += 0.5 h [w, 0] q
        double nx = hx * q.w + hy * q.z - hz * q.y;
        double ny = hy * q.w + hz * q.x - hx * q.z;
        double nz = hz * q.w + hx * q.y - hy * q.x;
        double nw = -hx * q.x - hy * q.y - hz * q.z;
        q.set(q.x + nx, q.y + ny, q.z + nz, q.w + nw).normalize();
    }

    /** Turns {@code q} by the small world rotation {@code r} (radians about its direction). */
    private static void rotate(Quaterniond q, double rx, double ry, double rz) {
        double hx = 0.5 * rx, hy = 0.5 * ry, hz = 0.5 * rz;
        double nx = hx * q.w + hy * q.z - hz * q.y;
        double ny = hy * q.w + hz * q.x - hx * q.z;
        double nz = hz * q.w + hx * q.y - hy * q.x;
        double nw = -hx * q.x - hy * q.y - hz * q.z;
        q.set(q.x + nx, q.y + ny, q.z + nz, q.w + nw).normalize();
    }

    private final Vector3d g1 = new Vector3d(), g2 = new Vector3d();

    /** 1/m + (r x n) . I^-1 (r x n): how much the point at r gives along n. */
    private double generalized(Body b, Vector3d r, Vector3d n) {
        Vector3d rn = r.cross(n, g1);
        Vector3d ir = b.invInertia(rn, g2);
        return b.invMass + rn.dot(ir);
    }

    /** Moves a piece by a positional push {@code p} at world offset {@code r} from its centre. */
    private void shove(Body b, Vector3d r, Vector3d p, double sign) {
        b.x.fma(sign * b.invMass, p);
        Vector3d t = r.cross(p, t4).mul(sign);
        b.invInertia(t, t);
        rotate(b.q, t.x, t.y, t.z);
    }

    // ------------------------------------------------------------------------------------------------ joints

    /** The gap a joint is left after a substep's contacts (blocks): about a third of a pixel. */
    static final double GAP_SLACK = 0.02;

    private void anchor(Joint j) { anchor(j, 0.0); }

    /** Pulls a joint's two points together, all but {@code slack} of the way. */
    private void anchor(Joint j, double slack) {
        Body a = j.a, b = j.b;
        Vector3d ra = a.q.transform(t1.set(j.ra)), rb = b.q.transform(t2.set(j.rb));
        Vector3d d = t3.set(b.x).add(rb).sub(a.x).sub(ra);
        double c = d.length();
        if (c < 1.0E-7 || c <= slack) return;
        Vector3d n = d.div(c);
        double wa = generalized(a, ra, n), wb = generalized(b, rb, n);
        Vector3d p = n.mul((c - slack) / (wa + wb));
        shove(a, ra, p, 1.0);
        shove(b, rb, p, -1.0);
    }

    private final double[] bendScratch = new double[3];

    /** Turns b back inside its swing cone and twist range (measured in the joint's frame on a). */
    private void limit(Joint j, double h) {
        double[] st = swingTwist(j.relative(qb), bendScratch);
        double ry = st[0], rz = st[1], tAngle = st[2];
        // inside an ellipse whose half-axes are the limits on each side: if outside, back to its nearest point
        double ly = ry >= 0.0 ? j.yMax : -j.yMin, lz = rz >= 0.0 ? j.zMax : -j.zMin;
        ly = Math.max(ly, 1.0E-3);
        lz = Math.max(lz, 1.0E-3);
        double e = (ry / ly) * (ry / ly) + (rz / lz) * (rz / lz);
        boolean out = false;
        double ty = ry, tz = rz;
        if (e > 1.0) {
            nearestOnEllipse(ry, rz, ly, lz, ellipseScratch);
            ty = ellipseScratch[0];
            tz = ellipseScratch[1];
            out = true;
        }
        double tt = tAngle;
        if (tt < j.twistMin) { tt = j.twistMin; out = true; }
        if (tt > j.twistMax) { tt = j.twistMax; out = true; }
        if (!out) return;
        // where b would be, inside: (a's frame) * swing(ty, tz) * twist(tt) * (b's frame)^-1
        Quaterniond target = axisAngle(0.0, ty, tz, new Quaterniond()).mul(axisAngle(tt, 0.0, 0.0, new Quaterniond()));
        turnTowards(j, target, 1.0);
    }

    private final double[] ellipseScratch = new double[2];

    /**
     * The point of an ellipse (half-axes {@code a} along y, {@code b} along z) nearest a point (y, z) outside it, into
     * {@code out}: found by halving on the normal's parameter (the nearest point is a^2 y / (t + a^2), b^2 z / (t + b^2)
     * for the one t at which that lies on the ellipse).
     */
    static void nearestOnEllipse(double y, double z, double a, double b, double[] out) {
        double py = Math.abs(y), pz = Math.abs(z), a2 = a * a, b2 = b * b;
        double lo = 0.0, hi = Math.hypot(a * py, b * pz);
        for (int i = 0; i < 48; i++) {
            double t = 0.5 * (lo + hi);
            double u = a * py / (t + a2), v = b * pz / (t + b2);
            if (u * u + v * v > 1.0) lo = t;
            else hi = t;
        }
        double t = 0.5 * (lo + hi);
        out[0] = Math.copySign(a2 * py / (t + a2), y);
        out[1] = Math.copySign(b2 * pz / (t + b2), z);
    }

    /** A turn by the rotation vector (x, y, z) radians. */
    static Quaterniond axisAngle(double x, double y, double z, Quaterniond out) {
        double a = Math.sqrt(x * x + y * y + z * z);
        if (a < 1.0E-12) return out.identity();
        double s = Math.sin(a * 0.5) / a;
        return out.set(x * s, y * s, z * s, Math.cos(a * 0.5));
    }

    /** The most a joint is turned back into its reach in one substep (radians): a body flung far past it comes back over a few. */
    static final double MAX_TURN = 0.3;

    /**
     * Turns b (and a against it) so that b's joint frame comes {@code share} of the way to {@code target} in a's (1: all
     * the way, as far as {@link #MAX_TURN} allows).
     */
    private void turnTowards(Joint j, Quaterniond target, double share) {
        Body a = j.a, b = j.b;
        Quaterniond want = a.q.mul(j.ja, new Quaterniond()).mul(target).mul(j.jb.conjugate(new Quaterniond()));
        Quaterniond d = want.mul(b.q.conjugate(new Quaterniond()));
        if (d.w < 0.0) d.set(-d.x, -d.y, -d.z, -d.w);
        double sv = Math.sqrt(d.x * d.x + d.y * d.y + d.z * d.z);
        if (sv < 1.0E-9) return;
        double angle = Math.min(MAX_TURN, 2.0 * Math.atan2(sv, d.w) * share);
        Vector3d n = t1.set(d.x / sv, d.y / sv, d.z / sv);
        double wa = n.dot(a.invInertia(n, t2)), wb = n.dot(b.invInertia(n, t3));
        double lambda = angle / (wa + wb);
        Vector3d p = t2.set(n).mul(lambda);
        Vector3d ib = b.invInertia(p, t3);
        rotate(b.q, ib.x, ib.y, ib.z);
        Vector3d ia = a.invInertia(p, t3);
        rotate(a.q, -ia.x, -ia.y, -ia.z);
    }

    /** The share of the way a pull goes in a substep, for {@code perTick} of the way in a whole tick. */
    static double perSubstep(double perTick) {
        return 1.0 - Math.pow(1.0 - Math.min(0.999, Math.max(0.0, perTick)), 1.0 / SUBSTEPS);
    }

    /** A soft pull of b towards its drive's turn: {@code drive} of the way there in a tick, with nothing else acting. */
    private void drive(Joint j) {
        turnTowards(j, j.driveTo, perSubstep(j.drive));
    }

    /**
     * The whole body rolled a little towards the root's wanted up (a dying spider rolling over): every piece turned
     * together about their middle, so no joint is pulled apart and the ground pushes back as it would on a body rolling.
     */
    private void turnRoot() {
        Body b = root;
        Vector3d u = b.q.transform(t1.set(rootUp)).normalize();
        Vector3d want = t2.set(rootUpWant).normalize();
        double c = Math.max(-1.0, Math.min(1.0, u.dot(want)));
        double angle = Math.acos(c);
        if (angle < 1.0E-4) return;
        Vector3d axis = u.cross(want, t3);
        if (axis.length() < 0.3 && c < 0.0) {
            // the whole way over to go: about its own roll axis (whose sign is the side it rolls over)
            b.q.transform(axis.set(rootRollAxis));
            axis.fma(-axis.dot(u), u);
            if (axis.lengthSquared() < 1.0E-8) return;
        }
        axis.normalize();
        double step = Math.min(MAX_TURN, angle * perSubstep(rootTurnDrive));
        // about the body's middle, weighed by mass
        Vector3d mid = new Vector3d();
        double m = 0.0;
        for (Body o : bodies) {
            mid.fma(o.mass, o.x);
            m += o.mass;
        }
        mid.div(m);
        Quaterniond r = new Quaterniond().fromAxisAngleRad(axis.x, axis.y, axis.z, step);
        Vector3d off = new Vector3d();
        for (Body o : bodies) {
            r.transform(off.set(o.x).sub(mid));
            o.x.set(mid).add(off);
            r.mul(o.q, o.q);
            o.q.normalize();
        }
    }

    /**
     * Each piece rolled a little about its own long axis towards its back lying down (see {@link #pieceRoll}), about
     * its own middle: its joints pull it back together with its neighbours, which turn alike.
     */
    private void rollPieces() {
        double share = perSubstep(pieceRoll);
        for (Body b : bodies) {
            Vector3d axis = b.q.transform(t1.set(pieceAxis));
            double len = axis.length();
            if (len < 1.0E-9) continue;
            axis.div(len);
            Vector3d u = b.q.transform(t2.set(pieceUp));
            // the way down, seen across the axis, and how far round the up has to go to it (the chosen way when it lies
            // the whole way over)
            Vector3d down = t3.set(0, -1, 0).fma(axis.y, axis);
            if (down.lengthSquared() < 0.04) continue;
            down.normalize();
            u.fma(-u.dot(axis), axis);
            if (u.lengthSquared() < 1.0E-8) continue;
            u.normalize();
            double angle = Math.atan2(t4.set(u).cross(down).dot(axis), u.dot(down));
            if (Math.abs(angle) > 2.6) angle = pieceRollSign * Math.abs(angle);
            double step = Math.max(-MAX_TURN, Math.min(MAX_TURN, angle * share));
            if (Math.abs(step) < 1.0E-6) continue;
            rotate(b.q, axis.x * step, axis.y * step, axis.z * step);
        }
    }

    /** Evens out the spin of two joined pieces a little: a body's own stiffness, so it does not flail. */
    private void damp(Joint j, double h) {
        Body a = j.a, b = j.b;
        Vector3d dw = t1.set(b.w).sub(a.w);
        double len = dw.length();
        if (len < 1.0E-9) return;
        double k = Math.min(1.0, j.damping * h);
        Vector3d n = dw.div(len);
        double wa = n.dot(a.invInertia(n, t2)), wb = n.dot(b.invInertia(n, t3));
        // and a little stiffness that does not fade with the swing: a limb's last slow sway dies away, not on and on
        double p = Math.min(len, len * k + jointStop * h) / (wa + wb);
        Vector3d imp = t2.set(n).mul(p);
        a.w.add(a.invInertia(imp, t3));
        b.w.sub(b.invInertia(imp, t3));
    }

    // ------------------------------------------------------------------------------------------------ the rock

    /** Pushes each of a piece's points that has sunk into a block back out, and holds it there with friction. */
    private void worldContacts(Body b) {
        if (b.nearCount == 0) return;
        // only the points that could touch: the piece's sphere against each box first
        boolean any = false;
        for (int k = 0; k < b.nearCount && !any; k++) {
            double[] o = world.get(b.near[k]);
            double cx = clamp(b.x.x, o[0], o[3]), cy = clamp(b.x.y, o[1], o[4]), cz = clamp(b.x.z, o[2], o[5]);
            double dx = cx - b.x.x, dy = cy - b.x.y, dz = cz - b.x.z;
            if (dx * dx + dy * dy + dz * dz <= b.radius * b.radius) any = true;
        }
        if (!any) return;
        Vector3d p = t1, l = new Vector3d();
        double[] out = new double[4];
        for (int i = 0; i < b.points.length; i += 3) {
            l.set(b.points[i], b.points[i + 1], b.points[i + 2]);
            b.q.transform(p.set(l)).add(b.x);
            if (!exit(b, p.x, p.y, p.z, out)) continue;
            double depth = out[3];
            Vector3d n = new Vector3d(out[0], out[1], out[2]);
            Vector3d r = new Vector3d(p).sub(b.x);
            double vnBefore = n.dot(b.w.cross(r, new Vector3d()).add(b.v));
            double wn = generalized(b, r, n);
            double lambda = depth / wn;
            shove(b, r, new Vector3d(n).mul(lambda), 1.0);
            b.grounded = true;
            if (-vnBefore > b.impact) {
                b.impact = -vnBefore;
                b.impactAt.set(p);
            }
            // static friction: undo the slide of this point over the substep if the push was hard enough to hold it
            Vector3d now = b.q.transform(new Vector3d(l)).add(b.x), before = b.pq.transform(new Vector3d(l)).add(b.px);
            Vector3d dp = now.sub(before);
            dp.fma(-dp.dot(n), n);
            double slide = dp.length();
            if (slide > 1.0E-9) {
                Vector3d t = new Vector3d(dp).div(slide);
                Vector3d r2 = b.q.transform(new Vector3d(l));
                double wt = generalized(b, r2, t);
                if (slide / wt < b.friction * lambda) shove(b, r2, t.mul(-slide / wt), 1.0);
            }
            Contact c = contact();
            c.b = b;
            c.rb.set(l);
            c.n.set(n);
            c.depth = depth;
            c.vnBefore = vnBefore;
            c.friction = b.friction;
            c.restitution = b.restitution;
        }
    }

    /**
     * The shortest way out of the rock for a point inside it: through a face of a box it is in, to a spot that is in no
     * other box (so not into the next block of a floor). Fills (nx, ny, nz, depth); false if the point is in nothing.
     */
    private boolean exit(Body b, double x, double y, double z, double[] out) {
        double best = Double.MAX_VALUE;
        boolean in = false;
        for (int k = 0; k < b.nearCount; k++) {
            double[] o = world.get(b.near[k]);
            if (!inside(o, x, y, z, 0.0)) continue;
            in = true;
            for (int f = 0; f < 6; f++) {
                double d;
                double ex = x, ey = y, ez = z;
                switch (f) {
                    case 0 -> { d = o[4] - y; ey = o[4] + 1.0E-5; }   // up first: the usual way out
                    case 1 -> { d = x - o[0]; ex = o[0] - 1.0E-5; }
                    case 2 -> { d = o[3] - x; ex = o[3] + 1.0E-5; }
                    case 3 -> { d = z - o[2]; ez = o[2] - 1.0E-5; }
                    case 4 -> { d = o[5] - z; ez = o[5] + 1.0E-5; }
                    default -> { d = y - o[1]; ey = o[1] - 1.0E-5; }
                }
                if (d >= best) continue;
                boolean blocked = false;
                for (int m = 0; m < b.nearCount && !blocked; m++) {
                    if (m == k) continue;
                    if (inside(world.get(b.near[m]), ex, ey, ez, 0.0)) blocked = true;
                }
                if (blocked) continue;
                best = d;
                out[0] = f == 1 ? -1 : f == 2 ? 1 : 0;
                out[1] = f == 0 ? 1 : f == 5 ? -1 : 0;
                out[2] = f == 3 ? -1 : f == 4 ? 1 : 0;
            }
        }
        if (!in) return false;
        if (best == Double.MAX_VALUE) {
            // buried: straight up, a little at a time
            out[0] = 0; out[1] = 1; out[2] = 0;
            best = 0.02;
        }
        out[3] = best;
        return true;
    }

    private final double[] rockOut = new double[4];

    /**
     * Moves a point (the body's coordinates) that has come to lie in the rock gathered round piece {@code b} out onto
     * it, a hair clear, the shortest way that leads into no other block (as its own points are pushed out): a part
     * riding the piece that has no say in how it lies (a fern on a Mossback's back, a mantis's feeler, a spine laid
     * down round a Chimney Spider) pressed flat on the rock rather than drawn through it. Whether it moved.
     */
    boolean outOfRock(Body b, Vector3d p) {
        if (b.nearCount == 0 || p.y >= b.nearTop) return false;
        if (!exit(b, p.x, p.y, p.z, rockOut)) return false;
        double d = rockOut[3] + 0.004;
        p.add(rockOut[0] * d, rockOut[1] * d, rockOut[2] * d);
        return true;
    }

    static boolean inside(double[] o, double x, double y, double z, double margin) {
        return x > o[0] + margin && x < o[3] - margin && y > o[1] + margin && y < o[4] - margin && z > o[2] + margin && z < o[5] - margin;
    }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }

    /** After the moves: bounce (a little) and drag along the ground. */
    private void contactSpeed(Contact c, double h) {
        Body b = c.b;
        Vector3d r = b.q.transform(t1.set(c.rb));
        if (c.o != null) {
            selfSpeed(c, h);
            return;
        }
        Vector3d vp = b.w.cross(r, t2).add(b.v);
        double vn = c.n.dot(vp);
        Vector3d vt = t3.set(vp).fma(-vn, c.n);
        double vtl = vt.length();
        Vector3d dv = t4.zero();
        if (vtl > 1.0E-9) {
            // Coulomb: the drag takes off no more speed than the push out of the rock put on, times the friction
            double cut = Math.min(c.friction * 0.8 * c.depth / h, vtl);
            dv.fma(-cut / vtl, vt);
        }
        double e = -c.vnBefore > 2.0 * GRAVITY * h * 4.0 ? c.restitution : 0.0;
        double want = Math.max(-e * c.vnBefore, 0.0);
        dv.fma(want - vn, c.n);
        double len = dv.length();
        if (len < 1.0E-9) return;
        Vector3d n = t5.set(dv).div(len);
        double w = generalized(b, r, n);
        Vector3d p = new Vector3d(n).mul(len / w);
        b.v.fma(b.invMass, p);
        Vector3d tq = r.cross(p, new Vector3d());
        b.invInertia(tq, tq);
        b.w.add(tq);
    }

    // ------------------------------------------------------------------------------------------------ pieces against pieces

    static final double SELF_MARGIN = 0.012;

    private void selfContacts() {
        Vector3d p = new Vector3d(), l = new Vector3d();
        for (int i = 0; i < pairs.length; i += 2) {
            Body a = bodies.get(pairs[i]), b = bodies.get(pairs[i + 1]);
            double reach = a.radius + b.radius;
            if (a.x.distanceSquared(b.x) > reach * reach) continue;
            for (int pass = 0; pass < 2; pass++) {
                Body s = pass == 0 ? a : b, o = pass == 0 ? b : a;
                for (int k = 0; k < s.points.length; k += 3) {
                    s.toWorld(s.points[k], s.points[k + 1], s.points[k + 2], p);
                    if (p.distanceSquared(o.x) > o.radius * o.radius) continue;
                    o.q.transformInverse(l.set(p).sub(o.x));
                    for (double[] bx : o.boxes) {
                        if (!inside(bx, l.x, l.y, l.z, SELF_MARGIN)) continue;
                        // out through the nearest face of o's box
                        double best = Double.MAX_VALUE;
                        double nx = 0, ny = 0, nz = 0;
                        double[] ds = {l.x - bx[0], bx[3] - l.x, l.y - bx[1], bx[4] - l.y, l.z - bx[2], bx[5] - l.z};
                        for (int f = 0; f < 6; f++)
                            if (ds[f] < best) {
                                best = ds[f];
                                nx = f == 0 ? -1 : f == 1 ? 1 : 0;
                                ny = f == 2 ? -1 : f == 3 ? 1 : 0;
                                nz = f == 4 ? -1 : f == 5 ? 1 : 0;
                            }
                        Vector3d n = o.q.transform(new Vector3d(nx, ny, nz));
                        double depth = best - SELF_MARGIN;
                        if (depth <= 0.0) break;
                        Vector3d rs = new Vector3d(p).sub(s.x), ro = new Vector3d(p).sub(o.x);
                        double ws = generalized(s, rs, n), wo = generalized(o, ro, n);
                        double lambda = depth / (ws + wo);
                        Vector3d push = new Vector3d(n).mul(lambda);
                        shove(s, rs, push, 1.0);
                        shove(o, ro, push, -1.0);
                        Contact c = contact();
                        c.b = s;
                        c.o = o;
                        c.rb.set(rs);
                        c.ro.set(ro);
                        c.n.set(n);
                        c.depth = depth;
                        break;
                    }
                }
            }
        }
    }

    /** Two pieces pressed together: their speeds along the push evened out (no bounce), a little drag across it. */
    private void selfSpeed(Contact c, double h) {
        Body s = c.b, o = c.o;
        Vector3d vs = s.w.cross(c.rb, new Vector3d()).add(s.v), vo = o.w.cross(c.ro, new Vector3d()).add(o.v);
        Vector3d rel = vs.sub(vo);
        double vn = rel.dot(c.n);
        Vector3d dv = new Vector3d();
        if (vn < 0.0) dv.fma(-vn, c.n);
        Vector3d vt = new Vector3d(rel).fma(-vn, c.n);
        double vtl = vt.length();
        if (vtl > 1.0E-9) dv.fma(-Math.min(0.4 * c.depth / h, vtl) / vtl, vt);
        double len = dv.length();
        if (len < 1.0E-9) return;
        Vector3d n = new Vector3d(dv).div(len);
        double w = generalized(s, c.rb, n) + generalized(o, c.ro, n);
        Vector3d p = n.mul(len / w);
        s.v.fma(s.invMass, p);
        o.v.fma(-o.invMass, p);
        Vector3d tq = c.rb.cross(p, new Vector3d());
        s.w.add(s.invInertia(tq, tq));
        Vector3d to = c.ro.cross(p, new Vector3d());
        o.w.sub(o.invInertia(to, to));
    }

    // ------------------------------------------------------------------------------------------------ things walking through

    /** Pushes the pieces' points out of a walker's box, sideways only (a foot never presses a body into the floor). */
    private void push(Pusher ps, double frac) {
        double[] box = new double[6];
        for (int i = 0; i < 6; i++) box[i] = ps.from[i] + (ps.to[i] - ps.from[i]) * frac;
        double cx = (box[0] + box[3]) * 0.5, cz = (box[2] + box[5]) * 0.5;
        Vector3d p = new Vector3d();
        for (Body b : bodies) {
            double dx = clamp(b.x.x, box[0], box[3]) - b.x.x, dy = clamp(b.x.y, box[1], box[4]) - b.x.y, dz = clamp(b.x.z, box[2], box[5]) - b.x.z;
            if (dx * dx + dy * dy + dz * dz > b.radius * b.radius) continue;
            for (int i = 0; i < b.points.length; i += 3) {
                b.toWorld(b.points[i], b.points[i + 1], b.points[i + 2], p);
                if (!inside(box, p.x, p.y, p.z, 0.0)) continue;
                // out the nearer side, away from the walker's middle
                double ox = p.x - cx, oz = p.z - cz;
                double nx, nz, depth;
                if (Math.abs(ox) * (box[5] - box[2]) > Math.abs(oz) * (box[3] - box[0])) {
                    nx = Math.signum(ox);
                    nz = 0;
                    depth = nx > 0 ? box[3] - p.x : p.x - box[0];
                } else {
                    nx = 0;
                    nz = Math.signum(oz);
                    depth = nz > 0 ? box[5] - p.z : p.z - box[2];
                }
                if (nx == 0 && nz == 0) nx = 1;
                // a soft push: most of the way, so a walker wades through rather than shoving it all at once
                depth = Math.min(depth, 0.03) * 0.6;
                Vector3d n = new Vector3d(nx, 0, nz);
                Vector3d r = new Vector3d(p).sub(b.x);
                double w = generalized(b, r, n);
                shove(b, r, n.mul(depth / w), 1.0);
            }
        }
    }
}
