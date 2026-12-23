package com.explorationremix.block;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The pale glowcaps of the darkest woods (biome overhaul, Phase 2, 0.39.9; the doc's "glowcaps lit at night"): small
 * pale mushrooms that glow a soft light blue at night and are plain by day (Taran's card: soft light blue, night only).
 * Each wakes or sleeps on its own random tick, so at dusk a wood lights up cap by cap over a minute or two, and goes out
 * the same way at dawn. Under the ground, where no day comes, they keep whichever look they had.
 *
 * <p>Bone meal grows one into a giant glowcap (0.44.1), on the ground and by the chance vanilla's mushrooms grow at.
 */
public class NightGlowcapBlock extends CavePlantBlock implements BonemealableBlock {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** Its light at night. */
    public static final int LIGHT = 6;
    private static final ResourceKey<ConfiguredFeature<?, ?>> GIANT =
            ResourceKey.create(Registries.CONFIGURED_FEATURE, new ResourceLocation(ExplorationRemix.MOD_ID, "land/giant_glowcaps"));

    public NightGlowcapBlock(Properties properties, VoxelShape shape) {
        super(properties.randomTicks().lightLevel(s -> s.getValue(LIT) ? LIGHT : 0), shape);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = super.getStateForPlacement(ctx);
        return s == null ? null : s.setValue(LIT, night(ctx.getLevel(), ctx.getClickedPos()));
    }

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) return;
        boolean lit = night(level, pos);
        if (lit != state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_CLIENTS);
    }

    @Override
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state, boolean client) {
        BlockState ground = level.getBlockState(pos.below());
        return ground.is(BlockTags.MUSHROOM_GROW_BLOCK) || ground.is(BlockTags.DIRT);
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) { return random.nextFloat() < 0.4F; }

    @Override
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        Holder<ConfiguredFeature<?, ?>> giant = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getHolder(GIANT).orElse(null);
        if (giant == null) return;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_INVISIBLE);
        // no room for it: the little one stays
        if (!giant.value().place(level, level.getChunkSource().getGenerator(), random, pos)) level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    /** Night over the cap: the sky dark enough that vanilla counts it night. */
    static boolean night(Level level, BlockPos pos) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime() && level.isNight();
    }
}
