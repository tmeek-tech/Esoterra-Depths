package com.explorationremix.creature.choir;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Hollow Choir walking (the remake, 0.26.3): it stands on three feet or more at every moment, a foot put down stays
 * where it was put, every foot stays within its leg's reach, and a striking blade comes down on its point.
 */
class ChoirBodyTest {
    static final ChoirBody.Ground FLAT = (x, y, z) -> 0;

    /** Walks it {@code ticks} ticks at {@code speed} blocks a tick, turning {@code turn} degrees a tick, and checks every tick. */
    private static void walk(double speed, double turn, int ticks) {
        ChoirRig rig = ChoirRig.shared();
        ChoirBody body = new ChoirBody(rig.spec);
        ChoirPose drawn = new ChoirPose(rig);
        ChoirPose.Inputs in = new ChoirPose.Inputs();
        ChoirActs.Pose stand = new ChoirActs.Pose();
        ChoirActs.pose(stand, ChoirActs.STALK, 1, 1, 0, 0, 0, 0);
        double x = 0, z = 0, yaw = 0;
        Vector3d[] was = new Vector3d[6];
        boolean[] wasPlanted = new boolean[6];
        for (int i = 0; i < 6; i++) was[i] = new Vector3d();
        int steps = 0;
        for (int t = 0; t < ticks; t++) {
            double yr = Math.toRadians(yaw);
            x += -Math.sin(yr) * speed;
            z += Math.cos(yr) * speed;
            yaw += turn;
            body.tick(x, 0, z, yaw, 0, stand, false, FLAT);
            int planted = 0;
            for (ChoirBody.Foot ft : body.feet) {
                if (ft.planted()) planted++;
                if (ft.planted() && wasPlanted[ft.leg])
                    assertTrue(ft.at.distance(was[ft.leg]) < 1e-9, "tick " + t + ": the " + ChoirSpec.LEGS[ft.leg] + " foot slides while planted");
                if (!ft.planted() && wasPlanted[ft.leg]) steps++;
                wasPlanted[ft.leg] = ft.planted();
                was[ft.leg].set(ft.at);
            }
            // walking it always stands on a tripod at least; at a run it may gallop, all its feet off the stone at once
            if (speed < 0.4) assertTrue(planted >= 3, "tick " + t + ": standing on " + planted + " feet at " + speed + " a tick");
            for (double pt : new double[]{0, 0.5, 1}) {
                in.age = t + pt;
                drawn.compute(body, pt, in, 0, 0, 0, null, 0xF000F0);
                for (int i = 0; i < 6; i++)
                    assertTrue(drawn.reachMiss[i] < (speed < 0.4 ? 0.2 : 0.45), "tick " + t + ": the " + ChoirSpec.LEGS[i] + " leg falls " + drawn.reachMiss[i] + " short of its foot");
            }
        }
        if (speed > 0) assertTrue(steps > ticks * speed / 2.5, "only " + steps + " steps walking " + ticks * speed + " blocks");
    }

    @Test
    void itWalksOnTripods() {
        walk(0.14, 0, 240);
        walk(0.20, 0, 240);
    }

    @Test
    void itTurnsOnTheSpotAndWhileWalking() {
        walk(0, 5.5, 120);
        walk(0.17, 3, 240);
    }

    @Test
    void itChargesWithoutLeavingAFootBehind() {
        walk(0.95, 0, 60);
    }

    @Test
    void aStrikingBladeComesDownOnItsPoint() {
        ChoirRig rig = ChoirRig.shared();
        ChoirBody body = new ChoirBody(rig.spec);
        ChoirPose drawn = new ChoirPose(rig);
        ChoirPose.Inputs in = new ChoirPose.Inputs();
        ChoirActs.Pose p = new ChoirActs.Pose();
        double mf = 6.0, ml = 1.0;
        int at = ChoirActs.strikeAt(ChoirActs.STAB, 1);
        for (int t = 0; t <= at + 3; t++) {
            ChoirActs.pose(p, ChoirActs.STAB, 1, 1, t, mf, 0, ml);
            body.tick(0, 0, 0, 0, 0, p, false, FLAT);
        }
        drawn.compute(body, 1, in, 0, 0, 0, null, 0xF000F0);
        // the left blade (side 1) is stuck in the floor at the mark: yaw 0 faces +z, its left is +x
        Vector3d foot = drawn.footAt[0];
        assertEquals(0, foot.y, 0.6, "the blade's point is not down on the floor");
        assertEquals(ml, foot.x, 1.2, "the blade comes down beside its mark");
        assertEquals(mf, foot.z, 1.2, "the blade comes down short of or past its mark");
        assertTrue(drawn.reachMiss[0] < 0.6, "the blade's leg falls " + drawn.reachMiss[0] + " short of its point");
    }
}
