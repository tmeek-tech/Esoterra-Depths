package com.explorationremix.combat.foes;

import net.minecraft.world.Difficulty;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How a mob fights with a blade in hand (0.33.4, Taran 2026-12-02), as the cards' recommended answers have it. */
class ArmedRulesTest {
    /**
     * The Nether's (0.34.0, the card "Nether toughness": as the overworld's): wither skeletons, zombified piglins and
     * piglins hit half as hard again, brutes keep their blows as vindicators do; all four fight with the blade in hand.
     */
    @Test
    void theNethersArmedMobsAreAsTheOverworlds() {
        for (FoeKind k : new FoeKind[]{FoeKind.WITHER_SKELETON, FoeKind.ZOMBIFIED_PIGLIN, FoeKind.PIGLIN, FoeKind.PIGLIN_BRUTE}) {
            assertTrue(k.nether && k.armed, k + "");
        }
        assertTrue(FoeKind.WITHER_SKELETON.harder && FoeKind.ZOMBIFIED_PIGLIN.harder && FoeKind.PIGLIN.harder);
        assertFalse(FoeKind.PIGLIN_BRUTE.harder);
        assertEquals(FoeKind.VINDICATOR.harder, FoeKind.PIGLIN_BRUTE.harder);
        for (FoeKind k : FoeKind.values()) {
            if (!k.nether) assertEquals(k == FoeKind.ZOMBIE || k == FoeKind.SKELETON || k == FoeKind.VINDICATOR, k.armed, k + "");
            assertEquals(k, FoeKind.byKey(k.key));
        }
        // a wither skeleton's or a piglin's stone or golden sword: vanilla's 8 on Normal, half again, a cut 60% of it
        double blow = 8.0 * FoeRules.DAMAGE;
        assertEquals(12.0, blow * ArmedRules.damage(FoeMove.THRUST), 1.0E-9);
        assertEquals(7.2, blow * ArmedRules.damage(FoeMove.SLASH), 1.0E-9);
        // a brute's golden axe: vanilla's 13, as it was
        assertEquals(13.0, 13.0 * ArmedRules.damage(FoeMove.HEAVE), 1.0E-9);
    }

    /** A turn's opening, played out as the fight does: a strong attack about one turn in three, never two running. */
    @Test
    void aboutOneTurnInThreeIsAStrongAttack() {
        Random r = new Random(7L);
        int turns = 200_000, strong = 0, lightTurns = 1, longestLights = 0, run = 0;
        boolean last = false;
        for (int i = 0; i < turns; i++) {
            boolean s = ArmedRules.strongTurn(lightTurns, r.nextDouble());
            assertFalse(s && last, "two strong attacks running");
            if (s) {
                strong++;
                lightTurns = 0;
                run = 0;
            } else {
                lightTurns++;
                longestLights = Math.max(longestLights, ++run);
            }
            last = s;
        }
        assertEquals(1.0 / 3.0, strong / (double) turns, 0.02);
        assertTrue(longestLights <= ArmedRules.STRONG_AFTER, "a strong attack always comes after " + ArmedRules.STRONG_AFTER + " turns of cuts");
    }

    @Test
    void chainsAreTwoOrThreeCutsOrOneOrTwoChopsAndOneMoreOnHard() {
        for (double roll : new double[]{0.0, 0.49, 0.5, 0.99}) {
            int sword = ArmedRules.chain(ArmedRules.Style.SWORD, Difficulty.NORMAL, roll), axe = ArmedRules.chain(ArmedRules.Style.AXE, Difficulty.NORMAL, roll);
            assertTrue(sword >= 2 && sword <= 3, "sword " + sword);
            assertTrue(axe >= 1 && axe <= 2, "axe " + axe);
            assertEquals(sword + 1, ArmedRules.chain(ArmedRules.Style.SWORD, Difficulty.HARD, roll));
            assertEquals(axe + 1, ArmedRules.chain(ArmedRules.Style.AXE, Difficulty.HARD, roll));
            assertEquals(sword, ArmedRules.chain(ArmedRules.Style.SWORD, Difficulty.EASY, roll));
        }
    }

