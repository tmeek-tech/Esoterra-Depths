package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.density.RockProbe;
import com.explorationremix.world.density.RouterTemplate;
import com.explorationremix.world.gen.FarGround;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /depths samerough [columns]} (0.45.7): finds the ground and the biome of columns in a square round you as Distant
 * Horizons does for its first rough far land, asking the world's noise itself and then this mod's quicker copies of it
 * ({@link RockProbe}, {@link RouterTemplate#alone}), and tells whether they agree and how long each took. In the deep
 * world, where it is told the ground and each biome's block instead ({@link FarGround}, 0.49.6), it also holds those
 * against the land of whole chunks.
 */
final class SameRough {
    /** The rough land's step from column to column, and up and down (DhRoughSurfaceGenerator). */
    private static final int STEP = 8;
    /** How many whole chunks what it is told is held against. */
    private static final int CHUNKS = 24;

    private SameRough() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("samerough").executes(c -> run(c.getSource(), 1024))
                .then(Commands.argument("columns", IntegerArgumentType.integer(1, 65536)).executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "columns"))));
    }

    private static int run(CommandSourceStack source, int columns) {
        ServerLevel level = source.getLevel();
        RandomState random = level.getChunkSource().randomState();
        RouterTemplate world = ((RouterTemplate.Owner) (Object) random).er$template(random.router());
        if (world == null) {
            source.sendFailure(Component.literal("This world's noise can't be sorted."));
            return 0;
        }
        BiomeSource biomes = level.getChunkSource().getGenerator().getBiomeSource();
        DensityFunction own = random.router().finalDensity(), probe = new RockProbe(world);
        int side = Math.max(1, (int) Math.sqrt(columns)), same = 0, n = side * side;
        BlockPos at = BlockPos.containing(source.getPosition());
        int[][] ground = new int[2][n];
        long[] took = new long[4];
        for (int way = 0; way < 2; way++) {
            long t = System.nanoTime();
            for (int i = 0; i < n; i++) ground[way][i] = ground(level, way == 0 ? own : probe, at.getX() + i % side * STEP, at.getZ() + i / side * STEP);
            took[way] = System.nanoTime() - t;
        }
        Object[][] biome = new Object[2][n];
        for (int way = 0; way < 2; way++) {
            RouterTemplate.enabled = way == 1;
            try {
                Climate.Sampler sampler = random.sampler();
                long t = System.nanoTime();
                for (int i = 0; i < n; i++) {
                    Holder<Biome> b = biomes.getNoiseBiome(QuartPos.fromBlock(at.getX() + i % side * STEP), QuartPos.fromBlock(ground[0][i]), QuartPos.fromBlock(at.getZ() + i / side * STEP), sampler);
                    biome[way][i] = b;
                }
                took[2 + way] = System.nanoTime() - t;
            } finally {
                RouterTemplate.enabled = true;
            }
        }
        for (int i = 0; i < n; i++) if (ground[0][i] == ground[1][i] && biome[0][i] == biome[1][i]) same++;
        String line = String.format(Locale.ROOT, "%d of %d columns are the same; the ground took %.1f us a column, now %.1f; the biome %.1f, now %.1f", same, n,
                took[0] / 1e3 / n, took[1] / 1e3 / n, took[2] / 1e3 / n, took[3] / 1e3 / n);
        tell(source, line);
        FarGround told = FarGround.of(level);
        if (told != null && level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen) tell(source, told(level, gen, told, probe, at));
        return same;
    }

    private static void tell(CommandSourceStack source, String line) {
        ExplorationRemix.LOGGER.info("[samerough] {}", line);
        source.sendSuccess(() -> Component.literal(line), false);
    }

    /**
     * How near the ground and the blocks {@link FarGround} tells are to those of chunks all over the land round you, and how
     * near Distant Horizons' own look at the noise comes. (A chunk blends its noise between places 4 and 8 blocks apart.)
     */
    private static String told(ServerLevel level, NoiseBasedChunkGenerator gen, FarGround ground, DensityFunction probe, BlockPos at) {
        Climate.Sampler sampler = level.getChunkSource().randomState().sampler();
        Map<Holder<Biome>, FarGround.Tops> tops = new HashMap<>();
        int same = 0, near = 0, block = 0, n = CHUNKS * 256, ownSame = 0, ownNear = 0;
        long took = 0, asked = 0;
        for (int i = 0; i < CHUNKS; i++) {
            double a = i * 2.399963, r = 40 * Math.sqrt(i + 1);
            ChunkPos pos = new ChunkPos((at.getX() >> 4) + (int) Math.round(r * Math.cos(a)), (at.getZ() >> 4) + (int) Math.round(r * Math.sin(a)));
            int[] above = new int[256];
            long t = System.nanoTime();
            for (int c = 0; c < 256; c++) above[c] = ground.above(pos.getBlockX(c & 15), pos.getBlockZ(c >> 4));
            took += System.nanoTime() - t;
            ProtoChunk chunk = SameChunks.land(level, gen, pos);
            for (int c = 0; c < 256; c++) {
                int x = pos.getBlockX(c & 15), z = pos.getBlockZ(c >> 4), y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, c & 15, c >> 4);
                int off = Math.abs(above[c] - 1 - y);
                if (off == 0) same++;
                if (off <= 2) near++;
                int own = Math.abs(ground(level, probe, x, z) - 1 - y);
                if (own == 0) ownSame++;
                if (own <= 2) ownNear++;
                Holder<Biome> b = gen.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), sampler);
                if (!tops.containsKey(b)) {
                    t = System.nanoTime();
                    tops.put(b, ground.tops(b, x, z));
                    asked += System.nanoTime() - t;
                }
                FarGround.Tops top = tops.get(b);
                if (top != null && chunk.getBlockState(new BlockPos(x, y, z)).is((ground.sunk(y) ? top.seaFloor() : top.land()).getBlock())) block++;
            }
        }
        StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "told: the ground is a chunk's own in %.1f%% of %d columns (%.1f%% by a look at the noise) and "
                + "within 2 blocks in %.1f%% (%.1f%%), %.1f us a column; the block on it in %.1f%%, %.1f ms for each of %d biomes:", 100.0 * same / n, n, 100.0 * ownSame / n,
                100.0 * near / n, 100.0 * ownNear / n, took / 1e3 / n, 100.0 * block / n, asked / 1e6 / tops.size(), tops.size()));
        tops.forEach((b, top) -> s.append(' ').append(b.unwrapKey().map(k -> k.location().getPath()).orElse("?")).append('=')
                .append(top == null ? "?" : name(top.land()) + "/" + name(top.seaFloor())));
        return s.toString();
    }

    private static String name(BlockState s) { return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath(); }

    /** From the top down to the first rock, then the top of that rock between it and the last open block. */
    private static int ground(ServerLevel level, DensityFunction density, int x, int z) {
        int open = level.getMaxBuildHeight();
        for (int y = open - STEP; y >= level.getMinBuildHeight(); y -= STEP) {
            if (density.compute(new DensityFunction.SinglePointContext(x, y, z)) > 0) {
                int rock = y;
                while (open - rock > 1) {
                    int mid = (open + rock) / 2;
                    if (density.compute(new DensityFunction.SinglePointContext(x, mid, z)) > 0) rock = mid;
                    else open = mid;
                }
                return rock + 1;
            }
            open = y;
        }
        return level.getMinBuildHeight();
    }
}
