package com.explorationremix.mixin.client;

import net.minecraft.client.renderer.ItemInHandRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * How far up each hand's item is in first person (1 up, 0 out of view), which the game keeps to itself: an axe's slam,
 * both hands on the axe, dips the off hand's item out of view as vanilla lowers a hand whose item changes (SwingClient);
 * a shield a Mossback's jaws won't let up dips and comes back (JawsClient, 2026-12-02).
 */
@Mixin(ItemInHandRenderer.class)
public interface ItemInHandRendererAccessor {
    /** Where it was at the start of this tick (the game's own tick has just moved it on from there). */
    @Accessor("oOffHandHeight")
    float explorationremix$offHandHeightBefore();

    @Accessor("offHandHeight")
    float explorationremix$offHandHeight();

    @Accessor("offHandHeight")
    void explorationremix$setOffHandHeight(float height);

    @Accessor("mainHandHeight")
    float explorationremix$mainHandHeight();

    @Accessor("mainHandHeight")
    void explorationremix$setMainHandHeight(float height);
}
