package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.creature.bat.BatRules;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.MadeLand;
import com.explorationremix.world.feature.CaveBatsFeature;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.function.IntBinaryOperator;

/**
 * Brings Cave Bats into Upper Caves made before they were (0.25.3; Taran's card pick: yes, slowly, out of sight). The
 * colonies are set down with the world ({@link BatHomes}), so caves made since have theirs; in caves made before, a
 * player exploring finds now and then that a colony has come: every {@link #EVERY} ticks, a player in the Upper Caves
 * with no colony within {@link #KEEP} blocks has a {@link #CHANCE} chance that one comes, to a high ceiling
 * {@link #NEAR} to {@link #FAR} blocks off that none of the players can see, by the rules the world's own colonies
 * follow ({@link CaveBatsFeature#site}). It stays for good, as they do. Where the caves already keep a colony near, it
 * brings none, so in caves made since it rarely adds one.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class BatSpawner {
    private BatSpawner() {}

    /** How often each player is looked round (ticks), and the chance a look brings a colony. */
    static final int EVERY = 100;
    static final double CHANCE = 0.125;
    /** No colony comes while one lives within this of the player. */
    static final double KEEP = 64.0;
    /** It comes this far from the player, and this far from any other colony at least. */
    static final double NEAR = 24.0, FAR = 56.0, APART = 24.0;
    /** Columns tried at a look, and how far up and down from the player each is looked along. */
    static final int TRIES = 10, SCAN = 24;
    /** Players further than this from a spot are not asked whether they see it. */
    static final double SIGHT = 64.0;

    /** For /depths bats homes, since the game started: looks round a player with no colony near, rolls that came up, colonies brought out. */
    public static long LOOKS, ROLLS, IN;

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent e) {
        if (e.phase != TickEvent.Phase.END || !(e.level instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (!DeepWorld.installed() || DeepWorld.terrain() == null) return;
        long time = level.getGameTime();
        for (ServerPlayer p : level.players())
            if (Math.floorMod(time + p.getId() * 13L, EVERY) == 0) lookRound(level, p);
    }

    private static void lookRound(ServerLevel level, ServerPlayer p) {
        Terrain t = DeepWorld.terrain();
        if (t == null || p.isSpectator() || p.isCreative()) return;
        BlockPos at = p.blockPosition();
        if (!MadeLand.at(level, at)) return;
        // in the Upper Caves: over the pack's floor, under the ground
        if (at.getY() < t.shape.packFloor + 2 || at.getY() > level.getHeight(Heightmap.Types.WORLD_SURFACE, at.getX(), at.getZ()) - 6) return;
        if (!level.getEntitiesOfClass(BatColony.class, new AABB(p.position(), p.position()).inflate(KEEP)).isEmpty()) return;
        LOOKS++;
        if (!level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) || !level.getServer().isSpawningAnimals()) return;
        if (level.random.nextDouble() >= CHANCE) return;
        ROLLS++;
        BlockPos home = findHome(level, t, p);
        if (home == null) return;
        if (BatColony.spawn(level, home, BatRules.colonySize(level.random.nextDouble()), true) != null) IN++;
    }

    /** A home for a colony round the player: a site out of every player's sight, away from dens and other colonies. */
    @Nullable
    private static BlockPos findHome(ServerLevel level, Terrain t, ServerPlayer p) {
        IntBinaryOperator surface = (x, z) -> level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        int floor = t.shape.packFloor + BatHomes.FLOOR_CLEAR;
        for (int i = 0; i < TRIES; i++) {
            double a = level.random.nextDouble() * Math.PI * 2.0, r = NEAR + level.random.nextDouble() * (FAR - NEAR);
            int x = Mth.floor(p.getX() + Math.cos(a) * r), z = Mth.floor(p.getZ() + Math.sin(a) * r);
            // all the rock it reads round the column loaded (reading past it would make the chunks there)
            if (!MadeLand.within(level, x - 8, z - 8, x + 8, z + 8)) continue;
            int top = Math.min(surface.applyAsInt(x, z) - BatHomes.COVER, Mth.floor(p.getY()) + SCAN);
            int bottom = Math.max(floor, Mth.floor(p.getY()) - SCAN);
            CaveBatsFeature.Site s = CaveBatsFeature.site(level, x, z, top, bottom, surface);
            if (s == null || CaveBatsFeature.nearDen(t, s.anchor())) continue;
            Vec3 c = BatColony.roostPoint(s.anchor());
            if (!level.getEntitiesOfClass(BatColony.class, new AABB(c, c).inflate(APART)).isEmpty() || seenByAnyone(level, c)) continue;
            return s.anchor();
        }
        return null;
    }

    /** Whether any player near enough has a clear line from the eyes to {@code at}. */
    static boolean seenByAnyone(ServerLevel level, Vec3 at) {
        for (ServerPlayer p : level.players()) {
            if (p.isSpectator() || p.position().distanceToSqr(at) > SIGHT * SIGHT) continue;
            HitResult hit = level.clip(new ClipContext(p.getEyePosition(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS) return true;
        }
        return false;
    }
}
