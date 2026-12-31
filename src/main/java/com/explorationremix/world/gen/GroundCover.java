package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.mixin.accessor.SurfaceContextAccessor;
import com.explorationremix.world.surface.SubBiomes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.BlockColumn;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.level.levelgen.SurfaceSystem;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;

import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The game's own way through a chunk to lay its ground cover ({@code SurfaceSystem.buildSurface}), with the chunk's blocks
 * read section by section ({@link SectionReader}, 0.51.0).
 *
 * <p>The game goes down every column and asks the chunk for each block, and before that once more to find where the run of
 * rock it lies in ends; the surface rules are then asked about the plain stone among them. A deep world's chunk holds
 * 280,000 blocks, so the asking alone took four tenths of the ground cover's work. Here each column is a row of small
 * numbers (air, fluid, rock, plain stone), the rules are asked about the same blocks in the same order with the same answers
 * to what they ask of the column, and what they give is laid the same.
 */
public final class GroundCover {
    /** What a block is to the ground cover; the two rocks are the highest. */
    private static final byte AIR = 0, FLUID = 1, ROCK = 2, PLAIN = 3;

    /** What the game's surface system lends: its plain stone and the two shapes it adds to a column itself. */
    public interface Ground {
        BlockState er$plain();
        /** The badlands' pillars, before a column is covered. */
        void er$pillars(BlockColumn column, int x, int z, int top, LevelHeightAccessor level);
        /** The frozen oceans' icebergs, after it is. */
        void er$icebergs(int lowest, Biome biome, BlockColumn column, BlockPos.MutableBlockPos pos, int x, int z, int top);
    }

