package com.explorationremix.world.gen;

import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.surface.HeightBands;
import com.explorationremix.world.surface.SubBiomes;
import it.unimi.dsi.fastutil.longs.Long2FloatFunction;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.Climate;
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
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.LevelTickAccess;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * A level that holds nothing but the ground of a square of rough far land and the water on it, for the lands' own trees to
 * grow on ({@link FarTrees}, 0.50.4). Of what is set it remembers the wood and leaves, up to 64 blocks over the ground of
 * each block, the pink petals on it, and nothing else. It loads no chunks: a feature that asks for one fails.
 */
final class TreeLand implements WorldGenLevel, LandPlan {
    /** How many blocks over its ground a column's trees are remembered. */
    static final int HIGH = 64;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState(), WATER = Blocks.WATER.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(),
            STONE = Blocks.STONE.defaultBlockState(), PETALS = Blocks.PINK_PETALS.defaultBlockState();

    private final ServerLevel level;
    private final SurfaceOracle oracle;
    private final int sea;
    /** How the ground lies: where it begins, how far apart its rough columns are and how many there are a side, and how wide it is in blocks. */
    final RoughPiece piece;
    final int x0, z0, step, side, width;
    /** By rough column, its place over x first: the height it shows, just above the ground at its highest, and its biome. */
    final int[] rough;
    final Holder<Biome>[] biomes;
    /** By corner of the rough columns, what trees stand on there, as far as any was asked for. */
    private final FarTrees.Footing[] footings;
    private final Soils soils;
    /** By block, its place over x first: the height just above the ground, and whether a slab of Terrain Slabs or petals lie on it; none in a land that remembers no trees. */
    final int[] ground;
    private final boolean[] slab, petals;
    /** By block, a bit for each block over the ground, the lowest first; null in a land that remembers no trees. */
    final long[] wood, leaves;
    /** By block, which of {@link #kinds} its leaves and its wood are. */
    private final byte[] leaf, log;
    private final List<BlockState> kinds = new ArrayList<>();
    /** In a land that remembers no trees: what lies round about it, the lands as its columns tell them, and how warm it is by squares of {@link #WARM} blocks or four columns. */
    private final Long2ObjectOpenHashMap<Holder<Biome>> outside = new Long2ObjectOpenHashMap<>();
    private final SubBiomes.Land round;
    private final Long2FloatOpenHashMap warmth = new Long2FloatOpenHashMap();
    private static final int WARM = 64;

    /** What trees stand on at a corner of the rough columns, where a land lies there. */
    interface Soils { FarTrees.Footing at(int corner, Holder<Biome> land); }

    TreeLand(ServerLevel level, SurfaceOracle oracle, RoughPiece piece, Holder<Biome>[] biomes, Soils soils, boolean trees) {
        this.level = level;
        this.oracle = oracle;
        this.sea = oracle.seaLevel();
        this.piece = piece;
        x0 = piece.x0();
        z0 = piece.z0();
        step = piece.step();
        side = piece.width();
        width = side * step;
        rough = new int[side * side];
        for (int c = 0; c < rough.length; c++) rough[c] = piece.ground()[piece.corner(c % side, c / side)];
        this.biomes = biomes;
        this.soils = soils;
        footings = new FarTrees.Footing[(side + 1) * (side + 1)];
        int n = trees ? width * width : 0;
        ground = trees ? new int[n] : null;
        slab = new boolean[n];
        petals = new boolean[n];
        wood = trees ? new long[n] : null;
        leaves = trees ? new long[n] : null;
        leaf = new byte[n];
        log = new byte[n];
        round = oracle.round(Math.max(4, step));
    }

    boolean holdsTrees() { return leaves != null; }

    /** Lays the ground of each block, and the slabs on it. */
    void layGround() {
        for (int j = 0, b = 0; j < width; j++) for (int i = 0; i < width; i++) ground[b++] = piece.at(i, j);
        laySlabs();
    }

