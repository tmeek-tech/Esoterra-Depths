package com.explorationremix.world.terrain;

import javax.annotation.Nullable;

/**
 * Where the pack's ordinary caves in the Upper Caves grow plants: lush caves, or the Frost Fern Grotto under cold
 * ground. A growth field over the world, above zero where a cave becomes a plant cave: broad patches and smaller ones
 * across the map (about a third of the caves), plus a band 25 to 65 blocks under the ground (its depth wanders) where
 * nine caves in ten grow plants, so a way down from the surface crosses a plant cave almost anywhere. Over all the
 * caves from 18 to 120 blocks down, about half are plant caves. A biome cell only grows plants when its top lies 18 or
 * more blocks under the lowest ground of its column ({@link #grows}), so no plant cave reaches the open ground, even
 * on a peak whose ground the column's estimate misses. None grows in or near Tectonic's underground rivers
 * ({@link #nearRiver}, 0.34.9): a river keeps the biome the pack gives it, as Tectonic made it.
 */
public final class PlantCaves {
    /** Plant caves start this far under the ground (the entrances hold the rock above). */
    public static final int MIN_DEPTH = 18;

    /**
     * No plant cave in a biome cell whose centre lies within this of a river's open space (Taran, 3 Dec 2026: "Can you
     * make Tectonic's rivers not lush caves?"). The game blurs the cells into each other: a block takes the biome of one
     * of the 8 cells round it, whose centre can lie up to 4 blocks off on each axis (6.93 in all), so no block of a river
     * is a plant cave, and the plant caves end a few blocks short of one.
     */
    public static final double RIVER_KEEP = 7;

    /**
     * Over this the growth field is at the heart of a plant cave. In the dry lands' painted rock only the hearts are green
     * (0.46.3): hidden gardens, one cave in five or six, where more than half of them were lush caves before.
     */
    public static final double HEART = 0.28;

    private final Perlin broadN, patchN, bandN;
    /** Tectonic's underground rivers, kept clear of plants; null to let them grow there too. */
    @Nullable private final RiverField rivers;

    public PlantCaves(long seed) { this(seed, null); }

    /** @param rivers Tectonic's underground rivers, where no plant cave grows ({@link #nearRiver}); null for none */
    public PlantCaves(long seed, @Nullable RiverField rivers) {
        long s = seed ^ 0x2545F4914F6CDD1DL;
        broadN = new Perlin(Hashing.mix(s, 1, 0, 0));
        patchN = new Perlin(Hashing.mix(s, 2, 0, 0));
        bandN = new Perlin(Hashing.mix(s, 3, 0, 0));
        this.rivers = rivers;
    }

    /** True where the plant caves keep off Tectonic's rivers. */
    public boolean keepsOffRivers() { return rivers != null; }

    /**
     * The biome cell centred at a block lies in or near one of Tectonic's underground rivers ({@link #RIVER_KEEP}), so it
     * is no plant cave, and none of the pack's lush caves either.
     */
    public boolean nearRiver(int x, int y, int z) {
        return rivers != null && y >= RiverField.Y_MIN - RiverField.REACH && y <= RiverField.Y_MAX + RiverField.REACH
                && rivers.dist(x, y, z) < RIVER_KEEP;
    }

    /**
     * The 4x4x4 biome cell centred at height {@code y} grows plants: its top block ({@code y + 1}) lies {@link #MIN_DEPTH}
     * or more under the lowest ground of its column, and the growth field, measured from the column's ground, is above
     * zero.
     */
    public boolean grows(int x, int y, int z, int ground, int low) {
        return low - (y + 1) >= MIN_DEPTH && growth(x, y, z, ground - y) > 0;
    }

    /** The biome cell centred at height {@code y} lies at the heart of a plant cave: as {@link #grows}, but over {@link #HEART}. */
    public boolean heart(int x, int y, int z, int ground, int low) {
        return low - (y + 1) >= MIN_DEPTH && growth(x, y, z, ground - y) > HEART;
    }

    /** The growth field at a block {@code depth} blocks under the ground: a plant cave where it is above zero. */
    public double growth(int x, int y, int z, int depth) {
        if (depth < MIN_DEPTH) return -1;
        double dc = 45 + 20 * bandN.noise2(x / 300.0 + 7, z / 300.0);
        double band = (depth - dc) / 22.0;
        return 0.6 * broadN.noise2(x / 220.0, z / 220.0) + 0.25 * patchN.noise2(x / 70.0, z / 70.0)
                + 0.5 * Math.exp(-band * band) - 0.15;
    }
}
