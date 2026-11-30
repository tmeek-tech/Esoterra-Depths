package com.explorationremix.creature.body;

import com.explorationremix.creature.choir.ChoirActs;
import com.explorationremix.creature.choir.ChoirBody;
import com.explorationremix.creature.choir.ChoirPose;
import com.explorationremix.creature.choir.ChoirRig;
import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Stills of the Hollow Choir (the remake, 0.26.3) in each of its acts, drawn with its real texture and glow on a dim
 * deepslate floor, and a strip of it walking, laid out on contact sheets to judge how it looks before the game. Runs
 * only when asked: {@code ./gradlew test --tests '*ChoirClips*' -PslowTests -Dchoir.clips=<dir>} (and
 * -Dchoir.only=sweep,stab to draw some, -Dchoir.cam=front,side,low,top for the views, -Dchoir.size=480x300).
 */
@Tag("slow")
class ChoirClips {
    record Shot(String name, int act, int phase, int side, int tick, double mf, double ml) {}

    static List<Shot> shots() {
        List<Shot> s = new ArrayList<>();
        int sw = ChoirActs.wind(ChoirActs.SWEEP, 1);
        s.add(new Shot("rest", ChoirActs.STALK, 1, 1, 10, 0, 0));
        s.add(new Shot("sweep-drawn", ChoirActs.SWEEP, 1, 1, sw - 1, 0, 0));
        s.add(new Shot("sweep-across", ChoirActs.SWEEP, 1, 1, sw + 2, 0, 0));
        int st = ChoirActs.wind(ChoirActs.STAB, 1);
        s.add(new Shot("stab-raised", ChoirActs.STAB, 1, -1, st - 1, 6, -1));
        s.add(new Shot("stab-stuck", ChoirActs.STAB, 1, -1, st + 6, 6, -1));
        int sl = ChoirActs.wind(ChoirActs.SLAM, 1);
        s.add(new Shot("slam-reared", ChoirActs.SLAM, 1, 1, sl - 1, 4, 0));
        s.add(new Shot("slam-down", ChoirActs.SLAM, 1, 1, sl + 8, 4, 0));
        int bi = ChoirActs.wind(ChoirActs.BITE, 1);
        s.add(new Shot("bite-open", ChoirActs.BITE, 1, 1, bi - 1, 0, 0));
        s.add(new Shot("bite-snap", ChoirActs.BITE, 1, 1, bi + 2, 0, 0));
        int ta = ChoirActs.wind(ChoirActs.TAIL, 1);
        s.add(new Shot("tail-drawn", ChoirActs.TAIL, 1, 1, ta - 1, 0, 0));
        s.add(new Shot("tail-across", ChoirActs.TAIL, 1, 1, ta + 3, 0, 0));
        s.add(new Shot("breath", ChoirActs.BREATH, 1, 1, ChoirActs.wind(ChoirActs.BREATH, 1) + 10, 0, 0));
        s.add(new Shot("song", ChoirActs.SONG, 2, 1, ChoirActs.wind(ChoirActs.SONG, 2) + 2, 0, 0));
        s.add(new Shot("charge", ChoirActs.CHARGE, 2, 1, ChoirActs.wind(ChoirActs.CHARGE, 2) - 2, 0, 0));
        s.add(new Shot("bloom", ChoirActs.BLOOM, 3, 1, ChoirActs.wind(ChoirActs.BLOOM, 3) + 1, 0, 0));
        s.add(new Shot("recoil", ChoirActs.RECOIL, 1, 1, 4, 0, 0));
        s.add(new Shot("stall", ChoirActs.STALL, 1, 1, 4, 0, 0));
        s.add(new Shot("cracked", ChoirActs.CRACKED, 1, 1, ChoirActs.CRASH + 20, 0, 0));
        s.add(new Shot("rise", ChoirActs.RISE, 1, 1, 12, 0, 0));
        s.add(new Shot("dazed", ChoirActs.DAZED, 2, 1, 20, 0, 0));
        s.add(new Shot("phase", ChoirActs.PHASE, 2, 1, 30, 0, 0));
        s.add(new Shot("landing", ChoirActs.ENTER, 1, 1, 4, 0, 0));
        s.add(new Shot("entrance-song", ChoirActs.ENTER, 1, 1, ChoirActs.LAND + ChoirActs.LAND_RISE + 20, 0, 0));
        s.add(new Shot("dying", ChoirActs.DEATH, 3, 1, 18, 0, 0));
        return s;
    }

