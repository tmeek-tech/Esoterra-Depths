package com.explorationremix.world.feature;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Net;
import com.explorationremix.world.terrain.Network;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The vines of the deep layers' climbs (section 10). Every climb, and every stage of a staged climb, gets one column of
 * vines on the wall facing the way out at its top ({@link Network#vineColumn}): it hangs from the first rock over the
 * floor the stage climbs to (at most {@link Network#VINE_HOLD} blocks over it) down through the air to the stage's
 * foot, so a climber steps off its top onto that floor. Only the Blue Reaches have planned climbs (Terrain.planned), and
 * their vines are blue glow vines, the deep dark's too (whose dusk vines went in 0.14.3). (The old Deep Gardens' climbs
 * hung wisteria and ember vines until the vent field, 0.18.10, which has no planned climbs; both vines left the game in
 * 0.26.2.) The bottom layers have no planned climbs either and hang nothing: nothing grows in the Basalt Galleries or in
 * the Ash Hollows, and since 0.8.0 no made thing hangs there either (the cinder chain, which left the game in 0.28.8),
 * natural rock only. The voxel harness's {@code markShafts} models exactly this column.
 */
public final class ClimbVinesFeature extends Feature<NoneFeatureConfiguration> {
    /** How far over the floor at a stage's top its vines may hang from. */
    static final int HOLD = Network.VINE_HOLD;

    public ClimbVinesFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int minX = cp.getMinBlockX(), minZ = cp.getMinBlockZ(), maxX = minX + 15, maxZ = minZ + 15;
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int li = 0; li < t.shape.layerCount; li++) {
            if (!Terrain.planned(li)) continue;
            for (Net.Shaft s : t.shaftsIn(minX, minZ, maxX, maxZ, li)) {
                if (s.vineX < minX || s.vineX > maxX || s.vineZ < minZ || s.vineZ > maxZ) continue;
                int foot = Network.vineFoot(s), top = Network.vineTop(s);
                int hold = top + 1;
                while (hold <= top + HOLD && level.getBlockState(p.set(s.vineX, hold, s.vineZ)).isAir()) hold++;
                if (hold > top + HOLD || !level.getBlockState(p.set(s.vineX, hold, s.vineZ)).isFaceSturdy(level, p, Direction.DOWN)) continue;
                // a climb the plan gave no biome takes its layer's route biome, so none in the Galleries is ever alive
                Block[] vine = vine(s.biome != null ? s.biome : Terrain.routeBiome(li));
                if (vine != null) any |= hang(level, s.vineX, hold - 1, foot, s.vineZ, vine[0], vine[1]);
            }
        }
        return any;
    }

    /** The climbing plant of a biome, {head, body}: the Blue Reaches' blue glow vines, or null anywhere else, where nothing hangs. */
    static Block[] vine(DeepBiome b) {
        if (b == null) return null;
        return switch (b) {
            // the deep dark's climbs too since its dusk vines went (0.14.3, Taran's ask)
            case DEEP_BLUE_RIFT, ASURINE_GEODES, DEEP_DARK, KUNZITE_HALLS, LEPIDOLITE_GROTTO, PITCHBLENDE_HOLLOWS -> new Block[]{ERBlocks.BLUE_GLOW_VINES.get(), ERBlocks.BLUE_GLOW_VINES_PLANT.get()};
            default -> null;
        };
    }

    /**
     * Hangs a vine in column (x, z) from {@code from} down through the air to {@code to} (or the first block that is not
     * air): the body, then the growing tip at the bottom. Returns whether anything was placed.
     */
    static boolean hang(WorldGenLevel level, int x, int from, int to, int z, Block head, Block body) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int y = from;
        while (y > to && level.getBlockState(p.set(x, y - 1, z)).isAir()) y--;
        int bottom = y;
        if (!level.getBlockState(p.set(x, from, z)).isAir()) return false;
        for (int yy = from; yy >= bottom; yy--) level.setBlock(p.set(x, yy, z), (yy == bottom ? head : body).defaultBlockState(), 2);
        return true;
    }
}
