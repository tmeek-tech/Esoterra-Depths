package com.explorationremix.client.foes;

import com.explorationremix.combat.foes.FoeKind;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.creature.body.SoftRaster;
import net.minecraft.client.model.geom.ModelPart;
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
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Pictures of the armed mobs' moves (0.33.4, Taran 2026-12-02), drawn with no game running (as {@link FoeClips}): a
 * sword zombie's chain of cuts, its thrust and its guard taking a block and a parry; a vindicator's chops and its heave,
 * a hit and a miss; a sword skeleton's; and the Nether's (0.34.0): a brute's chop and two-handed heaves, a piglin's cuts,
 * thrust and guard, a wither skeleton's, a zombified piglin's. Each frame from two sides: before it, a little to its blade side, and side on.
 * Run with {@code ./gradlew test -PslowTests --tests '*ArmedClips' -Dfoes.clips=<dir>} (and {@code -Dfoes.only=} a scene;
 * {@code -Dfoes.window=<from>,<to>} in seconds draws only that stretch of it, every frame of it on the sheet;
 * {@code -Dfoes.debugArms=true} prints its arms' angles each frame to the test's output).
 */
@Tag("slow")
class ArmedClips {
    private static final int W = 420, H = 380, SS = 2;
    private static final int SKY = 0x232831;

    interface Script {
        /** What the mob does at {@code t} (ticks): its drive set, and how fast it walks forward. */
        float at(float t, FoePoses.Drive d);
    }

    record Scene(String name, String caption, FoeKind kind, long seed, int ticks, String item, Script script) {}

    private static List<Scene> scenes() {
        List<Scene> s = new ArrayList<>();
        s.add(new Scene("armed-zombie", "a sword zombie: three cuts, a thrust, its guard (a block, then a parry)", FoeKind.ZOMBIE, 3L, 160,
                "iron_sword", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.SWORD;
            d.guardFlick = 0.0F;
            if (FoeStage.move(d, t, 14.0F, FoeMove.SLASH, 7, 3, 4) && t < 28.0F) return 0.0F;
            if (FoeStage.move(d, t, 28.0F, FoeMove.BACKHAND, 6, 3, 4) && t < 41.0F) return 0.0F;
            if (FoeStage.move(d, t, 41.0F, FoeMove.SLASH, 6, 3, 10) && t < 60.0F) return 0.0F;
            if (FoeStage.move(d, t, 66.0F, FoeMove.THRUST, 16, 4, 12) && t < 98.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.3F : 0.0F;
            if (t >= 104.0F && t < 132.0F) {
                guard(d, t - 104.0F, 24);
                d.guardFlick = flick(t - 110.0F, false) + flick(t - 118.0F, true);
                return 0.0F;
            }
            FoeStage.idle(d);
            return t < 14.0F ? 0.06F : 0.0F;
        }));
        s.add(new Scene("armed-vindicator", "a vindicator's axe: two chops, a heave that lands, a heave that misses", FoeKind.VINDICATOR, 5L, 150,
                "iron_axe", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.AXE;
            if (FoeStage.move(d, t, 10.0F, FoeMove.HACK, 9, 3, 5) && t < 27.0F) return 0.0F;
            if (FoeStage.move(d, t, 27.0F, FoeMove.HACK, 7, 3, 11) && t < 48.0F) return 0.0F;
            if (FoeStage.move(d, t, 54.0F, FoeMove.HEAVE, 18, 4, 14) && t < 90.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.25F : 0.0F;
            if (FoeStage.move(d, t, 96.0F, FoeMove.HEAVE, 18, 4, 26)) return d.phase == FoeMove.Phase.STRIKE ? 0.25F : 0.0F;
            FoeStage.idle(d);
            return 0.0F;
        }));
        s.add(new Scene("armed-skeleton", "a sword skeleton: a thrust that misses, two cuts, its guard", FoeKind.SKELETON, 9L, 130,
                "iron_sword", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.SWORD;
            d.guardFlick = 0.0F;
            if (FoeStage.move(d, t, 8.0F, FoeMove.THRUST, 16, 4, 22) && t < 50.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.3F : 0.0F;
            if (FoeStage.move(d, t, 56.0F, FoeMove.SLASH, 7, 3, 4) && t < 70.0F) return 0.0F;
            if (FoeStage.move(d, t, 70.0F, FoeMove.BACKHAND, 6, 3, 10) && t < 89.0F) return 0.0F;
            if (t >= 94.0F && t < 122.0F) {
                guard(d, t - 94.0F, 24);
                d.guardFlick = flick(t - 100.0F, false);
                return 0.0F;
            }
            FoeStage.idle(d);
            return 0.0F;
        }));
        s.add(new Scene("armed-brute", "a piglin brute's golden axe (0.34.0): a chop, a heave in both hands that lands, one that misses",
                FoeKind.PIGLIN_BRUTE, 12L, 130, "golden_axe", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.AXE;
            if (FoeStage.move(d, t, 10.0F, FoeMove.HACK, 9, 3, 11) && t < 33.0F) return 0.0F;
            if (FoeStage.move(d, t, 38.0F, FoeMove.HEAVE, 18, 4, 14) && t < 74.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.25F : 0.0F;
            if (FoeStage.move(d, t, 80.0F, FoeMove.HEAVE, 18, 4, 26)) return d.phase == FoeMove.Phase.STRIKE ? 0.25F : 0.0F;
            FoeStage.idle(d);
            return 0.0F;
        }));
        s.add(new Scene("armed-piglin", "a piglin's golden sword (0.34.0): two cuts, a thrust, its guard taking a block",
                FoeKind.PIGLIN, 14L, 120, "golden_sword", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.SWORD;
            d.guardFlick = 0.0F;
            if (FoeStage.move(d, t, 8.0F, FoeMove.SLASH, 7, 3, 4) && t < 22.0F) return 0.0F;
            if (FoeStage.move(d, t, 22.0F, FoeMove.BACKHAND, 6, 3, 10) && t < 41.0F) return 0.0F;
            if (FoeStage.move(d, t, 46.0F, FoeMove.THRUST, 16, 4, 12) && t < 78.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.3F : 0.0F;
            if (t >= 84.0F && t < 112.0F) {
                guard(d, t - 84.0F, 24);
                d.guardFlick = flick(t - 90.0F, false);
                return 0.0F;
            }
            FoeStage.idle(d);
            return 0.0F;
        }));
        s.add(new Scene("armed-wither", "a wither skeleton's stone sword (0.34.0): a thrust, two cuts",
                FoeKind.WITHER_SKELETON, 16L, 90, "stone_sword", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.SWORD;
            if (FoeStage.move(d, t, 8.0F, FoeMove.THRUST, 16, 4, 12) && t < 40.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.3F : 0.0F;
            if (FoeStage.move(d, t, 46.0F, FoeMove.SLASH, 7, 3, 4) && t < 60.0F) return 0.0F;
            if (FoeStage.move(d, t, 60.0F, FoeMove.BACKHAND, 6, 3, 10) && t < 79.0F) return 0.0F;
            FoeStage.idle(d);
            return 0.0F;
        }));
        s.add(new Scene("armed-zombified", "a zombified piglin's golden sword (0.34.0): a cut, a thrust, walking in",
                FoeKind.ZOMBIFIED_PIGLIN, 18L, 90, "golden_sword", (t, d) -> {
            d.aggressive = true;
            d.armed = FoePoses.SWORD;
            if (FoeStage.move(d, t, 20.0F, FoeMove.SLASH, 7, 3, 10) && t < 40.0F) return 0.0F;
            if (FoeStage.move(d, t, 46.0F, FoeMove.THRUST, 16, 4, 12) && t < 78.0F) return d.phase == FoeMove.Phase.STRIKE ? 0.3F : 0.0F;
            FoeStage.idle(d);
            return t < 20.0F ? 0.06F : 0.0F;
        }));
        return s;
    }

