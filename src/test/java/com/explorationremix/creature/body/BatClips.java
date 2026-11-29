package com.explorationremix.creature.body;

import com.explorationremix.creature.bat.BatFlock;
import com.explorationremix.creature.bat.BatShape;
import com.explorationremix.creature.bat.Roosts;
import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Clips of a Cave Bats colony (0.25.3), drawn with vanilla's bat texture as the game draws them (0.25.6) and written as
 * videos, to judge how the bats look and fly: a colony hanging under the roof of a long hall, startled by something
 * coming from one end, letting go in a wave and streaming down the hall along the colony's path, circling at the far end
 * and hanging up again under a lower roof (seen from under the roost, from down the hall, and from where they hang up
 * again); a roost close up; one bat hanging, its face close up from all round (stills); and one bat
 * close up in flight. The colony's centre is flown as the server flies it (hops in a row, the same speed and turn); the
 * bats are the client's own flock. Runs only when asked:
 * {@code ./gradlew test --tests '*BatClips*' -PslowTests -Dbats.clips=<dir>} (and -Dbats.only=burst,closeup).
 */
@Tag("slow")
class BatClips {
    static final long SEED = 7_252;
    /** The hall: from x -44 to 12, z -5 to 5, its floor under y 0, its roof at y 8 (y 6 from x -30 on down the hall). */
    static final int X0 = -44, X1 = 12, Z = 5, ROOF = 8, LOW_ROOF = 6, LOW_FROM = -30;

    static BlockWorld hall() {
        BlockWorld w = new BlockWorld();
        w.fill(X0, -1, -Z - 1, X1, -1, Z + 1);
        for (int x = X0; x <= X1; x++) {
            int roof = x <= LOW_FROM ? LOW_ROOF : ROOF;
            w.fill(x, roof, -Z - 1, x, roof, Z + 1);
            for (int y = 0; y < roof; y++) { w.block(x, y, -Z - 1); w.block(x, y, Z + 1); }
        }
        for (int y = 0; y < ROOF; y++) for (int z = -Z; z <= Z; z++) { w.block(X0 - 1, y, z); w.block(X1 + 1, y, z); }
        // a lump of rock hanging from the roof part way down, for the stream to go round
        w.fill(-16, 6, -1, -14, 7, 1);
        return w;
    }

    static BatFlock.Space space(BlockWorld w) {
        return (x, y, z) -> !w.has((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z));
    }

    /** The client's roost points round an anchor: under the roofs of the open blocks joined to it within reach. */
    static List<Roosts.Spot> spots(BlockWorld w, int ax, int ay, int az) {
        List<Roosts.Spot> out = new ArrayList<>();
        int r = (int) Math.ceil(Roosts.REACH) + 1;
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.add(new int[]{ax, ay, az});
        seen.add(key(ax, ay, az));
        int[][] dirs = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        while (!todo.isEmpty()) {
            int[] p = todo.poll();
            if (w.has(p[0], p[1] + 1, p[2])) Roosts.face(p[0], p[1], p[2], SEED, out);
            for (int[] d : dirs) {
                int x = p[0] + d[0], y = p[1] + d[1], z = p[2] + d[2];
                if (Math.abs(x - ax) > r || Math.abs(z - az) > r || Math.abs(y - ay) > 2) continue;
                if (seen.add(key(x, y, z)) && !w.has(x, y, z)) todo.add(new int[]{x, y, z});
            }
        }
        return out;
    }

    static long key(int x, int y, int z) { return ((long) (x + 4096) << 32) | ((long) (y + 4096) << 16) | (z + 4096); }

