package com.explorationremix.mixin.client.ragdoll;

import net.minecraft.client.model.AgeableHierarchicalModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** How a sniffer's model draws a baby (client.ragdoll). */
@Mixin(AgeableHierarchicalModel.class)
public interface AgeableHierarchicalModelAccessor {
    @Accessor("youngScaleFactor")
    float er$youngScaleFactor();

    @Accessor("bodyYOffset")
    float er$bodyYOffset();
}
