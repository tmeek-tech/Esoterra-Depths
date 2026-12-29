package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The cap of a giant Blacklight Cap (0.48.2): near black violet skin over glowing gills. The gills under a cap all run
 * outward from its stem, so each block knows which way its own go ({@link #GILLS}): in a quarter turn from east to south
 * they fall dz blocks for each dx at 0, 1/2, 1 and 2, whose lines run on from block to block, and 4 to 7 are those turned
 * a quarter further (world.terrain.GardensGiants.gills works them out for the grown ones). A block with nothing of the
 * cap under it is its lower edge ({@link #RIM}): it shows the gills, their ends along its sides, and gives their light.
 * Built with, the gills run the way the player looks.
 */
public class GiantBlacklightCapBlock extends Block {
    public static final IntegerProperty GILLS = IntegerProperty.create("gills", 0, 7);
    public static final BooleanProperty RIM = BooleanProperty.create("rim");
    /** What light the gills give. */
    public static final int LIGHT = 7;
    /** The angle of each of the eight ways from east towards south, in degrees. */
    private static final float[] WAYS = {0, 26.565F, 45, 63.435F, 90, 116.565F, 135, 153.435F};

    public GiantBlacklightCapBlock(Properties properties) {
        super(properties.lightLevel(s -> s.getValue(RIM) ? LIGHT : 0));
        registerDefaultState(stateDefinition.any().setValue(GILLS, 0).setValue(RIM, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(GILLS, RIM); }

    /** The way nearest to a line at this angle (degrees from east towards south; a line has no front). */
    static int gills(float angle) {
        int best = 0;
        float least = 360;
        for (int k = 0; k < 8; k++) {
            float off = Math.abs(Mth.wrapDegrees(2 * (angle - WAYS[k]))) / 2;
            if (off >= least) continue;
            least = off;
            best = k;
        }
        return best;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) { return placed(defaultBlockState(), ctx); }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        return edged(state, dir, other);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) { return turned(state, rot); }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) { return mirrored(state, mirror); }

    // the four rules of a cap with gills and a rim, which the glow caps go by too (GlowCapBlock)

    /** A cap's block as a player places it: its gills the way they look, its rim by the block under it. */
    static BlockState placed(BlockState state, BlockPlaceContext ctx) {
        // a yaw of 0 looks south and turns towards west
        return state.setValue(GILLS, gills(ctx.getRotation() + 90))
                .setValue(RIM, !ctx.getLevel().getBlockState(ctx.getClickedPos().below()).is(state.getBlock()));
    }

    /** The rim follows the block under it. */
    static BlockState edged(BlockState state, Direction dir, BlockState other) {
        return dir == Direction.DOWN ? state.setValue(RIM, !other.is(state.getBlock())) : state;
    }

    static BlockState turned(BlockState state, Rotation rot) {
        int quarters = rot == Rotation.CLOCKWISE_90 || rot == Rotation.COUNTERCLOCKWISE_90 ? 1 : 0;
        return state.setValue(GILLS, (state.getValue(GILLS) + 4 * quarters) & 7);
    }

    static BlockState mirrored(BlockState state, Mirror mirror) {
        // either mirror turns a line at an angle into one at minus that angle
        return mirror == Mirror.NONE ? state : state.setValue(GILLS, (8 - state.getValue(GILLS)) & 7);
    }
}
