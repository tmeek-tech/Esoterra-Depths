package com.explorationremix.mixin.client.ragdoll;

import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A llama model's parts, which it keeps to itself and draws one by one (client.ragdoll). */
@Mixin(LlamaModel.class)
public interface LlamaModelAccessor {
    @Accessor("head")
    ModelPart er$head();

    @Accessor("body")
    ModelPart er$body();

    @Accessor("rightHindLeg")
    ModelPart er$rightHindLeg();

    @Accessor("leftHindLeg")
    ModelPart er$leftHindLeg();

    @Accessor("rightFrontLeg")
    ModelPart er$rightFrontLeg();

    @Accessor("leftFrontLeg")
    ModelPart er$leftFrontLeg();

    @Accessor("rightChest")
    ModelPart er$rightChest();

    @Accessor("leftChest")
    ModelPart er$leftChest();
}
