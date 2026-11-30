package com.explorationremix.block;

import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.MultifaceSpreader;

/**
 * Claw marks a Mossback raked into the rock round its den (0.28.6, world.feature.DenLairFeature): a sheet over a face
 * of the rock, as glow lichen lies, on any of a block's faces. It never spreads (no bone meal grows it) and drops
 * nothing; anything placed in its block takes its place.
 */
public class ClawMarksBlock extends MultifaceBlock {
    private final MultifaceSpreader spreader = new MultifaceSpreader(this);

    public ClawMarksBlock(Properties properties) {
        super(properties);
    }

    @Override
    public MultifaceSpreader getSpreader() { return spreader; }
}
