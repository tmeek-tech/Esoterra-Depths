package com.explorationremix.client.ragdoll;

import com.explorationremix.client.ragdoll.RagStage.Blocks;
import com.explorationremix.client.ragdoll.RagStage.Kind;
import com.explorationremix.client.ragdoll.RagStage.Mesh;
import com.explorationremix.client.ragdoll.RagStage.Mob;
import com.explorationremix.creature.body.SoftRaster;
import net.minecraft.util.RandomSource;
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
 * Ragdoll deaths as clips (0.32.x, a slow test): vanilla's mobs (monsters, animals, golems, fish), on their own models and
 * textures, walking at or past the camera's player and struck down, then falling, tumbling and settling exactly as the game's bodies do ({@link RagRig}
 * driven tick by tick as {@link Ragdolls} drives it), with an mp4 and a contact sheet per scene.
 * <p>
 * {@code -Drag.clips=<dir>} writes them ({@code -Drag.only=zombie,spider} for some), {@code -Drag.fps} (30),
 * {@code -Drag.assets} the game's client-extra jar for the textures.
 */
@Tag("slow")
class RagClips {
    private static final int W = 640, H = 400, SS = 2;
    private static final int SKY = 0x1d2128;

    /** One monster in a scene: where it starts, how it walks, when and how it is struck down. */
    static final class Actor {
        final Kind kind;
        final Mob mob;
        /** Blocks a tick it walks forward while alive. */
        double speed;
        /** The tick it dies, the blow (blocks a second: the game's knockback) and which way it struck (null: none). */
        int dieAt;
        Vector3d knock = new Vector3d(), dir;
        double scale = 1.0;
        boolean head;
        long seed = 1L;
        /** The ground heaves under it at this tick (an axe's slam beside it), this hard (blocks a second up). */
        int tossAt = -1;
        double toss;
        RagRig rig;
        int ticks;
        RandomSource rnd;

        Actor(Kind kind, double x, double y, double z, float yaw) {
            this.kind = kind;
            this.mob = new Mob(kind, x, y, z, yaw);
        }

        /** Struck down at {@code t} by a blow from {@code fromYaw} (degrees, the way the blow came from), {@code hard} the knockback (blocks a tick). */
        Actor dies(int t, double hard, double fromX, double fromZ) {
            dieAt = t;
            double dx = mob.x - fromX, dz = mob.z - fromZ, len = Math.hypot(dx, dz);
            dir = new Vector3d(dx / len, 0.0, dz / len);
            // vanilla's knockback: hard across, and up off the ground (as its renderer is told it, less a little)
            knock = new Vector3d(dir).mul(hard * 20.0).add(0.0, Math.min(0.4, hard) * 20.0 * 0.9, 0.0);
            return this;
        }

        /** Dies at {@code t} with no blow (burning, a potion): it sags over where it stands. */
        Actor burns(int t) {
            dieAt = t;
            dir = null;
            return this;
        }

        Actor walking(double speed) {
            this.speed = speed;
            return this;
        }

        Actor crit() {
            scale = 1.45;
            return this;
        }

        Actor toHead() {
            head = true;
            return this;
        }

        Actor seed(long s) {
            seed = s;
            return this;
        }

        Actor tossed(int at, double up) {
            tossAt = at;
            toss = up;
            return this;
        }
    }

    record Scene(String name, String caption, int ticks, Blocks world, List<Actor> actors, double az, double height, double dist,
                 double fov, Vector3d look) {}

    // ------------------------------------------------------------------------------------------------ the scenes

