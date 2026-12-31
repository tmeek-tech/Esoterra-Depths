package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.RoughPiece;
import com.explorationremix.world.gen.FarGround;
import com.explorationremix.world.gen.FarTrees;
import com.explorationremix.world.gen.SurfaceOracle;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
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
 * inside it is made with all that grows and lies on it, and what it shows in rough columns 1, 4 and 16 blocks wide, the top
 * of the highest ground in each, is held against what the rough land shows there, by its colour on a map and by its height
 * (0.50.2). Once with the block that tops most of the land alone, then with what the land's own features lay; and for that
 * also how far the two are from each other in how much they show of each colour, wherever it lies. Last, what whole rough
 * pieces round here cost. The chunks are the world's own: run it in a world of its own, near ground not made yet, and
 * without structures it takes half the time.
 */
final class SameGround {
    /** How far apart the columns are that look for lands, and how far round the chunks the land has to reach. */
    private static final int LOOK = 64, INSIDE = 8;
    /** How wide the rough columns are. */
    private static final int[] STEPS = {1, 4, 16};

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
        /** How much higher the finished land stands, and how far off the rough one is, in blocks. */
        final long[] higher = new long[STEPS.length], off = new long[STEPS.length];
        final Map<String, Integer> other = new HashMap<>(), real = new HashMap<>();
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
        FarTrees trees = FarTrees.of(level);
        double[][] sums = new double[TREE_STEPS.length][7];
        spots.forEach((biome, spot) -> {
            Tally l = new Tally();
            // what grows in one chunk reaches into the next
            for (int i = 0; i < side * side; i++) level.getChunk(spot[0] + i % side, spot[1] + i / side, ChunkStatus.FEATURES);
            for (int i = 0; i < side * side; i++) hold(level, ground, tops, l, spot[0], spot[1], spot[0] + i % side, spot[1] + i / side, side);
            if (l.columns == 0) return;
            ExplorationRemix.LOGGER.info("[sameground] trees {} {}", String.format(Locale.ROOT, "%-34s", LandScan.id(biome)), trees(level, ground, trees, spot, side, sums));
            StringBuilder s = new StringBuilder(String.format(Locale.ROOT, "%-34s %5d columns: %5.1f%%", LandScan.id(biome), l.columns, 100.0 * l.plain / l.columns));
            for (int k = 0; k < STEPS.length; k++) {
                all.of[k] += l.of[k];
                all.laid[k] += l.laid[k];
                all.higher[k] += l.higher[k];
                all.off[k] += l.off[k];
                s.append(String.format(Locale.ROOT, "; %d: %.1f%% (%.0f) %+.1f", STEPS[k], l.share(k), l.apart(k), l.higher[k] / (double) Math.max(1, l.of[k])));
            }
            all.columns += l.columns;
            all.plain += l.plain;
            s.append("; made: ").append(most(l.real, 4)).append("; off: ").append(most(l.other, 4)).append("; at ").append(spot[0] << 4).append(' ').append(spot[1] << 4);
            ExplorationRemix.LOGGER.info("[sameground] {}", s);
            lines.computeIfAbsent(l.share(0), k -> new ArrayList<>()).add(s.toString());
        });
        StringBuilder wide = new StringBuilder();
        for (int k = 0; k < STEPS.length; k++) wide.append(String.format(Locale.ROOT, "%s %.1f%%, %.1f blocks off, %.1f too low (%d apart)", k == 0 ? "" : ";", all.share(k), all.off[k] / (double) Math.max(1, all.of[k]), all.higher[k] / (double) Math.max(1, all.of[k]), STEPS[k]));
        String sum = String.format(Locale.ROOT, "%d lands, %d columns: the ground's colour is the same in %.1f%% by each land's commonest block; with what its features lay and by how wide the rough columns are:%s; land by land in the log",
                lines.values().stream().mapToInt(List::size).sum(), all.columns, 100.0 * all.plain / Math.max(1, all.columns), wide);
        time(level, ground, oracle, trees, at);
        ExplorationRemix.LOGGER.info("[sameground] {}", sum);
        for (int k = 0; k < sums.length; k++) {
            double[] t = sums[k];
            ExplorationRemix.LOGGER.info("[sameground] {}", String.format(Locale.ROOT, "columns %d apart under leaves: finished %.1f%%, rough %.1f%%, %.1f blocks higher, the same in %.1f%%, %.2f ms a chunk", TREE_STEPS[k],
                    100 * t[1] / t[0], 100 * t[2] / t[0], t[4] / Math.max(1, t[3]), 100 * t[5] / t[0], t[6] / (t[0] * TREE_STEPS[k] * TREE_STEPS[k] / 256)));
        }
        time(level, ground, oracle, trees, at);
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

