package com.explorationremix.world.compat;

import com.explorationremix.world.gen.FarBuildings;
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

import javax.annotation.Nullable;
import java.util.Map;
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
 * waiting). Between the two, each piece whose rough land is there gets the villages and ruins on it ({@link RoughBuildings}, 0.50.9). What goes with it:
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
    /** Pieces asked for whose rough land is there and gets its buildings now, and those that have theirs, or have been looked at for them. */
    private static final Set<Long> building = ConcurrentHashMap.newKeySet(), built = ConcurrentHashMap.newKeySet();
    /** What a piece's buildings change of it, while it is stored. */
    private static final Map<Long, RoughBuildings.Seen> changes = new ConcurrentHashMap<>();
    /** Whether rough land gets any buildings from this mod. */
    private static volatile boolean builds;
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

    /** Whether a piece in view that was made rough can get its buildings now, or be made of chunks at last: told once for each. */
    public static boolean isDue(long piece) { return again.contains(piece) && (FarLand.pace() != Pace.ROUGH_ONLY || lacksBuildings(piece)) && again.remove(piece); }

    /** From here on rough land gets buildings, or none: Distant Horizons 3.5 has some of its own. */
    public static void builds(boolean any) { builds = any; }

    public static boolean builds() { return builds; }

    private static boolean lacksBuildings(long piece) { return builds && FarLand.buildings() && !built.contains(piece) && FarBuildings.shows(RoughBuildings.step(piece)); }

    /** Whether a piece asked for is there and only gets its buildings. */
    public static boolean isBuilding(long piece) { return building.contains(piece); }

    /**
     * Whether a piece that is made rough gets its buildings with its land: where a wider or a finer one shows them already, they would vanish when this one is
     * drawn in its place, and come back a little later.
     */
    public static boolean buildsAtOnce(long piece) {
        if (!lacksBuildings(piece) || isFirst(piece)) return false;
        boolean seen = !on();
        long wide = piece;
        for (int up = 0; up <= STEPS; up++) seen |= built.contains(wide = DhSectionPos.getParentPos(wide));
        if (DhSectionPos.getDetailLevel(piece) > FINEST) for (int k = 0; k < 4; k++) seen |= built.contains(DhSectionPos.getChildByIndex(piece, k));
        return seen;
    }

    /** A piece has its buildings now. */
    public static void built(long piece) {
        if (built.size() > MANY) built.clear();
        built.add(piece);
    }

    /** What the land that is about to be stored for a piece changes of it. */
    static void changes(long piece, RoughBuildings.Seen what) { changes.put(piece, what); }

    /** What there is to be seen of the change of a piece, null where that is not known. */
    @Nullable
    public static RoughBuildings.Seen changed(long piece) { return changes.get(piece); }

    /** Whether the place of {@code piece} is all land in {@code wide}, {@code up} steps wider. */
    private static boolean shows(FullDataSourceV2Repo stored, long wide, long piece, int up) {
        ByteArrayList steps = steps(stored, wide);
        return steps != null && PieceLand.of(steps).covers(up, within(piece, up, DhSectionPos.getX(piece)), within(piece, up, DhSectionPos.getZ(piece)));
    }

    /** How far the making of each of a piece's columns has come, null for one that is not there. */
    @Nullable
    private static ByteArrayList steps(FullDataSourceV2Repo stored, long piece) {
        if (!stored.existsWithKey(piece)) return null;
        ByteArrayList steps = new ByteArrayList(FullDataSourceV2.WIDTH * FullDataSourceV2.WIDTH);
        stored.getColumnGenerationStepForPos(piece, steps);
        return steps.size() == PieceLand.SIDE * PieceLand.SIDE ? steps : null;
    }

    /** Which of the pieces of its width it is, along one side of the piece {@code up} steps wider. */
    private static int within(long piece, int up, int at) { return at & (1 << up) - 1; }

    public static void ask(long wide) { if (asked.add(wide)) wideCame = System.nanoTime(); }

    /**
     * The view is about to ask for a piece: what can still be added to it is looked up once here, for {@link #turn}. Whether its rough land is there and lacks its
     * buildings, which Distant Horizons knows nothing of, so that it is to be asked for all the same.
     */
    public static boolean look(IDhServerLevel level, long piece) {
        boolean finest = DhSectionPos.getDetailLevel(piece) <= FINEST && on(), lacks = lacksBuildings(piece) && level.getFullDataProvider().getGeneratorPlan().surfaceGenEnabled;
        ByteArrayList steps = (finest || lacks) && here(level) ? steps(level.getFullDataProvider().repo, piece) : null;
        if (forChunks.size() > MANY) forChunks.clear();
        if (finest && steps != null && PieceLand.of(steps).whole()) forChunks.add(piece);
        else forChunks.remove(piece);
        if (!lacks || steps == null) return false;
        switch (RoughBuildings.told(steps)) {
            case ROUGH -> building.add(piece);
            case LOOKED_AT -> built(piece);
            default -> {}
        }
        return building.contains(piece);
    }

    /** So many turns there are for pieces that need no chunks. */
    public static final int ROUGH_TURNS = 3;

    /**
     * When a piece that the view asked for has its turn: 0 if it brings land to a place that shows none, 1 for other rough land, 2 for the buildings on it, {@link
     * #ROUGH_TURNS} where only chunks can add to what is there.
     */
    public static int turn(long piece) { return isFirst(piece) ? 0 : isBuilding(piece) ? 2 : forChunks.contains(piece) ? ROUGH_TURNS : 1; }

    /** A piece is not wanted any more. */
    public static void drop(long piece) {
        asked.remove(piece);
        building.remove(piece);
    }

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
        changes.remove(piece);
        boolean stands = building.remove(piece);
        if (stands) built(piece);
        if (again.size() > MANY) again.clear();
        if (forNow.remove(piece) || lacksBuildings(piece) || stands && DhSectionPos.getDetailLevel(piece) <= FINEST) again.add(piece);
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
        building.clear();
        built.clear();
        changes.clear();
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
