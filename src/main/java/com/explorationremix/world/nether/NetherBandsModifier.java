package com.explorationremix.world.nether;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

/**
 * Takes Create's layered stone bands out of the Nether ({@code create:striated_ores_nether}; 0.33.9, Taran: "Can you
 * actually just remove the layered stone bands?") when a server starts, unless {@code nether.createBands} keeps them.
 * Matched by id, so it does nothing without Create.
 *
 * <p>Until 0.36.2 this modifier also took out vanilla's scattered nether quartz where the mod's quartz veins stood in
 * for it. The veins moved to Progression Remix that day (Taran: "Can you move the nether quartz veins to the Progression
 * Remix mod and add crimsite nether quartz?"), which now draws them and takes the scattered quartz out itself.
 */
public record NetherBandsModifier() implements BiomeModifier {
    public static final Codec<NetherBandsModifier> CODEC = Codec.unit(NetherBandsModifier::new);
    static final ResourceLocation CREATE_BANDS = new ResourceLocation("create", "striated_ores_nether");

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.REMOVE || ERConfig.INSTANCE.netherCreateBands.get()) return;
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values())
            builder.getGenerationSettings().getFeatures(step).removeIf(NetherBandsModifier::removed);
    }

    static boolean removed(Holder<PlacedFeature> h) {
        return h.unwrapKey().map(k -> removed(k.location())).orElse(false);
    }

    static boolean removed(ResourceLocation id) {
        return id.equals(CREATE_BANDS);
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.NETHER_BANDS.get(); }
}