    private static List<Scene> scenes() {
        List<Scene> s = new ArrayList<>();
        // the player stands at the camera's side; monsters walk at them from the far side
        s.add(new Scene("zombie", "a zombie struck down by a sword: knocked back off its feet, it falls and settles", 110,
                Blocks.floor(14), List.of(new Actor(Kind.ZOMBIE, 0.5, 0.0, -3.0, 0.0F).walking(0.06).dies(22, 0.4, 0.5, 2.0)),
                0.85, 1.6, 6.2, 50.0, new Vector3d(0.5, 0.7, -2.0)));
        s.add(new Scene("zombie-crit", "a critical hit to a zombie's head tips it over backwards, harder", 110,
                Blocks.floor(14), List.of(new Actor(Kind.ZOMBIE, 0.5, 0.0, -3.0, 0.0F).walking(0.06).dies(22, 0.4, 0.5, 2.0).crit().toHead().seed(4)),
                0.85, 1.6, 6.2, 50.0, new Vector3d(0.5, 0.7, -2.6)));
        s.add(new Scene("skeleton", "a skeleton shot from the side: it lands and its bones come apart", 110,
                Blocks.floor(14), List.of(new Actor(Kind.SKELETON, 0.5, 0.0, -2.5, 25.0F).walking(0.0).dies(16, 0.4, -6.0, -2.5).seed(2)),
                0.55, 1.5, 6.0, 50.0, new Vector3d(1.4, 0.6, -2.5)));
        s.add(new Scene("spider", "a spider killed: it rolls onto its back and curls its legs", 120,
                Blocks.floor(14), List.of(new Actor(Kind.SPIDER, 0.5, 0.0, -3.0, 0.0F).walking(0.09).dies(20, 0.4, 0.5, 2.0).seed(3)),
                0.75, 2.0, 6.0, 50.0, new Vector3d(0.5, 0.4, -2.0)));
        s.add(new Scene("creeper-enderman", "a creeper and an enderman struck down side by side", 120,
                Blocks.floor(14), List.of(new Actor(Kind.CREEPER, -1.2, 0.0, -2.5, 10.0F).walking(0.04).dies(18, 0.4, -0.5, 2.0).seed(5),
                        new Actor(Kind.ENDERMAN, 2.0, 0.0, -3.5, -15.0F).walking(0.05).dies(26, 0.45, 0.8, 2.0).seed(6)),
                0.6, 2.4, 8.4, 50.0, new Vector3d(0.6, 1.0, -2.6)));
        s.add(new Scene("witch-vindicator", "a witch and a vindicator caught by one sweep", 120,
                Blocks.floor(14), List.of(new Actor(Kind.WITCH, -0.8, 0.0, -2.2, 15.0F).walking(0.03).dies(20, 0.4, 0.5, 1.5).seed(7),
                        new Actor(Kind.VINDICATOR, 1.6, 0.0, -2.0, -20.0F).walking(0.05).dies(20, 0.4, 0.5, 1.5).seed(8)),
                0.7, 1.8, 7.2, 50.0, new Vector3d(0.4, 0.7, -2.6)));
        s.add(new Scene("blaze", "a blaze shot down: its rods drop loose round it", 100,
                Blocks.floor(14), List.of(new Actor(Kind.BLAZE, 0.5, 1.4, -2.5, 0.0F).dies(14, 0.3, 0.5, 2.0).seed(9)),
                0.7, 2.0, 6.0, 50.0, new Vector3d(0.5, 0.8, -2.5)));
        s.add(new Scene("ghast", "a ghast shot down drifts to the ground, its tentacles trailing", 200,
                Blocks.floor(16), List.of(new Actor(Kind.GHAST, 0.5, 7.0, -6.0, 0.0F).dies(10, 0.2, 0.5, 4.0).seed(10)),
                0.6, 6.0, 20.0, 55.0, new Vector3d(0.5, 4.0, -6.0)));
        s.add(new Scene("phantom", "a phantom shot out of the sky", 110,
                Blocks.floor(16), List.of(new Actor(Kind.PHANTOM, -3.0, 6.0, -4.0, 70.0F).walking(0.25).dies(10, 0.25, -6.0, -4.0).seed(11)),
                0.6, 3.5, 11.0, 55.0, new Vector3d(-0.5, 2.6, -4.0)));
        s.add(new Scene("ledge", "a zombie knocked off a ledge, tumbling three blocks down", 120,
                Blocks.floor(14).fill(-14, 0, -14, 14, 2, -3, "stone"), List.of(new Actor(Kind.ZOMBIE, 0.5, 3.0, -3.4, 0.0F).walking(0.0).dies(14, 0.4, 0.5, -6.0).seed(12)),
                1.2, 2.4, 8.0, 50.0, new Vector3d(0.5, 1.6, -2.0)));
        s.add(new Scene("steps", "a zombie knocked back down a flight of steps", 120,
                steps(), List.of(new Actor(Kind.ZOMBIE, 0.5, 3.0, -4.5, 0.0F).walking(0.0).dies(14, 0.4, 0.5, -8.0).seed(13)),
                1.15, 3.0, 8.5, 50.0, new Vector3d(0.5, 1.6, -2.4)));
        s.add(new Scene("slam", "three bodies on the ground tossed by an axe's slam beside them", 100,
                Blocks.floor(14), List.of(new Actor(Kind.ZOMBIE, -1.2, 0.0, -2.0, 90.0F).dies(2, 0.4, 2.0, -2.0).tossed(40, 8.1).seed(14),
                        new Actor(Kind.SKELETON, 0.6, 0.0, -3.4, 180.0F).dies(2, 0.3, 0.6, -6.0).tossed(42, 6.5).seed(15),
                        new Actor(Kind.SPIDER, 2.2, 0.0, -1.6, -60.0F).dies(2, 0.3, 5.0, -1.6).tossed(43, 5.4).seed(16)),
                0.7, 2.2, 8.0, 50.0, new Vector3d(0.5, 0.5, -2.3)));
        s.add(new Scene("small", "a silverfish and an endermite squashed", 80,
                Blocks.floor(14), List.of(new Actor(Kind.SILVERFISH, -0.4, 0.0, -1.5, 30.0F).walking(0.08).dies(16, 0.4, 0.5, 1.5).seed(17),
                        new Actor(Kind.ENDERMITE, 1.0, 0.0, -1.8, -20.0F).walking(0.08).dies(20, 0.4, 0.5, 1.5).seed(18)),
                0.7, 1.0, 3.6, 50.0, new Vector3d(0.3, 0.1, -1.4)));
        s.add(new Scene("big", "a warden, a ravager and a hoglin brought down", 140,
                Blocks.floor(16), List.of(new Actor(Kind.WARDEN, -2.5, 0.0, -4.0, 10.0F).walking(0.05).dies(20, 0.45, -2.0, 2.0).seed(19),
                        new Actor(Kind.RAVAGER, 1.5, 0.0, -5.0, -10.0F).walking(0.06).dies(26, 0.45, 1.0, 2.0).seed(20),
                        new Actor(Kind.HOGLIN, 4.5, 0.0, -2.5, -30.0F).walking(0.06).dies(32, 0.4, 2.0, 2.0).seed(21)),
                0.6, 3.2, 12.0, 55.0, new Vector3d(1.0, 1.0, -3.6)));
        s.add(new Scene("piglin-drowned-vex", "a piglin, a drowned and a vex struck down", 120,
                Blocks.floor(14), List.of(new Actor(Kind.PIGLIN, -1.6, 0.0, -2.6, 10.0F).walking(0.05).dies(20, 0.4, -0.5, 2.0).seed(22),
                        new Actor(Kind.DROWNED, 1.0, 0.0, -3.4, -5.0F).walking(0.05).dies(24, 0.4, 1.0, 2.0).seed(23),
                        new Actor(Kind.VEX, 3.0, 1.6, -2.0, -40.0F).dies(28, 0.4, 2.0, 2.0).seed(24)),
                0.65, 2.2, 8.6, 50.0, new Vector3d(0.7, 0.8, -2.5)));
        s.add(new Scene("burning", "a zombie and a spider burnt to death: no blow, they sag over where they stand", 110,
                Blocks.floor(14), List.of(new Actor(Kind.ZOMBIE, -0.8, 0.0, -2.4, 20.0F).walking(0.04).burns(18).seed(26),
                        new Actor(Kind.SPIDER, 1.8, 0.0, -2.8, -30.0F).walking(0.05).burns(24).seed(27)),
                0.7, 2.0, 7.0, 50.0, new Vector3d(0.5, 0.5, -2.6)));
        // every other mob: walking past side on, struck from the camera's side (knocked away, onto their sides)
        s.add(new Scene("farm", "farm animals struck down: a cow, a pig and a sheep roll onto their sides, a chicken flops", 110,
                Blocks.floor(16), List.of(new Actor(Kind.COW, -4.0, 0.0, -2.8, 90.0F).walking(0.03).dies(16, 0.4, -4.0, 2.0).seed(31),
                        new Actor(Kind.PIG, -1.2, 0.0, -2.6, 90.0F).walking(0.03).dies(22, 0.4, -1.2, 2.0).seed(32),
                        new Actor(Kind.SHEEP, 1.6, 0.0, -2.8, 90.0F).walking(0.03).dies(28, 0.4, 1.6, 2.0).seed(33),
                        new Actor(Kind.CHICKEN, 4.2, 0.0, -2.4, 90.0F).walking(0.03).dies(34, 0.4, 4.2, 2.0).seed(34)),
                0.0, 2.4, 8.5, 50.0, new Vector3d(0.0, 0.5, -2.7)));
        s.add(new Scene("pets", "a wolf, a fox, a cat and a rabbit struck down", 110,
                Blocks.floor(16), List.of(new Actor(Kind.WOLF, -3.4, 0.0, -2.6, 90.0F).walking(0.04).dies(16, 0.4, -3.4, 2.0).seed(35),
                        new Actor(Kind.FOX, -1.0, 0.0, -2.5, 90.0F).walking(0.04).dies(22, 0.4, -1.0, 2.0).seed(36),
                        new Actor(Kind.CAT, 1.4, 0.0, -2.6, 90.0F).walking(0.04).dies(28, 0.4, 1.4, 2.0).seed(37),
                        new Actor(Kind.RABBIT, 3.6, 0.0, -2.4, 90.0F).walking(0.04).dies(34, 0.4, 3.6, 2.0).seed(38)),
                0.0, 2.0, 7.0, 50.0, new Vector3d(0.0, 0.4, -2.5)));
        s.add(new Scene("horses", "a horse, a donkey, a llama and a camel struck down", 120,
                Blocks.floor(18), List.of(new Actor(Kind.HORSE, -5.4, 0.0, -3.4, 90.0F).walking(0.04).dies(16, 0.4, -5.4, 2.0).seed(39),
                        new Actor(Kind.DONKEY, -1.8, 0.0, -3.0, 90.0F).walking(0.04).dies(22, 0.4, -1.8, 2.0).seed(40),
                        new Actor(Kind.LLAMA, 1.6, 0.0, -3.2, 90.0F).walking(0.04).dies(28, 0.4, 1.6, 2.0).seed(41),
                        new Actor(Kind.CAMEL, 5.4, 0.0, -3.6, 90.0F).walking(0.04).dies(34, 0.45, 5.4, 2.0).seed(42)),
                0.0, 3.0, 12.0, 50.0, new Vector3d(0.0, 0.9, -3.2)));
        s.add(new Scene("golems", "an iron golem and a villager fall back; a snow golem's snow comes apart", 110,
                Blocks.floor(16), List.of(new Actor(Kind.IRON_GOLEM, -2.8, 0.0, -3.4, 10.0F).walking(0.03).dies(16, 0.45, -2.8, 2.0).seed(43),
                        new Actor(Kind.SNOW_GOLEM, 0.4, 0.0, -2.6, -10.0F).walking(0.03).dies(22, 0.4, 0.4, 2.0).seed(44),
                        new Actor(Kind.VILLAGER, 3.0, 0.0, -2.4, -20.0F).walking(0.03).dies(28, 0.4, 3.0, 2.0).seed(45)),
                0.35, 2.4, 8.5, 50.0, new Vector3d(0.2, 0.8, -2.8)));
        s.add(new Scene("flyers", "a bee (it ends on its back), a parrot and an allay struck out of the air", 110,
                Blocks.floor(16), List.of(new Actor(Kind.BEE, -2.2, 1.4, -2.4, 90.0F).dies(16, 0.3, -2.2, 2.0).seed(46),
                        new Actor(Kind.PARROT, 0.4, 1.2, -2.2, 90.0F).dies(22, 0.3, 0.4, 2.0).seed(47),
                        new Actor(Kind.ALLAY, 2.8, 1.5, -2.4, 70.0F).dies(28, 0.3, 2.8, 2.0).seed(48)),
                0.0, 1.6, 6.0, 50.0, new Vector3d(0.2, 0.6, -2.4)));
        s.add(new Scene("frogs", "a frog ends on its back, legs up; an axolotl, a turtle and a goat struck down", 110,
                Blocks.floor(16), List.of(new Actor(Kind.FROG, -3.4, 0.0, -2.2, 90.0F).walking(0.02).dies(16, 0.4, -3.4, 2.0).seed(49),
                        new Actor(Kind.AXOLOTL, -1.2, 0.0, -2.2, 90.0F).walking(0.02).dies(22, 0.4, -1.2, 2.0).seed(50),
                        new Actor(Kind.TURTLE, 1.2, 0.0, -2.6, 90.0F).walking(0.02).dies(28, 0.4, 1.2, 2.0).seed(51),
                        new Actor(Kind.GOAT, 3.8, 0.0, -2.8, 90.0F).walking(0.03).dies(34, 0.4, 3.8, 2.0).seed(52)),
                0.0, 2.0, 7.5, 50.0, new Vector3d(0.2, 0.3, -2.4)));
        s.add(new Scene("bears", "a panda, a polar bear, a sniffer and a strider struck down", 120,
                Blocks.floor(18), List.of(new Actor(Kind.PANDA, -5.6, 0.0, -3.2, 90.0F).walking(0.03).dies(16, 0.4, -5.6, 2.0).seed(53),
                        new Actor(Kind.POLAR_BEAR, -2.2, 0.0, -3.0, 90.0F).walking(0.03).dies(22, 0.4, -2.2, 2.0).seed(54),
                        new Actor(Kind.SNIFFER, 1.8, 0.0, -3.8, 90.0F).walking(0.03).dies(28, 0.45, 1.8, 2.0).seed(55),
                        new Actor(Kind.STRIDER, 5.6, 0.0, -2.8, 70.0F).walking(0.03).dies(34, 0.4, 5.6, 2.0).seed(56)),
                0.0, 3.0, 12.5, 50.0, new Vector3d(0.0, 0.9, -3.2)));
        s.add(new Scene("pond", "fish killed in a pond float up belly first; the squid sinks to the bottom", 160,
                pond(), List.of(new Actor(Kind.COD, -2.6, -2.2, -2.6, 90.0F).walking(0.03).dies(10, 0.2, -2.6, 2.0).seed(57),
                        new Actor(Kind.SALMON, -0.8, -2.0, -3.6, 90.0F).walking(0.03).dies(14, 0.2, -0.8, 2.0).seed(58),
                        new Actor(Kind.PUFFERFISH, 0.6, -2.3, -2.2, 40.0F).dies(18, 0.2, 0.6, 2.0).seed(59),
                        new Actor(Kind.TROPICAL_FISH, 1.9, -1.9, -3.0, 90.0F).walking(0.03).dies(22, 0.2, 1.9, 2.0).seed(60),
                        new Actor(Kind.SQUID, 3.4, -2.2, -4.2, 0.0F).dies(26, 0.2, 3.4, 2.0).seed(61),
                        new Actor(Kind.DOLPHIN, -2.6, -2.4, -4.8, 90.0F).walking(0.05).dies(30, 0.2, -2.6, 2.0).seed(62)),
                0.0, 3.0, 7.0, 50.0, new Vector3d(0.0, -1.2, -3.2)));
        s.add(new Scene("slimes", "the smallest slime and magma cube, and a tadpole, struck down", 100,
                Blocks.floor(14), List.of(new Actor(Kind.SLIME, -1.4, 0.0, -2.2, 20.0F).dies(14, 0.4, -1.4, 2.0).seed(63),
                        new Actor(Kind.MAGMA_CUBE, 0.4, 0.0, -2.4, -20.0F).dies(18, 0.4, 0.4, 2.0).seed(64),
                        new Actor(Kind.TADPOLE, 2.0, 0.0, -2.0, 90.0F).dies(22, 0.3, 2.0, 2.0).seed(65)),
                0.0, 1.6, 5.0, 50.0, new Vector3d(0.3, 0.2, -2.2)));
        s.add(new Scene("guardian", "a guardian killed on the shore flops over", 110,
                Blocks.floor(14), List.of(new Actor(Kind.GUARDIAN, 0.5, 0.0, -2.5, 30.0F).dies(16, 0.4, 0.5, 2.0).seed(25)),
                0.75, 1.8, 6.0, 50.0, new Vector3d(0.5, 0.4, -2.3)));
        return s;
    }

