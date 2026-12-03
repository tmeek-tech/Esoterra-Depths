package com.explorationremix.client.rune.aura;

import com.explorationremix.rune.engine.ArmorRunes;
import com.explorationremix.rune.engine.ArmorSet;
import com.explorationremix.rune.engine.Piece;
import com.explorationremix.rune.engine.Element;
import com.explorationremix.rune.engine.RuneId;

import java.util.Arrays;
import java.util.List;

/**
 * What each rune's look is (0.24.7, Taran 2026-11-28: "Can you have active runes and effect runes give the item it's
 * equipped on a unique visual effect?"): how bright each cell of a piece's shell is at a moment, and how near white,
 * rune by rune; and its colour. Pure, so the looks can be drawn and checked away from the game.
 *
 * <p>A look is a pattern of light that moves over the shell, read from where a cell lies on the piece. A weapon's cells
 * are read along it (from the hand to the tip) and across it, how far outside its own texels they lie (its rim) or how
 * deep inside its outline, which side of it, and which way is up in the world. Armor's cells are read where they would
 * lie on the wearer standing at rest (so a pattern stays put on a swinging arm): height above the soles, across and front
 * to back, the way round the body and round a limb, and the way each faces.
 *
 * <p>Weapons' looks show only while the weapon has the energy for its next cast (HeldAura), all in one light blue that an
 * element passive tints lightly (Taran, 30 Nov 2026; until then each in its casts' colour, or its element's), and come
 * back with a sweep of light from the hand to the tip ({@link #sweep}). Each look keeps a faint light over the whole
 * shell, so it reads as a layer round the piece, and moves its own way on top:
 * <ul>
 *   <li>Spark: forked arcs crackle up and down the blade.</li>
 *   <li>Shard: frost along the edges, ice glitter, and glints cascading over diagonal facets from hilt to tip.</li>
 *   <li>Orb: three motes circle the blade, passing in front and behind, round a slowly breathing well.</li>
 *   <li>Burst: a heartbeat: two rings thump out from the middle of the blade, again and again.</li>
 *   <li>Cleave: a bright sheen runs up each edge, honed light, while the edges glow.</li>
 *   <li>Field: a slow mist drifts up through the shell and spills past the edges.</li>
 *   <li>Dash: streaks race from the tip to the hilt, as if it were already moving.</li>
 *   <li>Reel: a dotted line winds round the blade and reels in towards the hand.</li>
 *   <li>Glow (bows): soft flecks fade in and out along the limbs, like fireflies.</li>
 *   <li>Rope: two strands braid out from the grip to the tips.</li>
 *   <li>Snare: roots grow from the grip out along both limbs, branching, then wither.</li>
 *   <li>Volley: rain falls through the bow, whichever way it is held.</li>
 *   <li>Mine: a ticking blink from the grip, a ring going out at each tick.</li>
 * </ul>
 * Armor's effect runes show while worn, each in its own shade between light blue and lilac:
 * <ul>
 *   <li>Lantern: a lamp's glow on the crown, flickering softly.</li>
 *   <li>Sense: rings ripple out from the brow, like an echo going out.</li>
 *   <li>Far Sight: a line scans across the visor, and a glint flashes at the eyes.</li>
 *   <li>Glide: wind streams down the back and arms.</li>
 *   <li>Second Wind: a slow breath: light gathers at the heart, then spreads out and fades.</li>
 *   <li>Steadfast: heavy bands, filling one after another from the bottom up, as stone settles.</li>
 *   <li>Stride: chevrons flow down the legs, faster as you walk.</li>
 *   <li>Climb: rungs rise up the legs between two rails.</li>
 *   <li>Swim: water's light, a net of caustics, wavers over the legs.</li>
 *   <li>Leap: light gathers in the soles and springs up the boots.</li>
 *   <li>Feather: soft motes drift down round the boots.</li>
 *   <li>Frost Walk: rime creeps up from the soles, glittering.</li>
 * </ul>
 * A tool with a tool rune, and a sword or bow with a passive rune and no active one, shows the rest look (0.35.9,
 * {@link #rest}): a soft glow breathing slowly, about half as bright as a ready look, tinted by an element passive as
 * the ready looks are; a Skyward tool's burns brighter and whiter as its hold gathers.
 * A full collect set (all four pieces carry it) adds a subtle light: every few seconds a faint band of its colour rises
 * over the whole suit from the soles to the crown ({@link #set}); an awake set (three pieces carry it) at half strength
 * on those three; two sets showing on a piece rise together, their colours blended into one ({@link #setsOn},
 * {@link #setColour(List, float[])}).
 */
public final class AuraLook {
    private AuraLook() {}

    /** One cell of a shell, as a look reads it (one is reused for every cell). */
    public static final class Cell {
        // ---- a weapon's
        /** 0 at the end in the hand, 1 at the far end (a rim cell may lie a little past either). */
        public float along;
        /** Texels from the end in the hand, along the weapon. */
        public float a;
        /** Texels across, from the weapon's middle line, in its own plane. */
        public float across;
        /** +1 on the weapon's front, -1 on its back (0: a box's side, or a flat item's edge). */
        public float side;
        /** Texels up in the world, and level in the world (square to up in the weapon's plane), from the weapon's middle. */
        public float up, level;
        // ---- armor's, where the cell would lie on the wearer at rest (pixels, a block being 16)
        /** Above the soles (the crown is about 32 up). */
        public float h;
        /** Across the body (+ to the wearer's left), and front to back (- in front). */
        public float x, z;
        /** The way round the body (0 in front, up to pi either way), and round the limb it is on (a leg's or an arm's own). */
        public float round, limb;
        /** Which way the cell faces, at rest (y down: -1 faces up). */
        public float nx, ny, nz;
        /** Which piece of armor it is on: 0 helmet, 1 chestplate, 2 leggings, 3 boots. */
        public int piece;
        // ---- both
        /** Texels outside the piece's own texels (0 on them), and how deep inside its outline (1 on it; 0 on the rim). */
        public float out, in;
        /** The texel's own number (a weapon's front and back cells on one texel share it). */
        public int key;
    }

    /** A weapon as its look reads it: its length and half-width (texels), where the hand holds it (0 to 1), and whether it is a bow. */
    public record Weapon(float length, float half, float grip, boolean bow) {
        /** Texels from the grip to a cell (a bow's limbs run out both ways). */
        float fromGrip(Cell c) { return Math.abs(c.a - grip * length); }

        /** How far out along its limb a cell is, 0 at the grip, 1 at the limb's tip. */
        float limb(Cell c) {
            float reach = Math.max(grip, 1.0F - grip) * length;
            return reach <= 0 ? 0 : Math.min(1.0F, fromGrip(c) / reach);
        }
    }

    // ------------------------------------------------------------------------------------------------ colours