    /** Hangs the flock from the roost round the anchor as the client does: at once, or flying up one after another. */
    static void settle(BatFlock f, BlockWorld w, int ax, int ay, int az, boolean atOnce, Random rnd) {
        List<Roosts.Spot> s = spots(w, ax, ay, az);
        int[] order = Roosts.pick(s, ax + 0.5, ay + 1.0, az + 0.5, f.size() + 4, SEED);
        boolean[] given = new boolean[f.size()];
        for (int k = 0; k < f.size(); k++) {
            Roosts.Spot sp = s.get(order[k]);
            int best = -1;
            double bestD = Double.MAX_VALUE;
            for (int i = 0; i < f.size(); i++) {
                if (given[i]) continue;
                double d = sq(f.x(i) - sp.x()) + sq(f.y(i) - sp.y()) + sq(f.z(i) - sp.z());
                if (d < bestD) { bestD = d; best = i; }
            }
            given[best] = true;
            if (atOnce) f.seat(best, sp);
            else f.settleOn(best, sp, rnd.nextInt(25) + k * 2);
        }
        f.roostAt(ax + 0.5, ay + 0.6, az + 0.5);
    }

    static double sq(double v) { return v * v; }

    /** The colony's centre, flown as the server flies it: towards each point of its way in turn, turning a share a tick. */
    static final class Centre {
        final Vector3d at, drift = new Vector3d();
        final List<Vector3d> way = new ArrayList<>();
        double speed;

        Centre(double x, double y, double z) { at = new Vector3d(x, y, z); }

        void tick() {
            Vector3d want = new Vector3d();
            if (!way.isEmpty()) {
                Vector3d to = new Vector3d(way.get(0)).sub(at);
                double d = to.length();
                if (way.size() > 1 && d < 1.6) { way.remove(0); to.set(way.get(0)).sub(at); d = to.length(); }
                double sp = way.size() == 1 ? Math.min(speed, 0.03 + d * 0.08) : speed;
                if (d > 1.0E-4) want.set(to).mul(Math.min(sp, d) / d);
            }
            drift.add(new Vector3d(want).sub(drift).mul(0.2));
            at.add(drift);
        }
    }

    // ------------------------------------------------------------------------------------------------ the clips

    @Test
    void clips() throws Exception {
        String out = System.getProperty("bats.clips");
        Assumptions.assumeTrue(out != null, "no clip directory given");
        String only = System.getProperty("bats.only", "");
        File dir = new File(out);
        dir.mkdirs();
        SoftRaster.Tex tex = vanillaTexture();
        if (only.isEmpty() || only.contains("burst")) burst(dir, tex);
        if (only.isEmpty() || only.contains("roost")) roost(dir, tex);
        if (only.isEmpty() || only.contains("closeup")) closeup(dir, tex);
        if (only.isEmpty() || only.contains("face")) face(dir, tex);
    }

    /**
     * Vanilla's bat texture, which the bats are drawn with (0.25.6): from the game's own jar on the test classpath, or
     * from the png named by -Dbats.texture.
     */
    static SoftRaster.Tex vanillaTexture() throws Exception {
        String own = System.getProperty("bats.texture");
        if (own != null) return SoftRaster.Tex.load(new File(own));
        try (java.io.InputStream in = BatClips.class.getResourceAsStream("/assets/minecraft/textures/entity/bat.png")) {
            Assumptions.assumeTrue(in != null, "no vanilla bat texture: give -Dbats.texture=<bat.png>");
            return SoftRaster.Tex.load(in);
        }
    }

