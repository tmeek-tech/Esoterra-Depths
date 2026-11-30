package com.explorationremix.world.feature;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * An ancient city's chests are stone chests (0.30.0; Taran: "have it generate in ancient cities and Basalt Galleries
 * ruins", card pick "Every chest there": the ice box's too, and the golden apple's in the city's heart). The city is
 * vanilla's, built from its own templates; as each chunk of it is built (StructureStartMixin, after its pieces, as its
 * rune stones are set), every wooden chest its pieces placed there becomes a stone chest facing the same way, holding
 * what the wooden one held: its loot table and the seed it rolls with ("Each place's own loot"), or its items, and its
 * name. The Galleries' ruins place theirs as they are built (GalleriesRuinsFeature).
 */
public final class StoneChests {
    private StoneChests() {}

    /** For the rig: the wooden chests made stone in ancient cities. */
    public static final AtomicLong CITY_CHESTS = new AtomicLong();

    /** After start's pieces are built in the chunk at {@code chunkPos} ({@code box}: its blocks). */
    public static void placed(StructureStart start, WorldGenLevel level, BoundingBox box, ChunkPos chunkPos) {
        if (RuneStoneStructures.Site.of(level.registryAccess(), start.getStructure()) != RuneStoneStructures.Site.CITY) return;
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        List<BlockPos> chests = new ArrayList<>();
        for (BlockPos p : chunk.getBlockEntitiesPos())
            if (box.isInside(p) && chunk.getBlockState(p).is(Blocks.CHEST) && inside(start, p)) chests.add(p.immutable());
        for (BlockPos p : chests) swap(level, chunk, p);
    }

    /** Whether p lies in one of start's pieces. */
    static boolean inside(StructureStart start, BlockPos p) {
        for (StructurePiece piece : start.getPieces())
            if (piece.getBoundingBox().isInside(p)) return true;
        return false;
    }

    /** The wooden chest at p becomes a stone one, as it was in all else. */
    static void swap(WorldGenLevel level, ChunkAccess chunk, BlockPos p) {
        BlockState was = chunk.getBlockState(p);
        BlockEntity old = level.getBlockEntity(p);
        CompoundTag held = old instanceof ChestBlockEntity ? old.saveWithoutMetadata() : null;
        // the wooden chest's block entity goes first: the chunk would hand it back for the stone chest otherwise
        chunk.removeBlockEntity(p);
        level.setBlock(p, ERBlocks.STONE_CHEST.get().defaultBlockState().setValue(ChestBlock.FACING, was.getValue(ChestBlock.FACING))
                .setValue(ChestBlock.TYPE, was.getValue(ChestBlock.TYPE)).setValue(ChestBlock.WATERLOGGED, was.getValue(ChestBlock.WATERLOGGED)), 2);
        BlockEntity made = level.getBlockEntity(p);
        if (held != null && made != null) made.load(held);
        CITY_CHESTS.incrementAndGet();
    }
}
