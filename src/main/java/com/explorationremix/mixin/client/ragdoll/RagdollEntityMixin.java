package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A fallen monster's knockback (the game tells this game how the blow moved it) and no fire drawn round its old box (client.ragdoll). */
@Mixin(Entity.class)
public abstract class RagdollEntityMixin {
    @Inject(method = "lerpMotion", at = @At("HEAD"))
    private void er$ragdollKnock(double x, double y, double z, CallbackInfo ci) {
        Ragdolls.motion((Entity) (Object) this, x, y, z);
    }

    @Inject(method = "displayFireAnimation", at = @At("HEAD"), cancellable = true)
    private void er$ragdollNoFire(CallbackInfoReturnable<Boolean> cir) {
        if (Ragdolls.isCorpse((Entity) (Object) this)) cir.setReturnValue(false);
    }
}
