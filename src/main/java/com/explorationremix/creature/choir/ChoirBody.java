package com.explorationremix.creature.choir;

import org.joml.Vector3d;

/**
 * The Hollow Choir's body as the player's game moves it (the remake, 0.26.5): where its six feet are, and how it stands
 * eased from tick to tick, for {@link ChoirPose} to draw. Plain numbers: the game hands it the ground under a point and
 * where the Choir is, and nothing here touches the game's classes.
 *
 * <p>It walks on alternating tripods (the left front, right middle and left hind feet together, then the other three),
 * as a six-legged animal does, so it is always standing on three feet: each foot stays planted where it was put until
 * the body has carried its place a stride away, and then that whole tripod steps at once, aimed a little ahead of where
 * the body is going. A front leg that is striking leaves the walk and reaches for its blade's point instead
 * ({@link ChoirActs.Pose#blade}), and steps back down when it is done. Collapsed, its feet slide out from under it.
 */
public final class ChoirBody {
    /** The top of whatever stands under (x, z), looked for from y down a few blocks; NaN when there is nothing. */
    public interface Ground {
        double top(double x, double y, double z);
    }

    /** The tripods: each leg's group. */
    static final int[] GROUP = {0, 1, 1, 0, 0, 1};
    /** A foot lifts this high stepping, and is moved again once its place is this far from it (blocks, walking). */
    static final double LIFT = 0.65, TRIGGER = 1.0;
    /** The furthest ahead of its place a foot is put down (blocks). */
    static final double LEAD_MAX = 1.8;
    /** A leg stretched past this share of its reach wants to step; past the second it steps at once, whatever the rest do. */
    static final double EASY = 0.88, URGENT = 0.96;

    public final ChoirSpec spec;
    public final Foot[] feet = new Foot[6];
    /** Where the body is and which way it faces, this tick and the last. */
    public double x, y, z, yaw, xO, yO, zO, yawO;
    /** The head's turn off the body (radians), this tick and the last. */
    public double aim, aimO;
    /** How it stands, this tick and the last, eased toward what its act asks for. */
    public final ChoirActs.Pose pose = new ChoirActs.Pose(), poseO = new ChoirActs.Pose();
    private final ChoirActs.Pose want = new ChoirActs.Pose();
    /** How fast it is going (blocks a tick, eased), and how far through its stride for the bob. */
    public double speed, stride, strideO;
    /** How many feet came down this tick, and where the last of them did (for its footfalls). */
    public int landed;
    public final Vector3d landedAt = new Vector3d();
    private boolean started;

    private final Vector3d t0 = new Vector3d(), t1 = new Vector3d(), f = new Vector3d(), l = new Vector3d();

    public static final class Foot {
        public final int leg;
        /** Where the foot is drawn: this tick and the last. */
        public final Vector3d at = new Vector3d(), atO = new Vector3d();
        final Vector3d from = new Vector3d(), to = new Vector3d();
        /** How far through its step (1: planted), and how long its step takes. */
        double t = 1;
        int ticks = 8;
        /** Following the blade's point rather than walking. */
        boolean striking;
        /** How far ahead of its place this step puts it down. */
        double ax, az;

        Foot(int leg) { this.leg = leg; }

        public boolean planted() { return t >= 1 && !striking; }

        public Vector3d drawn(double pt, Vector3d out) { return out.set(atO).lerp(at, pt); }
    }

    /** Each leg's hip as it stands at rest: forward, out to its left and up from its middle on the floor (blocks). */
    private final double[][] hipRest = new double[6][3];
    /** How fast each foot's place is moving this tick (blocks a tick), and the quickest of them eased: its pace. */
    private final double[] hvx = new double[6], hvz = new double[6];
    private double gait;

    public ChoirBody(ChoirSpec spec) {
        this.spec = spec;
        for (int i = 0; i < 6; i++) feet[i] = new Foot(i);
        ChoirFrame rest = new ChoirFrame(spec).lay(0, 0, 0, 0, 0, new ChoirActs.Pose(), 0);
        Vector3d h = new Vector3d();
        for (int i = 0; i < 6; i++) {
            (spec.hipPart[i] == 0 ? rest.chest : rest.hips).point(spec.hip[i], h);
            // facing south: forward is +z and its left +x
            hipRest[i][0] = h.z;
            hipRest[i][1] = h.x;
            hipRest[i][2] = h.y;
        }
    }

