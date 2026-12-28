package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Overhead.Paint;

import java.util.Arrays;

/**
 * The rock under the dry lands (0.46.3): under deserts, badlands and the lands beside them ({@link Overhead#paint}) the
 * whole body of it lies in layers of colour, as the walls of a slot canyon show them. Cream sandstone and white clay
 * with ochre and orange seams under the sand; white, orange, red and pink with a thread of light blue under the
 * badlands. Every cave cut into it, the pack's own and the oasis hollows alike, shows the same layers running through
 * from wall to wall.
 *
 * <p>The layers are sheets of one tone that rises and falls along their depth, unevenly, so that no two are the same
 * thickness and none repeats at a fixed distance. The sheets sag and swell over a few hundred blocks, swirl over some
 * fifty, and ripple a little over a dozen; they are never level for long, and never a stripe at one height.
 *
 * <p>The painted body ends where the dry land does, along an edge that strays some blocks either way, and below at a
 * wavy contact with the deepslate, about {@value #CONTACT} blocks over the pack's old floor: the caves under it belong
 * to the dark rock ({@link LandCaves}).
 *
 * <p>A pure function of the seed and the surface: safe on any thread. What a column needs is worked out once and kept
 * per thread.
 */
public final class PaintedRock {
    /** The contact with the deepslate lies this far over the pack's old floor, give or take {@value #CONTACT_SWING}. */
    static final int CONTACT = 39;
    static final double CONTACT_SWING = 9.5;
    /** How far the painted body's edge strays from the land's, at most. */
    static final int STRAY = 9;
    /** One run of the layers' tone, from the palest rock through the colours and back, in blocks of depth. */
    private static final double RUN = 18;
    /** How strongly the layers sag, swell and swirl. */
    private static final double SWAY = 1.8;
    /** How far up and down a depth's tone is weighed against the others', in blocks. */
    private static final int EVEN = 24;

    /** The layers' rocks from the palest to the most coloured, each with its share of the tone. */
    private static final Rock[] RED = ramp(new Rock[]{Rock.SMOOTH_SANDSTONE, Rock.WHITE_TERRACOTTA, Rock.TERRACOTTA, Rock.ORANGE_TERRACOTTA,
            Rock.SMOOTH_RED_SANDSTONE, Rock.PINK_TERRACOTTA, Rock.MAGENTA_TERRACOTTA, Rock.LIGHT_BLUE_TERRACOTTA}, 14, 30, 7, 13, 9, 13, 7, 4);
    /**
     * The dark rock's under them, in the caverns of the glowworms: deepslate with seams of tuff and smooth basalt, all of
     * them dark, so that the walls show their layers in a light held close and leave the ceiling to its stars.
     */
    private static final Rock[] DARK = ramp(new Rock[]{Rock.DEEPSLATE, Rock.TUFF, Rock.DEEPSLATE, Rock.SMOOTH_BASALT}, 40, 20, 28, 12);
    private static final Rock[] SAND = ramp(new Rock[]{Rock.SMOOTH_SANDSTONE, Rock.SANDSTONE, Rock.WHITE_TERRACOTTA, Rock.OCHRUM,
            Rock.ORANGE_TERRACOTTA, Rock.TERRACOTTA, Rock.PINK_TERRACOTTA, Rock.LIGHT_BLUE_TERRACOTTA}, 30, 6, 18, 12, 8, 6, 4, 4);

    private final Overhead overhead;
    private final int packFloor;
    private final long seed;
    private final Perlin fold, swirl, ripple, strayX, strayZ, contactN;
    /** The tone by depth along the layers, in eighths of a block from {@link #TONE_LO}. */
    private static final int TONE_LO = -160, TONE_HI = 420, TONE_STEPS = 8;
    private final float[] tone = new float[(TONE_HI - TONE_LO) * TONE_STEPS];
    /** The swirl is read every {@value #SWIRL_STEP} rows and the ripple every {@value #RIPPLE_STEP}, straight between. */
    private static final int SWIRL_STEP = 8, RIPPLE_STEP = 4;

