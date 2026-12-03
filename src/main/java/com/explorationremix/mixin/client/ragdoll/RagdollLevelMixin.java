package com.explorationremix.mixin.client.ragdoll;

import com.explorationremix.client.ragdoll.Ragdolls;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The game removes a dead mob a second after it dies: a fallen monster's body stays in this game until its puff
 * (client.ragdoll). A dead player's game is told to drop everything round them a second after they die: the bodies stay
 * until they respawn, their death view on theirs (PlayerBodies.keepWhileDead, 2026-12-03).
 */
@Mixin(ClientLevel.class)
public abstract class RagdollLevelMixin {
    @Inject(method = "removeEntity", at = @At("HEAD"), cancellable = true)
    private void er$ragdollKeep(int id, Entity.RemovalReason reason, CallbackInfo ci) {
        if (com.explorationremix.client.ragdoll.PlayerBodies.keepWhileDead(id) || Ragdolls.deferRemoval(id)) ci.cancel();
    }
}