    /** A pond three deep cut into the floor, its water's top just under the floor's. */
    private static Blocks pond() {
        Blocks b = Blocks.floor(14).fill(-14, -6, -14, 14, -5, 14, "stone");
        b.fill(-14, -4, -14, 14, -3, 14, "stone");
        b.clear(-5, -4, -6, 5, -1, 0).water(-5, -4, -6, 5, -1, 0);
        return b;
    }

    /** Steps down towards the camera: a ledge three high, then steps of half a block. */
    private static Blocks steps() {
        Blocks b = Blocks.floor(14);
        b.fill(-14, 0, -14, 14, 2, -4, "stone_bricks");
        // from the ledge's edge down to the floor: full steps and slabs, half a block each
        b.fill(-14, 0, -3, 14, 1, -3, "stone_bricks").fill(-14, 2, -3, 14, 2, -3, Blocks.SLAB, "stone_bricks");
        b.fill(-14, 0, -2, 14, 1, -2, "stone_bricks");
        b.fill(-14, 0, -1, 14, 0, -1, "stone_bricks").fill(-14, 1, -1, 14, 1, -1, Blocks.SLAB, "stone_bricks");
        b.fill(-14, 0, 0, 14, 0, 0, "stone_bricks");
        b.fill(-14, 0, 1, 14, 0, 1, Blocks.SLAB, "stone_bricks");
        return b;
    }

