package com.explorationremix.block;

import com.explorationremix.registry.ERParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** A cluster of crystals (0.47.0) that light catches on now and then, in its own colour. */
public class GlintingClusterBlock extends AmethystClusterBlock {
    private final int color, rarity;

    /** One look in {@code rarity} at the block near a player makes a glint of the colour {@code color}. */
    public GlintingClusterBlock(int height, int offset, int color, int rarity, Properties properties) {
        super(height, offset, properties);
        this.color = color;
        this.rarity = rarity;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(rarity) != 0) return;
        AABB box = state.getShape(level, pos).bounds();
        glint(level, pos.getX() + box.minX + (box.maxX - box.minX) * random.nextDouble(), pos.getY() + box.minY + (box.maxY - box.minY) * random.nextDouble(),
                pos.getZ() + box.minZ + (box.maxZ - box.minZ) * random.nextDouble(), color);
    }

    static void glint(Level level, double x, double y, double z, int color) {
        level.addParticle(ERParticles.GLINT.get(), x, y, z, ((color >> 16) & 255) / 255.0, ((color >> 8) & 255) / 255.0, (color & 255) / 255.0);
    }
}
