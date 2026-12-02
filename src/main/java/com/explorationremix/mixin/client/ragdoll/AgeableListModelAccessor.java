package com.explorationremix.mixin.client.ragdoll;

import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A list model's head and body parts, and how it draws them for a baby (client.ragdoll). */
@Mixin(AgeableListModel.class)
public interface AgeableListModelAccessor {
    @Invoker("headParts")
    Iterable<ModelPart> er$headParts();

    @Invoker("bodyParts")
    Iterable<ModelPart> er$bodyParts();

    @Accessor("scaleHead")
    boolean er$scaleHead();

    @Accessor("babyYHeadOffset")
    float er$babyYHeadOffset();

    @Accessor("babyZHeadOffset")
    float er$babyZHeadOffset();

    @Accessor("babyHeadScale")
    float er$babyHeadScale();

    @Accessor("babyBodyScale")
    float er$babyBodyScale();

    @Accessor("bodyYOffset")
    float er$bodyYOffset();
}
