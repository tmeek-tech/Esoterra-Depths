package com.explorationremix.mixin.foes;

import com.explorationremix.combat.foes.FoeBrainGoal;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.MoveToTargetSink;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A piglin or brute fighting with its blade (0.34.0): its brain's walk to its quarry waits while {@link FoeBrainGoal}
 * moves it. The brain sets that walk again each tick its quarry is out of a bare-handed reach, after the goal has had its
 * turn, so without this it would carry the piglin in through every wind-up, every step back and every turn it waits.
 * Only the check that takes the entity at its own type (not the bridge to it).
 */
@Mixin(MoveToTargetSink.class)
public abstract class BrainWalkHoldMixin {
    @Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;)Z",
            at = @At("HEAD"), cancellable = true)
    private void er$holdWalk(ServerLevel level, Mob mob, CallbackInfoReturnable<Boolean> cir) {
        if (FoeBrainGoal.holdsWalk(mob)) cir.setReturnValue(false);
    }
}
