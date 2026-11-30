package com.explorationremix.rune.engine;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Cleave's chain (0.27.0; Taran: "make cleave a fast chain of attacks that goes until you run out of energy, make dash
 * take less energy, and get rid of the barrier rune"): its slashes' cost and timing, where it ends, its finisher and its
 * waves, and what became of Barrier.
 */
class ChainTest {
    static final Limits LIM = Limits.DEFAULT;
    static final HostSpec SWORD = HostSpec.of(Host.SWORD);

    static Reading read(String runes) { return Reader.read(Loadout.parse(runes), SWORD, 0); }

    /** What a chain started at tick 0 with {@code energy} does, as Chains plays it: each slash's finisher flag, in order. */
    static List<Boolean> chain(String runes, float energy) {
        Reading r = read(runes);
        CastState s = new CastState(energy, 0, 0, 0, 0, Long.MIN_VALUE / 4);
        List<Boolean> slashes = new ArrayList<>();
        CastMachine.Outcome o = CastMachine.attempt(s, r, 0, false, LIM);
        if (!o.fired()) return slashes;
        boolean last = Chain.last(0, s.energy, o.cost());
        slashes.add(Chain.finale(0, last));
        long now = 0;
        for (int k = 1; !last; k++) {
            now += Chain.EVERY;
            o = CastMachine.slash(s, r, now);
            assertTrue(o.fired(), "a chain that goes on can always pay its next slash");
            last = Chain.last(k, s.energy, o.cost());
            slashes.add(Chain.finale(k, last));
        }
        return slashes;
    }

    @Test
    void aSlashIsCheapAndLight() {
        assertEquals(5, RuneId.CLEAVE.cost);
        assertEquals(3.0F, RuneId.CLEAVE.damage);
        assertTrue(RuneId.CLEAVE.chains());
        for (RuneId a : RuneId.ofKind(RuneKind.ACTION)) if (a != RuneId.CLEAVE) assertFalse(a.chains(), a.id);
        assertEquals(5, read("cleave").cast().cost());
        assertEquals(6, RuneId.DASH.cost, "Dash costs less");
        assertEquals(6, read("dash").cast().cost());
    }

    @Test
    void aFullSwordSlashesUntilItsEnergyIsGoneAndTheLastIsTheFinisher() {
        float full = SWORD.maxEnergy();
        List<Boolean> c = chain("cleave", full);
        assertEquals((int) (full / 5), c.size(), "every 5 energy a slash");
        for (int k = 0; k < c.size() - 1; k++) assertFalse(c.get(k), "slash " + k);
        assertTrue(c.get(c.size() - 1), "the slash that spends the last of it");
        // from the floor a fight goes back to: four slashes, the fourth the finisher
        assertEquals(List.of(false, false, false, true), chain("cleave", SWORD.floor()));
    }

    @Test
    void aChainOfOneHasNoFinisherAndTooLittleStartsNone() {
        assertEquals(List.of(false), chain("cleave", 9.0F));
        assertEquals(List.of(false, true), chain("cleave", 10.0F));
        assertEquals(List.of(), chain("cleave", 4.9F), "it sputters");
    }

    @Test
    void modifiersAddHalfTheirCostToEachSlash() {
        assertEquals(7, read("cleave heavy").cast().cost());
        assertEquals(7, read("cleave wide").cast().cost());
        assertEquals(7, read("cleave siphon").cast().cost());
        assertEquals(15, read("cleave fan").cast().cost(), "Fan's three copies are three slashes' worth");
        assertEquals(12, read("spark heavy").cast().cost(), "a cast that is no chain pays the whole");
        assertEquals(2, Act.modCost(RuneId.CLEAVE, RuneId.HEAVY));
        assertEquals(4, Act.modCost(RuneId.SPARK, RuneId.HEAVY));
    }

    @Test
    void aSlashPaysWithoutWaitingAndLeavesTheUsualWaitBehindIt() {
        Reading r = read("cleave");
        CastState s = new CastState(30, 0, 0, 0, 0, Long.MIN_VALUE / 4);
        assertTrue(CastMachine.attempt(s, r, 0, false, LIM).fired());
        int wait = Math.max(r.cast().delay(), r.recovery());
        assertEquals(wait, s.readyAt);
        assertTrue(Chain.EVERY < wait, "the chain is quicker than casting again");
        assertEquals(CastMachine.Kind.NOT_READY, CastMachine.attempt(s, r, Chain.EVERY, false, LIM).kind(), "a cast still waits");
        CastMachine.Outcome o = CastMachine.slash(s, r, Chain.EVERY);
        assertEquals(CastMachine.Kind.CAST, o.kind(), "the chain's slash doesn't");
        assertEquals(20.0F, s.energy, 1.0E-4);
        assertEquals(Chain.EVERY + wait, s.readyAt, "after the chain, the wait counts from its last slash");
        assertEquals(Chain.EVERY, s.lastCast);
        s.energy = 3.0F;
        o = CastMachine.slash(s, r, 2L * Chain.EVERY);
        assertEquals(CastMachine.Kind.SPUTTER, o.kind());
        assertEquals(3.0F, s.energy, "nothing spent");
    }

    @Test
    void aChainNeverRunsPastItsMost() {
        assertFalse(Chain.last(Chain.MOST - 2, 1000.0F, 5));
        assertTrue(Chain.last(Chain.MOST - 1, 1000.0F, 5));
        assertTrue(Chain.finale(Chain.MOST - 1, true));
    }

    @Test
    void everyThirdSlashAndTheFinisherFlyOnAsTheWave() {
        List<Integer> waves = new ArrayList<>();
        for (int k = 0; k < 10; k++) if (Chain.wave(k, false)) waves.add(k);
        assertEquals(List.of(2, 5, 8), waves);
        assertTrue(Chain.wave(3, true));
        assertTrue(Chain.wave(-1, true), "On hit's free finisher too");
        assertFalse(Chain.wave(-1, false));
    }

    @Test
    void theTableSaysItIsAChain() {
        assertEquals("A chain of cleaves. (5 energy a slash, five a second while the cast key is held)", Explain.castLine(read("cleave")));
        assertEquals("A chain of heavy cleaves.", Explain.cast(read("cleave heavy").cast()));
        assertEquals("A chain of three frost cleaves in a fan.", Explain.cast(read("cleave fan frost").cast()));
        assertEquals("Every third full swing that hits a foe makes a finishing cleave for free.", Explain.passiveLine(read("cleave on_hit")));
        assertEquals("Energy it gains past full makes its next chain a third stronger.", Explain.passiveLine(read("cleave overflow")));
        assertEquals("(costs 5 a slash, this sword holds 4)", Explain.costs(Reader.read(Loadout.parse("cleave"), SWORD.withMax(4), 0),
                Reader.read(Loadout.parse("cleave"), SWORD.withMax(4), 0).cast()));
        assertTrue(Explain.phaseLine(read("cleave")).contains("every third slash"));
    }

    @Test
    void barrierIsGoneAndItsIdReadsAsCleave() {
        for (RuneId r : RuneId.runes()) assertFalse(r.id.equals("barrier"), "no Barrier rune");
        assertEquals(RuneId.CLEAVE, RuneId.byId("barrier"));
        assertEquals(RuneId.CLEAVE, RuneId.byId("BARRIER"));
        assertEquals(new Loadout(RuneId.CLEAVE, null, null), Loadout.parse("barrier"));
        assertNull(RuneId.byId("rune_barrier"));
    }
}