    /** Its guard {@code el} ticks up, told to last {@code len}. */
    private static void guard(FoePoses.Drive d, float el, int len) {
        d.move = FoeMove.GUARD;
        d.phase = FoeMove.Phase.STRIKE;
        d.el = el;
        d.len = len;
    }

    /** A blow on its guard {@code t} ticks ago, as GuardClient shows it: a parry flicks it out, a block knocks it back. */
    private static float flick(float t, boolean parry) {
        if (t < 0.0F || t > 12.0F) return 0.0F;
        float out = parry ? 1.5F : 1.0F, back = parry ? 5.0F : 4.0F;
        float k;
        if (t < out) {
            float a = 1.0F - t / out;
            k = 1.0F - a * a * a;
        } else {
            float x = Mth.clamp((t - out) / back, 0.0F, 1.0F);
            k = 1.0F - x * x * (3.0F - 2.0F * x);
        }
        return parry ? k : -0.4F * k;
    }

    @Test
    void clips() throws Exception {
        String out = System.getProperty("foes.clips");
        Assumptions.assumeTrue(out != null, "-Dfoes.clips=<dir> writes the clips");
        String only = System.getProperty("foes.only", "");
        int fps = Integer.parseInt(System.getProperty("foes.fps", "30"));
        File dir = new File(out);
        dir.mkdirs();
        String jar = System.getProperty("foes.assets", "/root/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar");
        try (ZipFile z = new ZipFile(jar)) {
            for (Scene sc : scenes()) {
                if (!only.isEmpty() && !List.of(only.split(",")).contains(sc.name())) continue;
                run(sc, fps, dir, load(z, "entity/" + FoeStage.build(sc.kind()).texture), load(z, "item/" + sc.item()));
            }
        }
    }

    private static SoftRaster.Tex load(ZipFile z, String path) throws IOException {
        ZipEntry e = z.getEntry("assets/minecraft/textures/" + path + ".png");
        if (e == null) throw new IOException("no " + path);
        try (InputStream in = z.getInputStream(e)) {
            return SoftRaster.Tex.load(in);
        }
    }

