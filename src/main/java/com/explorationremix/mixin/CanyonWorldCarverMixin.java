package com.explorationremix.mixin;

import com.explorationremix.config.ERConfig;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceRavines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CanyonWorldCarver;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Function;

/** No ravine opens to the sky in the deepened overworld (0.48.5, {@link SurfaceRavines}), unless the config keeps them. */
@Mixin(CanyonWorldCarver.class)
public abstract class CanyonWorldCarverMixin {
    @Inject(method = "doCarve", at = @At("HEAD"), cancellable = true)
    private void er$noneToTheSky(CarvingContext ctx, CanyonCarverConfiguration config, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes,
                                 long seed, Aquifer aquifer, double x, double y, double z, float thickness, float yaw, float pitch, int from, int steps,
                                 double yScale, CarvingMask mask, CallbackInfo ci) {
        if (!DeepWorld.installed() || ctx.getMinGenY() != DeepWorld.floorY() || ERConfig.INSTANCE.upperSurfaceRavines.get()) return;
        SurfaceRavines r = DeepWorld.ravines();
        if (r != null && r.opens(config, ctx.getGenDepth(), new SurfaceRavines.Ravine(seed, x, y, z, thickness, yaw, pitch, steps, yScale))) ci.cancel();
    }
}
