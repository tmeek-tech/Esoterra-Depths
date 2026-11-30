package com.explorationremix.world.biome;

import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * Forge's add_features, run before every other mod's: puts the features straight after the biome's own, ahead of
 * anything another mod adds to it in the usual phase (0.28.2). The game sorts every biome's features into one order,
 * and it stops with "Feature order cycle found" when two biomes hold the same features in a different order. The
 * deep dark's climbs, lips and kept ways (climb_vines, shelf_vines, open_way) come last in the deep world's own biomes,
 * which list them in their files, and a mod that adds a feature to every biome puts it after them there; with
 * Forge's add_features that mod's feature went before them in the deep dark instead whenever its modifier's name
 * sorted ahead of ours (Zeta's "biome_modifier", under Quark, does), and no world could be made or explored. Added
 * here, they come before such a feature in the deep dark too, the same order as everywhere else.
 */
public record AddFeaturesFirstModifier(HolderSet<Biome> biomes, HolderSet<PlacedFeature> features, GenerationStep.Decoration step) implements BiomeModifier {
    public static final Codec<AddFeaturesFirstModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(AddFeaturesFirstModifier::biomes),
            PlacedFeature.LIST_CODEC.fieldOf("features").forGetter(AddFeaturesFirstModifier::features),
            GenerationStep.Decoration.CODEC.fieldOf("step").forGetter(AddFeaturesFirstModifier::step)
    ).apply(i, AddFeaturesFirstModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.BEFORE_EVERYTHING || !biomes.contains(biome)) return;
        features.forEach(f -> builder.getGenerationSettings().addFeature(step, f));
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.ADD_FEATURES_FIRST.get(); }
}
