package com.explorationremix.client.ragdoll;

import com.explorationremix.client.ragdoll.RagStage.Blocks;
import com.explorationremix.client.ragdoll.RagStage.Kind;
import com.explorationremix.client.ragdoll.RagStage.Mob;
import net.minecraft.util.RandomSource;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ragdoll deaths (0.32.x): every vanilla mob's model (monsters, animals, villagers, golems, fish) comes apart into its
 * pieces and goes back together exactly as it died; its body, thrown by the killing blow, falls, lands and comes to rest
 * on the blocks without sinking into them, flying apart or stretching at its joints; a spider, a frog and a bee end on
 * their backs, a dead fish floats up belly first; and a body is cheap enough to run many at once.
 */
class RagdollTest {
    /** Where each kind is when it dies: flyers a little up in the air. */
    private static double startHeight(Kind k) {
        return switch (k) {
            case GHAST -> 2.0;
            case PHANTOM, VEX -> 1.5;
            case BLAZE -> 0.6;
            case GUARDIAN, ELDER_GUARDIAN -> 0.3;
            case ALLAY, BEE, PARROT -> 1.0;
            default -> 0.0;
        };
    }

    /** The pieces each kind comes apart into. */
    private static int pieces(Kind k) {
        return switch (k) {
            case ZOMBIE, SKELETON, ENDERMAN, PIGLIN, DROWNED, VEX, WARDEN -> 6;
            // its arms are up (apart), so the folded arms are hidden: no piece of their own
            case VINDICATOR -> 6;
            case WITCH -> 5;
            case SPIDER, CAVE_SPIDER -> 11;
            case CREEPER, HOGLIN -> 6;
            case GHAST -> 10;
            case BLAZE -> 13;
            case GUARDIAN, ELDER_GUARDIAN -> 4;
            case PHANTOM -> 8;
            case SILVERFISH -> 7;
            case ENDERMITE -> 4;
            case RAVAGER -> 7;
            // a head, a body and four legs (a horse's, a wolf's, a fox's, a camel's and an axolotl's tail too; a cat's in two)
            case COW, MOOSHROOM, PIG, SHEEP, GOAT, PANDA, POLAR_BEAR, TURTLE, LLAMA -> 6;
            case HORSE, DONKEY, WOLF, FOX, CAMEL, AXOLOTL -> 7;
            case CAT -> 8;
            case CHICKEN, RABBIT, IRON_GOLEM, ALLAY, BEE, DOLPHIN -> 6;
            case SNOW_GOLEM, VILLAGER, PARROT, FROG -> 5;
            case SNIFFER -> 8;
            case STRIDER, SALMON -> 3;
            case SQUID -> 9;
            case COD -> 2;
            case TADPOLE, PUFFERFISH, TROPICAL_FISH, SLIME, MAGMA_CUBE -> 1;
        };
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void takenApartAndPutBackAsItDied(Kind k) {
        Mob m = new Mob(k, 0.5, 0.0, 0.5, 30.0F);
        m.animate(17.0F, 0.8F);
        float[][] before = corners(m);
        RagRig rig = m.die();
        assertNotNull(rig, k + " comes apart");
        assertEquals(pieces(k), rig.bodies.size(), k + "'s pieces: " + rig.names);
        // the model put back from its pieces at once: every cube where it was drawn
        m.poseFromBody(1.0F);
        float[][] after = corners(m);
        double worst = 0.0;
        for (int i = 0; i < before.length; i++)
            for (int c = 0; c < before[i].length; c++) worst = Math.max(worst, Math.abs(before[i][c] - after[i][c]));
        assertTrue(worst < 2.0E-3 * k.scale, k + ": a cube moved " + worst + " blocks putting it back");
    }

    /** Every cube corner of the model as posed now (the world), part by part. */
    private static float[][] corners(Mob m) {
        Xform[] w = m.world();
        float[][] out = new float[m.tree.size()][];
        Vector3d p = new Vector3d();
        for (int i = 0; i < m.tree.size(); i++) {
            float[] c = m.tree.cubes[i];
            out[i] = new float[c.length / 6 * 24];
            for (int k = 0, o = 0; k < c.length; k += 6)
                for (int corner = 0; corner < 8; corner++) {
                    w[i].apply(((corner & 1) == 0 ? c[k] : c[k + 3]) / 16.0, ((corner & 2) == 0 ? c[k + 1] : c[k + 4]) / 16.0,
                            ((corner & 4) == 0 ? c[k + 2] : c[k + 5]) / 16.0, p);
                    out[i][o++] = (float) p.x;
                    out[i][o++] = (float) p.y;
                    out[i][o++] = (float) p.z;
                }
        }
        return out;
    }

    // ------------------------------------------------------------------------------------------------ falling

    /** What became of a body thrown by a blow onto a floor: where it lay, how low it went, and so on. */
    record Fall(RagRig rig, Mob mob, int ticks, double lowest, double widestGap, double travelled, Quaterniond startTurn, int gapAt, double restGap) {}

    /** {@code k} dies {@code y} up over a stone floor, struck from its front by a blow with vanilla's knockback, and falls. */
    static Fall fall(Kind k, Blocks world, double x, double y, double z, float yaw, double knock, long seed) {
        Mob m = new Mob(k, x, y, z, yaw);
        m.animate(17.0F, 0.8F);
        RagRig rig = m.die();
        assertNotNull(rig, k + " comes apart");
        world.at(m.x, m.y, m.z);
        rig.place(world);
        RandomSource rnd = RandomSource.create(seed);
        if (rig.spec.loose) rig.burst(rnd);
        if (rig.spec.curl || rig.spec.bellyUp) rig.rollOver(rnd.nextBoolean());
        // knocked back away from the blow (its front), and up: the game's 0.4 a tick each way
        double yr = Math.toRadians(yaw);
        Vector3d front = new Vector3d(-Math.sin(yr), 0.0, Math.cos(yr));
        Vector3d dir = new Vector3d(front).negate();
        if (knock > 0.0) rig.blow(new Vector3d(dir).mul(knock).add(0.0, knock * 0.75, 0.0), 1.0, dir, null, rnd);
        else rig.slump(rnd);
        Vector3d start = new Vector3d(rig.sim.root.x);
        Quaterniond startTurn = new Quaterniond(rig.sim.root.q);
        double lowest = Double.MAX_VALUE, gap = 0.0;
        int t = 0, gapAt = 0;
        while (t < 600 && !rig.sim.asleep) {
            t++;
            rig.tick(world, t, rnd);
            assertTrue(RagStage.finite(rig), k + " tick " + t + ": a piece is not a number");
            lowest = Math.min(lowest, RagStage.lowest(rig) + m.y);
            double g = RagStage.widestGap(rig);
            if (g > gap) {
                gap = g;
                gapAt = t;
            }
        }
        double travelled = Math.hypot(rig.sim.root.x.x - start.x, rig.sim.root.x.z - start.z);
        return new Fall(rig, m, t, lowest, gap, travelled, startTurn, gapAt, RagStage.widestGap(rig));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void fallsAndRestsOnTheFloor(Kind k) {
        Fall f = fall(k, Blocks.floor(12), 0.5, startHeight(k), 0.5, 30.0F, 8.0, 7L);
        double s = Math.max(1.0, k.scale);
        String what = String.format(Locale.ROOT, "%s: rested after %d ticks, lowest %.3f, widest gap %.3f (tick %d; %.3f at rest), travelled %.2f",
                k, f.ticks(), f.lowest(), f.widestGap(), f.gapAt(), f.restGap(), f.travelled());
        System.out.println(what);
        assertTrue(f.rig().sim.asleep, what + " (never came to rest)");
        assertTrue(f.lowest() > -0.06, what + " (sank into the floor)");
        assertTrue(f.widestGap() < 0.05 * s, what + " (stretched at a joint)");
        assertTrue(f.travelled() < 4.0 * s, what + " (flew off)");
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = {"ZOMBIE", "SPIDER", "CREEPER", "WITCH"})
    void slumpsWithNoBlow(Kind k) {
        Fall f = fall(k, Blocks.floor(12), 0.5, 0.0, 0.5, -60.0F, 0.0, 11L);
        assertTrue(f.rig().sim.asleep, k + " never came to rest after slumping");
        assertTrue(f.lowest() > -0.06, k + " sank into the floor: " + f.lowest());
        assertTrue(f.travelled() < 1.5, k + " slid " + f.travelled() + " blocks with no blow");
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = {"ZOMBIE", "VILLAGER", "WITCH", "VINDICATOR", "IRON_GOLEM", "CREEPER", "COW", "HORSE", "CHICKEN", "STRIDER", "SQUID"})
    void aDeadBodyDoesNotStayStanding(Kind k) {
        // dead on its feet with nothing to push it over (no blow, no slump): it is laid down all the same
        Mob m = new Mob(k, 0.5, 0.0, 0.5, 10.0F);
        m.animate(0.0F, 0.0F);
        RagRig rig = m.die();
        assertNotNull(rig, k + " comes apart");
        Blocks w = Blocks.floor(12).at(m.x, m.y, m.z);
        rig.place(w);
        RandomSource rnd = RandomSource.create(4L);
        Quaterniond start = new Quaterniond(rig.sim.root.q);
        for (int t = 1; t <= 200; t++) rig.tick(w, t, rnd);
        Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(start).conjugate());
        Vector3d up = since.transform(new Vector3d(rig.up));
        assertTrue(up.y < 0.6, k + " still stands: its up is " + up);
        assertTrue(rig.sim.asleep, k + " never came to rest");
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void staysStillOnceAtRest(Kind k) {
        // the game puffs a body away once it has lain still its few seconds: nothing may keep waking one that lies still
        // (a spider's curled legs stick up off the floor, held there by its joints, not by a block)
        Blocks w = Blocks.floor(12);
        Fall f = fall(k, w, 0.5, startHeight(k), 0.5, 30.0F, 8.0, 7L);
        RagRig rig = f.rig();
        RandomSource rnd = RandomSource.create(3L);
        int still = 0;
        for (int t = f.ticks() + 1; t <= f.ticks() + 200; t++) {
            rig.tick(w, t, rnd);
            still = rig.sim.asleep ? still + 1 : 0;
        }
        assertTrue(still >= 120, k + " keeps waking: still only " + still + " ticks at the end");
    }

    @Test
    void aBodyAtRestFallsWhenTheBlockUnderItGoes() {
        Blocks w = Blocks.floor(12);
        Fall f = fall(Kind.ZOMBIE, w, 0.5, 0.0, 0.5, 30.0F, 8.0, 7L);
        RagRig rig = f.rig();
        assertTrue(rig.sim.asleep, "never came to rest");
        double y0 = rig.sim.root.x.y;
        // the floor's top layer mined away from under it
        w.clear(-12, -1, -12, 12, -1, 12);
        RandomSource rnd = RandomSource.create(3L);
        for (int t = f.ticks() + 1; t <= f.ticks() + 60; t++) rig.tick(w, t, rnd);
        assertTrue(rig.sim.root.x.y < y0 - 0.7, "it hangs where its floor was: " + y0 + " to " + rig.sim.root.x.y);
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, mode = EnumSource.Mode.EXCLUDE, names = {"TURTLE", "AXOLOTL"})
    void aStruckBodyEndsLyingDown(Kind k) {
        Blocks w = Blocks.floor(12);
        Fall f = fall(k, w, 0.5, startHeight(k), 0.5, 30.0F, 8.0, 7L);
        RagRig rig = f.rig();
        RagSpec s = rig.spec;
        Assumptions.assumeTrue((s.tip > 0.0 || s.roll >= 0.5) && !s.whole && !s.loose && !s.breakApart && !s.curl && !s.bellyUp,
                k + " has a death of its own");
        RandomSource rnd = RandomSource.create(3L);
        for (int t = f.ticks() + 1; t <= f.ticks() + 200; t++) rig.tick(w, t, rnd);
        Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(f.startTurn()).conjugate());
        Vector3d up = since.transform(new Vector3d(rig.up));
        assertTrue(up.y < 0.75, k + " still sits or stands up: its up is " + up);
    }

    @ParameterizedTest
    @EnumSource(value = Kind.class, names = {"TURTLE", "AXOLOTL"})
    void aBodyLowOnItsBellyIsLeftAsItLies(Kind k) {
        // a turtle's shell or an axolotl's belly is already lying down: nothing tips it over
        Mob m = new Mob(k, 0.5, 0.0, 0.5, 10.0F);
        m.animate(0.0F, 0.0F);
        RagRig rig = m.die();
        assertNotNull(rig, k + " comes apart");
        Blocks w = Blocks.floor(12).at(m.x, m.y, m.z);
        rig.place(w);
        RandomSource rnd = RandomSource.create(4L);
        Quaterniond start = new Quaterniond(rig.sim.root.q);
        Vector3d from = new Vector3d(rig.sim.root.x);
        for (int t = 1; t <= 200; t++) rig.tick(w, t, rnd);
        Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(start).conjugate());
        Vector3d up = since.transform(new Vector3d(rig.up));
        assertTrue(up.y > 0.8, k + " was turned over: its up is " + up);
        assertTrue(rig.sim.root.x.distance(from) < 0.5, k + " moved " + rig.sim.root.x.distance(from));
    }

