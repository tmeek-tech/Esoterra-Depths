package com.explorationremix.mixin.compat;

import com.explorationremix.world.gen.FarLand;
import com.seibel.distanthorizons.core.util.math.DhVec3d;
import com.seibel.distanthorizons.core.wrapperInterfaces.misc.IServerPlayerWrapper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * In a player's own world, Distant Horizons (up to 3.5.0) makes new far land round the place where the game's server has the
 * player. While the server is behind, as it is in new land, it learns of each step late: after a minute of fast flight it had
 * them 950 blocks back on the test rig, and for minutes after the landing the land they had left was worked out finely before
 * that round them. Now it goes by where the player's own game has them, as the view does (0.49.9). Optional: applied only when
 * Distant Horizons is installed (CompatMixinPlugin).
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.level.AbstractDhServerLevel", remap = false)
public abstract class DhPlayerPlaceMixin {
    @Redirect(method = "getTargetPosForGeneration", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/wrapperInterfaces/misc/IServerPlayerWrapper;getPosition()Lcom/seibel/distanthorizons/core/util/math/DhVec3d;"),
            remap = false, require = 0)
    private DhVec3d er$whereItIsNow(IServerPlayerWrapper player) {
        Vec3 now = player.getWrappedMcObject() instanceof ServerPlayer own ? FarLand.whereIs(own) : null;
        return now != null ? new DhVec3d(now.x, now.y, now.z) : player.getPosition();
    }
}
