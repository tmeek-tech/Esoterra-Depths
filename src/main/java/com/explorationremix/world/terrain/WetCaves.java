package com.explorationremix.world.terrain;

import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * The caves close under the wet lands (0.49.3, Taran: "make it so that caves near the surface in swamps and rivers have
 * their own look and dripping water"), and the rock they show:
 * <ul>
 *     <li>under the swamps the Foxfire Hollows ({@link Kind#BOG}): dark peat lying in sagging beds over and between beds of
 *     blue-grey clay, from {@value #COVER} blocks under the ground down to some fifty under the water;</li>
 *     <li>under the rivers and their banks the Riverworn Caves ({@link Kind#RIVER}): marble in blue-greys and white, its
 *     bands swirled as if the water had stirred them, as far down.</li>
 * </ul>
 * A swamp's caves come before a river's where the two meet. Their edges stray by some blocks, along the land and in depth,
 * so no look ends in a line.
 *
 * <p>Only what shows is made of these rocks ({@code WetCaveRockFeature}): the rock behind stays the pack's, with the ores in
 * it.
 *
 * <p>A pure function of the seed and the surface: safe on any thread. What a 4x4 column needs is worked out once and kept.
 */
public final class WetCaves {
    public enum Kind { NONE, BOG, RIVER }

    /** The rock left to the land's own caves between them and the lowest ground over them. */
    public static final int COVER = 6;
    /** How far from a river's water its caves reach under the banks, give or take {@value #BANK_STRAY}. */
    static final double BANK = 18, BANK_STRAY = 9;
    /** How far under the sea's level both end, give or take {@value #DEEP_STRAY}. */
    static final int DEEP = 48;
    static final double DEEP_STRAY = 8;
    /** How far a swamp's edge strays from the land's over it. */
    static final double EDGE_STRAY = 7;
    /** The 4x4 columns looked through round one for a river's water, each way. */
    private static final int REACH = (int) Math.ceil((BANK + BANK_STRAY) / 4);
    private static final int BITS = 14;

    private final long seed;
    private final Overhead overhead;
    private final boolean bogs, rivers;
    private final Perlin edgeX, edgeZ, deepN, bankN, fold, swirlX, swirlY, ripple, patchN, poolN, gardenN, hangN;
    private final AtomicReferenceArray<Col> cols = new AtomicReferenceArray<>(1 << BITS);

    /** One 4x4 column: which look its caves have, and the rows it reaches from and to. */
    private record Col(long key, Kind kind, int low, int high) {}

    /** @param bogs whether the caves under swamps take their look, {@code rivers} likewise for those along rivers */
    public WetCaves(long worldSeed, Overhead overhead, boolean bogs, boolean rivers) {
        this.seed = worldSeed ^ 0x5765744361766573L;
        this.overhead = overhead;
        this.bogs = bogs;
        this.rivers = rivers;
        edgeX = noise(1);
        edgeZ = noise(2);
        deepN = noise(3);
        bankN = noise(4);
        fold = noise(5);
        swirlX = noise(6);
        swirlY = noise(7);
        ripple = noise(8);
        patchN = noise(9);
        poolN = noise(10);
        gardenN = noise(11);
        hangN = noise(12);
        for (int i = 0; i < 2; i++) TONES[i] = evened(new Perlin(Hashing.mix(seed, 20 + i, 0, 0)), i == 0 ? 15 : 12);
    }

    private Perlin noise(int i) { return new Perlin(Hashing.mix(seed, i, 0, 0)); }

    // ------------------------------------------------------------------------------------------------- where they lie

    /** The look of the caves at a block, by its 4x4 column. */
    public Kind at(int x, int y, int z) {
        Col c = column(x >> 2, z >> 2);
        return y >= c.low && y <= c.high ? c.kind : Kind.NONE;
    }

    /** The rows the looks reach over a chunk, as {from, to}; from over to where it has none. */
    public int[] span(int chunkX, int chunkZ) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int i = 0; i < 16; i++) {
            Col c = column((chunkX << 2) + (i & 3), (chunkZ << 2) + (i >> 2));
            if (c.kind == Kind.NONE) continue;
            low = Math.min(low, c.low);
            high = Math.max(high, c.high);
        }
        return new int[]{low, high};
    }

    private Col column(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        int i = (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - BITS));
        Col c = cols.get(i);
        if (c != null && c.key == key) return c;
        c = compute(qx, qz, key);
        cols.set(i, c);
        return c;
    }

    private Col compute(int qx, int qz, long key) {
        int x = qx * 4 + 2, z = qz * 4 + 2;
        Kind kind = Kind.NONE;
        if (bogs) {
            int sx = x + (int) Math.round(EDGE_STRAY * edgeX.noise2(x / 19.0, z / 19.0)), sz = z + (int) Math.round(EDGE_STRAY * edgeZ.noise2(x / 19.0, z / 19.0));
            if (overhead.boggy(sx, sz)) kind = Kind.BOG;
        }
        if (kind == Kind.NONE && rivers) {
            double reach = BANK + BANK_STRAY * Math.max(-1, Math.min(1, 1.5 * bankN.noise2(x / 27.0, z / 27.0)));
            if (riverWithin(x, z, reach)) kind = Kind.RIVER;
        }
        if (kind == Kind.NONE) return new Col(key, kind, 1, 0);
        int sea = overhead.seaLevel();
        double deep = deepN.noise2(x / 43.0, z / 43.0);
        int high = Math.min(overhead.low(x, z) - COVER, sea + (kind == Kind.BOG ? 0 : 4) + (int) Math.round(4 * deepN.noise2(x / 21.0 + 70, z / 21.0)));
        return new Col(key, kind, sea - DEEP + (int) Math.round(DEEP_STRAY * deep), high);
    }

    /** Whether a river's water (not the sea's) lies within so many blocks of a column, measured between the 4x4 columns. */
    private boolean riverWithin(int x, int z, double reach) {
        double r2 = reach * reach;
        for (int ring = 0; ring <= REACH; ring++) {
            if (4 * ring > reach) return false;
            for (int i = -ring; i <= ring; i++) {
                if (river(x, z, i, -ring, r2) || river(x, z, i, ring, r2) || river(x, z, -ring, i, r2) || river(x, z, ring, i, r2)) return true;
            }
        }
        return false;
    }

    private boolean river(int x, int z, int cx, int cz, double r2) {
        if (16 * (cx * cx + cz * cz) > r2) return false;
        Overhead.Surface s = overhead.at(x + 4 * cx, z + 4 * cz);
        return s.wet() && !s.sea();
    }

    // -------------------------------------------------------------------------------------------- the rock they show

    /** The bogs' beds from the oldest to the youngest: clay, the mud on it, peat; and the rivers' marble from white to dark. */
    private static final Rock[] BOG = ramp(new Rock[]{Rock.CLAY, Rock.MUD, Rock.PEAT}, 27, 7, 66);
    private static final Rock[] MARBLE = ramp(new Rock[]{Rock.CALCITE, Rock.PALE_RIVER_MARBLE, Rock.RIVER_MARBLE, Rock.DARK_RIVER_MARBLE}, 17, 28, 28, 27);
    private static final int TONE_FROM = -160, TONE_TO = 260, TONE_STEPS = 4, EVEN = 22;
    private final float[][] TONES = new float[2][];

    private static Rock[] ramp(Rock[] rocks, int... shares) {
        Rock[] r = new Rock[Arrays.stream(shares).sum()];
        int n = 0;
        for (int i = 0; i < rocks.length; i++) for (int k = 0; k < shares[i]; k++) r[n++] = rocks[i];
        return r;
    }

    /**
     * The tone of a stack of beds by depth, uneven, and evened out as {@link PaintedRock}'s are: any stretch of it as thick as
     * a cave is high holds about the whole range.
     */
    private static float[] evened(Perlin n, double run) {
        float[] raw = new float[(TONE_TO - TONE_FROM) * TONE_STEPS], out = new float[raw.length];
        for (int i = 0; i < raw.length; i++) {
            double h = TONE_FROM + i / (double) TONE_STEPS;
            raw[i] = (float) Math.sin(2 * Math.PI * (h / run + 0.9 * n.noise2(h / 29.0, 0) + 0.3 * n.noise2(h / 8.0 + 70, 3)));
        }
        for (int i = 0; i < raw.length; i++) {
            int from = Math.max(0, i - EVEN * TONE_STEPS), to = Math.min(raw.length, i + EVEN * TONE_STEPS + 1), under = 0;
            for (int j = from; j < to; j++) if (raw[j] < raw[i]) under++;
            out[i] = under / (float) (to - from);
        }
        return out;
    }

    /** The bed at a block, wherever it lies. */
    public Rock bed(Kind kind, int x, int y, int z) {
        double h = y + 7 * fold.noise2(x / 95.0, z / 95.0), hair = (Hashing.unit(Hashing.mix(seed ^ 77, x, y, z)) - 0.5) * 0.03;
        Rock[] ramp;
        float[] tone;
        if (kind == Kind.BOG) {
            // peat sags where it lies thick: long soft waves, and a little unevenness
            h += 3.2 * swirlY.noise3(x / 31.0, y / 45.0, z / 31.0) + 1.1 * ripple.noise3(x / 8.0, y / 11.0, z / 8.0);
            ramp = BOG;
            tone = TONES[0];
        } else {
            // the marble was stirred: its bands are pushed about sideways too, so they turn over and end in hooks
            double sx = 13 * swirlX.noise3(x / 26.0, y / 17.0, z / 26.0);
            h += 9 * swirlY.noise3((x + sx) / 24.0, y / 19.0, (z - sx) / 24.0) + 1.6 * ripple.noise3(x / 7.0, y / 7.0, z / 7.0);
            ramp = MARBLE;
            tone = TONES[1];
        }
        int i = Math.max(0, Math.min(tone.length - 1, (int) ((h - TONE_FROM) * TONE_STEPS)));
        return ramp[Math.max(0, Math.min(ramp.length - 1, (int) ((tone[i] + hair) * ramp.length)))];
    }

    /** A slow noise for what lies in patches on their floors, about -1 to 1 with most of it within half that. */
    public double patch(int x, int y, int z) { return UpperShapes.K3 * patchN.noise3(x / 8.5, y / 6.0, z / 8.5); }

    /**
     * The rock that shows at a block of a cave's floor, walls or ceiling.
     *
     * @param floor how many rows of rock lie over it up to the open space over the floor, plus one: 1 at the floor's top
     * @param level whether rock lies under it and beside it, so that what falls may lie there: no ledge, step or ceiling
     * @param wet   whether the open space over the floor is water
     */
    public Rock skin(Kind kind, int x, int y, int z, int floor, boolean level, boolean wet) {
        Rock bed = bed(kind, x, y, z);
        if (floor > 2) return bed;
        double n = patch(x, y, z);
        if (kind == Kind.BOG) {
            // what has washed down lies in the pools; over the water the peat of the floor is mud where feet would sink
            if (wet) return n > 0.18 ? Rock.CLAY : Rock.MUD;
            if (floor == 1 && n > 0.24) return Rock.MOSS;
            return n > -0.1 ? Rock.MUD : bed;
        }
        // bars of gravel and sand along the water, the rest swept bare
        if (!level) return bed;
        if (wet) return n > 0.3 ? Rock.CLAY : n > -0.16 ? Rock.SAND : Rock.GRAVEL;
        return n > 0.33 ? Rock.GRAVEL : n > 0.16 ? Rock.SAND : bed;
    }

    // ------------------------------------------------------------------------------------------ what lies and grows there

    /** How deep the water stands in a floor whose top is this block, if the rock round it holds it: 0 for dry, to 3. */
    public int pool(Kind kind, int x, int y, int z) {
        double n = poolN.noise3(x / 13.0, y / 6.0, z / 13.0) + (kind == Kind.BOG ? 0.05 : 0.1);
        return n < 0 ? 0 : n < 0.24 ? 1 : n < 0.42 ? 2 : 3;
    }

    /** Where the lights grow, foxfire on the peat and crowfoot on the water: over 0 in gardens some ten blocks across, up to about 0.6. */
    public double garden(int x, int y, int z) { return gardenN.noise3(x / 9.0, y / 9.0, z / 9.0) - 0.18; }

    /** Where things hang and run down from the ceilings: over 0 in patches, drawn out from top to bottom, up to about 0.7. */
    public double hanging(int x, int y, int z) { return hangN.noise3(x / 7.0, y / 20.0, z / 7.0) - 0.05; }
}
