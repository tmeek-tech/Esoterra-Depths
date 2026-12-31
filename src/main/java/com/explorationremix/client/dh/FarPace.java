package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.gen.FarLand.Pace;
import com.seibel.distanthorizons.core.api.internal.ClientApi;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftSharedWrapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.lang.management.ManagementFactory;
import java.util.function.DoubleSupplier;
import java.util.function.LongSupplier;

/**
 * How new far land comes, by what the player is doing (0.49.9, {@link com.explorationremix.world.compat.WideFirst}): the
 * whole view in a few wide, rough pieces first, and little but rough land while Distant Horizons would make none.
 *
 * <p>It makes none while the camera moves faster than 20 blocks a second, just under the 21.8 of a sprint through the air
 * in creative or spectator mode, nor while the game's own server is behind, as it soon is under a flight over new land. So
 * nothing came up ahead of a player who flew to look at a new world, nor at all on a computer that is always busy. What
 * weighs then is the making of chunks; rough land costs a twentieth of it and asks nothing of the server. Chunks made in
 * fast flight are left behind before they are done, so there they wait. But a server is behind as soon as two of its last
 * hundred ticks took 50 ms, all on one thread, with most of the computer idle, and the land near a player who stays would
 * stay rough: there chunks go on being made on the idle cores ({@link #atOnce}, 0.50.0).
 *
 * <p>Nor are more made than that while the game itself still makes chunks in the player's view (0.50.5). Its server used to
 * be behind then in any case; now that it need not be, far land's chunks took the computer from those the player stands on.
 */
final class FarPace {
    /** Distant Horizons' own limit, in blocks a second (ThreadPoolUtil). */
    private static final double FAST = 20;
    /** Looked at anew after this many ns; it is asked for with every piece and by every thread that looks for work. */
    private static final long EVERY = 250_000_000L;
    /** The computer's load is looked at anew after this many ns. */
    private static final long SAMPLE = 1_000_000_000L;
    /** The share of the computer that stays free for the game while its server is behind. */
    private static final double SPARE = 0.25;

    private static volatile long looked = Long.MIN_VALUE;
    private static volatile Pace pace = Pace.NEAR_FIRST;
    private static volatile boolean broken;
    private static final Room ROOM = new Room();

    private FarPace() {}

    static Pace now() {
        long now = System.nanoTime();
        if (looked == Long.MIN_VALUE || now - looked > EVERY) {
            looked = now;
            pace = look();
        }
        return pace;
    }

    private static Pace look() {
        // a deep layer's far land needs its caves, and rough land is rock all the way down
        if (broken || !ERClientConfig.INSTANCE.dhWideFirst.get() || !FarCaves.surfaceOnly() || !inDeepWorld()) return Pace.NEAR_FIRST;
        try {
            return choose(ClientApi.INSTANCE.getAvgCameraSpeed(), Config.Common.WorldGenerator.pauseIfMovingQuickly.get(), behind(), bare());
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            ExplorationRemix.LOGGER.warn("Could not see how fast the player moves; Distant Horizons makes far land in its own order from now on", e);
            return Pace.NEAR_FIRST;
        }
    }

    /** Where a player of the server's is by now, if it is this game's own. */
    @Nullable
    static Vec3 whereIs(ServerPlayer player) {
        LocalPlayer own = Minecraft.getInstance().player;
        return own != null && own.getUUID().equals(player.getUUID()) && own.level().dimension() == player.level().dimension() ? own.position() : null;
    }

    /** Whether the player is in the deep world of their own game. In the Nether and the End far land comes, and stops, as it does by itself. */
    private static boolean inDeepWorld() {
        Minecraft game = Minecraft.getInstance();
        ClientLevel here = game.level;
        IntegratedServer own = game.getSingleplayerServer();
        return here != null && own != null && FarGround.of(own.getLevel(here.dimension())) != null;
    }

    /** The rule: the camera's speed in blocks a second, Distant Horizons' own setting to pause above its limit, whether the server is behind, and whether the game still lacks chunks in the player's view. */
    static Pace choose(double speed, boolean pauses, boolean behind, boolean bare) {
        return speed > FAST && (pauses || behind) ? Pace.ROUGH_ONLY : behind || bare ? Pace.IDLE_CORES : Pace.WIDE_FIRST;
    }

    /** Whether the player's game still lacks chunks in their view, but for its outermost two rings. */
    private static boolean bare() {
        Minecraft game = Minecraft.getInstance();
        LocalPlayer own = game.player;
        ClientLevel here = game.level;
        if (own == null || here == null) return false;
        int reach = Math.max(1, game.options.getEffectiveRenderDistance() - 2);
        ChunkPos at = own.chunkPosition();
        for (int i = -reach; i <= reach; i++)
            for (int j = -reach; j <= reach; j++)
                if (i * i + j * j <= reach * reach && here.getChunkSource().getChunk(at.x + i, at.z + j, ChunkStatus.FULL, false) == null) return true;
        return false;
    }

    /** How many pieces may be made of chunks at once while the server is behind or the game makes its own, where {@code making} are now (asked for with every piece). */
    static int atOnce(int making) {
        return ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean computer
                ? ROOM.at(System.nanoTime(), making, Runtime.getRuntime().availableProcessors(), computer::getProcessCpuTime, computer::getCpuLoad) : 0;
    }

    /**
     * For how many pieces the computer has room, by all that ran on it in the last second or so and how many of them were in the
     * making in that time. Its load is the time the game itself took and a slow average of what else runs. What Java tells of the
     * whole computer is no measure alone: it is the load since anyone last asked, and other mods ask too, so it can be that of a few ms.
     */
    static final class Room {
        /** How much each look counts for in the average of what else runs. */
        private static final double NEW = 0.2;

        private long began, last, took = -1;
        /** How many there were at the last look, and their time in the making since this second began, all together. */
        private int making;
        private double made;
        private double others;
        private int room;

        /**
         * How many there may be at {@code now} (ns), where {@code making} are.
         *
         * @param took the processor time that the game has taken so far, on all cores together (ns), under 0 where nobody knows: then there is room for none
         * @param load the share of the whole computer at work as Java tells it, under 0 where it cannot
         */
        synchronized int at(long now, int making, int cores, LongSupplier took, DoubleSupplier load) {
            made += (double) this.making * (now - last);
            last = now;
            this.making = making;
            boolean first = this.took < 0;
            if (!first && now - began <= SAMPLE) return room;
            long t = took.getAsLong();
            double all = load.getAsDouble(), second = now - began, game = (t - this.took) / (second * cores);
            if (!first && all >= 0) others += NEW * (all - game - others);
            room = first || t < 0 ? 0 : (int) Math.floor(made / second + cores * (1 - SPARE - game - Math.max(0, others)));
            this.took = t;
            began = now;
            made = 0;
            return room;
        }
    }

    /** Whether the player's own server is so far behind that Distant Horizons makes no land. */
    private static boolean behind() {
        return Config.Common.WorldGenerator.limitIfServerUnhealthy.get() && !SingletonInjector.INSTANCE.get(IMinecraftSharedWrapper.class).isServerThreadHealthy();
    }
}
