package com.explorationremix.mixin.foes;

import com.explorationremix.combat.foes.FoeRules;
import com.explorationremix.combat.foes.Foes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.CrossbowAttack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A piglin holding a loaded crossbow on its quarry (0.34.0, the card's answer: the pillagers' tell): a tell
 * {@link FoeRules#SHOT_TELL} ticks before the bolt goes, as the wait after loading counts down past it. The piglin's
 * brain shoots with this behaviour where a pillager has its goal (CrossbowTellMixin). Only the tick that takes the
 * entity at its own type (not the bridge to it), so the tell is never told twice.
 */
@Mixin(CrossbowAttack.class)
public abstract class BrainCrossbowTellMixin {
    @Shadow private int attackDelay;
    /** Its wait as it was a tick ago: the tell goes as the wait counts down onto it, once, and never from a stale one. */
    @Unique private int er$lastDelay;

    @Inject(method = "tick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Mob;J)V", at = @At("TAIL"))
    private void er$boltTell(ServerLevel level, Mob mob, long time, CallbackInfo ci) {
        if (attackDelay == FoeRules.SHOT_TELL && er$lastDelay == FoeRules.SHOT_TELL + 1) Foes.boltTell(mob);
        er$lastDelay = attackDelay;
    }
}