    /** The colony startled from the hall's near end: the burst, the stream, the circling and the hanging up again. */
    static void burst(File dir, SoftRaster.Tex tex) throws Exception {
        BlockWorld w = hall();
        BatFlock.Space space = space(w);
        Random rnd = new Random(3);
        BatFlock f = new BatFlock(SEED);
        int ax = 0, ay = ROOF - 1, az = 0;
        Centre c = new Centre(ax + 0.5, ay + 0.62, az + 0.5);
        for (int i = 0; i < 34; i++) f.add(c.at.x, c.at.y, c.at.z);
        settle(f, w, ax, ay, az, true, rnd);
        // three cameras: under the roost, down the hall facing back up it, where they hang up again
        String[] names = {"burst_roost", "burst_hall", "burst_settle"};
        Vector3d[][] cams = {
                {new Vector3d(7.0, 1.7, 4.5), new Vector3d(-1.5, 5.8, 0.0)},
                {new Vector3d(-22.0, 2.2, 4.2), new Vector3d(-8.0, 5.0, 0.0)},
                {new Vector3d(-28.5, 1.4, 4.3), new Vector3d(-37.0, 4.6, 0.0)}};
        File[] dirs = new File[3];
        for (int k = 0; k < 3; k++) { dirs[k] = new File(dir, names[k]); dirs[k].mkdirs(); }
        SoftRaster r = new SoftRaster(640, 360, 2);
        boolean landed = true;
        int landX = -37, landY = LOW_ROOF - 1, landZ = 0;
        int phase = 0, phaseAt = 0;
        int inRock = 0, worst = 0, hangingAt = -1;
        double spreadMax = 0.0;
        for (int tick = 0; tick < 470; tick++) {
            if (tick == 40) {
                // a Mossback on the move at the hall's near end: the roost lets go, and the colony streams away down the hall
                f.flush(12.0, 1.0, 0.5);
                f.formation(BatFlock.STREAM);
                landed = false;
                c.speed = 0.3;
                c.way.add(new Vector3d(-4.0, 6.2, 0.5));
                c.way.add(new Vector3d(-11.0, 5.0, 1.8));
                c.way.add(new Vector3d(-15.0, 4.2, 0.0));
                c.way.add(new Vector3d(-21.0, 4.6, -1.8));
                c.way.add(new Vector3d(-29.0, 3.6, 0.5));
                c.way.add(new Vector3d(-36.0, 3.2, 1.5));
                phase = 1;
                phaseAt = tick;
            }
            if (phase == 1 && c.way.size() == 1 && c.at.distance(c.way.get(0)) < 1.0) {
                // the flight over: it circles where it is
                f.formation(BatFlock.MILL);
                c.speed = 0.025;
                phase = 2;
                phaseAt = tick;
            }
            if (phase == 2 && tick - phaseAt > 60) {
                // a roof to hang from: it flies in to it
                f.formation(BatFlock.CRUISE);
                c.way.clear();
                c.way.add(new Vector3d(landX + 0.5, landY + 0.62, landZ + 0.5));
                c.speed = 0.15;
                phase = 3;
                phaseAt = tick;
            }
            if (phase == 3 && c.at.distance(c.way.get(0)) < 0.35) {
                f.formation(BatFlock.MILL);
                settle(f, w, landX, landY, landZ, false, rnd);
                landed = true;
                phase = 4;
                phaseAt = tick;
            }
            c.tick();
            f.step(c.at.x, c.at.y - (landed ? 1.4 : 0.0), c.at.z, space);
            int rock = 0;
            double spread = 0.0;
            for (int i = 0; i < f.size(); i++) {
                if (!space.open(f.x(i), f.y(i), f.z(i))) rock++;
                spread = Math.max(spread, Math.sqrt(sq(f.x(i) - c.at.x) + sq(f.y(i) - c.at.y) + sq(f.z(i) - c.at.z)));
            }
            inRock += rock;
            worst = Math.max(worst, rock);
            if (phase >= 1 && phase <= 2) spreadMax = Math.max(spreadMax, spread);
            if (phase == 4 && hangingAt < 0) {
                int hanging = 0;
                for (int i = 0; i < f.size(); i++) if (f.hanging(i)) hanging++;
                if (hanging == f.size()) hangingAt = tick - phaseAt;
            }
            for (int k = 0; k < 3; k++) {
                r.camera(cams[k][0], cams[k][1], 70);
                r.clear(0x101218);
                drawWorld(r, w, cams[k][0], 26);
                drawBats(r, f, 0.0, tex);
                r.save(new File(dirs[k], String.format("f%05d.png", tick)));
            }
        }
        System.out.printf("burst: bat-ticks in rock %d (worst tick %d of %d), widest stream %.1f blocks from the centre, all hung up again %d ticks after landing%n",
                inRock, worst, f.size(), spreadMax, hangingAt);
        for (int k = 0; k < 3; k++) video(dirs[k], 20);
    }

