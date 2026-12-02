package com.explorationremix.mixin.client.ragdoll;

import net.minecraft.client.model.geom.ModelPart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.Map;

/** A model part's children by name and its cubes, for taking a model apart at its joints (client.ragdoll). */
@Mixin(ModelPart.class)
public interface ModelPartAccessor {
    @Accessor("children")
    Map<String, ModelPart> er$children();

    @Accessor("cubes")
    List<ModelPart.Cube> er$cubes();
}
