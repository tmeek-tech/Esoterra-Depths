package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.terrain.Shape;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGenerationStep;
import com.seibel.distanthorizons.common.wrappers.worldGeneration.ChunkGenEvent_forge;
import com.seibel.distanthorizons.core.api.internal.SharedApi;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataSourceProviderV2;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.util.FullDataPointUtil;
import com.seibel.distanthorizons.core.world.AbstractDhWorld;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.ILevelWrapper;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Which rows of height Distant Horizons makes new far land in, in the player's own game, and filling in what that leaves
 * out where it can be seen (0.45.7).
 *
 * <p>Three quarters of the work of a deep world's chunk lies in the layers below the pack's floor, and nobody up on the
 * surface sees those far away. So new far land is made from the pack's floor up, about four times as fast
 * ({@link FarLand}). Only while the camera is deep in a layer, and the cave fog does not hide all far land there, is the
 * far land near enough to be seen made down to that layer's floor; and what was made without the layer before is made
 * again, nearest first. Far land made of the world's own chunks (where the player has been) holds every row anyway.
 *
 * <p>This names Distant Horizons' own classes (3.3.0 to 3.5.0), which its API has nothing for. If they are not what it
 * expects, it says so once and far land is made whole again.
 */
final class FarCaves {
    /** How far out far caves are filled in where no fog ends the view, in blocks. */
    private static final int REACH = 1024;
    /** How much farther than the fog's end, so that they are there before they come into sight. */
    private static final int AHEAD = 64;
    /** How often to look for sections to fill in (in ticks), how many to look at each time and to have asked for at once. */
    private static final int EVERY = 10, LOOKS = 24, ASKED = 16;
    /** How often to ask for one section, should it come back without the layer. */
    private static final int TRIES = 2;
    /** How often in a row looking may fail (as it can while a world closes) before it is given up. */
    private static final int FAILURES = 5;
    /** Distant Horizons' sections of 64 by 64 blocks, one column a block: what it makes its chunks in. */
    private static final byte SECTION = 6;
    private static final int WIDTH = 64;

    /** The deep layer whose far land can be seen: the height its chunks are made from, and how far round the camera. */
    private record View(int zone, int bottom, int floor, double x, double z, double reach) {
        boolean shows(int minX, int minZ) { return DeepView.groundDistance(x, z, minX, minZ, WIDTH) <= reach; }
    }

    /** Null while there is none: on the surface, or with all far land behind the fog. */
    @Nullable private static volatile View view;
    private static volatile boolean broken;
    private static ClientLevel of;
    private static int wait, lastZone = DeepView.SURFACE;
    private static CompletableFuture<Void> looking = CompletableFuture.completedFuture(null);
    private static volatile int failed;
    /** The sections asked for and not yet stored, and who was asked. */
    private static final Set<Long> asked = ConcurrentHashMap.newKeySet();
    @Nullable private static volatile FullDataSourceProviderV2 askedOf;
    /** By zone, the sections found to hold it or given up on, and how often each was asked for in the zone now. */
    private static LongOpenHashSet[] filled = {};
    private static final Long2IntOpenHashMap tries = new Long2IntOpenHashMap();

    private FarCaves() {}

    static void start() {
        FarLand.choose(FarCaves::rows);
        FarLand.pace(FarPace::now, FarPace::atOnce);
        FarLand.whereabouts(FarPace::whereIs);
        FarLand.trees(ERClientConfig.INSTANCE.dhFarTrees::get);
        FarLand.buildings(ERClientConfig.INSTANCE.dhFarBuildings::get);
    }

    /** Whether far land is made in the surface's rows alone: no deep layer's can be seen. */
    static boolean surfaceOnly() { return view == null && on(); }

    /** Whether far land leaves layers out: only in the player's own game, where nobody else sees it from another height. */
    private static boolean on() {
        IntegratedServer own = Minecraft.getInstance().getSingleplayerServer();
        return !broken && own != null && !own.isPublished() && ERClientConfig.INSTANCE.dhLayers.get() && ERClientConfig.INSTANCE.dhOnlySeenLayers.get();
    }

    /** The rows for a group of chunks Distant Horizons is about to make (on its threads), null for all of them. */
    @Nullable
    private static FarRows rows(Object event) {
        if (!on()) return null;
        View v = view;
        // a few chunks made only to see which block lies on top in a biome need no caves
        if (v == null || !(event instanceof ChunkGenEvent_forge e) || e.targetGenerationStep == EDhApiWorldGenerationStep.SURFACE) return FarLand.surfaceRows();
        int x = Math.floorDiv(e.minChunkPos.getX() * 16, WIDTH), z = Math.floorDiv(e.minChunkPos.getZ() * 16, WIDTH);
        if (!v.shows(x * WIDTH, z * WIDTH) && !asked.contains(DhSectionPos.encode(SECTION, x, z))) return FarLand.surfaceRows();
        return v.bottom <= v.floor ? null : FarLand.from(v.bottom);
    }