    /** One column: its fold, its paint (its own, and whether another land lies near enough to stray in), its contact. */
    private static final class Col {
        int x, z, contact;
        boolean valid, edge;
        Paint paint;
        double fold;
        int swirlRow = Integer.MIN_VALUE, rippleRow = Integer.MIN_VALUE;
        double swirl0, swirl1, ripple0, ripple1;
    }

    private final ThreadLocal<Col[]> cols = ThreadLocal.withInitial(() -> {
        Col[] a = new Col[1024];
        for (int i = 0; i < a.length; i++) a[i] = new Col();
        return a;
    });

    public PaintedRock(long worldSeed, int packFloor, Overhead overhead) {
        this.overhead = overhead;
        this.packFloor = packFloor;
        this.seed = worldSeed ^ 0x5061696E74656452L;
        fold = new Perlin(Hashing.mix(seed, 1, 0, 0));
        swirl = new Perlin(Hashing.mix(seed, 2, 0, 0));
        ripple = new Perlin(Hashing.mix(seed, 3, 0, 0));
        strayX = new Perlin(Hashing.mix(seed, 5, 0, 0));
        strayZ = new Perlin(Hashing.mix(seed, 6, 0, 0));
        contactN = new Perlin(Hashing.mix(seed, 7, 0, 0));
        Perlin toneN = new Perlin(Hashing.mix(seed, 4, 0, 0));
        float[] raw = new float[tone.length];
        for (int i = 0; i < raw.length; i++) {
            double h = TONE_LO + i / (double) TONE_STEPS;
            double turn = h / RUN + 1.1 * toneN.noise2(h / 31.0, 0) + 0.35 * toneN.noise2(h / 9.0 + 70, 3);
            raw[i] = (float) Math.sin(2 * Math.PI * turn);
        }
        // The noise alone would leave the caves of one world in ten all but colourless, their depths in one thick pale bed.
        // So a depth's tone goes by its rank among the depths round it: every stretch of rock holds its share of each colour.
        for (int i = 0; i < raw.length; i++) {
            int from = Math.max(0, i - EVEN * TONE_STEPS), to = Math.min(raw.length, i + EVEN * TONE_STEPS + 1), under = 0;
            for (int j = from; j < to; j++) if (raw[j] < raw[i]) under++;
            double up = Math.sin(Math.PI / 2 * under / (to - from));
            tone[i] = (float) (up * up);
        }
    }

    private static Rock[] ramp(Rock[] rocks, int... shares) {
        Rock[] r = new Rock[Arrays.stream(shares).sum()];
        int n = 0;
        for (int i = 0; i < rocks.length; i++) for (int k = 0; k < shares[i]; k++) r[n++] = rocks[i];
        return r;
    }

    /** The row of the contact in a column, in any land: painted rock from here up, the dark rock's caves below. */
    public int contact(int x, int z) { return column(x, z).contact; }

    /** The paint of the land over a column, whatever strays into it from beside it. */
    public Paint land(int x, int z) { return column(x, z).paint; }

    /** The paint the rock at a block takes, {@link Paint#NONE} outside the painted lands and under the contact. */
    public Paint paint(int x, int y, int z) { return paint(column(x, z), x, y, z); }

    /** The rock of the layer at a block, or null where the rock is not painted. */
    public Rock at(int x, int y, int z) {
        Col c = column(x, z);
        Paint p = paint(c, x, y, z);
        return p == Paint.NONE ? null : layer(p == Paint.RED ? RED : SAND, tone(c, x, y, z));
    }

    /**
     * The rock at a block where a blob of ochrum lies in the layers ({@link HostRock}, under deserts): ochrum but for the
     * palest seams, so a blob reads as a mass of ochre with the layers still running through it.
     */
    public Rock ochre(int x, int y, int z) {
        return tone(column(x, z), x, y, z) < 0.09 ? Rock.SMOOTH_SANDSTONE : Rock.OCHRUM;
    }

