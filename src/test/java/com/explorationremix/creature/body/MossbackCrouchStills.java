package com.explorationremix.creature.body;

import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;

/**
 * Stills of the Mossback standing and crouched in wait (0.37.4) on a flat floor, from its side, its front, above and
 * where a player's eyes would be, with its heights measured: to judge the crouch's look. Runs only when asked:
 * {@code ./gradlew test --tests '*MossbackCrouchStills*' -PslowTests -Dmossback.stills=<dir>}.
 */
@Tag("slow")
class MossbackCrouchStills {
    @Test
    void stills() throws Exception {
        String out = System.getProperty("mossback.stills");
        Assumptions.assumeTrue(out != null, "no stills directory given");
        File dir = new File(out);
        dir.mkdirs();
        SoftRaster.Tex tex = SoftRaster.Tex.load(new File("src/main/resources/assets/esoterra_depths/textures/entity/mossback/mossback.png"));
        MossbackRig rig = MossbackRig.load();
        BlockWorld w = new BlockWorld().fill(-10, -1, -10, 10, -1, 10);
        ClipDriver d = new ClipDriver(w, 0.0, 0, -2.0, 0, 1);
        MossbackBody body = new MossbackBody(rig.spec);
        MossbackPose pose = new MossbackPose(rig);
        TerrainPatch rock = new TerrainPatch();
        MossbackBody.Drive drive = new MossbackBody.Drive();
        MossbackPose.Inputs in = new MossbackPose.Inputs();
        in.seed = 7;
        int[] bounds = new int[6];
        int[] ticks = {0};
        Runnable tick = () -> {
            d.drive(drive);
            body.bounds(drive, bounds);
            rock.build(w, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
            body.tick(rock, drive);
            ticks[0]++;
        };
        // walk up, stand
        for (int t = 0; t < 20; t++) { d.move(0.1); tick.run(); }
        for (int t = 0; t < 30; t++) tick.run();
        shoot(dir, "standing", body, pose, in, rig, tex, ticks[0]);
        // crouch, and lie there
        for (int t = 0; t < 70; t++) { d.crouch = Math.min(1.0, d.crouch + 0.05); tick.run(); }
        shoot(dir, "crouched", body, pose, in, rig, tex, ticks[0]);
        clinging(dir, tex, rig, false);
        clinging(dir, tex, rig, true);
        // its tail lying still, and at the height of a twitch (lizard 7's second comes 143 ticks into its life)
        tail(dir, "tail-still", body, pose, in, rig, tex, 120);
        tail(dir, "tail-twitch", body, pose, in, rig, tex, 147);
    }

    /**
     * Up a wall (and, with {@code ceiling}, on along the ceiling over it), standing and then crouched there, seen along the
     * rock's face so the gap between its belly and the rock shows.
     */
    static void clinging(File dir, SoftRaster.Tex tex, MossbackRig rig, boolean ceiling) throws Exception {
        BlockWorld w = ceiling ? new BlockWorld().fill(-8, -1, -6, 8, -1, 6).fill(4, 0, -6, 8, 3, 6).fill(-8, 3, -6, 8, 3, 6)
                : new BlockWorld().fill(-8, -1, -6, 10, -1, 6).fill(4, 0, -6, 10, 5, 6);
        ClipDriver d = new ClipDriver(w, -2, 0, 0, 1, 0);
        MossbackBody body = new MossbackBody(rig.spec);
        MossbackPose pose = new MossbackPose(rig);
        TerrainPatch rock = new TerrainPatch();
        MossbackBody.Drive drive = new MossbackBody.Drive();
        MossbackPose.Inputs in = new MossbackPose.Inputs();
        in.seed = 7;
        int[] bounds = new int[6];
        Runnable tick = () -> {
            d.drive(drive);
            body.bounds(drive, bounds);
            rock.build(w, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
            body.tick(rock, drive);
        };
        while (d.c.x + ClipDriver.HW < 4.0 - 1.0E-6) { d.move(0.1); tick.run(); }
        d.c.x = 4.0 - ClipDriver.HW; d.up.set(-1, 0, 0); d.heading.set(0, 1, 0);
        double top = ceiling ? 3.0 - ClipDriver.HH : 2.2;
        while (ceiling ? d.c.y + ClipDriver.HH < 3.0 - 1.0E-6 : d.c.y - ClipDriver.HH < top) { d.move(0.085); tick.run(); }
        if (ceiling) {
            d.c.y = 3.0 - ClipDriver.HH; d.up.set(0, -1, 0); d.heading.set(-1, 0, 0);
            for (int t = 0; t < 24; t++) { d.move(0.085); tick.run(); }
        }
        for (int t = 0; t < 30; t++) tick.run();
        String name = ceiling ? "ceiling" : "wall";
        for (int pass = 0; pass < 2; pass++) {
            in.age = 100;
            pose.compute(body, 1.0, in, 0, 0, 0, null, 0xF000F0);
            Vector3d mid = new Vector3d(body.jointNow(MossbackSpec.MIDDLE));
            // along the rock's face, from beside it
            Vector3d eye = ceiling ? new Vector3d(mid.x + 0.2, mid.y - 0.55, mid.z + 3.6) : new Vector3d(mid.x - 0.55, mid.y + 0.2, mid.z + 3.6);
            SoftRaster r = new SoftRaster(640, 400, 2);
            r.camera(eye, mid, 46);
            r.clear(0x1b2028);
            MossbackClips.drawWorld(r, w, mid);
            MossbackClips.drawPose(r, pose, tex);
            r.save(new File(dir, name + (pass == 0 ? "-standing" : "-crouched") + ".png"));
            if (pass == 0) for (int t = 0; t < 70; t++) { d.crouch = Math.min(1.0, d.crouch + 0.05); tick.run(); }
        }
    }

    /** Its tail from above, as drawn at age {@code age}. */
    static void tail(File dir, String name, MossbackBody body, MossbackPose pose, MossbackPose.Inputs in, MossbackRig rig, SoftRaster.Tex tex,
                     double age) throws Exception {
        in.age = age;
        pose.compute(body, 1.0, in, 0, 0, 0, null, 0xF000F0);
        Vector3d tip = body.jointNow(body.joints - 2);
        Vector3d c = new Vector3d(tip.x, 0.1, tip.z);
        SoftRaster r = new SoftRaster(640, 400, 2);
        r.camera(new Vector3d(c).add(0.01, 2.6, -0.4), c, 46);
        r.clear(0x1b2028);
        MossbackClips.drawWorld(r, new BlockWorld().fill(-10, -1, -10, 10, -1, 10), c);
        MossbackClips.drawPose(r, pose, tex);
        r.save(new File(dir, name + ".png"));
    }

    /** Pictures of the body as it is, from four places, and its heights in words. */
    static void shoot(File dir, String name, MossbackBody body, MossbackPose pose, MossbackPose.Inputs in, MossbackRig rig, SoftRaster.Tex tex,
                      int ticks) throws Exception {
        in.age = ticks;
        pose.compute(body, 1.0, in, 0, 0, 0, null, 0xF000F0);
        Vector3d mid = new Vector3d(), u = new Vector3d();
        body.joint(MossbackSpec.MIDDLE, 1.0, mid, u);
        // its heights over the floor (y 0): the top of its back (moss, not ferns), its belly, the tallest of anything (fern
        // tips), its elbows and knees
        float[] ys = pose.ys();
        double back = -9, belly = 9, top = -9;
        for (int i = 0; i < ys.length; i++) {
            top = Math.max(top, ys[i]);
            int st = rig.vStation[i];
            if (st < 0) continue;
            double arc = rig.station[st];
            if (arc < rig.spec.arc[MossbackSpec.SHOULDERS] || arc > rig.spec.arc[MossbackSpec.HIPS]) continue;
            back = Math.max(back, ys[i]);
            belly = Math.min(belly, ys[i]);
        }
        StringBuilder joints = new StringBuilder();
        for (int i = 0; i <= MossbackSpec.TAIL_BASE; i++) joints.append(String.format(" %.3f", body.jointNow(i).y));
        System.out.printf("%s: back %.3f, belly %.3f, tallest %.3f; joints%s; reach miss %.3f %.3f %.3f %.3f%n", name, back, belly, top, joints,
                pose.reachMiss[0], pose.reachMiss[1], pose.reachMiss[2], pose.reachMiss[3]);
        Vector3d c = new Vector3d(mid.x, 0.35, mid.z + 0.2);
        Object[][] views = {
                {"side", new Vector3d(4.2, 0.55, 0.2)},
                {"front", new Vector3d(0.3, 0.7, 4.2)},
                {"quarter", new Vector3d(-2.9, 1.2, 2.9)},
                {"top", new Vector3d(0.01, 4.6, 0.3)},
                {"player", new Vector3d(-2.2, 1.45, 4.4)},
                {"head", new Vector3d(1.6, 0.35, 1.3)},
        };
        Vector3d head = body.jointNow(MossbackSpec.HEAD);
        for (Object[] v : views) {
            SoftRaster r = new SoftRaster(640, 400, 2);
            boolean close = v[0].equals("head");
            Vector3d at = close ? new Vector3d(head.x, 0.25, head.z + 0.25) : c;
            Vector3d eye = new Vector3d((Vector3d) v[1]).add(at.x, 0, at.z);
            r.camera(eye, at, 46);
            r.clear(0x1b2028);
            MossbackClips.drawWorld(r, new BlockWorld().fill(-10, -1, -10, 10, -1, 10), c);
            MossbackClips.drawPose(r, pose, tex);
            r.save(new File(dir, name + "-" + v[0] + ".png"));
        }
    }
}
