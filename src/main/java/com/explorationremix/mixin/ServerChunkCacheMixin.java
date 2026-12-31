package com.explorationremix.mixin;

import com.explorationremix.world.gen.HighFlight;
import com.mojang.datafixers.util.Either;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

/** The server does not wait for the chunks a player passes high over ({@link HighFlight}, 0.50.5). */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheMixin implements HighFlight.Chunks {
    @Shadow @Final public ServerLevel level;
    @Shadow @Final Thread mainThread;

    /** Whose step or tick the server works through, if anybody's. */
    @Unique @Nullable private ServerPlayer er$passing;
    @Unique @Nullable private HighFlight er$flight;

    @Shadow @Nullable public abstract LevelChunk getChunkNow(int x, int z);

    @Shadow @Nullable private ChunkHolder getVisibleChunkIfPresent(long at) { throw new AssertionError(); }

    @Override
    public void er$passes(@Nullable ServerPlayer player) { er$passing = player; }

    @Override
    public HighFlight er$flight() { return er$flight == null ? er$flight = new HighFlight(level) : er$flight; }

    @Inject(method = "getChunk(IILnet/minecraft/world/level/chunk/ChunkStatus;Z)Lnet/minecraft/world/level/chunk/ChunkAccess;", at = @At("HEAD"), cancellable = true)
    private void er$openAir(int x, int z, ChunkStatus status, boolean load, CallbackInfoReturnable<ChunkAccess> cir) {
        if (er$passing == null || Thread.currentThread() != mainThread || er$made(x, z, status) || !er$flight().over(er$passing, x, z)) return;
        cir.setReturnValue(load ? er$flight().air(x, z) : null);
    }

    @Inject(method = "hasChunk", at = @At("RETURN"), cancellable = true)
    private void er$notMade(int x, int z, CallbackInfoReturnable<Boolean> cir) {
        if (er$passing == null || !cir.getReturnValueZ() || Thread.currentThread() != mainThread) return;
        if (!er$made(x, z, ChunkStatus.FULL) && er$flight().over(er$passing, x, z)) cir.setReturnValue(false);
    }

    /** Whether a chunk has come so far already: asking for it then waits for nothing. */
    @Unique
    private boolean er$made(int x, int z, ChunkStatus status) {
        if (status == ChunkStatus.FULL) return getChunkNow(x, z) != null;
        ChunkHolder chunk = getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
        Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure> come = chunk == null ? null : chunk.getFutureIfPresent(status).getNow(null);
        return come != null && come.left().isPresent();
    }
}
