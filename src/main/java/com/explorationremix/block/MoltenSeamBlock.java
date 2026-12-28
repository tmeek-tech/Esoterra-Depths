package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Metal with molten seams through it (0.47.0, the Nickel Falls' streams): it burns whoever stands on it as magma does, and
 * drips where it hangs over open air.
 */
public class MoltenSeamBlock extends Block {
    public MoltenSeamBlock(Properties properties) { super(properties); }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!entity.isSteppingCarefully() && entity instanceof LivingEntity living && !EnchantmentHelper.hasFrostWalker(living)) {
            entity.hurt(level.damageSources().hotFloor(), 1);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(12) != 0 || !level.getBlockState(pos.below()).isAir()) return;
        level.addParticle(ParticleTypes.DRIPPING_LAVA, pos.getX() + 0.2 + 0.6 * random.nextDouble(), pos.getY() - 0.05, pos.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0, 0);
    }
}
