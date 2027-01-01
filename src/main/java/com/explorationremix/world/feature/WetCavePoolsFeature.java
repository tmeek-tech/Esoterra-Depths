package com.explorationremix.world.feature;

import com.explorationremix.registry.ERTags;
import com.explorationremix.registry.ERWetCaves;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.terrain.CavePools;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.PaintedRock;
import com.explorationremix.world.terrain.WetCaves;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

import javax.annotation.Nullable;

/**
 * The ponds and their shores in the caves close under swamps and along rivers ({@link CavePools}), once a chunk. It comes
 * before Terrain Slabs lays its half steps, so that those follow the shores as they do the rest of a cave. (Until 0.51.3
 * WetCaveRockFeature, which also laid peat and marble over all the rock that showed.)
 *
 * <p>What the ground by the water is made of goes by the land over it: sand and gravel, in the cold gravel, in the dry lands
 * their own sand, under jungles mud and clay, and mud and peat under a swamp.
 */
public final class WetCavePoolsFeature extends Feature<NoneFeatureConfiguration> {
    /** How many rows are read under and over those where pools may be. */
    private static final int UNDER = 6, OVER = 5;

    public WetCavePoolsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WetCaves wet = DeepWorld.wetCaves();
        WorldGenLevel level = ctx.level();
        if (wet == null || level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos cp = new ChunkPos(ctx.origin());
        int[] span = wet.span(cp.x, cp.z);
        if (span[0] > span[1]) return false;
        int low = Math.max(level.getMinBuildHeight(), span[0] - UNDER), high = Math.min(level.getMaxBuildHeight() - 1, span[1] + OVER);
        WetCaveBiomes biomes = new WetCaveBiomes(level, wet, cp, low, high);
        if (!biomes.any()) return false;
        CaveRows rows = new CaveRows(biomes, low, high);
        // the chunks beside it that are made already: as they were before their own ponds, or if that is not known any more, as they are
        int done = 0;
        for (int i = 0; i < 9; i++) {
            int dx = i % 3 - 1, dz = i / 3 - 1;
            if (i == 4 || !biomes.chunk(dx + 1, dz + 1).getStatus().isOrAfter(ChunkStatus.FEATURES)) continue;
            long[] before = wet.before(cp.x + dx, cp.z + dz);
            if (before != null) CavePools.restore(before, dx, dz, low, high, rows.rock, rows.water);
            else done |= 1 << i;
        }
        Layer layer = new Layer(level, wet, biomes);
        wet.made(cp.x, cp.z, new CavePools(wet, biomes::has, low, high, cp.getMinBlockX(), cp.getMinBlockZ(), done, rows.rock, rows.water, rows.odd).fill(layer));
        return layer.any;
    }

