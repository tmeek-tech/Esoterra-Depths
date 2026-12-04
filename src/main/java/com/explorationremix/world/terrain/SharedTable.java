package com.explorationremix.world.terrain;

import javax.annotation.Nullable;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * A direct-mapped table of answers by key, shared by every thread, for what is costly to work out and the same on any
 * thread (a pure function of its key): the Upper Caves' bulbs and pillars per cell. Each worker thread used to keep its
 * own few, so neighbouring chunks built on different threads worked the same bulb out again. An answer pushed out by
 * another key is worked out again when next asked for; two threads asking at once may both work it out, and get the
 * same answer. Never changes an answer, only how often it is worked out.
 */
final class SharedTable<V> {
    /** A key and its answer (null for none: a cell with no bulb is an answer too). */
    record Slot<V>(long key, @Nullable V value) {}

    private final AtomicReferenceArray<Slot<V>> slots;
    private final int shift;

    SharedTable(int bits) {
        slots = new AtomicReferenceArray<>(1 << bits);
        shift = 64 - bits;
    }

    private int index(long key) { return (int) ((key * 0x9E3779B97F4A7C15L) >>> shift); }

    /** The key's slot if it holds the key's answer, else null (work it out and {@link #put} it). */
    @Nullable
    Slot<V> find(long key) {
        Slot<V> s = slots.get(index(key));
        return s != null && s.key() == key ? s : null;
    }

    void put(long key, @Nullable V value) { slots.set(index(key), new Slot<>(key, value)); }
}
