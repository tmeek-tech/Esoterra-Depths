package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;
import java.util.function.Supplier;

/** The order in which a chunk's features are run, which decides the dice of each (world.gen.FarTrees). */
@Mixin(ChunkGenerator.class)
public interface ChunkGeneratorAccessor {
    @Accessor("featuresPerStep") Supplier<List<FeatureSorter.StepFeatureData>> er$featuresPerStep();
}
