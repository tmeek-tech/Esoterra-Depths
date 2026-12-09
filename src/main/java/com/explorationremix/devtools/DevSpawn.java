package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/**
 * Quick test worlds for the test rig, from two system properties a player never sets (the rig's start_server.sh sets
 * them with SPAWN_AT and SPAWN_RADIUS). {@code esoterra_depths.dev.spawnAt=x,z} (or {@code x,y,z}) makes a new world's
 * spawn that spot, with no spawn search: the server prepares the ground round the place a test looks at instead of a
 * spawn it never visits (the search alone made the spawn chunk and up to dozens round it, about 50 s with the deep
 * layers). {@code esoterra_depths.dev.spawnRadius=r} prepares only the start area vanilla counts as radius r (11: 21 x 21
 * ticking chunks, 2: 3 x 3) before the server says it is ready, and keeps only that much loaded as the spawn chunks
 * (MinecraftServerDevSpawnMixin). With neither set nothing changes.
 */
public final class DevSpawn {
    private static final String AT = System.getProperty("esoterra_depths.dev.spawnAt");
    /** Vanilla's start ticket radius. */
    public static final int VANILLA_RADIUS = 11;
    private static final int RADIUS = Math.max(1, Math.min(VANILLA_RADIUS, Integer.getInteger("esoterra_depths.dev.spawnRadius", VANILLA_RADIUS)));

    private DevSpawn() {}

    public static boolean enabled() { return AT != null; }

    /** The start ticket's radius (vanilla 11). */
    public static int radius(int vanilla) { return RADIUS == VANILLA_RADIUS ? vanilla : RADIUS; }

    /** How many chunks the start waits for: those the start ticket makes ticking, (2r - 1) squared (vanilla 441). */
    public static int chunks(int vanilla) {
        if (RADIUS == VANILLA_RADIUS) return vanilla;
        int side = 2 * RADIUS - 1;
        return side * side;
    }

    @SubscribeEvent
    public static void createSpawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        String[] parts = AT.trim().split("\\s*[, ]\\s*");
        try {
            int x = Integer.parseInt(parts[0]);
            int z = Integer.parseInt(parts[parts.length - 1]);
            int y = parts.length >= 3 ? Integer.parseInt(parts[1])
                    : level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
            event.getSettings().setSpawn(new BlockPos(x, y, z), 0.0F);
            event.setCanceled(true);
            ExplorationRemix.LOGGER.info("[dev spawn] new world's spawn set to {} {} {} (esoterra_depths.dev.spawnAt), start area radius {}", x, y, z, radius(VANILLA_RADIUS));
        } catch (RuntimeException e) {
            ExplorationRemix.LOGGER.error("[dev spawn] esoterra_depths.dev.spawnAt must be x,z or x,y,z, not '{}': the usual spawn search runs", AT);
        }
    }
}
