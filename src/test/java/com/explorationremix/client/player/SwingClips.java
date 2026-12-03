package com.explorationremix.client.player;

import com.explorationremix.client.combat.SwingBench;
import com.explorationremix.client.combat.SwingStance;
import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.WeaponProfile;
import com.explorationremix.creature.body.SoftRaster;
import net.minecraft.util.Mth;
import org.joml.Vector3d;
import org.joml.Vector3f;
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
 * Players' attacks seen in third person as clips (2026-12-03, a slow test): each scene drawn four ways, as 0.36.4 drew
 * it (the arm and chest alone, vanilla's swing for anything else) and as 0.36.5 does from the front, and 0.36.5 from
 * the side and from behind (as F5 shows yourself), with an mp4 and a contact sheet per scene.
 * <p>
 * Run with {@code ./gradlew test -PslowTests --tests '*SwingClips' -Dswings.clips=<dir>} ({@code -Dswings.only=chain,blows}
 * for some; {@code -Dswings.fps} (30); {@code -Dswings.slow} plays it that many times slower; {@code -Dplayers.assets} the
 * game's client-extra jar for the textures).
 */
@Tag("slow")
class SwingClips {
    private static final int W = 380, H = 360, SS = 2;
    private static final int SKY = 0x232831, TILE_A = 0x56604f, TILE_B = 0x4b5446;

    /** One player in a scene: drawn as 0.36.4 and as 0.36.5 show them. */
    static final class Actor {
        final PlayerStage.Actor old = new PlayerStage.Actor(false, 21L), now = new PlayerStage.Actor(false, 21L);
        double x, y, z, vx, vy, vz, peak;
        float yaw, headPitch;
        boolean airborne;
        float walk, pos, still, speed;
        /** What it holds in its right hand (a sprite's name), and as what weapon it is swung (null: anything else). */
        String item = "iron_sword";
        WeaponProfile weapon = WeaponProfile.SWORD;
        /** Its swing, and its blow with anything else: when, how (and vanilla's swing of the arm for 0.36.4). */
        SwingBench.Run run;
        SwingStance.Strike strike;
        float strikeAt = -100.0F;
        SwingStance.From strikeFrom = SwingStance.From.NONE;
        int combo;
        /** This frame's pose (0.36.5). */
        final float[] v = new float[SwingStance.N], w = new float[5];
        boolean on;

        Actor() {
            old.d().side = 1.0F;
            now.d().side = 1.0F;
        }

        SwingStance.Context cx(float t) { return new SwingStance.Context(headPitch * Mth.DEG_TO_RAD, t, 1.0F); }

        /** The 0.36.5 body last drawn (the side and back views draw it again). */
        PlayerStage.Mesh lastMesh;

        boolean striking(float t) { return strike != null && t - strikeAt <= SwingStance.length(strike); }

        /** Where the body is at {@code t}, for a swing or blow starting then. */
        SwingStance.From from(float t) {
            if (run != null && !run.over(t)) return SwingBench.from(run, t, cx(t));
            if (striking(t)) {
                float[] fv = new float[SwingStance.N], fw = new float[5];
                SwingStance.strike(strike, strikeFrom, t - strikeAt, cx(t), fv, fw);
                return new SwingStance.From(fv, fw);
            }
            return SwingStance.From.NONE;
        }

        /** A light swing pressed at {@code t}: the next in the chain if the one before is still under way. */
        void light(float t, int combo) {
            SwingStance.From f = from(t);
            this.combo = combo;
            run = SwingBench.swing(weapon, combo, t, f);
            strike = null;
        }

        /** A held press at {@code t}: a strong attack. */
        void strong(float t) {
            light(t, 0);
            run.upgrade(SwingKind.STRONG, t + weapon.holdAt());
        }

        /** A held press at {@code t} in the air: a jump attack (it comes down as the player lands). */
        void jumpAttack(float t) {
            light(t, 0);
            run.upgrade(SwingKind.JUMP, t + weapon.holdAt());
        }

        /** A blow of {@code style} with {@code item} at {@code t}. */
        void blow(float t, SwingStance.Strike style, String item) {
            strikeFrom = from(t);
            this.item = item;
            weapon = null;
            run = null;
            strike = style;
            strikeAt = t;
        }

        void jump() {
            vy = 0.42;
            airborne = true;
            peak = y;
        }
    }

    /** What happens in a scene: called each frame with the time in ticks. */
    interface Script {
        void at(float t, Actor a);
    }

    record Scene(String name, String caption, int ticks, Script script) {}

    private static float frameDt;

    private static boolean once(float t, float at) { return t >= at && t < at + frameDt; }

    // ------------------------------------------------------------------------------------------------ the scenes

    private static List<Scene> scenes() {
        List<Scene> s = new ArrayList<>();
        WeaponProfile sw = WeaponProfile.SWORD, ax = WeaponProfile.AXE;
        float chainS = sw.lightWindup() + sw.lightRecover(), chainA = ax.lightWindup() + ax.lightRecover();
        s.add(new Scene("chain", "a sword's chain: slash, backhand, chop (each pressed as soon as it can be)", 62, (t, a) -> {
            if (once(t, 8.0F)) a.light(t, 0);
            if (once(t, 8.0F + chainS)) a.light(t, 1);
            if (once(t, 8.0F + 2.0F * chainS)) a.light(t, 2);
        }));
        s.add(new Scene("single", "single slashes, each let settle: slash, then a slash again from rest", 64, (t, a) -> {
            if (once(t, 8.0F)) a.light(t, 0);
            if (once(t, 36.0F)) a.light(t, 0);
        }));
        s.add(new Scene("strong", "a sword's strong attack: drawn back, trembling, then the lunge", 56, (t, a) -> {
            if (once(t, 8.0F)) a.strong(t);
        }));
        s.add(new Scene("jump", "a sword's jump attack: jump, blade up, down as the feet land", 60, (t, a) -> {
            if (once(t, 8.0F)) a.jump();
            if (once(t, 10.0F)) a.jumpAttack(t);
        }));
        s.add(new Scene("axe", "an axe's chain: slash, chop", 52, (t, a) -> {
            if (t < 1.0F) {
                a.item = "iron_axe";
                a.weapon = WeaponProfile.AXE;
            }
            if (once(t, 8.0F)) a.light(t, 0);
            if (once(t, 8.0F + chainA)) a.light(t, 1);
        }));
        s.add(new Scene("heave", "an axe's strong attack: heaved up in both hands, then down", 64, (t, a) -> {
            if (t < 1.0F) {
                a.item = "iron_axe";
                a.weapon = WeaponProfile.AXE;
            }
            if (once(t, 8.0F)) a.strong(t);
        }));
        s.add(new Scene("slam", "an axe's jump attack: the slam", 66, (t, a) -> {
            if (t < 1.0F) {
                a.item = "iron_axe";
                a.weapon = WeaponProfile.AXE;
            }
            if (once(t, 8.0F)) a.jump();
            if (once(t, 10.0F)) a.jumpAttack(t);
        }));
        s.add(new Scene("blows", "a fist, a pickaxe, a shovel, a stick (vanilla's attack)", 92, (t, a) -> {
            if (once(t, 6.0F)) a.blow(t, SwingStance.Strike.PUNCH, null);
            if (once(t, 14.0F)) a.blow(t, SwingStance.Strike.PUNCH, null);
            if (once(t, 28.0F)) a.blow(t, SwingStance.Strike.CHOP, "iron_pickaxe");
            if (once(t, 44.0F)) a.blow(t, SwingStance.Strike.JAB, "iron_shovel");
            if (once(t, 60.0F)) a.blow(t, SwingStance.Strike.FOREHAND, "stick");
            if (once(t, 72.0F)) a.blow(t, SwingStance.Strike.FOREHAND, "stick");
        }));
        s.add(new Scene("walking", "walking forward through a chain (the legs keep walking)", 56, (t, a) -> {
            a.speed = t < 46.0F ? 0.2F : 0.0F;
            if (once(t, 8.0F)) a.light(t, 0);
            if (once(t, 8.0F + chainS)) a.light(t, 1);
            if (once(t, 8.0F + 2.0F * chainS)) a.light(t, 2);
        }));
        s.add(new Scene("low", "a chain aimed low (looking 45 degrees down)", 62, (t, a) -> {
            a.headPitch = 45.0F;
            if (once(t, 8.0F)) a.light(t, 0);
            if (once(t, 8.0F + chainS)) a.light(t, 1);
            if (once(t, 8.0F + 2.0F * chainS)) a.light(t, 2);
        }));
        return s;
    }

    // ------------------------------------------------------------------------------------------------ the run

    @Test
    void clips() throws Exception {
        String out = System.getProperty("swings.clips");
        Assumptions.assumeTrue(out != null, "-Dswings.clips=<dir> writes the clips");
        String only = System.getProperty("swings.only", "");
        int fps = Integer.parseInt(System.getProperty("swings.fps", "30"));
        float slow = Float.parseFloat(System.getProperty("swings.slow", "1"));
        File dir = new File(out);
        dir.mkdirs();
        Map<String, SoftRaster.Tex> tex = textures();
        for (Scene sc : scenes()) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(sc.name())) continue;
            run(sc, fps, slow, dir, tex);
        }
    }

    static Map<String, SoftRaster.Tex> textures() throws IOException {
        String jar = System.getProperty("players.assets", "/root/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar");
        Map<String, SoftRaster.Tex> m = new HashMap<>();
        String[][] want = {{"skin", "entity/player/wide/steve"}, {"iron_sword", "item/iron_sword"}, {"iron_axe", "item/iron_axe"},
                {"iron_pickaxe", "item/iron_pickaxe"}, {"iron_shovel", "item/iron_shovel"}, {"stick", "item/stick"}};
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

    /** The four views: from the front on the blade side (0.36.4 and 0.36.5), from the blade side, from behind (as F5 shows it). */
    private static final double[] AZ = {-0.62, -0.62, -Math.PI / 2.0, Math.PI + 0.3};
    private static final String[] LABEL = {"0.36.4", "0.36.5", "0.36.5, side", "0.36.5, behind (F5)"};

    private static void run(Scene sc, int fps, float slow, File dir, Map<String, SoftRaster.Tex> tex) throws Exception {
        File frames = new File(dir, sc.name());
        frames.mkdirs();
        File[] old = frames.listFiles();
        if (old != null) for (File f : old) f.delete();
        float dt = 20.0F / fps / slow;
        frameDt = dt;
        int n = Math.round(sc.ticks() / dt);
        SoftRaster[] r = new SoftRaster[4];
        for (int i = 0; i < 4; i++) r[i] = new SoftRaster(W, H, SS);
        PlayerStage.Mesh mesh = new PlayerStage.Mesh();
        Actor a = new Actor();
        List<BufferedImage> sheet = new ArrayList<>();
        int every = Math.max(1, n / 24);
        double camX = Double.NaN, camZ = Double.NaN;
        float[] grip = new float[3];
        StringBuilder csv = new StringBuilder("t,hx,hy,hz,tx,ty,tz,nx,ny,nz,w\n");
        for (int i = 0; i < n; i++) {
            float t = i * dt;
            sc.script().at(t, a);
            step(a, t, dt);
            if (Double.isNaN(camX)) {
                camX = a.x;
                camZ = a.z;
            } else {
                camX += (a.x - camX) * 0.12;
                camZ += (a.z - camZ) * 0.12;
            }
            for (int view = 0; view < 4; view++) {
                boolean was = view == 0;
                PlayerStage.Actor p = was ? a.old : a.now;
                Vector3d target = new Vector3d(camX, 0.95, camZ);
                double dist = 3.4;
                Vector3d eye = new Vector3d(camX + Math.sin(AZ[view]) * dist, 1.75, camZ + Math.cos(AZ[view]) * dist);
                r[view].camera(eye, target, 52.0);
                r[view].clear(SKY);
                ground(r[view], camX, camZ);
                // (both the 0.36.5 views draw the same body: posed once a frame, its springs stepped once)
                if (view <= 1) {
                    p.x = a.x;
                    p.y = a.y;
                    p.z = a.z;
                    p.yaw = a.yaw;
                    p.headYaw = 0.0F;
                    p.headPitch = a.headPitch;
                    p.walk = Math.min(1.0F, a.walk);
                    p.pos = a.pos;
                    p.holdRight = a.item != null;
                    mesh.clear();
                    p.draw(mesh, t);
                    if (a.item != null && tex.get(a.item) != null) {
                        if (was) {
                            if (a.run != null) SwingBench.oldGrip(a.run, t, p.model.rightArm.xRot, grip);
                            else grip[0] = grip[1] = grip[2] = 0.0F;
                        } else if (a.on) {
                            SwingBench.grip(a.v, a.w, p.model.rightArm.xRot, 1.0F, grip);
                        } else {
                            grip[0] = grip[1] = grip[2] = 0.0F;
                        }
                        PlayerStage.handheld(p, p.model.rightArm, false, tex.get(a.item), mesh, grip);
                        if (view == 1) trace(csv, t, a, PlayerStage.blade(p, p.model.rightArm, false, grip), a.on ? a.w[SwingStance.G_ARM] : 0.0F);
                    }
                    if (view == 1) a.lastMesh = copy(mesh);
                    draw(r[view], mesh, tex.get("skin"));
                } else {
                    draw(r[view], a.lastMesh, tex.get("skin"));
                }
            }
            BufferedImage img = compose(r, sc.caption(), t, slow);
            ImageIO.write(img, "png", new File(frames, String.format("f%04d.png", i)));
            if (i % every == 0 && sheet.size() < 24) sheet.add(img);
        }
        java.nio.file.Files.writeString(new File(dir, sc.name() + "-blade.csv").toPath(), csv);
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%04d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                new File(dir, sc.name() + ".mp4").getPath()).inheritIO().start();
        p.waitFor();
        sheet(sheet, new File(dir, sc.name() + "-sheet.png"));
    }

    /**
     * The blade's handle, tip and the normal of its flat this frame, about the player's feet in their own frame (right, up,
     * forward), for the paths' pictures; {@code w} how much of the swing shows.
     */
    private static void trace(StringBuilder csv, float t, Actor a, Vector3f[] blade, float w) {
        float yr = a.yaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yr), fz = Mth.cos(yr), rx = -Mth.cos(yr), rz = -Mth.sin(yr);
        csv.append(String.format(java.util.Locale.ROOT, "%.3f", t));
        for (int k = 0; k < 3; k++) {
            Vector3f v = blade[k];
            double dx = k < 2 ? v.x - a.x : v.x, dy = k < 2 ? v.y - a.y : v.y, dz = k < 2 ? v.z - a.z : v.z;
            csv.append(String.format(java.util.Locale.ROOT, ",%.4f,%.4f,%.4f", dx * rx + dz * rz, dy, dx * fx + dz * fz));
        }
        csv.append(String.format(java.util.Locale.ROOT, ",%.3f%n", w));
    }

    private static PlayerStage.Mesh copy(PlayerStage.Mesh m) {
        PlayerStage.Mesh c = new PlayerStage.Mesh();
        c.quads.addAll(m.quads);
        return c;
    }

    /** The script's pushes and pulls: its walk, jump and lunge; and what its swing has the body doing this frame. */
    private static void step(Actor a, float t, float dt) {
        double ox = a.x, oz = a.z, oy = a.y;
        float yr = a.yaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yr), fz = Mth.cos(yr);
        // a strong attack's lunge: set to its speed along the way it faces on each of its ticks
        if (a.run != null && a.run.lunging(t)) {
            int k = Math.min(2, (int) (t - a.run.start() - a.run.land()));
            double sp = new double[]{0.42, 0.38, 0.3}[k];
            a.vx = fx * sp;
            a.vz = fz * sp;
        }
        a.x += fx * a.speed * dt + a.vx * dt;
        a.z += fz * a.speed * dt + a.vz * dt;
        boolean landed = false;
        if (a.airborne) {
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
        if (landed && a.run != null && a.run.jump() && a.run.land() < 0.0F) a.run.land(t);
        double moved = Math.sqrt((a.x - ox) * (a.x - ox) + (a.z - oz) * (a.z - oz)) / dt;
        float target = (float) Math.min(1.0, moved * 4.0);
        a.walk += (target - a.walk) * (1.0F - (float) Math.pow(0.6, dt));
        a.pos += Math.min(1.0F, a.walk) * dt;
        a.still = !a.airborne && a.walk < 0.05F ? a.still + dt : 0.0F;

        // 0.36.5: the swing's or the blow's pose
        SwingStance.Context cx = a.cx(t);
        a.on = false;
        boolean jump = false;
        float both = 0.0F;
        if (a.run != null && !a.run.over(t)) {
            a.on = SwingBench.stance(a.run, t, cx, a.v, a.w);
            jump = a.run.jump();
            both = SwingBench.both(a.run, t, a.w[SwingStance.G_ARM]);
        } else if (a.striking(t)) {
            SwingStance.strike(a.strike, a.strikeFrom, t - a.strikeAt, cx, a.v, a.w);
            SwingStance.finish(a.v, cx);
            for (float x : a.w) a.on |= x > 0.001F;
        }
        for (int k = 0; k < 2; k++) {
            boolean was = k == 0;
            PlayerStage.Actor p = was ? a.old : a.now;
            PlayerMotion.Drive d = p.d();
            d.now = t;
            d.walk = Math.min(1.0F, a.walk);
            d.pos = a.pos;
            d.fwd = (float) ((-(a.x - ox) * Mth.sin(yr) + (a.z - oz) * Mth.cos(yr)) / dt);
            d.turn = 0.0F;
            d.ground = !a.airborne;
            d.air = a.airborne;
            d.fallen = a.airborne ? (float) (a.peak - a.y) : 0.0F;
            d.falling = a.airborne && a.y < oy;
            d.still = a.still;
            if (was) {
                d.swing = false;
                boolean swingOn = a.run != null && SwingBench.oldOn(a.run, t);
                d.busy = swingOn;
                SwingBench.Run run = a.run;
                p.setup = swingOn ? m -> SwingBench.oldApply(m, run, t) : null;
                // vanilla's swing of the arm for a blow with anything else (six ticks)
                float at = (t - a.strikeAt) / 6.0F;
                p.attack = a.strike != null && at >= 0.0F && at < 1.0F ? at : 0.0F;
            } else {
                d.swing = a.on;
                d.swingJump = jump;
                d.swBoth = both;
                System.arraycopy(a.v, 0, d.sw, 0, SwingStance.N);
                System.arraycopy(a.w, 0, d.swW, 0, 5);
                d.busy = a.on;
                p.attack = 0.0F;
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    private static void ground(SoftRaster r, double cx, double cz) {
        int x0 = (int) Math.floor(cx) - 8, z0 = (int) Math.floor(cz) - 8;
        double[] uv = {0, 0};
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                int c = ((x + z) & 1) == 0 ? TILE_A : TILE_B;
                double[] p0 = {x, 0, z}, p1 = {x + 1, 0, z}, p2 = {x + 1, 0, z + 1}, p3 = {x, 0, z + 1};
                r.tri(p0, p1, p2, uv, uv, uv, null, c, 0, 1, 0, 0.0);
                r.tri(p0, p2, p3, uv, uv, uv, null, c, 0, 1, 0, 0.0);
            }
    }

    private static void draw(SoftRaster r, PlayerStage.Mesh mesh, SoftRaster.Tex tex) {
        if (mesh == null) return;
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

    private static BufferedImage compose(SoftRaster[] r, String caption, float t, float slow) {
        int top = 30, label = 22;
        BufferedImage img = new BufferedImage(W * 2 + 4, top + 2 * (H + label) + 4, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x15181e));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(new Color(0xc8ccd6));
        g.drawString(caption, 10, 20);
        String time = String.format("%.2f s%s", t / 20.0F, slow != 1.0F ? String.format(" (x%.0f slower)", slow) : "");
        g.setColor(new Color(0x9aa0ac));
        g.drawString(time, img.getWidth() - g.getFontMetrics().stringWidth(time) - 10, 20);
        for (int i = 0; i < 4; i++) {
            int x = (i % 2) * (W + 4), y = top + (i / 2) * (H + label + 4);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
            g.setColor(new Color(i == 0 ? 0xa8acb6 : 0xe8eaf0));
            g.drawString(LABEL[i], x + 8, y + 16);
            g.drawImage(r[i].image(), x, y + label, null);
        }
        g.dispose();
        return img;
    }

    private static void sheet(List<BufferedImage> frames, File f) throws IOException {
        if (frames.isEmpty()) return;
        int cols = 4, tw = frames.get(0).getWidth() / 2, th = frames.get(0).getHeight() / 2, rows = (frames.size() + cols - 1) / cols;
        BufferedImage img = new BufferedImage(cols * tw, rows * th, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        for (int i = 0; i < frames.size(); i++) g.drawImage(frames.get(i), (i % cols) * tw, (i / cols) * th, tw, th, null);
        g.dispose();
        ImageIO.write(img, "png", f);
    }
}
