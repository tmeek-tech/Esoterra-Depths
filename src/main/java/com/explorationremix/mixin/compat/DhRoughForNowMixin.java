package com.explorationremix.mixin.compat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.compat.RoughBuildings;
import com.explorationremix.world.compat.WideFirst;
import com.explorationremix.world.gen.FarBuildings;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiDistantGeneratorMode;
import com.seibel.distanthorizons.api.objects.data.IDhApiFullDataSource;
import com.seibel.distanthorizons.core.dataObjects.fullData.sources.FullDataSourceV2;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.wrapperInterfaces.worldGeneration.IRoughGenerator;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

/**
 * A piece of Distant Horizons' finest far land is made rough at first, as the wider ones are ({@link WideFirst#roughForNow},
 * 0.49.9), and one that is all there by the time its turn comes is not made again (0.50.1): the game makes the chunks round
 * the player too, and Distant Horizons takes those over. And one whose rough land is there gets what is built on it
 * ({@link RoughBuildings}, 0.50.8). Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it such pieces are always made of chunks.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.generation.DhWorldGenerator", remap = false)
public abstract class DhRoughForNowMixin {
    @Shadow(remap = false) @Final public IDhServerLevel serverLevel;
    @Shadow(remap = false) @Final public IRoughGenerator roughGenerator;
    @Unique private FarBuildings er$buildings;

    /** 3.5.0 lays its rough land another way, with buildings of its own. */
    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$whetherItHasBuildings(CallbackInfo ci) {
        WideFirst.builds(roughGenerator != null && Arrays.stream(roughGenerator.getClass().getDeclaredMethods()).anyMatch(m -> m.getName().equals("populateApiDataPoints")));
    }

    @Inject(method = "generateLod", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$roughForNow(int chunkX, int chunkZ, int x, int z, byte detail, IDhApiFullDataSource piece, EDhApiDistantGeneratorMode mode,
                                ExecutorService threads, Consumer<IDhApiFullDataSource> made, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        if (!(piece instanceof FullDataSourceV2 land)) return;
        if (WideFirst.isBuilding(land.getPos())) {
            cir.setReturnValue(CompletableFuture.runAsync(() -> {
                er$raise(buildings -> RoughBuildings.raise(buildings, serverLevel, land));
                made.accept(piece);
            }, threads));
            return;
        }
        if (detail != 0) return;
        if (WideFirst.isMade(serverLevel, land.getPos())) {
            // nothing new in it, so nothing of what is there changes
            made.accept(piece);
            cir.setReturnValue(CompletableFuture.completedFuture(null));
            return;
        }
        if (roughGenerator == null || !WideFirst.roughForNow(serverLevel, land.getPos())) return;
        // the second pass is to make it of chunks if the player has gone by then
        land.regenerateLeaf = true;
        cir.setReturnValue(CompletableFuture.runAsync(() -> {
            roughGenerator.generateSurface(chunkX, chunkZ, x, z, detail, piece, mode, made);
            er$buildAtOnce(land);
        }, threads));
    }

    @Inject(method = "generateLod", at = @At("RETURN"), cancellable = true, remap = false, require = 0)
    private void er$withBuildings(int chunkX, int chunkZ, int x, int z, byte detail, IDhApiFullDataSource piece, EDhApiDistantGeneratorMode mode,
                                  ExecutorService threads, Consumer<IDhApiFullDataSource> made, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        if (detail != 0 && piece instanceof FullDataSourceV2 land && WideFirst.here(serverLevel)) cir.setReturnValue(cir.getReturnValue().thenRun(() -> er$buildAtOnce(land)));
    }

    @Unique
    private void er$buildAtOnce(FullDataSourceV2 land) {
        if (WideFirst.buildsAtOnce(land.getPos())) er$raise(buildings -> {
            RoughBuildings.raise(buildings, serverLevel.getServerLevelWrapper(), land, land);
            WideFirst.built(land.getPos());
        });
    }

    /**
     * Whatever goes wrong about the buildings, the land has to come: a piece that fails keeps one of the few places for those being made for good, and is
     * never asked for again.
     */
    @Unique
    private void er$raise(Consumer<FarBuildings> how) {
        if (!WideFirst.builds()) return;
        try {
            FarBuildings buildings = er$buildings();
            if (buildings != null) how.accept(buildings);
        } catch (RuntimeException | LinkageError e) {
            WideFirst.builds(false);
            ExplorationRemix.LOGGER.warn("Some buildings could not be laid on the rough far land, so it gets none from here on", e);
        }
    }

    @Unique
    private synchronized FarBuildings er$buildings() {
        if (er$buildings == null && serverLevel.getServerLevelWrapper().getWrappedMcObject() instanceof ServerLevel level) er$buildings = FarBuildings.of(level);
        return er$buildings;
    }
}
