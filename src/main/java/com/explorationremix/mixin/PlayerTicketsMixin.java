package com.explorationremix.mixin;

import com.explorationremix.mixin.accessor.GraphLevelAccessor;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongArrays;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Whoever comes to new land gets the chunks next to them first (0.50.5). The game works on four places of a player's view at
 * a time, each until the 25 chunks round it are whole, and takes the nearest of those it knows of. But as a player arrives
 * it is told of their whole view in no order, and the first four it hears of are gone for at once: any four, often at the
 * view's edge. Where chunks are deep and take their time, the player stood on nothing until one of those was done.
 */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
public abstract class PlayerTicketsMixin {
    @Redirect(method = "runAllUpdates", require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lit/unimi/dsi/fastutil/longs/LongSet;iterator()Lit/unimi/dsi/fastutil/longs/LongIterator;"))
    private LongIterator er$nearestFirst(LongSet places) {
        long[] all = places.toLongArray();
        LongArrays.mergeSort(all, (a, b) -> Integer.compare(((GraphLevelAccessor) this).er$level(a), ((GraphLevelAccessor) this).er$level(b)));
        return LongArrayList.wrap(all).iterator();
    }
}
