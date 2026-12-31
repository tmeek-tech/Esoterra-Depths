package com.explorationremix.world.compat;

import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarLand.Pace;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.sql.repo.FullDataSourceV2Repo;
import it.unimi.dsi.fastutil.bytes.ByteArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.server.level.ServerLevel;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * New far land shown at once in a few wide pieces, then as fine as it is seen, and then of chunks near the player (0.49.9).
 *
 * <p>Distant Horizons makes each place at the width it is seen at: 64 blocks within 384 at its MEDIUM quality, twice that
 * to 768, and so on, some 440 pieces for a view of 256 chunks, the 144 finest of them of chunks. It begins with the
 * nearest, so the horizon comes after all of these, and a player who flies has left the near ones behind before they are
 * done. Here a place that shows nothing yet is first made four times as wide and rough, in a sixteenth of the pieces (some
 * 80 for the whole view). Its own pieces follow from near to far, rough as well, and only then are the finest made of
 * chunks, which takes some fifty times as long ({@link #turn}, 0.50.1; until then those near the player kept the others
 * waiting). What goes with it:
 * <ul>
 * <li>the wide piece is drawn until all the finer ones over it are there (mixin.compat.DhShowsWiderMixin),
 * <li>a finer piece that is only partly made does not wipe out the rest of the wide one (DhKeepLandMixin),
 * <li>wide land is handed down to the finer pieces, which only the making of the distance of chunks needs, once no new
 *     land is missing (DhHandDownMixin): that was a good part of all the work,
 * <li>rough land is not handed on into wider pieces that have land there (DhKeepLandMixin, 0.50.1),
 * <li>while there are places that show nothing, making land goes before Distant Horizons' other work, and other rough land
 *     has all its threads but one (DhThreadsMixin),
 * <li>rough land goes on being made where Distant Horizons would make none ({@link Pace#isPause}, DhPauseMixin),
 * <li>a place with nothing to show is asked for at once, not once a frame has been drawn (DhEmptyPieceMixin, 0.50.1).
 * </ul>
 *
 * <p>Only on the surface of the player's own deep world, for Distant Horizons' plan of rough land before chunks. This
 * names Distant Horizons' own classes (3.3) and is only touched by the mixins for it.
 */
public final class WideFirst {
    /** Distant Horizons' levels: the finest pieces are 64 blocks wide, and none is asked for here that is wider than 1024. */
    public static final int FINEST = 6, WIDEST = 10;
    /** How many times the width of a place's own piece is doubled for its first one. */
    private static final int STEPS = 2;
    /** Land counts as still to come while someone looked for it in the last 5 s and some of it came in the last 20. */
    private static final long LOOKED = 5_000_000_000L, CAME = 20_000_000_000L;

    /** The wide pieces asked for and not made yet. */
    private static final Set<Long> asked = ConcurrentHashMap.newKeySet();
    /** Pieces made and not yet seen whole, to be loaded without a wait. */
    private static final Set<Long> fresh = ConcurrentHashMap.newKeySet();
    /** Pieces of the finest far land being made rough for now, and those that have been and are still to be made of chunks. */
    private static final Set<Long> forNow = ConcurrentHashMap.newKeySet(), again = ConcurrentHashMap.newKeySet();
    /** Pieces asked for that only chunks can add to. */
    private static final Set<Long> forChunks = ConcurrentHashMap.newKeySet();
    private static final int MANY = 4096;
    private static volatile int left, rough;
    private static volatile long looked, came, wideCame;

    private WideFirst() {}

    public static boolean on() { return FarLand.pace() != Pace.NEAR_FIRST; }

    /** Whether this is the player's own deep world. */
    public static boolean here(IDhServerLevel level) {
        return level.getServerLevelWrapper().getWrappedMcObject() instanceof ServerLevel own && FarGround.of(own) != null;
    }

    private static boolean isRoughThenChunks(IDhServerLevel level) { return level.getFullDataProvider().getGeneratorPlan() == EDhApiGeneratorPlan.SURFACE_THEN_CHUNKS; }

    /** The piece to be made before {@code piece}, which is itself where it is as wide as any; 0 if something of its place shows, no more than {@link #STEPS} steps wider. */
    public static long before(IDhServerLevel level, long piece) {
        if (!on() || !here(level) || !isRoughThenChunks(level)) return 0;
        FullDataSourceV2Repo stored = level.getFullDataProvider().repo;
        long wide = piece;
        for (int up = 0; ; up++) {
            if (shows(stored, wide, piece, up)) return 0;
            if (up == STEPS || DhSectionPos.getDetailLevel(wide) >= WIDEST) return wide;
            wide = DhSectionPos.getParentPos(wide);
        }
    }

    /** The wide piece whose land a piece works out more finely: the one that would be made before it. */
    public static long over(long piece) {
        long wide = piece;
        for (int up = 0; up < STEPS && DhSectionPos.getDetailLevel(wide) < WIDEST; up++) wide = DhSectionPos.getParentPos(wide);
        return wide;
    }

    /** Whether a piece of the finest far land has something to show in every column, so that only chunks can add to it. */
    public static boolean isWhole(IDhServerLevel level, long piece) { return here(level) && shows(level.getFullDataProvider().repo, piece, piece, 0); }

    /** Whether there is nothing left to make in a piece of the finest far land, by Distant Horizons' own rule. */
    public static boolean isMade(IDhServerLevel level, long piece) {
        LongArrayList missing = here(level) ? level.getFullDataProvider().getPositionsToRetrieve(piece, DhSectionPos.getDetailLevel(piece)) : null;
        return missing != null && missing.isEmpty();
    }

    /**
     * Whether a piece of the finest far land, which is made of chunks, is to be made rough for now: always at first, as that
     * takes a fiftieth of the time, so that the whole view is soon as fine as it is seen (0.50.1; until then only while
     * nothing was made of chunks). When it is still in view at its width and there are chunks to be had, it is asked for
     * once more ({@link #isDue}).
     */
    public static boolean roughForNow(IDhServerLevel level, long piece) {
        if (!on() || DhSectionPos.getDetailLevel(piece) > FINEST || !here(level) || !isRoughThenChunks(level) || isWhole(level, piece)) return false;
        forNow.add(piece);
        return true;
    }

    /** Whether a piece in view was made rough for now and can be made of chunks at last: told once. */
    public static boolean isDue(long piece) { return !again.isEmpty() && FarLand.pace() != Pace.ROUGH_ONLY && again.remove(piece); }

    /** Whether the place of {@code piece} is all land in {@code wide}, {@code up} steps wider. */
    private static boolean shows(FullDataSourceV2Repo stored, long wide, long piece, int up) {
        if (!stored.existsWithKey(wide)) return false;
        ByteArrayList steps = new ByteArrayList(FullDataSourceV2.WIDTH * FullDataSourceV2.WIDTH);
        stored.getColumnGenerationStepForPos(wide, steps);
        return steps.size() == PieceLand.SIDE * PieceLand.SIDE && PieceLand.of(steps).covers(up, within(piece, up, DhSectionPos.getX(piece)), within(piece, up, DhSectionPos.getZ(piece)));
    }

    /** Which of the pieces of its width it is, along one side of the piece {@code up} steps wider. */
    private static int within(long piece, int up, int at) { return at & (1 << up) - 1; }

    public static void ask(long wide) { if (asked.add(wide)) wideCame = System.nanoTime(); }

    /** The view is about to ask for a piece: whether only chunks can add to it is looked up once here, for {@link #turn}. */
    public static void look(IDhServerLevel level, long piece) {
        if (DhSectionPos.getDetailLevel(piece) > FINEST) return;
        if (forChunks.size() > MANY) forChunks.clear();
        if (on() && isWhole(level, piece)) forChunks.add(piece);
        else forChunks.remove(piece);
    }

    /** When a piece that the view asked for has its turn: 0 if it brings land to a place that shows none, 1 for other rough land, 2 where only chunks can add to what is there. */
    public static int turn(long piece) { return isFirst(piece) ? 0 : forChunks.contains(piece) ? 2 : 1; }

    /** A piece is not wanted any more. */
    public static void drop(long piece) { asked.remove(piece); }

    /** Whether there are places in view that show nothing yet, and land for them is on its way. */
    public static boolean isComing() { return !asked.isEmpty() && on() && System.nanoTime() - wideCame < CAME; }

    /** So many pieces wait to be made rough. */
    public static void rough(int pieces) { rough = pieces; }

    /** Whether rough land is on its way. */
    public static boolean isRoughComing() { return rough > 0 && on(); }

    /** Whether a piece brings land to a place that shows none. */
    public static boolean isFirst(long piece) { return asked.contains(piece); }

    /** A piece has been made. */
    public static void made(long piece) {
        if (asked.remove(piece)) wideCame = System.nanoTime();
        if (again.size() > MANY) again.clear();
        if (forNow.remove(piece)) again.add(piece);
        if (fresh.size() > MANY) fresh.clear();
        fresh.add(piece);
    }

    /** Whether a piece that changed was just made and its land not loaded yet ({@code whole}: it is, all of it), so that it is loaded at once. */
    public static boolean isFresh(long piece, boolean whole) {
        if (!whole) return fresh.contains(piece);
        fresh.remove(piece);
        return false;
    }

    /** A new view: nothing of an older one counts. */
    public static void begin() {
        asked.clear();
        fresh.clear();
        forNow.clear();
        again.clear();
        forChunks.clear();
        left = rough = 0;
    }

    /** So many pieces in view are not made yet. */
    public static void left(int pieces) {
        long now = System.nanoTime();
        if (pieces != left) {
            left = pieces;
            came = now;
        }
        looked = now;
    }

    /** Whether wide land need not be handed down yet: new land is still on its way, or nothing is made of chunks now. */
    public static boolean handDownLater() {
        Pace pace = FarLand.pace();
        long now = System.nanoTime();
        return pace.isPause() || pace == Pace.WIDE_FIRST && left > 0 && now - looked < LOOKED && now - came < CAME;
    }
}
