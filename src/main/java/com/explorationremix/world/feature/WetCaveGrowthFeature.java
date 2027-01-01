package com.explorationremix.world.feature;

import com.explorationremix.block.FoxfireBlock;
import com.explorationremix.block.HangingFernBlock;
import com.explorationremix.block.HangingMossPlantBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERWetCaves;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.feature.WetCaveBiomes.Land;
import com.explorationremix.world.terrain.WetCaves;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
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
 * What grows by the water of the caves close under the wet lands (0.49.3, {@link WetCaves}), once a chunk over its own columns
 * after the caves' own plants, which most of their green is. Along the rivers white crowfoot on some of the pools, ferns on
 * the walls over them and sedge on their shores, but for the cold lands. In the Foxfire Hollows under the swamps gardens of
 * foxfire on any side of a cave, moss and roots hanging from the ceilings, sedge on the shores and duckweed on some pools.
 *
 * <p>What a block carries hangs on its place alone, so nothing shows where one chunk ends and the next begins.
 */
public final class WetCaveGrowthFeature extends Feature<NoneFeatureConfiguration> {
    /** The least open height that anything hangs down into. */
    private static final int ROOM = 3;
    /** How far over still water a wall still carries ferns, and how far from it a shore its sedge. */
    private static final int DAMP = 5, SHORE = 2;