    /** Holds a chunk against the rough land over it, by what each of its columns shows once Distant Horizons has joined the chunk's own to one so wide. */
    private static void hold(ServerLevel level, FarGround ground, Map<Holder<Biome>, FarGround.Tops> tops, Tally land, int fromX, int fromZ, int cx, int cz, int side) {
        ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FEATURES);
        MapColor[] made = new MapColor[256];
        String[] name = new String[256];
        int[] above = new int[256];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int c = 0; c < 256; c++) {
            int x = (cx << 4) + (c & 15), z = (cz << 4) + (c >> 4);
            p.set(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
            BlockState s = chunk.getBlockState(p);
            boolean snow = false;
            // down through all that grows on the ground, but snow hides it
            while (p.getY() > level.getMinBuildHeight() && (s.isAir() || plant(s, level, p))) {
                snow |= s.is(Blocks.SNOW);
                s = chunk.getBlockState(p.move(0, -1, 0));
            }
            above[c] = p.getY() + 1;
            if (!s.getFluidState().isEmpty()) continue;
            made[c] = snow ? MapColor.SNOW : s.getMapColor(level, p);
            name[c] = snow ? "snow" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        }
        for (int k = 0; k < STEPS.length; k++) {
            int step = STEPS[k], width = Math.max(16, 16 * side / step), off = (step * width - 16 * side) / 2;
            RoughPiece piece = ground.piece((fromX << 4) - off, (fromZ << 4) - off, step, width);
            Holder<Biome>[] lands = ground.lands(piece);
            for (int j = 0; j < 16; j += step) for (int i = 0; i < 16; i += step) {
                int high = Integer.MIN_VALUE;
                for (int c = 0; c < step * step; c++) high = Math.max(high, above[i + c % step + 16 * (j + c / step)]);
                Map<String, Integer> shown = new HashMap<>();
                for (int c = 0; c < step * step; c++) {
                    int b = i + c % step + 16 * (j + c / step);
                    if (above[b] == high && made[b] != null) shown.merge(name[b], 1, Integer::sum);
                }
                int a = ((cx << 4) + i - piece.x0()) / step, d = ((cz << 4) + j - piece.z0()) / step, corner = piece.corner(a, d), y = piece.ground()[corner] - 1;
                if (shown.isEmpty() || ground.sunk(y)) continue;
                String block = shown.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
                MapColor colour = null;
                for (int c = 0; colour == null; c++) if (block.equals(name[i + c % step + 16 * (j + c / step)])) colour = made[i + c % step + 16 * (j + c / step)];
                p.set(piece.x(corner), y, piece.z(corner));
                Holder<Biome> b = lands[a + width * d];
                FarGround.Tops t = tops.computeIfAbsent(b, n -> ground.tops(n, p.getX(), p.getZ()));
                if (t == null) continue;
                BlockState rough = t.land(piece.column(level.getSeed(), corner));
                land.of[k]++;
                land.higher[k] += high - 1 - y;
                land.off[k] += Math.abs(high - 1 - y);
                land.more.get(k).merge(rough.getMapColor(level, p), 1, Integer::sum);
                land.more.get(k).merge(colour, -1, Integer::sum);
                if (rough.getMapColor(level, p) == colour) land.laid[k]++;
                else if (k == 0) land.other.merge(block + " as " + BuiltInRegistries.BLOCK.getKey(rough.getBlock()).getPath(), 1, Integer::sum);
                if (k > 0) continue;
                land.columns++;
                land.real.merge(block, 1, Integer::sum);
                BlockState plain = b.value().getBaseTemperature() < 0.1f ? Blocks.SNOW_BLOCK.defaultBlockState() : t.land();
                if (plain.getMapColor(level, p) == colour) land.plain++;
            }
        }
    }

    /**
     * What whole pieces of 64 by 64 rough columns cost round a place: their heights, their lands as they are told and as
     * their own ground would tell them, and in others next to them their lands and trees together; the middle one of nine
     * side by side. And how many columns get the same land by both.
     */
    private static void time(ServerLevel level, FarGround ground, SurfaceOracle oracle, FarTrees trees, BlockPos at) {
        for (int step = 1; step <= 64; step *= 2) {
            double[] high = new double[9], told = new double[9], own = new double[9], wood = new double[9];
            int same = 0;
            for (int k = 0; k < 9; k++) {
                int x0 = (at.getX() & -1024) + (k % 3 - 1) * 64 * step, z0 = (at.getZ() & -1024) + (k / 3 - 1) * 64 * step;
                long a = System.nanoTime();
                RoughPiece piece = ground.piece(x0, z0, step, 64);
                long b = System.nanoTime();
                Holder<Biome>[] lands = ground.lands(piece);
                long c = System.nanoTime();
                for (int q = 0; q < 64 * 64; q++) {
                    int corner = piece.corner(q % 64, q / 64);
                    if (lands[q].equals(oracle.biome(piece.x(corner), piece.z(corner)))) same++;
                }
                high[k] = (b - a) / 1e6;
                told[k] = (c - b) / 1e6;
                own[k] = (System.nanoTime() - c) / 1e6;
                RoughPiece next = ground.piece(x0 + 3 * 64 * step, z0, step, 64);
                long d = System.nanoTime();
                trees.over(next, null);
                wood[k] = (System.nanoTime() - d) / 1e6;
            }
            Stream.of(high, told, own, wood).forEach(Arrays::sort);
            ExplorationRemix.LOGGER.info("[sameground] {}", String.format(Locale.ROOT, "a piece of 64 by 64 columns %d apart: %.1f ms for its heights, %.1f ms for its lands (%.1f by their own ground), the same in %.1f%%, %.1f ms for its lands and trees (%.1f to %.1f)",
                    step, high[4], told[4], own[4], 100.0 * same / (9 * 64 * 64), wood[4], wood[0], wood[8]));
        }
    }

    /** Rough columns so far apart are held against the finished trees. */
    private static final int[] TREE_STEPS = {1, 2, 4, 8, 16};

    /**
     * How much of a square of chunks shows leaves in rough columns so far apart, where a column does if any block in it is under
     * some (as Distant Horizons lets it), finished and rough; how much higher the rough ones reach, how many columns have
     * some or none in both, and the ms it took. Adds the columns, those with leaves finished, rough and both, and the sum of how much higher to {@code sums}.
     */
    private static String trees(ServerLevel level, FarGround ground, FarTrees trees, int[] spot, int side, double[][] sums) {
        int n = 16 * side, x0 = spot[0] << 4, z0 = spot[1] << 4;
        int[] top = new int[n * n];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int c = 0; c < n * n; c++) {
            int x = x0 + c % n, z = z0 + c / n;
            ChunkAccess chunk = level.getChunk(x >> 4, z >> 4, ChunkStatus.FEATURES);
            p.set(x, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15), z);
            top[c] = Integer.MIN_VALUE;
            for (BlockState s = chunk.getBlockState(p); p.getY() > level.getMinBuildHeight() && (s.isAir() || plant(s, level, p)); s = chunk.getBlockState(p.move(0, -1, 0)))
                if (s.is(BlockTags.LEAVES)) {
                    top[c] = p.getY() + 1;
                    break;
                }
        }
        StringBuilder s = new StringBuilder();
        for (int k = 0; k < TREE_STEPS.length; k++) {
            int step = TREE_STEPS[k], w = n / step, finished = 0, rough = 0, both = 0, same = 0;
            RoughPiece piece = ground.piece(x0, z0, step, w);
            long t = System.nanoTime();
            FarTrees.Trees told = trees.over(piece, null);
            double took = (System.nanoTime() - t) / 1e6, higher = 0;
            for (int q = 0; q < w * w; q++) {
                int real = Integer.MIN_VALUE;
                for (int b = 0; b < step; b++) for (int a = 0; a < step; a++) real = Math.max(real, top[q % w * step + a + n * (q / w * step + b)]);
                boolean is = real != Integer.MIN_VALUE, says = told.leaves()[q] != 0;
                if (is) finished++;
                if (says) rough++;
                if (is == says) same++;
                if (is && says) {
                    both++;
                    higher += piece.ground()[piece.corner(q % w, q / w)] + Long.SIZE - Long.numberOfLeadingZeros(told.leaves()[q]) - real;
                }
            }
            double[] sum = sums[k];
            sum[0] += w * w;
            sum[1] += finished;
            sum[2] += rough;
            sum[3] += both;
            sum[4] += higher;
            sum[5] += same;
            sum[6] += took;
            s.append(String.format(Locale.ROOT, " %d: %.0f/%.0f%% %+.1f same %.0f%% %.1f ms;", step, 100.0 * finished / (w * w), 100.0 * rough / (w * w), higher / Math.max(1, both), 100.0 * same / (w * w), took));
        }
        return s.toString();
    }

    /** What stands on the ground: plants, trees, and all one can walk through. */
    private static boolean plant(BlockState s, ServerLevel level, BlockPos p) {
        return s.getFluidState().isEmpty() && (s.is(BlockTags.LOGS) || s.is(BlockTags.LEAVES) || s.is(BlockTags.BEEHIVES) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.CACTUS) || s.is(Blocks.BAMBOO) || s.getCollisionShape(level, p).isEmpty() || s.is(Blocks.SNOW));
    }
}
