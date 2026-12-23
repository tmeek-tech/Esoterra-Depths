package com.explorationremix.world.surface;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

import java.util.List;
import java.util.Set;

/**
 * {@code esoterra_depths:strip_features} (biome overhaul, Phase 2, 18 Dec 2026): takes features out of a family's
 * biomes, every feature of the mods named in {@code namespaces} ({@code wythers}: WWOO's, where that is installed) and the
 * features named in {@code features} (vanilla's trees, flowers and grass), so the family's own plants (tools/surface.py)
 * take their place.
 * By id, so a pack without the mod that adds one loads as well. Aimed at the family's tag, which every sub-biome joins,
 * since a sub-biome takes its parent's features (WWOO's among them) before any modifier runs ({@link SubBiomeModifier}).
 * Off with the surface's {@code lands} setting.
 */
public record StripFeaturesModifier(HolderSet<Biome> biomes, List<String> namespaces, List<ResourceLocation> features) implements BiomeModifier {
    public static final Codec<StripFeaturesModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(StripFeaturesModifier::biomes),
            Codec.STRING.listOf().optionalFieldOf("namespaces", List.of()).forGetter(StripFeaturesModifier::namespaces),
            ResourceLocation.CODEC.listOf().optionalFieldOf("features", List.of()).forGetter(StripFeaturesModifier::features)
    ).apply(i, StripFeaturesModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.REMOVE || !ERConfig.INSTANCE.surfaceLands.get() || !biomes.contains(biome)) return;
        Set<String> ns = Set.copyOf(namespaces);
        Set<ResourceLocation> ids = Set.copyOf(features);
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values()) {
            builder.getGenerationSettings().getFeatures(step).removeIf(h -> strips(h, ns, ids));
        }
    }

    /** Whether a feature goes: one of the named mods', or one named itself. A feature with no id stays. */
    static boolean strips(Holder<PlacedFeature> h, Set<String> namespaces, Set<ResourceLocation> ids) {
        ResourceLocation id = h.unwrapKey().map(ResourceKey::location).orElse(null);
        return id != null && (namespaces.contains(id.getNamespace()) || ids.contains(id));
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.STRIP_FEATURES.get(); }
}
