package com.explorationremix.world.surface;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.ConfiguredWorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code esoterra_depths:sub_biomes} (biome overhaul, Phase 1): each sub-biome in the datapacks ({@link SubBiome}) takes
 * what its {@code inherit} names of its parent's own settings, as the parent's file has them, ahead of its own: the
 * parent's features step by step and then the sub-biome's that the parent lacks, the parent's carvers, the parent's
 * mob spawns (the sub-biome's own entry for a mob replaces the parent's) and, from 0.39.9, the parent's climate. Run first, before every mod's biome modifiers,
 * which then reach the sub-biome by the tags it shares with its parent ({@link SubBiomeTags}): so a sub-biome ends up
 * with what its parent has, plus what it adds. One file switches it on for every sub-biome:
 * {@code data/esoterra_depths/forge/biome_modifier/sub_biomes.json}.
 */
public record SubBiomeModifier() implements BiomeModifier {
    public static final SubBiomeModifier INSTANCE = new SubBiomeModifier();
    public static final Codec<SubBiomeModifier> CODEC = Codec.unit(INSTANCE);

    /** The sub-biomes by their biome, for the registry they were read from. */
    private static volatile Index index;

    private record Index(Registry<SubBiome> registry, Map<ResourceKey<Biome>, SubBiome> byBiome) {}

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.BEFORE_EVERYTHING) return;
        SubBiome s = of(biome);
        if (s == null) return;
        ModifiableBiomeInfo.BiomeInfo parent = s.parent().value().modifiableBiomeInfo().getOriginalBiomeInfo();
        if (parent == null) {
            ExplorationRemix.LOGGER.warn("Sub-biome {}: its parent {} has no settings yet; it keeps only its own", key(biome), key(s.parent()));
            return;
        }
        if (s.inherit().contains(SubBiome.Inherit.FEATURES)) features(parent.generationSettings(), builder);
        if (s.inherit().contains(SubBiome.Inherit.CARVERS)) carvers(parent.generationSettings(), builder);
        if (s.inherit().contains(SubBiome.Inherit.SPAWNS)) spawns(parent.mobSpawnSettings(), builder);
        if (s.inherit().contains(SubBiome.Inherit.CLIMATE)) climate(parent.climateSettings(), builder);
    }

    private static void climate(Biome.ClimateSettings from, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        var c = builder.getClimateSettings();
        c.setHasPrecipitation(from.hasPrecipitation());
        c.setTemperature(from.temperature());
        c.setTemperatureModifier(from.temperatureModifier());
        c.setDownfall(from.downfall());
    }

    private static void features(BiomeGenerationSettings from, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        List<net.minecraft.core.HolderSet<PlacedFeature>> steps = from.features();
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            List<Holder<PlacedFeature>> own = builder.getGenerationSettings().getFeatures(step);
            List<Holder<PlacedFeature>> merged = new ArrayList<>();
            Set<Object> seen = new HashSet<>();
            if (step.ordinal() < steps.size()) for (Holder<PlacedFeature> f : steps.get(step.ordinal())) if (seen.add(id(f))) merged.add(f);
            for (Holder<PlacedFeature> f : own) if (seen.add(id(f))) merged.add(f);
            own.clear();
            own.addAll(merged);
        }
    }

    private static void carvers(BiomeGenerationSettings from, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        for (GenerationStep.Carving step : GenerationStep.Carving.values()) {
            List<Holder<ConfiguredWorldCarver<?>>> own = builder.getGenerationSettings().getCarvers(step);
            List<Holder<ConfiguredWorldCarver<?>>> merged = new ArrayList<>();
            Set<Object> seen = new HashSet<>();
            for (Holder<ConfiguredWorldCarver<?>> c : from.getCarvers(step)) if (seen.add(id(c))) merged.add(c);
            for (Holder<ConfiguredWorldCarver<?>> c : own) if (seen.add(id(c))) merged.add(c);
            own.clear();
            own.addAll(merged);
        }
    }

    private static void spawns(MobSpawnSettings from, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        for (MobCategory cat : MobCategory.values()) {
            List<MobSpawnSettings.SpawnerData> own = builder.getMobSpawnSettings().getSpawner(cat);
            Set<EntityType<?>> mine = new HashSet<>();
            for (MobSpawnSettings.SpawnerData d : own) mine.add(d.type);
            List<MobSpawnSettings.SpawnerData> merged = new ArrayList<>();
            for (MobSpawnSettings.SpawnerData d : from.getMobs(cat).unwrap()) if (!mine.contains(d.type)) merged.add(d);
            merged.addAll(own);
            own.clear();
            own.addAll(merged);
        }
    }

    /** A holder's id when it has one, else the holder itself. */
    private static Object id(Holder<?> h) { return h.unwrapKey().<Object>map(k -> k).orElse(h); }

    private static String key(Holder<Biome> h) { return h.unwrapKey().map(k -> k.location().toString()).orElse("?"); }

    /** The sub-biome a biome is, from the server's registries, or null. */
    @Nullable
    static SubBiome of(Holder<Biome> biome) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        ResourceKey<Biome> k = biome.unwrapKey().orElse(null);
        if (server == null || k == null) return null;
        Registry<SubBiome> reg = server.registryAccess().registry(SubBiomeCodec.REGISTRY).orElse(null);
        if (reg == null || reg.size() == 0) return null;
        Index i = index;
        if (i == null || i.registry != reg) {
            Map<ResourceKey<Biome>, SubBiome> m = new HashMap<>();
            for (SubBiome s : reg) {
                s.biome().unwrapKey().ifPresent(b -> {
                    SubBiome was = m.put(b, s);
                    if (was != null) ExplorationRemix.LOGGER.warn("Biome {} is named as a sub-biome twice; the later file wins", b.location());
                });
            }
            index = i = new Index(reg, m);
        }
        return i.byBiome.get(k);
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.SUB_BIOMES.get(); }
}
