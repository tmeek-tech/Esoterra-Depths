package com.explorationremix.mixin;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Every block a feature or structure writes while the world generates goes through {@code WorldGenRegion#setBlock}:
 * this keeps Terrain Slabs' laid slabs true to the ground they lie on ({@link TerrainSlabsCompat}; nothing without
 * Terrain Slabs).
 *
 * <p>0.51.0: and every block a feature asks for goes through {@code getBlockState}, which looked up its chunk by way of four
 * methods and that chunk's state of making, though it takes one in any state. That was a seventh of all the features' work;
 * the chunk is now taken straight from the region's own list.
 */
@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionMixin {
    /** How many chunks from its centre the region may write to (one, for features). */
    @Shadow @Final private int writeRadiusCutoff;
    @Shadow @Final private int size;
    /** The region's chunks, row by row, from the one at (er$x, er$z); none in another mod's kind of region, which may keep its own. */
    @Unique private ChunkAccess[] er$chunks;
    @Unique private int er$x, er$z;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void er$takeChunks(ServerLevel level, List<ChunkAccess> chunks, ChunkStatus status, int writes, CallbackInfo ci) {
        if ((Object) getClass() != WorldGenRegion.class) return;
        er$x = chunks.get(0).getPos().x;
        er$z = chunks.get(0).getPos().z;
        er$chunks = chunks.toArray(new ChunkAccess[0]);
    }

    @Redirect(method = "getBlockState", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/WorldGenRegion;getChunk(II)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
    private ChunkAccess er$chunkOf(WorldGenRegion region, int x, int z) {
        int i = x - er$x, j = z - er$z;
        return er$chunks != null && i >= 0 && j >= 0 && i < size && j < size ? er$chunks[i + j * size] : region.getChunk(x, z);
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    private void er$refuseSlab(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if (TerrainSlabsCompat.on() && !TerrainSlabsCompat.allow((WorldGenRegion) (Object) this, pos, state)) cir.setReturnValue(false);
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void er$slabsFollow(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if (TerrainSlabsCompat.on() && cir.getReturnValueZ()) {
            TerrainSlabsCompat.written((WorldGenRegion) (Object) this, pos, state, writeRadiusCutoff);
        }
    }
}
