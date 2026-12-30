package com.explorationremix.world.feature;

import com.explorationremix.block.FoxfireBlock;
import com.explorationremix.block.HangingFernBlock;
import com.explorationremix.block.HangingMossPlantBlock;
import com.explorationremix.block.TrickleBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERWetCaves;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.WetCaves;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * What grows, hangs and runs in the caves close under the wet lands (0.49.3, {@link WetCaves}), once a chunk over its own
 * columns, after {@link WetCaveRockFeature} has laid their rock. In the Foxfire Hollows gardens of foxfire on any side of the
 * peat, moss and roots hanging from the ceilings, ferns and sedge where moss lies on the floors, duckweed on some pools. In
 * the Riverworn Caves white crowfoot on the pools and ferns on the walls over them. And in both, more along the rivers, water
 * running down the walls from the ceiling to the floor.
 *
 * <p>What a block carries hangs on its place alone, so nothing shows where one chunk ends and the next begins.
 */
public final class WetCaveGrowthFeature extends Feature<NoneFeatureConfiguration> {
    /** The least open height that anything hangs down into. */
    private static final int ROOM = 3;
    /** How far over still water a wall still carries ferns. */
    private static final int DAMP = 5;

    public WetCaveGrowthFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WetCaves wet = DeepWorld.wetCaves();
        if (wet == null) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int[] span = wet.span(cp.x, cp.z);
        if (span[0] > span[1]) return false;
        int low = Math.max(level.getMinBuildHeight() + 4, span[0] - 2), high = Math.min(level.getMaxBuildHeight() - 5, span[1] + 2);
        WetCaveBiomes biomes = new WetCaveBiomes(level, level.getChunk(cp.x, cp.z));
        if (!biomes.any(low, high)) return false;
        CaveRows rows = new CaveRows(level, cp, low - 3, high + 3);
        for (int i = 0; i < rows.air.length; i++) rows.air[i] &= ~rows.steps[i]; // half steps left where the look gives out
        Growth g = new Growth(level, wet, biomes, rows);
        // from the top down: what hangs and runs goes first and takes its rows
        for (int y = high; y >= low; y--) for (int z = 0; z < 16; z++) {
            int i = rows.row(y, z), up = i + CaveRows.WIDE, down = i - CaveRows.WIDE;
            int beside = rows.rock[i] << 1 | rows.rock[i] >> 1 | rows.rock[i - 1] | rows.rock[i + 1];
            for (int left = rows.air[i] & (rows.rock[up] | rows.rock[down] | rows.water[down] | beside) & CaveRows.OWN; left != 0; left &= left - 1) {
                int bit = Integer.lowestOneBit(left), x = Integer.numberOfTrailingZeros(bit) - CaveRows.PAD;
                WetCaves.Kind kind = biomes.ragged(rows.minX + x, y, rows.minZ + z);
                if (kind == WetCaves.Kind.NONE) continue;
                g.at(x, y, z, bit, kind, (rows.rock[up] & bit) != 0, (rows.rock[down] & bit) != 0, (rows.water[down] & bit) != 0, (beside & bit) != 0);
            }
        }
        return g.any;
    }

    private static final class Growth {
        final WorldGenLevel level;
        final WetCaves wet;
        final WetCaveBiomes biomes;
        final CaveRows rows;
        final long seed;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), on = new BlockPos.MutableBlockPos();
        final BlockState foxfire = ERWetCaves.FOXFIRE.get().defaultBlockState(), crowfoot = ERWetCaves.RIVER_CROWFOOT.get().defaultBlockState(),
                trickle = ERWetCaves.TRICKLE.get().defaultBlockState(), duckweed = ERBlocks.DUCKWEED.get().defaultBlockState(),
                moss = ERBlocks.HANGING_MOSS.get().defaultBlockState(), strand = ERBlocks.HANGING_MOSS_PLANT.get().defaultBlockState(),
                wallFern = ERBlocks.WALL_FERN.get().defaultBlockState(), roots = Blocks.HANGING_ROOTS.defaultBlockState(),
                fern = Blocks.FERN.defaultBlockState(), sedge = ERBlocks.SEDGE.get().defaultBlockState(), tallSedge = ERBlocks.TALL_SEDGE.get().defaultBlockState();
        boolean any;

        Growth(WorldGenLevel level, WetCaves wet, WetCaveBiomes biomes, CaveRows rows) {
            this.level = level;
            this.wet = wet;
            this.biomes = biomes;
            this.rows = rows;
            this.seed = level.getSeed() ^ 0x57657447726F77L;
        }

        void at(int cx, int y, int cz, int bit, WetCaves.Kind kind, boolean roof, boolean floor, boolean pool, boolean wall) {
            int x = rows.minX + cx, z = rows.minZ + cz;
            if ((rows.air[rows.row(y, cz)] & bit) == 0) return; // something that hangs has taken it
            long h = Hashing.mix(seed, x, y, z);
            double roll = Hashing.unit(h, 1), garden = wet.garden(x, y, z), hangs = wet.hanging(x, y, z);
            boolean bog = kind == WetCaves.Kind.BOG;
            if (roof && wall && hangs > (bog ? 0.28 : 0.1) && Hashing.unit(h, 2) < 0.45 && run(cx, y, cz, bit)) return;
            if (bog) {
                if (garden > 0 && roll < Math.min(0.7, 0.08 + 2.6 * garden) && shine(x, y, z, h)) return;
                if (roof && hangs > 0 && Hashing.unit(h, 3) < 0.45) hang(cx, y, cz, bit, h);
                else if (pool && wet.patch(x, 0, z) > 0.2 && roll > 0.45) set(pos.set(x, y, z), duckweed);
                else if (floor) sprout(cx, y, cz, bit, h);
                return;
            }
            if (pool && garden > -0.24 && roll < 0.34 + garden) set(pos.set(x, y, z), crowfoot);
            else if (wall && !floor && !pool && roll < 0.16 && wet.patch(x, y, z) > -0.05 && damp(cx, y, cz, bit)) fern(x, y, z, h);
        }

        /** Foxfire on one of the sides that are rock or wood: on walls first, on floors and ceilings a little less often. */
        boolean shine(int x, int y, int z, long h) {
            int first = (int) (Hashing.unit(h, 4) * 4);
            for (int k = 0; k < 6; k++) {
                Direction in = k < 4 ? Direction.from2DDataValue(first + k & 3) : (h & 64) == 0 == (k == 4) ? Direction.DOWN : Direction.UP;
                if (k == 4 && Hashing.unit(h, 5) < 0.3) return false;
                if (!sturdy(x, y, z, in)) continue;
                set(pos.set(x, y, z), foxfire.setValue(FoxfireBlock.FACING, in.getOpposite()));
                return true;
            }
            return false;
        }

        /** Moss in strands of one to five, or a tuft of roots, where there is room under the ceiling. */
        void hang(int cx, int y, int cz, int bit, long h) {
            int x = rows.minX + cx, z = rows.minZ + cz, room = room(cx, y, cz, bit, ROOM + 5);
            if (room < ROOM || !sturdy(x, y, z, Direction.UP)) return;
            if (Hashing.unit(h, 6) < 0.25) {
                set(pos.set(x, y, z), roots);
                return;
            }
            int n = Math.min(room - 2, 1 + (int) (4.6 * Math.pow(Hashing.unit(h, 7), 1.5)));
            for (int k = 0; k < n; k++) set(pos.set(x, y - k, z), k == n - 1 ? moss : HangingMossPlantBlock.over(strand, n - 1 - k));
        }

        /** A fern or some sedge on the moss of a floor, thicker towards the middle of a patch of it, now and then two blocks tall. */
        void sprout(int cx, int y, int cz, int bit, long h) {
            int x = rows.minX + cx, z = rows.minZ + cz;
            double moss = wet.patch(x, y - 1, z) - 0.2, which = Hashing.unit(h, 12);
            if (moss < 0 || Hashing.unit(h, 11) > Math.min(0.55, 0.12 + 1.6 * moss)) return;
            if (which < 0.18 && (rows.air[rows.row(y + 1, cz)] & bit) != 0) {
                if (!tallSedge.canSurvive(level, pos.set(x, y, z))) return;
                set(pos, tallSedge);
                set(pos.set(x, y + 1, z), tallSedge.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
                return;
            }
            BlockState s = which < 0.6 ? fern : sedge;
            if (s.canSurvive(level, pos.set(x, y, z))) set(pos, s);
        }

        /** Water down one or two of the walls beside a block under the ceiling, as far as they go, to the floor or a pool or off their lip. */
        boolean run(int cx, int y, int cz, int bit) {
            int x = rows.minX + cx, z = rows.minZ + cz;
            boolean ran = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (Hashing.unit(Hashing.mix(seed, x, d.get2DDataValue(), z), 8) < 0.4) continue;
                int n = 0;
                while (n < 40 && (rows.air[rows.row(y - n, cz)] & bit) != 0 && sturdy(x, y - n, z, d) && y - n > rows.low + 1) n++;
                if (n < ROOM) continue;
                for (int k = 0; k < n; k++) {
                    BlockState there = level.getBlockState(pos.set(x, y - k, z));
                    set(pos, (there.is(trickle.getBlock()) ? there : trickle).setValue(TrickleBlock.side(d), true));
                }
                ran = true;
            }
            if (ran) for (int k = 0; k < 40 && y - k > rows.low; k++) {
                if (!level.getBlockState(pos.set(x, y - k, z)).is(trickle.getBlock())) break;
                rows.air[rows.row(y - k, cz)] &= ~bit;
            }
            return ran;
        }

        /** A fern on one of the walls, in the size the room under it holds. */
        void fern(int x, int y, int z, long h) {
            int first = (int) (Hashing.unit(h, 9) * 4);
            for (int k = 0; k < 4; k++) {
                Direction in = Direction.from2DDataValue(first + k & 3);
                if (!sturdy(x, y, z, in)) continue;
                BlockState s = HangingFernBlock.fit(level, pos.set(x, y, z).immutable(),
                        wallFern.setValue(HorizontalDirectionalBlock.FACING, in.getOpposite()).setValue(HangingFernBlock.SIZE, Hashing.unit(h, 10) < 0.6 ? 0 : 1));
                if (s != null) set(pos.set(x, y, z), s);
                return;
            }
        }

        /** Whether still water lies within a few blocks under a wall's block, straight down. */
        boolean damp(int cx, int y, int cz, int bit) {
            for (int k = 1; k <= DAMP && y - k >= rows.low; k++) {
                int i = rows.row(y - k, cz);
                if ((rows.water[i] & bit) != 0) return true;
                if ((rows.air[i] & bit) == 0) return false;
            }
            return false;
        }

        int room(int cx, int y, int cz, int bit, int most) {
            int n = 0;
            while (n < most && y - n > rows.low && (rows.air[rows.row(y - n, cz)] & bit) != 0) n++;
            return n;
        }

        boolean sturdy(int x, int y, int z, Direction in) {
            on.set(x, y, z).move(in);
            return level.getBlockState(on).isFaceSturdy(level, on, in.getOpposite());
        }

        void set(BlockPos at, BlockState s) {
            level.setBlock(at, s, 2);
            rows.air[rows.row(at.getY(), at.getZ() - rows.minZ)] &= ~(1 << at.getX() - rows.minX + CaveRows.PAD);
            any = true;
        }
    }
}
