package com.explorationremix.creature.body;

import org.joml.Vector3d;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * Our own creatures as they stand (or walk) on a flat stone floor, its top at y 0, posed as the game would draw them the
 * moment they die, from the world's origin: for the ragdoll tests and clips (client.ragdoll.LimpTest, LimpClips), which
 * take them apart as the game does ({@link Limp}).
 */
public final class LimpPoses {
    private LimpPoses() {}

    public enum Kind { MOSSBACK, MANTIS, LURKER, EMBER }

    private static MossbackRig mossbackRig;
    private static MantisRig mantisRig;
    private static LurkerRig lurkerRig;
    private static EmberRig emberRig;

    /** A floor round the origin, 32 blocks across, its top at y 0. */
    private static BlockWorld floor() {
        return new BlockWorld().fill(-16, -1, -16, 16, -1, 16);
    }

    /**
     * {@code k} set down at (x, z) facing {@code yaw} degrees (the game's: 0 is +z), left to stand {@code stand} ticks,
     * then walked {@code walk} ticks ahead at its own pace, and posed in that last tick's middle.
     */
    public static Limp pose(Kind k, double x, double z, double yaw, int stand, int walk) {
        return switch (k) {
            case MOSSBACK -> mossback(x, z, yaw, stand, walk);
            case MANTIS -> mantis(x, z, yaw, stand, walk);
            case LURKER -> lurker(x, z, yaw, stand, walk);
            case EMBER -> ember(x, z, stand + walk);
        };
    }

