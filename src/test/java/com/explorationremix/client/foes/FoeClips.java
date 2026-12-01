package com.explorationremix.client.foes;

import com.explorationremix.combat.foes.FoeKind;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.creature.body.SoftRaster;
import net.minecraft.util.Mth;
import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * The vanilla foes' motion as clips (0.29.3, a slow test): each scene drawn twice side by side, the poses as they were
 * (0.23.8) and as they move now, on vanilla's own models and textures, with an mp4 and a contact sheet per scene.
 * <p>
 * {@code -Dfoes.clips=<dir>} writes them ({@code -Dfoes.only=zombie-slam,spider} for some), {@code -Dfoes.fps} (30),
 * {@code -Dfoes.assets} the game's client-extra jar for the textures, {@code -Dfoes.versus=full} the left side as 0.29.3
 * drew it (its wind-ups in full) instead of 0.23.8.
 */
@Tag("slow")
class FoeClips {
    private static final int W = 480, H = 400, SS = 2;
    /** Set {@code -Dfoes.versus=full} to draw the left side as 0.29.3 drew it (full wind-ups) instead of 0.23.8's poses. */
    private static final boolean FULL = "full".equals(System.getProperty("foes.versus"));
    private static final int SKY = 0x232831, TILE_A = 0x56604f, TILE_B = 0x4b5446;

    /** One mob in a scene: what the script says it does, and how it moves about. */
    static final class Actor {
        final FoeKind kind;
        final long seed;
        final FoePoses.Drive d = new FoePoses.Drive();
        double x, y, z, vx, vy, vz;
        float yaw, headYaw, headPitch;
        /** How fast the script walks it forward (blocks a tick). */
        float speed;
        float hitAt = -1000.0F, reelFrom = -1000.0F, reelTo = -1000.0F;
        boolean air;
        final FoeStage.Mob before, after;

        Actor(FoeKind kind, long seed, double x, double z, float yaw) {
            this.kind = kind;
            this.seed = seed;
            this.x = x;
            this.z = z;
            this.yaw = yaw;
            before = new FoeStage.Mob(kind, seed, !FULL);
            if (FULL) before.d.windup = 1.0F;
            after = new FoeStage.Mob(kind, seed, false);
            FoeStage.copy(after.d, d);
        }

