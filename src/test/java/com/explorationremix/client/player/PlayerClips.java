package com.explorationremix.client.player;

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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Players' third-person moves as clips (2026-12-03, a slow test): each scene drawn twice side by side, vanilla's player
 * and the player as {@link PlayerMotion} moves them, on vanilla's model with the default skin, with an mp4 and a
 * contact sheet per scene.
 * <p>
 * Run with {@code ./gradlew test -PslowTests --tests '*PlayerClips' -Dplayers.clips=<dir>} ({@code -Dplayers.only=climb,eat}
 * for some; {@code -Dplayers.fps} (30); {@code -Dplayers.assets} the game's client-extra jar for the textures).
 */
@Tag("slow")
class PlayerClips {
    private static final int W = 440, H = 420, SS = 2;
    private static final int SKY = 0x232831, TILE_A = 0x56604f, TILE_B = 0x4b5446, WALL = 0x5d6066;

    /** One player in a scene, as the script moves them: drawn as vanilla's and as the new moves'. */
    static final class Actor {
        final PlayerStage.Actor before, after;
        final PlayerMotion.Drive d;
        double x, y, z, vx, vy, vz;
        float yaw, headYaw, headPitch;
        /** How fast the script walks it forward (blocks a tick) and turns it (degrees a tick, to its right). */
        float speed, turnRate;
        boolean sprint;
        /** On a ladder: how fast the script climbs it (blocks a tick, up positive). */
        boolean ladder;
        float climbRate;
        /** What it holds in its right hand (a sprite's name), and what it is doing with it. */
        String item;
        int use;
        float useFrom, useLen;
        double peak;
        boolean airborne;
        float walk, pos, still, lastT;

        Actor(long seed, double x, double y, double z, float yaw) {
            before = new PlayerStage.Actor(true, seed);
            after = new PlayerStage.Actor(false, seed);
            d = after.d();
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.peak = y;
            this.airborne = y > 0.0;
        }

        /** A blow lands from {@code front} along its front and {@code side} to its right: a jolt, and vanilla's knockback. */
        void hit(float front, float side) {
            PlayerMotion.jolt(after.motion, front, side, 1.0F);
            float yr = yaw * Mth.DEG_TO_RAD;
            double fx = -Mth.sin(yr), fz = Mth.cos(yr), rx = -Mth.cos(yr), rz = -Mth.sin(yr);
            vx = -(fx * front + rx * side) * 0.4;
            vz = -(fz * front + rz * side) * 0.4;
            vy = 0.36;
            airborne = true;
            // vanilla flings the limbs as it is hurt
            walk = 1.0F;
        }
    }

    /** What happens in a scene, tick by tick (called each frame with the time in ticks). */
    interface Script {
        void at(float t, List<Actor> a);
    }

    record Scene(String name, String caption, int ticks, List<Actor> actors, double az, double height, double dist, double fov, Script script) {}

    private static boolean once(float t, float at, float dt) {
        return t >= at && t < at + dt;
    }

    private static float frameDt;

    // ------------------------------------------------------------------------------------------------ the scenes

    private static List<Scene> scenes() {
        List<Scene> s = new ArrayList<>();
        s.add(new Scene("walk", "walking, a turn, a sprint, a stop", 200, List.of(new Actor(11L, 0.0, 0.0, -3.0, 0.0F)), 1.25, 1.2, 4.6, 50.0,
                (t, a) -> {
                    Actor p = a.get(0);
                    p.turnRate = t >= 40.0F && t < 85.0F ? 4.0F : 0.0F;
                    p.sprint = t >= 85.0F && t < 135.0F;
                    p.speed = t < 135.0F ? (p.sprint ? 0.28F : 0.216F) : 0.0F;
                }));
        s.add(new Scene("climb", "climbing a ladder, holding still on it, climbing down", 180, List.of(new Actor(12L, 0.5, 0.0, 0.49, 180.0F)), 0.95, 1.4,
                3.6, 55.0, (t, a) -> {
                    Actor p = a.get(0);
                    p.ladder = true;
                    p.headPitch = -18.0F;
                    if (t < 12.0F) p.climbRate = 0.0F;
                    else if (t < 60.0F) p.climbRate = 0.1176F;
                    else if (t < 95.0F) p.climbRate = 0.0F;
                    else p.climbRate = p.y > 0.0 ? -0.15F : 0.0F;
                }));
        s.add(new Scene("eat", "eating bread, then drinking a honey bottle", 150, List.of(new Actor(13L, 0.0, 0.0, 0.0, 0.0F)), 0.5, 1.4, 2.6, 50.0,
                (t, a) -> {
                    Actor p = a.get(0);
                    p.headPitch = 8.0F;
                    if (t < 50.0F) {
                        p.item = "bread";
                        p.use = t >= 10.0F && t < 42.0F ? PlayerMotion.EAT : PlayerMotion.NONE;
                        p.useFrom = 10.0F;
                        p.useLen = 32.0F;
                    } else {
                        p.item = "honey_bottle";
                        p.use = t >= 60.0F && t < 100.0F ? PlayerMotion.DRINK : PlayerMotion.NONE;
                        p.useFrom = 60.0F;
                        p.useLen = 40.0F;
                    }
                }));
        s.add(new Scene("land", "dropping 2, 4 and 9 blocks", 200, List.of(new Actor(14L, 0.0, 2.0, 0.0, 90.0F)), 0.0, 1.1, 4.2, 50.0, (t, a) -> {
            Actor p = a.get(0);
            if (once(t, 55.0F, frameDt)) {
                p.y = 4.0;
                p.airborne = true;
                p.peak = p.y;
            }
            if (once(t, 115.0F, frameDt)) {
                p.y = 9.0;
                p.airborne = true;
                p.peak = p.y;
            }
            // stepping off forward
            p.speed = p.airborne ? 0.12F : 0.0F;
        }));
        s.add(new Scene("fall", "a long fall: arms out, then waving, then the landing", 90, List.of(new Actor(15L, 0.0, 26.0, 0.0, 30.0F)), 0.7, 1.2,
                4.4, 55.0, (t, a) -> {}));
        s.add(new Scene("idle", "two players standing: breathing, weight shifted from foot to foot", 260,
                List.of(new Actor(16L, -0.7, 0.0, 0.0, 15.0F), new Actor(17L, 0.7, 0.0, 0.0, -15.0F)), 0.0, 1.3, 4.6, 45.0, (t, a) -> {}));
        s.add(new Scene("hurt", "hit from the front, from the right, from behind on the left", 130, List.of(new Actor(18L, 0.0, 0.0, 0.0, 0.0F)), 0.95, 1.3,
                4.2, 50.0, (t, a) -> {
                    Actor p = a.get(0);
                    if (once(t, 15.0F, frameDt)) p.hit(1.0F, 0.0F);
                    if (once(t, 55.0F, frameDt)) p.hit(0.0F, 1.0F);
                    if (once(t, 95.0F, frameDt)) p.hit(-0.7F, -0.7F);
                }));
        return s;
    }

    // ------------------------------------------------------------------------------------------------ the run

    @Test
    void clips() throws Exception {
        String out = System.getProperty("players.clips");
        Assumptions.assumeTrue(out != null, "-Dplayers.clips=<dir> writes the clips");
        String only = System.getProperty("players.only", "");
        int fps = Integer.parseInt(System.getProperty("players.fps", "30"));
        File dir = new File(out);
        dir.mkdirs();
        Map<String, SoftRaster.Tex> tex = textures();
        for (Scene sc : scenes()) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(sc.name())) continue;
            run(sc, fps, dir, tex);
        }
    }

    private static Map<String, SoftRaster.Tex> textures() throws IOException {
        String jar = System.getProperty("players.assets", "/root/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar");
        Map<String, SoftRaster.Tex> m = new HashMap<>();
        String[][] want = {{"skin", "entity/player/wide/steve"}, {"bread", "item/bread"}, {"honey_bottle", "item/honey_bottle"},
                {"ladder", "block/ladder"}};
        try (ZipFile z = new ZipFile(jar)) {
            for (String[] w : want) {
                ZipEntry e = z.getEntry("assets/minecraft/textures/" + w[1] + ".png");
                if (e == null) continue;
                try (InputStream in = z.getInputStream(e)) {
                    m.put(w[0], SoftRaster.Tex.load(in));
                }
            }
        }
        return m;
    }

    private static void run(Scene sc, int fps, File dir, Map<String, SoftRaster.Tex> tex) throws Exception {
        File frames = new File(dir, sc.name());
        frames.mkdirs();
        File[] old = frames.listFiles();
        if (old != null) for (File f : old) f.delete();
        float dt = 20.0F / fps;
        frameDt = dt;
        int n = Math.round(sc.ticks() / dt);
        SoftRaster before = new SoftRaster(W, H, SS), after = new SoftRaster(W, H, SS);
        PlayerStage.Mesh mesh = new PlayerStage.Mesh();
        double camX = Double.NaN, camY = 0.0, camZ = Double.NaN;
        List<BufferedImage> sheet = new ArrayList<>();
        int every = Math.max(1, n / 24);
        for (int i = 0; i < n; i++) {
            float t = i * dt;
            sc.script().at(t, sc.actors());
            for (Actor a : sc.actors()) step(a, t, dt);
            double mx = 0.0, my = 0.0, mz = 0.0;
            for (Actor a : sc.actors()) {
                mx += a.x / sc.actors().size();
                my += a.y / sc.actors().size();
                mz += a.z / sc.actors().size();
            }
            if (Double.isNaN(camX)) {
                camX = mx;
                camY = my;
                camZ = mz;
            } else {
                camX += (mx - camX) * 0.15;
                camY = my;
                camZ += (mz - camZ) * 0.15;
            }
            Vector3d target = new Vector3d(camX, camY + sc.height() * 0.7, camZ);
            Vector3d eye = new Vector3d(camX + Math.sin(sc.az()) * sc.dist(), camY + sc.height() + 0.4, camZ + Math.cos(sc.az()) * sc.dist());
            for (int side = 0; side < 2; side++) {
                SoftRaster r = side == 0 ? before : after;
                r.camera(eye, target, sc.fov());
                r.clear(SKY);
                ground(r, camX, camZ);
                if (sc.name().equals("climb")) ladder(r, tex.get("ladder"));
                for (Actor a : sc.actors()) {
                    PlayerStage.Actor p = side == 0 ? a.before : a.after;
                    p.x = a.x;
                    p.y = a.y;
                    p.z = a.z;
                    p.yaw = a.yaw;
                    p.headYaw = a.headYaw;
                    p.headPitch = a.headPitch;
                    p.walk = Math.min(1.0F, a.walk);
                    p.pos = a.pos;
                    p.holdRight = a.item != null;
                    mesh.clear();
                    p.draw(mesh, t);
                    if (a.item != null && tex.get(a.item) != null) PlayerStage.held(p, p.model.rightArm, false, tex.get(a.item), mesh);
                    draw(r, mesh, tex.get("skin"));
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

    /** The script's pushes and pulls on where it is: walking and turning, climbing, falling and landing, knocked back. */
    private static void step(Actor a, float t, float dt) {
        PlayerMotion.Drive d = a.d;
        double ox = a.x, oz = a.z, oy = a.y;
        a.yaw += a.turnRate * dt;
        float yr = a.yaw * Mth.DEG_TO_RAD;
        a.x += -Mth.sin(yr) * a.speed * dt + a.vx * dt;
        a.z += Mth.cos(yr) * a.speed * dt + a.vz * dt;
        boolean landed = false;
        if (a.ladder) {
            a.y = Math.max(0.0, a.y + a.climbRate * dt);
            a.airborne = false;
            a.peak = a.y;
        } else if (a.airborne) {
            a.y += a.vy * dt;
            a.vy = (a.vy - 0.08 * dt) * Math.pow(0.98, dt);
            a.peak = Math.max(a.peak, a.y);
            if (a.y <= 0.0) {
                a.y = 0.0;
                a.vy = 0.0;
                a.airborne = false;
                landed = true;
            }
        }
        double keep = Math.pow(a.airborne ? 0.91 : 0.546, dt);
        a.vx *= keep;
        a.vz *= keep;
        // vanilla's walk: how far it moved (four times the blocks a tick, at most 1), eased in
        double moved = Math.sqrt((a.x - ox) * (a.x - ox) + (a.z - oz) * (a.z - oz)) / dt;
        float target = (float) Math.min(1.0, moved * 4.0);
        a.walk += (target - a.walk) * (1.0F - (float) Math.pow(0.6, dt));
        a.pos += Math.min(1.0F, a.walk) * dt;
        boolean ground = !a.airborne && !(a.ladder && a.y > 0.0);
        a.still = ground && a.walk < 0.05F ? a.still + dt : 0.0F;

        d.now = t;
        d.walk = Math.min(1.0F, a.walk);
        d.pos = a.pos;
        d.fwd = (float) ((-(a.x - ox) * Mth.sin(yr) + (a.z - oz) * Mth.cos(yr)) / dt);
        d.turn = a.turnRate;
        d.sprint = a.sprint;
        d.ground = ground;
        d.climb = a.ladder && a.y > 0.0;
        d.climbY = (float) a.y;
        d.air = a.airborne;
        d.fallen = a.airborne ? (float) (a.peak - a.y) : 0.0F;
        d.falling = a.airborne && a.y < oy;
        d.still = a.still;
        d.use = a.use;
        d.useTicks = a.use != PlayerMotion.NONE ? Math.min(a.useLen, t - a.useFrom) : 0.0F;
        d.useLen = a.useLen;
        d.useRight = true;
        if (landed) {
            double drop = a.peak;
            float depth = PlayerMoves.landing(drop, true);
            if (depth > 0.0F) {
                d.landAt = t;
                d.landDepth = depth;
            }
            a.peak = 0.0;
        }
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

    /** A wall with a ladder up it, the ladder on the face of the block the climber is in (x 0 to 1, along z 0). */
    private static void ladder(SoftRaster r, SoftRaster.Tex tex) {
        double[] uv = {0, 0};
        for (int y = 0; y < 8; y++) {
            for (int x = -2; x < 3; x++) {
                double[] a = {x, y, 0}, b = {x + 1, y, 0}, c = {x + 1, y + 1, 0}, dd = {x, y + 1, 0};
                int col = ((x + y) & 1) == 0 ? WALL : 0x54575c;
                r.tri(a, b, c, uv, uv, uv, null, col, 0, 0, 1, 0.0);
                r.tri(a, c, dd, uv, uv, uv, null, col, 0, 0, 1, 0.0);
            }
            if (tex == null) continue;
            double z = 0.05;
            double[] a = {0, y, z}, b = {1, y, z}, c = {1, y + 1, z}, dd = {0, y + 1, z};
            double[] ua = {1, 1}, ub = {0, 1}, uc = {0, 0}, ud = {1, 0};
            r.tri(a, b, c, ua, ub, uc, tex, 0, 0, 0, 1, 0.0);
            r.tri(a, c, dd, ua, uc, ud, tex, 0, 0, 0, 1, 0.0);
        }
    }

    private static void draw(SoftRaster r, PlayerStage.Mesh mesh, SoftRaster.Tex tex) {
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
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(new Color(0xc8ccd6));
        g.drawString(caption, 10, 21);
        String time = String.format("%.1f s", t / 20.0F);
        g.setColor(new Color(0x9aa0ac));
        g.drawString(time, img.getWidth() - g.getFontMetrics().stringWidth(time) - 10, 21);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        g.setColor(new Color(0xb8bcc6));
        g.drawString("vanilla", 10, 45);
        g.setColor(new Color(0xe8eaf0));
        g.drawString("now", W + 14, 45);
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
