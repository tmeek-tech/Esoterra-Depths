package com.explorationremix.world.terrain;

import javax.annotation.Nullable;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Where the caves close under the wet lands lie (0.49.3, Taran: "make it so that caves near the surface in swamps and rivers
 * have their own look and dripping water"):
 * <ul>
 *     <li>under the swamps the Foxfire Hollows ({@link Kind#BOG}), from {@value #COVER} blocks under the ground down to some
 *     fifty under the water;</li>
 *     <li>under the rivers and their banks the river caves ({@link Kind#RIVER}), as far down.</li>
 * </ul>
 * A swamp's caves come before a river's where the two meet. Their edges stray by some blocks, along the land and in depth,
 * so no look ends in a line.
 *
 * <p>Since 0.51.3 neither has rock of its own any more (Taran: "Those are both bigger changes than what I was hoping for ...
 * Riverworn Caves should mostly look like the caves of the climate they're in"). The caves along a river are the climate's own
 * ({@code DeepBiomeResolver.riverside}), the Foxfire Hollows are Root Vaults with mud and peat by the water and foxfire for
 * light. What both have on top is still pools with shores ({@link CavePools}), water that drips, and what grows by it; this
 * class has the noises those go by.
 *
 * <p>A pure function of the seed and the surface: safe on any thread. What a 4x4 column needs is worked out once and kept. So
 * is what the last chunks made were before their pools, for those beside them ({@link #before}).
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
    private final Perlin edgeX, edgeZ, deepN, bankN, patchN, poolN, sideN, widthN, gardenN, hangN;
    private final AtomicReferenceArray<Col> cols = new AtomicReferenceArray<>(1 << BITS);

    /** What the rows of a chunk's blocks were that its pools have changed ({@link CavePools#fill}). */
    private record Made(long key, long[] rows) {}

    private static final int MADE_BITS = 11;
    private final AtomicReferenceArray<Made> made = new AtomicReferenceArray<>(1 << MADE_BITS);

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
        patchN = noise(9);
        poolN = noise(10);
        gardenN = noise(11);
        hangN = noise(12);
        sideN = noise(13);
        widthN = noise(14);
    }

    private Perlin noise(int i) { return new Perlin(Hashing.mix(seed, i, 0, 0)); }

    // ------------------------------------------------------------------------------------------------- where they lie

    /** The look of the caves at a block, by its 4x4 column. */
    public Kind at(int x, int y, int z) {
        Col c = column(x >> 2, z >> 2);
        return y >= c.low && y <= c.high ? c.kind : Kind.NONE;
    }

    /** Whether any of these caves lie within so many blocks of a place, along x or z or across. */
    public boolean near(int x, int y, int z, int reach) {
        int over = y - overhead.seaLevel();
        if (over > 8 || over < -DEEP - 2 * DEEP_STRAY) return false; // (without working out its columns)
        for (int i = 0; i < 9; i++) if (at(x + (i % 3 - 1) * reach, y, z + (i / 3 - 1) * reach) != Kind.NONE) return true;
        return false;
    }

    /**
     * The look of the Root Vaults ({@link Entrances#HALL} and the others) in these caves, from what it would be by the ground
     * alone: a root hall's under open or other ground too (0.51.3), as the pits' belongs to their pits.
     */
    public static int look(int byGround) { return byGround < 0 || byGround == Entrances.SINKHOLE || byGround == Entrances.HOLLOW ? Entrances.HALL : byGround; }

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

    private static long key(int x, int z) { return ((long) x << 32) ^ (z & 0xffffffffL); }

    private static int slot(long key, int bits) { return (int) ((key * 0x9E3779B97F4A7C15L) >>> (64 - bits)); }

    private Col column(int qx, int qz) {
        long key = key(qx, qz);
        int i = slot(key, BITS);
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

    // ------------------------------------------------------------------------------------- their pools and their shores

    /** Keeps what a chunk was before its pools were laid. */
    public void made(int chunkX, int chunkZ, long[] rows) {
        long key = key(chunkX, chunkZ);
        made.set(slot(key, MADE_BITS), new Made(key, rows));
    }

    /**
     * What a chunk was before its pools were laid, null if none have been since the world was loaded or that was some two
     * thousand chunks ago: then the chunk beside it goes by the rock as it lies, which may leave an odd shore between the two.
     */
    @Nullable
    public long[] before(int chunkX, int chunkZ) {
        long key = key(chunkX, chunkZ);
        Made m = made.get(slot(key, MADE_BITS));
        return m != null && m.key == key ? m.rows : null;
    }

    /** The farthest a pond reaches from its middle ({@link CavePools}). */
    static final int POND = 4;

    /** Which of the places near each other has a pond: the one where this is highest. It goes up and down about every dozen blocks. */
    public double pondRank(int x, int z) { return poolN.noise2(x / 6.5, z / 6.5) + 0.01 * Hashing.unit(Hashing.mix(seed, x, 21, z), 1); }

    /** Whether the pond with its middle at a place reaches to a block: an oval lying any way, with an uneven edge. */
    public boolean pondReaches(int midX, int midZ, int x, int z) {
        long h = Hashing.mix(seed, midX, 22, midZ);
        int dx = x - midX, dz = z - midZ;
        if (dx * dx + dz * dz > POND * POND) return false;
        double way = Math.PI * Hashing.unit(h, 1), c = Math.cos(way), s = Math.sin(way), along = c * dx + s * dz, over = (c * dz - s * dx) / (0.6 + 0.3 * Hashing.unit(h, 2));
        return Math.sqrt(along * along + over * over) < 3.2 + 1.2 * Hashing.unit(h, 3) + 1.8 * poolN.noise2(x / 3.7 + 40, z / 3.7);
    }

    /** The side a water's shore lies on, as an angle over the ground, which turns slowly. */
    public double shoreTurn(int x, int z) { return 2.6 * Math.PI * sideN.noise2(x / 75.0, z / 75.0); }

    /** How much of the way over to the wall across a bank along that side takes: about a quarter to three fifths. */
    public double shoreWidth(int x, int y, int z) { return 0.42 + 0.34 * widthN.noise3(x / 9.0, y / 9.0, z / 9.0); }

    /** How far from the water a shore's own ground reaches, 0 to 1. */
    public double shoreGround(int x, int y, int z) { return Math.max(0, Math.min(1, 0.55 + 1.5 * patchN.noise3(x / 7.0 + 30, y / 6.0, z / 7.0))); }

    /** A slow noise for what lies in patches on their floors, about -1 to 1 with most of it within half that. */
    public double patch(int x, int y, int z) { return UpperShapes.K3 * patchN.noise3(x / 8.5, y / 6.0, z / 8.5); }

    // ------------------------------------------------------------------------------------------ what lies and grows there

    /** Where the lights grow, foxfire on rock and wood and crowfoot on the water: over 0 in gardens some ten blocks across, up to about 0.6. */
    public double garden(int x, int y, int z) { return gardenN.noise3(x / 9.0, y / 9.0, z / 9.0) - 0.18; }

    /** Where things hang from the ceilings: over 0 in patches, up to about 0.7. */
    public double hanging(int x, int y, int z) { return hangN.noise3(x / 7.0, y / 20.0, z / 7.0) - 0.05; }
}
