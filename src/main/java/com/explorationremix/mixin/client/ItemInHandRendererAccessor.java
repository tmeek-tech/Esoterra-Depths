package com.explorationremix.mixin.client;

import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * How far up the off hand's item is in first person (1 up, 0 out of view), which the game keeps to itself: an axe's
 * slam, both hands on the axe, dips it out of view as vanilla lowers a hand whose item changes (SwingClient).
 */
@Mixin(ItemInHandRenderer.class)
public interface ItemInHandRendererAccessor {
    /** Where it was at the start of this tick (the game's own tick has just moved it on from there). */
    @Accessor("oOffHandHeight")
    float explorationremix$offHandHeightBefore();

    @Accessor("offHandHeight")
    void explorationremix$setOffHandHeight(float height);
}
