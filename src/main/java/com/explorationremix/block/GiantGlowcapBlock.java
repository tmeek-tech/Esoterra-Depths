package com.explorationremix.block;

import com.explorationremix.registry.ERParticles;
import com.explorationremix.world.MadeLand;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block of a giant glowcap's cap (biome overhaul, Phase 5, 0.44.1), the Glowcap Isles' own mushrooms: the pale glowcap
 * ({@link NightGlowcapBlock}) grown as tall as a house. Pale and plain by day, a soft light blue by night, brightest
 * underneath, where the flesh gives light. Bouncy, as slime and the ivory caves' jellyfish caps are.
 *
 * <p>A mushroom wakes as one: whichever block of it first takes notice of the dusk lights, and the light runs from it
 * over the whole cap in a second or two; at dawn it goes out the same way. Each mushroom takes notice in its own time,
 * so an isle lights up one cap after another.
 */
public class GiantGlowcapBlock extends Block {
    /** Which part of the cap a block is: its skin, whole or the lower half of a block, or the flesh in the hollow under it. */
    public enum Part implements StringRepresentable {
        CAP("cap"), HALF("half"), GILLS("gills");

        private final String name;

        Part(String name) { this.name = name; }

        @Override
        public String getSerializedName() { return name; }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** The light under a lit cap; its skin only looks lit. */
    public static final int LIGHT = 13;
    private static final VoxelShape HALF = Block.box(0, 0, 0, 16, 8, 16);
    /** One spore in this many of the client's looks at the flesh of a lit cap. */
    private static final int SPORE_CHANCE = 14;

    public GiantGlowcapBlock(Properties properties) {
        super(properties.randomTicks().lightLevel(s -> s.getValue(LIT) && s.getValue(PART) == Part.GILLS ? LIGHT : 0));
        registerDefaultState(stateDefinition.any().setValue(PART, Part.CAP).setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(PART, LIT); }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(LIT, NightGlowcapBlock.night(ctx.getLevel(), ctx.getClickedPos()));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART) == Part.HALF ? HALF : Shapes.block();
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state) { return state.getValue(PART) == Part.HALF; }

    // ---------------------------------------------------------------------------------------------- dusk and dawn

    @Override
    public void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.dimensionType().hasSkyLight() || level.dimensionType().hasFixedTime()) return;
        if (NightGlowcapBlock.night(level, pos) == state.getValue(LIT)) return;
        // the more blocks a mushroom has, the less each of them is moved to wake it, so that all take about as long
        int near = 0;
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) if (level.getBlockState(p).is(this)) near++;
        if (random.nextInt(2 * near) == 0) turn(state, level, pos, random);
    }

    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (NightGlowcapBlock.night(level, pos) != state.getValue(LIT)) turn(state, level, pos, random);
    }

    /** Lights a block or puts it out, and tells the ones that touch it. */
    private void turn(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        boolean lit = !state.getValue(LIT);
        level.setBlock(pos, state.setValue(LIT, lit), Block.UPDATE_CLIENTS);
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 1, 1))) {
            if (!MadeLand.at(level, p)) continue;
            BlockState s = level.getBlockState(p);
            if (s.is(this) && s.getValue(LIT) != lit) level.scheduleTick(p.immutable(), this, 2 + random.nextInt(3));
        }
    }

    // ---------------------------------------------------------------------------------------------- bouncing, as slime

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        if (entity.isSuppressingBounce()) super.fallOn(level, state, pos, entity, fallDistance);
        else entity.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall());
    }

    @Override
    public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
        if (entity.isSuppressingBounce()) super.updateEntityAfterFallOn(level, entity);
        else JellyfishCapBlock.bounce(entity);
    }

    // ---------------------------------------------------------------------------------------------- spores

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT) || state.getValue(PART) != Part.GILLS || random.nextInt(SPORE_CHANCE) != 0) return;
        BlockPos below = pos.below();
        if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return;
        double x = pos.getX() + 0.1 + random.nextDouble() * 0.8, z = pos.getZ() + 0.1 + random.nextDouble() * 0.8;
        // the caps' own soft blue (the colour rides in the speed's three numbers)
        level.addParticle(ERParticles.CAP_SPORE.get(), x, pos.getY() - 0.06, z, 0.72, 0.85, 1.0);
    }
}
