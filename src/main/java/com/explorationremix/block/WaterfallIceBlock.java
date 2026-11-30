package com.explorationremix.block;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The clear ice of a frozen fall (0.26.6, Taran: "Can you make it so that lakes and waterfalls in ice caves are
 * frozen?"): where a cold cave's water would have run, frozen as it fell (world.terrain.FrozenWater). See-through and as
 * slippery as vanilla's ice, streaked down its length with the water's run, but it never melts: it takes no random
 * ticks, so no torch or glowing plant thaws it, and broken it leaves nothing behind (vanilla's ice leaves water), so no
 * fall ever starts running out of a cave wall. Silk touch gives vanilla's ice. Its faces against itself and against
 * vanilla's ice are left out, as vanilla's ice leaves out its own, so a fall frozen onto a frozen lake reads as one piece.
 */
public class WaterfallIceBlock extends HalfTransparentBlock {
    public WaterfallIceBlock(Properties properties) { super(properties); }

    @Override
    public boolean skipRendering(BlockState state, BlockState adjacent, Direction side) {
        return adjacent.is(Blocks.ICE) || super.skipRendering(state, adjacent, side);
    }
}
