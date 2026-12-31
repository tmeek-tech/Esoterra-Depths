package com.explorationremix.mixin;

import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.gen.GardensSoon;
import com.explorationremix.world.nether.NetherGravel;
import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.structure.BuiltLand;
import com.explorationremix.world.surface.land.LandBefore;
import com.explorationremix.world.surface.land.LoosePlants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Collection;
import java.util.Set;

/**
 * 0.34.6: once a chunk's features and structures are placed, the gravel they wrote in a Nether biome becomes nether
 * gravel, in this chunk and the eight beside it that its features may write to ({@link NetherGravel}).
 *
 * <p>0.46.1: and on the overworld's surface the plants that lost what they grew on are taken away ({@link LoosePlants}).
 *
 * <p>0.49.4: a chunk is told of the buildings whose slopes reach it, too ({@link BuildingLand}).
 *
 * <p>0.50.1: a far chunk made in some rows alone ({@link FarRows}) takes the features of the biomes in those rows. Next to
 * chunks of the game's own, which hold every layer, it ran those of all the layers below too, and some of these plan their
 * whole layer round the chunk first: seconds of work for nothing.
 *
 * <p>0.50.6: a new chunk that begins has the Deep Gardens' shapes it will stand in begun, too ({@link GardensSoon}).
 *
 * <p>0.50.7: and while its features are laid, those that look beyond its edge are told which chunk it is ({@link BuiltLand}).
 *
 * <p>0.50.8: how high its land lies before that is kept for the chunks made beside it later ({@link LandBefore}).
 */
@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorMixin {
    @Inject(method = "applyBiomeDecoration", at = @At("HEAD"))
    private void er$whichChunk(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        BuiltLand.begins(level, chunk.getPos());
        LandBefore.begins(level, chunk);
    }

    @Inject(method = "applyBiomeDecoration", at = @At("RETURN"))
    private void er$netherGravel(WorldGenLevel level, ChunkAccess chunk, StructureManager structures, CallbackInfo ci) {
        NetherGravel.afterFeatures(level, chunk, ((ChunkGenerator) (Object) this).getBiomeSource());
        LoosePlants.afterFeatures(level, chunk);
        BuiltLand.done();
    }

    @Redirect(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z"))
    private boolean er$ofItsRows(Set<Holder<Biome>> biomes, Collection<?> known, WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        FarRows rows = FarRows.of(chunk);
        if (rows != null) rows.biomesRound(biomes, level, chunk.getPos());
        return biomes.retainAll(known);
    }

    @Inject(method = "createStructures", at = @At("HEAD"))
    private void er$gardensSoon(RegistryAccess access, ChunkGeneratorStructureState state, StructureManager structures, ChunkAccess chunk,
                                StructureTemplateManager templates, CallbackInfo ci) {
        GardensSoon.begins(this, chunk);
    }

    @Inject(method = "createReferences", at = @At("TAIL"))
    private void er$slopesNear(WorldGenLevel level, StructureManager structures, ChunkAccess chunk, CallbackInfo ci) {
        BuildingLand.reach(level, structures, chunk, (ChunkGenerator) (Object) this);
    }
}
