package com.explorationremix.world.compat;

import javax.annotation.Nullable;

/** A piece of Distant Horizons' far land in the game's view, which knows where it had land when it was last loaded (mixin.compat.DhShowsWiderMixin, 0.49.9). */
public interface LandShown {
    /** Null before it is loaded, and outside the player's own deep world. */
    @Nullable PieceLand er$land();
}
