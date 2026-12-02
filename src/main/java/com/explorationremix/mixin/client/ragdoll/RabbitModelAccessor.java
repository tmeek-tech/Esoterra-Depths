package com.explorationremix.mixin.client.ragdoll;

import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A rabbit model's parts, which it keeps to itself and draws one by one (client.ragdoll). */
@Mixin(RabbitModel.class)
public interface RabbitModelAccessor {
    @Accessor("leftRearFoot")
    ModelPart er$leftRearFoot();

    @Accessor("rightRearFoot")
    ModelPart er$rightRearFoot();

    @Accessor("leftHaunch")
    ModelPart er$leftHaunch();

    @Accessor("rightHaunch")
    ModelPart er$rightHaunch();

    @Accessor("body")
    ModelPart er$body();

    @Accessor("leftFrontLeg")
    ModelPart er$leftFrontLeg();

    @Accessor("rightFrontLeg")
    ModelPart er$rightFrontLeg();

    @Accessor("head")
    ModelPart er$head();

    @Accessor("rightEar")
    ModelPart er$rightEar();

    @Accessor("leftEar")
    ModelPart er$leftEar();

    @Accessor("tail")
    ModelPart er$tail();

    @Accessor("nose")
    ModelPart er$nose();
}