        /** A blow lands from {@code front} along its front and {@code side} to its right, and knocks it back. */
        void hit(float t, float front, float side) {
            hitAt = t;
            d.hitKnown = true;
            d.hitFront = front;
            d.hitSide = side;
            // vanilla's knockback: away from the blow, and up off the ground
            float yr = yaw * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yr), fz = Mth.cos(yr), rx = -Mth.cos(yr), rz = -Mth.sin(yr);
            double ax = fx * front + rx * side, az = fz * front + rz * side;
            vx = -ax * 0.4;
            vz = -az * 0.4;
            vy = 0.4;
            air = true;
        }
    }

    /** What happens in a scene, tick by tick (called each frame with the time in ticks). */
    interface Script {
        void at(float t, List<Actor> a);
    }

    record Scene(String name, String caption, int ticks, List<Actor> actors, double az, double height, double dist, double fov, Script script) {}

    // ------------------------------------------------------------------------------------------------ the scenes

    private static List<Scene> scenes() {
        List<Scene> s = new ArrayList<>();
        // three zombies, each walking its own way
        long[] gaits = {seed(0), seed(1), seed(2)};
        s.add(new Scene("zombie-walk", "three zombies chasing (a limp, a lurch, a drag)", 90,
                List.of(new Actor(FoeKind.ZOMBIE, gaits[0], -6.6, 0.0, -90.0F), new Actor(FoeKind.ZOMBIE, gaits[1], -4.4, -0.4, -90.0F),
                        new Actor(FoeKind.ZOMBIE, gaits[2], -2.2, 0.2, -90.0F)),
                1.05, 1.3, 7.6, 50.0, (t, a) -> {
            for (Actor x : a) {
                x.d.aggressive = true;
                x.speed = 0.105F;
                FoeStage.idle(x.d);
            }
        }));
        s.add(new Scene("zombie-slam", "a zombie's slam: a hit, then a miss", 110,
                List.of(new Actor(FoeKind.ZOMBIE, gaits[0], 0.0, -1.0, across(0.55))), 0.55, 1.2, 3.7, 50.0, (t, a) -> {
            Actor z = a.get(0);
            z.d.aggressive = true;
            z.speed = 0.0F;
            if (FoeStage.move(z.d, t, 12.0F, FoeMove.SLAM, 10, 4, 10)) {
                if (z.d.phase == FoeMove.Phase.STRIKE) z.speed = 0.25F;
            } else if (FoeStage.move(z.d, t, 52.0F, FoeMove.SLAM, 10, 4, 24)) {
                if (z.d.phase == FoeMove.Phase.STRIKE) z.speed = 0.25F;
            } else {
                FoeStage.idle(z.d);
                if (t < 12.0F || (t > 38.0F && t < 52.0F)) z.speed = 0.08F;
            }
        }));
        s.add(new Scene("zombie-hurt", "a zombie hit from the front, from its right, then reeling", 150,
                List.of(new Actor(FoeKind.ZOMBIE, gaits[1], 0.0, 0.0, across(0.9))), 0.9, 1.7, 4.8, 50.0, (t, a) -> {
            Actor z = a.get(0);
            z.d.aggressive = true;
            z.speed = 0.0F;
            FoeStage.idle(z.d);
            if (once(t, 12.0F)) z.hit(t, 1.0F, 0.0F);
            if (once(t, 50.0F)) z.hit(t, 0.0F, 1.0F);
            if (once(t, 86.0F)) {
                z.reelFrom = t;
                z.reelTo = t + 50.0F;
            }
        }));
        s.add(new Scene("zombie-idle", "three zombies standing: breath, weight shifted from foot to foot", 160,
                List.of(new Actor(FoeKind.ZOMBIE, gaits[0], -1.3, 0.3, 20.0F), new Actor(FoeKind.ZOMBIE, gaits[1], 0.0, -0.4, 0.0F),
                        new Actor(FoeKind.ZOMBIE, gaits[2], 1.3, 0.3, -20.0F)), 0.0, 1.3, 6.0, 45.0, (t, a) -> {
            for (Actor x : a) {
                x.d.aggressive = false;
                x.speed = 0.0F;
                FoeStage.idle(x.d);
            }
        }));
        s.add(new Scene("skeleton-bow", "a skeleton stalking with its bow, a shot, then a kick", 120,
                List.of(new Actor(FoeKind.SKELETON, 21L, 0.0, -1.0, across(0.7))), 0.7, 1.2, 3.8, 50.0, (t, a) -> {
            Actor k = a.get(0);
            k.d.aggressive = true;
            k.d.bow = true;
            k.speed = 0.0F;
            if (FoeStage.move(k.d, t, 26.0F, FoeMove.SHOT, 8, 0, 6)) return;
            if (FoeStage.move(k.d, t, 66.0F, FoeMove.KICK, 8, 3, 8)) return;
            FoeStage.idle(k.d);
            if (t < 26.0F || (t > 42.0F && t < 64.0F)) k.speed = 0.05F;
        }));
        s.add(new Scene("skeleton-swipe", "a skeleton with no bow: a swipe that hits, then one that misses", 100,
                List.of(new Actor(FoeKind.SKELETON, 22L, 0.0, -1.0, across(0.6))), 0.6, 1.2, 3.7, 50.0, (t, a) -> {
            Actor k = a.get(0);
            k.d.aggressive = true;
            k.d.bow = false;
            k.speed = 0.0F;
            if (FoeStage.move(k.d, t, 14.0F, FoeMove.SWIPE, 9, 3, 9)) {
                if (k.d.phase == FoeMove.Phase.STRIKE) k.speed = 0.3F;
                return;
            }
            if (FoeStage.move(k.d, t, 50.0F, FoeMove.SWIPE, 9, 3, 18)) {
                if (k.d.phase == FoeMove.Phase.STRIKE) k.speed = 0.3F;
                return;
            }
            FoeStage.idle(k.d);
            if (t < 14.0F || (t > 36.0F && t < 50.0F)) k.speed = 0.08F;
        }));
        s.add(new Scene("enderman", "an enderman's claw: a hit, then a miss", 100,
                List.of(new Actor(FoeKind.ENDERMAN, 31L, 0.0, -1.0, across(0.6))), 0.6, 1.9, 5.1, 50.0, (t, a) -> {
            Actor e = a.get(0);
            e.d.aggressive = true;
            e.speed = 0.0F;
            if (FoeStage.move(e.d, t, 10.0F, FoeMove.CLAW, 12, 3, 10)) {
                if (e.d.phase == FoeMove.Phase.STRIKE) e.speed = 0.4F;
                return;
            }
            if (FoeStage.move(e.d, t, 48.0F, FoeMove.CLAW, 12, 3, 20)) {
                if (e.d.phase == FoeMove.Phase.STRIKE) e.speed = 0.4F;
                return;
            }
            FoeStage.idle(e.d);
            if (t < 10.0F || (t > 35.0F && t < 48.0F)) e.speed = 0.1F;
        }));
        s.add(new Scene("vindicator", "a vindicator's chop: a hit, then a miss", 100,
                List.of(new Actor(FoeKind.VINDICATOR, 41L, 0.0, -1.0, across(0.6, 85.0))), 0.6, 1.5, 4.2, 50.0, (t, a) -> {
            Actor v = a.get(0);
            v.d.aggressive = true;
            v.speed = 0.0F;
            if (FoeStage.move(v.d, t, 10.0F, FoeMove.CHOP, 14, 3, 12)) {
                if (v.d.phase == FoeMove.Phase.STRIKE) v.speed = 0.3F;
                return;
            }
            if (FoeStage.move(v.d, t, 52.0F, FoeMove.CHOP, 14, 3, 22)) {
                if (v.d.phase == FoeMove.Phase.STRIKE) v.speed = 0.3F;
                return;
            }
            FoeStage.idle(v.d);
            if (t < 10.0F || (t > 40.0F && t < 52.0F)) v.speed = 0.09F;
        }));
        s.add(new Scene("witch", "a witch's throw, twice", 80,
                List.of(new Actor(FoeKind.WITCH, 51L, 0.0, -1.0, across(0.6))), 0.6, 1.3, 3.8, 50.0, (t, a) -> {
            Actor w = a.get(0);
            w.d.aggressive = true;
            w.speed = 0.0F;
            if (FoeStage.move(w.d, t, 10.0F, FoeMove.THROW, 12, 0, 6)) return;
            if (FoeStage.move(w.d, t, 46.0F, FoeMove.THROW, 12, 0, 6)) return;
            FoeStage.idle(w.d);
            if (t > 30.0F && t < 44.0F) w.speed = 0.06F;
        }));
        s.add(new Scene("spider", "a spider's pounce that lands, a bite, then a pounce that misses", 150,
                List.of(new Actor(FoeKind.SPIDER, 61L, -2.0, 0.0, -90.0F)), 0.75, 1.3, 5.6, 55.0, (t, a) -> {
            Actor p = a.get(0);
            p.d.aggressive = true;
            p.speed = 0.0F;
            if (pounce(p, t, 8.0F, true)) return;
            if (FoeStage.move(p.d, t, 56.0F, FoeMove.BITE, 9, 3, 9)) {
                if (p.d.phase == FoeMove.Phase.STRIKE) p.speed = 0.2F;
                return;
            }
            if (pounce(p, t, 90.0F, false)) return;
            FoeStage.idle(p.d);
            if (t > 40.0F && t < 56.0F) p.speed = -0.06F;
        }));
        s.add(new Scene("creeper", "a creeper walking up, then swelling", 80,
                List.of(new Actor(FoeKind.CREEPER, 71L, 0.0, -1.5, across(0.6))), 0.6, 1.0, 3.4, 50.0, (t, a) -> {
            Actor c = a.get(0);
            c.speed = t < 24.0F ? 0.08F : 0.0F;
            c.d.swell = Mth.clamp((t - 26.0F) / 30.0F, 0.0F, 1.0F);
            if (t > 26.0F && t < 56.0F) FoeStage.move(c.d, t, 26.0F, FoeMove.SWELL, 30, 0, 0);
            else FoeStage.idle(c.d);
        }));
        return s;
    }

    /** The turn (degrees) that faces a mob across a camera at {@code az}, turned a little towards it. */
    private static float across(double az) { return across(az, 65.0); }

    /** The turn (degrees) that faces a mob {@code off} degrees away from a camera at {@code az} (90: side on, its right to it). */
    private static float across(double az, double off) { return (float) -(Math.toDegrees(az) + off); }

    /** True in the frame that first reaches {@code at}. */
    private static boolean once(float t, float at) { return t >= at && t - FRAME < at; }

    private static float FRAME = 1.0F;

    /** A pounce from {@code start}: crouched 10 ticks, then a leap 12 ticks long, then a landing (or a miss). */
    private static boolean pounce(Actor p, float t, float start, boolean lands) {
        float e = t - start;
        if (e < 0.0F || e >= 10.0F + 12.0F + (lands ? 10.0F : 22.0F)) return false;
        if (e < 10.0F) {
            FoeStage.move(p.d, t, start, FoeMove.POUNCE, 10, 24, 10);
        } else if (e < 22.0F) {
            // in the air: up and over in an arc 4 blocks long
            float f = (e - 10.0F) / 12.0F;
            p.d.move = FoeMove.POUNCE;
            p.d.phase = FoeMove.Phase.STRIKE;
            p.d.el = e - 10.0F;
            p.d.len = 24.0F;
            p.speed = 4.0F / 12.0F;
            p.y = 4.0F * 0.45F * f * (1.0F - f);
            p.air = true;
        } else {
            p.y = 0.0;
            p.air = false;
            p.d.move = FoeMove.POUNCE;
            p.d.phase = FoeMove.Phase.RECOVER;
            p.d.el = e - 22.0F;
            p.d.len = lands ? 10.0F : 22.0F;
        }
        return true;
    }

    /** A zombie of each walk: limp (0), lurch (1), drag (2). */
    private static long seed(int gait) {
        for (long s = 1; ; s++) {
            FoeMotion.Traits tr = new FoeMotion.Traits(FoeMotion.Traits.mix(s));
            int g = tr.lurch >= 9.0F ? 1 : tr.limp >= 0.55F ? 0 : tr.limp >= 0.3F ? 2 : 3;
            if (g == gait) return s;
        }
    }

    // ------------------------------------------------------------------------------------------------ the run

    @Test
    void clips() throws Exception {
        String out = System.getProperty("foes.clips");
        Assumptions.assumeTrue(out != null, "-Dfoes.clips=<dir> writes the clips");
        String only = System.getProperty("foes.only", "");
        int fps = Integer.parseInt(System.getProperty("foes.fps", "30"));
        File dir = new File(out);
        dir.mkdirs();
        Map<FoeKind, SoftRaster.Tex> tex = textures();
        for (Scene sc : scenes()) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(sc.name())) continue;
            run(sc, fps, dir, tex);
        }
    }

    /** An iron axe's sprite, for a vindicator's hand (null without the game's textures). */
    private static SoftRaster.Tex axe;

    private static Map<FoeKind, SoftRaster.Tex> textures() throws IOException {
        String jar = System.getProperty("foes.assets", "/root/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar");
        Map<FoeKind, SoftRaster.Tex> m = new EnumMap<>(FoeKind.class);
        try (ZipFile z = new ZipFile(jar)) {
            for (FoeKind k : FoeKind.values()) {
                if (k == FoeKind.SLIME) continue;
                ZipEntry e = z.getEntry("assets/minecraft/textures/entity/" + FoeStage.build(k).texture + ".png");
                if (e == null) continue;
                try (InputStream in = z.getInputStream(e)) {
                    m.put(k, SoftRaster.Tex.load(in));
                }
            }
            ZipEntry e = z.getEntry("assets/minecraft/textures/item/iron_axe.png");
            if (e != null) try (InputStream in = z.getInputStream(e)) {
                axe = SoftRaster.Tex.load(in);
            }
        }
        return m;
    }

    private static void run(Scene sc, int fps, File dir, Map<FoeKind, SoftRaster.Tex> tex) throws Exception {
        File frames = new File(dir, sc.name());
        frames.mkdirs();
        for (File f : frames.listFiles()) f.delete();
        float dt = 20.0F / fps;
        FRAME = dt;
        int n = Math.round(sc.ticks() / dt);
        SoftRaster before = new SoftRaster(W, H, SS), after = new SoftRaster(W, H, SS);
        FoeStage.Mesh mesh = new FoeStage.Mesh();
        double camX = Double.NaN, camZ = Double.NaN;
        List<BufferedImage> sheet = new ArrayList<>();
        int every = Math.max(1, n / 24);
        for (int i = 0; i < n; i++) {
            float t = i * dt;
            sc.script().at(t, sc.actors());
            for (Actor a : sc.actors()) step(a, t, dt);
            // the camera follows the middle of the scene, gently
            double mx = 0.0, mz = 0.0;
            for (Actor a : sc.actors()) {
                mx += a.x / sc.actors().size();
                mz += a.z / sc.actors().size();
            }
            if (Double.isNaN(camX)) {
                camX = mx;
                camZ = mz;
            } else {
                camX += (mx - camX) * 0.15;
                camZ += (mz - camZ) * 0.15;
            }
            double ty = sc.height() * 0.7;
            Vector3d target = new Vector3d(camX, ty, camZ);
            Vector3d eye = new Vector3d(camX + Math.sin(sc.az()) * sc.dist(), sc.height() + 0.4, camZ + Math.cos(sc.az()) * sc.dist());
            for (int side = 0; side < 2; side++) {
                SoftRaster r = side == 0 ? before : after;
                r.camera(eye, target, sc.fov());
                r.clear(SKY);
                ground(r, camX, camZ);
                for (Actor a : sc.actors()) {
                    FoeStage.Mob m = side == 0 ? a.before : a.after;
                    FoeStage.copy(a.d, m.d);
                    m.x = a.x;
                    m.y = a.y;
                    m.z = a.z;
                    m.yaw = a.yaw;
                    m.headYaw = a.headYaw;
                    m.headPitch = a.headPitch;
                    m.age = t;
                    mesh.clear();
                    m.draw(mesh);
                    // a vindicator's axe, out while it is angry (as its renderer draws it)
                    if (a.kind == FoeKind.VINDICATOR && m.d.aggressive && axe != null)
                        FoeStage.held(m, m.body.part(m.d.leftHanded ? "left_arm" : "right_arm"), m.d.leftHanded, axe, mesh);
                    draw(r, mesh, tex.get(a.kind));
                }
            }
            BufferedImage img = compose(before.image(), after.image(), sc.caption(), t);
            ImageIO.write(img, "png", new File(frames, String.format("f%04d.png", i)));
            if (i % every == 0 && sheet.size() < 24) sheet.add(img);
        }
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%04d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                new File(dir, sc.name() + ".mp4").getPath()).inheritIO().start();
        p.waitFor();
        sheet(sheet, new File(dir, sc.name() + "-sheet.png"));
    }

    /** The script's pushes and pulls on where it is: walking forward, knocked back, falling, its walk's swing. */
    private static void step(Actor a, float t, float dt) {
        FoePoses.Drive d = a.d;
        double ox = a.x, oz = a.z;
        float yr = a.yaw * Mth.DEG_TO_RAD;
        a.x += -Mth.sin(yr) * a.speed * dt + a.vx * dt;
        a.z += Mth.cos(yr) * a.speed * dt + a.vz * dt;
        if (a.vy != 0.0 || a.y > 0.0 && a.hitAt > t - 30.0F) {
            // knocked up off the ground: falls back
            a.y += a.vy * dt;
            a.vy = (a.vy - 0.08 * dt) * Math.pow(0.98, dt);
            if (a.y <= 0.0) {
                a.y = 0.0;
                a.vy = 0.0;
                a.air = false;
            }
        }
        double keep = Math.pow(a.air ? 0.91 : 0.546, dt);
        a.vx *= keep;
        a.vz *= keep;
        // vanilla's walk: how far it moved (four times the blocks a tick, at most 1), eased in
        double moved = Math.sqrt((a.x - ox) * (a.x - ox) + (a.z - oz) * (a.z - oz)) / dt;
        float target = (float) Math.min(1.0, moved * 4.0);
        d.walk += (target - d.walk) * (1.0F - (float) Math.pow(0.6, dt));
        d.pos += d.walk * dt;
        d.ground = !a.air;
        float since = t - a.hitAt;
        d.hurtTime = since >= 0.0F && since < 10.0F ? 10 - (int) since : 0;
        d.hurt = since >= 0.0F ? Mth.clamp((10.0F - since) / 10.0F, 0.0F, 1.0F) : 0.0F;
        d.reel = t >= a.reelFrom && t < a.reelTo ? Mth.clamp((a.reelTo - t) / 6.0F, 0.0F, 1.0F) : 0.0F;
        d.now = t;
    }

    /** A checkered floor of whole blocks about the camera's mark. */
    private static void ground(SoftRaster r, double cx, double cz) {
        int x0 = (int) Math.floor(cx) - 9, z0 = (int) Math.floor(cz) - 9;
        double[] uv = {0, 0};
        for (int x = x0; x < x0 + 18; x++)
            for (int z = z0; z < z0 + 18; z++) {
                int c = ((x + z) & 1) == 0 ? TILE_A : TILE_B;
                double[] a = {x, 0, z}, b = {x + 1, 0, z}, cc = {x + 1, 0, z + 1}, dd = {x, 0, z + 1};
                r.tri(a, b, cc, uv, uv, uv, null, c, 0, 1, 0, 0.0);
                r.tri(a, cc, dd, uv, uv, uv, null, c, 0, 1, 0, 0.0);
            }
    }

    private static void draw(SoftRaster r, FoeStage.Mesh mesh, SoftRaster.Tex tex) {
        for (float[] q : mesh.quads) {
            double[][] p = new double[4][], uv = new double[4][];
            for (int i = 0; i < 4; i++) {
                p[i] = new double[]{q[i * 5], q[i * 5 + 1], q[i * 5 + 2]};
                uv[i] = new double[]{q[i * 5 + 3], q[i * 5 + 4]};
            }
            int flat = Float.floatToRawIntBits(q[23]);
            SoftRaster.Tex t = flat == 0 ? tex : null;
            r.tri(p[0], p[1], p[2], uv[0], uv[1], uv[2], t, flat, q[20], q[21], q[22], 0.0);
            r.tri(p[0], p[2], p[3], uv[0], uv[2], uv[3], t, flat, q[20], q[21], q[22], 0.0);
        }
    }

    private static BufferedImage compose(BufferedImage before, BufferedImage after, String caption, float t) {
        int top = 54;
        BufferedImage img = new BufferedImage(W * 2 + 4, H + top, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x15181e));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.drawImage(before, 0, top, null);
        g.drawImage(after, W + 4, top, null);
        // what happens, and when
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(new Color(0xc8ccd6));
        g.drawString(caption, 10, 21);
        String time = String.format("%.1f s", t / 20.0F);
        g.setColor(new Color(0x9aa0ac));
        g.drawString(time, img.getWidth() - g.getFontMetrics().stringWidth(time) - 10, 21);
        // each side's label over its picture
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        g.setColor(new Color(0xb8bcc6));
        g.drawString(FULL ? "0.29.3 (full wind-ups)" : "before (0.23.8)", 10, 45);
        g.setColor(new Color(0xe8eaf0));
        g.drawString(FULL ? "now (0.31.8, a little smaller)" : "now (0.31.8)", W + 14, 45);
        g.dispose();
        return img;
    }

    private static void sheet(List<BufferedImage> frames, File f) throws IOException {
        if (frames.isEmpty()) return;
        int cols = 3, tw = frames.get(0).getWidth() / 2, th = frames.get(0).getHeight() / 2, rows = (frames.size() + cols - 1) / cols;
        BufferedImage img = new BufferedImage(cols * tw, rows * th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int i = 0; i < frames.size(); i++) g.drawImage(frames.get(i), (i % cols) * tw, (i / cols) * th, tw, th, null);
        g.dispose();
        ImageIO.write(img, "png", f);
    }
}
