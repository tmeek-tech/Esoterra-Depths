package com.explorationremix.mixin;

import com.explorationremix.world.feature.RuneStoneStructures;
import com.explorationremix.world.feature.StoneChests;
import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.terrain.BuildingGround;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Once a structure's pieces are built in a chunk, a stronghold's or an ancient city's rune stones go into that chunk's
 * share of its walls (0.23.1, {@link RuneStoneStructures}), and an ancient city's chests there become stone chests
 * (0.30.0, {@link StoneChests}), as do a bastion's, a fortress's, an end city's, a desert pyramid's and an ocean ruin's,
 * each of its own stone (0.34.8), and a jungle temple's (0.36.3).
 *
 * <p>0.49.4: a start keeps the ground worked out for what it builds ({@link BuildingLand}).
 */
@Mixin(StructureStart.class)
public abstract class StructureStartMixin implements BuildingLand.Holder {
    @Unique private volatile BuildingGround er$ground;

    @Override
    public BuildingGround er$ground() { return er$ground; }

    @Override
    public void er$ground(BuildingGround ground) { er$ground = ground; }

    /** The chests in the chunk before the structure's pieces are built there, which stay as they are (StoneChests). */
    @Inject(method = "placeInChunk", at = @At("HEAD"))
    private void er$chestsBefore(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
                                 ChunkPos chunkPos, CallbackInfo ci) {
        StoneChests.building((StructureStart) (Object) this, level, box, chunkPos);
    }

    @Inject(method = "placeInChunk", at = @At("TAIL"))
    private void er$runeStones(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
                               ChunkPos chunkPos, CallbackInfo ci) {
        RuneStoneStructures.placed((StructureStart) (Object) this, level, box, chunkPos);
        StoneChests.placed((StructureStart) (Object) this, level, box, chunkPos);
    }
}
