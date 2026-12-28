package com.explorationremix.world.terrain;

/**
 * Where the ways into the caves gather (0.48.1; Taran, 28 Dec 2026: "I think sinkholes are too common right now. It would also
 * feel better if most of the cave entrances were gathered together in hilly and mountainous regions."). Up to 0.48.0 a way in
 * opened wherever its own noise rose, so flat grassland held as many of them as the mountains, one to every 150 by 150
 * blocks or so whatever the land.
 *
 * <p>Now the shape of the land has the first say: how far its ground rises and falls within {@link #REACH} steps of a place
 * ({@link #hills}). In flat land hardly any way in is left; in the hills and mountains they come together in <b>cave country</b>, hillsides
 * some hundred blocks long with several openings in sight of each other, and between those there are a few.
 *
 * <p>The ground is asked for on a grid {@link #STEP} blocks wide, and worked out once for all threads, so it costs next to nothing.
 * A pure function of the seed and the ground.
 */
public final class CaveCountry {
    /** The grid the ground is looked at on, and how many of its steps round a place count. */
    static final int STEP = 32, REACH = 2;
    /** How far the ground rises and falls round a place where the hills begin, and where they are hills all through. */
    static final double FLAT = 30, HILLY = 62;
    /** How wide the stretches of cave country are, as the scale of their noise. */
    static final double SCALE = 170;
    /** How wide the lone spots are, as the scale of their noise, and how high that must rise: some six parts in a hundred of the land. */
    static final double LONE_SCALE = 75, LONE = 0.46;
    /** How strongly the ways in gather in hills away from any cave country. */
    static final double BETWEEN = 0.08;

    private final Overhead land;
    private final int sea;
    private final Perlin country, lone;
    private final SharedTable<Double> grounds = new SharedTable<>(14), reliefs = new SharedTable<>(13);

    public CaveCountry(long seed, Overhead land) {
        this.land = land;
        this.sea = land.seaLevel();
        this.country = UpperShapes.field(seed, 97);
        this.lone = UpperShapes.field(seed, 98);
    }

    private static long key(int i, int j) { return ((long) i << 32) ^ (j & 0xffffffffL); }

    /** The ground at a grid point, never under the sea: a coast is as high as it stands over the water. */
    private double ground(int i, int j) {
        long k = key(i, j);
        SharedTable.Slot<Double> s = grounds.find(k);
        if (s != null) return s.value();
        double g = Math.max(sea, land.level(i * STEP, j * STEP));
        grounds.put(k, g);
        return g;
    }

    /** How far the ground rises and falls round a grid point, in blocks. */
    private double relief(int i, int j) {
        long k = key(i, j);
        SharedTable.Slot<Double> s = reliefs.find(k);
        if (s != null) return s.value();
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (int a = -REACH; a <= REACH; a++)
            for (int b = -REACH; b <= REACH; b++) {
                double g = ground(i + a, j + b);
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
            }
        reliefs.put(k, hi - lo);
        return hi - lo;
    }

    /** How far the ground rises and falls within some 64 blocks of a column, in blocks. */
    public double relief(double x, double z) {
        double fx = x / STEP, fz = z / STEP;
        int i = (int) Math.floor(fx), j = (int) Math.floor(fz);
        fx -= i;
        fz -= j;
        return UpperShapes.lerp(fx, UpperShapes.lerp(fz, relief(i, j), relief(i, j + 1)), UpperShapes.lerp(fz, relief(i + 1, j), relief(i + 1, j + 1)));
    }

    /** 0..1: how hilly the land round a column is, 0 for a plain and 1 for steep hills and mountains. */
    public double hills(double x, double z) { return UpperShapes.smooth((relief(x, z) - FLAT) / (HILLY - FLAT)); }

    /** 0..1: how strongly the ways in gather at a column: 0 on a plain, {@link #BETWEEN} in any hills, 1 in cave country. */
    public double gathers(double x, double z) {
        double h = hills(x, z);
        if (h <= 0) return 0;
        return h * UpperShapes.lerp(UpperShapes.smooth((UpperShapes.K2 * country.noise2(x / SCALE, z / SCALE) - 0.36) / 0.18), BETWEEN, 1);
    }

    /**
     * 0..1: small spots, wherever in the land, where a way in may open though none gather there, so that flat woods keep one here
     * and there.
     */
    public double alone(double x, double z) { return UpperShapes.smooth((UpperShapes.K2 * lone.noise2(x / LONE_SCALE, z / LONE_SCALE) - LONE) / 0.1); }
}