    /**
     * Terrain Slabs lays a slab at the foot of each step of a single block, where the ground does not fall away behind it, and
     * before anything grows. Most trees do not stand on one, so that on a steep hill there are far fewer of them.
     */
    private void laySlabs() {
        for (int j = 1, b = width + 1; j < width - 1; j++, b += 2)
            for (int i = 1; i < width - 1; i++, b++) {
                int y = ground[b];
                slab[b] = y >= sea && (foot(y, b, 1) || foot(y, b, -1) || foot(y, b, width) || foot(y, b, -width))
                        && TerrainSlabsCompat.slabFor(footing(x0 + i, z0 + j).soil().getBlock()) != null;
            }
    }

    private boolean foot(int y, int b, int to) { return ground[b + to] == y + 1 && ground[b - to] >= y; }

    /**
     * What stands at a place stands on this: where the trees themselves grow, on what tops the place's own column, else on the soil
     * of the corner next to it. A wide column's highest is bare rock on many a wooded hillside.
     */
    FarTrees.Footing footing(int x, int z) {
        int a = Mth.clamp(x - x0, 0, width - 1), b = Mth.clamp(z - z0, 0, width - 1), c = a / step + side * (b / step);
        int corner = leaves != null ? piece.corner(a / step, b / step) : (a + step / 2) / step + (side + 1) * ((b + step / 2) / step);
        FarTrees.Footing foot = footings[corner];
        return foot != null && foot.land() == biomes[c] ? foot : (footings[corner] = soils.at(corner, biomes[c]));
    }

    /** The place of a rough column in the arrays; past the edge, the nearest one's. */
    int column(int x, int z) { return Mth.clamp(x - x0, 0, width - 1) / step + side * (Mth.clamp(z - z0, 0, width - 1) / step); }

    /** The place of a block in the arrays of the trees; past the edge, the nearest one's. */
    int block(int x, int z) { return Mth.clamp(x - x0, 0, width - 1) + width * Mth.clamp(z - z0, 0, width - 1); }

    /** The height just above the ground at a block; past the edge, the nearest one's. */
    private int ground(int x, int z) { return leaves == null ? piece.at(x - x0, z - z0) : ground[block(x, z)]; }

    private boolean holds(int x, int z) { return leaves != null && x >= x0 && z >= z0 && x < x0 + width && z < z0 + width; }

    /** The leaves over a block, or null. */
    @Nullable
    BlockState leavesOf(int block) { return leaves[block] == 0 ? null : kinds.get(leaf[block]); }

    /** The wood over a block, or null. */
    @Nullable
    BlockState woodOf(int block) { return wood[block] == 0 ? null : kinds.get(log[block]); }

    private byte kind(BlockState s) {
        BlockState plain = s.getBlock().defaultBlockState();
        int i = kinds.indexOf(plain);
        if (i < 0) {
            if (kinds.size() > Byte.MAX_VALUE) return 0;
            i = kinds.size();
            kinds.add(plain);
        }
        return (byte) i;
    }

    @Override
    public BlockState getBlockState(BlockPos p) {
        int b = leaves == null ? 0 : block(p.getX(), p.getZ()), up = p.getY() - ground(p.getX(), p.getZ());
        if (up < 0) return up == -1 ? footing(p.getX(), p.getZ()).soil() : up >= -4 ? DIRT : STONE;
        if (leaves != null && up < HIGH) {
            if ((wood[b] >>> up & 1) != 0) return kinds.get(log[b]);
            if ((leaves[b] >>> up & 1) != 0) return kinds.get(leaf[b]);
            if (up == 0 && slab[b]) {
                Block s = TerrainSlabsCompat.slabFor(footing(p.getX(), p.getZ()).soil().getBlock());
                if (s != null) return s.defaultBlockState();
            }
            if (up == 0 && petals[b]) return PETALS;
        }
        return p.getY() < sea ? WATER : AIR;
    }

