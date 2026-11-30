package com.explorationremix.world.feature;

import com.explorationremix.mixin.accessor.BlockAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Native Gold: vanilla's gold ore, named so in the game ({@link #rename}), now and then in the badlands' stone
 * (0.28.7; Taran, 2026-11-30: "Have vanilla gold ore generate rarely in badlands biomes and name it native gold.").
 * Above the first band it is the only gold there is: Minecraft Remix's gold quartz is taken out there
 * ({@link UpperNoGoldQuartzFeature}), so gold quartz is a find of the deep layers.
 *
 * <p>About one badlands chunk in three ({@link #CHANCE}) holds a small cluster of {@link #SIZE_MIN} to {@link #SIZE_MAX}
 * ores, in vanilla's badlands gold rows: stone (and its granite, diorite and andesite) from y {@link #MIN_Y} up to the
 * ground. Each cluster starts in a wall: a block of that stone with open space beside, over or under it (a cave's wall,
 * floor or roof, a river tunnel's bank, a canyon's side), picked at random down a column of the chunk under the
 * badlands; the rest of it grows into the rock behind. A chunk whose tries find no such wall holds none.
 *
 * <p>Minecraft Remix keeps vanilla's gold out of the overworld: it takes vanilla's gold features out of every biome,
 * its mixins drop any vanilla ore that a feature sets through {@code OreFeature} or {@code WorldGenRegion.setBlock}, and
 * its ore bodies' pass turns every vanilla ore already in its chunk into gold quartz. So this pass runs at
 * top_layer_modification, long after that mod's pass at underground_ores in the same chunk, keeps every cluster inside
 * its own chunk (no later pass of a neighbour's reaches it), and writes the ores into the chunk itself.
 */
public final class NativeGoldFeature extends Feature<NoneFeatureConfiguration> {
    /** The share of badlands chunks that hold a cluster (card answer: "A small cluster every few chunks"). */
    static final double CHANCE = 1.0 / 3.0;
    /** Ores in a cluster. */
    static final int SIZE_MIN = 3, SIZE_MAX = 6;
    /** The lowest row: vanilla's badlands gold starts at y 32 (card answer: "Near the surface, y 32 up"). */
    static final int MIN_Y = 32;
    /** Columns looked down for a wall before a chunk gives up. */
    static final int TRIES = 12;
    /** A cluster's first ore keeps this far from the chunk's sides. */
    static final int EDGE = 2;
    private static final long SALT = 0x4E6174697665476FL;

    /** For /remix gold: badlands chunks looked at, clusters set down and their ores, since the game started. */
    public static final AtomicLong CHUNKS = new AtomicLong(), CLUSTERS = new AtomicLong(), ORES = new AtomicLong();

    /** The name keys vanilla's gold ores take (this mod's lang names them Native Gold and Deepslate Native Gold). */
    static final String NAME_KEY = "block.explorationremix.native_gold", DEEPSLATE_NAME_KEY = "block.explorationremix.deepslate_native_gold";

    public NativeGoldFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    /**
     * Names vanilla's gold ores Native Gold, block and item alike (an item of a block takes the block's key), wherever a
     * name shows: the world, the inventory, JEI, Jade, a command's reply. Not by renaming vanilla's own keys in
     * assets/minecraft/lang: Forge 1.20.1 lays the mods' resources under vanilla's (the game's log reads "mod_resources,
     * vanilla"), so vanilla's own en_us.json wins every key it has. A key of this mod's own has no rival.
     */
    public static void rename(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            ((BlockAccessor) Blocks.GOLD_ORE).er$setDescriptionId(NAME_KEY);
            ((BlockAccessor) Blocks.DEEPSLATE_GOLD_ORE).er$setDescriptionId(DEEPSLATE_NAME_KEY);
        });
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        SurfaceOracle oracle = DeepWorld.oracle();
        if (t == null || oracle == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos own = FluidFallFeature.decorating(level, ctx.origin());
        int minX = own.getMinBlockX(), minZ = own.getMinBlockZ();
        if (!oracle.biome(minX + 8, minZ + 8).is(BiomeTags.IS_BADLANDS)) return false;
        CHUNKS.incrementAndGet();
        RandomSource r = RandomSource.create(Hashing.mix(t.seed ^ SALT, own.x, 0, own.z));
        if (r.nextDouble() >= CHANCE) return false;
        ChunkAccess ch = level.getChunk(own.x, own.z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int span = 16 - 2 * EDGE;
        for (int i = 0; i < TRIES; i++) {
            int x = minX + EDGE + r.nextInt(span), z = minZ + EDGE + r.nextInt(span);
            if (!oracle.biome(x, z).is(BiomeTags.IS_BADLANDS)) continue;
            int top = Math.min(level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z), level.getMaxBuildHeight() - 2);
            // one wall block down the column, each as likely as the others
            int walls = 0, y0 = 0;
            for (int y = top; y >= MIN_Y; y--) {
                if (!host(ch.getBlockState(pos.set(x, y, z))) || !exposed(ch, pos)) continue;
                if (r.nextInt(++walls) == 0) y0 = y;
            }
            if (walls == 0) continue;
            List<BlockPos> cluster = grow(ch, own, new BlockPos(x, y0, z), SIZE_MIN + r.nextInt(SIZE_MAX - SIZE_MIN + 1), r);
            BlockState ore = Blocks.GOLD_ORE.defaultBlockState();
            for (BlockPos p : cluster) ch.setBlockState(p, ore, false);
            CLUSTERS.incrementAndGet();
            ORES.addAndGet(cluster.size());
            return true;
        }
        return false;
    }

    /** The cluster: its first ore, then ores beside ones already in it, in the same rock and its own chunk. */
    private static List<BlockPos> grow(ChunkAccess ch, ChunkPos own, BlockPos first, int size, RandomSource r) {
        List<BlockPos> cluster = new ArrayList<>(size);
        cluster.add(first);
        for (int k = 0; k < size * 8 && cluster.size() < size; k++) {
            BlockPos p = cluster.get(r.nextInt(cluster.size())).relative(Direction.getRandom(r));
            if ((p.getX() >> 4) != own.x || (p.getZ() >> 4) != own.z || p.getY() < MIN_Y || cluster.contains(p)) continue;
            if (host(ch.getBlockState(p))) cluster.add(p);
        }
        return cluster;
    }

    /** The rock Native Gold grows in: vanilla's stone ore rock (stone, granite, diorite, andesite), as vanilla's gold ore. */
    static boolean host(BlockState s) { return s.is(BlockTags.STONE_ORE_REPLACEABLES); }

    /** Whether the block at {@code p} (kept off the chunk's sides) has open space on one of its six faces. */
    private static boolean exposed(ChunkAccess ch, BlockPos.MutableBlockPos p) {
        int x = p.getX(), y = p.getY(), z = p.getZ();
        boolean open = false;
        for (Direction d : Direction.values()) {
            if (open(ch.getBlockState(p.set(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ())))) { open = true; break; }
        }
        p.set(x, y, z);
        return open;
    }

    /** Open space: air, water or anything a block could be set into (plants, glow lichen, snow). */
    static boolean open(BlockState s) {
        return s.isAir() || !s.getFluidState().isEmpty() || s.canBeReplaced();
    }

    /** Native Gold: vanilla's gold ores (only the stone one grows; the deepslate one shares the name). */
    static boolean nativeGold(BlockState s) {
        return s.is(Blocks.GOLD_ORE) || s.is(Blocks.DEEPSLATE_GOLD_ORE);
    }
}
