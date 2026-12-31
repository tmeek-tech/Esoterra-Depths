package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.LandShown;
import com.explorationremix.world.compat.PieceLand;
import com.explorationremix.world.compat.RoughBuildings;
import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.core.dependencyInjection.SingletonInjector;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import com.seibel.distanthorizons.core.wrapperInterfaces.minecraft.IMinecraftRenderWrapper;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Distant Horizons 3.3 and 3.4 load a piece of the far view again for every change of it or of one of the four round it,
 * and hand each change on to the wider pieces it lies in, up to the widest, which are loaded again as often though none
 * of them is drawn. That came to some thirty loads for each piece of new far land, and its threads do those before they
 * make any more land. Now a piece that changes again waits a while from when it was last loaded again, so that one load
 * takes in all that came meanwhile (0.49.6): a second where it is drawn, longer where nobody sees the difference (0.49.9)
 * and while more land is coming (0.50.3, er$wait). The first change is shown at once as before, and so is a piece's land
 * when it has just been made (0.49.9, {@link WideFirst}). One that shows nothing yet waits for land of its own and is not
 * loaded for that of its neighbours (0.50.3). 3.5 has its own way of doing the same. Optional: applied only when Distant
 * Horizons is installed (CompatMixinPlugin), and without it far land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhReloadsMixin {
    /** How long a piece waits to be loaded again, in ms ({@link #er$wait}). */
    @Unique private static final int ER$DRAWN = 1000, ER$STANDS_IN = 3000, ER$COMING = 5000, ER$HIDDEN = 10000, ER$BEHIND = 60000;
    @Unique private static final int ER$MANY = 4096;

    @Shadow(remap = false) @Final private ConcurrentLinkedQueue<Long> sectionsToReload;
    /** The pieces changed and not yet loaded again, and when each was last; only read and written in the tree's own tick. */
    @Unique private Set<Long> er$changed;
    @Unique private Map<Long, Long> er$loaded;
    /** Those among them that changed themselves, and not only one of the four round them; and whether that is told at all. */
    @Unique private final Set<Long> er$own = ConcurrentHashMap.newKeySet();
    @Unique private volatile boolean er$told;

    /** It loads the four pieces round a changed one again too, which buildings in the midst of it have no need of (0.50.9). */
    @Inject(method = "queuePosToReload", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void er$itsOwnChange(long pos, CallbackInfo ci) {
        RoughBuildings.Seen what = WideFirst.changed(pos);
        if (what != RoughBuildings.Seen.NOTHING) er$own.add(pos);
        er$told = true;
        if (what == null || what == RoughBuildings.Seen.EDGES) return;
        if (what == RoughBuildings.Seen.INSIDE) sectionsToReload.add(pos);
        ci.cancel();
    }

    /** Holds back the pieces whose time has not come, before it goes through the queue of those to load again. */
    @Inject(method = "reloadQueuedSections", at = @At("HEAD"), remap = false, require = 0)
    private void er$oneLoadForManyChanges(CallbackInfo ci) {
        if (er$changed == null) {
            er$changed = new LinkedHashSet<>();
            er$loaded = new HashMap<>();
        }
        for (Long pos; (pos = sectionsToReload.poll()) != null; ) er$changed.add(pos);
        long now = System.nanoTime() / 1_000_000;
        DhBlockPos2D middle = ((LodQuadTree) (Object) this).getCenterBlockPos();
        int game = SingletonInjector.INSTANCE.get(IMinecraftRenderWrapper.class).getRenderDistance() * 16;
        for (Iterator<Long> left = er$changed.iterator(); left.hasNext(); ) {
            Long pos = left.next();
            LodRenderSection piece = ((LodQuadTree) (Object) this).tryGetValue(pos);
            if (piece != null) {
                // a load under way can have read the land before it changed
                if (piece.gpuUploadInProgress()) continue;
                // one not loaded yet is about to be, with all that has come
                PieceLand land = piece instanceof LandShown shown ? shown.er$land() : null;
                boolean waitsForItsOwn = land != null && land.none() && er$told && !er$own.contains(pos);
                if (piece.gpuUploadComplete() && !waitsForItsOwn) {
                    Long last = er$loaded.get(pos);
                    boolean fresh = WideFirst.isFresh(pos, land == null || land.whole());
                    if (!fresh && last != null && now - last < er$wait(pos, piece.getRenderingEnabled(), middle, game)) continue;
                    er$loaded.put(pos, now);
                    sectionsToReload.add(pos);
                }
            }
            left.remove();
            er$own.remove(pos);
        }
        if (er$loaded.size() > ER$MANY) er$loaded.values().removeIf(last -> now - last > ER$BEHIND);
    }

    /** {@code game}: how far round the player the game draws its own land, in blocks. */
    @Unique
    private int er$wait(long pos, boolean drawn, DhBlockPos2D player, int game) {
        byte width = DhSectionPos.getDetailLevel(pos);
        boolean wide = width - DhSectionPos.SECTION_MINIMUM_DETAIL_LEVEL > ((LodQuadTree) (Object) this).calcExpectedDetailLevel(player, pos);
        // finer ones are drawn over it; should it come to be drawn itself, its time has come as well
        if (!drawn) return wide ? ER$BEHIND : ER$HIDDEN;
        // under the game's own land it changes with every chunk the game makes there, and is hardly seen
        if (width <= WideFirst.FINEST && DhSectionPos.getChebyshevSignedBlockDistance(pos, player) < game) return ER$HIDDEN;
        // the land round it is on its way as well
        if (WideFirst.isRoughComing()) return ER$COMING;
        // drawn while the finer ones are not all there
        return wide ? ER$STANDS_IN : ER$DRAWN;
    }
}
