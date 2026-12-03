package com.explorationremix.mixin;

import com.explorationremix.world.nether.NetherGravel;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Nether gravel (0.34.6): an ore of gravel placed where gravel becomes nether gravel (every Nether biome) lays nether
 * gravel from the start ({@link NetherGravel#ore}), so the blobs of {@code minecraft:ore_gravel_nether} come out red in
 * the same shapes, and Terrain Slabs, which turns the slabs on and under an ore's blocks into that block's slab, leaves
 * the netherrack slabs round them as they are.
 */
@Mixin(OreFeature.class)
public abstract class OreFeatureMixin {
    @ModifyVariable(method = "place", at = @At("HEAD"), argsOnly = true)
    private FeaturePlaceContext<OreConfiguration> er$netherGravelOre(FeaturePlaceContext<OreConfiguration> ctx) {
        return NetherGravel.ore(ctx);
    }
}
