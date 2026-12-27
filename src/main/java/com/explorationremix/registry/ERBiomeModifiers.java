package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.biome.AddFeaturesFirstModifier;
import com.explorationremix.world.biome.DarkSkyModifier;
import com.explorationremix.world.biome.RemoveCreateStriationsModifier;
import com.explorationremix.world.nether.NetherBandsModifier;
import com.mojang.serialization.Codec;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ERBiomeModifiers {
    public static final DeferredRegister<Codec<? extends BiomeModifier>> SERIALIZERS = DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, ExplorationRemix.MOD_ID);

    private ERBiomeModifiers() {}

    public static final RegistryObject<Codec<RemoveCreateStriationsModifier>> REMOVE_CREATE_STRIATIONS =
            SERIALIZERS.register("remove_create_striations", () -> RemoveCreateStriationsModifier.CODEC);
    /** A dark sky and fog for biomes far under the ground (the deep dark in the Blue Reaches): special effects only. */
    public static final RegistryObject<Codec<DarkSkyModifier>> DARK_SKY =
            SERIALIZERS.register("dark_sky", () -> DarkSkyModifier.CODEC);
    /** Forge's add_features ahead of every other mod's, so the deep dark keeps its features in the deep world's order (0.28.4). */
    public static final RegistryObject<Codec<AddFeaturesFirstModifier>> ADD_FEATURES_FIRST =
            SERIALIZERS.register("add_features_first", () -> AddFeaturesFirstModifier.CODEC);
    /**
     * 0.33.9: Create's layered stone bands out of the Nether. 0.36.2: under a new name, as the quartz veins it once also
     * made room for (taking vanilla's scattered quartz out) moved to Esoterra: Core.
     */
    public static final RegistryObject<Codec<NetherBandsModifier>> NETHER_BANDS =
            SERIALIZERS.register("nether_bands", () -> NetherBandsModifier.CODEC);
    /** The biome overhaul (0.39.8): every sub-biome takes its parent's features, carvers and mob spawns ahead of its own. */
    public static final RegistryObject<Codec<com.explorationremix.world.surface.SubBiomeModifier>> SUB_BIOMES =
            SERIALIZERS.register("sub_biomes", () -> com.explorationremix.world.surface.SubBiomeModifier.CODEC);
    /** The biome overhaul, Phase 2 (0.39.9): vanilla's plants, and WWOO's features where it is installed, out of a family's lands. */
    public static final RegistryObject<Codec<com.explorationremix.world.surface.StripFeaturesModifier>> STRIP_FEATURES =
            SERIALIZERS.register("strip_features", () -> com.explorationremix.world.surface.StripFeaturesModifier.CODEC);
    /** The biome overhaul, Phase 2 (0.39.9): a family's colours on vanilla's biomes. */
    public static final RegistryObject<Codec<com.explorationremix.world.surface.BiomeLooksModifier>> BIOME_LOOKS =
            SERIALIZERS.register("biome_looks", () -> com.explorationremix.world.surface.BiomeLooksModifier.CODEC);
    /** 0.46.0: no snow by height alone in the lands under the land layout's own snow line. */
    public static final RegistryObject<Codec<com.explorationremix.world.surface.LandClimateModifier>> LAND_CLIMATE =
            SERIALIZERS.register("land_climate", () -> com.explorationremix.world.surface.LandClimateModifier.CODEC);
    /** The biome overhaul, Phase 2 (0.39.9): each land's own features, from one file, in one order. */
    public static final RegistryObject<Codec<com.explorationremix.world.surface.LandFeaturesModifier>> LAND_FEATURES =
            SERIALIZERS.register("land_features", () -> com.explorationremix.world.surface.LandFeaturesModifier.CODEC);
}