    /** Views: where the eye is, relative to its middle on the floor as it faces south (+z), and what it looks at. */
    static Vector3d[] view(String cam) {
        return switch (cam) {
            case "side" -> new Vector3d[]{new Vector3d(15, 3.2, 0.5), new Vector3d(0, 2.6, 0.5)};
            case "low" -> new Vector3d[]{new Vector3d(-2.5, 1.62, 8.5), new Vector3d(0, 3.4, 0)};
            case "top" -> new Vector3d[]{new Vector3d(0.01, 17, 1), new Vector3d(0, 0, 1)};
            case "back" -> new Vector3d[]{new Vector3d(-7, 5, -11), new Vector3d(0, 2.5, -0.5)};
            default -> new Vector3d[]{new Vector3d(8, 4.5, 10.5), new Vector3d(0, 2.6, 0.8)};
        };
    }

    @Test
    void clips() throws Exception {
        String out = System.getProperty("choir.clips");
        Assumptions.assumeTrue(out != null, "no clip directory given");
        File dir = new File(out);
        dir.mkdirs();
        String only = System.getProperty("choir.only", "");
        String[] cams = System.getProperty("choir.cam", "front,side").split(",");
        String[] size = System.getProperty("choir.size", "480x300").split("x");
        int w = Integer.parseInt(size[0]), h = Integer.parseInt(size[1]);
        String base = "src/main/resources/assets/explorationremix/textures/entity/hollow_choir/hollow_choir";
        SoftRaster.Tex tex = SoftRaster.Tex.load(new File(base + ".png"));
        SoftRaster.Tex glow = SoftRaster.Tex.load(new File(base + "_glow.png"));
        ChoirRig rig = ChoirRig.shared();

        List<BufferedImage> tiles = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (Shot s : shots()) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(s.name)) continue;
            ChoirBody body = new ChoirBody(rig.spec);
            ChoirPose pose = new ChoirPose(rig);
            ChoirPose.Inputs in = new ChoirPose.Inputs();
            in.phase = s.phase;
            ChoirActs.Pose p = new ChoirActs.Pose();
            for (int t = 0; t <= s.tick; t++) {
                ChoirActs.pose(p, s.act, s.phase, s.side, t + 1.5, s.mf, 0, s.ml);
                body.tick(0, 0, 0, 0, 0, p, s.act == ChoirActs.FALL, (x, y, z) -> 0);
            }
            in.age = s.tick + 40;
            in.crack = s.act == ChoirActs.CRACKED ? 1 : 0.3;
            in.dying = s.act == ChoirActs.DEATH ? Math.min(1, s.tick / (double) ChoirActs.DEATH_TICKS) : 0;
            pose.compute(body, 1, in, 0, 0, 0, null, 0xF000F0);
            for (String cam : cams) {
                SoftRaster r = new SoftRaster(w, h, 2);
                r.dim = 0.62;
                r.clear(0x0b0e14);
                Vector3d[] v = view(cam);
                r.camera(v[0], v[1], 60);
                floor(r);
                draw(r, pose, tex, glow);
                File f = new File(dir, s.name + "-" + cam + ".png");
                r.save(f);
                tiles.add(ImageIO.read(f));
                labels.add(s.name + " (" + cam + ")");
            }
            System.out.printf(Locale.ROOT, "%-14s phase %d tick %3d  legs short by %s%n", s.name, s.phase, s.tick, misses(pose));
        }
        if (!tiles.isEmpty()) sheet(new File(dir, "sheet.png"), tiles, labels, cams.length * 2);

        // a strip of it walking a wide curve, from the side and from in front
        if (only.isEmpty() || only.contains("walk")) {
            ChoirBody body = new ChoirBody(rig.spec);
            ChoirPose pose = new ChoirPose(rig);
            ChoirPose.Inputs in = new ChoirPose.Inputs();
            ChoirActs.Pose p = new ChoirActs.Pose();
            ChoirActs.pose(p, ChoirActs.STALK, 1, 1, 0, 0, 0, 0);
            List<BufferedImage> walk = new ArrayList<>();
            List<String> wl = new ArrayList<>();
            double x = 0, z = -6, yaw = 0, speed = Double.parseDouble(System.getProperty("choir.speed", "0.17"));
            for (int t = 0; t < 72; t++) {
                double yr = Math.toRadians(yaw);
                x += -Math.sin(yr) * speed;
                z += Math.cos(yr) * speed;
                body.tick(x, 0, z, yaw, 0, p, false, (a, b, c) -> 0);
                if (t < 24 || t % 2 != 0) continue;
                in.age = t;
                pose.compute(body, 1, in, 0, 0, 0, null, 0xF000F0);
                SoftRaster r = new SoftRaster(w / 2, h / 2, 2);
                r.dim = 0.62;
                r.clear(0x0b0e14);
                r.camera(new Vector3d(x + 13, 2.8, z + 0.5), new Vector3d(x, 2.2, z + 0.5), 60);
                floor(r);
                draw(r, pose, tex, glow);
                File f = new File(dir, String.format(Locale.ROOT, "walk-%02d.png", t));
                r.save(f);
                walk.add(ImageIO.read(f));
                int planted = 0;
                for (ChoirBody.Foot ft : body.feet) if (ft.planted()) planted++;
                wl.add("t" + t + " feet down " + planted);
                f.delete();
            }
            sheet(new File(dir, "walk.png"), walk, wl, 6);
        }
    }

    private static String misses(ChoirPose pose) {
        StringBuilder b = new StringBuilder();
        for (double m : pose.reachMiss) b.append(String.format(Locale.ROOT, "%.2f ", m));
        return b.toString().trim();
    }

    /** A deepslate floor: dim tiles a block across, a little varied, round where it stands. */
    static void floor(SoftRaster r) {
        for (int x = -18; x < 18; x++)
            for (int z = -18; z < 18; z++) {
                int n = Math.floorMod(x * 734287 + z * 912931, 7);
                int c = n < 2 ? 0x3a3d45 : n < 5 ? 0x34373e : 0x2f3238;
                double[] a = {x, 0, z}, b = {x + 1, 0, z}, cc = {x + 1, 0, z + 1}, d = {x, 0, z + 1};
                r.tri(a, b, cc, null, null, null, null, c, 0, 1, 0, 0);
                r.tri(a, cc, d, null, null, null, null, c, 0, 1, 0, 0);
            }
    }

    /** Its body with its texture, then its light over it as the game's eyes layer adds it: once, then again past full. */
    static void draw(SoftRaster r, ChoirPose pose, SoftRaster.Tex tex, SoftRaster.Tex glow) {
        double[][] q = new double[4][5];
        float[] g = new float[4];
        double[] n = new double[3];
        int[] k = {0};
        pose.emit((x, y, z, u, v, nx, ny, nz, light, gl) -> {
            int i = k[0]++;
            q[i][0] = x; q[i][1] = y; q[i][2] = z; q[i][3] = u; q[i][4] = v;
            n[0] = nx; n[1] = ny; n[2] = nz;
            if (k[0] == 4) {
                k[0] = 0;
                r.tri(q[0], q[1], q[2], uv(q[0]), uv(q[1]), uv(q[2]), tex, 0, n[0], n[1], n[2], 0);
                r.tri(q[0], q[2], q[3], uv(q[0]), uv(q[2]), uv(q[3]), tex, 0, n[0], n[1], n[2], 0);
            }
        }, 0xF000F0, false);
        for (int pass = 0; pass < 2; pass++) {
            double from = pass;
            pose.emit((x, y, z, u, v, nx, ny, nz, light, gl) -> {
                int i = k[0]++;
                q[i][0] = x; q[i][1] = y; q[i][2] = z; q[i][3] = u; q[i][4] = v;
                g[i] = gl;
                if (k[0] == 4) {
                    k[0] = 0;
                    double lv = Math.max(0, Math.min(1, g[0] - from));
                    if (lv <= 0.005) return;
                    r.triAdd(q[0], q[1], q[2], uv(q[0]), uv(q[1]), uv(q[2]), glow, lv);
                    r.triAdd(q[0], q[2], q[3], uv(q[0]), uv(q[2]), uv(q[3]), glow, lv);
                }
            }, 0xF000F0, true);
        }
    }

    private static double[] uv(double[] c) { return new double[]{c[3], c[4]}; }

    static void sheet(File f, List<BufferedImage> tiles, List<String> labels, int cols) throws Exception {
        int tw = tiles.get(0).getWidth(), th = tiles.get(0).getHeight();
        int rows = (tiles.size() + cols - 1) / cols;
        BufferedImage img = new BufferedImage(cols * tw, rows * th, BufferedImage.TYPE_INT_RGB);
        Graphics2D gr = img.createGraphics();
        gr.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 13));
        for (int i = 0; i < tiles.size(); i++) {
            int x = (i % cols) * tw, y = (i / cols) * th;
            gr.drawImage(tiles.get(i), x, y, null);
            gr.setColor(new Color(200, 215, 235));
            gr.drawString(labels.get(i), x + 6, y + 16);
        }
        gr.dispose();
        ImageIO.write(img, "png", f);
    }
}
