package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * How high the overworld's land lay in each chunk before any feature touched it (0.50.8). A chunk forgets that as soon as something is laid in it, and what
 * is laid beside it looks over the edge: a slope of sand took what lay there by then for a ledge, and broke off along the chunk's edge in a straight line.
 *
 * <p>It is kept in memory, and in the file of a chunk that sand was heaped up in, so the land goes on without a seam on another day.
 */
public final class LandBefore {
    private LandBefore() {}

    /** So many chunks are kept, half a kilobyte each: the edge of the land made so far, wherever its next chunk may come. */
    private static final int CHUNKS = 8192;
    /** What a chunk's file has it under: four heights to a number, row by row. */
    private static final String SAVED = "esoterra_depths:land_before";

    /** The top block of each of a chunk's columns, and whether any lies higher by now. */
    private static final class Land {
        final short[] high;
        volatile boolean raised;

        Land(short[] high, boolean raised) {
            this.high = high;
            this.raised = raised;
        }
    }

    private static final Map<ServerLevel, Map<Long, Land>> KEPT = Collections.synchronizedMap(new WeakHashMap<>());

    private static void keep(ServerLevel level, ChunkPos chunk, Land land) {
        KEPT.computeIfAbsent(level, l -> Collections.synchronizedMap(new LinkedHashMap<>() {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Long, Land> eldest) { return size() > CHUNKS; }
        })).put(chunk.toLong(), land);
    }

    @Nullable
    private static Land of(ServerLevel level, int cx, int cz) {
        Map<Long, Land> kept = KEPT.get(level);
        return kept == null ? null : kept.get(ChunkPos.asLong(cx, cz));
    }

    @Nullable
    private static Land of(WorldGenLevel level, int cx, int cz) {
        if (level.getClass() == WorldGenRegion.class) return of(level.getLevel(), cx, cz);
        Far far = FAR.get();
        return far == null || !far.region.refersTo(level) ? null : far.kept.get(ChunkPos.asLong(cx, cz));
    }

    /** The square of chunks that Distant Horizons makes in one go, for itself alone: without caves, so none of them counts for the game's own. */
    private record Far(WeakReference<WorldGenLevel> region, Map<Long, Land> kept) {}

    private static final ThreadLocal<Far> FAR = new ThreadLocal<>();

    /**
     * Told when a chunk's features are about to be laid, which can reach into the eight chunks round it: whichever of these are still untouched are looked
     * at now.
     */
    public static void begins(WorldGenLevel level, ChunkAccess chunk) {
        if (level.getLevel().dimension() != Level.OVERWORLD) return;
        boolean far = level.getClass() != WorldGenRegion.class;
        if (far && (FAR.get() == null || !FAR.get().region.refersTo(level))) FAR.set(new Far(new WeakReference<>(level), new HashMap<>()));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int cx = chunk.getPos().x + dx, cz = chunk.getPos().z + dz;
                if (of(level, cx, cz) != null) continue;
                ChunkAccess c = level.getChunk(cx, cz);
                // one read from a file has lost what the noise told of its heights
                boolean told = c.hasPrimedHeightmap(Heightmap.Types.WORLD_SURFACE_WG);
                if (far ? !told : c.getStatus().isOrAfter(ChunkStatus.FEATURES)) continue;
                short[] high = new short[256];
                for (int i = 0; i < 256; i++) {
                    int x = i & 15, z = i >> 4;
                    high[i] = (short) (told ? c.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) : LandBlocks.ground(level, (cx << 4) + x, (cz << 4) + z).getY());
                }
                if (far) FAR.get().kept.put(ChunkPos.asLong(cx, cz), new Land(high, false));
                else keep(level.getLevel(), c.getPos(), new Land(high, false));
            }
        }
    }

    /** Told when whole blocks have been heaped on a column. */
    static void raised(WorldGenLevel level, BlockPos p) {
        Land land = of(level, p.getX() >> 4, p.getZ() >> 4);
        if (land != null) land.raised = true;
    }

    /** The top block of the land at a column as it was then, or Integer.MIN_VALUE where that is not known. */
    static int at(WorldGenLevel level, int x, int z) {
        Land land = of(level, x >> 4, z >> 4);
        return land == null ? Integer.MIN_VALUE : land.high[(z & 15) << 4 | x & 15];
    }

    static long[] pack(short[] high) {
        long[] four = new long[high.length / 4];
        for (int i = 0; i < high.length; i++) four[i >> 2] |= (high[i] & 0xFFFFL) << 16 * (i & 3);
        return four;
    }

    static short[] unpack(long[] four) {
        short[] high = new short[four.length * 4];
        for (int i = 0; i < high.length; i++) high[i] = (short) (four[i >> 2] >> 16 * (i & 3));
        return high;
    }

    @SubscribeEvent
    public static void onSave(ChunkDataEvent.Save event) {
        ChunkPos chunk = event.getChunk().getPos();
        Land land = event.getLevel() instanceof ServerLevel level ? of(level, chunk.x, chunk.z) : null;
        if (land != null && land.raised) event.getData().putLongArray(SAVED, pack(land.high));
    }

    /** A chunk that is not finished does not say which level it is for, but only the overworld's have it in their file. */
    @SubscribeEvent
    public static void onLoad(ChunkDataEvent.Load event) {
        if (!event.getData().contains(SAVED, Tag.TAG_LONG_ARRAY)) return;
        long[] four = event.getData().getLongArray(SAVED);
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.overworld() != null && four.length == 64) keep(server.overworld(), event.getChunk().getPos(), new Land(unpack(four), true));
    }
}
