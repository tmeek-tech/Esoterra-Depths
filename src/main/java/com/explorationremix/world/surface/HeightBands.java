package com.explorationremix.world.surface;

import com.explorationremix.world.terrain.Perlin;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * The land's five height bands (biome overhaul, Phase 1), measured from the ground's real height above the sea: the pack's
 * ground under each column, as {@code SurfaceOracle} reads it from Tectonic's (or vanilla's) own noise, never the trees or
 * the water on it. A band sits lower where the climate is cold and higher where it is warm, as real tree lines do, and
 * each edge wanders up and down by a few blocks over a hundred or so, so it never follows a contour line.
 *
 * <p>The edges were measured on Tectonic 3.0.17's land (vertical scale 1.125, up to y 320 in Taran's config) on the test
 * seed 8675309 and Taran's snowy seed (see {@link #EDGES}); without Tectonic the same edges hold on vanilla's lower land,
 * which then reaches the montane band only on its mountains.
 */
public final class HeightBands {
    public enum Band implements StringRepresentable {
        /** Broadleaf woods, meadows and fens, from the sea up. */
        LOWLAND,
        /** Mixed woods and rockier ground. */
        FOOTHILLS,
        /** Conifers, cliffs and scree. */
        MONTANE,
        /** Grass, flowers, tarns and bare rock over the tree line. */
        ALPINE,
        /** Snow and ice. */
        SNOW;

        public static final Codec<Band> CODEC = StringRepresentable.fromEnum(Band::values);
        static final Band[] ALL = values();

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Where each band gives way to the next, in blocks above sea level, for a temperate climate (temperature parameter 0):
     * lowland to foothills, foothills to montane, montane to alpine, alpine to snow.
     *
     * <p>Measured 17 Dec 2026 with {@code /depths land census 4000 16} on Tectonic's land (seed 8675309 round 0 0 and the
     * snowy seed -7882295043318416185 round -224 -16, about 155,000 land columns): the plains, forests and taigas lie
     * mostly within 40 of the sea (their median 2 to 8, three in four under 17 to 51); the meadows' middle is 73 to 78,
     * the groves' and snowy slopes' 101 to 110, where the pack's own mountain forests stand; the peaks take over from
     * about 130 (jagged and frozen peaks' lowest quarter from 133 to 144) and reach 205 to 229. So montane is the groves'
     * and slopes' height, alpine starts where the peaks do, and snow covers their upper part. With these edges the test
     * seed's land is about 69% lowland, 17% foothills, 11% montane, 3% alpine and 1% snow, the snowy seed's 56%, 19%,
     * 16%, 6% and 3%.
     */
    public static final int[] EDGES = {40, 80, 130, 175};
    /**
     * Blocks the bands rise per unit of the climate's temperature parameter (-1 frozen to 1 hot), at most either way: the
     * snowy lands (about -0.5) have their bands 20 blocks lower, the savannas and jungles (about +0.35) 14 higher.
     */
    public static final double SHIFT = 40.0;
    /** How far an edge wanders above and below its height, in blocks. */
    public static final double JITTER = 14.0;
    /** The wandering's scale: about this many blocks from a high point of an edge to a low one. */
    public static final double JITTER_SCALE = 96.0;

    private final Perlin noise;

    public HeightBands(long seed) { this.noise = new Perlin(seed ^ 0x5EED_BA4D_0001L); }

    /**
     * The band a column lies in.
     *
     * @param above       the ground's height above sea level, in blocks (negative under the sea)
     * @param temperature the climate's temperature parameter there, about -1 (frozen) to 1 (hot)
     */
    public Band band(int x, int z, int above, double temperature) { return at(level(x, z, above, temperature)); }

    /**
     * A column's height on the bands' own scale: its height above the sea less the climate's shift and the edges'
     * wandering there, so that a band starts where this passes its edge in {@link #EDGES}.
     */
    public double level(int x, int z, int above, double temperature) { return above - shift(temperature) - jitter(x, z); }

    /** The band a height on that scale lies in. */
    public static Band at(double level) {
        for (int i = 0; i < EDGES.length; i++) if (level < EDGES[i]) return Band.ALL[i];
        return Band.SNOW;
    }

    /** How far the bands rise (or sink, when negative) for a climate's temperature. */
    public static double shift(double temperature) { return SHIFT * Math.max(-1.0, Math.min(1.0, temperature)); }

    /** How far the edges wander at a column, in blocks. */
    public double jitter(int x, int z) {
        return JITTER * Math.max(-1.0, Math.min(1.0, noise.fbm2(x / JITTER_SCALE, z / JITTER_SCALE, 2)));
    }

    /** The height above sea level where a band starts at a column, for a climate's temperature (its lower edge). */
    public double floorOf(Band b, int x, int z, double temperature) {
        if (b == Band.LOWLAND) return Double.NEGATIVE_INFINITY;
        return EDGES[b.ordinal() - 1] + shift(temperature) + jitter(x, z);
    }
}
