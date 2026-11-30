package com.explorationremix.mixin.accessor;

import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * A block's name key (its description id, worked out from its id the first time it is asked and kept): Native Gold
 * gives vanilla's gold ores keys of this mod's own (NativeGoldFeature.rename).
 */
@Mixin(Block.class)
public interface BlockAccessor {
    @Accessor("descriptionId") void er$setDescriptionId(String id);
}