    @Test
    void zombieFallsDownALedgeAndRests() {
        // a ledge 3 blocks high, the zombie on its edge knocked off it
        Blocks w = Blocks.floor(12).fill(-12, 0, -12, 12, 2, 0, "stone");
        Fall f = fall(Kind.ZOMBIE, w, 0.5, 3.0, -0.3, 180.0F, 8.0, 3L);
        assertTrue(f.rig().sim.asleep, "never came to rest");
        // it fell off and lies below
        assertTrue(f.rig().sim.root.x.y + f.mob().y < 1.5, "still on the ledge: " + (f.rig().sim.root.x.y + f.mob().y));
        assertTrue(f.lowest() > -0.06, "sank into the floor: " + f.lowest());
    }

    @Test
    void zombieRestsOnStepsWithoutSliding() {
        // slabs and a step up, like a stair
        Blocks w = Blocks.floor(12).fill(-12, 0, 1, 12, 0, 1, Blocks.SLAB, "stone").fill(-12, 0, 2, 12, 0, 12, "stone");
        Fall f = fall(Kind.ZOMBIE, w, 0.5, 0.0, 0.0, 180.0F, 8.0, 5L);
        assertTrue(f.rig().sim.asleep, "never came to rest on the steps");
        assertTrue(f.lowest() > -0.06, "sank in: " + f.lowest());
        assertTrue(f.widestGap() < 0.05, "stretched at a joint: " + f.widestGap());
    }