    /** Of a player's light swings it blocks about one in four and parries about one in six; never two parries running. */
    @Test
    void itBlocksOneInFourAndParriesOneInSix() {
        Random r = new Random(11L);
        int n = 300_000, blocks = 0, parries = 0;
        for (int i = 0; i < n; i++) {
            switch (ArmedRules.answer(r.nextDouble(), 1.0, false)) {
                case BLOCK -> blocks++;
                case PARRY -> parries++;
                default -> {}
            }
        }
        assertEquals(0.25, blocks / (double) n, 0.01);
        assertEquals(1.0 / 6.0, parries / (double) n, 0.01);
        // just after a parry, what would have been one only blocks
        for (double roll = 0.0; roll < 1.0; roll += 0.01) assertTrue(ArmedRules.answer(roll, 1.0, true) != ArmedRules.Answer.PARRY);
        // half as often on Easy, a third more on Hard
        assertEquals(0.5, ArmedRules.guardScale(Difficulty.EASY));
        assertEquals(4.0 / 3.0, ArmedRules.guardScale(Difficulty.HARD), 1.0E-9);
        assertEquals(1.0, ArmedRules.guardScale(Difficulty.NORMAL));
        double hard = (ArmedRules.BLOCK_CHANCE + ArmedRules.PARRY_CHANCE) * ArmedRules.guardScale(Difficulty.HARD);
        assertTrue(hard < 0.6, "on Hard most swings still get through");
    }

    /**
     * Each game round poses a miss's stumble from how long the recovery lasts it is told: the longest after a blow that
     * lands (a chain's last cut) must stay under the threshold, and a miss over it.
     */
    @Test
    void aMissesRecoveryIsToldApartFromAHits() {
        for (FoeMove m : new FoeMove[]{FoeMove.SLASH, FoeMove.BACKHAND, FoeMove.THRUST, FoeMove.HACK, FoeMove.HEAVE}) {
            FoeRules.Melee spec = ArmedRules.spec(m);
            assertNotNull(spec);
            int above = ArmedRules.whiffAbove(m);
            assertTrue(ArmedRules.recover(spec, true, true) <= above, m + " hit, end of chain");
            assertTrue(ArmedRules.recover(spec, true, false) <= above, m + " hit, mid chain");
            assertTrue(ArmedRules.recover(spec, false, true) > above, m + " miss");
            assertTrue(ArmedRules.recover(spec, false, false) > above, m + " miss mid chain");
        }
    }

    /** A cut is quick and a strong attack slow to come (the tell tells them apart); a cut can reach a quarry it starts at. */
    @Test
    void cutsAreQuickAndStrongAttacksSlow() {
        assertTrue(ArmedRules.SLASH.windup() <= 8, "a cut's flick is about a third of a second");
        assertTrue(ArmedRules.THRUST.windup() >= 2 * ArmedRules.SLASH.windup());
        assertTrue(ArmedRules.HEAVE.windup() >= 2 * ArmedRules.HACK.windup());
        assertTrue(Math.round(ArmedRules.SLASH.windup() * ArmedRules.FOLLOW) < ArmedRules.SLASH.windup(), "a chain's next cut comes quicker");
        assertEquals(1.25, ArmedRules.strongWindup(Difficulty.EASY));
        assertEquals(1.0, ArmedRules.strongWindup(Difficulty.HARD));
        // a zombie's reach (its width 0.6, a player's 0.6): from where a cut starts, its lunge carries it within reach
        double reach = Math.sqrt(1.2 * 1.2 + 0.6);
        for (FoeRules.Melee m : new FoeRules.Melee[]{ArmedRules.SLASH, ArmedRules.BACKHAND, ArmedRules.HACK, ArmedRules.THRUST, ArmedRules.HEAVE}) {
            double gap = m.start() - reach;
            double carried = FoeRules.lungeSpeed(gap, m.lunge(), m.strike()) * m.strike();
            assertTrue(carried + 0.25 >= gap, m.move() + " falls short from its start");
        }
        // a riposte comes at once: quicker than any cut
        assertTrue(ArmedRules.RIPOSTE_WINDUP < Math.round(ArmedRules.SLASH.windup() * ArmedRules.FOLLOW));
        assertEquals(ArmedRules.RIPOSTE_WINDUP, ArmedRules.RIPOSTE.windup());
    }

