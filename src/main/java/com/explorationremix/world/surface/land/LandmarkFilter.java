package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERWorldgen;
import com.explorationremix.world.terrain.Hashing;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/** One candidate chunk per square of land. An inset of a quarter of the spacing keeps two giants
 * on opposite sides of a cell boundary well apart. Soil, biome and height still have the last word. */
public final class LandmarkFilter extends PlacementFilter {
    public static final Codec<LandmarkFilter> CODEC = Grid.CODEC.xmap(LandmarkFilter::new, f -> f.grid).codec();
    private final Grid grid;

    private LandmarkFilter(Grid grid) { this.grid = grid; }

    record Grid(int spacing) {
        static final MapCodec<Grid> CODEC = Codec.intRange(4, 256).fieldOf("spacing")
                .xmap(Grid::new, Grid::spacing);

        boolean candidate(long seed, int chunkX, int chunkZ) {
            int x = Math.floorDiv(chunkX, spacing), z = Math.floorDiv(chunkZ, spacing);
            int margin = spacing / 4, span = spacing - margin * 2;
            long h = Hashing.mix(seed, 0x73EE, x, z);
            return Math.floorMod(chunkX, spacing) == margin + Math.floorMod((int) h, span)
                    && Math.floorMod(chunkZ, spacing) == margin + Math.floorMod((int) (h >>> 32), span);
        }
    }

    @Override
    protected boolean shouldPlace(PlacementContext ctx, RandomSource random, BlockPos pos) {
        return grid.candidate(ctx.getLevel().getSeed(), pos.getX() >> 4, pos.getZ() >> 4);
    }

    @Override
    public PlacementModifierType<?> type() { return ERWorldgen.LANDMARK.get(); }
}