    private static void run(Scene sc, int fps, File dir, SoftRaster.Tex tex, SoftRaster.Tex item) throws Exception {
        File frames = new File(dir, sc.name());
        frames.mkdirs();
        for (File f : frames.listFiles()) f.delete();
        float dt = 20.0F / fps;
        int n = Math.round(sc.ticks() / dt);
        FoeStage.Mob mob = new FoeStage.Mob(sc.kind(), sc.seed(), false);
        mob.yaw = 0.0F;
        SoftRaster[] views = {new SoftRaster(W, H, SS), new SoftRaster(W, H, SS)};
        double[] az = {-0.55, -Math.PI / 2.0};
        String[] labels = {"before it, to its blade side", "side on"};
        FoeStage.Mesh mesh = new FoeStage.Mesh();
        List<BufferedImage> sheet = new ArrayList<>();
        String[] window = System.getProperty("foes.window", "").split(",");
        float from = window.length == 2 ? Float.parseFloat(window[0]) * 20.0F : 0.0F, to = window.length == 2 ? Float.parseFloat(window[1]) * 20.0F : sc.ticks();
        int every = Math.max(1, Math.round((to - from) / dt) / 24);
        double z = 0.0;
        for (int i = 0; i < n; i++) {
            float t = i * dt;
            FoePoses.Drive d = mob.d;
            float speed = sc.script().at(t, d);
            double moved = speed * dt;
            z += moved;
            float target = (float) Math.min(1.0, speed * 4.0);
            d.walk += (target - d.walk) * (1.0F - (float) Math.pow(0.6, dt));
            d.pos += d.walk * dt;
            d.now = t;
            d.ground = true;
            mob.z = z;
            mob.age = t;
            if (t < from || t > to) continue;
            BufferedImage[] img = new BufferedImage[2];
            for (int v = 0; v < 2; v++) {
                SoftRaster r = views[v];
                double ty = 1.15;
                Vector3d at = new Vector3d(0.0, ty, z + 0.3);
                Vector3d eye = new Vector3d(Math.sin(az[v]) * 4.2, 1.6, z + 0.3 + Math.cos(az[v]) * 4.2);
                r.camera(eye, at, 50.0);
                r.clear(SKY);
                FoeClips.ground(r, 0.0, z);
                mesh.clear();
                mob.draw(mesh);
                boolean shown = sc.kind() != FoeKind.VINDICATOR || d.aggressive;
                if (shown) {
                    ModelPart arm = mob.body.part(d.leftHanded ? "left_arm" : "right_arm");
                    float[] grip = new float[3];
                    FoePoses.grip(mob.motion, arm.xRot, grip);
                    FoeStage.held(mob, arm, d.leftHanded, item, mesh, grip);
                }
                FoeClips.draw(r, mesh, tex);
                if (v == 0 && Boolean.getBoolean("foes.debugArms")) {
                    ModelPart ra = mob.body.part("right_arm"), la = mob.body.part("left_arm");
                    System.out.printf("t %.1f %s %s  R %.2f %.2f %.2f  L %.2f %.2f %.2f%n", t, d.move, d.phase, ra.xRot, ra.yRot, ra.zRot, la.xRot, la.yRot, la.zRot);
                }
                img[v] = r.image();
            }
            BufferedImage frame = compose(img, labels, sc.caption(), t, d);
            ImageIO.write(frame, "png", new File(frames, String.format("f%04d.png", i)));
            if (Math.round((t - from) / dt) % every == 0 && sheet.size() < 24) sheet.add(frame);
        }
        if (window.length == 2) {
            FoeClips.sheet(sheet, new File(dir, sc.name() + "-sheet.png"));
            return;
        }
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%04d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                new File(dir, sc.name() + ".mp4").getPath()).inheritIO().start();
        p.waitFor();
        FoeClips.sheet(sheet, new File(dir, sc.name() + "-sheet.png"));
    }

    private static BufferedImage compose(BufferedImage[] views, String[] labels, String caption, float t, FoePoses.Drive d) {
        int top = 54;
        BufferedImage img = new BufferedImage(W * 2 + 4, H + top, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x15181e));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        for (int v = 0; v < 2; v++) g.drawImage(views[v], v * (W + 4), top, null);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(new Color(0xc8ccd6));
        g.drawString(caption, 10, 21);
        String now = String.format("%.1f s  %s %s", t / 20.0F, d.move == FoeMove.NONE ? "" : d.move.name().toLowerCase(),
                d.move == FoeMove.NONE ? "ready" : d.phase.name().toLowerCase());
        g.setColor(new Color(0x9aa0ac));
        g.drawString(now, img.getWidth() - g.getFontMetrics().stringWidth(now) - 10, 21);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 14));
        g.setColor(new Color(0xe8eaf0));
        for (int v = 0; v < 2; v++) g.drawString(labels[v], v * (W + 4) + 10, 45);
        g.dispose();
        return img;
    }
}
