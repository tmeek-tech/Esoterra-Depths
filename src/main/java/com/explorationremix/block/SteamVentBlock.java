package com.explorationremix.block;

import com.explorationremix.registry.ERParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A dry fissure at a hot pool or between basalt columns. No block entity, fire or damaging contact. */
public final class SteamVentBlock extends Block {
    public SteamVentBlock(Properties properties) { super(properties); }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!level.isEmptyBlock(pos.above())) return;
        for (int i = 0; i < 3; i++) {
            level.addParticle(ERParticles.STEAM.get(), pos.getX() + 0.25 + random.nextDouble() * 0.5,
                    pos.getY() + 1.05 + i * 0.25, pos.getZ() + 0.25 + random.nextDouble() * 0.5, 0, 0, 0);
        }
    }
}
