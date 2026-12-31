package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * How sand lies on the land (0.50.8): in slopes that climb an eighth of a block at a time where the ground itself only knows whole blocks, and over
 * the badlands' bare rock in sheets, blown together in their hollows and along the foot of every ledge.
 *
 * <p>All of it is worked out from how high the land lay before anything was built or grew on it, and from the world's seed, so it runs on over the
 * chunks' edges whichever chunk is made first.
 */
final class BlownSand {
    /** So far off the next ledge is looked for: a slope up to one is this long at most, an eighth of a block a step. */
    static final int REACH = 8;

    /** The columns within reach of one, the nearest first: x, z, and how far off. */
    private static final int[] DX, DZ;
    private static final double[] FAR;

    static {
        List<int[]> all = new ArrayList<>();
        for (int x = -REACH; x <= REACH; x++)
            for (int z = -REACH; z <= REACH; z++)
                if (x * x + z * z > 0 && x * x + z * z <= REACH * REACH) all.add(new int[]{x, z});
        all.sort(Comparator.comparingInt(p -> p[0] * p[0] + p[1] * p[1]));
        DX = all.stream().mapToInt(p -> p[0]).toArray();
        DZ = all.stream().mapToInt(p -> p[1]).toArray();
        FAR = all.stream().mapToDouble(p -> Math.hypot(p[0], p[1])).toArray();
    }

    /** How fast a sheet closes and thickens, over which of its field's values it lies on level rock at all, and how thick it gets there, in blocks. */
    private static final double GAIN = 3, FROM = 0.15, MOST = 0.8;
    /** How much of the slope before a ledge a thin sheet fills, and how much more lies in a hollow and less on a crest for each block of them. */
    private static final double LEAN = 0.7, HOLLOW = 1.4, CREST = 1.6;

    final long seed;
    private final Perlin wide, fine;
    private final double windX, windZ;

    BlownSand(long seed) {
        this.seed = seed;
        wide = new Perlin(seed ^ 0x5A4DB10AL);
        fine = new Perlin(seed ^ 0x5A4DB10BL);
        double[] wind = new DuneField(seed).wind();
        windX = wind[0];
        windZ = wind[1];
    }

    /**
     * How much of a block sand fills that leans on the next ledge, 0 to almost 1: from nothing at the ledge below to all of it at the ledge above, or
     * over {@link #REACH} blocks where the one below is farther off than that.
     *
     * @param h how high the land lies, column by column, for {@link #REACH} columns round the one asked for
     */
    static double lean(int[][] h, int a, int b) {
        int here = h[a][b];
        double up = 0, down = 0;
        for (int k = 0; k < DX.length && (up == 0 || down == 0); k++) {
            int there = h[a + DX[k]][b + DZ[k]];
            if (up == 0 && there > here) up = FAR[k];
            else if (down == 0 && there < here) down = FAR[k];
        }
        if (up == 0) return 0;
        double length = down == 0 ? REACH : Math.min(REACH, up + down - 1);
        return Math.max(0, 1 - (up - 0.5) / length);
    }

    /**
     * How much higher than a column the land round it lies on the whole: over 0 in a hollow and at the foot of a cliff, under it on a crest or a brink.
     * A ledge of a single block counts for nothing, as the slope before it takes care of that.
     */
    static double hollow(int[][] h, int a, int b) {
        int here = h[a][b];
        double sum = 0, weights = 0;
        for (int k = 0; k < DX.length; k++) {
            double w = 1 - FAR[k] / (REACH + 1);
            sum += w * near(h[a + DX[k]][b + DZ[k]] - here);
            weights += w;
        }
        return sum / weights;
    }

    /** What a place so much higher or lower counts for: the first block nothing, and a cliff no more than four. */
    static double near(double higher) { return Math.signum(higher) * Math.max(0, Math.min(4, Math.abs(higher) - 1)); }

    /** Where a sheet would lie on level ground and how thick, less than nothing where the rock is swept bare: long tongues down the wind. */
    double sheet(int x, int z) {
        double u = x * windX + z * windZ, v = z * windX - x * windZ;
        double n = wide.fbm2(u / 88.0 + 11.3, v / 47.0 - 4.7, 2) + 0.14 * fine.noise2(u / 15.0, v / 9.0);
        return GAIN * (n - FROM);
    }

    /** So far from a city buried in red sand more of it lies on the land than anywhere else. Spires answers for its cities that far out and no farther. */
    static final int CITY = 90;

    /** How much more there is so many blocks outside such a city: all of it for the first thirty, then less and less. */
    static double round(double out) { return 3.2 * DuneField.smooth((CITY - out) / (CITY - 30.0)); }

    /** How deep the sand of a sheet lies on a column of bare rock, in blocks; nothing or less where there is none. */
    static double over(double sheet, double lean, double hollow) {
        // a closed sheet covers the ledges under it, a thin one only gathers at their feet
        double ledges = LEAN + (1 - LEAN) * DuneField.smooth(sheet / 0.4);
        return Math.min(MOST, sheet) + ledges * lean + (hollow > 0 ? HOLLOW : CREST) * hollow;
    }
}
