package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Fewer of Alex's Mobs' skreechers in the Deep Dark (0.39.0; Taran, 2026-12-16: "I thought the screecher added some
 * life to the Deep Dark but there were too many of them. Can you turn down the spawn rates instead of disabling them?").
 *
 * <p>Why there were so many: Alex's Mobs (1.22.9) puts the skreecher among the Deep Dark's monster spawns, but files the
 * creature itself as a creature ({@code MobCategory.CREATURE}). The game counts each mob against the limit of the group
 * its kind is filed in, so the monster limit never counts a skreecher, and the spawner puts out another on every dark
 * sculk block it tries, round every player, every tick. Its weight changes nothing: vanilla's Deep Dark lists no other
 * monster, so the skreecher is the one drawn every time, and Alex's Mobs' own "rolls" only slow the flood a little.
 *
 * <p>Here a skreecher comes out by itself only as {@link SkreecherRule} says: no sooner than {@code skreecherSeconds}
 * after the last round the nearest player, while fewer than {@code skreechersNearPlayer} are within 128 blocks of that
 * player, and none within {@code skreecherSpacing} blocks of the spot. Spawners, spawn eggs, commands and skreechers
 * already out are untouched. Does nothing without Alex's Mobs.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class Skreechers {
    private Skreechers() {}

    static final ResourceLocation ID = new ResourceLocation("alexsmobs", "skreecher");

    /** For {@code /depths groups stats}, since the server started: spots looked at, by what the rule said of them. */
    public static final long[] JUDGED = new long[SkreecherRule.Verdict.values().length];
    /** Skreechers that came out by themselves since the server started. */
    public static long cameOut;

    private static boolean resolved;
    private static EntityType<?> type;

    /** The last time, in the level's ticks, a skreecher came out round each player. */
    private static final Map<UUID, Long> LAST = new HashMap<>();

    // the loaded skreechers' x, y, z, read once a tick (and added to as more come out in it)
    private static ServerLevel seenIn;
    private static long seenAt = Long.MIN_VALUE;
    private static double[] seen = new double[48];
    private static int seenCount;

    /** Alex's Mobs' skreecher, or null without Alex's Mobs. (The entity registry answers a pig for a name it lacks.) */
    public static EntityType<?> skreecher() {
        if (!resolved) {
            type = ForgeRegistries.ENTITY_TYPES.containsKey(ID) ? ForgeRegistries.ENTITY_TYPES.getValue(ID) : null;
            resolved = true;
        }
        return type;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onSpawnCheck(MobSpawnEvent.SpawnPlacementCheck e) {
        EntityType<?> t = skreecher();
        if (t == null || e.getEntityType() != t || e.getSpawnType() != MobSpawnType.NATURAL) return;
        if (!ERConfig.INSTANCE.fewerSkreechers.get()) return;
        boolean wouldCome = e.getResult() == Event.Result.ALLOW || e.getResult() == Event.Result.DEFAULT && e.getDefaultResult();
        if (!wouldCome) return;
        ServerLevel level = e.getLevel().getLevel();
        BlockPos pos = e.getPos();
        double sx = pos.getX() + 0.5, sy = pos.getY(), sz = pos.getZ() + 0.5;
        Player p = level.getNearestPlayer(sx, sy, sz, -1.0, false);
        if (p == null) return;
        see(level, t);
        ERConfig c = ERConfig.INSTANCE;
        SkreecherRule.Verdict v = SkreecherRule.judge(sx, sy, sz, p.getX(), p.getY(), p.getZ(), seen, seenCount,
                c.skreechersNearPlayer.get(), c.skreecherSpacing.get(), SkreecherRule.since(level.getGameTime(), LAST.get(p.getUUID())),
                c.skreecherSeconds.get() * 20L);
        JUDGED[v.ordinal()]++;
        if (v != SkreecherRule.Verdict.COMES_OUT) e.setResult(Event.Result.DENY);
    }

    /** One that comes out by itself starts the wait round its nearest player, and counts at once for the rest of the tick. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn e) {
        EntityType<?> t = skreecher();
        if (t == null || e.getEntity().getType() != t || e.getSpawnType() != MobSpawnType.NATURAL || e.isSpawnCancelled()) return;
        ServerLevel level = e.getLevel().getLevel();
        Entity mob = e.getEntity();
        cameOut++;
        Player p = level.getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), -1.0, false);
        if (p != null) LAST.put(p.getUUID(), level.getGameTime());
        if (seenIn == level && seenAt == level.getGameTime()) add(mob.getX(), mob.getY(), mob.getZ());
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent e) {
        LAST.clear();
        seenIn = null;
        seenAt = Long.MIN_VALUE;
        seenCount = 0;
        java.util.Arrays.fill(JUDGED, 0);
        cameOut = 0;
    }

    /** The loaded skreechers in the level, read once a tick. */
    private static void see(ServerLevel level, EntityType<?> t) {
        if (seenIn == level && seenAt == level.getGameTime()) return;
        seenIn = level;
        seenAt = level.getGameTime();
        seenCount = 0;
        for (Entity s : all(level, t)) add(s.getX(), s.getY(), s.getZ());
    }

    private static <T extends Entity> List<? extends T> all(ServerLevel level, EntityType<T> t) {
        return level.getEntities(t, Entity::isAlive);
    }

    private static void add(double x, double y, double z) {
        if (3 * seenCount + 3 > seen.length) seen = java.util.Arrays.copyOf(seen, seen.length * 2);
        seen[3 * seenCount] = x;
        seen[3 * seenCount + 1] = y;
        seen[3 * seenCount + 2] = z;
        seenCount++;
    }
}
