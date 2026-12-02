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

import java.util.Set;

/**
 * Takes out what the config asks when a server starts: Create's layered stone bands in the Nether
 * ({@code create:striated_ores_nether}; 0.33.9, Taran: "Can you actually just remove the layered stone bands?") unless
 * {@code nether.createBands} keeps them, and vanilla's scattered nether quartz ({@code minecraft:ore_quartz_nether},
 * {@code minecraft:ore_quartz_deltas}; Amplified Nether doubles both) where the quartz comes in
 * {@link NetherQuartzVeinsFeature}'s veins alone (0.33.3). Matched by id, so it reads nothing when Create or a feature
 * is missing.
 */
public record NetherVeinsModifier() implements BiomeModifier {
    public static final Codec<NetherVeinsModifier> CODEC = Codec.unit(NetherVeinsModifier::new);
    static final ResourceLocation CREATE_BANDS = new ResourceLocation("create", "striated_ores_nether");
    static final Set<ResourceLocation> SCATTERED_QUARTZ = Set.of(new ResourceLocation("minecraft", "ore_quartz_nether"),
            new ResourceLocation("minecraft", "ore_quartz_deltas"));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.REMOVE) return;
        boolean bands = !ERConfig.INSTANCE.netherCreateBands.get();
        boolean quartz = ERConfig.INSTANCE.netherQuartzVeins.get() && !ERConfig.INSTANCE.netherQuartzScatter.get();
        if (!bands && !quartz) return;
        for (GenerationStep.Decoration step : GenerationStep.Decoration.values())
            builder.getGenerationSettings().getFeatures(step).removeIf(h -> removed(h, bands, quartz));
    }

    static boolean removed(Holder<PlacedFeature> h, boolean bands, boolean quartz) {
        return h.unwrapKey().map(k -> removed(k.location(), bands, quartz)).orElse(false);
    }

    static boolean removed(ResourceLocation id, boolean bands, boolean quartz) {
        return (bands && id.equals(CREATE_BANDS)) || (quartz && SCATTERED_QUARTZ.contains(id));
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.NETHER_VEINS.get(); }
}
