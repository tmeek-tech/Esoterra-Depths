package com.explorationremix.world.nether;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERTags;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/**
 * 0.34.6: the Nether's gravel is nether gravel (Taran: "Replace gravel in the nether with a new nether gravel"). Whatever
 * made the gravel, it is nether gravel in the biomes of {@code #esoterra_depths:nether_gravel} (every Nether biome), so
 * the beaches by the lava sea, the patches under basalt deltas and soul sand valleys, the blobs of
 * {@code minecraft:ore_gravel_nether} through the netherrack, and any other mod's gravel there all come out red, in the
 * numbers and places they always had. Only while the world generates, never on gravel a player placed:
 * <ul>
 *     <li>{@link #afterSurface} right after a chunk's surface is built: the surface rules' gravel (the beaches and
 *     patches, Amplified Nether's too). It is nether gravel before Terrain Slabs lays its slabs (at underground
 *     structures), so it lays its nether gravel slab on a red beach's steps (0.36.1; {@link #setup} hands it the slab),
 *     never its grey gravel slab, and before Distant Horizons' far terrain is read.</li>
 *     <li>{@link #ore}: an ore of gravel (vanilla's blobs, or any mod's) lays nether gravel from the start, from the same
 *     random numbers, so the blobs keep their shapes. Terrain Slabs turns the slabs on and under the blocks an ore lays
 *     into that block's slab: from gravel, a netherrack step beside a blob became a grey gravel slab; from nether gravel
 *     it is a nether gravel slab, which {@link #afterFeatures} marks as laid (Terrain Slabs leaves the slabs it turns
 *     unmarked, so they would drop as a player's slabs do).</li>
 *     <li>{@link #afterFeatures} right after a chunk's features and structures are placed: any other gravel they wrote,
 *     over the three by three chunks a feature may write to. A slab Terrain Slabs laid of gravel on or under it becomes
 *     a nether gravel slab ({@link TerrainSlabsCompat#offGravel}), and {@link #becomes} has the compat turn the slabs
 *     beside such gravel into it as the gravel is written.</li>
 * </ul>
 * A pass costs next to nothing where there is no gravel: a section whose palette holds no gravel, or whose biomes hold
 * no Nether biome, is passed over without reading a block, and a world's other dimensions are passed over whole (their
 * biome sources hold no Nether biome). Lava springs still take nether gravel for the gravel round them
 * ({@code SpringFeatureMixin}), as they took the gravel before.
 */
public final class NetherGravel {
    private NetherGravel() {}

    /**
     * Since the game started: gravel swapped in surfaces and in what features and structures wrote, chunks whose surface
     * had some, ores laid as nether gravel, and Terrain Slabs' slabs set right (its gravel slabs on the red gravel, and
     * the nether gravel slabs it turned beside an ore and left unmarked).
     */
    public static final AtomicLong SURFACE = new AtomicLong(), FEATURES = new AtomicLong(), CHUNKS = new AtomicLong(),
            ORES = new AtomicLong(), SLABS = new AtomicLong();

    private static final Predicate<BlockState> GRAVEL = s -> s.is(Blocks.GRAVEL);
    private static final Predicate<Holder<Biome>> SWAPS = h -> h.is(ERTags.NETHER_GRAVEL_BIOMES);
    private static final Predicate<Holder<Biome>> KEEPS = SWAPS.negate();

    /** Whether a biome source can make any biome of the tag (the Nether's can; the overworld's and the End's cannot). */
    private static final Map<BiomeSource, Boolean> SOURCES = Collections.synchronizedMap(new WeakHashMap<>());
    /** Each ore of gravel's copy that lays nether gravel instead. */
    private static final Map<OreConfiguration, OreConfiguration> RED_ORES = Collections.synchronizedMap(new WeakHashMap<>());