    /** Every tick, with the zone the camera is in ({@link DeepView}). */
    static void tick(ClientLevel level, @Nullable Shape s, List<DeepView.Zone> zones, int zone, @Nullable Vec3 camera) {
        if (s == null || camera == null || zone < 0 || zone >= zones.size() || !on() || LodFog.hidden()) {
            leave();
            return;
        }
        double fog = LodFog.reach();
        View v = new View(zone, DeepView.madeFrom(s, zones.get(zone)), s.floorY, camera.x, camera.z, (fog < 0 ? REACH : Math.min(fog, REACH)) + AHEAD);
        view = v;
        if (--wait > 0 || !looking.isDone()) return;
        wait = EVERY;
        if (level != of || filled.length != zones.size()) {
            of = level;
            filled = new LongOpenHashSet[zones.size()];
            for (int i = 0; i < filled.length; i++) filled[i] = new LongOpenHashSet();
            lastZone = DeepView.SURFACE;
        }
        if (zone != lastZone) tries.clear();
        lastZone = zone;
        looking = CompletableFuture.runAsync(() -> fill(v), Util.ioPool()).handle((done, e) -> {
            if (e == null) {
                failed = 0;
            } else if (++failed == FAILURES) {
                broken = true;
                ExplorationRemix.LOGGER.warn("Could not have Distant Horizons fill in the far caves of a layer; far land is made whole from now on", e);
            }
            return null;
        });
    }

    /** The far land of no deep layer can be seen: what was asked for and not begun is not needed any more. */
    private static void leave() {
        if (view == null) return;
        view = null;
        FullDataSourceProviderV2 far = askedOf;
        if (far == null || asked.isEmpty()) return;
        try {
            far.removeRetrievalRequestIf(asked::contains);
        } catch (RuntimeException | LinkageError e) {
            ExplorationRemix.LOGGER.debug("Distant Horizons keeps the far caves asked for", e);
        }
    }

    /** Looks at the sections that can be seen, nearest first, and asks for those without the layer. */
    private static void fill(View v) {
        AbstractDhWorld world = SharedApi.getAbstractDhWorld();
        if (world == null || !(DhApi.Delayed.worldProxy.getSinglePlayerLevel() instanceof ILevelWrapper own)) return;
        IDhLevel level = world.getLevel(own);
        if (level == null || own.getMinHeight() != v.floor) return;
        FullDataSourceProviderV2 far = level.getFullDataProvider();
        LongOpenHashSet done = filled[v.zone];
        int cx = Math.floorDiv((int) Math.floor(v.x), WIDTH), cz = Math.floorDiv((int) Math.floor(v.z), WIDTH);
        for (int ring = 0, looks = 0; ring <= v.reach / WIDTH + 1; ring++) {
            for (int dx = -ring; dx <= ring; dx++) {
                for (int dz = -ring; dz <= ring; dz += Math.abs(dx) == ring ? 1 : 2 * ring) {
                    int x = cx + dx, z = cz + dz;
                    long pos = DhSectionPos.encode(SECTION, x, z);
                    if (done.contains(pos) || asked.contains(pos) || !v.shows(x * WIDTH, z * WIDTH)) continue;
                    if (looks++ >= LOOKS || asked.size() >= ASKED || view == null) return;
                    if (holds(far, pos, v.bottom - v.floor) || tries.get(pos) >= TRIES) {
                        done.add(pos);
                        continue;
                    }
                    CompletableFuture<?> made = far.queuePositionForRetrieval(pos);
                    if (made == null) return; // it makes no far land now
                    tries.addTo(pos, 1);
                    askedOf = far;
                    asked.add(pos);
                    // stored a moment after it is made
                    made.whenComplete((r, e) -> CompletableFuture.delayedExecutor(2, TimeUnit.SECONDS).execute(() -> asked.remove(pos)));
                }
            }
        }
    }

    /**
     * Whether a section is made of chunks that reach down to {@code bottom}, counted up from the world's floor; one column
     * a chunk tells. The rough land made before the chunks is rock all the way down and does not count.
     */
    private static boolean holds(FullDataSourceProviderV2 far, long pos, int bottom) {
        try (FullDataSourceV2 stored = far.get(pos)) {
            if (stored == null) return false;
            for (int x = 8; x < WIDTH; x += 16)
                for (int z = 8; z < WIDTH; z += 16) {
                    LongArrayList column = stored.tryGetColumnAtRelPos(x, z);
                    if (column == null || column.isEmpty() || FullDataPointUtil.getBottomY(column.getLong(column.size() - 1)) > bottom
                            || stored.columnGenerationSteps.getByte(FullDataSourceV2.relativePosToIndex(x, z)) < EDhApiWorldGenerationStep.FEATURES.value) return false;
                }
            return true;
        }
    }
}
