package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.ColumnQuery;
import com.explorationremix.world.gen.DeepBiomeResolver;
import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.gen.GardensSoon;
import com.explorationremix.world.gen.RoughColumns;
import com.explorationremix.world.density.GroundBeard;
import com.explorationremix.world.nether.NetherGravel;
import com.explorationremix.world.structure.BuildingLand;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;
import java.util.OptionalInt;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Routes biome placement below the pack's floor through the deep terrain, and the Upper Caves' own biomes above it; keeps
 * whole-column scans and height probes for structure placement above the pack's floor; and (0.34.6) turns the Nether's
 * surface gravel into nether gravel as soon as a chunk's surface is built. The ground round villages and outposts comes from
 * {@link BuildingLand} (0.49.4).
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
    @Redirect(method = "doCreateBiomes",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;fillBiomesFromNoise(Lnet/minecraft/world/level/biome/BiomeResolver;Lnet/minecraft/world/level/biome/Climate$Sampler;)V"))
    private void er$fillBiomes(ChunkAccess chunk, BiomeResolver resolver, Climate.Sampler sampler) {
        NoiseBasedChunkGenerator self = (NoiseBasedChunkGenerator) (Object) this;
        com.explorationremix.world.terrain.Terrain terrain = DeepWorld.terrain();
        if (terrain != null && DeepWorld.installed() && DeepWorld.isDeepGenerator(self)) {
            // (its noise is there already)
            GroundBeard ground = GroundBeard.of(chunk.getOrCreateNoiseChunk(c -> null));
            chunk.fillBiomesFromNoise(new DeepBiomeResolver(resolver, terrain, ground), sampler);
        } else {
            chunk.fillBiomesFromNoise(resolver, sampler);
        }
        // the sections a chunk of far land leaves out
        FarRows rows = FarRows.of(chunk);
        if (rows != null) rows.leaveBare(chunk, sampler);
    }

    /**
     * 0.50.6: a chunk whose shapes in the Deep Gardens are not made yet has its blocks filled in once they are; its thread
     * takes the next one meanwhile instead of waiting ({@link GardensSoon}).
     */
    @Redirect(method = "fillFromNoise", require = 0, at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<ChunkAccess> er$onceTheGardensAreThere(Supplier<ChunkAccess> fill, Executor pool, Executor back, Blender blender,
                                                                     RandomState random, StructureManager structures, ChunkAccess chunk) {
        CompletableFuture<?> shapes = pool instanceof ExecutorService ? GardensSoon.shapes(this, chunk) : null;
        return shapes == null ? CompletableFuture.supplyAsync(fill, pool) : shapes.thenApplyAsync(made -> fill.get(), pool);
    }

    /** Buildings that stand in the land have its ground run up to them, not rock heaped up under them. */
    @Redirect(method = "createNoiseChunk", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/levelgen/Beardifier;forStructuresInChunk(Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/ChunkPos;)Lnet/minecraft/world/level/levelgen/Beardifier;"))
    private Beardifier er$buildingsInTheLand(StructureManager structures, ChunkPos at) {
        Beardifier ground = BuildingLand.beard((ChunkGenerator) (Object) this, structures, at);
        return ground != null ? ground : Beardifier.forStructuresInChunk(structures, at);
    }

    /**
     * 0.34.6: the gravel the surface rules just laid in a Nether biome (the beaches by the lava sea, the patches under
     * basalt deltas and soul sand valleys) becomes nether gravel before anything else reads the chunk: Terrain Slabs then
     * lays no grey gravel slab on it, and Distant Horizons' far terrain shows it red ({@link NetherGravel}).
     */
    @Inject(method = "buildSurface(Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/StructureManager;Lnet/minecraft/world/level/biome/BiomeManager;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/blending/Blender;)V",
            at = @At("RETURN"))
    private void er$netherGravel(ChunkAccess chunk, WorldGenerationContext context, RandomState random, StructureManager structures,
                                 BiomeManager biomeManager, Registry<Biome> biomes, Blender blender, CallbackInfo ci) {
        NetherGravel.afterSurface(chunk, ((ChunkGenerator) (Object) this).getBiomeSource());
    }

    /**
     * A base column (the ruined portals' corner scans, from /locate and from each start chunk's structure step) covers
     * only the rows from the pack's floor up; the rows below read as air. The deep world's rows would cost the Deep
     * Gardens' vent decisions and block tiles round the column, seconds of work on the server thread or in the chunk
     * system's one structure queue, and no start may stand there anyway: below the floor {@link StructureMixin} lets
     * only the planned ancient cities stand, and they scan no columns. The rows kept are the same cells as before (the
     * floor is on a cell boundary), so every start that can stand stands where it did.
     */
    @ModifyArg(method = "getBaseColumn",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/NoiseBasedChunkGenerator;iterateNoiseColumn(Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/world/level/levelgen/RandomState;IILorg/apache/commons/lang3/mutable/MutableObject;Ljava/util/function/Predicate;)Ljava/util/OptionalInt;"),
            index = 0)
    private LevelHeightAccessor er$columnAboveFloor(LevelHeightAccessor height) {
        if (!DeepWorld.installed() || !DeepWorld.isDeepGenerator(this)) return height;
        int floor = DeepWorld.packFloor();
        if (height.getMinBuildHeight() >= floor || height.getMaxBuildHeight() <= floor) return height;
        return LevelHeightAccessor.create(floor, height.getMaxBuildHeight() - floor);
    }

    /** A building worked out for the rough far land is told the rough land's columns ({@link RoughColumns}, 0.50.9). */
    @Inject(method = "getBaseColumn", at = @At("HEAD"), cancellable = true)
    private void er$roughColumn(int x, int z, LevelHeightAccessor height, RandomState random, CallbackInfoReturnable<NoiseColumn> cir) {
        NoiseColumn rough = DeepWorld.installed() && DeepWorld.isDeepGenerator(this) ? RoughColumns.column(x, z, height) : null;
        if (rough != null) cir.setReturnValue(rough);
    }

    @Shadow
    private OptionalInt iterateNoiseColumn(LevelHeightAccessor height, RandomState random, int x, int z,
                                           @Nullable MutableObject<NoiseColumn> column, @Nullable Predicate<BlockState> stop) {
        throw new AssertionError();
    }

    /**
     * 0.39.5: a column search that keeps no column (another mod's search down whole columns, such as Alex's Mobs' for a
     * pupfish pond, 40 far columns as a world starts: 65 s of the server's time in Taran's game) reads the Deep Gardens
     * as plain rock where the block it looks for can be none of theirs, so it finds the same block without their vent
     * decisions and block tiles round each column. See {@link ColumnQuery}.
     */
    @Inject(method = "iterateNoiseColumn", at = @At("HEAD"))
    private void er$queryStarts(LevelHeightAccessor height, RandomState random, int x, int z, @Nullable MutableObject<NoiseColumn> column,
                                @Nullable Predicate<BlockState> stop, CallbackInfoReturnable<OptionalInt> cir) {
        ColumnQuery.begin(column == null && stop != null && DeepWorld.installed() && DeepWorld.isDeepGenerator(this)
                && ColumnQuery.passes(stop, ((NoiseBasedChunkGenerator) (Object) this).generatorSettings().value().defaultBlock()));
    }

    @ModifyVariable(method = "iterateNoiseColumn", at = @At("STORE"), ordinal = 0)
    private NoiseChunk er$queryChunk(NoiseChunk chunk, LevelHeightAccessor height) {
        ColumnQuery.bind(chunk);
        if (height instanceof FarRows && chunk.aquifer() instanceof FarRows.Fluids f) f.er$farRows();
        return chunk;
    }

    @Inject(method = "iterateNoiseColumn", at = @At("RETURN"))
    private void er$queryEnds(LevelHeightAccessor height, RandomState random, int x, int z, @Nullable MutableObject<NoiseColumn> column,
                              @Nullable Predicate<BlockState> stop, CallbackInfoReturnable<OptionalInt> cir) {
        ColumnQuery.end();
    }

    /**
     * A height probe (a structure's footing: an ocean ruin's, a shipwreck's, buried treasure's, a village's; for /locate,
     * a treasure map, a dolphin, or a chunk's structure step) reads its column from the top down to the first block that
     * stops it, which over the deep world lies above the pack's floor; the game would still work the whole column out
     * first, the deep layers' rows included. Read the rows from the floor up (the same cells, the floor being on a cell
     * boundary), and the whole column only where none of them stops it: the same height either way, without the deep
     * rows' work (a tenth of a far /locate).
     */
    @Inject(method = "getBaseHeight", at = @At("HEAD"), cancellable = true)
    private void er$baseHeightAboveFloor(int x, int z, Heightmap.Types type, LevelHeightAccessor height, RandomState random,
                                         CallbackInfoReturnable<Integer> cir) {
        if (!DeepWorld.installed() || !DeepWorld.isDeepGenerator(this)) return;
        int rough = RoughColumns.height(x, z, type);
        if (rough != Integer.MIN_VALUE) {
            cir.setReturnValue(rough);
            return;
        }
        int floor = DeepWorld.packFloor();
        if (height.getMinBuildHeight() >= floor || height.getMaxBuildHeight() <= floor) return;
        OptionalInt top = iterateNoiseColumn(LevelHeightAccessor.create(floor, height.getMaxBuildHeight() - floor), random, x, z, null, type.isOpaque());
        if (top.isPresent()) cir.setReturnValue(top.getAsInt());
    }
}
