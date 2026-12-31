package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Shape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * Which rows of the deep world Distant Horizons' far chunks are made in (0.45.7, {@link FarRows}): all of them unless the
 * player's own game says otherwise (client.dh.FarCaves), since only there does one player's height say what far land will
 * be seen from.
 */
public final class FarLand {
    /** Tells the rows for a group of far chunks (Distant Horizons' event), null for all of them. */
    @Nullable private static volatile Function<Object, FarRows> chooser;

    /** How new far land comes (world.compat.WideFirst, 0.49.9). */
    public enum Pace {
        /** As Distant Horizons has it: each place at the width it is seen at, the nearest first, those near the player of chunks. */
        NEAR_FIRST,
        /** The whole view in a few wide, rough pieces, then rough at the width it is seen at, then the land near the player of chunks. */
        WIDE_FIRST,
        /** The same, with chunks for no more pieces at a time than the computer has room for ({@link #atOnce}, 0.50.0). */
        IDLE_CORES,
        /** The same without the chunks for now. */
        ROUGH_ONLY;

        /** Whether Distant Horizons would make nothing now. */
        public boolean isPause() { return this == IDLE_CORES || this == ROUGH_ONLY; }
    }

    private static volatile Supplier<Pace> pace = () -> Pace.NEAR_FIRST;
    private static volatile IntUnaryOperator atOnce = making -> 0;
    private static volatile Function<ServerPlayer, Vec3> whereabouts = player -> null;
    private static volatile BooleanSupplier trees = () -> true, buildings = () -> true;

    private FarLand() {}

    /** From here on {@code rows} decides (called on Distant Horizons' threads), or nobody: then far chunks are whole. */
    public static void choose(@Nullable Function<Object, FarRows> rows) { chooser = rows; }

    @Nullable
    public static Function<Object, FarRows> chooser() { return chooser; }

    /** From here on {@code by} says how new far land comes, and {@code room} for how many pieces at once (both called often, on Distant Horizons' threads). */
    public static void pace(Supplier<Pace> by, IntUnaryOperator room) {
        pace = by;
        atOnce = room;
    }

    public static Pace pace() { return pace.get(); }

    /** How many pieces may be made of chunks at once at the pace {@link Pace#IDLE_CORES}, where {@code making} are now. */
    public static int atOnce(int making) { return atOnce.applyAsInt(making); }

    /** From here on {@code by} says where the server's players really are (called often, on Distant Horizons' threads). */
    public static void whereabouts(Function<ServerPlayer, Vec3> by) { whereabouts = by; }

    /** Where a player is by their own game, if that is this one, else null: a server that is behind learns of it late. */
    @Nullable
    public static Vec3 whereIs(ServerPlayer player) { return whereabouts.apply(player); }

    /** From here on {@code by} says whether trees stand on the rough far land ({@link FarTrees}, 0.50.4; called often, on Distant Horizons' threads). */
    public static void trees(BooleanSupplier by) { trees = by; }

    public static boolean trees() { return trees.getAsBoolean(); }

    /** The same for villages, ruins and all else that is built there ({@link FarBuildings}, 0.50.9). */
    public static void buildings(BooleanSupplier by) { buildings = by; }

    public static boolean buildings() { return buildings.getAsBoolean(); }

    private static final ThreadLocal<Boolean> MAKING = new ThreadLocal<>();

    /** Whether this thread is making chunks of Distant Horizons' own, which never join the world. */
    public static boolean making() { return MAKING.get() != null; }

    /** Distant Horizons is about to make the chunks of {@code event} on this thread. */
    public static void begin(Object event) {
        MAKING.set(true);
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
    public static void end() {
        MAKING.remove();
        FarRows.end();
    }

    /** The pack's own world: every row from its floor up. Null without a deep world. */
    @Nullable
    public static FarRows surfaceRows() {
        Shape s = DeepWorld.shape();
        return s == null ? null : from(s.packFloor);
    }

    /** Every row from the section that holds {@code y} up. */
    public static FarRows from(int y) { return new FarRows(Math.floorDiv(y, 16) * 16, FarRows.TOP); }
}
