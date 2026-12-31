package com.explorationremix.mixin;

import com.explorationremix.world.gen.FarBuildings;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Nobody lives in the buildings of the first rough far land (0.50.8): they are only looked at, and by other threads than the server's. */
@Mixin(StructureTemplate.class)
public abstract class StructureTemplateMixin {
    @Inject(method = "addEntitiesToWorld", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$nobodyFarAway(ServerLevelAccessor level, BlockPos at, StructurePlaceSettings settings, CallbackInfo ci) {
        if (FarBuildings.only(level)) ci.cancel();
    }
}
