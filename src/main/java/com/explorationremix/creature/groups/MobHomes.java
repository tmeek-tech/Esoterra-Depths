package com.explorationremix.creature.groups;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.creature.groups.MobGroupRules.Home;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Where each kind of group lives, read from the world: the biome tags {@code esoterra_depths:mob_homes/dark_oak} and
 * {@code green_caves}, and each biome's own monster list as the biome and the pack's biome modifiers left it (husks
 * for deserts and strays for snowy land, which pick a ruin group's kind there; endermen for the lone enderman). The
 * undead's homes, the ruin sites, are found by {@link RuinSites} (0.39.1).
 */
final class MobHomes {
    private MobHomes() {}

    /** Dark oak forests: spider packs and witch covens. */
    static final TagKey<Biome> DARK_OAK = tag("dark_oak");
    /** The green Upper Caves: creepers and slimes. */
    static final TagKey<Biome> GREEN_CAVES = tag("green_caves");

    private static TagKey<Biome> tag(String name) {
        return TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "mob_homes/" + name));
    }

    /** A biome's own monster weights, by type (vanilla's spawning reads its list through a filter; this reads round it). */
    static final class Weights {
        private final Map<EntityType<?>, Integer> byType = new HashMap<>();

        int of(EntityType<?> type) { return byType.getOrDefault(type, 0); }

        boolean has(EntityType<?> type) { return of(type) > 0; }
    }

    private static final Map<Biome, Weights> WEIGHTS = Collections.synchronizedMap(new WeakHashMap<>());

    static Weights weights(Biome biome) {
        return WEIGHTS.computeIfAbsent(biome, b -> {
            Weights w = new Weights();
            List<MobSpawnSettings.SpawnerData> own = b.getMobSettings().getMobs(MobCategory.MONSTER).unwrap();
            for (MobSpawnSettings.SpawnerData d : own) w.byType.merge(d.type, d.getWeight().asInt(), Integer::sum);
            return w;
        });
    }

    static void forget() { WEIGHTS.clear(); }

    /**
     * The home of the ground at {@code ground} (the first open block over the column's ground, as the
     * {@link Heightmap.Types#MOTION_BLOCKING_NO_LEAVES} heightmap has it), or null.
     */
    static Home surfaceHome(ServerLevel level, BlockPos ground) {
        return MobGroupRules.surfaceHome(level.getBiome(ground).is(DARK_OAK));
    }

    /** The home of a spot in a cave, or null. */
    static Home caveHome(ServerLevel level, BlockPos at) {
        return MobGroupRules.caveHome(level.getBiome(at).is(GREEN_CAVES));
    }

    /** The kind of group a spot of a ruin site gets: by the water there and the biome's husks and strays. */
    static MobGroupRules.Kind ruinKind(ServerLevel level, BlockPos at, int waterDepth, double roll) {
        Weights w = weights(level.getBiome(at).value());
        return MobGroupRules.ruinKind(waterDepth, w.has(EntityType.HUSK), w.has(EntityType.STRAY), roll);
    }

    /** Whether a lone enderman may come out at {@code at}: where the biome's own list has endermen. */
    static boolean endermen(ServerLevel level, BlockPos at) {
        return weights(level.getBiome(at).value()).has(EntityType.ENDERMAN);
    }

}
