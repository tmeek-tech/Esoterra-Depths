package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

import java.util.stream.Stream;

/**
 * Lands that keep to themselves (biome overhaul, Phase 4, 0.42.0; biome tag {@code esoterra_depths:keeps_to_itself}:
 * the Dune Sea, the Salt Flats, the Oasis, Cypress Swamp, Reed Marsh and Mangrove Swamp). Each takes what it lists itself or
 * inherits from its parent.
 *
 * <p>The game runs a feature in every chunk that has its biome within a chunk, and only a feature's own biome filter
 * keeps it inside that biome. A pack leaves the filter off on purpose where a biome should spill over its border:
 * WWOO's riverside oaks, acacias and jungle trees grow on any grass in a chunk near a river, its beaches' cliffs and
 * its plains' desert edges reach into whatever lies beside them. That suits ordinary land. It does not suit a bare sea
 * of dunes, a white salt flat or a palm oasis a few dozen blocks across, where one such oak is most of what a
 * traveller sees: the Oasis beside a river stood under WWOO's oaks, taller than its own palms.
 *
 * <p>So inside these lands every feature is held to the rule its biome filter would have given it. Only the spot a
 * feature starts from is checked: a patch started outside still scatters a few blocks over the border.
 */
public final class OwnLands {
    private OwnLands() {}

    public static final TagKey<Biome> KEEPS_TO_ITSELF = TagKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "keeps_to_itself"));

    /** The spots a placed feature may start from: all of them, less those in a land that keeps to itself and does not list it. */
    public static Stream<BlockPos> listed(Stream<BlockPos> spots, PlacementContext ctx) {
        // a feature placed by another feature (a patch's plants, a tree picked from a list) has no name to check
        PlacedFeature top = ctx.topFeature().orElse(null);
        if (top == null || DeepWorld.subBiomeOracle() == null) return spots;
        return spots.filter(p -> {
            Holder<Biome> biome = ctx.getLevel().getBiome(p);
            return !biome.is(KEEPS_TO_ITSELF) || ctx.generator().getBiomeGenerationSettings(biome).hasFeature(top);
        });
    }
}
