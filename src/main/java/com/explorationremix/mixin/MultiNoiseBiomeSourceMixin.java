package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The overworld's biome source answers with the sub-biome that takes its biome's place (biome overhaul, 0.39.8;
 * {@code SubBiomes}): wherever the game asks it for a biome (filling a chunk, structures' biome checks, /locate). Only
 * the overworld's own source, only when the datapacks hold sub-biomes; the climate lookup that the surface oracle and
 * the spawn search use is left alone, so the parent's land stays the base.
 */
@Mixin(MultiNoiseBiomeSource.class)
public abstract class MultiNoiseBiomeSourceMixin {
    @Inject(method = "getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;",
            at = @At("RETURN"), cancellable = true)
    private void er$subBiome(int qx, int qy, int qz, Climate.Sampler sampler, CallbackInfoReturnable<Holder<Biome>> cir) {
        SurfaceOracle o = DeepWorld.subBiomeOracle();
        if (o == null || !o.isSourceOf(this)) return;
        Holder<Biome> b = cir.getReturnValue();
        Holder<Biome> s = o.resolve(b, QuartPos.toBlock(qx) + 2, QuartPos.toBlock(qz) + 2);
        if (s != b) cir.setReturnValue(s);
    }
}