    /** The config's {@code nether.gravel} (on if the config is not loaded, as in tests). */
    public static boolean on() {
        try {
            return ERConfig.INSTANCE.netherGravel.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    /**
     * 0.36.1: once the game has set up, hands Terrain Slabs the nether gravel slab as nether gravel's slab, to lay on its
     * steps as it lays its gravel slab on gravel's (where the slab is its own falling slab: {@link TerrainSlabsCompat}).
     * Whatever the configs say: without nether gravel in the Nether nothing lays it, and its nether gravel slabs are part
     * of nether gravel, not one of the compat's fixes.
     */
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            TerrainSlabsCompat.mapSlab(ERBlocks.NETHER_GRAVEL.get(), ERBlocks.NETHER_GRAVEL_SLAB.get());
            // 0.45.0: and the beaches' shingle, whose slab is made the same way
            TerrainSlabsCompat.mapSlab(ERBlocks.SHINGLE.get(), ERBlocks.SHINGLE_SLAB.get());
        });
    }

    private static boolean mayHave(BiomeSource source) {
        return SOURCES.computeIfAbsent(source, s -> s.possibleBiomes().stream().anyMatch(SWAPS));
    }

    /** Whether gravel written at this position while the world generates becomes nether gravel. */
    public static boolean becomes(LevelReader level, BlockPos pos) {
        return on() && SWAPS.test(level.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ())));
    }

    /** The surface rules' gravel of a chunk whose surface was just built. */
    public static void afterSurface(ChunkAccess chunk, BiomeSource source) {
        if (!on() || !mayHave(source)) return;
        int n = swap(chunk);
        if (n > 0) {
            SURFACE.addAndGet(n);
            CHUNKS.incrementAndGet();
        }
    }

    /**
     * An ore about to be placed: one that lays gravel, at a place where gravel becomes nether gravel, lays nether gravel
     * instead (the same targets, size and air exposure, and the same random numbers). Any other ore is left as it is.
     */
    public static FeaturePlaceContext<OreConfiguration> ore(FeaturePlaceContext<OreConfiguration> ctx) {
        OreConfiguration config = ctx.config();
        if (config.targetStates.stream().noneMatch(t -> t.state.is(Blocks.GRAVEL)) || !becomes(ctx.level(), ctx.origin())) return ctx;
        ORES.incrementAndGet();
        return new FeaturePlaceContext<>(ctx.topFeature(), ctx.level(), ctx.chunkGenerator(), ctx.random(), ctx.origin(),
                RED_ORES.computeIfAbsent(config, NetherGravel::red));
    }

    private static OreConfiguration red(OreConfiguration config) {
        BlockState red = ERBlocks.NETHER_GRAVEL.get().defaultBlockState();
        List<OreConfiguration.TargetBlockState> targets = new ArrayList<>();
        for (OreConfiguration.TargetBlockState t : config.targetStates)
            targets.add(t.state.is(Blocks.GRAVEL) ? OreConfiguration.target(t.target, red) : t);
        return new OreConfiguration(targets, config.size, config.discardChanceOnAirExposure);
    }

    /** The gravel a chunk's features and structures wrote, over the chunks they may write to. */
    public static void afterFeatures(WorldGenLevel level, ChunkAccess chunk, BiomeSource source) {
        if (!on() || !mayHave(source)) return;
        ChunkPos at = chunk.getPos();
        BooleanProperty mark = TerrainSlabsCompat.laidMark(ERBlocks.NETHER_GRAVEL_SLAB.get());
        int n = 0;
        if (level instanceof WorldGenRegion region) {
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    ChunkAccess c = dx == 0 && dz == 0 ? chunk : region.hasChunk(at.x + dx, at.z + dz) ? region.getChunk(at.x + dx, at.z + dz) : null;
                    if (c == null) continue;
                    n += swap(c);
                    if (mark != null) markLaid(c, mark);
                }
        } else {
            n = swap(chunk);
            if (mark != null) markLaid(chunk, mark);
        }
        if (n > 0) FEATURES.addAndGet(n);
    }

    /**
     * 0.36.1: every nether gravel slab in a chunk still generating is one Terrain Slabs laid or turned (no feature or
     * structure lays one of its own), but the slabs it turns beside an ore of nether gravel lack its "generated" mark:
     * this marks them, so they drop and act as the slabs it lays (nether gravel and flint, not slabs).
     */
    private static void markLaid(ChunkAccess chunk, BooleanProperty mark) {
        Block slab = ERBlocks.NETHER_GRAVEL_SLAB.get();
        Predicate<BlockState> unmarked = s -> s.getBlock() == slab && !s.getValue(mark);
        for (LevelChunkSection sec : chunk.getSections()) {
            if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(unmarked)) continue;
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        BlockState s = sec.getBlockState(x, y, z);
                        if (!unmarked.test(s)) continue;
                        sec.setBlockState(x, y, z, s.setValue(mark, true));
                        SLABS.incrementAndGet();
                    }
        }
    }

    /**
     * Swaps every gravel block in the chunk that stands in a biome of the tag, and sets right the slabs Terrain Slabs laid
     * of gravel on and under them; returns how many blocks were swapped.
     */
    public static int swap(ChunkAccess chunk) {
        BlockState red = ERBlocks.NETHER_GRAVEL.get().defaultBlockState();
        LevelChunkSection[] sections = chunk.getSections();
        boolean slabs = TerrainSlabsCompat.present();
        int n = 0;
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection sec = sections[i];
            if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(GRAVEL)) continue;
            PalettedContainerRO<Holder<Biome>> biomes = sec.getBiomes();
            if (!biomes.maybeHas(SWAPS)) continue;
            boolean every = !biomes.maybeHas(KEEPS);
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    for (int x = 0; x < 16; x++) {
                        if (!sec.getBlockState(x, y, z).is(Blocks.GRAVEL)) continue;
                        if (!every && !SWAPS.test(sec.getNoiseBiome(x >> 2, y >> 2, z >> 2))) continue;
                        sec.setBlockState(x, y, z, red);
                        n++;
                        if (slabs) {
                            slabOff(sections, i, x, y + 1, z);
                            slabOff(sections, i, x, y - 1, z);
                        }
                    }
        }
        return n;
    }

    /**
     * A slab Terrain Slabs laid of gravel at this spot (one block over or under a swapped block) becomes the nether gravel
     * slab (without it, its netherrack slab).
     */
    private static void slabOff(LevelChunkSection[] sections, int i, int x, int y, int z) {
        if (y < 0) {
            i--;
            y += 16;
        } else if (y > 15) {
            i++;
            y -= 16;
        }
        if (i < 0 || i >= sections.length || sections[i] == null || sections[i].hasOnlyAir()) return;
        BlockState to = TerrainSlabsCompat.offGravel(sections[i].getBlockState(x, y, z));
        if (to != null) {
            sections[i].setBlockState(x, y, z, to);
            SLABS.incrementAndGet();
        }
    }
}
