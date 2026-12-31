package com.explorationremix.mixin.compat;

import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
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
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Distant Horizons 3.3 and 3.4 load a piece of the far view again for every change of it or of one of the four round it,
 * and hand each change on to the wider pieces it lies in, up to the widest, which are loaded again as often though none
 * of them is drawn. That came to some thirty loads for each piece of new far land, and its threads do those before they
 * make any more land. Now a piece that changes again waits until a second has passed since it was last loaded again, one
 * that is not drawn ten, so that one load takes in all that came meanwhile (0.49.6). The first change is shown at once
 * as before. 3.5 has its own way of doing the same. Optional: applied only when Distant Horizons is installed
 * (CompatMixinPlugin), and without it far land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhReloadsMixin {
    /** How long a piece waits to be loaded again, in ms: while it is drawn, and while it is not. */
    @Unique private static final int ER$DRAWN = 1000, ER$HIDDEN = 10000;
    @Unique private static final int ER$MANY = 4096;

    @Shadow(remap = false) @Final private ConcurrentLinkedQueue<Long> sectionsToReload;
    /** The pieces changed and not yet loaded again, and when each was last; only read and written in the tree's own tick. */
    @Unique private Set<Long> er$changed;
    @Unique private Map<Long, Long> er$loaded;

    /** Holds back the pieces whose time has not come, before it goes through the queue of those to load again. */
    @Inject(method = "reloadQueuedSections", at = @At("HEAD"), remap = false, require = 0)
    private void er$oneLoadForManyChanges(CallbackInfo ci) {
        if (er$changed == null) {
            er$changed = new LinkedHashSet<>();
            er$loaded = new HashMap<>();
        }
        for (Long pos; (pos = sectionsToReload.poll()) != null; ) er$changed.add(pos);
        long now = System.nanoTime() / 1_000_000;
        for (Iterator<Long> left = er$changed.iterator(); left.hasNext(); ) {
            Long pos = left.next();
            LodRenderSection piece = ((LodQuadTree) (Object) this).tryGetValue(pos);
            if (piece != null) {
                // a load under way can have read the land before it changed
                if (piece.gpuUploadInProgress()) continue;
                // one not loaded yet is about to be, with all that has come
                if (piece.gpuUploadComplete()) {
                    Long last = er$loaded.get(pos);
                    if (last != null && now - last < (piece.getRenderingEnabled() ? ER$DRAWN : ER$HIDDEN)) continue;
                    er$loaded.put(pos, now);
                    sectionsToReload.add(pos);
                }
            }
            left.remove();
        }
        if (er$loaded.size() > ER$MANY) er$loaded.values().removeIf(last -> now - last > ER$HIDDEN);
    }
}
