package com.explorationremix.world.surface;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.biome.Biome;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * {@code esoterra_depths:land_climate} (0.46.0): another temperature for some biomes. The game lays snow in a cool biome from a
 * fixed height up, whatever the climate round it: on every windswept hill over 120 blocks and in every taiga over 160. Where
 * {@link LandLayout} draws the snow line, by warmth and height together, these stay under rain up to that line. Only while the
 * layout is on.
 */
public record LandClimateModifier(HolderSet<Biome> biomes, float temperature) implements BiomeModifier {
    public static final Codec<LandClimateModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(LandClimateModifier::biomes),
            Codec.FLOAT.fieldOf("temperature").forGetter(LandClimateModifier::temperature)
    ).apply(i, LandClimateModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        ERConfig config = ERConfig.INSTANCE;
        if (phase == Phase.MODIFY && config.surfaceSubBiomes.get() && config.surfaceLayout.get() && biomes.contains(biome)) builder.getClimateSettings().setTemperature(temperature);
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.LAND_CLIMATE.get(); }
}
