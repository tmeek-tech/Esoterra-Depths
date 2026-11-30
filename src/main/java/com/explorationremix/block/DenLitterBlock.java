package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Litter lying flat on a Mossback den's floor (0.28.6, Taran: "Can you improve the look of Mossback dens?"): the nest's
 * bedding ({@link Nest}) and the skins the lizards shed ({@link Skin}). Like the bone scraps round a den
 * ({@link BoneScrapsBlock}) it is thin litter and nothing else: no collision (the lizards' paths and everything else
 * walk through it), a one-pixel outline to aim at, and it lies only on a sturdy floor, like a carpet. {@link #FACING}
 * turns it and each kind's own look property picks its picture, so a nest never repeats one tile.
 */
public abstract class DenLitterBlock extends HorizontalDirectionalBlock {
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1, 16);

    protected DenLitterBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(look(), 0));
    }

    /** Which picture it shows (a static property of each kind: it is asked for while the block is being built). */
    public abstract IntegerProperty look();

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, look()); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }

    /** Placed by hand: turned to face the player, its look taken from where it lies (the same on client and server). */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        IntegerProperty look = look();
        int n = look.getPossibleValues().size();
        int pick = (int) Math.floorMod(Mth.getSeed(ctx.getClickedPos()) >> 16, (long) handLooks(n));
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite()).setValue(look, pick);
    }

    /** How many of the looks a hand-placed one picks from (the first ones). */
    protected int handLooks(int looks) { return looks; }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        if (dir == Direction.DOWN && !canSurvive(state, level, pos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /**
     * A den's nest bedding: 0 trampled moss, 1 moss with fern fronds dragged in, 2 a lizard's scoop (the hollow it
     * sleeps in), 3 moss with gnawed bone in it; 4 to 7 the same in frost moss, for a frost family's den. A few pixels
     * of each glow a faint green (the frost moss's light blue).
     */
    public static final class Nest extends DenLitterBlock {
        public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 7);
        /** The frost moss's looks are the moss's, this far on. */
        public static final int FROST = 4;

        public Nest(Properties properties) { super(properties); }

        @Override public IntegerProperty look() { return LOOK; }

        /** By hand, the green moss's four. */
        @Override protected int handLooks(int looks) { return FROST; }
    }

    /** A skin a Mossback shed: 0 a crumpled sheet of it, 1 a foot's glove, 2 the tail's sleeve. */
    public static final class Skin extends DenLitterBlock {
        public static final IntegerProperty LOOK = IntegerProperty.create("look", 0, 2);

        public Skin(Properties properties) { super(properties); }

        @Override public IntegerProperty look() { return LOOK; }
    }
}
