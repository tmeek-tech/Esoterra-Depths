package com.explorationremix.world.surface;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code esoterra_depths:land_features} (biome overhaul, Phase 2, 18 Dec 2026): each land's own features, the vanilla
 * biomes' and their sub-biomes' alike, from one file (tools/surface.py), each land's list in one order that every list
 * follows. A sub-biome takes its parent's features before any modifier runs, so features given in its own biome file
 * would come ahead of other mods' while its parent's come after them, and the game finds a cycle in the order; here
 * both get theirs at the same place among every mod's modifiers. A feature a land already has is not added twice. Off
 * with the surface's {@code lands} setting.
 */
public record LandFeaturesModifier(List<Land> lands) implements BiomeModifier {
    /** One land's (or several lands') features, step by step. */
    public record Land(HolderSet<Biome> biomes, Map<GenerationStep.Decoration, HolderSet<PlacedFeature>> features) {
        public static final Codec<Land> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Land::biomes),
                Codec.unboundedMap(GenerationStep.Decoration.CODEC, PlacedFeature.LIST_CODEC).fieldOf("features").forGetter(Land::features)
        ).apply(i, Land::new));
    }

    public static final Codec<LandFeaturesModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Land.CODEC.listOf().fieldOf("lands").forGetter(LandFeaturesModifier::lands)
    ).apply(i, LandFeaturesModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.ADD || !ERConfig.INSTANCE.surfaceLands.get()) return;
        for (Land land : lands) {
            if (!land.biomes().contains(biome)) continue;
            // in the game's step order, so the file's order of steps does not matter
            for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
                HolderSet<PlacedFeature> add = land.features().get(step);
                if (add == null) continue;
                List<Holder<PlacedFeature>> have = builder.getGenerationSettings().getFeatures(step);
                Set<Object> seen = new HashSet<>();
                for (Holder<PlacedFeature> h : have) seen.add(id(h));
                for (Holder<PlacedFeature> h : add) if (seen.add(id(h))) builder.getGenerationSettings().addFeature(step, h);
            }
        }
    }

    private static Object id(Holder<?> h) { return h.unwrapKey().<Object>map(ResourceKey::location).orElse(h); }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.LAND_FEATURES.get(); }
}