    // ------------------------------------------------------------------------------------------------ the run

    @Test
    void clips() throws Exception {
        String out = System.getProperty("rag.clips");
        Assumptions.assumeTrue(out != null, "-Drag.clips=<dir> writes the clips");
        String only = System.getProperty("rag.only", "");
        int fps = Integer.parseInt(System.getProperty("rag.fps", "30"));
        File dir = new File(out);
        dir.mkdirs();
        textures();
        for (Scene sc : scenes()) {
            if (!only.isEmpty() && !List.of(only.split(",")).contains(sc.name())) continue;
            run(sc, fps, dir);
        }
    }

    private static final Map<String, SoftRaster.Tex> TEX = new HashMap<>(), HURT = new HashMap<>();

    private static void textures() throws IOException {
        String jar = System.getProperty("rag.assets", "/root/.gradle/caches/forge_gradle/minecraft_repo/versions/1.20.1/client-extra.jar");
        try (ZipFile z = new ZipFile(jar)) {
            for (Kind k : Kind.values()) {
                load(z, k.texture, "assets/minecraft/textures/entity/" + k.texture + ".png");
                if (k.layer != null) load(z, k.layer, "assets/minecraft/textures/entity/" + k.layer + ".png");
            }
            for (String b : new String[]{"stone", "stone_bricks", "cobblestone", "deepslate"}) load(z, b, "assets/minecraft/textures/block/" + b + ".png");
        }
        // the killing blow's red: vanilla's overlay, three tenths red over the texture
        for (Map.Entry<String, SoftRaster.Tex> e : TEX.entrySet()) {
            SoftRaster.Tex t = e.getValue();
            int[] a = t.argb().clone();
            for (int i = 0; i < a.length; i++) {
                int c = a[i];
                int r = (int) (((c >> 16) & 255) * 0.7 + 255 * 0.3), g = (int) (((c >> 8) & 255) * 0.7), b = (int) ((c & 255) * 0.7);
                a[i] = (c & 0xFF000000) | (r << 16) | (g << 8) | b;
            }
            HURT.put(e.getKey(), new SoftRaster.Tex(a, t.tw(), t.th()));
        }
    }