    /** A roost close up, hanging for a while: the cluster's look, and a wing stretched now and then. */
    static void roost(File dir, SoftRaster.Tex tex) throws Exception {
        BlockWorld w = hall();
        Random rnd = new Random(5);
        BatFlock f = new BatFlock(SEED + 1);
        int ax = 0, ay = ROOF - 1, az = 0;
        for (int i = 0; i < 30; i++) f.add(ax + 0.5, ay + 0.6, az + 0.5);
        settle(f, w, ax, ay, az, true, rnd);
        File d = new File(dir, "roost");
        d.mkdirs();
        SoftRaster r = new SoftRaster(640, 360, 3);
        BatFlock.Space space = space(w);
        for (int tick = 0; tick < 200; tick++) {
            f.step(ax + 0.5, ay + 0.62 - 1.4, az + 0.5, space);
            double a = tick * 0.012;
            Vector3d eye = new Vector3d(0.5 + Math.cos(a) * 2.6, ay - 1.3, 0.5 + Math.sin(a) * 2.6);
            r.camera(eye, new Vector3d(0.5, ay + 0.8, 0.5), 60);
            r.clear(0x101218);
            drawWorld(r, w, eye, 10);
            drawBats(r, f, 0.0, tex);
            r.save(new File(d, String.format("f%05d.png", tick)));
        }
        video(d, 20);
    }

    /** One bat close up, flying round and round, the camera with it: its shape and its wingbeat. */
    static void closeup(File dir, SoftRaster.Tex tex) throws Exception {
        BlockWorld w = new BlockWorld().fill(-12, -1, -12, 12, -1, 12);
        BatFlock f = new BatFlock(SEED + 2);
        f.add(0.0, 3.0, 0.0);
        f.formation(BatFlock.MILL);
        File d = new File(dir, "closeup");
        d.mkdirs();
        SoftRaster r = new SoftRaster(640, 360, 3);
        BatFlock.Space space = space(w);
        int frame = 0;
        for (int tick = 0; tick < 160; tick++) {
            f.step(0.0, 3.0, 0.0, space);
            for (int sub = 0; sub < 2; sub++) {
                double t = sub * 0.5;
                Vector3d at = new Vector3d(f.x(0, t), f.y(0, t), f.z(0, t));
                // beside it and a little ahead, turning with it
                Vector3d head = new Vector3d(f.fx(0, t), 0.0, f.fz(0, t)).normalize();
                Vector3d side = new Vector3d(-head.z, 0.0, head.x);
                double swing = Math.sin((tick + t) * 0.03);
                Vector3d eye = new Vector3d(at).add(new Vector3d(side).mul(0.9 * swing + 0.2)).add(new Vector3d(head).mul(0.7))
                        .add(0.0, 0.25, 0.0);
                r.camera(eye, at, 55);
                r.clear(0x2a2f38);
                drawWorld(r, w, eye, 12);
                drawBats(r, f, t, tex);
                r.save(new File(d, String.format("f%05d.png", frame++)));
            }
        }
        video(d, 40);
    }

