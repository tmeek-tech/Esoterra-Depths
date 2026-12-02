package com.explorationremix.client.ragdoll;

import com.explorationremix.client.ragdoll.RagStage.Blocks;
import com.explorationremix.client.render.SkeinChains;
import com.explorationremix.creature.body.Limp;
import com.explorationremix.creature.body.LimpPoses;
import com.explorationremix.creature.body.LimpPoses.Kind;
import net.minecraft.util.RandomSource;
import org.joml.Matrix4f;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ragdoll deaths for our own creatures (0.32.8): each comes apart from its pose as it died and goes back together exactly
 * so; its body, thrown by the killing blow, falls and comes to rest on the blocks without sinking into them or stretching
 * at its joints, nothing of it drawn through the rock; and each keeps its own touch (Taran's card): the Mossback ends
 * belly up, the Stilt Mantis folds its stilts and drops onto its belly or side, the Chimney Spider's spines splay flat
 * round it, the Heliozoa's droop to the rock, a Skein's plates turn over onto their backs, and a giant Skein slumps in
 * heavy loops.
 */
class LimpTest {
    static String id(Kind k) {
        return switch (k) {
            case MOSSBACK -> "mossback";
            case MANTIS -> "stilt_mantis";
            case LURKER -> "chimney_lurker";
            case EMBER -> "ember_urchin";
        };
    }

    private static final Limp.Light LIT = (x, y, z) -> 0xF000F0;

    /** Every corner of a pose as it is placed now. */
    private static float[] corners(Limp pose) {
        int n = pose.corners();
        float[] out = new float[n * 3];
        for (int i = 0; i < n; i++) {
            out[i * 3] = pose.xs()[i];
            out[i * 3 + 1] = pose.ys()[i];
            out[i * 3 + 2] = pose.zs()[i];
        }
        return out;
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void takenApartAndPutBackAsItDied(Kind k) {
        Limp pose = LimpPoses.pose(k, 0.5, 0.5, 30.0, 20, 25);
        float[] before = corners(pose);
        RagRig rig = LimpRig.build(RagSpec.limp(id(k)), pose);
        assertNotNull(rig, k + " comes apart");
        System.out.println(k + ": " + rig.bodies.size() + " pieces, " + rig.sim.joints.size() + " joints");
        // put back at once, where it died: every corner where it was drawn
        rig.limp.place(pose, rig, 1.0F, 0, 0, 0, 0, 0, 0, LIT, 0.0);
        float[] after = corners(pose);
        double worst = 0.0;
        int at = -1;
        for (int i = 0; i < before.length; i++) {
            double d = Math.abs(before[i] - after[i]);
            if (d > worst) {
                worst = d;
                at = i / 3;
            }
        }
        assertTrue(worst < 2.0E-3, k + ": corner " + at + " of " + pose.corners() + " moved " + worst + " blocks putting it back");
    }

    @Test
    void chainsPutBackAsTheyDied() {
        for (boolean giant : new boolean[]{false, true}) {
            Limp chain = SkeinChains.lying(giant, 0.5, 0.0, 0.5, 20.0, giant ? 3.0 : 12.0, giant ? 0.0 : 0.0);
            int n = SkeinChains.pieces(chain);
            Matrix4f[] before = new Matrix4f[n];
            for (int i = 0; i < n; i++) before[i] = new Matrix4f(SkeinChains.frame(chain, i));
            RagRig rig = LimpRig.build(RagSpec.limp(giant ? "giant_skein" : "skein"), chain);
            assertNotNull(rig, (giant ? "giant" : "skein") + " comes apart");
            assertEquals(n, rig.bodies.size());
            assertEquals(n - 1, rig.sim.joints.size());
            rig.limp.place(chain, rig, 1.0F, 0, 0, 0, 0, 0, 0, LIT, 0.0);
            for (int i = 0; i < n; i++) {
                Matrix4f a = before[i], b = SkeinChains.frame(chain, i);
                assertTrue(a.equals(b, 1.0E-4F), "piece " + i + " moved putting it back: " + a + " to " + b);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ falling

    /** What became of a body thrown by a blow onto a floor. */
    record Fall(RagRig rig, Limp pose, int ticks, double lowest, double widestGap, double travelled, Quaterniond startTurn, Blocks world) {}

    /** A body made from {@code pose}, struck from its front by a blow with vanilla's knockback ({@code knock} blocks a second), falls. */
    static Fall fall(String kind, Limp pose, Blocks world, double yaw, double knock, long seed) {
        RagRig rig = LimpRig.build(RagSpec.limp(kind), pose);
        assertNotNull(rig, kind + " comes apart");
        world.at(0, 0, 0);
        assertTrue(rig.place(world), kind + " is set down");
        RandomSource rnd = RandomSource.create(seed);
        if (rig.spec.curl || rig.spec.bellyUp) rig.rollOver(rnd.nextBoolean());
        if (rig.spec.pieceRoll > 0.0) rig.sim.pieceRollSign = rnd.nextBoolean() ? 1.0 : -1.0;
        double yr = Math.toRadians(yaw);
        Vector3d dir = new Vector3d(Math.sin(yr), 0.0, -Math.cos(yr));
        if (knock > 0.0) rig.blow(new Vector3d(dir).mul(knock).add(0.0, knock * 0.75, 0.0), 1.0, dir, null, rnd);
        else rig.slump(rnd);
        Vector3d start = new Vector3d(rig.sim.root.x);
        Quaterniond startTurn = new Quaterniond(rig.sim.root.q);
        double lowest = Double.MAX_VALUE, gap = 0.0;
        int t = 0;
        while (t < 600 && !rig.sim.asleep) {
            t++;
            rig.tick(world, t, rnd);
            assertTrue(RagStage.finite(rig), kind + " tick " + t + ": a piece is not a number");
            lowest = Math.min(lowest, RagStage.lowest(rig));
            gap = Math.max(gap, RagStage.widestGap(rig));
        }
        double travelled = Math.hypot(rig.sim.root.x.x - start.x, rig.sim.root.x.z - start.z);
        return new Fall(rig, pose, t, lowest, gap, travelled, startTurn, world);
    }

    /** Its middle piece's up as it died, now. */
    static Vector3d upNow(Fall f) {
        Quaterniond since = new Quaterniond(f.rig().sim.root.q).mul(new Quaterniond(f.startTurn()).conjugate());
        return since.transform(new Vector3d(f.rig().up));
    }

    /**
     * The knockback a sword's blow gives it (blocks a second): vanilla's 0.4 a tick, less its resistance (none for a
     * Heliozoa: it slumps where it stands).
     */
    static double knock(Kind k) {
        return switch (k) {
            case MOSSBACK -> 8.0 * 0.25;
            case MANTIS -> 8.0;
            case LURKER -> 8.0 * 0.5;
            case EMBER -> 0.0;
        };
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void fallsAndRestsOnTheFloor(Kind k) {
        Fall f = fall(id(k), LimpPoses.pose(k, 0.5, 0.5, 30.0, 20, 25), Blocks.floor(12), 30.0, knock(k), 7L);
        double s = f.rig().spec.size;
        String what = String.format(Locale.ROOT, "%s: rested after %d ticks, lowest %.3f, widest gap %.3f, travelled %.2f, up %s",
                k, f.ticks(), f.lowest(), f.widestGap(), f.travelled(), upNow(f));
        System.out.println(what);
        assertTrue(f.rig().sim.asleep, what + " (never came to rest)");
        assertTrue(f.lowest() > -0.06, what + " (sank into the floor)");
        assertTrue(f.widestGap() < 0.05 * s, what + " (stretched at a joint)");
        assertTrue(f.travelled() < 4.0 * s, what + " (flew off)");
    }

    // ------------------------------------------------------------------------------------------------ its own touch

    /** How far each of its pose's pulled joints is from where it is pulled (the bone's way, radians), on the whole. */
    static double wantMiss(RagRig rig) {
        double sum = 0.0;
        Quaterniond rel = new Quaterniond();
        Vector3d now = new Vector3d(), want = new Vector3d();
        for (RagRig.Want w : rig.wants) {
            w.joint().relative(rel).transform(now.set(1, 0, 0));
            w.to().transform(want.set(1, 0, 0));
            sum += now.angle(want);
        }
        return rig.wants.isEmpty() ? 0.0 : sum / rig.wants.size();
    }

    /** Its pose's corners placed where its body lies now, {@code age} ticks dead (its spines laid down). */
    static void placeNow(Fall f, int age) {
        f.rig().limp.place(f.pose(), f.rig(), 1.0F, 0, 0, 0, 0, 0, 0, LIT, age);
    }

    /** The highest of its corners at least {@code share} of its reach out from its middle (flat), and how many there are. */
    static double[] outerRing(Limp pose, double share) {
        Vector3d mid = LimpPoses.middle(pose);
        int n = pose.corners();
        double reach = 0.0;
        for (int i = 0; i < n; i++) reach = Math.max(reach, Math.hypot(pose.xs()[i] - mid.x, pose.zs()[i] - mid.z));
        double top = -Double.MAX_VALUE;
        int count = 0;
        for (int i = 0; i < n; i++) {
            if (Math.hypot(pose.xs()[i] - mid.x, pose.zs()[i] - mid.z) < share * reach) continue;
            top = Math.max(top, pose.ys()[i]);
            count++;
        }
        return new double[]{top, count};
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void nothingDrawnLiesInTheRock(Kind k) {
        Fall f = fall(id(k), LimpPoses.pose(k, 0.5, 0.5, 30.0, 20, 25), Blocks.floor(12), 30.0, knock(k), 7L);
        placeNow(f, 80);
        double low = Double.MAX_VALUE;
        for (int i = 0; i < f.pose().corners(); i++) low = Math.min(low, f.pose().ys()[i]);
        // its feelers, ferns, teeth and spines pressed flat on the rock, not drawn through it
        assertTrue(low > -0.02, k + ": a corner drawn " + low + " into the floor");
    }

    @Test
    void mossbackEndsBellyUp() {
        for (long seed = 0; seed < 6; seed++) {
            Fall f = fall("mossback", LimpPoses.pose(Kind.MOSSBACK, 0.5, 0.5, seed * 60.0, 20, 10 + (int) seed * 4), Blocks.floor(12),
                    seed * 60.0 + 20.0, knock(Kind.MOSSBACK), seed);
            assertTrue(upNow(f).y < -0.8, "seed " + seed + ": lies with its back up " + upNow(f));
        }
    }

    /** How far its knees are from folded (each leg's second want: MantisPose.plan pulls each hip, then its knee), on the whole. */
    static double kneeMiss(RagRig rig) {
        double sum = 0.0;
        int n = 0;
        for (int i = 1; i < rig.wants.size(); i += 2, n++) sum += rig.wants.get(i).miss();
        return sum / Math.max(1, n);
    }

    @Test
    void mantisFoldsItsStiltsAndDrops() {
        for (long seed = 0; seed < 6; seed++) {
            Limp pose = LimpPoses.pose(Kind.MANTIS, 0.5, 0.5, seed * 60.0, 20, 10 + (int) seed * 4);
            RagRig before = LimpRig.build(RagSpec.limp("stilt_mantis"), pose);
            double missThen = kneeMiss(before);
            Fall f = fall("stilt_mantis", pose, Blocks.floor(12), seed * 60.0 + 20.0, knock(Kind.MANTIS), seed);
            double missNow = kneeMiss(f.rig());
            String what = String.format(Locale.ROOT, "seed %d: its knees %.0f degrees from folded as it died, %.0f at rest, its middle %.2f up",
                    seed, Math.toDegrees(missThen), Math.toDegrees(missNow), f.rig().sim.root.x.y);
            System.out.println(what);
            // its stilts folded at the knee, and it has dropped off them onto its belly or side
            assertTrue(missNow < Math.toRadians(20.0) && missNow < 0.6 * missThen, what);
            assertTrue(f.rig().sim.root.x.y < 0.7, what);
        }
    }

    /** Its corners' mean height. */
    static double meanHeight(Limp pose) {
        return LimpPoses.middle(pose).y;
    }

    @Test
    void chimneySpiderSplaysItsSpinesFlat() {
        Limp pose = LimpPoses.pose(Kind.LURKER, 0.5, 0.5, 30.0, 20, 25);
        double highThen = meanHeight(pose);
        double[] then = outerRing(pose, 0.85);
        Fall f = fall("chimney_lurker", pose, Blocks.floor(12), 30.0, knock(Kind.LURKER), 7L);
        placeNow(f, 60);
        double[] now = outerRing(pose, 0.85);
        String what = String.format(Locale.ROOT, "its spines' ends %.2f high as it died (%d corners), %.2f at rest (%d)", then[0],
                (int) then[1], now[0], (int) now[1]);
        System.out.println(what);
        // every spine laid out on the rock round it, sloping down to it from the test, and the whole of it flat
        assertTrue(now[0] < 0.3 && now[1] > 0, what);
        assertTrue(meanHeight(pose) < 0.6 * highThen, "its corners " + highThen + " up on the whole as it died, " + meanHeight(pose) + " at rest");
    }

    @Test
    void heliozoaDroopsItsSpinesToTheRock() {
        Limp pose = LimpPoses.pose(Kind.EMBER, 0.5, 0.5, 30.0, 20, 25);
        double[] then = outerRing(pose, 0.9);
        Fall f = fall("ember_urchin", pose, Blocks.floor(12), 30.0, knock(Kind.EMBER), 7L);
        placeNow(f, 60);
        double[] now = outerRing(pose, 0.9);
        String what = String.format(Locale.ROOT, "its spines' ends %.2f high as it died (%d corners), %.2f at rest (%d)", then[0],
                (int) then[1], now[0], (int) now[1]);
        System.out.println(what);
        // every spine arched over and down, its end on the rock round the ball
        assertTrue(now[0] < 0.4 && now[1] > 0, what);
    }

    @Test
    void skeinTurnsItsPlatesOver() {
        Limp chain = SkeinChains.lying(false, 0.5, 0.0, 0.5, 20.0, 12.0, 0.0);
        Fall f = fall("skein", chain, Blocks.floor(40), 20.0, 8.0 * 0.2, 7L);
        placeNow(f, 80);
        int n = SkeinChains.pieces(chain), over = 0;
        for (int i = 1; i < n; i++) if (SkeinChains.frame(chain, i).m11() < -0.5F) over++;
        System.out.println("skein: " + over + " of " + (n - 1) + " plates on their backs");
        assertTrue(over >= (n - 1) * 0.8, over + " of " + (n - 1) + " plates on their backs");
    }

    /** How much a chain turns along its length (radians, all told), and how many times its turning changes hand. */
    static double[] winding(Limp chain) {
        int n = SkeinChains.pieces(chain);
        double sum = 0.0, last = 0.0;
        int changes = 0;
        for (int i = 1; i + 1 < n; i++) {
            Matrix4f a = SkeinChains.frame(chain, i), b = SkeinChains.frame(chain, i + 1);
            double ha = Math.atan2(a.m20(), a.m22()), hb = Math.atan2(b.m20(), b.m22());
            double d = Math.atan2(Math.sin(hb - ha), Math.cos(hb - ha));
            sum += Math.abs(d);
            if (Math.abs(d) > Math.toRadians(4)) {
                if (last != 0.0 && Math.signum(d) != Math.signum(last)) changes++;
                last = d;
            }
        }
        return new double[]{sum, changes};
    }

    @Test
    void giantSkeinSlumpsInHeavyLoops() {
        Limp chain = SkeinChains.lying(true, 0.5, 0.0, 0.5, 20.0, 3.0, 0.0);
        double[] then = winding(chain);
        long t0 = System.nanoTime();
        Fall f = fall("giant_skein", chain, Blocks.floor(40), 20.0, 0.0, 7L);
        double ms = (System.nanoTime() - t0) / 1.0E6 / Math.max(1, f.ticks());
        placeNow(f, 80);
        double[] now = winding(chain);
        String what = String.format(Locale.ROOT, "giant: turns %.0f degrees along it as it died, %.0f at rest, its turning changing hand %d times; %.2f ms a tick",
                Math.toDegrees(then[0]), Math.toDegrees(now[0]), (int) now[1], ms);
        System.out.println(what);
        // a gentle curve to loops: twice the turning at least, back and forth along it
        assertTrue(now[0] > 2.0 * then[0] && now[0] > Math.toRadians(120), what);
        assertTrue(now[1] >= 2, what);
    }

    @Test
    void chainsFallAndRestOnTheFloor() {
        for (boolean giant : new boolean[]{false, true}) {
            String kind = giant ? "giant_skein" : "skein";
            Limp chain = SkeinChains.lying(giant, 0.5, 0.0, 0.5, 20.0, giant ? 3.0 : 12.0, 0.0);
            // a Skein shrugs off most of a blow, a giant all of it
            Fall f = fall(kind, chain, Blocks.floor(40), 20.0, giant ? 0.0 : 8.0 * 0.2, 7L);
            String what = String.format(Locale.ROOT, "%s: rested after %d ticks, lowest %.3f, widest gap %.3f, travelled %.2f",
                    kind, f.ticks(), f.lowest(), f.widestGap(), f.travelled());
            System.out.println(what);
            assertTrue(f.rig().sim.asleep, what + " (never came to rest)");
            assertTrue(f.lowest() > -0.06, what + " (sank into the floor)");
            assertTrue(f.widestGap() < 0.05 * f.rig().spec.size, what + " (stretched at a joint)");
        }
    }
}
