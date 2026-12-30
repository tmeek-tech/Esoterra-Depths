package com.explorationremix.world.density;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.NoiseChunk;
import it.unimi.dsi.fastutil.objects.ObjectLists;

import javax.annotation.Nullable;
import java.util.Arrays;

/**
 * What structures do to a chunk's ground where buildings stand in the land (0.49.4, {@code world.structure.BuildingLand}): what the game does for
 * its other structures, and for the ground round those buildings a table with where it ends at each column.
 */
public final class GroundBeard extends Beardifier {
    /** More than any density, so that a block is rock, or is not, whatever else is there. */
    private static final double SURE = 1000;
    /** How deep under ground that was cut into the land's own soil goes, and its biome, in blocks. */
    private static final int SOIL = 6, SKIN = 8;
    /** From how deep a cut on the biome under it matters. */
    private static final int DEEP = 4;

    private final Beardifier others;
    private final int x0, z0;
    /** For each column where the land's own ground ends, where it ends now, from where up to there all is rock, up to where over it all is open, and up to where that is dry. */
    private final int[] land = new int[256], top = new int[256], rock = new int[256], open = new int[256], dry = new int[256];
    private int rockTo = Integer.MIN_VALUE, openFrom = Integer.MAX_VALUE, openTo = Integer.MIN_VALUE;

    /** @param others what the game does for its other structures */
    public GroundBeard(Beardifier others, int x0, int z0) {
        super(ObjectLists.<Rigid>emptyList().iterator(), ObjectLists.<net.minecraft.world.level.levelgen.structure.pools.JigsawJunction>emptyList().iterator());
        this.others = others;
        this.x0 = x0;
        this.z0 = z0;
        // (nothing at a column that is never set)
        Arrays.fill(rock, Integer.MAX_VALUE);
        Arrays.fill(open, Integer.MIN_VALUE);
        Arrays.fill(dry, Integer.MIN_VALUE);
        Arrays.fill(top, Integer.MIN_VALUE);
        Arrays.fill(land, Integer.MIN_VALUE);
    }

    /** The table of a chunk's noise, null where no building stands in the land near it. */
    @Nullable
    public static GroundBeard of(@Nullable NoiseChunk noise) {
        return noise instanceof CellSpans.Noise n && n.er$beard() instanceof GroundBeard g ? g : null;
    }

    /**
     * A column of the chunk: the first free height over the land's own ground, and over the ground now; all is rock from {@code rock} up to there, and
     * open from there up to {@code open}.
     *
     * @param sea the first height over the sea's water: what was cut out of land that stands over it is dry, a sea bed stays under water
     */
    public void set(int x, int z, int land, int top, int rock, int open, int sea) {
        int k = at(x, z);
        this.land[k] = land;
        this.top[k] = top;
        this.rock[k] = rock;
        this.open[k] = open;
        dry[k] = land >= sea ? open : Integer.MIN_VALUE;
        rockTo = Math.max(rockTo, top);
        if (open <= top) return;
        openFrom = Math.min(openFrom, top);
        openTo = Math.max(openTo, open);
    }

    private int at(int x, int z) { return x - x0 << 4 | z - z0; }

    private boolean holds(int x, int z) { return x >= x0 && x < x0 + 16 && z >= z0 && z < z0 + 16; }

    @Override
    public double compute(DensityFunction.FunctionContext c) {
        double d = others.compute(c);
        int x = c.blockX(), y = c.blockY(), z = c.blockZ();
        if (!holds(x, z)) return d;
        int k = at(x, z);
        if (y < top[k]) return y >= rock[k] ? d + SURE : d;
        return y < open[k] ? d - SURE : d;
    }

    /** What the game does for its other structures. */
    Beardifier others() { return others; }

    /** The first height over all the ground this adds. */
    int rockTo() { return rockTo; }

    /** The rows this takes rock out of, from the first to the last; the wrong way round where it takes none. */
    int openFrom() { return openFrom; }
    int openTo() { return openTo - 1; }

    /** Whether a block was the land's and is open now: air, whatever water the rock held. */
    public boolean cleared(int x, int y, int z) {
        if (!holds(x, z)) return false;
        int k = at(x, z);
        return y >= top[k] && y < dry[k];
    }

    /** How far down the land's own soil goes at a column that was cut into, {@link Integer#MAX_VALUE} elsewhere. */
    public int soilTo(int x, int z) {
        int k = holds(x, z) ? at(x, z) : -1;
        return k < 0 || top[k] >= land[k] ? Integer.MAX_VALUE : top[k] - SOIL;
    }

    /** For each of the chunk's 4 by 4 biome cells how far down the land's own biome holds, once asked. */
    @Nullable
    private int[] skin;

    /** Whether a block lies in the open over a deep cut or close under its ground: there the land's own biome holds, not that of a cave which ran there. */
    public boolean landHolds(int x, int y, int z) {
        if (!holds(x, z)) return false;
        int[] s = skin;
        if (s == null) {
            s = new int[16];
            Arrays.fill(s, Integer.MAX_VALUE);
            // (the game reads a block's biome from up to a cell off)
            for (int k = 0; k < 256; k++) if (land[k] - top[k] >= DEEP && top[k] != Integer.MIN_VALUE)
                for (int i = Math.max(0, (k >> 6) - 1); i <= Math.min(3, (k >> 6) + 1); i++)
                    for (int j = Math.max(0, (k >> 2 & 3) - 1); j <= Math.min(3, (k >> 2 & 3) + 1); j++) s[i << 2 | j] = Math.min(s[i << 2 | j], top[k] - SKIN);
            skin = s;
        }
        return y >= s[(x - x0 >> 2) << 2 | z - z0 >> 2];
    }
}
