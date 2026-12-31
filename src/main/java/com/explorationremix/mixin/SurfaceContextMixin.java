package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.density.GroundBeard;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.function.Function;

/**
 * 0.45.8: the land's ground runs down into the open ways of the Root Vaults' mouths. The game dresses only what lies near
 * the ground as it was before any cave (a few blocks under it at most) and leaves the rest bare rock, so a sunken way's
 * floor had none of its land's grass, needles, mud or snow. Under the open sky of a mouth that line goes down with the
 * floor ({@link UpperShapes#landReaches}), and the pack's own rules lay there what they lay on the land round it.
 *
 * <p>0.45.9: under high mountains it is the other way round. The game's guess at the ground there leaves out what makes the
 * peaks high, so it lies far under them, and grass, earth and snow were laid on the floors of our caves deep inside. There the
 * land's ground ends over their roofs ({@link UpperShapes#landEnds}).
 *
 * <p>0.49.4: and where a hill was cut back for a house, its ground goes down with the cut ({@link GroundBeard#soilTo}).
 *
 * <p>0.49.6: Distant Horizons (3.5.0 on) asks the rules for the top block of its first rough far land without a chunk; a
 * sub-biome with its parent's ground has it there too ({@link SubBiomes#grounds}, as in {@link SurfaceSystemMixin}).
 */
@Mixin(SurfaceRules.Context.class)
public abstract class SurfaceContextMixin {
    @Shadow @Final private ChunkAccess chunk;
    @Shadow @Final private NoiseChunk noiseChunk;
    @Shadow private int blockX;
    @Shadow private int blockZ;
    @Shadow private int minSurfaceLevel;
    @Mutable @Shadow @Final private Function<BlockPos, Holder<Biome>> biomeGetter;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void er$parentsGroundFarAway(CallbackInfo ci) {
        if (chunk == null) biomeGetter = SubBiomes.grounds(biomeGetter);
    }

    @Inject(method = "getMinSurfaceLevel", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;minSurfaceLevel:I"))
    private void er$landRunsDown(CallbackInfoReturnable<Integer> cir) {
        UpperShapes shapes = DeepWorld.installed() && chunk.getMinBuildHeight() == DeepWorld.floorY() ? DeepWorld.shapes() : null;
        if (shapes == null) return;
        int ends = shapes.landEnds(blockX, blockZ);
        if (ends > minSurfaceLevel) minSurfaceLevel = ends;
        int reach = shapes.landReaches(blockX, blockZ);
        if (reach != Integer.MIN_VALUE && reach < minSurfaceLevel) minSurfaceLevel = reach;
        GroundBeard ground = GroundBeard.of(noiseChunk);
        if (ground != null) minSurfaceLevel = Math.min(minSurfaceLevel, ground.soilTo(blockX, blockZ));
    }
}