    /**
     * A parry throws the player back a step, and its cut back still reaches them (their guard can take it) from where a
     * sword's swing at it comes; from further off it finds nothing, and isn't left open long for it. Played out with
     * vanilla's knockback (as fast up as back, air and then ground drag) and the fight's lunge.
     */
    @Test
    void itsCutBackReachesThePlayerItsParryThrewBack() {
        double reach = Math.sqrt(1.2 * 1.2 + 0.6);
        for (double from : new double[]{1.6, 2.0, 2.4, 2.6}) assertTrue(riposteLands(from, reach), "from " + from);
        assertTrue(ArmedRules.recover(ArmedRules.RIPOSTE, false, true) <= ArmedRules.whiffAbove(FoeMove.SLASH), "a missed cut back is no stumble");
        // thrown back a step or two, not across the floor
        assertTrue(flight(ArmedRules.PARRIED_PUSH, 40) < 2.5);
    }

    /** How far a player standing still is thrown back by a knockback of {@code push} after {@code ticks}. */
    private static double flight(double push, int ticks) {
        double x = 0.0, vx = push, y = 0.0, vy = Math.min(0.4, push);
        boolean ground = false;
        for (int i = 0; i < ticks; i++) {
            x += vx;
            y += vy;
            if (y <= 0.0) {
                y = 0.0;
                ground = true;
            }
            vx *= ground ? 0.546 : 0.91;
            vy = ground ? 0.0 : (vy - 0.08) * 0.98;
        }
        return x;
    }

    /** Whether its cut back lands on a player parried {@code from} blocks off (middle to middle). */
    private static boolean riposteLands(double from, double reach) {
        FoeRules.Melee r = ArmedRules.RIPOSTE;
        double mob = 0.0, lunge;
        // it winds up the tick after the parry, stepping after them; then it lunges at where they are
        for (int tick = 2; tick <= 1 + r.windup(); tick++) {
            if (from + flight(ArmedRules.PARRIED_PUSH, tick) - mob > reach - 0.2) mob += ArmedRules.RIPOSTE_STEP;
        }
        lunge = FoeRules.lungeSpeed(from + flight(ArmedRules.PARRIED_PUSH, 1 + r.windup()) - mob - reach + ArmedRules.RIPOSTE_LEAD, r.lunge(), r.strike());
        for (int tick = 2 + r.windup(); tick <= 1 + r.windup() + r.strike(); tick++) {
            if (from + flight(ArmedRules.PARRIED_PUSH, tick) - mob <= reach + 0.25) return true;
            mob += lunge;
        }
        return from + flight(ArmedRules.PARRIED_PUSH, 1 + r.windup() + r.strike()) - mob <= reach + 0.25;
    }

    @Test
    void cutsDoPartOfTheBlowAndStrongAttacksAllOfIt() {
        assertEquals(0.6, ArmedRules.damage(FoeMove.SLASH));
        assertEquals(0.6, ArmedRules.damage(FoeMove.HACK));
        assertEquals(1.0, ArmedRules.damage(FoeMove.THRUST));
        assertEquals(1.0, ArmedRules.damage(FoeMove.HEAVE));
        // an iron-sword zombie on Normal (3 and the sword's 5, half again): about 7 a cut, 12 a thrust
        double blow = (3.0 + 5.0) * FoeRules.DAMAGE;
        assertEquals(7.2, blow * ArmedRules.damage(FoeMove.SLASH), 1.0E-9);
        assertEquals(12.0, blow * ArmedRules.damage(FoeMove.THRUST), 1.0E-9);
        assertTrue(ArmedRules.BROKEN_KEEPS > 0.5F && ArmedRules.BROKEN_KEEPS < 1.0F);
    }

    @Test
    void onlyWhatIsInFrontMeetsItsGuard() {
        // facing +z
        assertTrue(ArmedRules.inFront(0.0, 1.0, 0.0, 1.0));
        assertTrue(ArmedRules.inFront(0.0, 1.0, 0.5, 1.0));
        assertFalse(ArmedRules.inFront(0.0, 1.0, 1.0, 0.0));
        assertFalse(ArmedRules.inFront(0.0, 1.0, 0.0, -1.0));
        assertTrue(ArmedRules.light(FoeMove.SLASH) && ArmedRules.light(FoeMove.HACK) && !ArmedRules.light(FoeMove.THRUST));
        assertTrue(ArmedRules.strong(FoeMove.HEAVE) && !ArmedRules.armed(FoeMove.GUARD) && !ArmedRules.armed(FoeMove.SLAM));
    }
}
