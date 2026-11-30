package com.explorationremix.rune.effect;

import com.explorationremix.rune.engine.Element;
import com.explorationremix.rune.engine.RuneId;

/**
 * The colour each active rune's casts are drawn in (its bolts, flashes and rings), or its element's when the weapon
 * carries an element passive. Pure; RuneFx reads it. (The weapon's own look in the hand read it too, 0.24.7 to 0.25.7;
 * since 0.26.0 the looks are all one light blue, AuraLook.weaponColour.)
 */
public final class CastColours {
    private CastColours() {}

    /** The colour a cast of {@code rune} is drawn in, with element {@code e} (NONE: the rune's own). */
    public static int of(RuneId rune, Element e) {
        if (e != null && e != Element.NONE) return e.colour;
        if (rune == null) return 0xFFFFFF;
        return switch (rune) {
            case SPARK -> 0xFFE9A8;
            case SHARD -> 0xBDEBFF;
            case ORB -> 0xD6A8FF;
            // the bow's runes: a cold white flare, and light blues and lilacs
            case GLOW -> 0xE4EEFF;
            case ROPE -> 0xA9CCFF;
            case SNARE -> 0xB4B9FF;
            case VOLLEY -> 0xC3D6FF;
            case MINE -> 0x9AAEFF;
            case BURST -> 0xFFC48A;
            case CLEAVE -> 0xE8F4FF;
            case FIELD -> 0xC8FFD8;
            case BARRIER -> 0x9FE4FF;
            case DASH -> 0xFFFFFF;
            case REEL -> 0xB8FFF0;
            default -> 0xFFFFFF;
        };
    }
}
