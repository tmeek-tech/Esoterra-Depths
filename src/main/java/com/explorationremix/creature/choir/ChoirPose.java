package com.explorationremix.creature.choir;

import com.explorationremix.creature.body.TwoBoneIk;
import org.joml.Matrix3d;
import org.joml.Vector3d;

/**
 * The Hollow Choir as drawn this frame (the remake, 0.26.3): its rig ({@link ChoirRig}) laid on its frame
 * ({@link ChoirFrame}) and its walking body ({@link ChoirBody}) part way through the tick.
 *
 * <p>The spine, neck, head, jaw and tail lie where the frame puts them. The ribs hang from the chest's sides in two
 * bones each, bowing out and curving in under the heart, and spring open like a cage door when it is cracked. The
 * pipes of the crest stand up off the back, leaning back as the act has them and shivering as it sings. Each leg
 * reaches from its hip to its foot (two-bone IK), its knee up and out to the side; a front leg that strikes reaches for
 * its blade's point instead.
 *
 * <p>Plain numbers and JOML: the game hands it light and takes its quads (client.model.ChoirModel).
 */
public final class ChoirPose {
    /** The packed light at a point of the world. */
    public interface Light {
        int at(double x, double y, double z);
    }

    /** Takes each corner of each quad, four to a quad (positions from the origin given to compute, in blocks). */
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, float glow);
    }

    /** What the moment adds: its age, its phase, how near it is to cracking, how long it has been dying. */
    public static final class Inputs {
        public double age;
        public int phase = 1;
        /** 0 to 1: how full its crack is; its heart shows brighter through the ribs as it fills. */
        public double crack;
        /** 0 to 1: how far through its death. */
        public double dying;
        /** A blow just landed on it (0 to 1, fading). */
        public double flinch;
    }

    /** Ribs: how far the upper bone bows out at rest and how far the lower curves back in under the heart (radians). */
    static final double RIB_OUT = 0.30, RIB_IN = -1.05, RIB_OPEN = 1.35;

    public final ChoirRig rig;
    private final ChoirSpec spec;
    public final ChoirFrame frame;
    private final ChoirActs.Pose pose = new ChoirActs.Pose();

    private final Matrix3d[] lin;
    private final Vector3d[] org;
    private final int[] partLight;
    private final float[] partGlow;
    private final float[] x, y, z, qx, qy, qz;
    private boolean ready;

    /** This frame, for checks: each leg's hip, knee and foot, and how far short of its foot it fell. */
    public final Vector3d[] hipAt = vectors(6), kneeAt = vectors(6), footAt = vectors(6);
    public final double[] reachMiss = new double[6];

    private final Vector3d t0 = new Vector3d(), t1 = new Vector3d(), t2 = new Vector3d(), t3 = new Vector3d();
    private final Vector3d ax = new Vector3d(), ay = new Vector3d(), az = new Vector3d(), pl = new Vector3d(), en = new Vector3d();

    public ChoirPose(ChoirRig rig) {
        this.rig = rig;
        this.spec = rig.spec;
        this.frame = new ChoirFrame(spec);
        int np = rig.partCount;
        lin = new Matrix3d[np];
        org = vectors(np);
        for (int i = 0; i < np; i++) lin[i] = new Matrix3d();
        partLight = new int[np];
        partGlow = new float[np];
        x = new float[rig.vertexCount]; y = new float[rig.vertexCount]; z = new float[rig.vertexCount];
        int nq = rig.quadCount();
        qx = new float[nq]; qy = new float[nq]; qz = new float[nq];
    }

    private static Vector3d[] vectors(int n) {
        Vector3d[] v = new Vector3d[n];
        for (int i = 0; i < n; i++) v[i] = new Vector3d();
        return v;
    }

    public boolean ready() { return ready; }

    /**
     * Poses the rig on {@code body} part way ({@code pt}) through the tick. Positions are kept from (ox, oy, oz);
     * {@code light} may be null (everything lit by {@code fallback}).
     */
    public void compute(ChoirBody body, double pt, Inputs in, double ox, double oy, double oz, Light light, int fallback) {
        ready = true;
        body.pose(pt, pose);
        double bx = body.xO + (body.x - body.xO) * pt, by = body.yO + (body.y - body.yO) * pt, bz = body.zO + (body.z - body.zO) * pt;
        // a heave as each tripod takes the weight, while it walks
        double stride = body.strideO + (body.stride - body.strideO) * pt;
        double bob = Math.min(1, body.speed / 0.12) * 0.07 * (1 - pose.collapse);
        by += bob * Math.abs(Math.sin(stride * Math.PI));
        // a blow landing on it: a shudder down its length
        pose.roll += 0.05 * in.flinch * Math.sin(in.age * 2.1);
        frame.lay(bx, by, bz, body.yaw(pt), body.aim(pt), pose, in.age);
        ChoirFrame fr = frame;

        int lBody = light == null ? fallback : light.at(fr.chest.o.x, fr.chest.o.y + 0.5, fr.chest.o.z);
        int lHead = light == null ? fallback : light.at(fr.head.o.x, fr.head.o.y, fr.head.o.z);
        int lTail = light == null ? fallback : light.at(fr.tail[1].o.x, fr.tail[1].o.y, fr.tail[1].o.z);
        int lCrest = light == null ? fallback : light.at(fr.chest.o.x, fr.chest.o.y + 2.5, fr.chest.o.z);

        // ---- the light each kind of part carries, for the glow pass
        double beat = beat(in.age, in.phase);
        float heartGlow = (float) Math.min(1.6, (0.30 + 0.55 * in.crack + 0.25 * beat) * (1 + 0.7 * pose.ribs));
        float bodyGlow = (float) (in.phase >= 3 ? 0.75 : in.phase == 2 ? 0.6 : 0.5);
        float eyes = (float) (0.75 + 0.35 * Math.max(0, Math.min(1, pose.jaw)) + 0.3 * in.flinch);
        float pipes = (float) Math.min(1.4, 0.18 + 1.1 * Math.max(0, pose.song - 0.1));
        float edge = (float) (0.15 + 0.85 * Math.max(0, Math.min(1, pose.edge)));
        double fade = 1 - Math.max(0, Math.min(1, (in.dying - 0.55) / 0.45));
        if (in.dying > 0) {
            // dying: everything flares as it sings its last, then the light goes out of it
            double flare = Math.sin(Math.PI * Math.min(1, in.dying / 0.55));
            heartGlow = (float) ((heartGlow + 1.2 * flare) * fade);
            bodyGlow = (float) ((bodyGlow + 0.5 * flare) * fade);
            eyes = (float) ((eyes + 0.5 * flare) * fade);
            pipes = (float) ((pipes + 0.8 * flare) * fade);
            edge = (float) (edge * fade);
        }
        float[] glowOf = {bodyGlow, heartGlow, eyes, pipes, edge};
        for (int i = 0; i < rig.partCount; i++) partGlow[i] = glowOf[rig.kind[i]];

        // ---- the spine, the neck, the head, the jaw, the tail
        seg(rig.hips, fr.hips, lBody);
        seg(rig.belly, fr.belly, lBody);
        seg(rig.chest, fr.chest, lBody);
        seg(rig.neck1, fr.neck1, lHead);
        seg(rig.neck2, fr.neck2, lHead);
        seg(rig.head, fr.head, lHead);
        seg(rig.jaw, fr.jaw, lHead);
        for (int k = 0; k < 3; k++) seg(rig.tail[k], fr.tail[k], lTail);

        // ---- the heart, swelling with each beat
        double swell = 1 + 0.07 * beat + 0.05 * pose.ribs;
        lin[rig.heart].set(fr.chest.x.x, fr.chest.x.y, fr.chest.x.z, fr.chest.y.x, fr.chest.y.y, fr.chest.y.z,
                fr.chest.z.x, fr.chest.z.y, fr.chest.z.z).scale(swell / 16.0);
        org[rig.heart].set(fr.heart);
        partLight[rig.heart] = lBody;

        // ---- the ribs, closed round the heart or sprung open
        ChoirFrame.Segment c = fr.chest;
        double open = Math.max(0, Math.min(1, pose.ribs));
        for (int s = 0; s < 2; s++) {
            double side = s == 0 ? 1 : -1;
            for (int k = 0; k < ChoirSpec.RIBS; k++) {
                // a rattle as the heart nears breaking, front ribs first
                double rattle = in.crack > 0.6 ? 0.04 * (in.crack - 0.6) / 0.4 * Math.sin(in.age * 1.7 + k * 1.3 + s) : 0;
                double up = RIB_OUT + open * RIB_OPEN + rattle, lo = RIB_IN + open * (RIB_OPEN + 0.55);
                Vector3d hinge = c.point(side * ChoirSpec.RIB_SIDE, ChoirSpec.RIB_DOWN, ChoirSpec.RIB_Z[k], t0);
                // down the chest's side, turned out by an angle about its length
                t1.set(c.y).mul(Math.cos(up)).fma(side * Math.sin(up), c.x);
                Vector3d mid = t2.set(hinge).fma(spec.ribUpper, t1);
                t3.set(c.y).mul(Math.cos(lo)).fma(side * Math.sin(lo), c.x);
                en.set(mid).fma(spec.ribLower, t3);
                pl.set(c.x).mul(side);
                rod(rig.rib[s][k][0], hinge, mid, pl);
                rod(rig.rib[s][k][1], mid, en, pl);
                partLight[rig.rib[s][k][0]] = lBody;
                partLight[rig.rib[s][k][1]] = lBody;
            }
        }

        // ---- the crest: the row along the back, and the splayed pipes either side
        for (int k = 0; k < ChoirSpec.CREST; k++) {
            int at = ChoirSpec.CREST_ON[k];
            ChoirFrame.Segment on = at == 0 ? fr.chest : at == 1 ? fr.belly : fr.hips;
            double shiver = pose.song > 0.3 ? 0.045 * (pose.song - 0.3) * Math.sin(in.age * 2.6 + k * 1.9) : 0;
            double lean = ChoirSpec.CREST_LEAN[k] + pose.lean * (0.7 + 0.06 * k) + shiver;
            Vector3d base = on.point(0, at == 0 ? -4 : -3, ChoirSpec.CREST_Z[k], t0);
            t1.set(on.y).mul(-Math.cos(lean)).fma(Math.sin(lean), on.z);
            t2.set(base).fma(spec.crest[k], t1);
            rod(rig.pipe[k], base, t2, on.x);
            partLight[rig.pipe[k]] = lCrest;
        }
        for (int s = 0; s < 2; s++) {
            double side = s == 0 ? 1 : -1;
            for (int k = 0; k < ChoirSpec.SIDE_PIPES; k++) {
                double shiver = pose.song > 0.3 ? 0.05 * (pose.song - 0.3) * Math.sin(in.age * 3.1 + k * 2.3 + s * 1.1) : 0;
                double splay = ChoirSpec.SIDE_SPLAY + shiver, lean = ChoirSpec.SIDE_LEAN + pose.lean * 0.8;
                Vector3d base = c.point(side * 9, -2, ChoirSpec.SIDE_Z[k], t0);
                t1.set(c.y).mul(-Math.cos(splay)).fma(side * Math.sin(splay), c.x);
                t1.mul(Math.cos(lean)).fma(Math.sin(lean), c.z).normalize();
                t2.set(base).fma(spec.side[k], t1);
                rod(rig.side[s][k], base, t2, c.x);
                partLight[rig.side[s][k]] = lCrest;
            }
        }

        // ---- the legs
        for (int i = 0; i < 6; i++) {
            ChoirBody.Foot ft = body.feet[i];
            double side = ChoirSpec.left(i) ? 1 : -1;
            int pair = ChoirSpec.pair(i);
            ChoirFrame.Segment on = spec.hipPart[i] == 0 ? fr.chest : fr.hips;
            Vector3d hip = on.point(spec.hip[i], hipAt[i]);
            Vector3d foot = ft.drawn(pt, footAt[i]);
            // the knee: up and out to its side, the front pair's a little forward and the hind pair's back
            pl.set(fr.u).mul(0.75).fma(side * 0.7, fr.l).fma(pair == 0 ? 0.3 : pair == 2 ? -0.25 : 0, fr.f);
            if (pose.collapse > 0) pl.fma(-0.5 * pose.collapse, fr.u);
            Vector3d knee = kneeAt[i];
            TwoBoneIk.solve(hip, foot, pl, spec.femur[i], spec.tibia[i], knee, en);
            reachMiss[i] = en.distance(foot);
            int lFoot = light == null ? fallback : light.at(foot.x, foot.y + 0.4, foot.z);
            t3.set(fr.u).mul(0.5).fma(side, fr.l);
            rod(rig.leg[i][0], hip, knee, t3);
            t3.set(fr.l).mul(side).fma(0.3, fr.u);
            rod(rig.leg[i][1], knee, en, t3);
            partLight[rig.leg[i][0]] = lBody;
            partLight[rig.leg[i][1]] = mix(lBody, lFoot, 0.6);
        }

        // ---- the vertices
        int vc = rig.vertexCount;
        for (int i = 0; i < vc; i++) {
            int part = rig.vPart[i];
            Matrix3d m = lin[part];
            Vector3d o = org[part];
            double lx = rig.vx[i], ly = rig.vy[i], lz = rig.vz[i];
            x[i] = (float) (o.x + m.m00 * lx + m.m10 * ly + m.m20 * lz - ox);
            y[i] = (float) (o.y + m.m01 * lx + m.m11 * ly + m.m21 * lz - oy);
            z[i] = (float) (o.z + m.m02 * lx + m.m12 * ly + m.m22 * lz - oz);
        }
        for (int q = 0, i = 0; q < qx.length; q++, i += 4) {
            double a0 = x[i + 2] - x[i], a1 = y[i + 2] - y[i], a2 = z[i + 2] - z[i];
            double b0 = x[i + 3] - x[i + 1], b1 = y[i + 3] - y[i + 1], b2 = z[i + 3] - z[i + 1];
            double c0 = a1 * b2 - a2 * b1, c1 = a2 * b0 - a0 * b2, c2 = a0 * b1 - a1 * b0;
            double len = Math.sqrt(c0 * c0 + c1 * c1 + c2 * c2);
            if (len < 1.0E-12) { qx[q] = 0; qy[q] = 1; qz[q] = 0; }
            else { qx[q] = (float) (c0 / len); qy[q] = (float) (c1 / len); qz[q] = (float) (c2 / len); }
        }
    }

    /** Hands every quad's corners to {@code sink}; with {@code bright} they all take {@code fullBright}. */
    public void emit(Sink sink, int fullBright, boolean bright) {
        if (!ready) return;
        for (int q = 0, i = 0; q < qx.length; q++) {
            float nx = qx[q], ny = qy[q], nz = qz[q];
            int part = rig.vPart[i];
            int lt = bright ? fullBright : partLight[part];
            float g = partGlow[part];
            for (int c = 0; c < 4; c++, i++) sink.vertex(x[i], y[i], z[i], rig.vu[i], rig.vv[i], nx, ny, nz, lt, g);
        }
    }

    /**
     * Its heart's beat, 0 to 1: slow and heavy, quicker each phase. A double beat, like a heart's, but there is no sound
     * to it: the Choir is heard only through its pipes.
     */
    public static double beat(double age, int phase) {
        double period = phase >= 3 ? 22 : phase == 2 ? 28 : 34;
        double t = (age % period) / period;
        double a = Math.exp(-Math.pow((t - 0.08) / 0.05, 2)), b = 0.6 * Math.exp(-Math.pow((t - 0.24) / 0.05, 2));
        return Math.min(1, a + b);
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private void seg(int part, ChoirFrame.Segment s, int light) {
        frameOf(part, s.o, s.x, s.y, s.z);
        partLight[part] = light;
    }

    /** A rod part from {@code a} toward {@code b} (its own y), its own x turned toward {@code hot}. */
    private void rod(int part, Vector3d a, Vector3d b, Vector3d hot) {
        ay.set(b).sub(a);
        if (ay.lengthSquared() < 1.0E-12) ay.set(0, -1, 0);
        ay.normalize();
        ax.set(hot);
        square(ax, ay);
        ax.cross(ay, az);
        az.normalize();
        frameOf(part, a, ax, ay, az);
    }

    private void frameOf(int part, Vector3d origin, Vector3d xa, Vector3d ya, Vector3d za) {
        double k = 1 / 16.0;
        lin[part].set(xa.x * k, xa.y * k, xa.z * k, ya.x * k, ya.y * k, ya.z * k, za.x * k, za.y * k, za.z * k);
        org[part].set(origin);
    }

    /** Makes v square to the unit vector a (and unit); if it lies along a, any way square to a. */
    private static void square(Vector3d v, Vector3d a) {
        v.fma(-v.dot(a), a);
        if (v.lengthSquared() < 1.0E-10) {
            if (Math.abs(a.y) < 0.9) v.set(0, 1, 0); else v.set(1, 0, 0);
            v.fma(-v.dot(a), a);
        }
        v.normalize();
    }

    static int mix(int a, int b, double t) {
        int ab = a & 0xFFFF, as = (a >>> 16) & 0xFFFF, bb = b & 0xFFFF, bs = (b >>> 16) & 0xFFFF;
        int block = (int) Math.round(ab + (bb - ab) * t), sky = (int) Math.round(as + (bs - as) * t);
        return block | (sky << 16);
    }
}
