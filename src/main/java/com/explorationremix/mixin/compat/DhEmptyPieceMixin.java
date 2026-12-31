package com.explorationremix.mixin.compat;

import com.seibel.distanthorizons.core.render.RenderThreadTaskHandler;
import com.seibel.distanthorizons.core.wrapperInterfaces.world.IClientLevelWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.nio.ByteBuffer;
import java.util.ArrayList;

/**
 * Distant Horizons looks what land a piece of its view is missing only once it has loaded the piece, and every load keeps
 * one of its few threads until the next frame, when the graphics card is given the land. So a new place began with some 600
 * loads of nothing at all, one frame for every three to six of them. Now a load that has nothing for the graphics card is
 * done at once (0.50.1). Optional: applied only when Distant Horizons is installed (CompatMixinPlugin), and without it far
 * land only comes later.
 */
@Pseudo
@Mixin(targets = "com.seibel.distanthorizons.core.dataObjects.render.bufferBuilding.LodBufferContainer", remap = false)
public abstract class DhEmptyPieceMixin {
    @Redirect(method = "tryMakeAndUploadBuffersAsync", at = @At(value = "INVOKE",
            target = "Lcom/seibel/distanthorizons/core/render/RenderThreadTaskHandler;queueRunningOnRenderThread(Ljava/lang/String;Ljava/lang/Runnable;)V"), remap = false, require = 0)
    private static void er$nothingToHandOver(RenderThreadTaskHandler frames, String name, Runnable setUp, long piece, IClientLevelWrapper level, ArrayList<ByteBuffer> solid, ArrayList<ByteBuffer> clear) {
        if (!solid.isEmpty() || !clear.isEmpty()) frames.queueRunningOnRenderThread(name, setUp);
        else setUp.run();
    }
}
