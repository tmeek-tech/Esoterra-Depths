package com.explorationremix.mixin.accessor;

import it.unimi.dsi.fastutil.objects.ObjectListIterator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.pools.JigsawJunction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The structures' pieces that shape a chunk's ground. Whoever goes through them leaves them wound back to the start. */
@Mixin(Beardifier.class)
public interface BeardifierAccessor {
    @Accessor("pieceIterator") ObjectListIterator<Beardifier.Rigid> er$pieces();
    @Accessor("junctionIterator") ObjectListIterator<JigsawJunction> er$junctions();
}
