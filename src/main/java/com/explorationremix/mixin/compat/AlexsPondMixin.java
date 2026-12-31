package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.PupfishPond;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.OptionalInt;
import java.util.function.Predicate;

/**
 * Alex's Mobs looks for its pupfish's pond only as far down as it would take one, and the server does not wait for the
 * look (0.50.5, {@link PupfishPond}; Alex's Mobs 1.22.9).
 */
@Pseudo
@Mixin(targets = "com.github.alexthe666.alexsmobs.world.AMWorldData", remap = false)
public abstract class AlexsPondMixin {
    /** How many chunks were looked at: it picks the next one. */
    @Shadow(remap = false) private int pupfishSeedAddition;

    @Unique private final PupfishPond er$pond = new PupfishPond();
    @Unique private boolean er$again;

    @Redirect(method = "getWaterHeight", remap = false, require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/levelgen/NoiseBasedChunkGenerator;m_224239_(Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/RandomState;IILorg/apache/commons/lang3/mutable/MutableObject;Ljava/util/function/Predicate;)Ljava/util/OptionalInt;"))
    private OptionalInt er$besideTheServer(NoiseBasedChunkGenerator generator, LevelHeightAccessor level, RandomState random, int x, int z,
                                           MutableObject<NoiseColumn> column, Predicate<BlockState> water) {
        OptionalInt height = er$pond.look(generator, level, random, x, z, water);
        er$again = height == null;
        return er$again ? OptionalInt.empty() : height;
    }

    /** The same chunk again as long as its look is not done. */
    @Inject(method = "searchForPupfishChunk", at = @At("RETURN"), remap = false, require = 0)
    private void er$sameAgain(CallbackInfo ci) {
        if (er$again) pupfishSeedAddition--;
        er$again = false;
    }
}
