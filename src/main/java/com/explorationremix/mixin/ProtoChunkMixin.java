package com.explorationremix.mixin;

import com.explorationremix.world.gen.FarRows;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

/**
 * 0.45.7: a chunk Distant Horizons makes for its far land holds only the rows that can be seen ({@link FarRows}): it is
 * generated in them alone, and nothing is written outside them. The world's own chunks never have rows of their own.
 */
@Mixin(ProtoChunk.class)
public abstract class ProtoChunkMixin implements FarRows.Owner {
    @Unique @Nullable private FarRows er$farRows;

    @Override
    public FarRows er$farRows() { return er$farRows; }

    @Inject(method = "<init>(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/UpgradeData;Lnet/minecraft/world/level/LevelHeightAccessor;Lnet/minecraft/core/Registry;Lnet/minecraft/world/level/levelgen/blending/BlendingData;)V",
            at = @At("RETURN"))
    private void er$takeFarRows(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor level, Registry<Biome> biomes, @Nullable BlendingData blending, CallbackInfo ci) {
        // an exact match: the stand-in for a finished chunk (ImposterProtoChunk) is whole
        if ((Object) getClass() == ProtoChunk.class) er$farRows = FarRows.wanted(level);
    }

    @Inject(method = "getHeightAccessorForGeneration", at = @At("HEAD"), cancellable = true)
    private void er$onlyFarRows(CallbackInfoReturnable<LevelHeightAccessor> cir) {
        if (er$farRows != null) cir.setReturnValue(er$farRows);
    }

    @Inject(method = "setBlockState", at = @At("HEAD"), cancellable = true)
    private void er$notOutsideFarRows(BlockPos pos, BlockState state, boolean moving, CallbackInfoReturnable<BlockState> cir) {
        if (er$farRows != null && !er$farRows.holds(pos.getY())) cir.setReturnValue(Blocks.VOID_AIR.defaultBlockState());
    }
}
