package com.explorationremix.block;

import com.google.common.collect.ImmutableMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Hoarfrost: frost feathers over the faces of the cold caves' rock and, at the surface, of the snowy forests' leaves
 * (LeafFrostFeature), a sheet over every face it covers as vanilla's glow lichen is, never giving light.
 *
 * <p>Since 0.38.8 (Taran: "let it be in the same block as snow. It also should not drop anything when broken") it shares
 * its block with up to {@link #MOST_SNOW} layers of snow ({@link #SNOW}, 0 for none), drawn, stood on and melted by a
 * torch as vanilla's layers of that depth are. Snow laid into frost keeps the frost (SnowLayerBlockMixin), frost put
 * into a layer of snow keeps the snow, world generation lays frost into the snow already there, and snow falling on
 * frost open to the sky settles into it as on the ground round it ({@link #randomTick}). A layer more than
 * {@link #MOST_SNOW} buries the frost (plain snow then), and frost never lies on the floor under snow. The frost goes
 * with the last face it grew on and leaves its snow; the snow goes with what held it up and leaves the frost. Broken,
 * the frost drops nothing; its snow drops what vanilla's would (loot table, tools/gen_data.py).
 */
public class HoarfrostBlock extends GlowLichenBlock {
    public static final int MOST_SNOW = 3;
    public static final IntegerProperty SNOW = IntegerProperty.create("snow", 0, MOST_SNOW);
    /** Vanilla's snow layer shapes by layers, 2 pixels a layer. */
    private static final VoxelShape[] LAYERS = new VoxelShape[MOST_SNOW + 1];
    static {
        for (int i = 0; i <= MOST_SNOW; i++) LAYERS[i] = i == 0 ? Shapes.empty() : Block.box(0, 0, 0, 16, 2 * i, 16);
    }

    private final ImmutableMap<BlockState, VoxelShape> shapes;

    public HoarfrostBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(SNOW, 0));
        shapes = getShapeForEachState(s -> Shapes.or(super.getShape(s, EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty()),
                LAYERS[s.getValue(SNOW)]));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(SNOW);
    }

    /**
     * The layers of snow a block holds that frost can share: a hoarfrost block's own, or vanilla snow's up to
     * {@link #MOST_SNOW}; -1 for deeper snow, which would bury it; 0 for anything else.
     */
    public static int snowIn(BlockState state) {
        if (state.getBlock() instanceof HoarfrostBlock) return state.getValue(SNOW);
        if (state.is(Blocks.SNOW)) {
            int layers = state.getValue(SnowLayerBlock.LAYERS);
            return layers <= MOST_SNOW ? layers : -1;
        }
        return 0;
    }

    /**
     * Frost {@code frost} with {@code layers} of snow round it: off the floor, where the snow lies (if it lay there and
     * nowhere else, plain snow), and deeper than {@link #MOST_SNOW} plain snow over it.
     */
    public static BlockState withSnow(BlockState frost, int layers) {
        if (layers <= 0) return frost.setValue(SNOW, 0);
        BlockState snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.min(layers, SnowLayerBlock.MAX_HEIGHT));
        if (layers > MOST_SNOW) return snow;
        BlockState shared = frost.setValue(getFaceProperty(Direction.DOWN), false).setValue(SNOW, layers)
                .setValue(BlockStateProperties.WATERLOGGED, false);
        return hasAnyFace(shared) ? shared : snow;
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return shapes.get(state);
    }

    /** Stood on as vanilla's snow of that depth: one layer not at all, more a layer lower than they lie. */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return LAYERS[Math.max(0, state.getValue(SNOW) - 1)];
    }

    @Override
    public boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return super.canSurvive(state, level, pos) && (state.getValue(SNOW) == 0 || Blocks.SNOW.defaultBlockState().canSurvive(level, pos));
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        BlockState after = super.updateShape(state, dir, neighbour, level, pos, neighbourPos);
        int snow = state.getValue(SNOW);
        if (snow == 0) return after;
        // the snow goes with what held it up, as vanilla's does, and leaves the frost
        if (dir == Direction.DOWN && !Blocks.SNOW.defaultBlockState().canSurvive(level, pos)) return after.is(this) ? after.setValue(SNOW, 0) : after;
        // the frost gone with the last face it grew on, its snow stays
        return after.is(this) ? after : Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, snow);
    }

    /** Frost does not lie on the floor under snow. */
    @Override
    public boolean isValidStateForPlacement(BlockGetter level, BlockState state, BlockPos pos, Direction dir) {
        return !(dir == Direction.DOWN && snowIn(state) != 0) && super.isValidStateForPlacement(level, state, pos, dir);
    }

    /** Put into a few layers of snow, the frost keeps them (by hand, or spreading from bone meal). */
    @Override
    public BlockState getStateForPlacement(BlockState current, BlockGetter level, BlockPos pos, Direction dir) {
        if (!current.is(Blocks.SNOW)) return super.getStateForPlacement(current, level, pos, dir);
        int snow = snowIn(current);
        if (snow < 0) return null;
        BlockState frost = super.getStateForPlacement(defaultBlockState().setValue(SNOW, snow), level, pos, dir);
        return frost == null ? null : withSnow(frost, snow);
    }

    /**
     * Snow in hand settles into bare frost, or adds a layer when laid on top of frost in snow, as on vanilla's snow; two
     * layers or more are not built over, as vanilla's are not; otherwise, as glow lichen, anything is built over it.
     */
    @Override
    public boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        int snow = state.getValue(SNOW);
        if (ctx.getItemInHand().is(Items.SNOW)) return snow == 0 || !ctx.replacingClickedOnBlock() || ctx.getClickedFace() == Direction.UP;
        if (ctx.getItemInHand().is(asItem())) return super.canBeReplaced(state, ctx);
        return snow <= 1 && super.canBeReplaced(state, ctx);
    }

    /** Water put in melts its snow away. */
    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return super.placeLiquid(level, pos, state.getValue(SNOW) > 0 ? state.setValue(SNOW, 0) : state, fluid);
    }

    /**
     * The odds a random tick lays falling snow into frost that the weather would snow on: one in this many, as often as
     * the weather snows on a column of bare ground at the game's default tick speed (ServerLevel.tickChunk: a sixteenth
     * of the ticks, one column of the chunk's 256; a random tick comes to a block three times as often).
     */
    static final int SNOWFALL_ODDS = 3;

    @Override
    public boolean isRandomlyTicking(BlockState state) { return !state.getValue(BlockStateProperties.WATERLOGGED); }

    /**
     * Its snow melts by a torch as vanilla's does (block light over 11); the frost stays. And while it snows, snow
     * settles into frost lying open to the sky as it settles on bare ground round it (0.38.8): the weather lays its
     * layers only on the top block of each column, and only into air or snow, so before, every frost block there kept a
     * bare hole in the snow.
     */
    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int snow = state.getValue(SNOW);
        if (snow > 0 && level.getBrightness(LightLayer.BLOCK, pos) > 11) {
            level.setBlockAndUpdate(pos, state.setValue(SNOW, 0));
        } else if (snowsInto(state, level, pos) && random.nextInt(SNOWFALL_ODDS) == 0) {
            BlockState after = withSnow(state, snow + 1);
            Block.pushEntitiesUp(state, after, level, pos);
            level.setBlockAndUpdate(pos, after);
        }
    }

    /**
     * Whether falling snow settles into the frost at {@code pos} now, as the weather settles it on bare ground
     * (ServerLevel.tickChunk and Biome.shouldSnow): it is raining (snowing where it is cold enough), the frost is the
     * top block of its column (frost and snow let the weather through to it), it is cold enough there, no torch is
     * near, there is something for snow to lie on, and the snow there is not yet as deep as the snowAccumulationHeight
     * rule lets it grow (a layer past {@link #MOST_SNOW} buries the frost).
     */
    static boolean snowsInto(BlockState state, ServerLevel level, BlockPos pos) {
        if (!level.isRaining() || state.getValue(BlockStateProperties.WATERLOGGED)) return false;
        int most = Math.min(level.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_SNOW_ACCUMULATION_HEIGHT), 8);
        if (state.getValue(SNOW) >= most) return false;
        if (level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) != pos.getY()) return false;
        // Biome.shouldSnow but for the block being frost, not air: cold enough here, no torch near, something to lie on
        return level.getBiome(pos).value().coldEnoughToSnow(pos) && level.getBrightness(LightLayer.BLOCK, pos) < 10
                && Blocks.SNOW.defaultBlockState().canSurvive(level, pos);
    }
}
