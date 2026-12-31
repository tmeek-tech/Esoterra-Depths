package com.explorationremix.world.feature;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.SectionReader;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.objects.Reference2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * The Blue Reaches' glow gardens (0.43.2): reads the chunk's rock and a few blocks round it, lets {@link GlowGardens}
 * plan what grows where, and plants it. Once per chunk, at the end of its making, after the ways are opened: the plants
 * stand on the ground the chunk ends up with, so none is left in the air by a later dig, and they take no room from the
 * water, the reeds and the ledges' climbing vines, which are all there by then.
 */
public final class GlowGardensFeature extends Feature<NoneFeatureConfiguration> {
    private static final ResourceKey<Biome> RIFT = ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "deep_blue_rift"));
    /** The rift's own rock: what its plants root in and its lichen and sapphires grow on. */
    private static final TagKey<Block> ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "blue_rift_walls"));

    public GlowGardensFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int bottom = t.shape.bottom(Terrain.BLUE), rows = t.shape.height(Terrain.BLUE);
        if (!inRift(level.getChunk(cp.x, cp.z), bottom, rows)) return false;
        GlowGardens.Rock rock = read(level, cp, bottom, rows);
        GlowGardens.Rift rift = new GlowGardens.Rift() {
            private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

            @Override
            public boolean at(int x, int y, int z) { return level.getBiome(p.set(x, y, z)).is(RIFT); }

            @Override
            public boolean bridge(int x, int y, int z) { return t.network.bridgeBlock(x, y, z); }
        };
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean[] any = new boolean[1];
        GlowGardens.plan(rock, t.seed, rift, (what, x, y, z, with) -> any[0] |= grow(level, p.set(x, y, z), what, with));
        return any[0];
    }

    /** Whether any of the chunk's rows is the rift's. */
    private static boolean inRift(ChunkAccess chunk, int bottom, int rows) {
        for (int i = chunk.getSectionIndex(bottom), last = chunk.getSectionIndex(bottom + rows - 1); i <= last; i++)
            if (chunk.getSection(i).getBiomes().maybeHas(b -> b.is(RIFT))) return true;
        return false;
    }

    /** The layer's blocks in the chunk and {@link GlowGardens#REACH} round it, as the plan sees them. */
    private static GlowGardens.Rock read(WorldGenLevel level, ChunkPos cp, int bottom, int rows) {
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ(), reach = GlowGardens.REACH;
        GlowGardens.Rock rock = new GlowGardens.Rock(x0, bottom, z0, rows);
        Reference2ByteOpenHashMap<BlockState> kinds = new Reference2ByteOpenHashMap<>();
        kinds.defaultReturnValue((byte) -1);
        SectionReader.Kinds kind = s -> {
            byte k = kinds.getByte(s);
            if (k < 0) kinds.put(s, k = kind(s));
            return k;
        };
        SectionReader reader = SectionReader.get();
        byte[] own = new byte[SectionReader.SIZE];
        for (int cx = cp.x - 1; cx <= cp.x + 1; cx++) for (int cz = cp.z - 1; cz <= cp.z + 1; cz++) {
            if (!level.hasChunk(cx, cz)) continue;
            ChunkAccess chunk = level.getChunk(cx, cz);
            int ax = Math.max(x0 - reach, SectionPos.sectionToBlockCoord(cx)), bx = Math.min(x0 + 15 + reach, SectionPos.sectionToBlockCoord(cx, 15));
            int az = Math.max(z0 - reach, SectionPos.sectionToBlockCoord(cz)), bz = Math.min(z0 + 15 + reach, SectionPos.sectionToBlockCoord(cz, 15));
            boolean whole = cx == cp.x && cz == cp.z;
            for (int sy = SectionPos.blockToSectionCoord(bottom); sy <= SectionPos.blockToSectionCoord(bottom + rows - 1); sy++) {
                LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sy));
                int ay = Math.max(bottom, SectionPos.sectionToBlockCoord(sy)), by = Math.min(bottom + rows - 1, SectionPos.sectionToBlockCoord(sy, 15));
                // (of the chunks beside it only the edge is wanted)
                int all = whole ? reader.read(section, kind, own) : reader.list(section, kind);
                for (int y = ay; y <= by; y++) for (int z = az; z <= bz; z++) for (int x = ax, row = (y & 15) << 8 | (z & 15) << 4; x <= bx; x++)
                    rock.set(x, y, z, (byte) (all != SectionReader.MIXED ? all : whole ? own[row | x & 15] : reader.kindAt(row | x & 15)));
            }
        }
        return rock;
    }

    /** What a block is to a plant. */
    private static byte kind(BlockState s) {
        if (s.isAir()) return GlowGardens.OPEN;
        FluidState fluid = s.getFluidState();
        if (!fluid.isEmpty()) {
            if (!fluid.is(FluidTags.WATER)) return GlowGardens.TAKEN;
            // the lichen of the streams' beds makes way for a sapphire
            if (s.getBlock() instanceof MultifaceBlock) return GlowGardens.WATER;
            return !s.is(Blocks.WATER) ? GlowGardens.TAKEN : fluid.isSource() ? GlowGardens.WATER : GlowGardens.FALL;
        }
        if (s.is(ROCK)) return GlowGardens.ROCK;
        // Terrain Slabs' slabs: one laid on a floor bears plants, one under a ceiling only fills its block
        Direction laidOn = TerrainSlabsCompat.laidOn(s);
        if (laidOn != null) return laidOn == Direction.DOWN ? GlowGardens.SLAB : GlowGardens.SOLID;
        return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) ? GlowGardens.SOLID : GlowGardens.TAKEN;
    }

    /** Plants one growth of the plan's, if it can live there. */
    private static boolean grow(WorldGenLevel level, BlockPos.MutableBlockPos p, GlowGardens.Growth what, int with) {
        return switch (what) {
            case MUSHROOM -> set(level, p, ERBlocks.BLUE_GLOW_MUSHROOM.get().defaultBlockState());
            case GLOWBELL -> set(level, p, ERBlocks.GLOWBELL.get().defaultBlockState());
            case PAGODA -> {
                BlockState foot = ERBlocks.PAGODA_FUNGUS.get().defaultBlockState();
                yield set(level, p, foot.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER))
                        && set(level, p.move(Direction.UP), foot.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
            }
            case LICHEN -> {
                BlockState s = ERBlocks.BLUE_LICHEN.get().defaultBlockState();
                for (Direction d : Direction.values()) if ((with & 1 << d.get3DDataValue()) != 0) s = s.setValue(MultifaceBlock.getFaceProperty(d), true);
                yield set(level, p, s);
            }
            case VINE -> ClimbVinesFeature.hang(level, p.getX(), p.getY(), p.getY() - with + 1, p.getZ(), ERBlocks.BLUE_GLOW_VINES.get(),
                    ERBlocks.BLUE_GLOW_VINES_PLANT.get());
            case SMALL_BUD -> crystal(level, p, ERBlocks.SMALL_SAPPHIRE_BUD.get(), with);
            case MEDIUM_BUD -> crystal(level, p, ERBlocks.MEDIUM_SAPPHIRE_BUD.get(), with);
            case LARGE_BUD -> crystal(level, p, ERBlocks.LARGE_SAPPHIRE_BUD.get(), with);
            case CLUSTER -> crystal(level, p, ERBlocks.SAPPHIRE_CLUSTER.get(), with);
        };
    }

    /** A crystal pointing to the side {@code out}, holding the water it stands in. */
    private static boolean crystal(WorldGenLevel level, BlockPos p, Block crystal, int out) {
        boolean water = level.getFluidState(p).is(Fluids.WATER);
        if (!set(level, p, crystal.defaultBlockState().setValue(AmethystClusterBlock.FACING, Direction.from3DDataValue(out))
                .setValue(AmethystClusterBlock.WATERLOGGED, water))) return false;
        if (water) level.scheduleTick(p.immutable(), Fluids.WATER, 0);
        return true;
    }

    private static boolean set(WorldGenLevel level, BlockPos p, BlockState s) {
        if (!s.canSurvive(level, p)) return false;
        level.setBlock(p, s, 2);
        return true;
    }
}