    @Test
    void sinksSlowlyThroughWaterToTheBottom() {
        Blocks w = Blocks.floor(12).fill(-12, -6, -12, 12, -5, 12, "stone").clear(-4, -4, -4, 4, -1, 4).water(-4, -4, -4, 4, 0, 4);
        // through the floor's middle: a pool four deep
        w.clear(-4, -2, -4, 4, -1, 4);
        Fall f = fall(Kind.ZOMBIE, w, 0.5, 0.0, 0.5, 0.0F, 4.0, 9L);
        assertTrue(f.ticks() > 40, "sank too fast: " + f.ticks() + " ticks");
        assertTrue(f.lowest() > -4.06, "sank into the pool's bottom: " + f.lowest());
    }

    @Test
    void spiderEndsOnItsBack() {
        for (long seed = 1; seed <= 4; seed++) {
            Fall f = fall(Kind.SPIDER, Blocks.floor(12), 0.5, 0.0, 0.5, 15.0F * seed, 6.0, seed);
            RagRig rig = f.rig();
            // its thorax's up as it died, now
            Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(f.startTurn()).conjugate());
            Vector3d up = since.transform(new Vector3d(rig.up));
            assertTrue(up.y < -0.6, "spider " + seed + " not on its back: its up is " + up);
            assertTrue(rig.sim.asleep, "spider " + seed + " never came to rest");
        }
    }

    @Test
    void frogsAndBeesEndOnTheirBacks() {
        for (Kind k : new Kind[]{Kind.FROG, Kind.BEE})
            for (long seed = 1; seed <= 3; seed++) {
                Fall f = fall(k, Blocks.floor(12), 0.5, startHeight(k), 0.5, 40.0F * seed, 6.0, seed);
                RagRig rig = f.rig();
                Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(f.startTurn()).conjugate());
                Vector3d up = since.transform(new Vector3d(rig.up));
                assertTrue(up.y < -0.6, k + " " + seed + " not on its back: its up is " + up);
                assertTrue(rig.sim.asleep, k + " " + seed + " never came to rest");
            }
    }

    @Test
    void deadFishFloatUpBellyFirst() {
        // a pool three deep, its water's top 8/9 up its top block (y 2.89)
        Blocks w = Blocks.floor(12).fill(-12, 0, -12, 12, 2, 12, "stone").clear(-6, 0, -6, 6, 2, 6).water(-6, 0, -6, 6, 2, 6);
        for (Kind k : new Kind[]{Kind.COD, Kind.PUFFERFISH, Kind.SALMON}) {
            Mob m = new Mob(k, 0.5, 0.6, 0.5, 20.0F);
            m.animate(5.0F, 0.0F);
            RagRig rig = m.die();
            w.at(m.x, m.y, m.z);
            assertTrue(rig.place(w), k + " placed");
            RandomSource rnd = RandomSource.create(3L);
            rig.rollOver(rnd.nextBoolean());
            Quaterniond start = new Quaterniond(rig.sim.root.q);
            rig.blow(new Vector3d(1.0, 1.0, 0.0), 1.0, new Vector3d(1, 0, 0), null, rnd);
            for (int t = 1; t <= 200; t++) rig.tick(w, t, rnd);
            double top = 2.0 + Blocks.TOP, y = rig.sim.root.x.y + m.y;
            Quaterniond since = new Quaterniond(rig.sim.root.q).mul(new Quaterniond(start).conjugate());
            Vector3d up = since.transform(new Vector3d(rig.up));
            assertTrue(Math.abs(y - top) < 0.25, k + " is not afloat at the top: its middle at " + y + ", the water's top at " + top);
            assertTrue(up.y < -0.6, k + " not belly up: its up is " + up);
        }
    }

    @Test
    void aSquidIsSetDownOutOfTheGroundNotFlungFromIt() {
        // drawn upright, its tentacles hang a block below its feet: set down on them, it sags onto them and is tipped
        // over where it is (about two blocks in all), not flung
        Fall f = fall(Kind.SQUID, Blocks.floor(12), 0.5, 0.0, 0.5, 0.0F, 0.0, 5L);
        assertTrue(f.rig().sim.asleep, "never came to rest");
        assertTrue(f.travelled() < 2.5, "flung " + f.travelled() + " blocks");
    }

    @Test
    void aMobDeepInAWallIsLeftToVanilla() {
        Mob m = new Mob(Kind.ZOMBIE, 0.5, 0.0, 0.5, 0.0F);
        m.animate(5.0F, 0.0F);
        RagRig rig = m.die();
        Blocks w = Blocks.floor(12).fill(-2, 0, -2, 2, 3, 2, "stone").at(m.x, m.y, m.z);
        assertTrue(!rig.place(w), "a body inside stone is not taken apart");
    }

    @Test
    void skeletonsBonesComeApartOnLanding() {
        Fall f = fall(Kind.SKELETON, Blocks.floor(12), 0.5, 0.0, 0.5, 30.0F, 8.0, 2L);
        long broken = f.rig().sim.joints.stream().filter(j -> j.broken).count();
        assertEquals(f.rig().sim.joints.size(), broken, "its joints all let go when it landed");
        assertTrue(f.rig().sim.asleep, "its bones never came to rest");
        assertTrue(f.lowest() > -0.06, "a bone sank into the floor: " + f.lowest());
    }

    @Test
    void blazeRodsDropLooseRoundIt() {
        Fall f = fall(Kind.BLAZE, Blocks.floor(12), 0.5, 0.6, 0.5, 0.0F, 6.0, 4L);
        assertTrue(f.rig().sim.joints.isEmpty(), "a blaze's rods are joined to nothing");
        assertTrue(f.rig().sim.asleep, "the rods never came to rest");
        // they lie scattered about where it died, not flung far
        for (RagSim.Body b : f.rig().bodies) assertTrue(Math.hypot(b.x.x, b.x.z) < 4.0, "a rod flew off: " + b.x);
    }

    // ------------------------------------------------------------------------------------------------ cost

    @Test
    void aBodyIsCheapEnoughForMany() {
        // warm up, then a zombie's first 40 ticks (thrown, falling, landing: its dearest)
        for (int i = 0; i < 4; i++) fall(Kind.ZOMBIE, Blocks.floor(12), 0.5, 0.0, 0.5, 30.0F, 8.0, i);
        long total = 0L;
        int ticks = 0;
        for (int i = 0; i < 6; i++) {
            Mob m = new Mob(Kind.ZOMBIE, 0.5, 0.0, 0.5, 30.0F + i * 40.0F);
            m.animate(17.0F, 0.8F);
            RagRig rig = m.die();
            Blocks w = Blocks.floor(12).at(m.x, m.y, m.z);
            rig.blow(new Vector3d(8.0, 6.0, 0.0), 1.0, new Vector3d(1, 0, 0), null, RandomSource.create(1L));
            for (int t = 0; t < 40; t++) {
                long t0 = System.nanoTime();
                rig.sim.tick(w);
                total += System.nanoTime() - t0;
                ticks++;
            }
        }
        double ms = total / 1.0E6 / ticks;
        System.out.printf(Locale.ROOT, "a zombie's body: %.3f ms a tick while it falls%n", ms);
        // 24 at once would be well under a tenth of a frame's budget at 20 ticks a second
        assertTrue(ms < 1.0, "a body costs " + ms + " ms a tick");
    }
}
