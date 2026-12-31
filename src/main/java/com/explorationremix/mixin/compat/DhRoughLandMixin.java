package com.explorationremix.mixin.compat;

import com.explorationremix.world.density.RockProbe;
import com.explorationremix.world.density.RouterTemplate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Distant Horizons first shows far land it has no chunks for yet as rough ground: a height and a biome for each column,
 * the height found by asking the world's density whether single blocks are rock, from the top of the world down (Distant
 * Horizons 3.3.0 to 3.4.1). It gets a density that answers the same and much sooner ({@link RockProbe}, 0.45.7). In the
 * deep world it has no need to ask since 0.49.6 ({@link DhRoughTopsMixin}); this is for every other world.
 * Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and without it that land is only slower.
 */
@Pseudo
@Mixin(targets = {"com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator$GenParams_forge",
        "com.seibel.distanthorizons.common.wrappers.worldGeneration.DhRoughSurfaceGenerator$GenParams"}, remap = false)
public abstract class DhRoughLandMixin {
    @Shadow(remap = false) public RandomState randomState;
    @Shadow(remap = false) public DensityFunction density;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$probe(CallbackInfo ci) {
        if (randomState == null || density == null || density != randomState.router().finalDensity()) return;
        RouterTemplate world = ((RouterTemplate.Owner) (Object) randomState).er$template(randomState.router());
        if (world != null) density = new RockProbe(world);
    }
}