    /**
     * One tick: the body is at (x, y, z) facing {@code yaw} (degrees), its head turned {@code aim} off that, standing
     * as {@code target} says; {@code airborne} while it falls into the arena (its legs hang).
     */
    public void tick(double x, double y, double z, double yaw, double aim, ChoirActs.Pose target, boolean airborne, Ground ground) {
        xO = this.x; yO = this.y; zO = this.z; yawO = this.yaw; aimO = this.aim;
        landed = 0;
        poseO.set(pose);
        strideO = stride;
        for (Foot ft : feet) ft.atO.set(ft.at);
        if (!started) {
            this.x = xO = x; this.y = yO = y; this.z = zO = z; this.yaw = yawO = yaw; this.aim = aimO = aim;
            pose.set(target);
            poseO.set(target);
        }
        double vx = x - this.x, vz = z - this.z;
        this.x = x; this.y = y; this.z = z;
        // the yaw goes the short way round
        this.yaw = this.yawO + wrapDegrees(yaw - this.yawO);
        this.aim += (aim - this.aim) * 0.35;
        want.set(target);
        pose.ease(want, 0.5);
        double v = Math.hypot(vx, vz);
        speed += (v - speed) * 0.3;
        stride += speed / 2.2;

        double yr = Math.toRadians(this.yaw);
        f.set(-Math.sin(yr), 0, Math.cos(yr));
        l.set(Math.cos(yr), 0, Math.sin(yr));
        // how fast each foot's place is moving: carried along with the body, and swung round as it turns
        double turn = Math.toRadians(this.yaw - this.yawO);
        double pace = 0;
        for (int i = 0; i < 6; i++) {
            double fw = homeForward(i, target), lf = homeLeft(i, target);
            // the place's own way round as the yaw grows: back along its left, out along its forward
            hvx[i] = vx + turn * (-fw * l.x + lf * f.x);
            hvz[i] = vz + turn * (-fw * l.z + lf * f.z);
            pace = Math.max(pace, Math.hypot(hvx[i], hvz[i]));
        }
        gait += (pace - gait) * 0.3;
        double fast = Math.min(1, gait / 0.25);
        double trigger = TRIGGER + 0.6 * fast;
        int ticks = gait > 0.7 ? 3 : gait > 0.4 ? 4 : gait > 0.1 ? 5 : 7;

        if (!started) {
            for (Foot ft : feet) {
                home(ft.leg, target, 0, 0, ground, ft.at);
                ft.atO.set(ft.at);
                ft.from.set(ft.at);
                ft.to.set(ft.at);
            }
            started = true;
            return;
        }

        // which tripod may step: only one at a time, and only once the other stands, unless a foot is left so far
        // behind its leg can no longer reach it, which steps at once (at a run, it gallops)
        boolean[] busy = new boolean[2];
        for (Foot ft : feet) if (!ft.planted()) busy[GROUP[ft.leg]] = true;
        double[] need = new double[2];
        for (Foot ft : feet) {
            int g = GROUP[ft.leg];
            double w = blade(ft.leg, target);
            if (airborne) {
                // falling: every foot drawn in and hanging under it
                hang(ft.leg, ft.at);
                ft.t = 1;
                ft.striking = true;
                continue;
            }
            if (w > 0.02) {
                // reaching for its blade's point, out of the walk; it steps back down when it lets go
                bladePoint(ft.leg, target, t0);
                home(ft.leg, target, 0, 0, ground, t1);
                ft.at.set(t1).lerp(t0, Math.min(1, w));
                ft.striking = true;
                ft.t = 1;
                continue;
            }
            if (ft.striking) {
                ft.striking = false;
                startStep(ft, target, trigger, ground, 6);
                continue;
            }
            if (ft.t < 1) continue;
            home(ft.leg, target, 0, 0, ground, t0);
            double off = Math.hypot(t0.x - ft.at.x, t0.z - ft.at.z);
            double stretch = stretch(ft.leg, target, ft.at) / spec.reach(ft.leg);
            if (stretch > URGENT || off > 2.4 * trigger) {
                startStep(ft, target, trigger, ground, Math.max(3, ticks - 1));
                continue;
            }
            if (off > trigger || stretch > EASY || Math.abs(t0.y - ft.at.y) > 0.6)
                need[g] = Math.max(need[g], Math.max(off / trigger, stretch / EASY));
        }
        // the tripod that needs it more goes first
        int first = need[1] > need[0] ? 1 : 0;
        for (int k = 0; k < 2; k++) {
            int g = k == 0 ? first : 1 - first;
            if (need[g] <= 0 || busy[1 - g] || busy[g]) continue;
            for (Foot ft : feet)
                if (GROUP[ft.leg] == g && !ft.striking && ft.t >= 1) startStep(ft, target, trigger, ground, ticks);
            busy[g] = true;
            break;
        }
        for (Foot ft : feet) {
            if (ft.t >= 1 || ft.striking) continue;
            // aimed afresh each tick at where its place will be when it comes down, so a fast body leaves no foot behind
            double left = (1 - ft.t) * ft.ticks;
            home(ft.leg, target, hvx[ft.leg] * left + ft.ax, hvz[ft.leg] * left + ft.az, ground, ft.to);
            ft.t = Math.min(1, ft.t + 1.0 / ft.ticks);
            double e = ChoirActs.ease(ft.t);
            ft.at.set(ft.from).lerp(ft.to, e);
            ft.at.y += Math.sin(Math.PI * ft.t) * LIFT * (0.7 + 0.3 * fast);
            if (ft.t >= 1) {
                landed++;
                landedAt.set(ft.at);
            }
        }
    }

