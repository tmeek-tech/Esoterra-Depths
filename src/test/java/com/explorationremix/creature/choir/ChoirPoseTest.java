package com.explorationremix.creature.choir;

import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The Hollow Choir as drawn (the remake, 0.26.3), held to what the fight needs of it: every act draws it whole, and the
 * boxes a sword strikes it by (laid on the server's frame) stand where the parts they stand for are drawn, however it
 * stands, so a blow lands where it is aimed. Its predecessor's tendrils were twice drawn away from their boxes.
 */
class ChoirPoseTest {
    static final ChoirBody.Ground FLAT = (x, y, z) -> 0;

    /** It stands at the origin facing south, and plays {@code act} up to tick {@code until}, its body walking it there. */
    static ChoirPose posed(ChoirBody body, ChoirPose drawn, int act, int phase, int side, int until, double mf, double ml) {
        ChoirActs.Pose p = new ChoirActs.Pose();
        ChoirPose.Inputs in = new ChoirPose.Inputs();
        in.phase = phase;
        for (int t = 0; t <= until; t++) {
            ChoirActs.pose(p, act, phase, side, t + 1.5, mf, 0, ml);
            body.tick(0, 0, 0, 0, 0, p, false, FLAT);
        }
        in.crack = act == ChoirActs.CRACKED ? 1 : 0;
        drawn.compute(body, 1, in, 0, 0, 0, null, 0xF000F0);
        return drawn;
    }

    /** The corners of the parts drawn for each box: the head and jaw, the chest and its cage, belly, hips, the tail's middle, the crest. */
    static List<List<Vector3d>> corners(ChoirPose drawn) {
        ChoirRig rig = drawn.rig;
        int[] box = new int[rig.partCount];
        java.util.Arrays.fill(box, -1);
        box[rig.head] = box[rig.jaw] = ChoirFrame.BOX_HEAD;
        box[rig.chest] = ChoirFrame.BOX_CHEST;
        box[rig.belly] = ChoirFrame.BOX_BELLY;
        box[rig.hips] = ChoirFrame.BOX_HIPS;
        box[rig.tail[1]] = ChoirFrame.BOX_TAIL;
        for (int p : rig.pipe) box[p] = ChoirFrame.BOX_CREST;
        List<List<Vector3d>> out = new ArrayList<>();
        for (int i = 0; i < ChoirFrame.BOXES; i++) out.add(new ArrayList<>());
        int[] k = {0};
        drawn.emit((x, y, z, u, v, nx, ny, nz, light, glow) -> {
            int part = rig.vPart[k[0]++];
            if (box[part] >= 0) out.get(box[part]).add(new Vector3d(x, y, z));
        }, 0, false);
        return out;
    }

    @Test
    void everyActDrawsItWholeAndInPlace() {
        ChoirRig rig = ChoirRig.shared();
        for (int act = 0; act < ChoirActs.NAMES.length; act++)
            for (int phase = 1; phase <= 3; phase += 2) {
                int len = Math.max(30, ChoirActs.length(act, phase));
                for (int until = 0; until <= len; until += 3) {
                    ChoirBody body = new ChoirBody(rig.spec);
                    ChoirPose drawn = posed(body, new ChoirPose(rig), act, phase, 1, until, 5.0, 1.0);
                    String n = ChoirActs.NAMES[act] + " in phase " + phase + " at " + until;
                    double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
                    double[] bladeLow = {1e9};
                    int[] count = {0};
                    drawn.emit((x, y, z, u, v, nx, ny, nz, light, glow) -> {
                        int part = rig.vPart[count[0]++];
                        assertTrue(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z), n + ": a corner is not a number");
                        assertTrue(Float.isFinite(glow) && glow >= 0, n + ": a glow of " + glow);
                        // a blade's point is driven into the stone when it stabs: only the rest has to stay out of it
                        if (part == rig.leg[0][1] || part == rig.leg[1][1]) bladeLow[0] = Math.min(bladeLow[0], y);
                        else lo[1] = Math.min(lo[1], y);
                        lo[0] = Math.min(lo[0], x); lo[2] = Math.min(lo[2], z);
                        hi[0] = Math.max(hi[0], x); hi[1] = Math.max(hi[1], y); hi[2] = Math.max(hi[2], z);
                    }, 0xF000F0, false);
                    assertEquals(rig.vertexCount, count[0]);
                    assertTrue(lo[1] > -0.3, n + ": drawn " + -lo[1] + " under the floor");
                    assertTrue(bladeLow[0] > -0.75, n + ": a blade is driven " + -bladeLow[0] + " into the floor");
                    assertTrue(hi[1] < 9.5, n + ": drawn " + hi[1] + " up");
                    for (int a = 0; a < 3; a += 2) assertTrue(hi[a] - lo[a] < 16, n + ": it sprawls " + (hi[a] - lo[a]) + " across");
                    for (int i = 0; i < 6; i++)
                        assertTrue(drawn.reachMiss[i] < 0.7, n + ": the " + ChoirSpec.LEGS[i] + " leg falls " + drawn.reachMiss[i] + " short");
                }
            }
    }

    /** The moments a sword is most likely to be swung at it: at rest, mid-blow, reared, low, down. */
    static final int[][] MOMENTS = {
            {ChoirActs.STALK, 0},
            {ChoirActs.SWEEP, 10}, {ChoirActs.SWEEP, 20},
            {ChoirActs.STAB, 15}, {ChoirActs.STAB, 24},
            {ChoirActs.SLAM, 24}, {ChoirActs.SLAM, 40},
            {ChoirActs.BITE, 14}, {ChoirActs.BITE, 18},
            {ChoirActs.TAIL, 18},
            {ChoirActs.BREATH, 30},
            {ChoirActs.SONG, 26},
            {ChoirActs.CHARGE, 20},
            {ChoirActs.RECOIL, 6},
            {ChoirActs.CRACKED, 6}, {ChoirActs.CRACKED, 40},
            {ChoirActs.RISE, 12},
            {ChoirActs.DAZED, 20},
            {ChoirActs.PHASE, 30},
    };

    @Test
    void theBoxesStandWhereTheirPartsAreDrawn() {
        ChoirRig rig = ChoirRig.shared();
        ChoirFrame server = new ChoirFrame(rig.spec);
        ChoirActs.Pose p = new ChoirActs.Pose();
        Vector3d c = new Vector3d();
        StringBuilder report = new StringBuilder();
        boolean bad = false;
        for (int[] m : MOMENTS) {
            int act = m[0], t = m[1];
            ChoirBody body = new ChoirBody(rig.spec);
            ChoirPose drawn = posed(body, new ChoirPose(rig), act, 1, 1, t, 5.0, 1.0);
            List<List<Vector3d>> parts = corners(drawn);
            // the server lays its frame from the act itself, where the body only eases toward it
            ChoirActs.pose(p, act, 1, 1, t + 1, 5.0, 0, 1.0);
            server.lay(0, 0, 0, 0, 0, p, 0);
            for (int b = 0; b < ChoirFrame.BOXES; b++) {
                server.boxCentre(b, c);
                double hw = ChoirFrame.BOX_SIZE[b][0] / 2.0, hh = ChoirFrame.BOX_SIZE[b][1] / 2.0;
                List<Vector3d> vs = parts.get(b);
                Vector3d mid = new Vector3d();
                int inside = 0;
                for (Vector3d v : vs) {
                    mid.add(v);
                    if (Math.abs(v.x - c.x) <= hw + 0.2 && Math.abs(v.z - c.z) <= hw + 0.2 && Math.abs(v.y - c.y) <= hh + 0.2) inside++;
                }
                mid.div(vs.size());
                double share = inside / (double) vs.size();
                double off = Math.max(Math.max(Math.abs(mid.x - c.x) - hw, Math.abs(mid.z - c.z) - hw), Math.abs(mid.y - c.y) - hh);
                // the crest is fanned out like a sail: its box holds the thick of it, where the pipes stand closest
                boolean wrong = off > 0.15 || share < (b == ChoirFrame.BOX_CREST ? 0.3 : 0.35);
                bad |= wrong;
                report.append(String.format("%s%-8s %3d %-6s drawn middle (%.2f %.2f %.2f) box (%.2f %.2f %.2f) out by %.2f, %.0f%% inside%n",
                        wrong ? "!! " : "   ", ChoirActs.NAMES[act], t, HollowChoirNames.BOX[b], mid.x, mid.y, mid.z, c.x, c.y, c.z, Math.max(0, off), share * 100));
            }
        }
        System.out.println(report);
        assertFalse(bad, "a box stands away from its part:\n" + report);
    }

    /** The boxes' names, kept here so the test needs none of the game's classes. */
    static final class HollowChoirNames {
        static final String[] BOX = {"head", "chest", "belly", "hips", "tail", "crest"};
    }

    @Test
    void theHeartShowsThroughSprungRibs() {
        ChoirRig rig = ChoirRig.shared();
        ChoirBody body = new ChoirBody(rig.spec);
        ChoirPose shut = posed(body, new ChoirPose(rig), ChoirActs.STALK, 1, 1, 5, 0, 0);
        double shutSpread = ribSpread(shut);
        ChoirBody body2 = new ChoirBody(rig.spec);
        ChoirPose open = posed(body2, new ChoirPose(rig), ChoirActs.CRACKED, 1, 1, ChoirActs.CRASH + 20, 0, 0);
        assertTrue(ribSpread(open) > shutSpread + 1.0, "the ribs barely open: " + shutSpread + " to " + ribSpread(open));
    }

    /** How far apart the lower ends of the two front ribs are drawn. */
    private static double ribSpread(ChoirPose drawn) {
        ChoirRig rig = drawn.rig;
        int l = rig.rib[0][1][1], r = rig.rib[1][1][1];
        Vector3d[] far = {new Vector3d(), new Vector3d()};
        int[] n = new int[2];
        int[] k = {0};
        drawn.emit((x, y, z, u, v, nx, ny, nz, light, glow) -> {
            int part = rig.vPart[k[0]++];
            int s = part == l ? 0 : part == r ? 1 : -1;
            if (s < 0) return;
            far[s].add(x, y, z);
            n[s]++;
        }, 0, false);
        far[0].div(n[0]);
        far[1].div(n[1]);
        return far[0].distance(far[1]);
    }

    @Test
    void itsHeartBeatsQuickerEachPhase() {
        int[] beats = new int[4];
        for (int phase = 1; phase <= 3; phase++) {
            boolean up = false;
            for (double age = 0; age < 660; age += 0.25) {
                boolean now = ChoirPose.beat(age, phase) > 0.8;
                if (now && !up) beats[phase]++;
                up = now;
            }
        }
        assertTrue(beats[1] < beats[2] && beats[2] < beats[3], "beats: " + beats[1] + ", " + beats[2] + ", " + beats[3]);
    }
}
