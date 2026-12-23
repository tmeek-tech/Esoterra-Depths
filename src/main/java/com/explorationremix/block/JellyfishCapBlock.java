package com.explorationremix.block;

import com.explorationremix.registry.ERParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block of a jellyfish cap (0.31.0; Taran, 2026-12-01: "Can you make the glowing jellyfish caps?"), the wide ivory
 * caps on the Ivory Root Cavern's walls and on stems over its ledges ({@code world.feature.JellyCapFeature}). A cap is
 * built of this block in four parts ({@link #PART}): on its flat underside the {@code rim}, half a block thick, round
 * the {@code body}, whole blocks; on them the {@code dome}, whole blocks, and the {@code dome_rim}, half a block, so
 * a cap thins to its edge and rises to its crown in half blocks. The underside's parts glow under them and along the
 * lower edge of their sides (their models, tools/gen_data.py's kind jelly_cap); every part gives light.
 *
 * <p>Bouncy, like a slime block (Taran's card, 2026-12-01: "Bouncy, like a slime block"): whatever lands on a cap
 * takes no fall damage and bounces back up as it would off slime, unless it is sneaking, when it lands as on any
 * block. Walking over a cap is as walking over rock (slime's drag on walkers is no part of a landing). Now and then a
 * glowing spore drifts down from under a cap (Taran's card: "A few glowing spores drifting down").
 */
public class JellyfishCapBlock extends Block {
    /** The part of a cap a block is. */
    public enum Part implements StringRepresentable {
        RIM("rim", true, true), BODY("body", false, true), DOME_RIM("dome_rim", true, false), DOME("dome", false, false);

        private final String name;
        private final boolean thin, underside;

        Part(String name, boolean thin, boolean underside) {
            this.name = name;
            this.thin = thin;
            this.underside = underside;
        }

        /** Half a block thick, the lower half of its block. */
        public boolean thin() { return thin; }

        /** On the cap's underside, which glows (and drops the spores). */
        public boolean underside() { return underside; }

        /**
         * The part at height {@code level} (0 the underside's, 1 over it) of a column of the cap {@code halves} half
         * blocks thick (1 to 4), or null where the column ends below that level.
         */
        public static Part of(int halves, int level) {
            int left = halves - 2 * level;
            if (left <= 0) return null;
            if (level == 0) return left == 1 ? RIM : BODY;
            return left == 1 ? DOME_RIM : DOME;
        }

        @Override
        public String getSerializedName() { return name; }
    }

    public static final EnumProperty<Part> PART = EnumProperty.create("part", Part.class);
    private static final VoxelShape THIN = Block.box(0, 0, 0, 16, 8, 16);
    /** One spore in this many of the client's looks at an underside block (about one a second under a cap of twenty). */
    private static final int SPORE_CHANCE = 12;

    public JellyfishCapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PART, Part.BODY));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(PART); }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(PART).thin() ? THIN : Shapes.block();
    }

    @Override
    public boolean useShapeForLightOcclusion(BlockState state) { return state.getValue(PART).thin(); }

    // ---------------------------------------------------------------------------------------------- bouncing, as slime

    @Override
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float fallDistance) {
        if (entity.isSuppressingBounce()) super.fallOn(level, state, pos, entity, fallDistance);
        else entity.causeFallDamage(fallDistance, 0.0F, level.damageSources().fall());
    }

    @Override
    public void updateEntityAfterFallOn(BlockGetter level, Entity entity) {
        if (entity.isSuppressingBounce()) {
            super.updateEntityAfterFallOn(level, entity);
            return;
        }
        bounce(entity);
    }

    /** Sends whatever fell back up, as a slime block does. */
    static void bounce(Entity entity) {
        Vec3 v = entity.getDeltaMovement();
        if (v.y < 0) entity.setDeltaMovement(v.x, -v.y * (entity instanceof LivingEntity ? 1.0 : 0.8), v.z);
    }

    // ---------------------------------------------------------------------------------------------- spores

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(PART).underside() || random.nextInt(SPORE_CHANCE) != 0) return;
        BlockPos below = pos.below();
        // only where the underside hangs free (its strands have no collision)
        if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty()) return;
        double x = pos.getX() + 0.1 + random.nextDouble() * 0.8, z = pos.getZ() + 0.1 + random.nextDouble() * 0.8;
        // warm white-gold, the underside's glow (the colour rides in the speed's three numbers)
        level.addParticle(ERParticles.CAP_SPORE.get(), x, pos.getY() - 0.06, z, 1.0, 0.93, 0.70);
    }
}
