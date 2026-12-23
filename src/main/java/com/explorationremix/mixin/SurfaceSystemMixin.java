package com.explorationremix.mixin;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.ChunkBiomes;
import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.SubBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.function.Function;

/**
 * 0.42.0 (biome overhaul, Phase 4): the pack's surface rules name biomes one by one ("in a desert, sand"), so a
 * sub-biome is unknown land to them and gets their default, grass on dirt. That suits the grasslands and was left so
 * for the temperate and cold lands, but a Dune Sea on turf is no desert. Where a sub-biome's file says
 * {@code parent_ground}, the rules are shown its parent instead: the surface they build, and the top material a carver
 * asks for, are the parent's, whichever overhaul's rules are in the pack. Nothing else sees the swap: the chunk keeps
 * the sub-biome, and so do features, colours, spawns and the map.
 */
@Mixin(SurfaceSystem.class)
public abstract class SurfaceSystemMixin {
    @ModifyArg(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;<init>(Lnet/minecraft/world/level/levelgen/SurfaceSystem;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Ljava/util/function/Function;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;)V"), index = 4)
    private Function<BlockPos, Holder<Biome>> er$parentsGround(Function<BlockPos, Holder<Biome>> biomes) {
        return er$grounds(biomes);
    }

    @ModifyArg(method = "topMaterial", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/SurfaceRules$Context;<init>(Lnet/minecraft/world/level/levelgen/SurfaceSystem;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/levelgen/NoiseChunk;Ljava/util/function/Function;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/WorldGenerationContext;)V"), index = 4)
    private Function<BlockPos, Holder<Biome>> er$parentsTopMaterial(Function<BlockPos, Holder<Biome>> biomes) {
        return er$grounds(biomes);
    }

    /** 0.45.7: the biomes round the chunk are asked for once, not for every block ({@link ChunkBiomes}). */
    @ModifyVariable(method = "buildSurface", at = @At("HEAD"), argsOnly = true)
    private BiomeManager er$askOnce(BiomeManager biomes, RandomState random, BiomeManager same, Registry<Biome> registry, boolean legacy,
                                    WorldGenerationContext context, ChunkAccess chunk, NoiseChunk noise, SurfaceRules.RuleSource rules) {
        return ChunkBiomes.of(biomes, chunk);
    }

    /**
     * 0.45.7: a chunk of far land is dressed down to the lowest row it holds ({@link FarRows}), not on through the empty
     * rows below. Optional: without it those rows are read as air, one by one.
     */
    @Redirect(method = "buildSurface", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/ChunkAccess;getMinBuildHeight()I"), require = 0)
    private int er$farRowsOnly(ChunkAccess chunk) {
        FarRows rows = FarRows.of(chunk);
        return rows != null ? rows.getMinBuildHeight() : chunk.getMinBuildHeight();
    }

    @Unique
    private static Function<BlockPos, Holder<Biome>> er$grounds(Function<BlockPos, Holder<Biome>> biomes) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        SubBiomes subs = oracle == null ? null : oracle.subBiomes();
        if (subs == null || !subs.sharesGround()) return biomes;
        return pos -> subs.ground(biomes.apply(pos));
    }
}