    /** The heights a chunk keeps while its ground is laid. */
    private static final Set<Heightmap.Types> HEIGHTS = EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG);
    private static final ThreadLocal<byte[]> BLOCKS = ThreadLocal.withInitial(() -> new byte[0]);
    /** What Mixin calls a method that takes part in one of the game's own, "handler$abc000$name". */
    private static final Pattern HANDLER = Pattern.compile("\\w+\\$[a-z]{3}\\d{3}\\$.*");
    private static volatile Boolean ours;

    private GroundCover() {}

    /**
     * Lays the ground cover of a chunk being made. False, with nothing done, where the game's own way has to be taken: for
     * an old world's chunk being deepened, and where another mod has a hand in the game's method.
     */
    public static boolean lay(SurfaceSystem system, RandomState random, BiomeManager biomes, Registry<Biome> registry, boolean legacy,
                              WorldGenerationContext world, ChunkAccess chunk, NoiseChunk noise, SurfaceRules.RuleSource rules) {
        if (!(chunk instanceof ProtoChunk) || chunk.isUpgrading() || !HEIGHTS.equals(chunk.getStatus().heightmapsAfter()) || !ours()) return false;
        Ground ground = (Ground) system;
        BlockState plain = ground.er$plain();
        FarRows far = FarRows.of(chunk);
        int min = far != null ? far.getMinBuildHeight() : chunk.getMinBuildHeight(), rows = chunk.getMaxBuildHeight() - min;
        Column column = new Column(chunk, plain, min, rows);
        SurfaceRules.Context ctx = SurfaceContextAccessor.er$create(system, random, chunk, noise, SubBiomes.grounds(biomes::getBiome), registry, world);
        SurfaceContextAccessor at = (SurfaceContextAccessor) (Object) ctx;
        SurfaceRules.SurfaceRule rule = rules.apply(ctx);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        byte[] kinds = column.kinds;
        for (int dx = 0; dx < 16; dx++)
            for (int dz = 0; dz < 16; dz++) {
                int x = minX + dx, z = minZ + dz, top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz) + 1;
                column.at(x, z);
                Holder<Biome> biome = biomes.getBiome(pos.set(x, legacy ? 0 : top, z));
                if (biome.is(Biomes.ERODED_BADLANDS)) ground.er$pillars(column, x, z, top, chunk);
                at.er$updateXZ(x, z);
                int first = column.first, above = 0, water = Integer.MIN_VALUE, foot = Integer.MAX_VALUE;
                for (int r = Math.min(chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, dx, dz) + 1 - min, rows - 1); r >= 0; r--) {
                    byte kind = kinds[first + r];
                    if (kind == AIR) {
                        above = 0;
                        water = Integer.MIN_VALUE;
                    } else if (kind == FLUID) {
                        if (water == Integer.MIN_VALUE) water = min + r + 1;
                    } else {
                        above++;
                        if (kind != PLAIN) continue;
                        if (foot > r) {
                            foot = r;
                            while (foot > 0 && kinds[first + foot - 1] >= ROCK) foot--;
                        }
                        at.er$updateY(above, r - foot + 1, water, x, min + r, z);
                        BlockState cover = rule.tryApply(x, min + r, z);
                        if (cover != null) column.cover(min + r, cover);
                    }
                }
                if (biome.is(Biomes.FROZEN_OCEAN) || biome.is(Biomes.DEEP_FROZEN_OCEAN))
                    ground.er$icebergs(at.er$minSurfaceLevel(), biome.value(), column, pos, x, z, top);
            }
        return true;
    }

    /** One column of the chunk after another: what its blocks are, and the way to set one. */
    private static final class Column implements BlockColumn {
        private final ChunkAccess chunk;
        private final LevelChunkSection[] sections;
        private final BlockState plain;
        private final LevelHeightAccessor built;
        private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        private final int min, rows, bottom;
        /** The blocks from row {@code min} up, column by column. */
        final byte[] kinds;
        /** Where the column's own begin in them. */
        int first;
        /** Under this height no block set changes the column's heights. */
        private int deep;

        Column(ChunkAccess chunk, BlockState plain, int min, int rows) {
            this.chunk = chunk;
            this.plain = plain;
            this.min = min;
            this.rows = rows;
            sections = chunk.getSections();
            bottom = chunk.getMinBuildHeight();
            built = chunk.getHeightAccessorForGeneration();
            byte[] k = BLOCKS.get();
            if (k.length < 256 * rows) BLOCKS.set(k = new byte[256 * rows]);
            kinds = k;
            SectionReader reader = SectionReader.get();
            for (int from = 0; from < rows; from += 16) {
                LevelChunkSection section = sections[from + min - bottom >> 4];
                if (section.hasOnlyAir()) SectionReader.fillColumns(AIR, k, rows, from);
                else reader.readColumns(section, this::kind, k, rows, from);
            }
        }

        private int kind(BlockState s) {
            return s == plain ? PLAIN : s.isAir() ? AIR : s.getFluidState().isEmpty() ? ROCK : FLUID;
        }

        void at(int x, int z) {
            pos.set(x, 0, z);
            first = ((x & 15) << 4 | z & 15) * rows;
            heights();
        }

        /** The heights the game keeps of a chunk being made: a block two or more under the lower one leaves both alone. */
        private void heights() {
            int x = pos.getX() & 15, z = pos.getZ() & 15;
            deep = Math.min(chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z), chunk.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z));
        }

        /** Lays what a rule gave for a block. */
        void cover(int y, BlockState state) {
            if (y < deep && state.getFluidState().isEmpty()) {
                sections[y - bottom >> 4].setBlockState(pos.getX() & 15, y & 15, pos.getZ() & 15, state, false);
            } else {
                setBlock(y, state);
                heights();
            }
        }

        @Override
        public BlockState getBlock(int y) { return chunk.getBlockState(pos.setY(y)); }

        /** As the game's own column sets one. */
        @Override
        public void setBlock(int y, BlockState state) {
            if (y < built.getMinBuildHeight() || y >= built.getMaxBuildHeight()) return;
            chunk.setBlockState(pos.setY(y), state, false);
            if (!state.getFluidState().isEmpty()) chunk.markPosForPostprocessing(pos);
            if (y >= min && y < min + rows) kinds[first + y - min] = (byte) kind(state);
        }

        @Override
        public String toString() { return "Ground cover of " + chunk.getPos(); }
    }

    /**
     * Whether no other mod takes part in what the game's surface system does; asked of the class once, as it is in this
     * game. Which of its methods another's part belongs to can't be told, so any at all leaves the game its own way.
     */
    private static boolean ours() {
        Boolean o = ours;
        if (o == null) {
            String other = null;
            for (Method m : SurfaceSystem.class.getDeclaredMethods()) {
                MixinMerged by = m.getAnnotation(MixinMerged.class);
                if (by == null || by.mixin().startsWith("com.explorationremix.")) continue;
                if (HANDLER.matcher(m.getName()).matches() || m.getParameterCount() == 8) other = by.mixin();
            }
            ours = o = other == null;
            if (other != null) ExplorationRemix.LOGGER.info("The ground cover is laid the game's own way, block by block: {} takes part in it", other);
        }
        return o;
    }
}
