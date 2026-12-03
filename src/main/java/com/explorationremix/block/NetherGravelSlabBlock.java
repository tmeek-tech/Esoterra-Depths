package com.explorationremix.block;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ParticleUtils;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.Fluids;

import java.util.function.Supplier;

/**
 * 0.35.5, the nether gravel slab (Taran's Terrain Slabs card: "A nether gravel slab of its own"): half a block of nether
 * gravel that falls as gravel falls and burns forever as the block does (it is in {@code minecraft:infiniburn_overworld}
 * too). Three nether gravel in a row make six, as three gravel make six of Terrain Slabs' gravel slabs, and the pack's
 * Terrain Slabs lays it on nether gravel's steps as it lays its gravel slab on gravel's.
 *
 * <p>Where Terrain Slabs is installed the block is that mod's own falling slab, {@code GravityAffectedSlab}, made of
 * nether gravel ({@link #create}): its code then treats ours as its own gravel slab in every way, above all where a
 * falling block lands on a slab it laid (its landing code takes any slab with its "generated" mark for one of its own,
 * and would fail on any other). {@link TerrainSlabsCompat#mapSlab} hands it the slab once the game has set up. Without
 * the mod (or with a version whose falling slab is not where 4.0 keeps it) the block is this class, which falls,
 * lands and drops the same way but is never laid.
 */
public class NetherGravelSlabBlock extends SlabBlock implements Fallable {
    /**
     * Terrain Slabs' mark on the slabs its generation lays, which the loot table reads (a laid slab drops as nether gravel
     * does). This class is never laid, so it is always false here; the property is only there so that one loot table
     * serves either block.
     */
    public static final BooleanProperty GENERATED = BooleanProperty.create("generated");

    /** The nether gravel slab: Terrain Slabs' falling slab of nether gravel where it can be made, else this class. */
    public static Block create(Supplier<Block> origin, Supplier<BlockBehaviour.Properties> properties) {
        Block slab = TerrainSlabsCompat.fallingSlab(origin.get(), properties.get());
        return slab != null ? slab : new NetherGravelSlabBlock(properties.get());
    }

    public NetherGravelSlabBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(TYPE, SlabType.BOTTOM).setValue(WATERLOGGED, false).setValue(GENERATED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TYPE, WATERLOGGED, GENERATED);
    }

    /** Always a bottom slab, or a double one on a bottom slab of its own, as Terrain Slabs' gravel slab places. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockPos pos = ctx.getClickedPos();
        BlockState here = ctx.getLevel().getBlockState(pos);
        if (here.is(this)) return here.setValue(TYPE, SlabType.DOUBLE).setValue(WATERLOGGED, false);
        return defaultBlockState().setValue(WATERLOGGED, ctx.getLevel().getFluidState(pos).getType() == Fluids.WATER);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, 2);
    }

    @Override
    public BlockState updateShape(BlockState state, Direction dir, BlockState other, LevelAccessor level, BlockPos pos, BlockPos otherPos) {
        level.scheduleTick(pos, this, 2);
        return super.updateShape(state, dir, other, level, pos, otherPos);
    }

    /** Falls as gravel falls, into air, fire, fluid or anything replaceable; it rests on slabs as gravel does. */
    @Override
    @SuppressWarnings("deprecation")
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (FallingBlock.isFree(level.getBlockState(pos.below())) && pos.getY() >= level.getMinBuildHeight()) {
            FallingBlockEntity.fall(level, pos, state);
        }
    }

    /** A top slab that fell lands as a bottom one. */
    @Override
    public void onLand(Level level, BlockPos pos, BlockState state, BlockState replaced, FallingBlockEntity falling) {
        if (state.getValue(TYPE) == SlabType.TOP) level.setBlock(pos, state.setValue(TYPE, SlabType.BOTTOM), 3);
    }

    /** A double slab that could not land breaks into two slabs (the game drops one). */
    @Override
    public void onBrokenAfterFall(Level level, BlockPos pos, FallingBlockEntity falling) {
        if (falling.getBlockState().is(this) && falling.getBlockState().getValue(TYPE) == SlabType.DOUBLE) {
            popResource(level, pos, new ItemStack(this));
        }
    }

    /** Dust falls from under a slab hanging over air, as from gravel (its colour is the block's map colour). */
    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(16) == 0 && FallingBlock.isFree(level.getBlockState(pos.below()))) {
            ParticleUtils.spawnParticleBelow(level, pos, random, new BlockParticleOption(ParticleTypes.FALLING_DUST, state));
        }
    }
}
