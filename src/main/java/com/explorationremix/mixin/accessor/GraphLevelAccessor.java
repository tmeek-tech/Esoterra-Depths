package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.lighting.DynamicGraphMinFixedPoint;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** How far a place lies from the nearest source of a spreading level: from the nearest player, in chunks, for their view (mixin.PlayerTicketsMixin). */
@Mixin(DynamicGraphMinFixedPoint.class)
public interface GraphLevelAccessor {
    @Invoker("getLevel")
    int er$level(long at);
}
