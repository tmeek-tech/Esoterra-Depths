package com.explorationremix.world.surface.land;

import com.explorationremix.block.ShelfFungusBlock;
import com.explorationremix.block.TreeFernBlock;
import com.explorationremix.block.TreeFernStemBlock;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/**
 * Takes away the plants that hang on nothing (0.46.1; Taran: "fix the ... floating vegetation in the jungles"). The lands
 * shape their ground chunk by chunk, and a chunk decorated first grows its ferns and vines on the wall the chunk next door
 * still had then: where that one afterwards cut a ravine, whole rows of them were left hanging in the air along the border.
 * Writes in a world still generating send no neighbour updates, so nothing let them fall.
 *
 * <p>So once all of a chunk's features have run ({@code ChunkGeneratorMixin}), every plant on the surface in it, and in the
 * row of blocks round it, is asked whether what it grows on is still there; and when one goes, those that hung on it are
 * asked again. A section with no plants in its palette is passed over without reading a block.
 */
public final class LoosePlants {
    private LoosePlants() {}

    /** How far under the sea the pass begins: no land cuts its ground deeper than this, and the caves' plants are left alone. */
    static final int UNDER = 24;

    /** Plants taken away since the game started, and the time it took, in nanoseconds. */
    public static final AtomicLong TAKEN = new AtomicLong(), NANOS = new AtomicLong(), CHUNKS = new AtomicLong();

    private static final Predicate<BlockState> PLANT = s -> {
        Block b = s.getBlock();
        return b instanceof BushBlock || b instanceof VineBlock || b instanceof MultifaceBlock || b instanceof ShelfFungusBlock
                || b instanceof GrowingPlantBlock || b instanceof TreeFernStemBlock || b instanceof BambooStalkBlock || b == Blocks.MOSS_CARPET;
    };

    /** Whatever grows on something and falls without it: grasses, ferns, vines, moss sheets, wall ferns, tree ferns, bamboo. */
    static boolean plant(BlockState s) { return PLANT.test(s); }

