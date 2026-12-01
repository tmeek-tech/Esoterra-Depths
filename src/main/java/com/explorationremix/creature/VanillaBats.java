package com.explorationremix.creature;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/**
 * No vanilla bats anywhere (0.30.7; Taran, 2026-12-01: "Remove vanilla bats everywhere."): the Cave Bats' colonies
 * ({@link BatColony}) are the only bats in the world, in every layer and dimension.
 *
 * <p>No biome lists vanilla's bat among its spawns any more: not the mod's own (tools/worldgen.py), nor any other mod's
 * or vanilla's, whose lists Forge's biome modifier no_vanilla_bats.json (tools/gen_data.py) empties of bats after every
 * mod has added its own. Here, whatever might still bring one by itself is turned away: the natural spawner's and a
 * spawner block's checks, and a bat a structure, a spawner or an event makes. A bat living in a world from before is
 * gone as its part of the world loads, unless it is named, leashed or kept. One from a spawn egg (thrown from a
 * dispenser too) or a command still comes, and stays as long as vanilla would keep it: only the world's own bats go.
 *
 * <p>From 0.25.6 to 0.30.5 this held only in the Upper Caves (LoneBats, Taran's card "Colonies replace them"): the deep
 * layers' biomes listed bats in groups of 8, and the Blue Reaches, Deep Gardens and Wasteland were full of them.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class VanillaBats {
    private VanillaBats() {}

    /**
     * For {@code /remix bats homes}, since the game started: places looked at for a vanilla bat to come out by itself,
     * those of them vanilla's own rule (dark, under the sea's level) would have let one come out at, bats stopped as a
     * structure, a spawner or an event made them, and bats from before gone as they loaded.
     */
    public static long LOOKED, KEPT_OUT, STOPPED, CLEARED;

    /** Whether a vanilla bat made this way may come: only when someone asks for one (a spawn egg, or a command). */
    public static boolean askedFor(MobSpawnType how) {
        return how == MobSpawnType.SPAWN_EGG || how == MobSpawnType.DISPENSER || how == MobSpawnType.COMMAND;
    }

    /** The tag a bat someone asked for carries, so it is not taken for one from before when its part of the world loads again. */
    static final String ASKED_FOR = ExplorationRemix.MOD_ID + ".asked_for";

    @SubscribeEvent
    public static void onSpawnCheck(MobSpawnEvent.SpawnPlacementCheck e) {
        if (e.getEntityType() != EntityType.BAT || askedFor(e.getSpawnType())) return;
        LOOKED++;
        if (e.getDefaultResult()) KEPT_OUT++;
        e.setResult(Event.Result.DENY);
    }

    @SubscribeEvent
    public static void onFinalizeSpawn(MobSpawnEvent.FinalizeSpawn e) {
        if (e.getEntity().getType() != EntityType.BAT) return;
        if (askedFor(e.getSpawnType())) {
            e.getEntity().addTag(ASKED_FOR);
            return;
        }
        e.setSpawnCancelled(true);
        STOPPED++;
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent e) {
        if (!e.loadedFromDisk() || !(e.getLevel() instanceof ServerLevel) || !(e.getEntity() instanceof Bat bat)) return;
        if (bat.getType() != EntityType.BAT || bat.isPersistenceRequired() || bat.hasCustomName() || bat.isLeashed()
                || bat.isPassenger() || bat.isVehicle() || bat.getTags().contains(ASKED_FOR)) return;
        e.setCanceled(true);
        CLEARED++;
    }

    /** A biome modifier that failed to load would leave bats in the spawn lists: say so in the log as the server starts. */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent e) {
        List<ResourceLocation> listing = biomesListing(e.getServer().registryAccess());
        if (!listing.isEmpty())
            ExplorationRemix.LOGGER.warn("[bats] vanilla's bat is still among the spawns of {} biomes, e.g. {}", listing.size(),
                    listing.subList(0, Math.min(5, listing.size())));
    }

    /** The server's biomes that list vanilla's bat among their spawns in any group, after every biome modifier. */
    public static List<ResourceLocation> biomesListing(RegistryAccess access) {
        Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);
        List<ResourceLocation> listing = new ArrayList<>();
        for (Biome b : biomes) {
            MobSpawnSettings spawns = b.getMobSettings();
            for (MobCategory c : MobCategory.values())
                if (spawns.getMobs(c).unwrap().stream().anyMatch(d -> d.type == EntityType.BAT)) {
                    listing.add(biomes.getKey(b));
                    break;
                }
        }
        return listing;
    }

    /** How many biomes the server has. */
    public static int biomeCount(RegistryAccess access) {
        return access.registryOrThrow(Registries.BIOME).size();
    }
}
