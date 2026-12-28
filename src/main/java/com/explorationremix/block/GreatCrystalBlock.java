package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystBlock;
import net.minecraft.world.level.block.state.BlockState;

/** A block of one of the Kunzite Halls' great crystals (0.47.0): it rings as a block of amethyst does, and light catches on it. */
public class GreatCrystalBlock extends AmethystBlock {
    private final int glint;

    /** {@code glint}: the colour of the light that catches on it. */
    public GreatCrystalBlock(int glint, Properties properties) {
        super(properties);
        this.glint = glint;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(12) != 0) return;
        Direction d = Direction.getRandom(random);
        if (!level.getBlockState(pos.relative(d)).isAir()) return;
        double x = random.nextDouble(), y = random.nextDouble(), z = random.nextDouble();
        GlintingClusterBlock.glint(level, pos.getX() + (d.getStepX() == 0 ? x : 0.5 + 0.56 * d.getStepX()), pos.getY() + (d.getStepY() == 0 ? y : 0.5 + 0.56 * d.getStepY()),
                pos.getZ() + (d.getStepZ() == 0 ? z : 0.5 + 0.56 * d.getStepZ()), glint);
    }
}
