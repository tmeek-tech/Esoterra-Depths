package com.explorationremix.mixin;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.density.RouterTemplate;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import javax.annotation.Nullable;

/**
 * 0.45.7: a world's terrain noise, sorted once for all its chunks ({@link RouterTemplate}); and its climate, asked place by
 * place wherever no chunk holds the biomes yet, keeps what only depends on the column.
 */
@Mixin(RandomState.class)
public abstract class RandomStateMixin implements RouterTemplate.Owner {
    @Shadow @Final private NoiseRouter router;
    @Shadow @Final private Climate.Sampler sampler;
    @Unique private volatile Climate.Sampler er$climate;
    @Unique private volatile RouterTemplate er$template;
    /** The router that could not be sorted, whose chunks keep the game's own way. */
    @Unique private volatile NoiseRouter er$unsorted;

    @Inject(method = "sampler", at = @At("HEAD"), cancellable = true)
    private void er$climate(CallbackInfoReturnable<Climate.Sampler> cir) {
        Climate.Sampler s = er$climate;
        if (s == null) {
            RouterTemplate t = er$template(router);
            er$climate = s = t == null ? sampler : new Climate.Sampler(t.asked(NoiseRouter::temperature), t.asked(NoiseRouter::vegetation),
                    t.asked(NoiseRouter::continents), t.asked(NoiseRouter::erosion), t.asked(NoiseRouter::depth), t.asked(NoiseRouter::ridges), sampler.spawnTarget());
        }
        if (RouterTemplate.enabled) cir.setReturnValue(s);
    }

    @Override
    @Nullable
    public RouterTemplate er$template(NoiseRouter router) {
        RouterTemplate t = er$template;
        if (t != null && t.source() == router) return t;
        if (router == er$unsorted) return null;
        synchronized (this) {
            t = er$template;
            if (t != null && t.source() == router) return t;
            if (router == er$unsorted) return null;
            try {
                er$template = t = new RouterTemplate(router);
                return t;
            } catch (RuntimeException e) {
                ExplorationRemix.LOGGER.warn("Another mod's terrain noise can't be sorted ahead; its chunks set it up one by one, as without this mod", e);
                er$unsorted = router;
                return null;
            }
        }
    }
}