    /**
     * One bat hanging under a flat roof, close up from all round at its head's height and from under it, and one flying
     * past, seen from ahead: its face, its ears, its wings wrapped round it (0.25.6, stills).
     */
    static void face(File dir, SoftRaster.Tex tex) throws Exception {
        BlockWorld w = new BlockWorld().fill(-6, 4, -6, 6, 4, 6);
        BatFlock f = new BatFlock(SEED + 3);
        int i = f.add(0.5, 3.5, 0.5);
        f.seat(i, new Roosts.Spot(0.5, 4.0 - Roosts.LIFT, 0.5, 0.0));
        File d = new File(dir, "face");
        d.mkdirs();
        SoftRaster r = new SoftRaster(640, 640, 3);
        double[] c = new double[3];
        BatShape.centre(f, i, 1.0, BatShape.scale(SEED, f.id(i)), c);
        Vector3d head = new Vector3d(c[0], c[1] - 0.25, c[2]);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4.0;
            Vector3d eye = new Vector3d(head.x + Math.cos(a) * 0.9, head.y - 0.15, head.z + Math.sin(a) * 0.9);
            r.camera(eye, head, 50);
            r.clear(0x2a2f38);
            drawWorld(r, w, eye, 8);
            drawBats(r, f, 1.0, tex);
            r.save(new File(d, String.format("hang_%d.png", k)));
        }
        Vector3d under = new Vector3d(head.x + 0.3, head.y - 1.1, head.z + 0.2);
        r.camera(under, head, 50);
        r.clear(0x2a2f38);
        drawWorld(r, w, under, 8);
        drawBats(r, f, 1.0, tex);
        r.save(new File(d, "hang_under.png"));
        // flying: heading along x, seen from ahead and a little to the side, at four points of the beat
        BatFlock g = new BatFlock(SEED + 4);
        g.add(0.0, 2.0, 0.0);
        g.formation(BatFlock.MILL);
        BatFlock.Space space = space(w);
        for (int tick = 0, shot = 0; tick < 60 && shot < 4; tick++) {
            g.step(0.0, 2.0, 0.0, space);
            if (tick < 40 || tick % 4 != 0) continue;
            Vector3d at = new Vector3d(g.x(0, 1.0), g.y(0, 1.0), g.z(0, 1.0));
            Vector3d ahead = new Vector3d(g.fx(0, 1.0), 0.0, g.fz(0, 1.0)).normalize();
            Vector3d side = new Vector3d(-ahead.z, 0.0, ahead.x);
            Vector3d eye = new Vector3d(at).add(new Vector3d(ahead).mul(1.0)).add(new Vector3d(side).mul(0.35)).add(0.0, 0.2, 0.0);
            r.camera(eye, at, 50);
            r.clear(0x2a2f38);
            drawWorld(r, w, eye, 8);
            drawBats(r, g, 1.0, tex);
            r.save(new File(d, String.format("fly_%d.png", shot++)));
        }
    }

    // ------------------------------------------------------------------------------------------------ drawing

    static void drawWorld(SoftRaster r, BlockWorld w, Vector3d eye, double reach) {
        w.forEach(b -> {
            if (Math.abs(b[0] - eye.x) > reach || Math.abs(b[2] - eye.z) > reach || Math.abs(b[1] - eye.y) > reach) return;
            for (int k = 0; k < 6; k++) MossbackClips.face(r, w, b, k);
        });
    }

    static void drawBats(SoftRaster r, BatFlock f, double t, SoftRaster.Tex tex) {
        double[][] p = new double[4][3], uv = new double[4][2];
        double[] n = new double[3];
        int[] k = {0};
        BatShape.Sink sink = (x, y, z, u, v, nx, ny, nz) -> {
            int i = k[0]++;
            p[i][0] = x; p[i][1] = y; p[i][2] = z; uv[i][0] = u; uv[i][1] = v;
            n[0] = nx; n[1] = ny; n[2] = nz;
            if (k[0] == 4) {
                k[0] = 0;
                r.tri(p[0], p[1], p[2], uv[0], uv[1], uv[2], tex, 0, n[0], n[1], n[2], 0.0);
                r.tri(p[0], p[2], p[3], uv[0], uv[2], uv[3], tex, 0, n[0], n[1], n[2], 0.0);
            }
        };
        for (int i = 0; i < f.size(); i++) BatShape.draw(f, i, t, BatShape.scale(SEED, f.id(i)), SEED, 0.0, 0.0, 0.0, sink);
    }

    static void video(File frames, int fps) throws Exception {
        File mp4 = new File(frames.getParentFile(), frames.getName() + ".mp4");
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%05d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20", mp4.getPath())
                .inheritIO().start();
        p.waitFor();
    }
}
