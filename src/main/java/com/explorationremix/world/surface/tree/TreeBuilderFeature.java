package com.explorationremix.world.surface.tree;

import com.explorationremix.block.CypressKneeBlock;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.terrain.Hashing;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.material.Fluids;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@code esoterra_depths:tree} (the biome overhaul's tree builder, 0.39.8): one tree of a {@link TreeConfig}'s kind,
 * standing on the block under the feature's origin. Planned first ({@link TreePlan}); nothing is placed unless the
 * ground holds it and its trunk has room. The ground under the trunk becomes dirt, as under vanilla's trees; logs lie
 * along their trunk or branch; leaves carry their distance from the nearest log, so none decay; vanilla's tree
 * decorators then run on it (bee nests, cocoa, vines, podzol).
 */
public final class TreeBuilderFeature extends Feature<TreeConfig> {
    private static final int FLAGS = 19;

    public TreeBuilderFeature(Codec<TreeConfig> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<TreeConfig> ctx) {
        WorldGenLevel level = ctx.level();
        TreeConfig c = ctx.config();
        RandomSource r = ctx.random();
        BlockPos o = ctx.origin();
        if (o.getY() + c.height().getMaxValue() + c.crown().height().getMaxValue() + 2 >= level.getMaxBuildHeight()) return false;
        TreePlan plan = TreePlan.build(c.form(), r, o, new Room(level, c, o));
        if (!plan.ok()) return false;
        place(level, r, c, plan);
        return true;
    }

    /**
     * Raises a tree on arching roots (0.45.9), its trunk's foot at {@code o} in the air and its roots on {@code feet}, the top
     * blocks of the ground there. Other trees' wood gives way to it. Whether it stands.
     */
    public static boolean raise(WorldGenLevel level, RandomSource r, TreeConfig c, BlockPos o, List<BlockPos> feet) {
        TreePlan plan = TreePlan.raised(c.form(), r, o, new Room(level, c, o) {
            @Override
            public boolean free(BlockPos p) {
                return !level.isOutsideBuildHeight(p) && (TreeFeature.validTreePos(level, p) || level.getBlockState(p).is(BlockTags.LOGS));
            }
        }, feet);
        if (!plan.ok()) return false;
        place(level, r, c, plan);
        return true;
    }

    /** What a level holds round a tree of a kind with its foot at a place. */
    private static class Room implements TreePlan.Space {
        private final WorldGenLevel level;
        private final TreeConfig c;
        private final BlockPos o;

        Room(WorldGenLevel level, TreeConfig c, BlockPos o) {
            this.level = level;
            this.c = c;
            this.o = o;
        }

        @Override
        public boolean free(BlockPos p) {
            if (level.isOutsideBuildHeight(p) || !TreeFeature.validTreePos(level, p)) return false;
            // Vanilla lets trees replace water. A surface root reaching into the next chunk must also
            // leave the water under duckweed or lily pads intact, since worldgen sends no neighbour updates.
            return p.getY() > o.getY() || !level.getFluidState(p).isSourceOfType(Fluids.WATER)
                    || !(level.getBlockState(p.above()).getBlock() instanceof BushBlock);
        }

        @Override
        public boolean ground(BlockPos p) { return !level.isOutsideBuildHeight(p) && level.getBlockState(p).is(c.ground()); }

        @Override
        public boolean gives(BlockPos p) {
            return free(p) || !level.isOutsideBuildHeight(p) && TerrainSlabsCompat.washable(level.getBlockState(p));
        }

        @Override
        public boolean water(BlockPos p) { return !level.isOutsideBuildHeight(p) && level.getFluidState(p).isSourceOfType(Fluids.WATER); }

        @Override
        public double wind() {
            // A seeded prevailing direction turns gradually over a ridge, continuous across chunks.
            double bearing = 2 * Math.PI * Hashing.unit(Hashing.mix(level.getSeed(), 0x57494E44L, 0, 0));
            return bearing + 0.6 * Math.sin(o.getX() / 180.0) + 0.5 * Math.cos(o.getZ() / 160.0);
        }
    }

    /** Places a plan that fits. */
    static void place(WorldGenLevel level, RandomSource r, TreeConfig c, TreePlan plan) {
        for (BlockPos g : plan.footprint) {
            BlockState s = level.getBlockState(g);
            if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.MYCELIUM) || s.is(Blocks.PODZOL) || s.is(Blocks.FARMLAND) || s.is(Blocks.DIRT_PATH))
                level.setBlock(g, Blocks.DIRT.defaultBlockState(), FLAGS);
        }
        BlockStateProvider ends = c.roots().flatMap(TreeConfig.Roots::ends).orElse(null);
        for (Map.Entry<BlockPos, Direction.Axis> e : plan.logs.entrySet()) {
            BlockStateProvider wood = plan.trunk.contains(e.getKey()) ? c.trunk() : c.branchLogs();
            if (c.bark().isPresent() && plan.exposedEnd(e.getKey(), e.getValue())) wood = c.bark().get();
            if (ends != null && plan.ends.contains(e.getKey())) wood = ends;
            BlockState s = wood.getState(r, e.getKey());
            if (s.hasProperty(RotatedPillarBlock.AXIS)) s = s.setValue(RotatedPillarBlock.AXIS, e.getValue());
            if (s.hasProperty(BlockStateProperties.WATERLOGGED))
                s = s.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(e.getKey()).isSourceOfType(Fluids.WATER));
            level.setBlock(e.getKey(), s, FLAGS);
        }
        BlockStateProvider knee = c.roots().flatMap(TreeConfig.Roots::knee).orElse(c.bark().orElse(c.branchLogs()));
        for (BlockPos p : plan.knees) {
            BlockState s = knee.getState(r, p);
            if (s.hasProperty(CypressKneeBlock.PART))
                s = s.setValue(CypressKneeBlock.PART, CypressKneeBlock.Part.of(plan.knees.contains(p.below()), plan.knees.contains(p.above())));
            if (s.hasProperty(BlockStateProperties.WATERLOGGED))
                s = s.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(p).isSourceOfType(Fluids.WATER));
            level.setBlock(p, s, FLAGS);
        }
        for (Map.Entry<BlockPos, Integer> e : plan.leaves.entrySet()) {
            BlockState s = c.leaves().getState(r, e.getKey());
            if (s.hasProperty(LeavesBlock.DISTANCE)) s = s.setValue(LeavesBlock.DISTANCE, Math.max(1, Math.min(7, e.getValue())));
            if (s.hasProperty(LeavesBlock.PERSISTENT)) s = s.setValue(LeavesBlock.PERSISTENT, false);
            if (s.hasProperty(BlockStateProperties.WATERLOGGED))
                s = s.setValue(BlockStateProperties.WATERLOGGED, level.getFluidState(e.getKey()).isSourceOfType(Fluids.WATER));
            level.setBlock(e.getKey(), s, FLAGS);
        }
        if (!c.decorators().isEmpty()) {
            Set<BlockPos> logs = new LinkedHashSet<>(plan.logs.keySet());
            logs.removeAll(plan.roots);
            TreeDecorator.Context dc = new TreeDecorator.Context(level, (p, s) -> level.setBlock(p, s, FLAGS), r, logs,
                    new LinkedHashSet<>(plan.leaves.keySet()), new LinkedHashSet<>(plan.roots));
            for (TreeDecorator d : c.decorators()) d.place(dc);
        }
    }
}