    public WetCaveGrowthFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WetCaves wet = DeepWorld.wetCaves();
        WorldGenLevel level = ctx.level();
        if (wet == null || level.getLevel().dimension() != Level.OVERWORLD) return false;
        ChunkPos cp = new ChunkPos(ctx.origin());
        int[] span = wet.span(cp.x, cp.z);
        if (span[0] > span[1]) return false;
        int low = Math.max(level.getMinBuildHeight() + 1, span[0]), high = Math.min(level.getMaxBuildHeight() - 3, span[1]);
        WetCaveBiomes biomes = new WetCaveBiomes(level, wet, cp, low, high);
        if (!biomes.any()) return false;
        Growth g = new Growth(level, wet, new CaveRows(biomes, low - 1, high + 2), cp.getMinBlockX(), cp.getMinBlockZ());
        CaveRows rows = g.rows;
        // from the top down: what hangs goes first and takes its rows
        for (int y = high; y >= low; y--) for (int z = 0; z < 16; z++) {
            int i = rows.row(y, z), up = i + CaveRows.WIDE, down = i - CaveRows.WIDE;
            long beside = rows.rock[i] << 1 | rows.rock[i] >>> 1 | rows.rock[i - 1] | rows.rock[i + 1];
            for (long left = rows.air[i] & (rows.rock[up] | rows.rock[down] | rows.water[down] | beside) & CaveRows.OWN; left != 0; left &= left - 1) {
                long bit = Long.lowestOneBit(left);
                int x = Long.numberOfTrailingZeros(bit) - CaveRows.PAD;
                Land land = biomes.at(g.minX + x, y, g.minZ + z);
                if (land == Land.NONE || (rows.air[i] & bit) == 0) continue; // (something that hangs may have taken it)
                g.at(x, y, z, bit, land, (rows.rock[up] & bit) != 0, (rows.rock[down] & bit) != 0, (rows.water[down] & bit) != 0, (beside & bit) != 0);
            }
        }
        return g.any;
    }

    private static final class Growth {
        final WorldGenLevel level;
        final WetCaves wet;
        final CaveRows rows;
        final int minX, minZ;
        final long seed;
        final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(), on = new BlockPos.MutableBlockPos();
        final BlockState foxfire = ERWetCaves.FOXFIRE.get().defaultBlockState(), crowfoot = ERWetCaves.RIVER_CROWFOOT.get().defaultBlockState(),
                duckweed = ERBlocks.DUCKWEED.get().defaultBlockState(),
                moss = ERBlocks.HANGING_MOSS.get().defaultBlockState(), strand = ERBlocks.HANGING_MOSS_PLANT.get().defaultBlockState(),
                wallFern = ERBlocks.WALL_FERN.get().defaultBlockState(), roots = Blocks.HANGING_ROOTS.defaultBlockState(),
                sedge = ERBlocks.SEDGE.get().defaultBlockState(), tallSedge = ERBlocks.TALL_SEDGE.get().defaultBlockState();
        boolean any;

        Growth(WorldGenLevel level, WetCaves wet, CaveRows rows, int minX, int minZ) {
            this.level = level;
            this.wet = wet;
            this.rows = rows;
            this.minX = minX;
            this.minZ = minZ;
            this.seed = level.getSeed() ^ 0x57657447726F77L;
        }

        void at(int cx, int y, int cz, long bit, Land land, boolean roof, boolean floor, boolean pool, boolean wall) {
            int x = minX + cx, z = minZ + cz;
            long h = Hashing.mix(seed, x, y, z);
            double roll = Hashing.unit(h, 1);
            if (land == Land.BOG) {
                double garden = wet.garden(x, y, z);
                if (garden > 0 && roll < Math.min(0.7, 0.08 + 2.6 * garden) && shine(x, y, z, h)) return;
                if (roof && wet.hanging(x, y, z) > 0 && Hashing.unit(h, 3) < 0.45) hang(cx, y, cz, bit, h);
                else if (pool && wet.patch(x, 0, z) > 0.2 && roll > 0.45) set(pos.set(x, y, z), duckweed);
                else if (floor) reeds(cx, y, cz, bit, h, 0.45);
                return;
            }
            if (land == Land.COLD) return;
            if (pool) {
                double garden = wet.garden(x, y, z);
                if (garden > 0 && roll < 0.1 + garden) set(pos.set(x, y, z), crowfoot);
            } else if (floor) reeds(cx, y, cz, bit, h, land == Land.DRY ? 0.15 : 0.3);
            else if (wall && land != Land.DRY && roll < 0.16 && wet.patch(x, y, z) > -0.05 && damp(y, cz, bit)) fern(x, y, z, h);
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
        void hang(int cx, int y, int cz, long bit, long h) {
            int x = minX + cx, z = minZ + cz, room = 0;
            while (room < ROOM + 5 && y - room > rows.low && (rows.air[rows.row(y - room, cz)] & bit) != 0) room++;
            if (room < ROOM || !sturdy(x, y, z, Direction.UP)) return;
            if (Hashing.unit(h, 6) < 0.25) {
                set(pos.set(x, y, z), roots);
                return;
            }
            int n = Math.min(room - 2, 1 + (int) (4.6 * Math.pow(Hashing.unit(h, 7), 1.5)));
            for (int k = 0; k < n; k++) set(pos.set(x, y - k, z), k == n - 1 ? moss : HangingMossPlantBlock.over(strand, n - 1 - k));
        }

        /** Sedge on a shore, in patches, now and then two blocks tall. */
        void reeds(int cx, int y, int cz, long bit, long h, double most) {
            int x = minX + cx, z = minZ + cz;
            double thick = 1.5 * (wet.patch(x + 60, 0, z) - 0.05);
            if (thick <= 0 || Hashing.unit(h, 11) > Math.min(most, thick) || !shore(y, cz, bit)) return;
            boolean tall = Hashing.unit(h, 12) < 0.25 && (rows.air[rows.row(y + 1, cz)] & bit) != 0;
            if (!sedge.canSurvive(level, pos.set(x, y, z))) return;
            set(pos, tall ? tallSedge : sedge);
            if (tall) set(pos.set(x, y + 1, z), tallSedge.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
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
        boolean damp(int y, int cz, long bit) {
            for (int k = 1; k <= DAMP && y - k >= rows.low; k++) {
                int i = rows.row(y - k, cz);
                if ((rows.water[i] & bit) != 0) return true;
                if ((rows.air[i] & bit) == 0) return false;
            }
            return false;
        }

        /** Whether the floor under a block lies by still water of its own height, or a step over it. */
        boolean shore(int y, int cz, long bit) {
            long near = bit;
            for (int k = 0; k < SHORE; k++) near |= near << 1 | near >>> 1;
            for (int dz = -SHORE; dz <= SHORE; dz++) {
                int i = rows.row(y - 1, cz + dz);
                if ((rows.water[i] & ~rows.water[i + CaveRows.WIDE] & near) != 0) return true;
                if (y - 2 >= rows.low && (rows.water[i - CaveRows.WIDE] & ~(rows.water[i] | rows.rock[i]) & near) != 0) return true;
            }
            return false;
        }

        boolean sturdy(int x, int y, int z, Direction in) {
            on.set(x, y, z).move(in);
            return level.getBlockState(on).isFaceSturdy(level, on, in.getOpposite());
        }

        void set(BlockPos at, BlockState s) {
            level.setBlock(at, s, 2);
            rows.air[rows.row(at.getY(), at.getZ() - minZ)] &= ~(1L << at.getX() - minX + CaveRows.PAD);
            any = true;
        }
    }
}
