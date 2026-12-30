package com.explorationremix.world.density;

import com.explorationremix.mixin.accessor.BeardifierAccessor;
import com.explorationremix.mixin.accessor.NoiseInterpolatorAccessor;
import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.util.CubicSpline;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;

/**
 * Finds the cells of a chunk (4 by 8 by 4 blocks) that are nothing but open sky or nothing but rock, so that the fill can
 * pass over the one and need not work the other out (0.45.7). The game works a chunk out block by block up to the top of
 * the world: over half of the rows from the pack's floor up lie over the ground, and most below it hold no cave, yet
 * each block costs the whole of the terrain noise, and each block of air a search of twelve water tables.
 *
 * <p>What a cell holds is told from the corners the game would interpolate it from: from them follow a highest and a
 * lowest density for the whole cell. If it can't rise over 0, and the cell lies over the chunk's skyline, where whatever
 * is not rock is air ({@link Fluids}), it is sky. If it can't fall to 0, it is rock: over the pack's floor nothing asks
 * how dense. So the blocks are the ones the game would find.
 */
public final class CellSpans {
    /** Off only while {@code /depths samechunks} makes chunks the game's own way to compare with. */
    public static volatile boolean enabled = true;

    /** What decides a chunk's fluids. */
    public interface Fluids {
        /** The height from which every block of the chunk that is not rock is air, or {@link #NOWHERE} if not known. */
        int er$skyline();

        /** The height from which only whether a block is rock counts, not how dense, or {@link #NOWHERE} if not known. */
        int er$plainRock();
    }

    /** A chunk's noise. */
    public interface Noise {
        /** How many blocks across it reaches: a column asked about on its own is no chunk. */
        int er$width();

        /** What structures do to its ground. */
        DensityFunctions.BeardifierOrMarker er$beard();
    }

    /** What a cell holds. */
    public enum Kind { SKY, ROCK, EITHER }

    public static final int NOWHERE = Integer.MAX_VALUE;
    /** Far more than the rounding between a bound worked out here and the game's own sums. */
    private static final double ROUNDING = 1e-9;

    private final DensityFunction density;
    private final int sky, rock, minCell, cellHeight;
    /** The rows structures may add rock in, or take it from. */
    private int feetTo = Integer.MIN_VALUE, reachFrom = Integer.MAX_VALUE, reachTo = Integer.MIN_VALUE;
    /** The cell being looked at: its place in the game's tables, and its lowest and highest block. */
    private int cellY, cellZ, low, high;

    /**
     * @param density    the chunk's density, without what structures add
     * @param beardifier what they add
     * @param minCell    the lowest cell's height, in cells
     * @param cellHeight a cell's height, in blocks
     */
    public CellSpans(DensityFunction density, DensityFunctions.BeardifierOrMarker beardifier, Fluids fluids, int minCell, int cellHeight) {
        this.density = density;
        this.minCell = minCell;
        this.cellHeight = cellHeight;
        boolean known = beardifier == DensityFunctions.BeardifierMarker.INSTANCE;
        if (beardifier instanceof GroundBeard g) {
            feetTo = g.rockTo();
            reachFrom = g.openFrom();
            reachTo = g.openTo();
            beardifier = g.others();
        }
        if (beardifier.getClass() == Beardifier.class) {
            structures((BeardifierAccessor) beardifier);
            known = true;
        }
        this.sky = known ? Math.max(fluids.er$skyline(), feetTo) : NOWHERE;
        this.rock = known ? fluids.er$plainRock() : NOWHERE;
    }

    /** What the cell holds. Its corners must be worked out: the slices on both sides of it filled. */
    public Kind kind(int y, int z) {
        low = (y + minCell) * cellHeight;
        high = low + cellHeight - 1;
        cellY = y;
        cellZ = z;
        if (low >= sky && most(density) <= -ROUNDING) return Kind.SKY;
        if (low >= rock && (low > reachTo || high < reachFrom) && least(density) >= ROUNDING) return Kind.ROCK;
        return Kind.EITHER;
    }

    /** Structures only clear rock over the foot of a piece (a buried one adds it all round), and reach twelve blocks. */
    private void structures(BeardifierAccessor b) {
        int reach = Beardifier.BEARD_KERNEL_RADIUS;
        ObjectListIterator<Beardifier.Rigid> pieces = b.er$pieces();
        while (pieces.hasNext()) {
            Beardifier.Rigid r = pieces.next();
            int foot = r.box().minY() + r.groundLevelDelta();
            feetTo = Math.max(feetTo, r.terrainAdjustment() == TerrainAdjustment.BURY ? foot + reach : foot);
            reachFrom = Math.min(reachFrom, foot - reach);
            reachTo = Math.max(reachTo, Math.max(foot, r.box().maxY()) + reach);
        }
        pieces.back(Integer.MAX_VALUE);
        ObjectListIterator<JigsawJunction> junctions = b.er$junctions();
        while (junctions.hasNext()) {
            int foot = junctions.next().getSourceGroundY();
            feetTo = Math.max(feetTo, foot);
            reachFrom = Math.min(reachFrom, foot - reach);
            reachTo = Math.max(reachTo, foot + reach);
        }
        junctions.back(Integer.MAX_VALUE);
    }

