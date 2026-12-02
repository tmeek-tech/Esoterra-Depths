package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A monster dies in this game: it starts to fall as a ragdoll; vanilla's puff when the game removes it is held back
 * for the body's own; and the crosshair passes through a body (client.ragdoll).
 */
@Mixin(LivingEntity.class)
public abstract class RagdollLivingMixin {
    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void er$ragdollEvent(byte id, CallbackInfo ci) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (id == 3) Ragdolls.onDeath(self);
        else if (id == 60 && Ragdolls.holdsPuff(self)) ci.cancel();
    }

    @Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
    private void er$ragdollNoPick(CallbackInfoReturnable<Boolean> cir) {
        if (Ragdolls.isCorpse((LivingEntity) (Object) this)) cir.setReturnValue(false);
    }
}
