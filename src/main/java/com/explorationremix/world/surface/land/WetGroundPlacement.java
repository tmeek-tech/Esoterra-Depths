package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.stream.Stream;

/**
 * {@code esoterra_depths:wet_ground} (0.43.3, the cypress swamps): the ground of a column, or the bed of the water on it
 * where that is no deeper than {@code max_water_depth}. The heightmaps stand on the crown of whatever tree a chunk next
 * door has hung over the column, so in a wood that closes overhead trees placed by them thin out toward every chunk grown
 * later than its neighbours. This one looks through crowns, boughs and what hangs from them.
 */
public final class WetGroundPlacement extends PlacementModifier {
    public static final Codec<WetGroundPlacement> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 16).fieldOf("max_water_depth").forGetter(p -> p.deepest)
    ).apply(i, WetGroundPlacement::new));

    private final int deepest;

    public WetGroundPlacement(int deepest) { this.deepest = deepest; }

    @Override
    public Stream<BlockPos> getPositions(PlacementContext ctx, RandomSource random, BlockPos pos) {
        WorldGenLevel level = ctx.getLevel();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(pos.getX(),
                level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1, pos.getZ());
        int bottom = level.getMinBuildHeight(), water = 0;
        for (; p.getY() > bottom; p.move(Direction.DOWN)) {
            BlockState s = level.getBlockState(p);
            if (s.getFluidState().is(FluidTags.WATER)) {
                if (++water > deepest) return Stream.empty();
            } else if (!LandBlocks.growth(s) && s.isFaceSturdy(level, p, Direction.UP)) {
                return Stream.of(p.above().immutable());
            } else if (!s.getFluidState().isEmpty()) return Stream.empty();
        }
        return Stream.empty();
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.WET_GROUND.get(); }
}
