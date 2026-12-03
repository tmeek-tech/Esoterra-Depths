package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 0.34.6, nether gravel (Taran: "Replace gravel in the nether with a new nether gravel. It should have a similar texture
 * to gravel, be the same red as netherack, fall like gravel, and burn forever like netherack."): vanilla's gravel in
 * netherrack's reds. It falls as gravel falls (a {@link FallingBlock}), drops as gravel drops (flint now and then; its
 * loot table), and a fire lit on it never goes out, as on netherrack: it is in {@code minecraft:infiniburn_overworld},
 * which the Nether's and the End's infiniburn tags take in, so Forge's {@code isFireSource} holds in every dimension.
 * The Nether's generation makes it wherever it made gravel ({@link com.explorationremix.world.nether.NetherGravel}).
 */
public class NetherGravelBlock extends FallingBlock {
    /**
     * The falling dust under a block of it that hangs over air: its texture's average colour, as vanilla's gravel's
     * dust is its own (tools/nether_gravel.py's built look averages #6D2F2F: since 0.35.5 the "lighter" look, Taran's
     * pick, a shade lighter than netherrack's #622626 so the beaches stand out from the rock; 0.34.6's dark_gaps
     * averaged #63292A).
     */
    public static final int DUST = 0xFF6D2F2F;

    public NetherGravelBlock(Properties properties) {
        super(properties);
    }

    @Override
    public int getDustColor(BlockState state, BlockGetter level, BlockPos pos) {
        return DUST;
    }
}
