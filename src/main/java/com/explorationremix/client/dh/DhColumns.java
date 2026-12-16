package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/**
 * Trims Distant Horizons' far columns to the zone of the deep world the camera is in (DeepView, client.dh.DhLink),
 * as Distant Horizons turns each column of its data into what it draws (mixin.compat.DhColumnsMixin). Its threads that
 * build the far land call {@link #trim} for every column, so the zone is read from one volatile field.
 *
 * <p>The point layout is read once from Distant Horizons' own {@code FullDataPointUtil} (the same in 3.3.0, 3.4.1 and
 * its development head: height from bit 32, bottom from bit 44, twelve bits each); if that fails the columns are left
 * whole.
 */
public final class DhColumns {
    private static final String POINT_UTIL = "com.seibel.distanthorizons.core.util.FullDataPointUtil";
    /** The kept stretch as {relLo, relHi}, counted up from the world's floor, or null to keep every column whole. */
    private static volatile int[] range;
    private static volatile int[] layout;
    private static final ThreadLocal<LongArrayList> OUT = ThreadLocal.withInitial(LongArrayList::new);

    private DhColumns() {}

    /** Keeps the stretch from {@code lo} to {@code hi} (block Ys) of a world whose floor is {@code minY}. */
    public static void keep(int minY, int lo, int hi) {
        if (layout() == null) return;
        range = new int[]{lo - minY, hi - minY};
    }

    /** Keeps every column whole again. */
    public static void keepAll() {
        range = null;
    }

    public static boolean trimming() {
        return range != null;
    }

    /**
     * The column's points that reach into the kept stretch, or the column itself when nothing is trimmed. The list
     * returned is this thread's own and good until its next call: Distant Horizons reads it within the one method and
     * keeps the column it was handed for everything after.
     */
    public static LongArrayList trim(LongArrayList column) {
        int[] r = range;
        int[] l = layout;
        if (r == null || l == null || column == null) return column;
        int n = column.size();
        if (n == 0) return column;
        LongArrayList out = OUT.get();
        out.size(n);
        int kept = DeepView.trim(column.elements(), n, out.elements(), r[0], r[1], l[0], l[1], l[2], l[3]);
        if (kept == n) return column;
        out.size(kept);
        return out;
    }

    private static int[] layout() {
        int[] l = layout;
        if (l != null) return l;
        try {
            Class<?> c = Class.forName(POINT_UTIL);
            l = new int[]{c.getField("HEIGHT_OFFSET").getInt(null), c.getField("HEIGHT_MASK").getInt(null),
                    c.getField("MIN_Y_OFFSET").getInt(null), c.getField("MIN_Y_MASK").getInt(null)};
            layout = l;
            return l;
        } catch (ReflectiveOperationException | LinkageError e) {
            ExplorationRemix.LOGGER.warn("Distant Horizons' column layout is not where Esoterra: Depths looks for it; its far columns stay whole", e);
            return null;
        }
    }
}
