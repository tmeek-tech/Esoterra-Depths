package com.explorationremix.world.surface;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBiomeModifiers;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.AmbientMoodSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.BiomeSpecialEffectsBuilder;
import net.minecraftforge.common.world.ModifiableBiomeInfo;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.util.Optional;

/**
 * {@code esoterra_depths:biome_looks} (biome overhaul, Phase 2, 18 Dec 2026): a family's colours on vanilla's biomes,
 * over WWOO's or vanilla's own: grass, leaves, water, sky and fog, each only where given. Its sub-biomes carry their
 * own colours in their own files (a sub-biome takes its parent's features, carvers and spawns, not its looks), so this
 * names vanilla's biomes by id. Special effects only: nothing generates differently. {@code vanilla_sounds}: vanilla's
 * sounds in place of WWOO's (no ambient loop or additions, the caves' mood). Off with the surface's {@code lands} setting.
 */
public record BiomeLooksModifier(HolderSet<Biome> biomes, Optional<Integer> grass, Optional<Integer> foliage, Optional<Integer> water,
                                 Optional<Integer> waterFog, Optional<Integer> sky, Optional<Integer> fog,
                                 Optional<BiomeSpecialEffects.GrassColorModifier> grassModifier, boolean vanillaSounds) implements BiomeModifier {
    // the builder's ambient loop and additions (protected, with no setter that clears them), by their SRG names
    private static final Field LOOP = ObfuscationReflectionHelper.findField(BiomeSpecialEffects.Builder.class, "f_48013_");
    private static final Field ADDITIONS = ObfuscationReflectionHelper.findField(BiomeSpecialEffects.Builder.class, "f_48015_");
    // the effects a biome was made with (private and final), by their SRG name
    private static final Field EFFECTS = ObfuscationReflectionHelper.findField(Biome.class, "f_47443_");

    public static final Codec<BiomeLooksModifier> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("biomes").forGetter(BiomeLooksModifier::biomes),
            Codec.INT.optionalFieldOf("grass_color").forGetter(BiomeLooksModifier::grass),
            Codec.INT.optionalFieldOf("foliage_color").forGetter(BiomeLooksModifier::foliage),
            Codec.INT.optionalFieldOf("water_color").forGetter(BiomeLooksModifier::water),
            Codec.INT.optionalFieldOf("water_fog_color").forGetter(BiomeLooksModifier::waterFog),
            Codec.INT.optionalFieldOf("sky_color").forGetter(BiomeLooksModifier::sky),
            Codec.INT.optionalFieldOf("fog_color").forGetter(BiomeLooksModifier::fog),
            BiomeSpecialEffects.GrassColorModifier.CODEC.optionalFieldOf("grass_color_modifier").forGetter(BiomeLooksModifier::grassModifier),
            Codec.BOOL.optionalFieldOf("vanilla_sounds", false).forGetter(BiomeLooksModifier::vanillaSounds)
    ).apply(i, BiomeLooksModifier::new));

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.MODIFY || !ERConfig.INSTANCE.surfaceLands.get() || !biomes.contains(biome)) return;
        BiomeSpecialEffectsBuilder e = builder.getSpecialEffects();
        grass.ifPresent(e::grassColorOverride);
        foliage.ifPresent(e::foliageColorOverride);
        water.ifPresent(e::waterColor);
        waterFog.ifPresent(e::waterFogColor);
        sky.ifPresent(e::skyColor);
        fog.ifPresent(e::fogColor);
        grassModifier.ifPresent(e::grassColorModifier);
        if (vanillaSounds) {
            // vanilla's sounds for a land: no ambient loop (WWOO gives its dark forest the basalt deltas' rumble) and no
            // additions, the caves' mood sound
            try {
                LOOP.set(e, Optional.empty());
                ADDITIONS.set(e, Optional.empty());
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
            e.ambientMoodSound(AmbientMoodSettings.LEGACY_CAVE_SETTINGS);
        }
    }

    @Override
    public Codec<? extends BiomeModifier> codec() { return ERBiomeModifiers.BIOME_LOOKS.get(); }

    /** Forge has run every biome modifier just before this event, and no level has been made yet. */
    @SubscribeEvent
    public static void onServerAboutToStart(ServerAboutToStartEvent event) {
        event.getServer().registryAccess().registryOrThrow(Registries.BIOME).forEach(BiomeLooksModifier::settle);
    }

    /**
     * 0.46.2: puts the effects the modifiers left a biome with into the biome itself. Embeddium has a
     * {@code Biome.getGrassColor} and {@code getFoliageColor} of its own, which read the effects the biome was made with and
     * so pass Forge's modified ones by. A client on a server is sent its biomes ready modified, but in a single-player game
     * it shares the server's: there every land of vanilla's kept Minecraft's grass and leaves (an olive savanna, a brown
     * swamp) beside sub-biomes in Esoterra's.
     */
    static void settle(Biome biome) {
        try {
            EFFECTS.set(biome, biome.modifiableBiomeInfo().get().effects());
        } catch (IllegalAccessException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
