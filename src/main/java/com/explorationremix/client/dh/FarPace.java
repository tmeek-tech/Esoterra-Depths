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
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * How new far land comes, by what the player is doing (0.49.9, {@link com.explorationremix.world.compat.WideFirst}): the
 * whole view in a few wide, rough pieces first, and nothing but rough land while Distant Horizons would make none.
 *
 * <p>It makes none while the camera moves faster than 20 blocks a second, just under the 21.8 of a sprint through the air
 * in creative or spectator mode, nor while the game's own server is behind, as it soon is under a flight over new land. So
 * nothing came up ahead of a player who flew to look at a new world, nor at all on a computer that is always busy. What
 * weighs then is the making of chunks; rough land costs a twentieth of it and asks nothing of the server.
 */
final class FarPace {
    /** Distant Horizons' own limit, in blocks a second (ThreadPoolUtil). */
    private static final double FAST = 20;
    /** Looked at anew after this many ns; it is asked for with every piece and by every thread that looks for work. */
    private static final long EVERY = 250_000_000L;

    private static volatile long looked = Long.MIN_VALUE;
    private static volatile Pace pace = Pace.NEAR_FIRST;
    private static volatile boolean broken;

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
            return choose(ClientApi.INSTANCE.getAvgCameraSpeed(), Config.Common.WorldGenerator.pauseIfMovingQuickly.get(), behind());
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

    /** The rule: the camera's speed in blocks a second, Distant Horizons' own setting to pause above its limit, and whether the server is behind. */
    static Pace choose(double speed, boolean pauses, boolean behind) { return behind || pauses && speed > FAST ? Pace.ROUGH_ONLY : Pace.WIDE_FIRST; }

    /** Whether the player's own server is so far behind that Distant Horizons makes no land. */
    private static boolean behind() {
        return Config.Common.WorldGenerator.limitIfServerUnhealthy.get() && !SingletonInjector.INSTANCE.get(IMinecraftSharedWrapper.class).isServerThreadHealthy();
    }
}