    private static MossbackPose mossback(double x, double z, double yaw, int stand, int walk) {
        if (mossbackRig == null) mossbackRig = MossbackRig.load();
        MossbackRig rig = mossbackRig;
        BlockWorld w = floor();
        double yr = Math.toRadians(yaw);
        ClipDriver d = new ClipDriver(w, x, 0.0, z, -Math.sin(yr), Math.cos(yr));
        MossbackBody body = new MossbackBody(rig.spec);
        MossbackPose pose = new MossbackPose(rig);
        TerrainPatch rock = new TerrainPatch();
        MossbackBody.Drive drive = new MossbackBody.Drive();
        int[] bounds = new int[6];
        int t = 0;
        for (; t < stand + walk; t++) {
            if (t >= stand) d.move(0.07);
            d.drive(drive);
            body.bounds(drive, bounds);
            rock.build(w, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
            body.tick(rock, drive);
        }
        MossbackPose.Inputs in = new MossbackPose.Inputs();
        in.age = t + 0.5;
        pose.compute(body, 0.5, in, 0, 0, 0, null, 0xF000F0);
        return pose;
    }

    private static MantisPose mantis(double x, double z, double yaw, int stand, int walk) {
        if (mantisRig == null) mantisRig = MantisRig.load(MantisSpec.GAME_SCALE);
        MantisRig rig = mantisRig;
        BlockWorld w = floor();
        MantisClips.Driver d = new MantisClips.Driver(w, x, 0.0, z, yaw);
        MantisBody body = new MantisBody(rig.spec);
        MantisPose pose = new MantisPose(rig);
        TerrainPatch rock = new TerrainPatch();
        MantisBody.Drive drive = new MantisBody.Drive();
        int[] bounds = new int[6];
        int t = 0;
        for (; t < stand + walk; t++) {
            if (t >= stand) d.move(0.075);
            d.drive(drive);
            body.bounds(drive, bounds);
            rock.build(w, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
            body.tick(rock, drive);
        }
        MantisPose.Inputs in = new MantisPose.Inputs();
        in.age = t + 0.5;
        pose.compute(body, 0.5, in, 0, 0, 0, null, 0xF000F0);
        return pose;
    }

    private static LurkerPose lurker(double x, double z, double yaw, int stand, int walk) {
        if (lurkerRig == null) lurkerRig = LurkerRig.load(LurkerSpec.GAME_SCALE);
        LurkerRig rig = lurkerRig;
        BlockWorld w = floor();
        LurkerClips.Driver d = new LurkerClips.Driver(w, rig.spec, x, 0.0, z, yaw);
        LurkerBody body = new LurkerBody(rig.spec);
        LurkerPose pose = new LurkerPose(rig);
        TerrainPatch rock = new TerrainPatch();
        LurkerBody.Drive drive = new LurkerBody.Drive();
        int[] bounds = new int[6];
        int t = 0;
        for (; t < stand + walk; t++) {
            if (t >= stand) d.move(0.06);
            d.drive(drive);
            body.bounds(drive, bounds);
            rock.build(w, bounds[0], bounds[1], bounds[2], bounds[3], bounds[4], bounds[5]);
            body.tick(rock, drive);
        }
        LurkerPose.Inputs in = new LurkerPose.Inputs();
        in.age = t + 0.5;
        pose.compute(body, 0.5, in, 0, 0, 0, null, 0xF000F0);
        return pose;
    }

    private static EmberPose ember(double x, double z, int ticks) {
        if (emberRig == null) emberRig = EmberRig.load(EmberSpec.GAME_SCALE);
        EmberRig rig = emberRig;
        BlockWorld w = floor();
        EmberBody body = new EmberBody(rig.spec);
        body.setSeed(7L);
        EmberPose pose = new EmberPose(rig);
        EmberRock rock = new EmberRock();
        EmberBody.Drive drive = new EmberBody.Drive();
        // in an open cave it stands its middle this far over the floor (EmberWalk)
        drive.x = x;
        drive.y = EmberWalk.STAND;
        drive.z = z;
        drive.mode = EmberBody.Mode.LIVE;
        drive.focusAmount = 0.0;
        for (int t = 0; t < ticks; t++) {
            TerrainPatch patch = rock.around(body, drive, w);
            body.tick(patch, drive);
        }
        EmberPose.Inputs in = new EmberPose.Inputs();
        in.age = ticks + 0.5;
        in.breath = -1.0;
        pose.compute(body, 0.5, in, 0, 0, 0, null, 0xF000F0);
        return pose;
    }

    // ------------------------------------------------------------------------------------------------ drawing

    private static SoftRaster.Tex mossbackTex, mantisTex, lurkerTex, emberTex;

    private static SoftRaster.Tex tex(String path) {
        try {
            return SoftRaster.Tex.load(new File("src/main/resources/assets/explorationremix/textures/entity/" + path));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Draws a pose made by {@link #pose} (as it is placed now) with its own texture, its glow out (it is dead). */
    public static void draw(SoftRaster r, Limp pose) {
        if (pose instanceof MossbackPose p) {
            if (mossbackTex == null) mossbackTex = tex("mossback/mossback.png");
            MossbackClips.drawPose(r, p, mossbackTex);
        } else if (pose instanceof MantisPose p) {
            if (mantisTex == null) mantisTex = tex("stilt_mantis/stilt_mantis_violet.png");
            MantisClips.drawPose(r, p, mantisTex);
        } else if (pose instanceof LurkerPose p) {
            if (lurkerTex == null) lurkerTex = tex("chimney_lurker/chimney_lurker_violet.png");
            LurkerClips.drawPose(r, p, lurkerTex, lurkerTex, 0.0, null);
        } else if (pose instanceof EmberPose p) {
            if (emberTex == null) emberTex = tex("ember_urchin/ember_urchin.png");
            EmberClips.drawPose(r, p, emberTex, emberTex, 0.0, 0.0, null);
        }
    }

    /** Where a pose's middle is (its corners' mean). */
    public static Vector3d middle(Limp pose) {
        Vector3d c = new Vector3d();
        float[] xs = pose.xs(), ys = pose.ys(), zs = pose.zs();
        int n = pose.corners();
        for (int i = 0; i < n; i++) c.add(xs[i], ys[i], zs[i]);
        return n > 0 ? c.div(n) : c;
    }
}