    /**
     * The weapon looks' colour (Taran, 30 Nov 2026: "have the rune color default to light blue"): every active rune's
     * look in one light blue, whatever colour its casts are.
     */
    public static final int LOOK_BLUE = 0xA8CCFF;
    /**
     * How far an element passive tints the light blue towards its own colour: 0.24.7 took the element's full colour, and
     * the review build 0.26.0 a light tint, 0.4 (Taran, 30 Nov 2026: "make it a lighter color change for elements"); 0.28.0
     * goes between the two (Taran, later that day: "make the element color change somewhere between how it was in 0.24.7
     * and how it is in 0.26.0").
     */
    public static final float ELEMENT_TINT = 0.7F;

    /** A weapon's look: light blue, tinted towards its element passive's colour when it carries one. */
    public static int weaponColour(Element e) {
        if (e == null || e == Element.NONE) return LOOK_BLUE;
        return mixRgb(LOOK_BLUE, e.colour, ELEMENT_TINT);
    }

    /** {@code k} of the way from colour {@code a} to {@code b}, channel by channel. */
    static int mixRgb(int a, int b, float k) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            float ca = (a >> shift) & 255, cb = (b >> shift) & 255;
            out |= Math.round(ca + (cb - ca) * k) << shift;
        }
        return out;
    }

    /** An armor effect rune's look: each its own shade between light blue and lilac. */
    public static int armorColour(RuneId effect) {
        if (effect == null) return 0xC8DCFF;
        return switch (effect) {
            case LANTERN -> 0xE6EEFF;
            case SENSE -> 0xB4C4FF;
            case FAR_SIGHT -> 0xA6CEFF;
            case GLIDE -> 0xCFE3FF;
            case SECOND_WIND -> 0xD8CCFF;
            case STEADFAST -> 0x9DB0E8;
            case STRIDE -> 0x9CC2FF;
            case CLIMB -> 0xB6B4F6;
            case SWIM -> 0x86B6FF;
            case LEAP -> 0xC6B4FF;
            case FEATHER -> 0xEEF2FF;
            case FROST_WALK -> 0xC4E2FF;
            default -> 0xC8DCFF;
        };
    }

    /**
     * How strongly an awake collect set's light shows (three pieces carry it) against a full set's (all four): half
     * (Taran's card answer, 28 Nov 2026: "Three pieces show the rising light at half strength, and all four at full").
     */
    public static final float AWAKE_SET = 0.5F;

    /**
     * The collect sets whose light shows on {@code piece} of {@code worn}, into {@code out}, each one's strength into
     * {@code strength} (two at most, as a piece has two collect sockets): a full set on every piece at full strength,
     * an awake set ({@link ArmorSet#WAKES} pieces carry it) at {@link #AWAKE_SET} on the pieces that carry it. Returns
     * the strongest (0: none).
     */
    public static float setsOn(ArmorSet worn, Piece piece, List<RuneId> out, float[] strength) {
        out.clear();
        float most = 0.0F;
        ArmorRunes mine = worn.piece(piece);
        for (RuneId c : worn.collects()) {
            float k = worn.full(c) ? 1.0F : worn.awake(c) && mine != null && mine.collects(c) ? AWAKE_SET : 0.0F;
            if (k <= 0.0F || out.size() >= strength.length) continue;
            strength[out.size()] = k;
            out.add(c);
            most = Math.max(most, k);
        }
        return most;
    }

    /**
     * The light of the sets showing on a piece: one set's own colour; two sets' colours blended into one, each in
     * proportion to how strongly it shows ({@code strength}, as {@link #setsOn} gives), as they rise together
     * (Taran's card answer, 28 Nov 2026).
     */
    public static int setColour(List<RuneId> sets, float[] strength) {
        if (sets.isEmpty()) return setColour((RuneId) null);
        float r = 0.0F, g = 0.0F, b = 0.0F, w = 0.0F;
        for (int i = 0; i < sets.size(); i++) {
            int rgb = setColour(sets.get(i));
            float k = strength[i];
            r += k * ((rgb >> 16) & 255);
            g += k * ((rgb >> 8) & 255);
            b += k * (rgb & 255);
            w += k;
        }
        if (w <= 0.0F) return setColour(sets.get(0));
        return Math.round(r / w) << 16 | Math.round(g / w) << 8 | Math.round(b / w);
    }

    /** Full sets' light: one set's own colour, two sets' colours blended evenly (each channel their mean). */
    public static int setColour(List<RuneId> full) {
        float[] even = new float[full.size()];
        Arrays.fill(even, 1.0F);
        return setColour(full, even);
    }

    /** A full collect set's light: each set its own colour. */
    public static int setColour(RuneId collect) {
        if (collect == null) return 0xE0D4FF;
        return switch (collect) {
            case MEND -> 0x9FF0C4;
            case VIGOR -> 0xFF9FBB;
            case FLEET -> 0xE6EEFA;
            case THIRST -> 0xB48CFF;
            case WARD -> 0x8FAAD8;
            case WISDOM -> 0xBDF27E;
            default -> 0xE0D4FF;
        };
    }

    // ------------------------------------------------------------------------------------------------ the shell's rim

    /**
     * How far past a weapon's own texels its shell reaches (texels): one ring of texels round its edges, Field's mist a
     * ring further (Taran, 30 Nov 2026: "make the effect for weapons smaller around the blade or more transparent";
     * 1.6 and 2.4 until then, which took in the corners too).
     */
    public static float weaponRim(RuneId active) { return active == RuneId.FIELD ? 1.5F : 1.0F; }

    /** How strong a weapon's rim cells are against its own (a faint edge), and its whole look against 0.24.7's. */
    public static final float WEAPON_RIM = 0.75F, WEAPON_GAIN = 0.85F;

    /** How strong a weapon's shell is at a cell {@code out} texels out of its own: {@link #fade}, the rim kept faint. */
    public static float weaponFade(float out, float rim) { return out > 0 ? WEAPON_RIM * fade(out, rim) : 1.0F; }

    /** How far past armor's own texels its shell reaches (texels). */
    public static final float ARMOR_RIM = 1.0F;

    /**
     * How strong the shell is at a rim cell this far out of {@code rim}: full on the piece, about three fifths on the
     * first ring of texels round it, a third on the corners, less further out, nothing past the rim's end.
     */
    public static float fade(float out, float rim) {
        if (out <= 0) return 1.0F;
        if (out > rim) return 0.0F;
        return Math.max(0.0F, 1.0F - out / (rim + 0.85F)) * 0.9F;
    }

    /** The light a weapon's shell keeps on its rim, on top of its look, so the layer shows past the weapon's edge. */
    static final float HALO = 0.06F;

    // ------------------------------------------------------------------------------------------------ weapons

    /** The faint light every weapon look keeps over its whole shell, so it reads as a layer round the weapon. */
    static final float WEAPON_BASE = 0.1F;

    /**
     * How bright a weapon's cell is at tick {@code t} with {@code active} set, before the rim's fade (0 to about 1), and
     * in {@code white[0]} how near white it burns. {@code seed} tells one weapon in hand from another.
     */
    public static float weapon(RuneId active, Cell c, Weapon w, float t, int seed, float[] white) {
        white[0] = 0.0F;
        if (active == null) return 0.0F;
        float halo = c.out > 0 ? HALO : 0.0F;
        return halo + switch (active) {
            case SPARK -> spark(c, w, t, seed, white);
            case SHARD -> shard(c, w, t, seed, white);
            case ORB -> orb(c, w, t, white);
            case BURST -> burst(c, w, t, white);
            case CLEAVE -> cleave(c, w, t, white);
            case FIELD -> field(c, t, seed, white);
            case DASH -> dash(c, t, seed, white);
            case REEL -> reel(c, w, t, white);
            case GLOW -> glow(c, t, seed, white);
            case ROPE -> rope(c, w, t, white);
            case SNARE -> snare(c, w, t, seed, white);
            case VOLLEY -> volley(c, t, seed, white);
            case MINE -> mine(c, w, t, white);
            default -> WEAPON_BASE;
        };
    }

    /** Spark: forked arcs crackle along the blade, a new one every few ticks, each flickering out fast. */
    static final float ARC_EVERY = 2.5F, ARC_LIFE = 6.0F;

    static float spark(Cell c, Weapon w, float t, int seed, float[] white) {
        float base = WEAPON_BASE * (0.75F + 0.5F * noise1(t * 0.35F, seed));
        float best = 0.0F;
        long last = (long) Math.floor(t / ARC_EVERY);
        for (long j = last; j >= last - (long) Math.ceil(ARC_LIFE / ARC_EVERY); j--) {
            int h = mix(seed * 0x2C1B3C6D ^ mix((int) j));
            float start = (j + 0.5F * unit(h)) * ARC_EVERY;
            float age = t - start;
            if (age < 0 || age >= ARC_LIFE) continue;
            float reach = (0.5F + 0.4F * unit(mix(h ^ 0x51ED27))) * w.length;
            float a0 = unit(mix(h ^ 0x1B873593)) * Math.max(0.0F, w.length - reach);
            if (c.a < a0 - 0.5F || c.a > a0 + reach + 0.5F) continue;
            // on the blade itself (0.28.0: the shell reaches only a texel past it now)
            float lane = (unit(mix(h ^ 0x68E31DA4)) - 0.5F) * 2.0F * Math.max(0.5F, w.half - 0.5F);
            float path = lane + zigzag(c.a, h, 1.25F);
            float hit = 1.0F - Math.abs(c.across - path) / 0.95F;
            // a fork leaves the arc partway and runs off at a slant for a few texels
            float forkAt = a0 + reach * (0.3F + 0.4F * unit(mix(h ^ 0x7FEB352D)));
            if (c.a >= forkAt && c.a <= forkAt + 3.5F) {
                float dir = unit(mix(h ^ 0x846CA68B)) < 0.5F ? -1.0F : 1.0F;
                float branch = lane + zigzag(forkAt, h, 1.15F) + dir * (c.a - forkAt) * 0.95F;
                hit = Math.max(hit, 0.85F * (1.0F - Math.abs(c.across - branch) / 0.75F) * (1.0F - (c.a - forkAt) / 4.5F));
            }
            if (hit <= 0) continue;
            float life = age < 1.0F ? age : (float) Math.exp(-(age - 1.0F) / 1.4F);
            // a crackle: each arc flickers as it dies
            float flicker = 0.55F + 0.45F * unit(mix(h + (int) Math.floor(age * 3.0F)));
            best = Math.max(best, Math.min(1.0F, hit) * life * flicker);
        }
        white[0] = 0.75F * best;
        return base + 1.25F * best;
    }

    /** A jagged line: a step to one side or the other at each texel along, smoothly joined. */
    private static float zigzag(float a, int h, float amp) {
        float s = a;
        int i = (int) Math.floor(s);
        float f = s - i;
        float y0 = (unit(mix(h * 31 + i)) - 0.5F) * 2.0F * amp, y1 = (unit(mix(h * 31 + i + 1)) - 0.5F) * 2.0F * amp;
        return y0 + (y1 - y0) * f;
    }

    /** Shard: glints cascade over diagonal facets from hilt to tip, the edges are rimed, and ice glitters here and there. */
    static final float FACET = 2.6F, CASCADE = 34.0F;

    static float shard(Cell c, Weapon w, float t, int seed, float[] white) {
        float lum = WEAPON_BASE;
        float wh = 0.0F;
        // rime along the outline, shimmering texel by texel
        if (c.in == 1.0F || (c.out > 0 && c.out <= 1.0F)) {
            float rime = 0.2F * (0.7F + 0.3F * (float) Math.sin(t * 0.15F + unit(mix(c.key ^ seed)) * 6.283F));
            lum += c.in == 1.0F ? rime : 0.6F * rime;
            wh = 0.35F;
        }
        // diagonal facets, each catching the light in turn from the hilt to the tip
        float u = (c.a + c.across) / FACET;
        float facet = (float) Math.floor(u);
        float line = u - facet;
        float tc = mod(t, CASCADE);
        float at = facet * 1.1F;
        float g = flash(tc - at, 1.0F, 3.5F);
        float edge = line < 0.42F ? 1.0F : 0.35F;
        lum += 0.62F * g * edge;
        wh = Math.max(wh, 0.75F * g * edge);
        // ice glitter: each texel flashes now and then
        float glitter = glint(c.key, seed, t, 46.0F, 40.0F);
        lum += 0.7F * glitter;
        wh = Math.max(wh, 0.9F * glitter);
        white[0] = wh;
        return lum;
    }

    /** Orb: three motes circle the blade, round its upper middle, over a slowly breathing well. */
    static final float ORBIT = 44.0F;

    static float orb(Cell c, Weapon w, float t, float[] white) {
        float mid = 0.62F * w.length;
        float well = 0.12F * (0.6F + 0.4F * (float) Math.sin(t * 6.283F / 30.0F))
                * gauss((c.a - mid) * (c.a - mid) + c.across * c.across, 0.12F * w.length + 0.8F);
        float lum = WEAPON_BASE + well;
        float best = 0.0F;
        // on the shell's ring round the weapon (0.28.0: the shell reaches only a texel past it now; until then 1.6, and the
        // motes circled two texels out)
        float reach = w.half + 0.75F;
        for (int k = 0; k < 3; k++) {
            float speed = 6.283F / ORBIT * (1.0F + 0.17F * k);
            float rise = 0.3F * w.length * (float) Math.sin(t * 6.283F / (90.0F + 23.0F * k) + k * 2.1F);
            for (int trail = 0; trail < 4; trail++) {
                float th = (t - trail * 1.3F) * speed + k * 2.094F;
                float depth = (float) Math.cos(th);
                // in front on the front, behind on the back; near the edges both
                if (c.side > 0 && depth < -0.25F || c.side < 0 && depth > 0.25F) continue;
                float pa = mid + rise, pc = reach * (float) Math.sin(th);
                float d2 = (c.a - pa) * (c.a - pa) + (c.across - pc) * (c.across - pc);
                float m = gauss(d2, 1.3F) * (trail == 0 ? 1.0F : 0.6F / trail);
                best = Math.max(best, m);
            }
        }
        white[0] = 0.85F * best * best + 0.3F * well;
        return lum + 1.2F * best;
    }

    /** Burst: a heartbeat, two rings thumping out from the middle of the blade every second and a half. */
    static final float BEAT = 30.0F, SECOND = 6.0F;

    static float burst(Cell c, Weapon w, float t, float[] white) {
        float mid = 0.55F * w.length;
        float rho = (float) Math.sqrt((c.a - mid) * (c.a - mid) + 1.7F * c.across * c.across);
        float tb = mod(t, BEAT);
        float lum = 0.0F, wh = 0.0F, thump = 0.0F;
        for (int b = 0; b < 2; b++) {
            float age = tb - b * SECOND;
            if (age < 0 || age >= 16.0F) continue;
            float r = 0.5F + 1.1F * age;
            float k = 1.0F - age / 16.0F;
            float ring = gauss1(rho - r, 0.9F) * k * k * (b == 0 ? 1.0F : 0.7F);
            float core = (float) Math.exp(-age / 3.0F) * gauss(rho * rho, 1.6F) * (b == 0 ? 1.0F : 0.7F);
            lum += 1.1F * ring + 0.5F * core;
            wh = Math.max(wh, 0.5F * ring + 0.6F * core);
            thump = Math.max(thump, (float) Math.exp(-age / 4.0F));
        }
        white[0] = wh;
        return WEAPON_BASE * (1.0F + 0.6F * thump) + lum;
    }

    /** Cleave: a sheen of honed light runs up each edge in turn, and the edges keep a faint glow. */
    static final float HONE = 32.0F;

    static float cleave(Cell c, Weapon w, float t, float[] white) {
        float edge = c.in == 1.0F ? 1.0F : c.out > 0 ? Math.max(0.0F, 1.0F - c.out / 1.3F) * 0.65F : c.in == 2.0F ? 0.25F : 0.0F;
        float delay = c.across < 0 ? 3.0F : 0.0F;
        float tc = mod(t - delay, HONE);
        float sheen = tc < 15.0F ? gauss1(c.a - (-3.0F + 2.6F * tc), 2.2F) : 0.0F;
        // the sheen only runs on the blade, past the guard
        float blade = smooth(0.18F, 0.32F, c.along);
        float lum = WEAPON_BASE + 0.24F * edge + (0.9F * edge + 0.2F) * sheen * blade;
        white[0] = 0.55F * sheen * blade * edge + 0.15F * edge;
        return lum;
    }

    /** Field: a slow mist drifts up through the shell (up in the world), spilling past the edges. */
    static float field(Cell c, float t, int seed, float[] white) {
        float n = 0.65F * noise2(c.level / 3.4F, c.up / 3.4F - t * 0.06F, seed) + 0.35F * noise2(c.level / 1.7F + 5.2F, c.up / 1.7F - t * 0.11F, seed + 7);
        float mist = smooth(0.4F, 0.82F, n);
        float breath = 0.85F + 0.15F * (float) Math.sin(t * 0.08F);
        white[0] = 0.15F * mist;
        return (0.07F + 0.55F * mist) * breath;
    }

    /** Dash: streaks race from the tip to the hilt in a few lanes, each with a bright head and a fading tail. */
    static final float DASH_SPEED = 1.8F, DASH_LANES = 1.6F;

    static float dash(Cell c, float t, int seed, float[] white) {
        int lane = Math.round(c.across / DASH_LANES);
        float off = Math.abs(c.across - lane * DASH_LANES);
        if (off > 0.75F) {
            white[0] = 0.0F;
            return 0.06F;
        }
        float space = 10.0F + 6.0F * unit(mix(seed ^ lane * 0x27D4EB2F));
        float length = 4.0F + 2.0F * unit(mix(seed + lane * 0x165667B1));
        float x = c.a + DASH_SPEED * (1.0F + 0.15F * Math.abs(lane)) * t + space * unit(mix(lane * 0x9E3779B1 ^ seed));
        float local = mod(x, space);
        float streak = local < length ? 1.0F - local / length : 0.0F;
        streak *= off < 0.45F ? 1.0F : 0.55F;
        white[0] = 0.45F * streak * streak;
        return 0.07F + 0.75F * streak * streak;
    }

    /** Reel: a dotted line winds round the blade (in front, then behind) and reels in towards the hand. */
    static final float REEL_TURN = 7.0F, REEL_SPEED = 0.25F;

    static float reel(Cell c, Weapon w, float t, float[] white) {
        float phase = 6.283F * (c.a + REEL_SPEED * t) / REEL_TURN;
        float depth = (float) Math.cos(phase);
        float reach = w.half + 1.0F;
        float lum = WEAPON_BASE;
        float wh = 0.0F;
        if (!(c.side > 0 && depth < -0.3F) && !(c.side < 0 && depth > 0.3F)) {
            float p = reach * (float) Math.sin(phase);
            float hit = 1.0F - Math.abs(c.across - p) / 1.1F;
            if (hit > 0) {
                float dot = mod(c.a + REEL_SPEED * t, 1.6F) < 0.8F ? 1.0F : 0.45F;
                lum += 1.0F * hit * dot;
                wh = 0.55F * hit * dot;
            }
        }
        // the hook at the tip
        if (c.along > 0.86F) lum += 0.3F * (0.6F + 0.4F * (float) Math.sin(t * 0.3F));
        white[0] = wh;
        return lum;
    }

    /** Glow: soft flecks fade in and out along the bow, slowly, like fireflies. */
    static float glow(Cell c, float t, int seed, float[] white) {
        // flecks two texels across: one clock for each square of four texels
        int key = mix(((int) Math.floor((c.a + 64.0F) / 2.0F)) * 0x632BE5AB ^ ((int) Math.floor((c.across + 64.0F) / 2.0F)) * 0x85157AF5);
        float period = 70.0F + 50.0F * unit(mix(key ^ seed));
        float local = mod(t + period * unit(mix(key + seed * 7)), period);
        float g = local < 24.0F ? (float) Math.pow(Math.sin(Math.PI * local / 24.0F), 2) : 0.0F;
        white[0] = 0.6F * g;
        return WEAPON_BASE + 0.95F * g;
    }

    /** Rope: two strands braid out from the grip to both tips. */
    static final float BRAID = 5.0F, BRAID_SPEED = 0.22F;

    static float rope(Cell c, Weapon w, float t, float[] white) {
        float g = w.fromGrip(c);
        float phase = 6.283F * (g - BRAID_SPEED * t) / BRAID;
        float reach = Math.min(1.8F, w.half + 0.6F);
        float lum = WEAPON_BASE;
        float wh = 0.0F;
        for (int s = 0; s < 2; s++) {
            float ph = phase + s * (float) Math.PI;
            float p = reach * (float) Math.sin(ph);
            float depth = (float) Math.cos(ph);
            float hit = 1.0F - Math.abs(c.across - p) / 0.85F;
            if (hit <= 0) continue;
            // the strand in front is the brighter
            float k = c.side == 0 ? 0.8F : (c.side > 0 == depth > 0) ? 1.0F : 0.45F;
            lum += 0.9F * hit * k;
            wh = Math.max(wh, 0.4F * hit * k);
        }
        white[0] = wh;
        return lum;
    }

    /** Snare: roots grow from the grip out along both limbs, branching, hold a moment, then wither. */
    static final float ROOTS = 80.0F;

    static float snare(Cell c, Weapon w, float t, int seed, float[] white) {
        float tc = mod(t, ROOTS);
        float grown = tc < 30.0F ? tc / 30.0F : 1.0F;
        float strength = tc < 55.0F ? 1.0F : 1.0F - (tc - 55.0F) / 25.0F;
        float g = w.limb(c);
        float gt = w.fromGrip(c);
        int limb = c.a >= w.grip * w.length ? 1 : 2;
        int s = seed * 0x3C6EF372 + limb * 0x1B873593;
        float path = 1.3F * (noise1(gt / 3.0F, s) - 0.5F) * 2.0F;
        float lum = WEAPON_BASE;
        float wh = 0.0F;
        if (g <= grown) {
            float hit = 1.0F - Math.abs(c.across - path) / 0.75F;
            if (hit > 0) {
                float tip = g > grown - 0.08F && grown < 1.0F ? 1.0F : 0.0F;
                lum += (0.8F + 0.4F * tip) * hit * strength;
                wh = Math.max(wh, 0.6F * tip * hit);
            }
        }
        // side shoots, a thorn of light where each leaves the root
        float reach = Math.max(w.grip, 1.0F - w.grip) * w.length;
        for (int b = 0; b < 3; b++) {
            float at = (0.3F + 0.25F * b) * reach;
            if (gt < at || gt > at + 2.6F || at / Math.max(1.0F, reach) > grown) continue;
            float from = 1.3F * (noise1(at / 3.0F, s) - 0.5F) * 2.0F;
            float dir = ((b + limb) & 1) == 0 ? 1.0F : -1.0F;
            float hit = 1.0F - Math.abs(c.across - (from + dir * (gt - at))) / 0.7F;
            if (hit > 0) lum += 0.65F * hit * strength * (1.0F - (gt - at) / 3.2F);
            float node = gauss((gt - at) * (gt - at) + (c.across - from) * (c.across - from), 0.8F);
            lum += 0.75F * node * strength;
            wh = Math.max(wh, 0.55F * node);
        }
        white[0] = wh;
        return lum;
    }

    /** Volley: rain falls through the bow, down in the world whichever way it is held, lane by lane. */
    static final float RAIN_SPEED = 1.3F;

    static float volley(Cell c, float t, int seed, float[] white) {
        int lane = Math.round(c.level);
        // a lane rains for a while, then rests
        int spell = (int) Math.floor((t + 40.0F * unit(mix(lane * 0x2545F491 ^ seed))) / 40.0F);
        if (unit(mix(lane * 0x9E3779B1 + spell * 0x632BE5AB ^ seed)) < 0.3F) return WEAPON_BASE;
        float space = 7.0F + 5.0F * unit(mix(lane ^ seed * 0x27D4EB2F));
        float x = c.up + RAIN_SPEED * t + space * unit(mix(lane * 0x165667B1 + seed));
        float local = mod(x, space);
        float drop = local < 3.0F ? 1.0F - local / 3.0F : 0.0F;
        white[0] = 0.55F * drop;
        return WEAPON_BASE + 1.05F * drop;
    }

    /** Mine: a ticking blink from the grip, a ring going out at each tick, and a double tick every fourth. */
    static final float TICK = 24.0F;

    static float mine(Cell c, Weapon w, float t, float[] white) {
        float tc = mod(t, TICK);
        int beat = (int) Math.floor(t / TICK);
        float g = flash(tc, 1.0F, 2.5F);
        if ((beat & 3) == 3) g = Math.max(g, flash(tc - 5.0F, 1.0F, 2.5F));
        float from = w.fromGrip(c), limb = w.limb(c);
        float core = from < 2.5F ? 1.0F : 0.0F;
        float tips = limb > 0.85F ? 1.0F : 0.0F;
        float ring = tc < 10.0F ? gauss1(from - 0.8F * tc, 0.8F) * (1.0F - tc / 10.0F) : 0.0F;
        white[0] = 0.7F * g * core + 0.35F * ring;
        return 0.08F + 0.1F * tips + g * (0.35F + 0.7F * core + 0.45F * tips) + 0.6F * ring;
    }

    // ------------------------------------------------------------------------------------------------ the rest look (0.35.9)

    /**
     * The rest look (0.35.9, Taran 2026-12-03: "a default rune visual effect for tools that have tool runes equipped and
     * swords that have a passive rune equipped without an active rune"; card answer "A soft steady glow"): the whole shell
     * in one soft light, about half as bright as a ready look, breathing slowly (one breath in {@link #REST_BREATH} ticks),
     * the breath rising from the hand to the far end. Shown on a tool with a tool rune, and on a sword or bow with a passive
     * rune and no active one, always (it waits on no energy).
     */
    public static final float REST_BREATH = 110.0F;
    /** Its light at the bottom and the top of a breath, and how many ticks the breath takes to rise from the hand to the far end. */
    static final float REST_LOW = 0.07F, REST_HIGH = 0.17F, REST_RISE = 16.0F;
    /** Bands of light running up a Skyward tool as its hold gathers: how far apart (texels), and how fast at first and at the end (texels a tick). */
    static final float BAND_GAP = 7.0F, BAND_SLOW = 0.3F, BAND_FAST = 1.6F;

    /**
     * How bright a cell of the rest look is at tick {@code t}, before the rim's fade, and in {@code white[0]} how near white.
     * {@code gather} (0 to 1) is a Skyward hold's light gathering in the tool, {@code gatherAge} ticks into the hold: the
     * whole tool brighter and whiter as it goes, and bands of light running up it from the hand, quicker and quicker.
     */
    public static float rest(Cell c, Weapon w, float t, float gather, float gatherAge, float[] white) {
        float halo = c.out > 0 ? HALO : 0.0F;
        float along = Math.max(0.0F, Math.min(1.0F, c.along));
        float b = 0.5F - 0.5F * (float) Math.cos(6.2831855F * (t - REST_RISE * along) / REST_BREATH);
        float lum = REST_LOW + (REST_HIGH - REST_LOW) * b;
        float wh = 0.1F * b;
        if (gather > 0.0F) {
            float g = Math.min(1.0F, gather);
            // the bands' way travelled: their speed rises from slow to fast over the hold (as the square of how far it has
            // got), added up over its ticks
            float travelled = gatherAge * (BAND_SLOW + (BAND_FAST - BAND_SLOW) * g * g / 3.0F);
            float d = mod(c.a - travelled, BAND_GAP);
            float band = gauss1(Math.min(d, BAND_GAP - d), 1.1F);
            lum += 0.3F * g + (0.1F + 0.45F * g) * g * band;
            wh += 0.3F * g * g + 0.45F * g * band;
        }
        white[0] = Math.min(1.0F, wh);
        return halo + lum;
    }

    // ------------------------------------------------------------------------------------------------ armor

    /** The faint light every armor look keeps over its piece's whole shell. */
    static final float ARMOR_BASE = 0.1F;
    /**
     * Every armor look is drawn at this share of its pattern's strength, and this share of its whiteness: armor is big
     * and often pale (iron, chain, diamond), and at full strength the patterns washed a suit to white in the game.
     */
    static final float ARMOR_GAIN = 0.55F, ARMOR_WHITE = 0.5F;

    /** How bright an armor cell is at tick {@code t} with effect rune {@code effect} on its piece, and how near white. */
    public static float armor(RuneId effect, Cell c, float t, int seed, float stride, float[] white) {
        white[0] = 0.0F;
        if (effect == null) return 0.0F;
        float lum = switch (effect) {
            case LANTERN -> lantern(c, t, seed, white);
            case SENSE -> sense(c, t, white);
            case FAR_SIGHT -> farSight(c, t, white);
            case GLIDE -> glide(c, t, white);
            case SECOND_WIND -> secondWind(c, t, white);
            case STEADFAST -> steadfast(c, t, white);
            case STRIDE -> strideLook(c, t, stride, white);
            case CLIMB -> climb(c, t, white);
            case SWIM -> swim(c, t, white);
            case LEAP -> leap(c, t, white);
            case FEATHER -> feather(c, t, seed, white);
            case FROST_WALK -> frostWalk(c, t, seed, white);
            default -> ARMOR_BASE;
        };
        white[0] *= ARMOR_WHITE;
        return ARMOR_GAIN * lum;
    }

    /** Lantern: a lamp's glow on the crown and the top of the helmet, flickering softly. */
    static float lantern(Cell c, float t, int seed, float[] white) {
        float up = Math.max(0.0F, -c.ny);
        float crown = smooth(25.0F, 32.0F, c.h);
        float flicker = 0.8F + 0.2F * noise1(t / 5.0F, seed) + 0.06F * (float) Math.sin(t * 0.9F);
        // a flame's lick moving over the top
        float lick = noise2(c.x / 2.5F, c.z / 2.5F - t * 0.08F, seed + 3);
        float lum = ARMOR_BASE + (0.22F * crown + 0.24F * up + 0.18F * up * lick) * flicker;
        white[0] = 0.4F * up * flicker;
        return lum;
    }

    /** Sense: rings ripple out over the helmet from the brow, two at a time, like an echo going out. */
    static final float ECHO = 34.0F;

    static float sense(Cell c, float t, float[] white) {
        float dx = c.x, dy = c.h - 28.0F, dz = c.z + 4.6F;
        float rho = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float tc = mod(t, ECHO);
        float lum = ARMOR_BASE, wh = 0.0F;
        for (int k = 0; k < 2; k++) {
            float age = tc - 7.0F * k;
            if (age < 0 || age >= 20.0F) continue;
            float f = 1.0F - age / 20.0F;
            float ring = gauss1(rho - 0.75F * age, 0.9F) * f * f;
            lum += 0.62F * ring;
            wh = Math.max(wh, 0.35F * ring);
        }
        white[0] = wh;
        return lum;
    }

    /** Far Sight: a line scans across the visor, and now and then a glint flashes at the eyes. */
    static final float SCAN = 46.0F, GLINT_EVERY = 64.0F;

    static float farSight(Cell c, float t, float[] white) {
        float front = smooth(-0.1F, 0.7F, -c.z / 4.6F);
        float tc = mod(t, SCAN);
        float sweep = tc < 26.0F ? gauss1(c.round - (-1.6F + 3.2F * tc / 26.0F), 0.22F) : 0.0F;
        float eyes = c.h > 26.0F && c.h < 30.0F ? 1.0F : 0.4F;
        float lum = ARMOR_BASE + 0.55F * sweep * front * eyes;
        // the lens's glint, at the right eye
        float tg = mod(t, GLINT_EVERY);
        float glint = flash(tg, 1.0F, 3.5F) * gauss((c.x + 2.0F) * (c.x + 2.0F) + (c.h - 28.0F) * (c.h - 28.0F), 0.9F) * front;
        lum += 0.95F * glint;
        white[0] = 0.4F * sweep * front + 0.9F * glint;
        return lum;
    }

    /** Glide: wind streams down the back and the arms, in thin wavering bands. */
    static float glide(Cell c, float t, float[] white) {
        float phase = c.h / 5.0F + 0.6F * (float) Math.sin(c.round * 2.0F + c.h * 0.15F) + t * 0.11F;
        float band = (float) Math.pow(0.5F + 0.5F * Math.sin(6.283F * phase), 6);
        float back = c.z > 0 ? 1.0F : 0.6F;
        white[0] = 0.25F * band * back;
        return ARMOR_BASE + 0.5F * band * back;
    }

    /** Second Wind: a slow breath: light gathers in to the heart, then spreads out and fades. */
    static final float BREATH = 90.0F;

    static float secondWind(Cell c, float t, float[] white) {
        float dx = c.x, dy = c.h - 19.0F, dz = c.z + 2.5F;
        float rho = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float tc = mod(t, BREATH), half = BREATH * 0.5F;
        float lum = 0.05F, heart = gauss(rho * rho, 2.2F);
        if (tc < half) {
            float k = tc / half;
            lum += 0.34F * gauss1(rho - (10.0F - 8.0F * k), 2.2F) * k + 0.26F * heart * k;
            white[0] = 0.45F * heart * k;
        } else {
            float k = (tc - half) / half;
            lum += 0.4F * gauss1(rho - (2.0F + 12.0F * k), 2.5F) * (1.0F - k) + 0.26F * heart * (1.0F - k) * (1.0F - k);
            white[0] = 0.3F * heart * (1.0F - k);
        }
        return lum;
    }

    /** Steadfast: heavy bands that fill one after another from the bottom up, hold, then settle away. */
    static final float SETTLE = 84.0F;

    static float steadfast(Cell c, float t, float[] white) {
        float lowest = c.piece == 1 ? 12.0F : c.piece == 2 ? 0.0F : c.piece == 3 ? 0.0F : 24.0F;
        float row = (c.h - lowest) / 3.0F;
        int band = (int) Math.floor(row);
        boolean line = row - band < 0.34F;
        float tc = mod(t, SETTLE);
        float lit = smooth(band * 4.0F, band * 4.0F + 4.0F, tc) * (tc < 62.0F ? 1.0F : 1.0F - (tc - 62.0F) / 22.0F);
        white[0] = 0.15F * lit;
        return 0.05F + (line ? 0.16F : 0.0F) + 0.28F * lit * (line ? 1.0F : 0.55F);
    }

    /** Stride: chevrons flow down the legs, quicker as the legs swing. */
    static float strideLook(Cell c, float t, float stride, float[] white) {
        float side = c.x >= 0 ? 1.9F : -1.9F;
        float q = c.h + 0.9F * Math.abs(c.x - side);
        float phase = (q + t * 0.18F + stride * 1.2F) / 4.5F;
        boolean line = phase - (float) Math.floor(phase) < 0.3F;
        float front = Math.max(0.0F, -c.nz);
        float lum = ARMOR_BASE + (line ? 0.52F * (0.5F + 0.5F * front) : 0.0F);
        white[0] = line ? 0.3F : 0.0F;
        return lum;
    }

    /** Climb: rungs rise up the legs between two steady rails. */
    static float climb(Cell c, float t, float[] white) {
        float side = c.x >= 0 ? 1.9F : -1.9F;
        float rail = Math.abs(c.x - side) > 1.45F ? 0.18F : 0.0F;
        float r = (c.h - t * 0.12F) / 4.0F;
        boolean rung = r - (float) Math.floor(r) < 0.25F;
        white[0] = rung ? 0.25F : 0.0F;
        return ARMOR_BASE + rail + (rung ? 0.48F : 0.0F);
    }

    /** Swim: water's light: a net of caustics wavering over the legs. */
    static float swim(Cell c, float t, float[] white) {
        float v = (float) (Math.sin(c.x * 0.75F + c.h * 0.35F + t * 0.07F) + Math.sin(-c.x * 0.4F + c.h * 0.8F - t * 0.09F)
                + Math.sin(c.z * 0.6F + c.h * 0.5F + t * 0.05F));
        float caustic = Math.max(0.0F, 1.0F - Math.abs(v) / 0.55F);
        caustic *= caustic;
        white[0] = 0.25F * caustic;
        return 0.07F + 0.55F * caustic;
    }

    /** Leap: light gathers in the soles and springs up the boots, twice over, every second or so. */
    static final float SPRING = 26.0F;

    static float leap(Cell c, float t, float[] white) {
        float tc = mod(t, SPRING);
        float band = 0.0F;
        for (int k = 0; k < 2; k++) {
            float age = tc - 7.0F * k;
            if (age < 0 || age >= 8.0F) continue;
            band = Math.max(band, gauss1(c.h - (-1.0F + 1.6F * age), 1.1F) * (1.0F - age / 8.0F));
        }
        float sole = c.h < 1.0F || c.ny > 0.5F ? 0.28F * (0.8F + 0.2F * (float) Math.sin(t * 0.25F)) : 0.0F;
        white[0] = 0.4F * band + 0.3F * sole;
        return 0.05F + 0.7F * band + sole;
    }

    /** Feather: soft motes drift down round the boots, swaying as they fall. */
    static float feather(Cell c, float t, int seed, float[] white) {
        float best = 0.0F;
        int legSeed = seed + (c.x >= 0 ? 17 : 0);
        for (int k = 0; k < 7; k++) {
            int h = mix(legSeed * 0x2C1B3C6D + k * 0x297A2D39);
            float period = 50.0F + 30.0F * unit(h);
            float tc = mod(t + period * unit(mix(h)), period);
            float mh = 7.5F - tc * 0.11F;
            float ma = (unit(mix(h ^ 0x5BD1E995)) - 0.5F) * 6.283F + 0.5F * (float) Math.sin(tc * 0.1F + k);
            float da = angle(c.limb - ma) * 2.4F;
            float d2 = da * da + (c.h - mh) * (c.h - mh);
            float life = smooth(0.0F, 8.0F, tc) * smooth(0.0F, 1.5F, mh);
            best = Math.max(best, gauss(d2, 0.85F) * life);
        }
        white[0] = 0.5F * best;
        return 0.04F + 0.62F * best;
    }

    /** Frost Walk: rime creeps up from the soles in a ragged edge, glittering, growing and shrinking slowly. */
    static float frostWalk(Cell c, float t, int seed, float[] white) {
        int column = Math.round(c.limb * 2.4F) + (c.x >= 0 ? 100 : 0);
        float rime = 1.3F + 1.7F * noise1(column * 0.7F + t * 0.012F, seed) + 0.5F * (float) Math.sin(t * 0.03F + column);
        float sole = c.ny > 0.5F ? 0.3F : 0.0F;
        float lum = 0.04F + sole;
        float wh = 0.3F * sole / 0.3F;
        if (c.h < rime) {
            lum += 0.22F + 0.38F * smooth(rime - 1.2F, rime, c.h);
            wh = 0.6F;
            float glitter = glint(c.key, seed, t, 44.0F, 30.0F);
            lum += 0.6F * glitter;
        }
        white[0] = Math.min(1.0F, wh);
        return lum;
    }

    // ------------------------------------------------------------------------------------------------ full collect sets

    /** A full set's light: one band rising over the whole suit every {@link #SET_EVERY} ticks, taking this long to cross it. */
    public static final float SET_EVERY = 100.0F, SET_RISE = 45.0F;

    /**
     * A full set's light on a cell at tick {@code t} (0 to 0.16: it is subtle): a soft band rising from below the
     * soles to over the crown. Into {@code white[0]} how near white.
     */
    public static float set(Cell c, float t, float[] white) {
        float tc = mod(t, SET_EVERY);
        white[0] = 0.0F;
        if (tc >= SET_RISE) return 0.0F;
        float rise = -3.0F + 38.0F * tc / SET_RISE;
        float band = gauss1(c.h - rise, 2.4F);
        white[0] = 0.1F * band;
        return 0.16F * band;
    }


    // ------------------------------------------------------------------------------------------------ how strong it shows

    // ------------------------------------------------------------------------------------------------ the sweep when ready

    /**
     * How long the sweep plays (ticks) as a weapon comes back to the energy for its cast: the ready light of 0.12 to
     * 0.22.6, back at Taran's ask (30 Nov 2026: "add the sweep animation back for when the energy recharges"). A bright
     * band runs from the end in the hand to the tip (a bow's from its grip out to both tips), the tip flaring as it gets
     * there, then a short afterglow fades; the look shows behind the band ({@link #revealed}).
     */
    public static final float SWEEP_END = 26.0F;
    /** Ticks the band takes to run from just below the end in the hand to just past the tip. */
    static final float SWEEP = 9.0F;
    /** Texels of the band's tail; of its way before and past the weapon; of the tip that flares. */
    static final float TAIL = 2.5F, BEFORE = 2.0F, PAST = 3.0F, TIP = 2.0F;
    /** The afterglow's strength, and when it starts to fade. */
    static final float AFTER = 0.3F, AFTER_FADE = 12.0F;
    /** How long the tip's flare takes to die down (ticks). */
    static final float TIP_FADE = 4.0F;

    /** Where a cell lies on the sweep's way (texels from its start): along a sword from the hand, out from a bow's grip. */
    static float sweepAt(Cell c, Weapon w) { return w.bow ? w.fromGrip(c) : c.a; }

    /** How long the sweep's way is (texels): a sword's length, a bow's longer limb. */
    static float sweepLength(Weapon w) { return w.bow ? Math.max(w.grip, 1.0F - w.grip) * w.length : w.length; }

    /** Where the band's front is ({@code texels} from the start) at tick {@code age}, on a way {@code len} texels long. */
    static float front(float age, float len) { return smooth(0.0F, SWEEP, age) * (len + BEFORE + PAST) - BEFORE; }

    /** When the band's front reaches the tip of a way {@code len} texels long. */
    static float tipAt(float len) {
        float y = (len + BEFORE) / (len + BEFORE + PAST);
        // the inverse of smoothstep
        float k = (float) (0.5 - Math.sin(Math.asin(1.0 - 2.0 * y) / 3.0));
        return k * SWEEP;
    }

    /**
     * The sweep's light on a cell at tick {@code age} of it (0 to 1; nothing before it starts or once it ends), and in
     * {@code white[0]} how near white it burns (the band and the tip's flare burn whitest).
     */
    public static float sweep(Cell c, Weapon w, float age, float[] white) {
        white[0] = 0.0F;
        if (age < 0 || age >= SWEEP_END) return 0.0F;
        float len = sweepLength(w), x = sweepAt(c, w);
        if (len <= 0 || x < -1.0F) return 0.0F;
        float d = front(age, len) - x;
        float band = d >= 0 ? (float) Math.exp(-d / TAIL) : (float) Math.exp(d * 2.0F);
        float after = d >= 0 ? AFTER * (1.0F - smooth(AFTER_FADE, SWEEP_END, age)) : 0.0F;
        float flare = 0.0F;
        if (x >= len - TIP) {
            float at = tipAt(len);
            flare = smooth(at - 1.5F, at, age) * (age < at ? 1.0F : (float) Math.exp(-(age - at) / TIP_FADE));
        }
        float end = 1.0F - smooth(SWEEP_END - 4.0F, SWEEP_END, age);
        float hot = Math.max(band * 0.9F, flare);
        white[0] = 0.5F * hot * end;
        return Math.max(hot, after) * end;
    }

    /** How much of the look shows at a cell at tick {@code age} of the sweep: only behind the band (all of it otherwise). */
    public static float revealed(Cell c, Weapon w, float age) {
        if (age < 0 || age >= SWEEP) return 1.0F;
        return smooth(-1.5F, 0.5F, front(age, sweepLength(w)) - sweepAt(c, w));
    }

    /**
     * How strong a bow's look is, {@code draw} of the way through its draw (0 at rest, 1 full: the shot will cast):
     * brighter as it is drawn.
     */
    public static float draw(float draw) { return 0.6F + 0.7F * Math.max(0.0F, Math.min(1.0F, draw)); }

    /** A piece of armor flaring as its rune is at work, {@code age} ticks after (a leap, a pull, Second Wind). */
    public static float pulse(float age, float length) {
        if (age < 0 || age >= length) return 0.0F;
        float k = age < 1.5F ? age / 1.5F : 1.0F - (age - 1.5F) / (length - 1.5F);
        return k * k;
    }

    // ------------------------------------------------------------------------------------------------ helpers

    static float gauss(float d2, float radius) { return (float) Math.exp(-d2 / (2.0F * radius * radius)); }

    static float gauss1(float d, float width) { return (float) Math.exp(-(d / width) * (d / width)); }

    /** A flash {@code age} ticks in: up over {@code rise}, then dying away over about {@code decay}. */
    static float flash(float age, float rise, float decay) {
        if (age < 0) return 0.0F;
        if (age < rise) return smooth(0.0F, rise, age);
        float k = (float) Math.exp(-(age - rise) / decay);
        return k < 0.01F ? 0.0F : k;
    }

    /** A texel's own glint: it flashes about once each {@code period} ticks (give or take {@code spread}), briefly. */
    static float glint(int key, int seed, float t, float period, float spread) {
        int h = mix(key * 0x27D4EB2F ^ seed);
        float p = period + spread * unit(h);
        float local = mod(t + p * unit(mix(h)), p);
        return local < 5.0F ? flash(local, 0.8F, 1.2F) : 0.0F;
    }

    static float smooth(float e0, float e1, float x) {
        float k = Math.min(1.0F, Math.max(0.0F, (x - e0) / (e1 - e0)));
        return k * k * (3.0F - 2.0F * k);
    }

    static float mod(float x, float m) {
        float r = x % m;
        return r < 0 ? r + m : r;
    }

    /** An angle brought within half a turn of 0. */
    static float angle(float a) {
        float r = mod(a + (float) Math.PI, 6.2831855F);
        return r - (float) Math.PI;
    }

    /** Smooth noise along a line, 0 to 1. */
    static float noise1(float x, int seed) {
        int i = (int) Math.floor(x);
        float f = x - i;
        float u = f * f * (3.0F - 2.0F * f);
        float a = unit(mix(seed * 0x632BE5AB + i * 0x9E3779B1)), b = unit(mix(seed * 0x632BE5AB + (i + 1) * 0x9E3779B1));
        return a + (b - a) * u;
    }

    /** Smooth noise over a plane, 0 to 1. */
    static float noise2(float x, float y, int seed) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float fx = x - i, fy = y - j;
        float ux = fx * fx * (3.0F - 2.0F * fx), uy = fy * fy * (3.0F - 2.0F * fy);
        float a = corner(i, j, seed), b = corner(i + 1, j, seed), c = corner(i, j + 1, seed), d = corner(i + 1, j + 1, seed);
        return (a + (b - a) * ux) * (1 - uy) + (c + (d - c) * ux) * uy;
    }

    private static float corner(int i, int j, int seed) { return unit(mix(i * 0x8DA6B343 ^ j * 0xD8163841 ^ seed * 0xCB1AB31F)); }

    static int mix(int x) {
        x ^= x >>> 16;
        x *= 0x7FEB352D;
        x ^= x >>> 15;
        x *= 0x846CA68B;
        x ^= x >>> 16;
        return x;
    }

    /** 0 to 1 (never 1) from a mixed number. */
    static float unit(int h) { return (h >>> 8) / 16777216.0F; }
}
