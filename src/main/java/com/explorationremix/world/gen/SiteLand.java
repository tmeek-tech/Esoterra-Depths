package com.explorationremix.world.gen;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.Collection;

/**
 * A level that holds nothing but the ground round one building, the water on it and what is built there, for a village's or a
 * ruin's own pieces to be built on ({@link FarBuildings}, 0.50.8). The ground is worked out chunk by chunk where a piece looks
 * at it.
 */
final class SiteLand extends RoughLevel {
    /** The ground and the blocks of one chunk. */
    final class Tile {
        final int x0, z0;
        /** By column, its place over x first: the height just above the ground, and just above the highest block that was set. */
        final int[] ground = new int[256];
        private final int[] top = new int[256];
        /** What was set, by sections of 16 blocks from the world's bottom up: null where nothing was. */
        final BlockState[][] set = new BlockState[(getHeight() + 15) / 16][];
        @Nullable private BlockState soil;

        Tile(int cx, int cz) {
            x0 = cx << 4;
            z0 = cz << 4;
            Arrays.fill(top, Integer.MIN_VALUE);
            for (int c = 0; c < 256; c++) {
                int x = x0 + (c & 15), z = z0 + (c >> 4);
                ground[c] = moved.above(x, z, (exact ? oracle.top(x, z) : oracle.built(x, z)) + 1);
            }
        }

        @Nullable
        BlockState at(int column, int y) {
            int k = y - getMinBuildHeight() >> 4;
            BlockState[] s = k < 0 || k >= set.length ? null : set[k];
            return s == null ? null : s[column | (y & 15) << 8];
        }

        private void put(int column, int y, BlockState b) {
            int k = y - getMinBuildHeight() >> 4;
            if (k < 0 || k >= set.length) return;
            if (set[k] == null) set[k] = new BlockState[4096];
            set[k][column | (y & 15) << 8] = b;
            if (!b.isAir()) top[column] = Math.max(top[column], y + 1);
            else if (top[column] == y + 1) {
                do top[column]--; while (top[column] > ground[column] && (at(column, top[column] - 1) == null || at(column, top[column] - 1).isAir()));
            }
        }

        /** What lies on the ground here. */
        private BlockState soil() {
            if (soil == null) soil = soils.at(x0 + 8, ground[8 + 16 * 8], z0 + 8);
            return soil;
        }
    }

    /** What tops the land at a place whose ground ends there. */
    interface Soils { BlockState at(int x, int above, int z); }

    private final SurfaceOracle oracle;
    /** Whether the ground is told as its chunks will have it, and not as the rough land has it, which is a block off that here and there. */
    private final boolean exact;
    private final SiteGround moved;
    private final Soils soils;
    private final Long2ObjectOpenHashMap<Tile> tiles = new Long2ObjectOpenHashMap<>();
    /** The one asked for last. */
    private Tile last;

    SiteLand(ServerLevel level, SurfaceOracle oracle, boolean exact, SiteGround moved, Soils soils) {
        super(level, oracle.seaLevel());
        this.oracle = oracle;
        this.exact = exact;
        this.moved = moved;
        this.soils = soils;
    }

    private Tile tile(int x, int z) {
        if (last != null && last.x0 == (x & -16) && last.z0 == (z & -16)) return last;
        return last = tiles.computeIfAbsent(ChunkPos.asLong(x >> 4, z >> 4), k -> new Tile(x >> 4, z >> 4));
    }

    Collection<Tile> tiles() { return tiles.values(); }

    private static int column(int x, int z) { return x & 15 | (z & 15) << 4; }

    @Override
    public BlockState getBlockState(BlockPos p) {
        Tile t = tile(p.getX(), p.getZ());
        int c = column(p.getX(), p.getZ()), y = p.getY();
        BlockState b = t.at(c, y);
        if (b != null) return b;
        int up = y - t.ground[c];
        return up >= 0 ? y < sea ? WATER : AIR : up == -1 ? t.soil() : up >= -4 ? DIRT : STONE;
    }

    @Override
    public boolean setBlock(BlockPos p, BlockState s, int flags, int depth) {
        tile(p.getX(), p.getZ()).put(column(p.getX(), p.getZ()), p.getY(), s);
        return true;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        Tile t = tile(x, z);
        int c = column(x, z), y = t.ground[c];
        if (type != Heightmap.Types.OCEAN_FLOOR_WG && type != Heightmap.Types.WORLD_SURFACE_WG) y = Math.max(y, t.top[c]);
        return type == Heightmap.Types.OCEAN_FLOOR_WG || type == Heightmap.Types.OCEAN_FLOOR ? y : Math.max(sea, y);
    }

    /** A piece asks for the chunk of a fence or a torch, for the game to look at that once more later on. */
    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean make) { return new Marks(new ChunkPos(x, z)); }

    /** Holds nothing itself, and forgets what is marked in it. */
    private final class Marks extends ProtoChunk {
        Marks(ChunkPos at) { super(at, UpgradeData.EMPTY, LevelHeightAccessor.create(SiteLand.this.getMinBuildHeight(), 16), level.registryAccess().registryOrThrow(Registries.BIOME), null); }

        @Override public BlockState getBlockState(BlockPos p) { return SiteLand.this.getBlockState(p); }
        @Override public FluidState getFluidState(BlockPos p) { return SiteLand.this.getFluidState(p); }
        @Override public BlockState setBlockState(BlockPos p, BlockState s, boolean moving) {
            BlockState was = SiteLand.this.getBlockState(p);
            SiteLand.this.setBlock(p, s, 2, 0);
            return was;
        }
        @Override public int getHeight(Heightmap.Types type, int x, int z) { return SiteLand.this.getHeight(type, getPos().getBlockX(x & 15), getPos().getBlockZ(z & 15)) - 1; }
        @Override public void markPosForPostprocessing(BlockPos p) {}
    }

    @Override public boolean addFreshEntity(Entity e) { return true; }

    @Override public Holder<Biome> getBiome(BlockPos p) { return oracle.biome(p.getX(), p.getZ()); }
    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z) { return oracle.biome(x << 2, z << 2); }
}
