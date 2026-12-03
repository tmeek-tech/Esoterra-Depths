package com.explorationremix.mixin.client;

import com.explorationremix.client.combat.GuardClient;
import com.explorationremix.client.combat.SwingClient;
import com.explorationremix.client.rune.skyward.SkywardClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The attack button with a sword or an axe in hand runs the timed swings (SwingClient) instead of vanilla's attack,
 * except on a block the weapon is meant for with nothing to swing at: that is mined as ever. The use button, when
 * neither hand's own use took the click, raises a sword in guard (GuardClient), or starts a Skyward tool's hold
 * (SkywardClient, 0.34.8): it comes at the very end of vanilla's use, which every use that takes the click leaves early.
 */
@Mixin(Minecraft.class)
public abstract class MinecraftAttackMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void explorationremix$timedSwing(CallbackInfoReturnable<Boolean> cir) {
        if (SwingClient.press()) cir.setReturnValue(true);
    }

    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void explorationremix$guard(CallbackInfo ci) {
        GuardClient.tryRaise();
        // a Skyward tool (0.34.8) asks for its hold the same way, when no guard went up
        SkywardClient.tryStart();
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void explorationremix$noMiningWhileSwinging(boolean held, CallbackInfo ci) {
        if (SwingClient.holdOnBlock(held)) ci.cancel();
    }
}
