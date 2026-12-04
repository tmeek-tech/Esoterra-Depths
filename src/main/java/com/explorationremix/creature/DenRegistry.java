package com.explorationremix.creature;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Who lives in which Mossback den, for one level: each den's family (its members, their roles, their hunting grounds and
 * where each was last seen), how long the den lies empty after its family is gone, whether the family is called home,
 * and which hunting grounds wait for a roamer from the den (a record saved before 0.32.4 also counted the bone scraps
 * its meals had left, which is no longer read). The den's tile ticks and spawns, but the record lives here, so a death
 * or a check-in counts even while the den's chunk is unloaded: a roamer lives and often dies a hundred blocks or more
 * from home.
 *
 * <p>Since 0.38.4 (Taran: "give them each a hunting ground so they stay spread out") a family is its guard and one
 * roamer for each of its den's hunting grounds ({@link MossbackGrounds}). A roamer is set down in its own ground as the
 * caves there are made and joins the record when it first checks in, so the record knows only the roamers it has heard
 * from; a ground whose roamer is lost is {@linkplain Den#vacant vacant}, and the den brings out another for it after a
 * day.
 */
public final class DenRegistry extends SavedData {
    private static final String NAME = "esoterra_depths_mossback_dens";

    public enum Role {
        /** Stays at the den: roams and lies in wait round it, so the den is always a fight. */
        GUARD,
        /** Lives out in its hunting ground, and brings what it catches home. */
        ROAMER
    }

    /** How a member left its family. */
    public enum Loss {
        /** Killed (or lost where the den could not hear of it, which is most often killed). */
        KILLED,
        /** Alive, but no longer of the family: it lost its way home, or its den. It roams on alone. */
        STRAYED,
        /** Taken out of the level without dying (Peaceful, the void, another dimension). */
        REMOVED
    }

    /** One lizard of a family. */
    public static final class Member {
        public final UUID id;
        public Role role;
        /** Where it was last seen (its own check-ins, or the den finding it): where to look before calling it lost. */
        public BlockPos last;
        /** Ticks the den has looked for it where it was last seen, with that place loaded, and not found it. */
        public int missing;
        /** Its hunting ground's id ({@link MossbackGrounds#id}), or 0 for the guard and a roamer from before 0.38.4. */
        public long ground;

        Member(UUID id, Role role, BlockPos last) {
            this.id = id;
            this.role = role;
            this.last = last;
        }
    }

    /** One den's record. */
    public static final class Den {
        public final BlockPos pos;
        /**
         * The key of the den gate it lies on ({@code Terrain.denKey}), or -1 until the den first ticks (a record from
         * before 0.38.4): a roamer set down in its hunting ground before its den was made finds the den by it.
         */
        public long gate = -1;
        public final List<Member> members = new ArrayList<>();
        /** No new family moves in before this game time. */
        public long emptyUntil;
        /** Its guard is gone: the roamers head home, and the first to arrive becomes the guard. */
        public boolean comeHome;
        /** How many of its family the den had out, counting those away (before 0.38.4; kept for old records' sake). */
        public int spawned;
        /**
         * A lost guard is replaced no sooner than this (while its family lives, the first roamer home takes its place
         * first). Before 0.38.4: no lost member of a living family was replaced before it.
         */
        public long refillAt;
        /**
         * The hunting grounds that wait for a roamer from the den, each with the game time from which the den may bring
         * it out: a ground whose roamer was killed (a day after), strayed or was taken out of the level, or one whose
         * roamer was never set down in it (its chunk was made before 0.38.4, or had no room for it).
         */
        public final TreeMap<Long, Long> vacant = new TreeMap<>();
        /**
         * Not saved: for each ground no member holds and none is owed, how long the den has watched its middle loaded and
         * ticking without its roamer checking in ({@link MossbackDen}).
         */
        public final Map<Long, Integer> unseen = new HashMap<>();

        Den(BlockPos pos) { this.pos = pos; }

        @Nullable
        public Member member(UUID id) {
            for (Member m : members) if (m.id.equals(id)) return m;
            return null;
        }

        public boolean hasGuard() {
            for (Member m : members) if (m.role == Role.GUARD) return true;
            return false;
        }

        /** The member that hunts {@code ground}, or null. */
        @Nullable
        public Member holder(long ground) {
            if (ground == 0) return null;
            for (Member m : members) if (m.ground == ground) return m;
            return null;
        }

        /**
         * Joins the family: the guard if it has none and comes with no ground of its own, else a roamer. One that joins
         * away from the den while the roamers are called home is a roamer too: the first of them to reach the den takes
         * the guard's place. A ground it takes is no longer owed.
         */
        Member join(UUID id, BlockPos at, boolean atDen) {
            return join(id, at, atDen, 0L);
        }

        Member join(UUID id, BlockPos at, boolean atDen, long ground) {
            boolean guard = ground == 0 && !hasGuard() && (atDen || !comeHome);
            Member m = new Member(id, guard ? Role.GUARD : Role.ROAMER, at);
            m.ground = guard ? 0 : ground;
            members.add(m);
            if (guard) comeHome = false;
            if (m.ground != 0) {
                vacant.remove(m.ground);
                unseen.remove(m.ground);
            }
            return m;
        }

        /** {@code m} takes {@code ground} as its own (none held it): it is no longer owed. */
        void take(Member m, long ground) {
            m.ground = ground;
            vacant.remove(ground);
            unseen.remove(ground);
        }

        /**
         * A member is gone. A lost guard calls the roamers home. A family killed off (or lost, which is most often
         * killed out of the den's hearing) leaves the den empty for {@link MossbackDen#EMPTY_TICKS}, after which a new
         * family moves in. A roamer's ground is owed a new roamer from the den: a day later if it was killed or strayed
         * (as a killed one was replaced before 0.38.4), at once if it was only taken out of the level (Peaceful). One
         * that strays (alive, out of the family) holds an emptied den back a day, so a den whose lizards keep losing
         * their way never fills the caves with strays.
         */
        void gone(UUID id, long now, Loss why) {
            Member m = member(id);
            if (m == null) return;
            members.remove(m);
            long due = why == Loss.REMOVED ? now : now + MossbackDen.REFILL_TICKS;
            if (m.ground != 0) vacant.merge(m.ground, due, Math::max);
            if (members.isEmpty()) {
                if (why == Loss.KILLED) emptyUntil = Math.max(emptyUntil, now + MossbackDen.EMPTY_TICKS);
                else if (why == Loss.STRAYED) emptyUntil = Math.max(emptyUntil, now + MossbackDen.REFILL_TICKS);
                spawned = 0;
                comeHome = false;
            } else {
                spawned = Math.max(0, spawned - 1);
                if (m.role == Role.GUARD && !hasGuard()) {
                    // the roamers are called home; if none comes, the den brings out a new guard a day later
                    comeHome = true;
                    if (why != Loss.REMOVED) refillAt = Math.max(refillAt, now + MossbackDen.REFILL_TICKS);
                }
            }
        }

        /**
         * Takes in the lizards set down with the den as its chunk was made (the guard first, as they were set down), any
         * roamers that have checked in from their grounds before the den was made staying as they are. False when it
         * took none in (all of them already of the family).
         */
        boolean adopt(List<UUID> ids, BlockPos at) {
            boolean any = false;
            for (UUID id : ids) {
                if (member(id) != null) continue;
                join(id, at, true);
                spawned++;
                any = true;
            }
            return any;
        }

        /**
         * A roamer reached the den while its family was called home: it is the guard now, and its hunting ground is owed
         * a new roamer from the den a day later. Returns the ground it gave up (0 for none), or -1 when it is not the
         * guard after all (none called home, or not of the family).
         */
        long promote(UUID id, long now) {
            Member m = member(id);
            if (m == null || !comeHome) return -1;
            long left = m.ground;
            m.role = Role.GUARD;
            m.ground = 0;
            if (left != 0) vacant.merge(left, now + MossbackDen.REFILL_TICKS, Math::max);
            comeHome = false;
            return left;
        }

        /** A ground owed a roamer now ({@code now} at or past its time), the first by id; 0 for none. */
        long owedNow(long now) {
            for (Map.Entry<Long, Long> e : vacant.entrySet()) if (e.getValue() <= now && holder(e.getKey()) == null) return e.getKey();
            return 0;
        }
    }

    private final Map<Long, Den> dens = new HashMap<>();
    /** Not saved: each den by its gate's key ({@link Den#gate}). */
    private final Map<Long, Den> byGate = new HashMap<>();

    public static DenRegistry get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(DenRegistry::load, DenRegistry::new, NAME);
    }

    @Nullable
    public Den den(@Nullable BlockPos pos) {
        return pos == null ? null : dens.get(pos.asLong());
    }

    /** The den's record, made empty if it has none yet. */
    public Den open(BlockPos pos) {
        Den d = dens.get(pos.asLong());
        if (d == null) {
            d = new Den(pos.immutable());
            dens.put(pos.asLong(), d);
            setDirty();
        }
        return d;
    }

    /** The den itself is gone (broken or replaced): its family become strays as they next check in. */
    public void remove(BlockPos pos) {
        Den d = dens.remove(pos.asLong());
        if (d == null) return;
        if (byGate.get(d.gate) == d) byGate.remove(d.gate);
        setDirty();
    }

    /** The den on the den gate with this key ({@code Terrain.denKey}), or null while none there is known. */
    @Nullable
    public Den ofGate(long key) {
        return key < 0 ? null : byGate.get(key);
    }

    /** The den lies on the den gate with this key: the roamers of that gate's hunting grounds find it by it. */
    public void setGate(Den d, long key) {
        if (d.gate != key) {
            if (byGate.get(d.gate) == d) byGate.remove(d.gate);
            d.gate = key;
            setDirty();
        }
        if (key >= 0) byGate.put(key, d);
    }

    public Collection<Den> all() {
        return Collections.unmodifiableCollection(dens.values());
    }

    // ------------------------------------------------------------------------------------------------ saving

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (Den d : dens.values()) {
            CompoundTag t = new CompoundTag();
            t.putLong("Pos", d.pos.asLong());
            t.putLong("EmptyUntil", d.emptyUntil);
            t.putBoolean("ComeHome", d.comeHome);
            t.putInt("Spawned", d.spawned);
            t.putLong("RefillAt", d.refillAt);
            if (d.gate >= 0) t.putLong("Gate", d.gate);
            ListTag ms = new ListTag();
            for (Member m : d.members) {
                CompoundTag mt = new CompoundTag();
                mt.putUUID("Id", m.id);
                mt.putString("Role", m.role.name());
                mt.putLong("Last", m.last.asLong());
                mt.putInt("Missing", m.missing);
                if (m.ground != 0) mt.putLong("Ground", m.ground);
                ms.add(mt);
            }
            t.put("Members", ms);
            if (!d.vacant.isEmpty()) {
                long[] v = new long[2 * d.vacant.size()];
                int i = 0;
                for (Map.Entry<Long, Long> e : d.vacant.entrySet()) {
                    v[i++] = e.getKey();
                    v[i++] = e.getValue();
                }
                t.putLongArray("Vacant", v);
            }
            list.add(t);
        }
        tag.put("Dens", list);
        return tag;
    }

    static DenRegistry load(CompoundTag tag) {
        DenRegistry r = new DenRegistry();
        ListTag list = tag.getList("Dens", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Den d = new Den(BlockPos.of(t.getLong("Pos")));
            d.emptyUntil = t.getLong("EmptyUntil");
            d.comeHome = t.getBoolean("ComeHome");
            d.spawned = t.getInt("Spawned");
            d.refillAt = t.getLong("RefillAt");
            d.gate = t.contains("Gate") ? t.getLong("Gate") : -1;
            ListTag ms = t.getList("Members", Tag.TAG_COMPOUND);
            for (int j = 0; j < ms.size(); j++) {
                CompoundTag mt = ms.getCompound(j);
                if (!mt.hasUUID("Id")) continue;
                Role role;
                try { role = Role.valueOf(mt.getString("Role")); } catch (IllegalArgumentException e) { role = Role.ROAMER; }
                Member m = new Member(mt.getUUID("Id"), role, BlockPos.of(mt.getLong("Last")));
                m.missing = mt.getInt("Missing");
                m.ground = role == Role.GUARD ? 0 : mt.getLong("Ground");
                d.members.add(m);
            }
            long[] v = t.getLongArray("Vacant");
            for (int k = 0; k + 1 < v.length; k += 2) if (v[k] != 0) d.vacant.put(v[k], v[k + 1]);
            r.dens.put(d.pos.asLong(), d);
            if (d.gate >= 0) r.byGate.put(d.gate, d);
        }
        return r;
    }
}
