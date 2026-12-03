package com.explorationremix.mixin;

import com.explorationremix.world.feature.StoneChests;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.MonsterRoomFeature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * A dungeon's chests are mossy stone brick chests (0.36.3, Taran: "Can you have jungle temples and dungeons use mossy
 * stone brick chests?"). The dungeon places them itself, as a feature rather than a structure, so the chest is changed
 * where it is made: the state vanilla turns to face the room is the mossy chest's ({@link StoneChests#dungeonChest}),
 * and the dungeon's loot table is then set on it as on the wooden one.
 */
@Mixin(MonsterRoomFeature.class)
public abstract class MonsterRoomFeatureMixin {
    @ModifyArg(method = "place(Lnet/minecraft/world/level/levelgen/feature/FeaturePlaceContext;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/structure/StructurePiece;reorient(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/level/block/state/BlockState;"),
            index = 2)
    private BlockState er$mossyChest(BlockState chest) {
        return StoneChests.dungeonChest(chest);
    }
}
