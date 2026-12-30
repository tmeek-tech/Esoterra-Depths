package com.explorationremix.mixin;

import com.explorationremix.mixin.accessor.DensityFunctionsAccessor;
import com.explorationremix.world.density.CellSpans;
import com.explorationremix.world.density.RouterTemplate;
import com.explorationremix.world.gen.DeepMaterials;
import com.explorationremix.world.gen.FarRows;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/**
 * 0.45.7: a chunk's noise is set up from its world's template ({@link RouterTemplate}) instead of from scratch, and the
 * fill passes over the cells that are all open sky and does not work out the ones that are all rock ({@link CellSpans}).
 * And the noise of a chunk made for far land covers the rows it holds ({@link FarRows}), as the fill that reads it does,
 * and its fluids are told they belong to the deep world. The short cuts are all optional: where another mod takes over
 * one of the calls they stand in, chunks are only slower.
 */
@Mixin(NoiseChunk.class)
public abstract class NoiseChunkMixin implements CellSpans.Noise {
    @Shadow @Final private DensityFunctions.BeardifierOrMarker beardifier;
    @Shadow @Final private Aquifer aquifer;
    @Shadow @Final int cellCountXZ;
    @Shadow @Final int cellNoiseMinY;
    @Shadow @Final int cellWidth;
    @Shadow @Final int cellHeight;
    @Shadow long interpolationCounter;
    /** The world's router and this chunk's own, where the template made it. */
    @Unique private NoiseRouter er$world, er$own;

    @Shadow protected abstract DensityFunction wrapNew(DensityFunction f);

    @Redirect(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseRouter;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/NoiseRouter;"))
    private NoiseRouter er$fromTemplate(NoiseRouter router, DensityFunction.Visitor wrap, int cells, RandomState random, int x, int z, NoiseSettings noise,
                                        DensityFunctions.BeardifierOrMarker beard, NoiseGeneratorSettings settings, Aquifer.FluidPicker fluids, Blender blender) {
        RouterTemplate t = blender == Blender.empty() && RouterTemplate.enabled ? ((RouterTemplate.Owner) (Object) random).er$template(router) : null;
        if (t == null) return router.mapAll(wrap);
        int width = noise.getCellWidth();
        er$world = router;
        er$own = t.fill(this::wrapNew, Math.floorDiv(x, width) * width, Math.floorDiv(z, width) * width, cells * width + 1);
        return er$own;
    }

    /** The one node the game adds on top for each chunk: its final density with what structures add, worked out by cells. */
    @Redirect(method = "<init>", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunction;mapAll(Lnet/minecraft/world/level/levelgen/DensityFunction$Visitor;)Lnet/minecraft/world/level/levelgen/DensityFunction;"))
    private DensityFunction er$cells(DensityFunction cells, DensityFunction.Visitor wrap) {
        if (er$own == null || !(cells instanceof DensityFunctions.Marker m) || m.type() != DensityFunctions.Marker.Type.CacheAllInCell
                || !(m.wrapped() instanceof DensityFunctions.Ap2 sum) || sum.argument1() != er$own.finalDensity()
                || sum.argument2() != DensityFunctions.BeardifierMarker.INSTANCE) return cells.mapAll(wrap);
        er$cellDensity = DensityFunctions.add(sum.argument1(), beardifier);
        return wrapNew(DensityFunctionsAccessor.er$cacheAllInCell(er$cellDensity));
    }

    @Inject(method = "cachedClimateSampler", at = @At("HEAD"), cancellable = true)
    private void er$ownClimate(NoiseRouter router, List<Climate.ParameterPoint> spawn, CallbackInfoReturnable<Climate.Sampler> cir) {
        if (er$own == null || router != er$world) return;
        cir.setReturnValue(new Climate.Sampler(er$own.temperature(), er$own.vegetation(), er$own.continents(), er$own.erosion(), er$own.depth(),
                er$own.ridges(), spawn));
    }

    /** Which of this chunk's cells are all sky or all rock, once asked; and whether the one being filled is. */
    @Unique private CellSpans er$spans;
    @Unique private boolean er$spansAsked, er$open, er$rock;
    /** What the game fills a cell's densities from. */
    @Unique private DensityFunction er$cellDensity;
    /** Whether blocks are asked for by way of {@link #er$airInSky}, seen once one was: cells of sky count on it. */
    @Unique private static boolean er$asks;

    @Override
    public int er$width() { return cellCountXZ * cellWidth; }

    @Override
    public DensityFunctions.BeardifierOrMarker er$beard() { return beardifier; }

    @Inject(method = "selectCellYZ", at = @At("HEAD"), cancellable = true)
    private void er$sortCell(int y, int z, CallbackInfo ci) {
        if (!er$spansAsked) {
            er$spansAsked = true;
            if (er$cellDensity != null && er$width() == 16 && CellSpans.enabled && aquifer instanceof CellSpans.Fluids f)
                er$spans = new CellSpans(er$own.finalDensity(), beardifier, f, cellNoiseMinY, cellHeight);
        }
        if (er$spans == null) return;
        CellSpans.Kind kind = er$spans.kind(y, z);
        er$open = kind == CellSpans.Kind.SKY && er$asks;
        er$rock = kind == CellSpans.Kind.ROCK;
        if (!er$open) return;
        // what the game remembers of the last block asked must not pass for the next cell's
        interpolationCounter++;
        ci.cancel();
    }

    @Redirect(method = "selectCellYZ", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/DensityFunction;fillArray([DLnet/minecraft/world/level/levelgen/DensityFunction$ContextProvider;)V"))
    private void er$fillCell(DensityFunction density, double[] values, DensityFunction.ContextProvider blocks) {
        if (er$rock && density == er$cellDensity) Arrays.fill(values, 1);
        else density.fillArray(values, blocks);
    }

    @Redirect(method = {"updateForY", "updateForX", "updateForZ"}, require = 0,
            at = @At(value = "INVOKE", target = "Ljava/util/List;forEach(Ljava/util/function/Consumer;)V"))
    private void er$stepInCell(List<NoiseChunk.NoiseInterpolator> interpolators, Consumer<NoiseChunk.NoiseInterpolator> step) {
        if (!er$open) interpolators.forEach(step);
    }

    @Redirect(method = "getInterpolatedState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseChunk$BlockStateFiller;calculate(Lnet/minecraft/world/level/levelgen/DensityFunction$FunctionContext;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState er$airInSky(NoiseChunk.BlockStateFiller rule, DensityFunction.FunctionContext at) {
        if (er$open) return DeepMaterials.AIR;
        if (!er$asks) er$asks = true;
        return rule.calculate(at);
    }

    @ModifyArg(method = "forChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/NoiseSettings;clampToHeightAccessor(Lnet/minecraft/world/level/LevelHeightAccessor;)Lnet/minecraft/world/level/levelgen/NoiseSettings;"))
    private static LevelHeightAccessor er$farRows(LevelHeightAccessor chunk) {
        FarRows rows = FarRows.of(chunk);
        return rows != null ? rows : chunk;
    }

    @Inject(method = "forChunk", at = @At("RETURN"))
    private static void er$farFluids(ChunkAccess chunk, RandomState random, DensityFunctions.BeardifierOrMarker beardifier, NoiseGeneratorSettings settings,
                                     Aquifer.FluidPicker fluids, Blender blender, CallbackInfoReturnable<NoiseChunk> cir) {
        if (FarRows.of(chunk) != null && cir.getReturnValue().aquifer() instanceof FarRows.Fluids f) f.er$farRows();
    }
}
