package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.UpperShapes;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.SurfaceRules;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 0.45.8: the land's ground runs down into the open ways of the Root Vaults' mouths. The game dresses only what lies near
 * the ground as it was before any cave (a few blocks under it at most) and leaves the rest bare rock, so a sunken way's
 * floor had none of its land's grass, needles, mud or snow. Under the open sky of a mouth that line goes down with the
 * floor ({@link UpperShapes#landReaches}), and the pack's own rules lay there what they lay on the land round it.
 */
@Mixin(SurfaceRules.Context.class)
public abstract class SurfaceContextMixin {
    @Shadow @Final private ChunkAccess chunk;
    @Shadow private int blockX;
    @Shadow private int blockZ;
    @Shadow private int minSurfaceLevel;

    @Inject(method = "getMinSurfaceLevel", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;minSurfaceLevel:I"))
    private void er$landRunsDown(CallbackInfoReturnable<Integer> cir) {
        UpperShapes shapes = DeepWorld.installed() && chunk.getMinBuildHeight() == DeepWorld.floorY() ? DeepWorld.shapes() : null;
        if (shapes == null) return;
        int reach = shapes.landReaches(blockX, blockZ);
        if (reach != Integer.MIN_VALUE && reach < minSurfaceLevel) minSurfaceLevel = reach;
    }
}
