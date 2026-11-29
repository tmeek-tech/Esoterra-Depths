package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * No lone bats in the Upper Caves (0.25.6; Taran's card pick, "Colonies replace them": every bat met there belongs to
 * a colony). Vanilla's bats no longer come out of the dark by themselves over the pack's floor in the overworld, and a
 * lone one left there from before is gone as its part of the world loads, unless it is named, leashed or kept. A bat
 * from a spawn egg, a summon or a spawner still comes, and under the pack's floor (the remix's own layers) nothing
 * changes. Only while the remix's deep world is installed, as the colonies are ({@link BatSpawner}).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class LoneBats {
    private LoneBats() {}

    /**
     * For {@code /remix bats homes}, since the game started: places looked at for a lone bat to come out in the Upper
     * Caves, those of them vanilla's own rule (dark, under the sea's level) would have let one come out at, and lone
     * bats gone as they loaded.
     */
    public static long LOOKED, KEPT_OUT, CLEARED;

    /** Whether height y of the level is colony ground: the Upper Caves, over the pack's floor in the overworld. */
    static boolean colonyGround(Level level, double y) {
        if (level.dimension() != Level.OVERWORLD || !DeepWorld.installed()) return false;
        Terrain t = DeepWorld.terrain();
        return t != null && y >= t.shape.packFloor;
    }

    @SubscribeEvent
    public static void onSpawnCheck(MobSpawnEvent.SpawnPlacementCheck e) {
        if (e.getEntityType() != EntityType.BAT) return;
        if (e.getSpawnType() != MobSpawnType.NATURAL && e.getSpawnType() != MobSpawnType.CHUNK_GENERATION) return;
        if (!colonyGround(e.getLevel().getLevel(), e.getPos().getY())) return;
        LOOKED++;
        if (e.getDefaultResult()) KEPT_OUT++;
        e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!e.loadedFromDisk() || !(e.getLevel() instanceof ServerLevel level) || !(e.getEntity() instanceof Bat bat)) return;
        if (bat.getType() != EntityType.BAT || bat.isPersistenceRequired() || bat.hasCustomName() || bat.isLeashed()
                || bat.isPassenger() || bat.isVehicle()) return;
        if (!colonyGround(level, bat.getY())) return;
        e.setCanceled(true);
        CLEARED++;
    }
}
