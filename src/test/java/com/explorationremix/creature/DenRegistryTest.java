package com.explorationremix.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A den's family record: the first is the guard, a dead guard calls the roamers home, an empty den waits, each roamer
 * holds a hunting ground of its own and a ground it leaves is owed another a day later (0.38.4), and it all saves.
 */
class DenRegistryTest {
    private static final BlockPos DEN = new BlockPos(310, -64, -1270);
    private static final BlockPos FAR = new BlockPos(450, -50, -1100);
    private static final long G1 = MossbackGrounds.id(3, -12), G2 = MossbackGrounds.id(4, -11), G3 = MossbackGrounds.id(-2, 7);

    @Test
    void theFirstIsTheGuardTheRestRoam() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        DenRegistry.Member a = d.join(UUID.randomUUID(), DEN, true);
        DenRegistry.Member b = d.join(UUID.randomUUID(), DEN, true);
        DenRegistry.Member c = d.join(UUID.randomUUID(), DEN, true);
        assertEquals(DenRegistry.Role.GUARD, a.role);
        assertEquals(DenRegistry.Role.ROAMER, b.role);
        assertEquals(DenRegistry.Role.ROAMER, c.role);
        assertTrue(d.hasGuard());
        assertFalse(d.comeHome);
    }

    @Test
    void theGuardSetDownWithTheDenIsTakenIn() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        UUID guard = UUID.randomUUID();
        assertTrue(d.adopt(java.util.List.of(guard), DEN));
        assertEquals(DenRegistry.Role.GUARD, d.member(guard).role, "the one set down with the den is its guard");
        assertEquals(0, d.member(guard).ground, "a guard has no hunting ground: the den's patch is its");
        // taken in once only
        assertFalse(d.adopt(java.util.List.of(guard), DEN));
        assertEquals(1, d.members.size());
        DenRegistry.Den empty = new DenRegistry().open(FAR);
        assertFalse(empty.adopt(java.util.List.of(), FAR), "none set down: the den brings its guard out itself");
    }

    @Test
    void aRoamerOfAGroundJoinsWithItAndNeverAsTheGuard() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        d.vacant.put(G1, 0L);
        d.unseen.put(G2, 200);
        // set down in its ground before the den woke, it checks in first: a roamer all the same, its ground no longer owed
        UUID r = UUID.randomUUID();
        DenRegistry.Member m = d.join(r, FAR, false, G1);
        assertEquals(DenRegistry.Role.ROAMER, m.role, "one with a ground is a roamer even with no guard yet");
        assertEquals(G1, m.ground);
        assertSame(m, d.holder(G1));
        assertFalse(d.vacant.containsKey(G1), "its ground is no longer owed");
        assertEquals(DenRegistry.Role.ROAMER, d.join(UUID.randomUUID(), FAR, false, G2).role);
        assertFalse(d.unseen.containsKey(G2), "nor watched for");
        // the guard comes after
        assertEquals(DenRegistry.Role.GUARD, d.join(UUID.randomUUID(), DEN, true).role);
        assertNull(d.holder(G3));
        assertNull(d.holder(0), "no ground is held by the guard");
    }

    @Test
    void aDeadGuardCallsTheRoamersHomeAndTheFirstBackTakesOver() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        UUID guard = UUID.randomUUID(), r1 = UUID.randomUUID(), r2 = UUID.randomUUID();
        d.join(guard, DEN, true);
        d.join(r1, FAR, true);
        d.join(r2, FAR, true);
        d.gone(guard, 1000, DenRegistry.Loss.KILLED);
        assertTrue(d.comeHome, "no guard: the roamers are called home");
        assertFalse(d.hasGuard());
        assertEquals(0, d.emptyUntil, "the family lives on: the den is not empty");
        // one taken in far away while they are called home is a roamer, not the guard
        UUID stray = UUID.randomUUID();
        assertEquals(DenRegistry.Role.ROAMER, d.join(stray, FAR, false).role);
        assertEquals(0, d.promote(r2, 1500), "the first back is the guard (it had no ground to give up)");
        assertEquals(DenRegistry.Role.GUARD, d.member(r2).role);
        assertFalse(d.comeHome);
        assertEquals(-1, d.promote(r1, 1600), "the second back stays a roamer");
        assertEquals(DenRegistry.Role.ROAMER, d.member(r1).role);
        // a roamer's death calls nobody home
        d.gone(r1, 2000, DenRegistry.Loss.KILLED);
        assertFalse(d.comeHome);
    }

    @Test
    void aRoamerHomeFirstGivesUpItsGroundToBeTheGuard() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        UUID guard = UUID.randomUUID(), r1 = UUID.randomUUID();
        d.join(guard, DEN, true);
        d.join(r1, FAR, false, G1);
        d.gone(guard, 1000, DenRegistry.Loss.KILLED);
        assertEquals(1000 + MossbackDen.REFILL_TICKS, d.refillAt, "no roamer home in a day: the den brings out a new guard");
        assertEquals(G1, d.promote(r1, 1200), "the ground it gave up");
        assertEquals(0, d.member(r1).ground);
        assertEquals(1200 + MossbackDen.REFILL_TICKS, d.vacant.get(G1), "its ground is owed a new roamer a day later");
        assertEquals(0, d.owedNow(1200 + MossbackDen.REFILL_TICKS - 1));
        assertEquals(G1, d.owedNow(1200 + MossbackDen.REFILL_TICKS));
    }

    @Test
    void anEmptyDenWaitsOnlyAfterADeath() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        d.join(a, DEN, true);
        d.join(b, DEN, true);
        d.gone(a, 5000, DenRegistry.Loss.KILLED);
        d.gone(b, 6000, DenRegistry.Loss.KILLED);
        assertTrue(d.members.isEmpty());
        assertEquals(6000 + MossbackDen.EMPTY_TICKS, d.emptyUntil);
        assertFalse(d.comeHome);
        // a family taken out of the level (Peaceful) leaves no wait behind it
        DenRegistry.Den e = new DenRegistry().open(DEN);
        UUID c = UUID.randomUUID();
        e.join(c, DEN, true);
        e.gone(c, 7000, DenRegistry.Loss.REMOVED);
        assertEquals(0, e.emptyUntil);
    }

    @Test
    void aLostRoamersGroundIsOwedAnotherADayLaterAndNeverSooner() {
        DenRegistry.Den d = new DenRegistry().open(DEN);
        UUID g = UUID.randomUUID(), r = UUID.randomUUID(), s = UUID.randomUUID();
        d.join(g, DEN, true);
        d.join(r, FAR, false, G1);
        d.join(s, FAR, false, G2);
        // a killed roamer while the rest live: its ground is owed another a day later, and nothing else is held back
        d.gone(s, 1000, DenRegistry.Loss.KILLED);
        assertEquals(1000 + MossbackDen.REFILL_TICKS, d.vacant.get(G2));
        assertEquals(0, d.refillAt, "a roamer's loss holds back no guard");
        assertEquals(0, d.owedNow(1000 + MossbackDen.REFILL_TICKS - 1), "never sooner than a day");
        assertEquals(G2, d.owedNow(1000 + MossbackDen.REFILL_TICKS));
        // the guard killed: the last roamer loses its way and strays; the den is empty, a stray holds it back a day
        d.gone(g, 2000, DenRegistry.Loss.KILLED);
        assertEquals(2000 + MossbackDen.REFILL_TICKS, d.refillAt);
        d.gone(r, 3000, DenRegistry.Loss.STRAYED);
        assertTrue(d.members.isEmpty());
        assertEquals(3000 + MossbackDen.REFILL_TICKS, d.emptyUntil, "a stray holds the den back a day, not three");
        assertEquals(3000 + MossbackDen.REFILL_TICKS, d.vacant.get(G1), "the stray's ground is owed one too");
        assertFalse(d.comeHome);
        // one only taken out of the level (Peaceful) leaves its ground owed at once
        DenRegistry.Den e = new DenRegistry().open(DEN);
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        e.join(a, DEN, true);
        e.join(b, FAR, false, G3);
        e.gone(b, 4000, DenRegistry.Loss.REMOVED);
        assertEquals(4000, e.vacant.get(G3));
        assertEquals(G3, e.owedNow(4000));
        assertEquals(0, e.refillAt);
        // the first owed by id; one a member has taken is owed no more
        e.vacant.put(G1, 100L);
        assertEquals(Math.min(G1, G3), e.owedNow(5000));
        DenRegistry.Member c = e.join(UUID.randomUUID(), FAR, false);
        e.take(c, G1);
        assertFalse(e.vacant.containsKey(G1));
        assertEquals(G3, e.owedNow(5000));
    }

    @Test
    void densAreFoundByTheirGate() {
        DenRegistry r = new DenRegistry();
        DenRegistry.Den d = r.open(DEN);
        assertNull(r.ofGate(42), "a den that has not woken knows no gate");
        r.setGate(d, 42);
        assertSame(d, r.ofGate(42));
        assertNull(r.ofGate(-1));
        DenRegistry back = DenRegistry.load(r.save(new CompoundTag()));
        assertEquals(DEN, back.ofGate(42).pos, "found by its gate after loading");
        back.remove(DEN);
        assertNull(back.ofGate(42), "a den gone is found no more");
        DenRegistry.Den cell0 = r.open(FAR);
        r.setGate(cell0, 0);
        assertSame(cell0, r.ofGate(0), "cell 0 0's first gate has key 0");
    }

    @Test
    void savedAndReadBack() {
        DenRegistry r = new DenRegistry();
        DenRegistry.Den d = r.open(DEN);
        UUID g = UUID.randomUUID(), m = UUID.randomUUID();
        d.join(g, DEN, true);
        d.join(m, FAR, false, G2).missing = 120;
        d.spawned = 2;
        d.emptyUntil = 99;
        d.refillAt = 55;
        d.comeHome = true;
        d.vacant.put(G1, 777L);
        d.vacant.put(G3, 12L);
        d.unseen.put(G3, 80);
        r.setGate(d, 1234);
        r.open(FAR);
        DenRegistry back = DenRegistry.load(r.save(new CompoundTag()));
        assertEquals(2, back.all().size());
        DenRegistry.Den e = back.den(DEN);
        assertNotNull(e);
        assertEquals(2, e.members.size());
        assertEquals(DenRegistry.Role.GUARD, e.member(g).role);
        assertEquals(DenRegistry.Role.ROAMER, e.member(m).role);
        assertEquals(FAR, e.member(m).last);
        assertEquals(120, e.member(m).missing);
        assertEquals(55, e.refillAt);
        assertEquals(2, e.spawned);
        assertEquals(99, e.emptyUntil);
        assertTrue(e.comeHome);
        assertEquals(G2, e.member(m).ground);
        assertEquals(0, e.member(g).ground);
        assertEquals(java.util.Map.of(G1, 777L, G3, 12L), e.vacant);
        assertTrue(e.unseen.isEmpty(), "how long a ground has been watched for is not kept");
        assertEquals(1234, e.gate);
        assertEquals(-1, back.den(FAR).gate, "a den that never woke knows no gate");
        back.remove(DEN);
        assertNull(back.den(DEN));
    }

    @Test
    void aRecordFromBefore038_4ReadsWithNoGroundsOrGate() {
        // 0.38.3's record: no Ground, no Vacant, no Gate
        CompoundTag t = new CompoundTag();
        net.minecraft.nbt.ListTag dens = new net.minecraft.nbt.ListTag();
        CompoundTag den = new CompoundTag();
        den.putLong("Pos", DEN.asLong());
        den.putInt("Spawned", 5);
        net.minecraft.nbt.ListTag ms = new net.minecraft.nbt.ListTag();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        for (UUID id : new UUID[]{a, b}) {
            CompoundTag mt = new CompoundTag();
            mt.putUUID("Id", id);
            mt.putString("Role", id == a ? "GUARD" : "ROAMER");
            mt.putLong("Last", FAR.asLong());
            ms.add(mt);
        }
        den.put("Members", ms);
        dens.add(den);
        t.put("Dens", dens);
        DenRegistry.Den d = DenRegistry.load(t).den(DEN);
        assertNotNull(d);
        assertEquals(0, d.member(b).ground, "an old roamer has no ground till the den gives it one");
        assertTrue(d.vacant.isEmpty());
        assertEquals(-1, d.gate);
    }
}
