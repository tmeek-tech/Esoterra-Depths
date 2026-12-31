package com.explorationremix.mixin;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A house's template remembers which of its blocks are of a kind, in a map made for one thread. The game builds one chunk's houses at a
 * time, but Distant Horizons does so on threads of its own, and so do the buildings of its first rough far land (0.50.8): so
 * here it is a map for many.
 */
@Mixin(StructureTemplate.Palette.class)
public abstract class StructurePaletteMixin {
    @Shadow @Final @Mutable private Map<Block, List<StructureTemplate.StructureBlockInfo>> cache;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void er$forManyThreads(List<StructureTemplate.StructureBlockInfo> blocks, CallbackInfo ci) { cache = new ConcurrentHashMap<>(); }
}
