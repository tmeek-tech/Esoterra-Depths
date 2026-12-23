package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Shape;

import javax.annotation.Nullable;
import java.util.function.Function;

/**
 * Which rows of the deep world Distant Horizons' far chunks are made in (0.45.5, {@link FarRows}): all of them unless the
 * player's own game says otherwise (client.dh.FarCaves), since only there does one player's height say what far land will
 * be seen from.
 */
public final class FarLand {
    /** Tells the rows for a group of far chunks (Distant Horizons' event), null for all of them. */
    @Nullable private static volatile Function<Object, FarRows> chooser;

    private FarLand() {}

    /** From here on {@code rows} decides (called on Distant Horizons' threads), or nobody: then far chunks are whole. */
    public static void choose(@Nullable Function<Object, FarRows> rows) { chooser = rows; }

    @Nullable
    public static Function<Object, FarRows> chooser() { return chooser; }

    /** Distant Horizons is about to make the chunks of {@code event} on this thread. */
    public static void begin(Object event) {
        Function<Object, FarRows> c = chooser;
        FarRows rows = null;
        try {
            if (c != null) rows = c.apply(event);
        } catch (RuntimeException | LinkageError e) {
            chooser = null;
            ExplorationRemix.LOGGER.warn("Could not tell which rows Distant Horizons' far land is seen in; it is made whole from now on", e);
        }
        FarRows.begin(rows);
    }

    /** ...and has made them. */
    public static void end() { FarRows.end(); }

    /** The pack's own world: every row from its floor up. Null without a deep world. */
    @Nullable
    public static FarRows surfaceRows() {
        Shape s = DeepWorld.shape();
        return s == null ? null : from(s.packFloor);
    }

    /** Every row from the section that holds {@code y} up. */
    public static FarRows from(int y) { return new FarRows(Math.floorDiv(y, 16) * 16, FarRows.TOP); }
}
