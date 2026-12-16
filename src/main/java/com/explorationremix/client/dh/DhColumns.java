package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import it.unimi.dsi.fastutil.longs.LongArrayList;

/**
 * Trims Distant Horizons' far columns to the zone of the deep world the camera is in (DeepView, client.dh.DhLink),
 * and fits what is left into the slabs Distant Horizons has for it with its caves open (ColumnSimplifier, 0.39.3), as
 * Distant Horizons turns each column of its data into what it draws (mixin.compat.DhColumnsMixin). Its threads that build
 * the far land call {@link #source} and then {@link #trim} for every column, so what is kept is read from volatile fields.
 *
 * <p>The point layout is read once from Distant Horizons' own {@code FullDataPointUtil} (the same in 3.3.0 to 3.4.1:
 * height from bit 32, bottom from bit 44, twelve bits each); if that fails the columns are left whole. Telling air from
 * rock takes its block mapping (DhBlocks, which names its classes); if that fails the columns are only trimmed.
 */
public final class DhColumns {
    private static final String POINT_UTIL = "com.seibel.distanthorizons.core.util.FullDataPointUtil";
    /** The kept stretch as {relLo, relHi}, counted up from the world's floor, or null to keep every column whole. */
    private static volatile int[] range;
    private static volatile int[] layout;
    /** The most drawn points a column keeps, by the detail level of its data (Distant Horizons' vertical quality). */
    private static volatile int[] slices;
    private static volatile boolean simplifyBroken;
    private static final ThreadLocal<Work> WORK = new ThreadLocal<>();

    /** One builder thread's lists and the data source of the column it is on. */
    private static final class Work {
        final LongArrayList trimmed = new LongArrayList(), simplified = new LongArrayList();
        final ColumnSimplifier simplifier;
        byte[] kinds = new byte[64];
        int[] groups = new int[64];
        Object source;
        boolean fresh;

        Work(int[] l) {
            simplifier = new ColumnSimplifier(l[0], l[1], l[2], l[3]);
        }
    }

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

    /** The slabs a column keeps at each detail level (index), or null to leave kept columns as they are. */
    public static void slices(int[] byDetail) {
        slices = byDetail;
    }

    /**
     * The data source of the column Distant Horizons is about to turn into what it draws: called first for each column,
     * so {@link #trim} knows its blocks. Anything else, or nothing, and the column is only trimmed.
     */
    public static void source(Object fullDataSource) {
        if (range == null || simplifyBroken) return;
        Work w = work();
        if (w == null) return;
        w.source = fullDataSource;
        w.fresh = true;
    }

    /**
     * The column's points that reach into the kept stretch, simplified to fit, or the column itself when nothing is
     * trimmed. The list returned is this thread's own and good until its next call: Distant Horizons reads it within
     * the one method and keeps the column it was handed for everything after.
     */
    public static LongArrayList trim(LongArrayList column) {
        int[] r = range;
        int[] l = layout;
        if (r == null || l == null || column == null) return column;
        int n = column.size();
        if (n == 0) return column;
        Work w = work();
        if (w == null) return column;
        // the source told just before this column, or none (then it is only trimmed)
        Object source = w.fresh ? w.source : null;
        w.fresh = false;
        w.source = null;

        LongArrayList out = w.trimmed;
        out.size(n);
        int kept = DeepView.trim(column.elements(), n, out.elements(), r[0], r[1], l[0], l[1], l[2], l[3]);
        LongArrayList result = column;
        if (kept != n) {
            out.size(kept);
            result = out;
        }
        int[] s = slices;
        if (source == null || s == null || simplifyBroken || kept == 0) return result;
        try {
            int budget = DhBlocks.budget(source, s);
            if (budget <= 0) return result;
            if (w.kinds.length < kept) {
                w.kinds = new byte[Math.max(kept, w.kinds.length * 2)];
                w.groups = new int[w.kinds.length];
            }
            long[] pts = result.elements();
            if (!DhBlocks.classify(source, pts, kept, w.kinds, w.groups)) return result;
            LongArrayList simple = w.simplified;
            simple.size(kept);
            int written = w.simplifier.simplify(pts, w.kinds, w.groups, kept, simple.elements(), budget);
            if (written < 0) return result;
            simple.size(written);
            return simple;
        } catch (RuntimeException | LinkageError e) {
            simplifyBroken = true;
            ExplorationRemix.LOGGER.warn("Esoterra: Depths could not read Distant Horizons' far columns' blocks; deep far caves are only trimmed now", e);
            return result;
        }
    }

    private static Work work() {
        Work w = WORK.get();
        if (w == null) {
            int[] l = layout();
            if (l == null) return null;
            w = new Work(l);
            WORK.set(w);
        }
        return w;
    }

    private static int[] layout() {
        int[] l = layout;
        if (l != null) return l;
        try {
            Class<?> c = Class.forName(POINT_UTIL);
            l = new int[]{c.getField("HEIGHT_OFFSET").getInt(null), c.getField("HEIGHT_MASK").getInt(null),
                    c.getField("MIN_Y_OFFSET").getInt(null), c.getField("MIN_Y_MASK").getInt(null),
                    c.getField("ID_OFFSET").getInt(null), (int) c.getField("ID_MASK").getLong(null)};
            layout = l;
            return l;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            ExplorationRemix.LOGGER.warn("Distant Horizons' column layout is not where Esoterra: Depths looks for it; its far columns stay whole", e);
            return null;
        }
    }

    /** The id bits of a point (its block and biome in the data source's mapping). */
    static int id(long point) {
        int[] l = layout;
        return (int) ((point >>> l[4]) & (l[5] & 0xFFFFFFFFL));
    }
}
