package com.explorationremix.client.foes;

/**
 * A damped spring in game ticks (0.29.3): a value pulled toward where it is aimed, overshooting a little when it is
 * damped less than fully, so a body part that is flung somewhere carries on past it and settles back, as flesh does.
 * Stepped in short steps, so a long frame never throws it off.
 */
public final class FoeSpring {
    public float x, v;
    private boolean set;

    public boolean set() { return set; }

    /** Puts it at {@code at}, still. */
    public void snap(float at) {
        x = at;
        v = 0.0F;
        set = true;
    }

    /**
     * {@code dt} ticks toward {@code target}, at {@code w} radians a tick (a free swing takes {@code 2 pi / w} ticks),
     * damped by {@code z} (1: it just doesn't overshoot; under 1 it swings past and back). Unset, it starts at the
     * target.
     */
    public float step(float target, float dt, float w, float z) {
        if (!set) {
            snap(target);
            return x;
        }
        if (dt <= 0.0F) return x;
        int n = Math.min(48, Math.max(1, (int) Math.ceil(dt * w / 0.3F)));
        float h = dt / n;
        for (int i = 0; i < n; i++) {
            v += (w * w * (target - x) - 2.0F * z * w * v) * h;
            x += v * h;
        }
        if (!Float.isFinite(x) || !Float.isFinite(v)) snap(target);
        return x;
    }

    /** A shove: its speed changes by {@code dv} a tick at once (a blow landing). */
    public void kick(float dv) {
        if (set) v += dv;
    }
}
