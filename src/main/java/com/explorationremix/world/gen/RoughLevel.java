package com.explorationremix.world.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkSource;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Predicate;

/**
 * A stand-in for a level, for what grows ({@link TreeLand}, 0.50.4) or is built ({@link SiteLand}, 0.50.8) on the first rough far land:
 * its ground, and what is set on it. It loads no chunks, and what asks for one fails.
 */
abstract class RoughLevel implements WorldGenLevel {
    static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            STONE = Blocks.STONE.defaultBlockState();

    final ServerLevel level;
    final int sea;

    RoughLevel(ServerLevel level, int sea) {
        this.level = level;
        this.sea = sea;
    }

    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public boolean isStateAtPosition(BlockPos p, Predicate<BlockState> is) { return is.test(getBlockState(p)); }
    @Override public boolean isFluidAtPosition(BlockPos p, Predicate<FluidState> is) { return is.test(getFluidState(p)); }
    @Override public boolean removeBlock(BlockPos p, boolean moving) { return setBlock(p, AIR, 3, 512); }
    @Override public boolean destroyBlock(BlockPos p, boolean drops, @Nullable Entity by, int depth) { return setBlock(p, AIR, 3, 512); }
    @Override @Nullable public BlockEntity getBlockEntity(BlockPos p) { return null; }

    @Override public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) { return getNoiseBiome(x, y, z); }
    @Override public BiomeManager getBiomeManager() { return level.getBiomeManager().withDifferentSource(this); }

    @Override public long getSeed() { return level.getSeed(); }
    @Override public ServerLevel getLevel() { return level; }
    @Override public MinecraftServer getServer() { return level.getServer(); }
    @Override public RegistryAccess registryAccess() { return level.registryAccess(); }
    @Override public FeatureFlagSet enabledFeatures() { return level.enabledFeatures(); }
    @Override public DimensionType dimensionType() { return level.dimensionType(); }
    @Override public LevelData getLevelData() { return level.getLevelData(); }
    @Override public WorldBorder getWorldBorder() { return level.getWorldBorder(); }
    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
    @Override public int getSeaLevel() { return sea; }
    @Override public int getSkyDarken() { return 0; }
    @Override public boolean isClientSide() { return false; }
    @Override public float getShade(Direction d, boolean shade) { return 1; }
    @Override public RandomSource getRandom() { return RandomSource.create(); }
    @Override public long nextSubTickCount() { return 0; }
    @Override public LevelTickAccess<Block> getBlockTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public LevelTickAccess<Fluid> getFluidTicks() { return BlackholeTickAccess.emptyLevelList(); }
    @Override public boolean hasChunk(int x, int z) { return true; }

    @Override
    public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean make) { throw new UnsupportedOperationException("there are no chunks in the rough far land"); }

    @Override public ChunkSource getChunkSource() { throw new UnsupportedOperationException("there are no chunks in the rough far land"); }

    @Override public DifficultyInstance getCurrentDifficultyAt(BlockPos p) { return new DifficultyInstance(getDifficulty(), 0, 0, 0); }
    @Override public List<Entity> getEntities(@Nullable Entity but, AABB box, Predicate<? super Entity> which) { return List.of(); }
    @Override public <T extends Entity> List<T> getEntities(EntityTypeTest<Entity, T> type, AABB box, Predicate<? super T> which) { return List.of(); }
    @Override public List<? extends Player> players() { return List.of(); }
    @Override public void playSound(@Nullable Player by, BlockPos p, SoundEvent sound, SoundSource source, float volume, float pitch) {}
    @Override public void addParticle(ParticleOptions what, double x, double y, double z, double dx, double dy, double dz) {}
    @Override public void levelEvent(@Nullable Player by, int type, BlockPos p, int data) {}
    @Override public void gameEvent(GameEvent event, Vec3 at, GameEvent.Context by) {}
}