    @Override
    public boolean setBlock(BlockPos p, BlockState s, int flags, int depth) {
        if (!holds(p.getX(), p.getZ())) return true;
        int c = block(p.getX(), p.getZ()), up = p.getY() - ground[c];
        if (up < 0 || up >= HIGH) return true;
        long bit = 1L << up;
        if (s.is(BlockTags.LEAVES)) {
            if (leaves[c] == 0) leaf[c] = kind(s);
            leaves[c] |= bit;
            wood[c] &= ~bit;
        } else if (s.is(BlockTags.LOGS)) {
            if (wood[c] == 0) log[c] = kind(s);
            wood[c] |= bit;
            leaves[c] &= ~bit;
        } else if (s.isAir()) {
            wood[c] &= ~bit;
            leaves[c] &= ~bit;
        } else if (up == 0 && s.is(Blocks.PINK_PETALS)) petals[c] = true;
        return true;
    }

    @Override
    public int getHeight(Heightmap.Types type, int x, int z) {
        int y = ground(x, z);
        if (leaves != null) {
            int b = block(x, z);
            if (slab[b]) y++;
            if (type != Heightmap.Types.OCEAN_FLOOR_WG && type != Heightmap.Types.WORLD_SURFACE_WG)
                y = Math.max(y, ground[b] + HIGH - Long.numberOfLeadingZeros(type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES ? wood[b] : wood[b] | leaves[b]));
        }
        return type == Heightmap.Types.OCEAN_FLOOR_WG || type == Heightmap.Types.OCEAN_FLOOR ? y : Math.max(sea, y);
    }

    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public boolean isStateAtPosition(BlockPos p, Predicate<BlockState> is) { return is.test(getBlockState(p)); }
    @Override public boolean isFluidAtPosition(BlockPos p, Predicate<FluidState> is) { return is.test(getFluidState(p)); }
    @Override public boolean removeBlock(BlockPos p, boolean moving) { return setBlock(p, AIR, 3, 512); }
    @Override public boolean destroyBlock(BlockPos p, boolean drops, @Nullable Entity by, int depth) { return setBlock(p, AIR, 3, 512); }
    @Override @Nullable public BlockEntity getBlockEntity(BlockPos p) { return null; }

    // the plan of the lands: the world's own where the trees themselves grow, else by the rough columns and their heights

    @Override
    public Holder<Biome> biome(int x, int z) {
        if (leaves != null) return oracle.biome(x, z);
        if (x >= x0 && z >= z0 && x < x0 + width && z < z0 + width) return biomes[column(x, z)];
        int cx = x & -step, cz = z & -step;
        return outside.computeIfAbsent(ChunkPos.asLong(cx, cz), k -> oracle.biome(cx, rough[column(x, z)] - 1, cz, step));
    }

    @Override
    public Holder<Biome> land(int x, int z) { return leaves != null ? oracle.land(x, z) : oracle.land(x & -step, z & -step); }

    @Override
    public HeightBands.Band band(int x, int z, HeightBands bands) {
        if (leaves != null) return oracle.band(x, z, bands);
        int apart = Math.max(WARM, 4 * step), cx = x & -apart, cz = z & -apart;
        float warm = warmth.computeIfAbsent(ChunkPos.asLong(cx, cz), (Long2FloatFunction) k -> Climate.unquantizeCoord(oracle.climate(cx + apart / 2, cz + apart / 2).temperature()));
        return bands.band(x, z, ground(x, z) - 1 - sea, warm);
    }

    @Override
    public double edgeDepth(int x, int z) {
        SubBiomes subs = oracle.subBiomes();
        return leaves != null || subs == null ? oracle.edgeDepth(x, z) : subs.edgeDepth(land(x, z), biome(x, z), x, z, round);
    }

    @Override public Holder<Biome> getBiome(BlockPos p) { return biomes[column(p.getX(), p.getZ())]; }
    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z) { return biomes[column(x << 2, z << 2)]; }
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
