package com.explorationremix.mixin.accessor;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Vanilla's attack charge: swords and axes no longer charge (every swing that lands is at full strength), so the timed
 * swings set it full just before they hit, and a player's own game keeps it full so the charge bar never shows.
 *
 * <p>And (0.38.1) a creature's glide on the client to where the server last put it, for {@code FarSight}: one too far
 * off to be seen is put there at once instead of ticked.
 */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
    @Accessor("attackStrengthTicker") int er$attackStrengthTicker();

    @Accessor("attackStrengthTicker") void er$setAttackStrengthTicker(int ticks);

    @Accessor("lerpSteps") int er$lerpSteps();

    @Accessor("lerpSteps") void er$setLerpSteps(int steps);

    @Accessor("lerpX") double er$lerpX();

    @Accessor("lerpY") double er$lerpY();

    @Accessor("lerpZ") double er$lerpZ();

    @Accessor("lerpYRot") double er$lerpYRot();

    @Accessor("lerpXRot") double er$lerpXRot();

    @Accessor("lyHeadRot") double er$lyHeadRot();

    @Accessor("lerpHeadSteps") int er$lerpHeadSteps();

    @Accessor("lerpHeadSteps") void er$setLerpHeadSteps(int steps);
}
