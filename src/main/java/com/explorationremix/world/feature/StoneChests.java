package com.explorationremix.world.feature;

import com.explorationremix.registry.ERBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.OceanRuinStructure;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Some structures' wooden chests are stone ones of the structure's own stone. An ancient city's are stone chests
 * (0.30.0; Taran: "have it generate in ancient cities and Basalt Galleries ruins", card pick "Every chest there": the
 * ice box's too, and the golden apple's in the city's heart). Then (0.34.8, Taran: "Replace chests in bastions with
 * blackstone chests, chests in fortresses with nether brick chests, chests in end cities with purpur chests, and chests
 * in pyramids with sandstone chests ... Also replace chests in ocean ruins with either stone or sandstone chests"):
 * a bastion's are blackstone chests, a Nether fortress's nether brick ones, an end city's (its ship's too) purpur ones,
 * a desert pyramid's sandstone ones, and an ocean ruin's the chest of the stone it is built of, sandstone in a warm
 * ruin and (0.35.4, Taran's card: "By ruin, new mossy chest in cold") mossy stone bricks in a cold one. A jungle
 * temple's are mossy stone brick chests too (0.36.3, Taran: "Can you have jungle temples and dungeons use mossy stone
 * brick chests?"), and so are a dungeon's, which the dungeon feature itself places ({@link #dungeonChest}).
 *
 * <p>These are vanilla's structures, built from their own pieces and templates; as each chunk of one is built
 * (StructureStartMixin, round its pieces, as its rune stones are set), every wooden chest its pieces placed there
 * becomes that chest facing the same way, holding what the wooden one held: its loot table and the seed it rolls with
 * ("Each place's own loot"), or its items, and its name. A double chest's halves both turn, each in its own chunk, so
 * they stay one chest. The chests are those the structure itself placed, the chunk's wooden chests after its pieces
 * less those before them (not those inside its pieces' outlines: a desert pyramid's treasure room lies under its
 * piece's, and a chest made before a structure may lie inside one). The Galleries' ruins place theirs as they are
 * built (GalleriesRuinsFeature).
 */
public final class StoneChests {
    private StoneChests() {}

    /** For the rig: the wooden chests made stone, by the chest's id. */
    private static final Map<String, AtomicLong> SWAPPED = new ConcurrentHashMap<>();
    /** For the rig: the dungeons' chests placed as mossy stone brick chests. */
    private static final AtomicLong DUNGEON_CHESTS = new AtomicLong();

    /**
     * The structure being built in a chunk on this thread: the chest its wooden chests become, and the wooden chests in
     * the chunk before its pieces were built there (a structure's building in a chunk never nests in another's).
     */
    private record Building(Block chest, Set<BlockPos> before) {}

    private static final ThreadLocal<Building> BUILDING = new ThreadLocal<>();

    /** Before start's pieces are built in the chunk at {@code chunkPos} ({@code box}: its blocks). */
    public static void building(StructureStart start, WorldGenLevel level, BoundingBox box, ChunkPos chunkPos) {
        Block chest = chestFor(level.registryAccess(), start.getStructure());
        BUILDING.set(chest == null ? null : new Building(chest, chests(level.getChunk(chunkPos.x, chunkPos.z), box)));
    }

    /** After start's pieces are built in the chunk at {@code chunkPos} ({@code box}: its blocks). */
    public static void placed(StructureStart start, WorldGenLevel level, BoundingBox box, ChunkPos chunkPos) {
        Building b = BUILDING.get();
        BUILDING.remove();
        if (b == null) return;
        ChunkAccess chunk = level.getChunk(chunkPos.x, chunkPos.z);
        for (BlockPos p : chests(chunk, box))
            if (!b.before.contains(p)) swap(level, chunk, p, b.chest);
    }

    /** The wooden chests in the chunk, in box. */
    static Set<BlockPos> chests(ChunkAccess chunk, BoundingBox box) {
        Set<BlockPos> out = new HashSet<>();
        for (BlockPos p : chunk.getBlockEntitiesPos())
            if (box.isInside(p) && chunk.getBlockState(p).is(Blocks.CHEST)) out.add(p.immutable());
        return out;
    }

    /**
     * The chest a dungeon sets for its loot (MonsterRoomFeatureMixin): a mossy stone brick chest in place of the wooden
     * one (0.36.3), faced as vanilla faces it, then given the dungeon's loot table and seed as the wooden one would be.
     * The dungeon's randomness is used just as before, so the room and its loot are the same but for the chest.
     */
    public static BlockState dungeonChest(BlockState chest) {
        if (!chest.is(Blocks.CHEST)) return chest;
        DUNGEON_CHESTS.incrementAndGet();
        return ERBlocks.MOSSY_STONE_BRICK_CHEST.get().defaultBlockState();
    }

    /**
     * The chest a structure's wooden chests become, or null where they stay wooden. The structures built by their own
     * code go by their type (a datapack's pyramid of the desert pyramid's type is a pyramid too); a jigsaw structure,
     * built from templates, goes by its name.
     */
    @Nullable
    public static Block chestFor(RegistryAccess access, Structure s) {
        StructureType<?> type = s.type();
        if (type == StructureType.FORTRESS) return ERBlocks.NETHER_BRICK_CHEST.get();
        if (type == StructureType.END_CITY) return ERBlocks.PURPUR_CHEST.get();
        if (type == StructureType.DESERT_PYRAMID) return ERBlocks.SANDSTONE_CHEST.get();
        if (type == StructureType.JUNGLE_TEMPLE) return ERBlocks.MOSSY_STONE_BRICK_CHEST.get();
        if (type == StructureType.OCEAN_RUIN && s instanceof OceanRuinStructure ruin)
            return (ruin.biomeTemp == OceanRuinStructure.Type.WARM ? ERBlocks.SANDSTONE_CHEST : ERBlocks.MOSSY_STONE_BRICK_CHEST).get();
        if (type != StructureType.JIGSAW) return null;
        Optional<ResourceKey<Structure>> key = access.registryOrThrow(Registries.STRUCTURE).getResourceKey(s);
        if (key.isEmpty()) return null;
        if (key.get().equals(BuiltinStructures.ANCIENT_CITY)) return ERBlocks.STONE_CHEST.get();
        if (key.get().equals(BuiltinStructures.BASTION_REMNANT)) return ERBlocks.BLACKSTONE_CHEST.get();
        return null;
    }

    /** The wooden chest at p becomes the given stone one, as it was in all else. */
    static void swap(WorldGenLevel level, ChunkAccess chunk, BlockPos p, Block chest) {
        BlockState was = chunk.getBlockState(p);
        BlockEntity old = level.getBlockEntity(p);
        CompoundTag held = old instanceof ChestBlockEntity ? old.saveWithoutMetadata() : null;
        // the wooden chest's block entity goes first: the chunk would hand it back for the stone chest otherwise
        chunk.removeBlockEntity(p);
        level.setBlock(p, chest.defaultBlockState().setValue(ChestBlock.FACING, was.getValue(ChestBlock.FACING))
                .setValue(ChestBlock.TYPE, was.getValue(ChestBlock.TYPE)).setValue(ChestBlock.WATERLOGGED, was.getValue(ChestBlock.WATERLOGGED)), 2);
        BlockEntity made = level.getBlockEntity(p);
        if (held != null && made != null) made.load(held);
        SWAPPED.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(chest).getPath(), k -> new AtomicLong()).incrementAndGet();
    }

    /** For the rig: how many wooden chests became each stone chest since the server started, by the chest's id. */
    public static Map<String, Long> swapped() {
        Map<String, Long> out = new TreeMap<>();
        SWAPPED.forEach((k, v) -> out.put(k, v.get()));
        return out;
    }

    /** For the rig: how many dungeons' chests were placed as mossy stone brick chests since the server started. */
    public static long dungeonChests() {
        return DUNGEON_CHESTS.get();
    }
}
