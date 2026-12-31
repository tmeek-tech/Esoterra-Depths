package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.gen.SurfaceOracle;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * {@code /depths sameground [chunks] [radius]} (0.50.0): how near the ground of the first rough far land ({@link FarGround})
 * comes to that of finished chunks, land by land: for each one within the radius, a square of so many chunks a side well
 * inside it is made with all that grows and lies on it, and the block on each column's ground is held against the one the
 * rough land shows there, by its colour on a map. Once with the block that tops most of the land alone, then with what the
 * land's own features lay, for rough columns 4 and 16 blocks apart; for those also how far the two are from each other in how
 * much they show of each colour, wherever it lies. Last, what whole rough pieces round here cost. The chunks are the world's
 * own: run it in a world of its own, near ground not made yet, and without structures it takes half the time.
 */
final class SameGround {
    /** How far apart the columns are that look for lands, and how far round the chunks the land has to reach. */
    private static final int LOOK = 64, INSIDE = 8;
    private static final int[] STEPS = {4, 16};
    /** Rough columns along a piece's side. */
    private static final int WIDTH = 16;

    private SameGround() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("sameground").executes(c -> run(c.getSource(), 2, 4096))
                .then(Commands.argument("chunks", IntegerArgumentType.integer(1, 8)).executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "chunks"), 4096))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 20000))
                                .executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "chunks"), IntegerArgumentType.getInteger(c, "radius")))));
    }

    /** One land's columns: all, as many the same by its commonest block, by its own features' at each step, and the pairs that are not. */
    private static final class Tally {
        int columns, plain;
        final int[] of = new int[STEPS.length], laid = new int[STEPS.length];
        final Map<String, Integer> off = new HashMap<>(), real = new HashMap<>();
        /** At each step, by colour, how many more columns the rough land shows in it than the finished one. */
        final List<Map<MapColor, Integer>> more = Stream.generate(HashMap<MapColor, Integer>::new).limit(STEPS.length).collect(Collectors.toList());

        double share(int k) { return 100.0 * laid[k] / Math.max(1, of[k]); }

        /** How many columns would have to change their colour for both to show as much of each. */
        double apart(int k) { return 50.0 * more.get(k).values().stream().mapToInt(Math::abs).sum() / Math.max(1, of[k]); }
    }

    private static int run(CommandSourceStack source, int side, int radius) {
        ServerLevel level = source.getLevel();
        FarGround ground = FarGround.of(level);
        if (ground == null) {
            source.sendFailure(Component.literal("The deep world is not installed in this world, so it has no rough ground of its own."));
            return 0;
        }
        SurfaceOracle oracle = DeepWorld.oracle();
        BlockPos at = BlockPos.containing(source.getPosition());
        Map<Holder<Biome>, int[]> spots = new LinkedHashMap<>();
        // from here outward, ring by ring
        for (int r = 0; r <= radius / LOOK; r++)
            for (int i = -r; i <= r; i++)
                for (int j = -r; j <= r; j += Math.abs(i) == r ? 1 : 2 * r) {
                    int x = at.getX() + i * LOOK & ~15, z = at.getZ() + j * LOOK & ~15;
                    Holder<Biome> b = oracle.biome(x + 8 * side, z + 8 * side);
                    if (!spots.containsKey(b) && fills(ground, oracle, b, x - INSIDE, z - INSIDE, 16 * side + 2 * INSIDE)) spots.put(b, new int[]{x >> 4, z >> 4});
                }
        Tally all = new Tally();
        Map<Double, List<String>> lines = new TreeMap<>();
        Map<Holder<Biome>, FarGround.Tops> tops = new HashMap<>();
        spots.forEach((biome, spot) -> {
            Tally l = new Tally();
            for (int i = 0; i < side * side; i++) hold(level, ground, oracle, tops, l, spot[0], spot[1], spot[0] + i % side, spot[1] + i / side, side);
            if (l.columns == 0) return;
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%-34s %5d columns: %5.1f%%", LandScan.id(biome), l.columns, 100.0 * l.plain / l.columns));
            for (int k = 0; k < STEPS.length; k++) {
                all.of[k] += l.of[k];
                all.laid[k] += l.laid[k];
                s.append(String.format(Locale.ROOT, " %5.1f%% (%.0f)", l.share(k), l.apart(k)));
            }
            all.columns += l.columns;
            all.plain += l.plain;
            s.append("; made: ").append(most(l.real, 4)).append("; off: ").append(most(l.off, 4)).append("; at ").append(spot[0] << 4).append(' ').append(spot[1] << 4);
            ExplorationRemix.LOGGER.info("[sameground] {}", s);
            lines.computeIfAbsent(l.share(0), k -> new ArrayList<>()).add(s.toString());
        });
        String sum = String.format(Locale.ROOT, "%d lands, %d columns: the ground's colour is the same in %.1f%% by each land's commonest block, in %.1f%% (rough columns %d blocks apart) and "
                        + "%.1f%% (%d apart) with what its features lay; land by land in the log", lines.values().stream().mapToInt(List::size).sum(), all.columns, 100.0 * all.plain / Math.max(1, all.columns),
                all.share(0), STEPS[0], all.share(1), STEPS[1]);
        time(ground, oracle, at);
        ExplorationRemix.LOGGER.info("[sameground] {}", sum);
        source.sendSuccess(() -> Component.literal(sum), false);
        return all.columns;
    }

    /** Whether a square of land is all of one kind, by columns 16 blocks apart, and over the sea in its middle. */
    private static boolean fills(FarGround ground, SurfaceOracle oracle, Holder<Biome> biome, int x, int z, int width) {
        for (int i = 0; i <= width; i += 16) for (int j = 0; j <= width; j += 16) if (oracle.biome(x + i, z + j) != biome) return false;
        return !ground.sunk(oracle.packGround(x + width / 2, z + width / 2));
    }

    private static String most(Map<String, Integer> seen, int n) {
        int all = seen.values().stream().mapToInt(i -> i).sum();
        StringBuilder s = new StringBuilder();
        seen.entrySet().stream().sorted(Map.Entry.<String, Integer>comparingByValue().reversed()).limit(n)
                .forEach(e -> s.append(s.isEmpty() ? "" : ", ").append(e.getKey()).append(' ').append(Math.round(100.0 * e.getValue() / all)).append('%'));
        return s.toString();
    }

    private static void hold(ServerLevel level, FarGround ground, SurfaceOracle oracle, Map<Holder<Biome>, FarGround.Tops> tops, Tally land, int fromX, int fromZ, int cx, int cz, int side) {
        ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FEATURES);
        MapColor[] made = new MapColor[256];
        String[] name = new String[256];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int c = 0; c < 256; c++) {
            int x = (cx << 4) + (c & 15), z = (cz << 4) + (c >> 4);
            p.set(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
            BlockState s = chunk.getBlockState(p);
            boolean snow = false;
            // down through all that grows on the ground, but snow hides it
            while (p.getY() > level.getMinBuildHeight() && !snow && (s.isAir() || plant(s, level, p))) {
                snow = s.is(Blocks.SNOW);
                if (!snow) s = chunk.getBlockState(p.move(0, -1, 0));
            }
            if (!s.getFluidState().isEmpty()) continue;
            made[c] = snow ? MapColor.SNOW : s.getMapColor(level, p);
            name[c] = snow ? "snow" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        }
        for (int k = 0; k < STEPS.length; k++) {
            int step = STEPS[k], x0 = (fromX << 4) + 8 * side - step * WIDTH / 2, z0 = (fromZ << 4) + 8 * side - step * WIDTH / 2;
            RoughPiece piece = new RoughPiece(x0, z0, step, WIDTH, heights(ground, x0, z0, step, WIDTH));
            BlockState[] rough = new BlockState[WIDTH * WIDTH], plain = new BlockState[WIDTH * WIDTH];
            for (int c = 0; c < 256; c++) {
                int x = (cx << 4) + (c & 15), z = (cz << 4) + (c >> 4), i = (x - x0) / step, j = (z - z0) / step, q = i + WIDTH * j;
                if (made[c] == null) continue;
                p.set(x0 + i * step, (int) piece.heights().getLong(q) - 1, z0 + j * step);
                if (ground.sunk(p.getY())) continue;
                if (rough[q] == null) {
                    Holder<Biome> b = ground.biome(p.getX(), p.getY(), p.getZ(), step);
                    FarGround.Tops t = tops.computeIfAbsent(b, n -> ground.tops(n, p.getX(), p.getZ()));
                    if (t == null) continue;
                    rough[q] = t.land(piece.column(level.getSeed(), i, j, p.getY()));
                    plain[q] = b.value().getBaseTemperature() < 0.1f ? Blocks.SNOW_BLOCK.defaultBlockState() : t.land();
                }
                land.of[k]++;
                land.more.get(k).merge(rough[q].getMapColor(level, p), 1, Integer::sum);
                land.more.get(k).merge(made[c], -1, Integer::sum);
                if (rough[q].getMapColor(level, p) == made[c]) land.laid[k]++;
                else if (k == 0) land.off.merge(name[c] + " as " + BuiltInRegistries.BLOCK.getKey(rough[q].getBlock()).getPath(), 1, Integer::sum);
                if (k > 0) continue;
                land.columns++;
                land.real.merge(name[c], 1, Integer::sum);
                if (plain[q].getMapColor(level, p) == made[c]) land.plain++;
            }
        }
    }

    /** Found for one column in four, as Distant Horizons does, and between them on straight lines. */
    private static LongArrayList heights(FarGround ground, int x0, int z0, int step, int width) {
        LongArrayList h = new LongArrayList(new long[width * width]);
        for (int j = 0; j < width; j += 2) for (int i = 0; i < width; i += 2) h.set(i + width * j, ground.above(x0 + i * step, z0 + j * step));
        for (int j = 0; j < width; j += 2) for (int i = 1; i < width; i += 2) h.set(i + width * j, between(h, i - 1 + width * j, i + 1 < width ? i + 1 + width * j : -1));
        for (int j = 1; j < width; j += 2) for (int i = 0; i < width; i++) h.set(i + width * j, between(h, i + width * (j - 1), j + 1 < width ? i + width * (j + 1) : -1));
        return h;
    }

    /**
     * What whole pieces of 64 by 64 rough columns cost round a place: their heights, and their lands as they are told and as
     * their own ground would tell them; the middle one of nine side by side. And how many columns get the same land by both.
     */
    private static void time(FarGround ground, SurfaceOracle oracle, BlockPos at) {
        for (int step = 1; step <= 64; step *= 2) {
            double[] high = new double[9], told = new double[9], own = new double[9];
            int same = 0;
            for (int k = 0; k < 9; k++) {
                int x0 = (at.getX() & -1024) + (k % 3 - 1) * 64 * step, z0 = (at.getZ() & -1024) + (k / 3 - 1) * 64 * step;
                List<Holder<Biome>> lands = new ArrayList<>();
                long a = System.nanoTime();
                LongArrayList heights = heights(ground, x0, z0, step, 64);
                long b = System.nanoTime();
                for (int q = 0; q < 64 * 64; q++) lands.add(ground.biome(x0 + q % 64 * step, (int) heights.getLong(q) - 1, z0 + q / 64 * step, step));
                long c = System.nanoTime();
                for (int q = 0; q < 64 * 64; q++) if (lands.get(q).equals(oracle.biome(x0 + q % 64 * step, z0 + q / 64 * step))) same++;
                high[k] = (b - a) / 1e6;
                told[k] = (c - b) / 1e6;
                own[k] = (System.nanoTime() - c) / 1e6;
            }
            Stream.of(high, told, own).forEach(Arrays::sort);
            ExplorationRemix.LOGGER.info("[sameground] {}", String.format(Locale.ROOT, "a piece of 64 by 64 columns %d apart: %.1f ms for its heights, %.1f ms for its lands (%.1f by their own ground), the same in %.1f%%",
                    step, high[4], told[4], own[4], 100.0 * same / (9 * 64 * 64)));
        }
    }

    private static long between(LongArrayList heights, int a, int b) {
        return b < 0 ? heights.getLong(a) : (heights.getLong(a) + heights.getLong(b)) / 2;
    }

    /** What stands on the ground: plants, trees, and all one can walk through. */
    private static boolean plant(BlockState s, ServerLevel level, BlockPos p) {
        return s.getFluidState().isEmpty() && (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.BEEHIVES) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.CACTUS) || s.is(Blocks.BAMBOO) || s.getCollisionShape(level, p).isEmpty() || s.is(Blocks.SNOW));
    }
}
