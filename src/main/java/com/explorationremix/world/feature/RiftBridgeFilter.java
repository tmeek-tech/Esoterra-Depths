package com.explorationremix.world.feature;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Keeps a feature to the spots that hang right under one of the Blue Reaches' bridges ({@code under} true), or to the
 * spots that do not (false): the block over the spot is a bridge's rock, a natural bridge across the Deep Blue Rift, an
 * arch of its ledge path where the path crosses open air, or a tunnel's arch over a noise rift; since 0.33.7 also a
 * block within a block and a half of it, where the interpolation left an arch's underside a block low
 * ({@link Terrain#underRiftBridge}). 0.33.5, Taran: "Can you make the bridges in Deep Blue Rifts look more natural and
 * less messy?" The rift's glow vines had hung in long curtains under every bridge; now a few short strands do (Taran's
 * card: "A few short strands"). Put it after the ceiling scan, so it judges the spot the vine hangs from. Without the
 * deep world no spot is under a bridge.
 */
public final class RiftBridgeFilter extends PlacementFilter {
    public static final Codec<RiftBridgeFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.BOOL.fieldOf("under").forGetter(RiftBridgeFilter::under)
    ).apply(i, RiftBridgeFilter::new));

    private final boolean under;

    public RiftBridgeFilter(boolean under) {
        this.under = under;
    }

    public boolean under() { return under; }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        boolean bridge = t != null && t.underRiftBridge(pos.getX(), pos.getY(), pos.getZ());
        return bridge == under;
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.RIFT_BRIDGE.get(); }
}
