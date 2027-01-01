package com.explorationremix.world.feature;

import com.explorationremix.block.ShelfFungusBlock;
import com.explorationremix.block.TallFeelersPlantBlock;
import com.explorationremix.registry.ERSculkPlants;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SectionReader;
import com.explorationremix.world.terrain.Terrain;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;

/**
 * Plants the Deep Dark (0.51.1): reads a chunk's blocks and those a little round it, lets {@link SculkGardens} plan what
 * grows on the sculk in them, and sets it there.
 *
 * <p>It is no biome feature. A city of Spires is laid at the very end of a chunk's decoration, over whatever stood there,
 * and keeps other features out of it; so this comes after that ({@code mixin.SculkPlantingMixin}), and plants wherever
 * there is sculk then, in a hall or in a street.
 *
 * <p>The game's own patches of sculk run on over a chunk's edge, into chunks beside it that were planted before. Their
 * nearest {@link SculkGardens#STRIP} blocks are planned again with this chunk: what grows there already is left, and the
 * sculk that has come since gets what it would have had.
 */
public final class SculkPlanting {
    private SculkPlanting() {}

    /** How many of a section's rows a ceiling may look down over, in sections: {@link SculkGardens}' longest look is 26 blocks. */
    private static final int UNDER = 2;

    public static void afterFeatures(WorldGenLevel level, ChunkAccess chunk) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || level.getLevel().dimension() != Level.OVERWORLD) return;
        int bottom = t.shape.bottom(Terrain.BLUE), top = bottom + t.shape.height(Terrain.BLUE) - 1;
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int sy = Math.max(chunk.getMinSection(), SectionPos.blockToSectionCoord(bottom)); sy <= Math.min(chunk.getMaxSection() - 1, SectionPos.blockToSectionCoord(top)); sy++) {
            if (!chunk.getSection(chunk.getSectionIndexFromSectionY(sy)).maybeHas(s -> s.is(Blocks.SCULK))) continue;
            low = Math.min(low, sy);
            high = sy;
        }
        if (low > high) return;
        bottom = Math.max(bottom, SectionPos.sectionToBlockCoord(low - UNDER));
        top = Math.min(top, SectionPos.sectionToBlockCoord(high + 1, 15));
        ChunkPos at = chunk.getPos();
        boolean[] planted = new boolean[9];      // the chunks round it that had their own turn already
        SculkGardens.Rock rock = read(level, chunk, bottom, top - bottom + 1, planted);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x0 = at.getMinBlockX() - SculkGardens.STRIP, x1 = at.getMaxBlockX() + SculkGardens.STRIP;
        int z0 = at.getMinBlockZ() - SculkGardens.STRIP, z1 = at.getMaxBlockZ() + SculkGardens.STRIP;
        SculkGardens.plan(rock, t.seed, (x, z) -> x >= x0 && x <= x1 && z >= z0 && z <= z1
                && planted[((x >> 4) - at.x + 1) * 3 + (z >> 4) - at.z + 1], (what, x, y, z, with) -> grow(level, p.set(x, y, z), what, with));
    }

    /** The blocks in the chunk and round it, as the plan sees them; {@code planted} gets which of the nine chunks are to be planted. */
    private static SculkGardens.Rock read(WorldGenLevel level, ChunkAccess own, int bottom, int rows, boolean[] planted) {
        ChunkPos at = own.getPos();
        int round = SculkGardens.STRIP + SculkGardens.REACH, x0 = at.getMinBlockX() - round, z0 = at.getMinBlockZ() - round, side = 16 + 2 * round;
        SculkGardens.Rock rock = new SculkGardens.Rock(x0, bottom, z0, side, rows);
        Reference2ByteOpenHashMap<BlockState> kinds = new Reference2ByteOpenHashMap<>();
        kinds.defaultReturnValue((byte) -1);
        SectionReader.Kinds kind = s -> {
            byte k = kinds.getByte(s);
            if (k < 0) kinds.put(s, k = kind(s));
            return k;
        };
        SectionReader reader = SectionReader.get();
        for (int cx = at.x - 1; cx <= at.x + 1; cx++) for (int cz = at.z - 1; cz <= at.z + 1; cz++) {
            boolean mine = cx == at.x && cz == at.z;
            if (!mine && !level.hasChunk(cx, cz)) continue;
            ChunkAccess chunk = mine ? own : level.getChunk(cx, cz);
            planted[(cx - at.x + 1) * 3 + cz - at.z + 1] = mine || chunk.getStatus().isOrAfter(ChunkStatus.FEATURES);
            int ax = Math.max(x0, SectionPos.sectionToBlockCoord(cx)), bx = Math.min(x0 + side - 1, SectionPos.sectionToBlockCoord(cx, 15));
            int az = Math.max(z0, SectionPos.sectionToBlockCoord(cz)), bz = Math.min(z0 + side - 1, SectionPos.sectionToBlockCoord(cz, 15));
            for (int sy = SectionPos.blockToSectionCoord(bottom); sy <= SectionPos.blockToSectionCoord(bottom + rows - 1); sy++) {
                if (sy < chunk.getMinSection() || sy >= chunk.getMaxSection()) continue;
                int all = reader.list(chunk.getSection(chunk.getSectionIndexFromSectionY(sy)), kind);
                if (all == SculkGardens.SOLID) continue;      // as the box begins
                int ay = Math.max(bottom, SectionPos.sectionToBlockCoord(sy)), by = Math.min(bottom + rows - 1, SectionPos.sectionToBlockCoord(sy, 15));
                for (int y = ay; y <= by; y++) for (int z = az; z <= bz; z++) for (int x = ax, row = (y & 15) << 8 | (z & 15) << 4; x <= bx; x++)
                    rock.set(x, y, z, (byte) (all != SectionReader.MIXED ? all : reader.kindAt(row | x & 15)));
            }
        }
        return rock;
    }

    /** What a block is to the plan. */
    private static byte kind(BlockState s) {
        if (s.isAir()) return SculkGardens.OPEN;
        if (s.is(Blocks.SCULK)) return SculkGardens.SCULK;
        if (s.getBlock() instanceof SculkSensorBlock || s.is(Blocks.SCULK_SHRIEKER)) return SculkGardens.HEARS;
        if (s.is(Blocks.WATER)) return SculkGardens.WATER;
        return s.getFluidState().isEmpty() && s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? SculkGardens.SOLID : SculkGardens.TAKEN;
    }

    private static void grow(WorldGenLevel level, BlockPos.MutableBlockPos p, SculkGardens.Growth what, int with) {
        switch (what) {
            case FEELERS -> set(level, p, ERSculkPlants.SCULK_FEELERS.get().defaultBlockState());
            case LILY -> set(level, p, ERSculkPlants.HUSH_LILY.get().defaultBlockState());
            case RIBFERN -> set(level, p, ERSculkPlants.RIBFERN.get().defaultBlockState());
            case EARS -> set(level, p, ERSculkPlants.SCULK_EARS.get().defaultBlockState().setValue(ShelfFungusBlock.FACING, Direction.from3DDataValue(with)));
            case TALL_FEELERS -> {
                BlockState stalk = ERSculkPlants.TALL_SCULK_FEELERS_PLANT.get().defaultBlockState();
                for (int k = 0; k < with; k++, p.move(Direction.UP))
                    if (!set(level, p, k == with - 1 ? ERSculkPlants.TALL_SCULK_FEELERS.get().defaultBlockState() : stalk.setValue(TallFeelersPlantBlock.FOOT, k == 0))) return;
            }
            case SHROUD -> ClimbVinesFeature.hang(level, p.getX(), p.getY(), p.getY() - with + 1, p.getZ(), ERSculkPlants.SCULK_SHROUD.get(), ERSculkPlants.SCULK_SHROUD_PLANT.get());
        }
    }

    private static boolean set(WorldGenLevel level, BlockPos p, BlockState s) {
        if (!s.canSurvive(level, p)) return false;
        level.setBlock(p, s, Block.UPDATE_CLIENTS);
        return true;
    }
}
