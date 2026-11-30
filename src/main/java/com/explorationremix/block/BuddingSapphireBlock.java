package com.explorationremix.block;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.AmethystBlock;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BuddingAmethystBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * Budding sapphire (0.27.2): budding amethyst's twin, in patches in the Sapphire Geodes' lining. On one random tick
 * in five it picks a side; a small bud starts there in air or in still water, and a bud already facing out that side
 * grows a size, small to medium to large to a cluster. A pickaxe breaks it for nothing, silk touch included, and a
 * piston breaks it, as budding amethyst.
 */
public class BuddingSapphireBlock extends AmethystBlock {
    private static final Direction[] DIRECTIONS = Direction.values();

    public BuddingSapphireBlock(Properties properties) { super(properties); }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(5) != 0) return;
        Direction side = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
        BlockPos at = pos.relative(side);
        BlockState there = level.getBlockState(at);
        Block next = null;
        if (BuddingAmethystBlock.canClusterGrowAtState(there)) next = ERBlocks.SMALL_SAPPHIRE_BUD.get();
        else if (facing(there, side)) next = grown(there.getBlock());
        if (next == null) return;
        level.setBlockAndUpdate(at, next.defaultBlockState().setValue(AmethystClusterBlock.FACING, side)
                .setValue(AmethystClusterBlock.WATERLOGGED, there.getFluidState().getType() == Fluids.WATER));
    }

    private static boolean facing(BlockState s, Direction side) {
        return s.hasProperty(AmethystClusterBlock.FACING) && s.getValue(AmethystClusterBlock.FACING) == side;
    }

    /** The size a sapphire bud grows into, or null for a cluster (grown) or anything else. */
    private static Block grown(Block b) {
        if (b == ERBlocks.SMALL_SAPPHIRE_BUD.get()) return ERBlocks.MEDIUM_SAPPHIRE_BUD.get();
        if (b == ERBlocks.MEDIUM_SAPPHIRE_BUD.get()) return ERBlocks.LARGE_SAPPHIRE_BUD.get();
        if (b == ERBlocks.LARGE_SAPPHIRE_BUD.get()) return ERBlocks.SAPPHIRE_CLUSTER.get();
        return null;
    }
}
