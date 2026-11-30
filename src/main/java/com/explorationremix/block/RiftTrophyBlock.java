package com.explorationremix.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The Rift Trophy (0.28.9, Taran's pick for the giant Skein's spine: "A spine mounts on your wall with its tip glowing
 * pale blue, one for each rift you have cleared"): the giant's spine set in a piece of its shell on a wall, rising in a
 * sabre's curve into the block above, its tip lit. Two blocks, as a door is: the lower half ({@link #HALF}) holds the
 * plate and draws the whole trophy (tools/giant_skein.py, trophy_model); the upper is drawn as nothing but keeps the
 * spine's room, so nothing is set through the spine, and it is picked and broken where it is seen. {@link #FACING} is
 * the way it faces, out from its wall; it falls when its wall goes. The spine's item places it ({@link SpineItem}), and
 * it drops the spine once, from whichever half is broken (gen_data's loot for kind tall, as tall grass's).
 */
public class RiftTrophyBlock extends Block {
    public static final DirectionProperty FACING = HorizontalDirectionalBlock.FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    /** The light the tip gives, from the upper half where it is. */
    public static final int TIP_LIGHT = 7;
    /** Each half's outline, by facing: the plate, its collar and the spine's foot below, the rest of the spine above. */
    private static final Map<Direction, VoxelShape> LOWER = new EnumMap<>(Direction.class), UPPER = new EnumMap<>(Direction.class);

    static {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            LOWER.put(d, Shapes.or(turned(d, 2.5, 0.5, 14.5, 13.5, 8.5, 16), turned(d, 5.5, 3, 10.5, 13.5, 16, 14.5)));
            UPPER.put(d, turned(d, 4.5, 0, 11, 12.5, 14, 14.5));
        }
    }

    public RiftTrophyBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER));
    }

    /** A box as it lies facing north (its wall to the south), turned to face {@code d} as the blockstate turns the model. */
    private static VoxelShape turned(Direction d, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (d) {
            case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            default -> Block.box(x0, y0, z0, x1, y1, z1);
        };
    }

    /** The light of each half: only the upper, where the tip is. */
    public static int light(BlockState state) { return state.getValue(HALF) == DoubleBlockHalf.UPPER ? TIP_LIGHT : 0; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, HALF); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return (state.getValue(HALF) == DoubleBlockHalf.LOWER ? LOWER : UPPER).get(state.getValue(FACING));
    }

    /** The lower half's model draws the upper's part too. */
    @Override
    public RenderShape getRenderShape(BlockState state) {
        return state.getValue(HALF) == DoubleBlockHalf.LOWER ? RenderShape.MODEL : RenderShape.INVISIBLE;
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
            BlockState below = level.getBlockState(pos.below());
            return below.is(this) && below.getValue(HALF) == DoubleBlockHalf.LOWER && below.getValue(FACING) == state.getValue(FACING);
        }
        Direction out = state.getValue(FACING);
        BlockPos on = pos.relative(out.getOpposite());
        return level.getBlockState(on).isFaceSturdy(level, on, out);
    }

    /** Against the wall looked at most nearly, if it holds the plate and there is room above for the spine. */
    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        Level level = ctx.getLevel();
        if (pos.getY() >= level.getMaxBuildHeight() - 1 || !level.getBlockState(pos.above()).canBeReplaced(ctx)) return null;
        BlockState s = defaultBlockState();
        for (Direction d : ctx.getNearestLookingDirections()) {
            if (!d.getAxis().isHorizontal()) continue;
            s = s.setValue(FACING, d.getOpposite());
            if (s.canSurvive(level, pos)) return s;
        }
        return null;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        level.setBlock(pos.above(), state.setValue(HALF, DoubleBlockHalf.UPPER), Block.UPDATE_ALL);
    }

    /** One half gone, the other goes too (a door's way), and the lower falls when its wall goes. */
    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        DoubleBlockHalf half = state.getValue(HALF);
        if (dir.getAxis() == Direction.Axis.Y && (half == DoubleBlockHalf.LOWER) == (dir == Direction.UP)) {
            return neighbour.is(this) && neighbour.getValue(HALF) != half && neighbour.getValue(FACING) == state.getValue(FACING)
                    ? state : Blocks.AIR.defaultBlockState();
        }
        if (half == DoubleBlockHalf.LOWER && dir == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
            return Blocks.AIR.defaultBlockState();
        }
        return state;
    }

    /**
     * As vanilla's tall plants: the spine drops here, while both halves still stand (the loot table asks for the other
     * half), and not again when the block goes; in creative the lower half goes without a drop.
     */
    @Override
    public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide) {
            if (player.isCreative()) {
                if (state.getValue(HALF) == DoubleBlockHalf.UPPER) {
                    BlockPos below = pos.below();
                    BlockState lower = level.getBlockState(below);
                    if (lower.is(this) && lower.getValue(HALF) == DoubleBlockHalf.LOWER) {
                        level.setBlock(below, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
                        level.levelEvent(player, 2001, below, Block.getId(lower));
                    }
                }
            } else {
                dropResources(state, level, pos, null, player, player.getMainHandItem());
            }
        }
        super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity be, ItemStack tool) {
        super.playerDestroy(level, player, pos, Blocks.AIR.defaultBlockState(), be, tool);
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rot) { return state.setValue(FACING, rot.rotate(state.getValue(FACING))); }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    /**
     * The giant Skein's spine (EREntities.GIANT_SKEIN_SPINE), which keeps its own name: used on a wall with room above,
     * it mounts there as a Rift Trophy, both halves at once (as a door's item sets both).
     */
    public static final class SpineItem extends DoubleHighBlockItem {
        public SpineItem(Block trophy, Item.Properties properties) { super(trophy, properties); }

        /** Its own name, not the trophy's (a block's item takes its block's). */
        @Override
        public String getDescriptionId() { return getOrCreateDescriptionId(); }

        @Override
        public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tips, TooltipFlag flag) {
            tips.add(Component.translatable(getDescriptionId() + ".tip").withStyle(ChatFormatting.GRAY));
        }
    }
}
