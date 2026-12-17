package com.explorationremix.mixin.accessor;

import net.minecraft.core.Holder;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import javax.annotation.Nullable;
import java.util.OptionalInt;
import java.util.function.Predicate;

@Mixin(NoiseBasedChunkGenerator.class)
public interface NoiseBasedChunkGeneratorAccessor {
    @Accessor("settings") Holder<NoiseGeneratorSettings> er$getSettings();

    /** The column search other mods call (/depths columns makes the one Alex's Mobs makes, 0.39.5). */
    @Invoker("iterateNoiseColumn")
    OptionalInt er$iterateNoiseColumn(LevelHeightAccessor height, RandomState random, int x, int z,
                                      @Nullable MutableObject<NoiseColumn> column, @Nullable Predicate<BlockState> stop);
}