    /** A value that {@code f} nowhere passes in the cell. */
    private double most(DensityFunction f) {
        if (f instanceof NoiseInterpolatorAccessor i) return corners(i, true);
        if (f instanceof DensityFunctions.Ap2 a) {
            switch (a.type()) {
                case ADD: return most(a.argument1()) + most(a.argument2());
                case MIN: return Math.min(most(a.argument1()), most(a.argument2()));
                case MAX: return Math.max(most(a.argument1()), most(a.argument2()));
                default: return f.maxValue();
            }
        }
        if (f instanceof DensityFunctions.MulOrAdd m) return m.transform(rising(m) ? most(m.input()) : least(m.input()));
        if (f instanceof DensityFunctions.Mapped m)
            // (the others, abs and square, grow either way from 0)
            return rising(m) ? m.transform(most(m.input())) : Math.max(m.transform(most(m.input())), m.transform(least(m.input())));
        if (f instanceof DensityFunctions.Clamp c) return c.transform(most(c.input()));
        if (f instanceof DensityFunctions.RangeChoice r) return switch (inRange(r)) {
            case 1 -> most(r.whenInRange());
            case -1 -> most(r.whenOutOfRange());
            default -> Math.max(most(r.whenInRange()), most(r.whenOutOfRange()));
        };
        if (f instanceof DensityFunctions.YClampedGradient g) return Math.max(at(g, low), at(g, high));
        if (f instanceof YGate g) return low >= g.belowY() ? most(g.inner()) : Math.max(g.value(), most(g.inner()));
        if (f instanceof DensityFunctions.Spline s) return spline(s.spline(), true);
        // over the skyline there are none
        if (f == UpperSeal.INSTANCE) return f.minValue();
        return f.maxValue();
    }

    /** A value that {@code f} nowhere falls short of in the cell. */
    private double least(DensityFunction f) {
        if (f instanceof NoiseInterpolatorAccessor i) return corners(i, false);
        if (f instanceof DensityFunctions.Ap2 a) {
            switch (a.type()) {
                case ADD: return least(a.argument1()) + least(a.argument2());
                case MIN: return Math.min(least(a.argument1()), least(a.argument2()));
                case MAX: return Math.max(least(a.argument1()), least(a.argument2()));
                default: return f.minValue();
            }
        }
        if (f instanceof DensityFunctions.MulOrAdd m) return m.transform(rising(m) ? least(m.input()) : most(m.input()));
        if (f instanceof DensityFunctions.Mapped m) {
            if (rising(m)) return m.transform(least(m.input()));
            double a = least(m.input()), b = most(m.input());
            return a > 0 ? m.transform(a) : b < 0 ? m.transform(b) : 0;
        }
        if (f instanceof DensityFunctions.Clamp c) return c.transform(least(c.input()));
        if (f instanceof DensityFunctions.RangeChoice r) return switch (inRange(r)) {
            case 1 -> least(r.whenInRange());
            case -1 -> least(r.whenOutOfRange());
            default -> Math.min(least(r.whenInRange()), least(r.whenOutOfRange()));
        };
        if (f instanceof DensityFunctions.YClampedGradient g) return Math.min(at(g, low), at(g, high));
        if (f instanceof YGate g) return low >= g.belowY() ? least(g.inner()) : Math.min(g.value(), least(g.inner()));
        if (f instanceof DensityFunctions.Spline s) return spline(s.spline(), false);
        // block by block it only differs from its corners near an opening
        if (f instanceof UpperFine u) return u.plainFrom(least(u.coarse()));
        return f.minValue();
    }

    /** A spline's highest or lowest: what it stays at, if the cell lies wholly past an end where it runs level. */
    private double spline(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> s, boolean most) {
        if (s instanceof CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> m) {
            DensityFunction along = m.coordinate().function().value();
            int last = m.locations().length - 1;
            if (m.derivatives()[last] == 0 && (float) least(along) >= m.locations()[last]) return spline(m.values().get(last), most);
            if (m.derivatives()[0] == 0 && (float) most(along) < m.locations()[0]) return spline(m.values().get(0), most);
        }
        return most ? s.maxValue() : s.minValue();
    }

    /** Whether what a range choice asks is within its range all through the cell (1), nowhere in it (-1), or may be both. */
    private int inRange(DensityFunctions.RangeChoice r) {
        double a = least(r.input()), b = most(r.input());
        if (a >= r.minInclusive() && b < r.maxExclusive()) return 1;
        return b < r.minInclusive() || a >= r.maxExclusive() ? -1 : 0;
    }

    private static boolean rising(DensityFunctions.MulOrAdd m) { return m.specificType() == DensityFunctions.MulOrAdd.Type.ADD || m.argument() >= 0; }

    private static boolean rising(DensityFunctions.Mapped m) {
        return m.type() != DensityFunctions.Mapped.Type.ABS && m.type() != DensityFunctions.Mapped.Type.SQUARE;
    }

    private static double at(DensityFunctions.YClampedGradient g, int y) {
        return Mth.clampedMap(y, g.fromY(), g.toY(), g.fromValue(), g.toValue());
    }

    /** The highest or lowest of the cell's eight corners, with room for the rounding of what lies between them. */
    private double corners(NoiseInterpolatorAccessor i, boolean most) {
        double[][] near = i.er$near(), far = i.er$far();
        double hi = Double.NEGATIVE_INFINITY, lo = Double.POSITIVE_INFINITY;
        for (int k = 0; k < 8; k++) {
            double d = ((k & 4) == 0 ? near : far)[cellZ + (k & 1)][cellY + (k >> 1 & 1)];
            // (a NaN stays one, and no comparison holds for it)
            hi = Math.max(hi, d);
            lo = Math.min(lo, d);
        }
        double room = (Math.abs(hi) + Math.abs(lo)) * 1e-12;
        return most ? hi + room : lo - room;
    }
}