    /** After a chunk's features: the chunk and the row of blocks round it. */
    public static void afterFeatures(WorldGenLevel level, ChunkAccess chunk) {
        if (level.getLevel().dimension() != Level.OVERWORLD) return;
        long from = System.nanoTime();
        LongArrayFIFOQueue again = new LongArrayFIFOQueue();
        ChunkPos at = chunk.getPos();
        int bottom = level.getSeaLevel() - UNDER;
        int n = sweep(level, chunk, 0, 0, 15, 15, bottom, again);
        if (level instanceof WorldGenRegion region) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0 || !region.hasChunk(at.x + dx, at.z + dz)) continue;
                    n += sweep(level, region.getChunk(at.x + dx, at.z + dz), dx < 0 ? 15 : 0, dz < 0 ? 15 : 0, dx > 0 ? 0 : 15, dz > 0 ? 0 : 15, bottom, again);
                }
        }
        n += follow(level, at, again);
        if (n > 0) TAKEN.addAndGet(n);
        CHUNKS.incrementAndGet();
        NANOS.addAndGet(System.nanoTime() - from);
    }

    /** Asks the plants at {@code again}, and what hung on those that go, up and down a strand or a stem. How many went. */
    static int follow(WorldGenLevel level, ChunkPos at, LongArrayFIFOQueue again) {
        int n = 0;
        while (!again.isEmpty()) {
            BlockPos p = BlockPos.of(again.dequeueLong());
            if (Math.abs((p.getX() >> 4) - at.x) > 1 || Math.abs((p.getZ() >> 4) - at.z) > 1) continue;
            BlockState s = level.getBlockState(p);
            if (PLANT.test(s) && settle(level, p, s, again)) n++;
        }
        return n;
    }

    private static int sweep(WorldGenLevel level, ChunkAccess chunk, int x0, int z0, int x1, int z1, int bottom, LongArrayFIFOQueue again) {
        LevelChunkSection[] sections = chunk.getSections();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0, cx = chunk.getPos().getMinBlockX(), cz = chunk.getPos().getMinBlockZ();
        for (int i = Math.max(0, chunk.getSectionIndex(Math.max(bottom, chunk.getMinBuildHeight()))); i < sections.length; i++) {
            LevelChunkSection sec = sections[i];
            if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(PLANT)) continue;
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++)
                for (int z = z0; z <= z1; z++)
                    for (int x = x0; x <= x1; x++) {
                        BlockState s = sec.getBlockState(x, y, z);
                        if (!s.isAir() && PLANT.test(s) && settle(level, p.set(cx + x, y0 + y, cz + z), s, again)) n++;
                    }
        }
        return n;
    }

    /** Takes the plant away, or the faces of a sheet that lie on nothing. Whether the whole plant went. */
    private static boolean settle(WorldGenLevel level, BlockPos p, BlockState s, LongArrayFIFOQueue again) {
        BlockState to;
        if (s.getBlock() instanceof MultifaceBlock) {
            to = s;
            for (Direction d : Direction.values()) {
                if (!MultifaceBlock.hasFace(to, d)) continue;
                BlockPos on = p.relative(d);
                if (!MultifaceBlock.canAttachTo(level, d, on, level.getBlockState(on))) to = to.setValue(MultifaceBlock.getFaceProperty(d), false);
            }
            if (to == s) return false;
            if (!faces(to)) to = s.getFluidState().createLegacyBlock();
        } else {
            if (!loose(level, p, s) || footed(level, p, s)) return false;
            to = s.getFluidState().createLegacyBlock();
        }
        level.setBlock(p, to, Block.UPDATE_CLIENTS);
        // A chunk that was finished and saved before the game stopped takes no change from one beside it that has to be made
        // again, and says nothing about it. What stayed is not gone: two such plants side by side would have each other
        // asked again for ever, and no more land would be made there (0.49.2).
        if (to.getBlock() == s.getBlock() || level.getBlockState(p) == s) return false;
        for (Direction d : Direction.values()) again.enqueue(p.relative(d).asLong());
        return true;
    }

    /**
     * A tree fern on a slab that Terrain Slabs laid under it, where the chunk next door had grown it on whole ground: gets
     * its ground back, instead of standing half a block over it.
     */
    private static boolean footed(WorldGenLevel level, BlockPos p, BlockState s) {
        if (!(s.getBlock() instanceof TreeFernStemBlock || s.getBlock() instanceof TreeFernBlock)) return false;
        BlockPos under = p.below();
        BlockState slab = level.getBlockState(under);
        if (!TerrainSlabsCompat.washable(slab)) return false;
        String name = BuiltInRegistries.BLOCK.getKey(slab.getBlock()).getPath().replace("_slab", "");
        for (String whole : new String[]{name + "_block", name}) {
            BlockState ground = BuiltInRegistries.BLOCK.get(new ResourceLocation(whole)).defaultBlockState();
            if (!LandBlocks.soil(ground)) continue;
            level.setBlock(under, ground, Block.UPDATE_CLIENTS);
            if (level.getBlockState(under.below()).is(Blocks.GRASS_BLOCK)) level.setBlock(under.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            return s.canSurvive(level, p);
        }
        return false;
    }

    private static boolean faces(BlockState s) {
        for (Direction d : Direction.values()) if (MultifaceBlock.hasFace(s, d)) return true;
        return false;
    }

    /** Whether a plant has lost what it grew on. Vines hang from a bough or a strand over them too, whatever side they show. */
    static boolean loose(WorldGenLevel level, BlockPos p, BlockState s) {
        if (s.canSurvive(level, p)) return false;
        if (!(s.getBlock() instanceof VineBlock)) return true;
        BlockPos up = p.above();
        BlockState over = level.getBlockState(up);
        return !(over.getBlock() instanceof VineBlock || over.is(BlockTags.LEAVES) || over.isFaceSturdy(level, up, Direction.DOWN));
    }
}