    /**
     * Whether a block of a floor stays dry where a lush cave's own pool would take it: in these caves those within two blocks of
     * the walls on the side their shores run along ({@link WetCaves#shoreTurn}).
     */
    public static boolean keepsShore(WorldGenLevel level, BlockPos floor) {
        WetCaves wet = DeepWorld.wetCaves();
        int x = floor.getX(), y = floor.getY(), z = floor.getZ();
        if (wet == null || level.getLevel().dimension() != Level.OVERWORLD || wet.at(x, y, z) == WetCaves.Kind.NONE) return false;
        double turn = wet.shoreTurn(x, z), tx = Math.cos(turn), tz = Math.sin(turn);
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dz = -2; dz <= 2; dz++) for (int dx = -2; dx <= 2; dx++) {
            if (dx * dx + dz * dz > 5 || dx * tx + dz * tz <= 0) continue;
            // (a step up is shore enough itself)
            if (CaveRows.solid(level.getBlockState(at.set(x + dx, y + 1, z + dz))) && CaveRows.solid(level.getBlockState(at.set(x + dx, y + 2, z + dz)))) return true;
        }
        return false;
    }

    private static final class Layer implements CavePools.Blocks {
        final WorldGenLevel level;
        final WetCaves wet;
        final WetCaveBiomes biomes;
        final PaintedRock paint = DeepWorld.painted();
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        WetCaveBiomes.Land land = WetCaveBiomes.Land.NONE;
        boolean any;

        Layer(WorldGenLevel level, WetCaves wet, WetCaveBiomes biomes) {
            this.level = level;
            this.wet = wet;
            this.biomes = biomes;
        }

        @Override
        public void water(int x, int y, int z, boolean top) {
            BlockState was = level.getBlockState(pos.set(x, y, z));
            if (CaveRows.solid(was) && !was.is(ERTags.WET_CAVE_ROCK)) return; // an ore in a floor, the shell of a geode
            set(Blocks.WATER.defaultBlockState());
            if (top) clear(x, y, z);
        }

        @Override
        public void cut(int x, int y, int z) {
            BlockState was = level.getBlockState(pos.set(x, y, z));
            if (CaveRows.solid(was) && !was.is(ERTags.WET_CAVE_ROCK)) return;
            set(Blocks.AIR.defaultBlockState());
            clear(x, y, z);
        }

        /** Takes away what a chunk beside this one has grown over a block that is gone now. */
        private void clear(int x, int y, int z) {
            for (int up = 1; up <= 2; up++) {
                BlockState over = level.getBlockState(pos.set(x, y + up, z));
                if (over.isAir() || CaveRows.solid(over) || TerrainSlabsCompat.stepOf(over) != Direction.DOWN && over.canSurvive(level, pos)) return;
                set(Blocks.AIR.defaultBlockState());
            }
        }

        @Override
        public void bed(int x, int y, int z) { lay(x, y, z, ground(x, y, z, true)); }

        @Override
        public void shore(int x, int y, int z) { lay(x, y, z, ground(x, y, z, false)); }

        @Override
        public void bank(int x, int y, int z, boolean top, boolean walked) {
            BlockState s = ground(x, y, z, !walked);
            pos.set(x, y, z);
            set(s == null ? ERWetCaves.PEAT.get().defaultBlockState() : s);
        }

        @Override
        public void plug(int x, int y, int z) {
            BlockState s = biomes.at(x, y, z) == WetCaveBiomes.Land.BOG ? ERWetCaves.PEAT.get().defaultBlockState() : Blocks.CLAY.defaultBlockState();
            pos.set(x, y, z);
            set(s);
        }

        private void lay(int x, int y, int z, BlockState s) {
            if (s != null && level.getBlockState(pos.set(x, y, z)).is(ERTags.WET_CAVE_ROCK)) set(s);
        }

        private void set(BlockState s) {
            level.setBlock(pos, s, 2);
            any = true;
        }

        /** The ground by the water or {@code under} it, in patches; null for the floor as it is. */
        @Nullable
        private BlockState ground(int x, int y, int z, boolean under) {
            double p = wet.patch(x, under ? y : 0, z);
            WetCaveBiomes.Land at = biomes.at(x, y, z);
            if (at != WetCaveBiomes.Land.NONE) land = at; // (a bank may lie just outside: its ground is that of the water by it)
            Block b = switch (land) {
                case GREEN -> under && p > 0.3 ? Blocks.CLAY : p > -0.1 ? Blocks.SAND : Blocks.GRAVEL;
                case LUSH -> p > 0.1 ? Blocks.CLAY : p > -0.2 ? Blocks.MUD : Blocks.SAND;
                case DRY -> under && p > 0.25 ? Blocks.CLAY : paint != null && paint.land(x, z) == Overhead.Paint.RED ? Blocks.RED_SAND : Blocks.SAND;
                case COLD -> under && p > 0.3 ? Blocks.CLAY : Blocks.GRAVEL;
                case BOG -> p > 0.1 ? Blocks.MUD : under || p > -0.15 ? ERWetCaves.PEAT.get() : null;
                case NONE -> null;
            };
            return b == null ? null : b.defaultBlockState();
        }
    }
}
