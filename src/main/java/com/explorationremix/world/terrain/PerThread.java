package com.explorationremix.world.terrain;

import java.util.function.Supplier;

/**
 * A value of its own for each thread, as {@link ThreadLocal} has it, for what is asked for at every block (0.51.0). Java
 * keeps all such values of a thread in one table, a hundred and more on a thread that makes chunks (the game's, the other
 * mods', ours), and finds one whose place there is taken by walking on from it: on the test rig a twentieth of all the
 * work of new land was that walk. Here each value has a small table of its own, by the thread's number, and is found in
 * one look. The ThreadLocal stays behind it for a thread that finds its places taken.
 *
 * <p>For values that are never replaced (keep what changes inside the value) and belong to a world's own objects or are
 * small: the table holds them as long as it lives itself, or until a new thread comes after theirs has ended.
 */
public final class PerThread<T> {
    /** Places in the table (a power of two), and how many of them a thread may take: its own number's and the next ones. */
    private static final int PLACES = 256, REACH = 4;

    private record Kept(Thread thread, Object value) {}

    private final Kept[] kept = new Kept[PLACES];
    private final ThreadLocal<T> values;

    private PerThread(Supplier<? extends T> first) { values = ThreadLocal.withInitial(first); }

    public static <T> PerThread<T> withInitial(Supplier<? extends T> first) { return new PerThread<>(first); }

    /** This thread's value, made at its first question. */
    @SuppressWarnings("unchecked")
    public T get() {
        Thread me = Thread.currentThread();
        int at = (int) me.getId();
        for (int i = 0; i < REACH; i++) {
            Kept k = kept[at + i & PLACES - 1];
            if (k == null) break;
            if (k.thread == me) return (T) k.value;
        }
        return find(me, at);
    }

    /**
     * The value out of the ThreadLocal, and into the table where a place is free or its thread has ended. Two threads that
     * take the same place at once do no harm: one of them comes back here at its next question.
     */
    private T find(Thread me, int at) {
        T value = values.get();
        for (int i = 0; i < REACH; i++) {
            Kept k = kept[at + i & PLACES - 1];
            if (k != null && k.thread.isAlive()) continue;
            kept[at + i & PLACES - 1] = new Kept(me, value);
            // what threads that have ended left behind goes, so a pool that takes new threads all the time piles nothing up
            for (int j = 0; j < PLACES; j++) {
                Kept old = kept[j];
                if (old != null && !old.thread.isAlive()) kept[j] = null;
            }
            break;
        }
        return value;
    }

    /** How many threads' values the table holds. */
    int held() {
        int n = 0;
        for (Kept k : kept) if (k != null) n++;
        return n;
    }
}
