package com.explorationremix.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 0.39.2 (Taran: "Have some small ones, some big ones, and some with flowers on them"): one round lily pad over two by
 * two blocks of water, a block for each quarter ({@link Part}). It floats as vanilla's lily pad does, can be walked on,
 * breaks a boat that runs into it, and breaks whole: losing a quarter takes the other three with it, and the pad drops
 * once (0.39.4: the north west quarter's loot; before, each quarter dropped one). FACING turns the whole pad (its four quarters' models, tools/lily_pads.py).
 */
public class BigLilyPadBlock extends BushBlock {
    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 1.5, 16);

    /** A quarter of the pad by its place in it, x east and z south of the north west quarter. */
    public enum Part implements StringRepresentable {
        NORTH_WEST(0, 0), NORTH_EAST(1, 0), SOUTH_WEST(0, 1), SOUTH_EAST(1, 1);

        public final int x, z;

        Part(int x, int z) { this.x = x; this.z = z; }

        public static Part at(int x, int z) { return values()[x + 2 * z]; }

        @Override
        public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public BigLilyPadBlock(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.NORTH_WEST).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PART, FACING);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return SHAPE;
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        super.entityInside(state, level, pos, entity);
        if (level instanceof ServerLevel && entity instanceof Boat) {
            level.destroyBlock(new BlockPos(pos), true, entity);
        }
    }

    /** On water with nothing over it, or on ice, as vanilla's lily pad. */
    @Override
    protected boolean mayPlaceOn(BlockState below, BlockGetter level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        FluidState over = level.getFluidState(pos.above());
        return (fluid.getType() == Fluids.WATER || below.getBlock() instanceof IceBlock) && over.getType() == Fluids.EMPTY;
    }

    /** The north west quarter's place for a quarter at pos. */
    public static BlockPos anchor(BlockPos pos, Part part) {
        return pos.offset(-part.x, 0, -part.z);
    }

    /**
     * A quarter goes when the quarter next to it (on the side that changed) is no longer its pad's. The game breaks it
     * as if mined (crumbs and its loot), so only the north west quarter's loot table drops the pad, once whichever
     * quarter was broken. One side at a time, so a pad can be built a quarter at a time (setblock).
     */
    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos from) {
        Part part = state.getValue(PART);
        if (dir.getAxis().isHorizontal()) {
            int nx = part.x + dir.getStepX(), nz = part.z + dir.getStepZ();
            if (nx >= 0 && nx <= 1 && nz >= 0 && nz <= 1) {
                Part expected = Part.at(nx, nz);
                if (!neighbour.is(this) || neighbour.getValue(PART) != expected || neighbour.getValue(FACING) != state.getValue(FACING)) {
                    return Blocks.AIR.defaultBlockState();
                }
            }
        }
        return super.updateShape(state, dir, neighbour, level, pos, from);
    }

    /** Whether a pad fits with its north west quarter at anchor: open water under all four (or plants it may float over). */
    public boolean fits(LevelReader level, BlockPos anchor, boolean overLilyPads) {
        for (Part p : Part.values()) {
            BlockPos at = anchor.offset(p.x, 0, p.z);
            BlockState here = level.getBlockState(at);
            if (!(here.isAir() || overLilyPads && here.is(Blocks.LILY_PAD))) return false;
            BlockPos below = at.below();
            if (!mayPlaceOn(level.getBlockState(below), level, below)) return false;
        }
        return true;
    }

    /** Puts the four quarters down (at world generation), none of them looking at the others till all are there. */
    public void place(LevelAccessor level, BlockPos anchor, Direction facing) {
        for (Part p : Part.values()) {
            level.setBlock(anchor.offset(p.x, 0, p.z), defaultBlockState().setValue(PART, p).setValue(FACING, facing),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    /**
     * The pad spreads away from the player: the clicked water is the near corner of the first two by two square that
     * fits, trying first the square straight ahead.
     */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        Direction ahead = ctx.getHorizontalDirection();
        Part best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (Part p : Part.values()) {
            BlockPos a = anchor(pos, p);
            if (!fitsPlacing(level, a, pos, ctx)) continue;
            // how far the pad's middle lies ahead of the clicked block
            double mx = a.getX() + 1.0 - (pos.getX() + 0.5), mz = a.getZ() + 1.0 - (pos.getZ() + 0.5);
            double score = mx * ahead.getStepX() + mz * ahead.getStepZ();
            if (score > bestScore) { bestScore = score; best = p; }
        }
        return best == null ? null : defaultBlockState().setValue(PART, best).setValue(FACING, ahead.getOpposite());
    }

    private boolean fitsPlacing(Level level, BlockPos anchor, BlockPos clicked, BlockPlaceContext ctx) {
        for (Part p : Part.values()) {
            BlockPos at = anchor.offset(p.x, 0, p.z);
            if (!at.equals(clicked) && !level.getBlockState(at).canBeReplaced(ctx)) return false;
            if (!level.getWorldBorder().isWithinBounds(at)) return false;
            BlockPos below = at.below();
            if (!mayPlaceOn(level.getBlockState(below), level, below)) return false;
        }
        return true;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide) {
            // the other three without shape updates first, or the first would find the pad not whole and break
            BlockPos a = anchor(pos, state.getValue(PART));
            for (Part p : Part.values()) {
                if (p != state.getValue(PART)) {
                    level.setBlock(a.offset(p.x, 0, p.z), state.setValue(PART, p), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
            for (Part p : Part.values()) level.blockUpdated(a.offset(p.x, 0, p.z), this);
        }
    }

    /**
     * In creative the other quarters go first and quietly (no shape updates, no drops), or the north west one would
     * drop the pad as it went after the one broken.
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.player.Player player) {
        if (!level.isClientSide && player.isCreative()) {
            BlockPos a = anchor(pos, state.getValue(PART));
            for (Part p : Part.values()) {
                BlockPos at = a.offset(p.x, 0, p.z);
                if (!at.equals(pos) && level.getBlockState(at).is(this)) {
                    level.levelEvent(2001, at, Block.getId(level.getBlockState(at)));
                    level.setBlock(at, Blocks.AIR.defaultBlockState(),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }
}
