package com.explorationremix.mixin.compat;

import com.explorationremix.world.compat.LandShown;
import com.explorationremix.world.compat.WideFirst;
import com.seibel.distanthorizons.core.file.fullDatafile.V2.FullDataSourceProviderV2;
import com.seibel.distanthorizons.core.level.IDhClientLevel;
import com.seibel.distanthorizons.core.level.IDhServerLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import com.seibel.distanthorizons.core.render.QuadTree.QuadTreeTickNodeHolder;
import com.seibel.distanthorizons.core.util.objects.quadTree.QuadNode;
import com.seibel.distanthorizons.core.util.objects.quadTree.QuadTree;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Distant Horizons' view asks for each place that is missing in it at the width it is seen at. Here it asks before that for
 * a wide piece, where the place shows nothing yet, and for those before all others ({@link WideFirst}, 0.49.9). Optional:
 * applied only when Distant Horizons is installed (CompatMixinPlugin), and without it the order is its own.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhWideFirstMixin {
    /** While its queue is full it looks for new places this often, in ns: wide pieces go in all the same. */
    @Unique private static final long ER$LOOK = 250_000_000L;

    @Shadow(remap = false) @Final private IDhClientLevel level;
    @Shadow(remap = false) @Final private FullDataSourceProviderV2 fullDataSourceProvider;
    /** The widest pieces of the view, counted from the finest. */
    @Shadow(remap = false) private byte minRootRenderDetailLevel;
    /** Pieces to ask for, and those asked for and not made yet. */
    @Shadow(remap = false) @Final private Set<Long> missingGenerationPosSet;
    @Shadow(remap = false) @Final private Set<Long> queuedGenerationPosSet;
    /** The pieces at the width their place is seen at that are not drawn, as a wider one shows more than they do. */
    @Unique private final List<QuadNode<LodRenderSection>> er$covered = new ArrayList<>();
    /** How many rough ones are still ahead in the round through the missing pieces. */
    @Unique private int er$roughAhead;
    @Unique private long er$looked;

    @Inject(method = "<init>", at = @At("RETURN"), remap = false, require = 0)
    private void er$newView(CallbackInfo ci) { WideFirst.begin(); }

    @Inject(method = "updateAllRenderSections", at = @At("HEAD"), remap = false, require = 0)
    private void er$newRound(DhBlockPos2D around, CallbackInfo ci) { er$covered.clear(); }

    @Inject(method = "onDesiredDetailLevel", at = @At("RETURN"), remap = false, require = 0)
    private void er$noteCovered(QuadNode<LodRenderSection> node, QuadNode<LodRenderSection> wider, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && node.value instanceof LandShown piece && piece.er$land() != null) er$covered.add(node);
    }

    /** It asks for what is missing in the pieces it draws; those a wider one is drawn for are to come too. */
    @Redirect(method = "updateAllRenderSections", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/QuadTree/QuadTreeTickNodeHolder;getWorldGenNodesNearToFar(Lcom/seibel/distanthorizons/core/pos/blockPos/DhBlockPos2D;)Ljava/util/ArrayList;"),
            remap = false, require = 0)
    private ArrayList<QuadNode<LodRenderSection>> er$coveredOnesToo(QuadTreeTickNodeHolder nodes, DhBlockPos2D around) {
        ArrayList<QuadNode<LodRenderSection>> all = nodes.getWorldGenNodesNearToFar(around);
        all.addAll(er$covered);
        if (WideFirst.on()) {
            er$dropWhatIsLeftBehind(around);
            for (QuadNode<LodRenderSection> node : all) if (WideFirst.isDue(node.sectionPos)) node.value.queuedMissingSectionsForRetrieval = false;
        }
        return all;
    }

    @Shadow(remap = false) public abstract byte calcExpectedDetailLevel(DhBlockPos2D around, long piece);

    /**
     * It never forgets a piece it has asked for: those a player who moves on has left behind, or come so near to that the view
     * wants finer ones, stood before the land round them. Those not begun yet are dropped here, and asked for anew when the
     * view comes back to them.
     */
    @Unique
    @SuppressWarnings("unchecked")
    private void er$dropWhatIsLeftBehind(DhBlockPos2D around) {
        Set<Long> gone = new HashSet<>();
        for (long piece : missingGenerationPosSet) if (!er$isWanted(around, piece)) gone.add(piece);
        for (long piece : queuedGenerationPosSet) if (!er$isWanted(around, piece)) gone.add(piece);
        if (gone.isEmpty()) return;
        fullDataSourceProvider.removeRetrievalRequestIf(gone::contains);
        for (long piece : gone) {
            missingGenerationPosSet.remove(piece);
            WideFirst.drop(piece);
            QuadNode<LodRenderSection> node = ((QuadTree<LodRenderSection>) (Object) this).tryGetNode(piece);
            if (node != null && node.value != null) node.value.queuedMissingSectionsForRetrieval = false;
        }
    }

    /** Whether the view wants a piece: it shows its place at this width, or in finer ones that it stands in for ({@link WideFirst#isFirst}). */
    @Unique
    private boolean er$isWanted(DhBlockPos2D around, long piece) {
        return er$isShownFiner(around, DhSectionPos.getParentPos(piece)) && (!er$isShownFiner(around, piece) || WideFirst.isFirst(piece));
    }

    /** Whether the view, as it is seen from {@code around}, shows the place of a piece in finer ones. */
    @Unique
    private boolean er$isShownFiner(DhBlockPos2D around, long piece) {
        return DhSectionPos.getDetailLevel(piece) > WideFirst.FINEST + Math.min(calcExpectedDetailLevel(around, piece), minRootRenderDetailLevel);
    }

    @Inject(method = "tryQueuePosForRetrieval", at = @At("HEAD"), remap = false, require = 0)
    private void er$askWide(long piece, CallbackInfo ci) {
        if (!(level instanceof IDhServerLevel own)) return;
        if (WideFirst.look(own, piece) && !queuedGenerationPosSet.contains(piece)) missingGenerationPosSet.add(piece);
        long wide = WideFirst.before(own, piece);
        if (wide == 0) return;
        WideFirst.ask(wide);
        if (!queuedGenerationPosSet.contains(wide)) missingGenerationPosSet.add(wide);
    }

    @Redirect(method = "startQueuedRetrievalTasks", at = @At(value = "INVOKE", target = "Ljava/util/ArrayList;sort(Ljava/util/Comparator;)V"),
            remap = false, require = 0)
    private void er$inTurn(ArrayList<Long> missing, Comparator<Long> nearest) {
        // some are made while it sorts
        Map<Long, Integer> turns = new HashMap<>();
        for (Long piece : missing) turns.put(piece, WideFirst.turn(piece));
        er$roughAhead = (int) turns.values().stream().filter(turn -> turn < WideFirst.ROUGH_TURNS).count();
        // then what is under one wide piece, nearest first, as it is drawn once all of it is there
        missing.sort(WideFirst.on() ? Comparator.<Long, Integer>comparing(turns::get).thenComparing(WideFirst::over, nearest).thenComparing(nearest) : nearest);
        if (level instanceof IDhServerLevel own && WideFirst.here(own)) WideFirst.left(missing.size() + queuedGenerationPosSet.size());
    }

    /** It asks this before each piece in turn: rough ones need no room in the queue, or those waiting for their chunks would keep them out. */
    @Redirect(method = "startQueuedRetrievalTasks", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/file/fullDatafile/V2/FullDataSourceProviderV2;canQueueRetrievalNow()Z"), remap = false, require = 0)
    private boolean er$roomForRough(FullDataSourceProviderV2 land) { return er$roughAhead-- > 0 && WideFirst.on() || land.canQueueRetrievalNow(); }

    @Redirect(method = "updateAllRenderSections", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/file/fullDatafile/V2/FullDataSourceProviderV2;canQueueRetrievalNow()Z"), remap = false, require = 0)
    private boolean er$lookAllTheSame(FullDataSourceProviderV2 land) {
        if (land.canQueueRetrievalNow()) return true;
        long now = System.nanoTime();
        if (now - er$looked < ER$LOOK || !WideFirst.on()) return false;
        er$looked = now;
        return true;
    }
}