    /**
     * A foot sets off for its place: where that will be once it lands, and on past it the way its place is going by
     * about half what it will be carried back before it lifts again, so it stands as far behind its place as in front
     * of it and never has to reach far either way.
     */
    private void startStep(Foot ft, ChoirActs.Pose target, double trigger, Ground ground, int ticks) {
        int i = ft.leg;
        double hv = Math.hypot(hvx[i], hvz[i]);
        double lead = hv < 1.0E-4 ? 0 : Math.min(LEAD_MAX, 0.5 * hv * ticks + 0.5 * trigger * Math.min(1, hv / 0.25));
        ft.ax = hv < 1.0E-4 ? 0 : hvx[i] / hv * lead;
        ft.az = hv < 1.0E-4 ? 0 : hvz[i] / hv * lead;
        ft.from.set(ft.at);
        home(i, target, hvx[i] * ticks + ft.ax, hvz[i] * ticks + ft.az, ground, ft.to);
        ft.ticks = ticks;
        ft.t = 0;
    }

    /** How far a leg reaches from its hip to {@code foot} as the body stands now (blocks). */
    private double stretch(int leg, ChoirActs.Pose p, Vector3d foot) {
        double[] h = hipRest[leg];
        double collapse = Math.max(0, Math.min(1, p.collapse));
        double back = (ChoirSpec.BACK - p.crouch) * (1 - collapse) + ChoirSpec.BACK_DOWN * collapse;
        t1.set(x, y, z).fma(h[0], f).fma(h[1], l).add(0, h[2] + back - ChoirSpec.BACK, 0);
        return t1.distance(foot);
    }

    /** Where a leg's foot belongs on the ground now (pushed ahead by (ax, az) for a step), splayed out as it collapses. */
    private void home(int leg, ChoirActs.Pose p, double ax, double az, Ground ground, Vector3d out) {
        out.set(x, y, z).fma(homeForward(leg, p), f).fma(homeLeft(leg, p), l).add(ax, 0, az);
        double top = ground == null ? y : ground.top(out.x, y + 1.6, out.z);
        out.y = Double.isNaN(top) ? y : top;
    }

    /** How far ahead of its middle a leg's foot belongs, and how far out to its left (blocks): splayed as it collapses. */
    private double homeForward(int leg, ChoirActs.Pose p) {
        return spec.rest[leg][0] + (ChoirSpec.pair(leg) == 0 ? 0.6 * p.collapse : 0);
    }

    private double homeLeft(int leg, ChoirActs.Pose p) { return spec.rest[leg][1] * (1 + 0.32 * p.collapse); }

    /** A front leg's blade point in the world (the act gives it in the body's frame from its middle on the floor). */
    private void bladePoint(int leg, ChoirActs.Pose p, Vector3d out) {
        int i = leg * 4;
        out.set(x, y, z).fma(p.blade[i + 1], f).fma(p.blade[i + 3], l).add(0, p.blade[i + 2], 0);
    }

    private double blade(int leg, ChoirActs.Pose p) { return leg < 2 ? p.blade[leg * 4] : 0; }

    /** Where a foot hangs while the body falls: drawn in under it. */
    private void hang(int leg, Vector3d out) {
        double[] r = spec.rest[leg];
        out.set(x, y, z).fma(r[0] * 0.6, f).fma(r[1] * 0.55, l).add(0, ChoirSpec.BACK - 2.2, 0);
    }

    /** The yaw as drawn part way through the tick (degrees). */
    public double yaw(double pt) { return yawO + (yaw - yawO) * pt; }

    public double aim(double pt) { return aimO + (aim - aimO) * pt; }

    public void pose(double pt, ChoirActs.Pose out) { out.lerp(poseO, pose, pt); }

    public boolean started() { return started; }

    static double wrapDegrees(double d) {
        d %= 360.0;
        if (d >= 180.0) d -= 360.0;
        if (d < -180.0) d += 360.0;
        return d;
    }
}