    /** The layer at a block in the dark rock's own tones, wherever it lies: the same sheets, in deepslate and tuff. */
    public Rock dark(int x, int y, int z) { return layer(DARK, tone(column(x, z), x, y, z)); }

    private Paint paint(Col c, int x, int y, int z) {
        if (c.paint == Paint.NONE && !c.edge) return Paint.NONE;
        // a block or so of raggedness on the contact, besides its waves
        if (y < c.contact || y == c.contact && (Hashing.mix(seed, x, y, z) & 1) == 0) return Paint.NONE;
        if (!c.edge) return c.paint;
        int dx = (int) Math.round(STRAY * strayX.noise3(x / 23.0, y / 17.0, z / 23.0));
        int dz = (int) Math.round(STRAY * strayZ.noise3(x / 23.0, y / 17.0, z / 23.0));
        return overhead.paint(x + dx, z + dz);
    }

    private static Rock layer(Rock[] ramp, double tone) {
        return ramp[Math.max(0, Math.min(ramp.length - 1, (int) (tone * ramp.length)))];
    }

    /** The tone of the layer at a block, 0 for the palest and 1 for the most coloured, with a hair of raggedness. */
    private double tone(Col c, int x, int y, int z) {
        int sr = Math.floorDiv(y, SWIRL_STEP);
        if (sr != c.swirlRow) {
            c.swirlRow = sr;
            c.swirl0 = swirl.noise3(x / 52.0, sr * SWIRL_STEP / 70.0, z / 52.0);
            c.swirl1 = swirl.noise3(x / 52.0, (sr + 1) * SWIRL_STEP / 70.0, z / 52.0);
        }
        int rr = Math.floorDiv(y, RIPPLE_STEP);
        if (rr != c.rippleRow) {
            c.rippleRow = rr;
            c.ripple0 = ripple.noise3(x / 14.0, rr * RIPPLE_STEP / 26.0, z / 14.0);
            c.ripple1 = ripple.noise3(x / 14.0, (rr + 1) * RIPPLE_STEP / 26.0, z / 14.0);
        }
        double s = c.swirl0 + (c.swirl1 - c.swirl0) * (y - sr * SWIRL_STEP) / SWIRL_STEP;
        double r = c.ripple0 + (c.ripple1 - c.ripple0) * (y - rr * RIPPLE_STEP) / RIPPLE_STEP;
        double h = y + c.fold + 4.5 * SWAY * s + 1.1 * r;
        int i = Math.max(0, Math.min(tone.length - 1, (int) ((h - TONE_LO) * TONE_STEPS)));
        return tone[i] + (Hashing.unit(Hashing.mix(seed ^ 77, x, y, z)) - 0.5) * 0.02;
    }

    private Col column(int x, int z) {
        Col[] a = cols.get();
        Col c = a[((x & 31) << 5) | (z & 31)];
        if (c.valid && c.x == x && c.z == z) return c;
        c.x = x;
        c.z = z;
        c.valid = true;
        c.swirlRow = Integer.MIN_VALUE;
        c.rippleRow = Integer.MIN_VALUE;
        c.fold = 9 * SWAY * fold.noise2(x / 170.0, z / 170.0);
        c.contact = packFloor + CONTACT + (int) Math.round(7 * contactN.noise2(x / 130.0, z / 130.0) + 2.5 * contactN.noise2(x / 31.0 + 50, z / 31.0));
        c.paint = overhead.paint(x, z);
        c.edge = false;
        for (int i = 0; i < 8 && !c.edge; i++) c.edge = overhead.paint(x + RING_X[i], z + RING_Z[i]) != c.paint;
        return c;
    }

    /** Round a column as far as its edge may stray. */
    private static final int[] RING_X = {STRAY, -STRAY, 0, 0, 7, 7, -7, -7}, RING_Z = {0, 0, STRAY, -STRAY, 7, -7, 7, -7};
}