    private static void load(ZipFile z, String key, String path) throws IOException {
        ZipEntry e = z.getEntry(path);
        if (e == null) return;
        try (InputStream in = z.getInputStream(e)) {
            TEX.put(key, SoftRaster.Tex.load(in));
        }
    }

    private static void run(Scene sc, int fps, File dir) throws Exception {
        File frames = new File(dir, sc.name());
        frames.mkdirs();
        for (File f : frames.listFiles()) f.delete();
        float dt = 20.0F / fps;
        int n = Math.round(sc.ticks() / dt);
        SoftRaster r = new SoftRaster(W, H, SS);
        Mesh mesh = new Mesh();
        List<BufferedImage> sheet = new ArrayList<>();
        int every = Math.max(1, n / 18);
        // each body its own world, as in the game (the blocks, from its own origin)
        Map<Actor, Blocks> worlds = new HashMap<>();
        // -Drag.az, -Drag.dist and -Drag.height look from elsewhere (az 1.57: from the side of a blow along z)
        double az = Double.parseDouble(System.getProperty("rag.az", String.valueOf(sc.az()))),
                dist = Double.parseDouble(System.getProperty("rag.dist", String.valueOf(sc.dist()))),
                height = Double.parseDouble(System.getProperty("rag.height", String.valueOf(sc.height())));
        // -Drag.follow keeps the first monster in the middle of the view
        boolean follow = System.getProperty("rag.follow") != null;
        Vector3d look = new Vector3d(sc.look());
        for (int i = 0; i < n; i++) {
            float t = i * dt;
            if (follow) {
                Actor f = sc.actors().get(0);
                Vector3d at = new Vector3d(f.mob.x, f.mob.y + 0.5, f.mob.z);
                if (f.rig != null) at.set(f.mob.x, f.mob.y, f.mob.z).add(f.rig.sim.root.x);
                look.lerp(at, i == 0 ? 1.0 : 0.2);
            }
            r.camera(new Vector3d(look).add(Math.sin(az) * dist, height, Math.cos(az) * dist), look, sc.fov());
            r.clear(SKY);
            drawBlocks(r, sc.world(), look);
            for (Actor a : sc.actors()) {
                Mob m = a.mob;
                if (t < a.dieAt) {
                    // alive: walking forward, as vanilla animates it
                    double yr = Math.toRadians(m.yaw);
                    m.x += -Math.sin(yr) * a.speed * dt;
                    m.z += Math.cos(yr) * a.speed * dt;
                    m.animate(t, a.speed > 0.0 ? 0.8F : 0.15F);
                } else {
                    if (a.rig == null) die(a, sc, worlds);
                    // the body ticks as the game ticks it, drawn between ticks
                    double tau = t - a.dieAt;
                    while (a.ticks < Math.ceil(tau)) {
                        a.ticks++;
                        if (a.tossAt > 0 && a.dieAt + a.ticks == a.tossAt) a.rig.toss(a.toss, new Vector3d(0.6, 0.0, 0.3), a.rnd);
                        if (a.ticks == 3 && a.dir == null) a.rig.slump(a.rnd);
                        a.rig.tick(worlds.get(a), a.ticks, a.rnd);
                    }
                    float pt = a.ticks == 0 ? 1.0F : (float) (tau - (a.ticks - 1));
                    m.poseFromBody(Math.min(1.0F, Math.max(0.0F, pt)));
                }
                mesh.clear();
                m.draw(mesh);
                // red for the killing blow's moment (its hurt time: ten ticks)
                boolean red = t >= a.dieAt && t < a.dieAt + 10;
                draw(r, mesh, (red ? HURT : TEX).get(a.kind.texture));
                if (a.kind.layer != null) {
                    mesh.clear();
                    m.drawLayer(mesh);
                    draw(r, mesh, (red ? HURT : TEX).get(a.kind.layer));
                }
            }
            drawWater(r, sc.world());
            BufferedImage img = compose(r.image(), sc.caption(), t);
            ImageIO.write(img, "png", new File(frames, String.format("f%04d.png", i)));
            if (i % every == 0 && sheet.size() < 18) sheet.add(img);
        }
        Process p = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-framerate", String.valueOf(fps), "-i",
                new File(frames, "f%04d.png").getPath(), "-c:v", "libx264", "-pix_fmt", "yuv420p", "-crf", "20",
                new File(dir, sc.name() + ".mp4").getPath()).inheritIO().start();
        p.waitFor();
        sheet(sheet, new File(dir, sc.name() + "-sheet.png"));
    }

    /** Taken apart in the pose it was last drawn in, thrown by the blow, as the game does it. */
    private static void die(Actor a, Scene sc, Map<Actor, Blocks> worlds) {
        Mob m = a.mob;
        RagRig rig = m.die();
        if (rig == null) throw new IllegalStateException(a.kind + " did not come apart");
        a.rig = rig;
        a.rnd = RandomSource.create(a.seed);
        Blocks w = new Blocks();
        w.solid.putAll(sc.world().solid);
        w.water.addAll(sc.world().water);
        w.at(m.x, m.y, m.z);
        worlds.put(a, w);
        rig.place(w);
        if (rig.spec.loose) rig.burst(a.rnd);
        if (rig.spec.curl || rig.spec.bellyUp) rig.rollOver(a.rnd.nextBoolean());
        Vector3d at = null;
        if (a.dir == null) return;
        if (a.head && rig.head != null) at = new Vector3d(rig.head.x).add(new Vector3d(a.dir).mul(-0.2));
        rig.blow(a.knock, a.scale, a.dir, at, a.rnd);
    }

    // ------------------------------------------------------------------------------------------------ drawing

    private static void drawBlocks(SoftRaster r, Blocks w, Vector3d near) {
        double[] uv0 = new double[2], uv1 = new double[2], uv2 = new double[2], uv3 = new double[2];
        for (Map.Entry<Long, double[][]> e : w.solid.entrySet()) {
            long k = e.getKey();
            int x = (int) (k >> 42), y = (int) ((k >> 22) & 0xFFFFF), z = (int) (k & 0x3FFFFF);
            if (x >= 1 << 21) x -= 1 << 22;
            if (y >= 1 << 19) y -= 1 << 20;
            if (z >= 1 << 21) z -= 1 << 22;
            if (Math.abs(x + 0.5 - near.x) > 13 || Math.abs(z + 0.5 - near.z) > 13) continue;
            SoftRaster.Tex tex = TEX.get(w.look.getOrDefault(k, "stone"));
            for (double[] b : e.getValue()) {
                double x0 = x + b[0], y0 = y + b[1], z0 = z + b[2], x1 = x + b[3], y1 = y + b[4], z1 = z + b[5];
                // each face not against a whole block
                for (int f = 0; f < 6; f++) {
                    int nx = f == 0 ? -1 : f == 1 ? 1 : 0, ny = f == 2 ? -1 : f == 3 ? 1 : 0, nz = f == 4 ? -1 : f == 5 ? 1 : 0;
                    boolean flush = (f == 0 && b[0] == 0) || (f == 1 && b[3] == 1) || (f == 2 && b[1] == 0) || (f == 3 && b[4] == 1)
                            || (f == 4 && b[2] == 0) || (f == 5 && b[5] == 1);
                    if (flush) {
                        double[][] nb = w.solid.get(Blocks.key(x + nx, y + ny, z + nz));
                        if (nb != null && nb == Blocks.FULL) continue;
                    }
                    double[][] q = face(f, x0, y0, z0, x1, y1, z1);
                    // the texture's share for the face's size
                    double su = f < 2 ? z1 - z0 : x1 - x0, sv = f == 2 || f == 3 ? z1 - z0 : y1 - y0;
                    uv0[0] = 0; uv0[1] = sv;
                    uv1[0] = su; uv1[1] = sv;
                    uv2[0] = su; uv2[1] = 0;
                    uv3[0] = 0; uv3[1] = 0;
                    r.tri(q[0], q[1], q[2], uv0, uv1, uv2, tex, 0x777777, nx, ny, nz, 0.0);
                    r.tri(q[0], q[2], q[3], uv0, uv2, uv3, tex, 0x777777, nx, ny, nz, 0.0);
                }
            }
        }
    }

    /** Water's top over what is drawn, see-through (a pond's: the bodies in it show under it). */
    private static void drawWater(SoftRaster r, Blocks w) {
        for (long k : w.water) {
            int x = (int) (k >> 42), y = (int) ((k >> 22) & 0xFFFFF), z = (int) (k & 0x3FFFFF);
            if (x >= 1 << 21) x -= 1 << 22;
            if (y >= 1 << 19) y -= 1 << 20;
            if (z >= 1 << 21) z -= 1 << 22;
            if (w.water.contains(Blocks.key(x, y + 1, z))) continue;
            double top = y + Blocks.TOP;
            double[] a = {x, top, z}, b = {x + 1, top, z}, c = {x + 1, top, z + 1}, d = {x, top, z + 1};
            r.blend(a, b, c, 0x2f4f86, 0.55);
            r.blend(a, c, d, 0x2f4f86, 0.55);
        }
    }

    /** A box's face as four corners, counter-clockwise from its lower left seen from outside. */
    private static double[][] face(int f, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (f) {
            case 0 -> new double[][]{{x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}, {x0, y1, z0}};
            case 1 -> new double[][]{{x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}};
            case 2 -> new double[][]{{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}};
            case 3 -> new double[][]{{x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}, {x0, y1, z0}};
            case 4 -> new double[][]{{x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}, {x1, y1, z0}};
            default -> new double[][]{{x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}, {x0, y1, z1}};
        };
    }

    private static void draw(SoftRaster r, Mesh mesh, SoftRaster.Tex tex) {
        for (float[] q : mesh.quads) {
            double[][] p = new double[4][], uv = new double[4][];
            for (int i = 0; i < 4; i++) {
                p[i] = new double[]{q[i * 5], q[i * 5 + 1], q[i * 5 + 2]};
                uv[i] = new double[]{q[i * 5 + 3], q[i * 5 + 4]};
            }
            r.tri(p[0], p[1], p[2], uv[0], uv[1], uv[2], tex, 0xAAAAAA, q[20], q[21], q[22], 0.0);
            r.tri(p[0], p[2], p[3], uv[0], uv[2], uv[3], tex, 0xAAAAAA, q[20], q[21], q[22], 0.0);
        }
    }

    private static BufferedImage compose(BufferedImage view, String caption, float t) {
        int top = 30;
        BufferedImage img = new BufferedImage(W, H + top, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(0x15181e));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());
        g.drawImage(view, 0, top, null);
        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 14));
        g.setColor(new Color(0xc8ccd6));
        g.drawString(caption, 10, 20);
        String time = String.format("%.1f s", t / 20.0F);
        g.setColor(new Color(0x9aa0ac));
        g.drawString(time, img.getWidth() - g.getFontMetrics().stringWidth(time) - 10, 20);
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
