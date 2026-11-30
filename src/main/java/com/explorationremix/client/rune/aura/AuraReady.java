package com.explorationremix.client.rune.aura;

import java.util.Objects;

/**
 * When a weapon's look shows (0.24.7, Taran 2026-11-28: "Active runes on weapons would only show the visual effect when
 * the weapon has enough energy to cast it, replacing the current 'ready to cast' visuals"): one for each hand that
 * holds a rune weapon, told each tick what is held and how ready it is. Pure.
 *
 * <ul>
 *   <li>The look shows while the weapon has the energy for its next cast, and fades out over a few ticks when a cast
 *   takes it below.</li>
 *   <li>Once it has run short, it comes back only when the weapon is ready to cast again (its energy back and any
 *   cast's delay waited out), with its ready sweep ({@link #age}; 0.24.7 to 0.25.7 a short flare); the sweep is when
 *   its holder hears the ready sound.</li>
 *   <li>A weapon taken in hand with the energy already there shows its look at once, without a sweep.</li>
 * </ul>
 */
public final class AuraReady {
    /** How much of the look comes in a tick as it shows, and goes as it fades. */
    static final float IN = 0.34F, OUT = 0.25F;

    private Object held;
    private boolean seen, armed;
    private float readyAt = -1.0E9F;
    private float shown, was;

    /**
     * One tick: what is held ({@code held}: anything that tells one weapon in hand from another) and how ready it is (0:
     * short of energy; 1: ready to cast now; between: enough energy, waiting out a delay), at {@code now}. True when the
     * look comes back with its sweep.
     */
    public boolean update(Object held, float readiness, float now) {
        was = shown;
        if (!seen || !Objects.equals(held, this.held)) {
            seen = true;
            this.held = held;
            armed = readiness <= 0;
            readyAt = -1.0E9F;
            shown = armed ? 0.0F : 1.0F;
            was = shown;
            return false;
        }
        boolean starts = false;
        if (readiness <= 0) {
            armed = true;
        } else if (armed && readiness >= 1) {
            armed = false;
            readyAt = now;
            starts = true;
        }
        float target = readiness > 0 && !armed ? 1.0F : 0.0F;
        shown = target > shown ? Math.min(target, shown + IN) : Math.max(target, shown - OUT);
        return starts;
    }

    /** How much of the look shows, {@code partial} of the way through this tick (0 to 1). */
    public float shown(float partial) { return was + (shown - was) * partial; }

    /** Ticks since the look last came back with its sweep (huge if it never has). */
    public float age(float now) { return now - readyAt; }

    /** When the sweep last started (on the clock {@link #update} was given). */
    public float readyAt() { return readyAt; }
}
