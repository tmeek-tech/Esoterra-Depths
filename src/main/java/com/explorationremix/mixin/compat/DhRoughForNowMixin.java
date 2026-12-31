package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.wrapperInterfaces.worldGeneration.IRoughGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/**
 * A piece of Distant Horizons' finest far land is made rough at first, as the wider ones are ({@link WideFirst#roughForNow},
 * 0.49.9), and one that is all there by the time its turn comes is not made again (0.50.1): the game makes the chunks round
 * the player too, and Distant Horizons takes those over. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it such pieces are always made of chunks.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.generation.DhWorldGenerator", remap = false)
public abstract class DhRoughForNowMixin {
    @Shadow(remap = false) @Final public IDhServerLevel serverLevel;
    @Shadow(remap = false) @Final public IRoughGenerator roughGenerator;

    @Inject(method = "generateLod", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$roughForNow(int chunkX, int chunkZ, int x, int z, byte detail, IDhApiFullDataSource piece, EDhApiDistantGeneratorMode mode,
                                ExecutorService threads, Consumer<IDhApiFullDataSource> made, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        if (detail != 0 || !(piece instanceof FullDataSourceV2 land)) return;
        if (WideFirst.isMade(serverLevel, land.getPos())) {
            // nothing new in it, so nothing of what is there changes
            made.accept(piece);
            cir.setReturnValue(CompletableFuture.completedFuture(null));
            return;
        }
        if (roughGenerator == null || !WideFirst.roughForNow(serverLevel, land.getPos())) return;
        // the second pass is to make it of chunks if the player has gone by then
        land.regenerateLeaf = true;
        cir.setReturnValue(CompletableFuture.runAsync(() -> roughGenerator.generateSurface(chunkX, chunkZ, x, z, detail, piece, mode, made), threads));
    }
}
