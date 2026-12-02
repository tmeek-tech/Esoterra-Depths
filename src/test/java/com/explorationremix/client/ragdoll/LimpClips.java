package com.explorationremix.client.ragdoll;

import com.explorationremix.client.ragdoll.RagStage.Blocks;
import com.explorationremix.client.ragdoll.RagStage.Mesh;
import com.explorationremix.client.render.SkeinChains;
import com.explorationremix.creature.body.Limp;
import com.explorationremix.creature.body.LimpPoses;
import com.explorationremix.creature.body.LimpPoses.Kind;
import com.explorationremix.creature.body.SoftRaster;
import net.minecraft.util.RandomSource;
import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Our own creatures' ragdoll deaths as clips (0.32.8, a slow test): each as the game draws it the moment it dies, struck
 * by a sword's blow, then falling limp and settling on a stone floor as its body does tick by tick, drawn from its pose
 * as the game draws it, with an mp4 and a contact sheet each.
 * <p>
 * {@code -Dlimp.clips=<dir>} writes them ({@code -Dlimp.only=mossback,skein} for some), {@code -Dlimp.fps} (20),
 * {@code -Dlimp.seed} the blow's luck.
 */
@Tag("slow")
class LimpClips {
    private static final int SKY = 0x1d2128;
    private static final Limp.Light LIT = (x, y, z) -> 0xF000F0;

    @Test
    void clips() throws Exception {
        String out = System.getProperty("limp.clips");
        Assumptions.assumeTrue(out != null, "-Dlimp.clips=<dir> writes the clips");
        String only = System.getProperty("limp.only", "");
        int fps = Integer.parseInt(System.getProperty("limp.fps", "20"));
        long seed = Long.parseLong(System.getProperty("limp.seed", "7"));
        File dir = new File(out);
        dir.mkdirs();
        RagClips.textures();
        for (String name : new String[]{"mossback", "stilt_mantis", "chimney_lurker", "ember_urchin", "skein", "giant_skein"}) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(name)) continue;
            run(name, fps, seed, dir);
        }
    }

    private static void run(String name, int fps, long seed, File dir) throws Exception {
        boolean chain = name.endsWith("skein"), giant = name.equals("giant_skein");
        Kind kind = switch (name) {
            case "mossback" -> Kind.MOSSBACK;
            case "stilt_mantis" -> Kind.MANTIS;
            case "chimney_lurker" -> Kind.LURKER;
            case "ember_urchin" -> Kind.EMBER;
            default -> null;
        };
        double yaw = 30.0;
        Limp pose = chain ? SkeinChains.lying(giant, 0.5, 0.0, 0.5, yaw, giant ? 3.0 : 12.0, 0.0) : LimpPoses.pose(kind, 0.5, 0.5, yaw, 20, 25);
        SoftRaster.Tex tex = chain ? SoftRaster.Tex.load(new File("src/main/resources/assets/explorationremix/textures/entity/" + SkeinChains.texture(giant))) : null;
        Blocks world = Blocks.floor(giant ? 40 : 12);
        // a sword's blow from the camera's side, with the knockback each shrugs off as it does in the game
        double knock = switch (name) {
            case "mossback" -> 8.0 * 0.25;
            case "stilt_mantis" -> 8.0;
            case "chimney_lurker" -> 8.0 * 0.5;
            case "skein" -> 8.0 * 0.2;
            default -> 0.0;
        };
        double size = RagSpec.limp(name).size;
        double az = Math.toRadians(yaw + 120.0), dist = giant ? 12.0 : 4.2 + 2.6 * size, height = giant ? 30.0 : 1.6 + 1.4 * size;
        File frames = new File(dir, name);
        frames.mkdirs();
        for (File f : frames.listFiles()) f.delete();
        SoftRaster r = new SoftRaster(RagClips.W, RagClips.H, RagClips.SS);
        Mesh mesh = new Mesh();
        List<BufferedImage> all = new ArrayList<>();
        Vector3d look = LimpPoses.middle(pose);
        if (chain) look.set(SkeinChains.frame(pose, SkeinChains.pieces(pose) / 2).m30(), 0.4, SkeinChains.frame(pose, SkeinChains.pieces(pose) / 2).m32());
        int before = 8;
        RagRig rig = null;
        RandomSource rnd = RandomSource.create(seed);
        int age = 0, rested = -1;
        int i = 0;
        while (true) {
            if (i == before) {
                rig = LimpRig.build(RagSpec.limp(name), pose);
                world.at(0, 0, 0);
                rig.place(world);
                if (rig.spec.curl || rig.spec.bellyUp) rig.rollOver(rnd.nextBoolean());
                if (rig.spec.pieceRoll > 0.0) rig.sim.pieceRollSign = rnd.nextBoolean() ? 1.0 : -1.0;
                double yr = Math.toRadians(yaw);
                // struck from in front of it (pushed back the way it came)
                Vector3d hit = new Vector3d(Math.sin(yr), 0.0, -Math.cos(yr));
                if (knock > 0.0) rig.blow(new Vector3d(hit).mul(knock).add(0.0, knock * 0.75, 0.0), 1.0, hit, null, rnd);
                else rig.slump(rnd);
            }
            if (rig != null) {
                age++;
                rig.tick(world, age, rnd);
                if (rig.sim.asleep && rested < 0) rested = age;
                rig.limp.place(pose, rig, 1.0F, 0, 0, 0, 0, 0, 0, LIT, age);
                look.lerp(new Vector3d(rig.sim.root.x).add(0.0, 0.3, 0.0), 0.08);
            }
            r.camera(new Vector3d(look).add(Math.sin(az) * dist, height, -Math.cos(az) * dist), look, 50);
            r.clear(SKY);
            RagClips.drawBlocks(r, world, look);
            if (chain) {
                mesh.clear();
                SkeinChains.draw(pose, giant, mesh);
                RagClips.draw(r, mesh, tex);
            } else {
                LimpPoses.draw(r, pose);
            }
            String caption = name + (rig == null ? ": as it dies" : rested > 0 ? ": at rest after " + rested + " ticks" : ": falling limp");
            BufferedImage img = RagClips.compose(r.image(), caption, i);
            ImageIO.write(img, "png", new File(frames, String.format("f%04d.png", i)));
            all.add(img);
            i++;
            if (rested > 0 && age >= rested + 20) break;
            if (age >= 300) break;
        }
        // the contact sheet: as it dies, and evenly through the fall to its rest
        List<BufferedImage> sheet = new ArrayList<>();
        sheet.add(all.get(before - 1));
        int n = all.size() - before;
        for (int k = 0; k < 11; k++) sheet.add(all.get(before + Math.min(n - 1, (int) Math.round(k * (n - 1) / 10.0))));
        RagClips.sheet(sheet, new File(dir, name + "-sheet.png"));
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%04d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                new File(dir, name + ".mp4").getPath()).inheritIO().start();
        p.waitFor();
        System.out.println(name + ": rested after " + rested + " ticks, " + all.size() + " frames");
    }
}
