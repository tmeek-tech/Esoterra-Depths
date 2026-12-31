package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.GardensAhead;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Has the Deep Gardens' shapes made before the chunks that stand in them need them (0.50.6): tells {@link GardensAhead} of
 * every new chunk of the game's own, and of where the players' views lie. Distant Horizons' own chunks go on asking for the
 * shapes as they come to them, on its own threads.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class GardensSoon {
    /**
     * A chunk's blocks are filled in this many chunks past the view distance: the server keeps one chunk more than the view
     * whole and ticking, which takes two whole ones beside it, and a whole one two with their blocks.
     */
    private static final int PAST_VIEW = 5;
    /** The same for the land round the spawn point, made before the first player is there (the game's start ticket reaches 11 chunks). */
    private static final int ROUND_SPAWN = 13;

    private GardensSoon() {}

    @Nullable
    private static GardensAhead ahead(Object generator) {
        Terrain t = DeepWorld.terrain();
        return t == null || t.gardens == null || !DeepWorld.installed() || !DeepWorld.isDeepGenerator(generator) || FarLand.making() ? null : t.gardens.ahead;
    }

    /** A new chunk begins. */
    public static void begins(Object generator, ChunkAccess chunk) {
        GardensAhead ahead = ahead(generator);
        if (ahead == null) return;
        if (!ahead.sees()) look(ahead, ServerLifecycleHooks.getCurrentServer());
        ahead.comes(chunk.getPos().x, chunk.getPos().z);
    }

    /** Null if a chunk's shapes are made (or it has none), else what is done as soon as they are. */
    @Nullable
    public static CompletableFuture<?> shapes(Object generator, ChunkAccess chunk) {
        GardensAhead ahead = ahead(generator);
        return ahead == null ? null : ahead.whenMade(chunk.getPos().x, chunk.getPos().z);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !DeepWorld.installed()) return;
        Terrain t = DeepWorld.terrain();
        if (t != null && t.gardens != null) look(t.gardens.ahead, e.getServer());
    }

    /** Where the views lie: round each player in the overworld, or round the spawn point while there is none. */
    private static void look(GardensAhead ahead, @Nullable MinecraftServer server) {
        ServerLevel level = server == null ? null : server.overworld();
        if (level == null) return;
        List<ServerPlayer> players = level.players();
        int[][] views = new int[Math.max(1, players.size())][];
        if (players.isEmpty()) {
            ChunkPos spawn = new ChunkPos(level.getSharedSpawnPos());
            views[0] = new int[]{spawn.x, spawn.z, ROUND_SPAWN};
        }
        int reach = players.isEmpty() ? 0 : server.getPlayerList().getViewDistance() + PAST_VIEW;
        for (int i = 0; i < players.size(); i++) {
            // the player's own game knows first where they are: a server that is behind learns of it late
            Vec3 at = FarLand.whereIs(players.get(i));
            ChunkPos c = at == null ? players.get(i).chunkPosition() : new ChunkPos(net.minecraft.core.BlockPos.containing(at));
            views[i] = new int[]{c.x, c.z, reach};
        }
        ahead.views(views);
    }
}
