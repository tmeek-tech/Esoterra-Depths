package com.explorationremix.world.feature;

import java.util.ArrayList;
import java.util.List;

/**
 * The shape of a jellyfish cap (0.30.4, {@link JellyCapFeature}): which columns it covers, how thick each is in half
 * blocks, and how long its strands hang. Pure, so the tests can check it.
 *
 * <p>A cap {@code width} blocks across (3 to 7, Taran's card: "Mixed, 3 to 7 across") covers a round disc of columns:
 * an odd width round a middle column, an even one round the corner its four middle columns share, so (0, 0) is always
 * one of the middle columns. Its underside is flat; its top is a dome, thickest in the middle ({@link #crown}: one
 * block for the smallest, two for the biggest), falling off as (1 - t<sup>2</sup>)<sup>0.8</sup> with t the column's
 * distance from the middle over the cap's radius, so it stays full through the middle and drops to a thin rim, half a
 * block thick, round the edge. Thicknesses are whole half blocks, 1 to 4: the parts of {@code
 * block.JellyfishCapBlock}.
 *
 * <p>Strands hang from the underside, longest in the middle (Taran's card: "2 to 8 blocks, longest in the middle"):
 * {@link #strand} runs from {@code width + 1} under the middle to 2 at the rim, a block shorter or longer at random.
 */
public final class JellyCap {
    /** Shortest strand, at the rim. */
    public static final int MIN_STRAND = 2;
    /** How sharply the dome falls off toward the rim. */
    private static final double FALL = 0.8;

    private JellyCap() {}

    /** One column of a cap: its offset from the cap's (0, 0) column, its distance out over the radius, its thickness. */
    public record Cell(int dx, int dz, double t, int halves) {}

    /** Half the width: the disc's radius, in blocks. */
    public static double radius(int width) { return width / 2.0; }

    /** The middle's thickness, in blocks, before the cap's own puff: 1, 1.5, 1.5, 2, 2 for widths 3 to 7. */
    public static double crown(int width) {
        return switch (width) {
            case 3 -> 1.0;
            case 4, 5 -> 1.5;
            default -> 2.0;
        };
    }

    /**
     * The columns of a cap {@code width} across whose dome is {@code puff} times as thick as {@link #crown} (about 0.85 to
     * 1.15 makes caps a little flatter or fuller than one another). Every column is 1 to 4 half blocks thick, and every
     * column at the disc's edge (beside a column it does not cover) is the thin rim, however full the cap.
     */
    public static List<Cell> cells(int width, double puff) {
        if (width < 3 || width > 7) throw new IllegalArgumentException("width " + width);
        double r = radius(width), top = crown(width) * puff;
        int lo = -(width / 2), hi = (width - 1) / 2;
        List<Cell> out = new ArrayList<>();
        for (int dx = lo; dx <= hi; dx++) {
            for (int dz = lo; dz <= hi; dz++) {
                if (!covers(width, dx, dz)) continue;
                double t = distance(width, dx, dz) / r;
                double h = top * Math.pow(Math.max(0, 1 - t * t), FALL);
                boolean edge = !covers(width, dx + 1, dz) || !covers(width, dx - 1, dz) || !covers(width, dx, dz + 1) || !covers(width, dx, dz - 1);
                int halves = edge ? 1 : Math.max(1, Math.min(4, (int) Math.round(2 * h)));
                out.add(new Cell(dx, dz, t, halves));
            }
        }
        return out;
    }

    /** Whether a cap {@code width} across covers the column (dx, dz) from its (0, 0) column. */
    public static boolean covers(int width, int dx, int dz) {
        int lo = -(width / 2), hi = (width - 1) / 2;
        if (dx < lo || dx > hi || dz < lo || dz > hi) return false;
        // odd widths reach a little less far than their radius (the 3 wide is a plus, not a square), even ones nearly to it
        return distance(width, dx, dz) <= radius(width) - (width % 2 == 0 ? 0.05 : 0.1);
    }

    /** The column's distance from the cap's middle (a column's own middle for an odd width, a corner for an even one). */
    private static double distance(int width, int dx, int dz) {
        double c = width % 2 == 0 ? 0.5 : 0.0;
        return Math.hypot(dx + c, dz + c);
    }

    /** The longest strand a cap {@code width} across hangs, under its middle: 4 for the smallest, 8 for the biggest. */
    public static int maxStrand(int width) { return width + 1; }

    /**
     * The strand under a column {@code t} out from the middle (0 to 1) of a cap {@code width} across, before the room
     * under it cuts it short: from {@link #maxStrand} under the middle down to {@link #MIN_STRAND} at the rim, then
     * {@code jitter} blocks more or less (-1, 0 or 1), never past those two.
     */
    public static int strand(int width, double t, int jitter) {
        double base = MIN_STRAND + (maxStrand(width) - MIN_STRAND) * Math.max(0, 1 - t);
        return Math.max(MIN_STRAND, Math.min(maxStrand(width), (int) Math.round(base) + jitter));
    }
}
