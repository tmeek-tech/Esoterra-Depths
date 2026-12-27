package com.explorationremix.devtools;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.HeightBands;
import com.explorationremix.world.surface.LandLayout;
import com.explorationremix.world.surface.SubBiomes;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;

import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

/**
 * {@code /depths land} (biome overhaul, 0.39.8): the land as the sub-biomes and height bands read it, from the pack's own
 * noise (no chunk is made, so it is quick even far out; the server stands still while it runs).
 * <ul>
 *     <li>{@code /depths land}: over your column, the land, the sub-biome that takes its place, the ground's height above
 *     the sea, the climate's temperature and the height band, what the land layout reads its land from (0.46.0), and the
 *     hidden landscapes' nearest sites;</li>
 *     <li>{@code /depths land census [radius] [step]} (default 3000 and 16): every step-th column within the radius, the
 *     ground's height above the sea for each of the pack's biomes (the least, the 5th, 25th, 50th, 75th and 95th
 *     percentiles and the most), a histogram of the land's heights, and how much of the land each band covers. For
 *     measuring where the bands should change, on whatever terrain the pack makes (Tectonic's or vanilla's). Written
 *     under the server's folder, in remix_land/;</li>
 *     <li>{@code /depths land find [radius] [step]} (default 4000 and 16, 0.39.9): where each sub-biome lies round you,
 *     its nearest column and the middles of the cells it fills most, to walk them with the rig. In remix_land/;</li>
 *     <li>{@code /depths land map [radius] [scale]} (default 1500 and 4): a picture of the land round you from above, a
 *     pixel every scale blocks, north up: the sea blue, rivers and beaches paler, the land by height band (lowland
 *     green, foothills olive, montane dark green, alpine grey, snow white), lighter where a sub-biome takes its parent's
 *     place, with the borders between biomes drawn dark. In remix_land/;</li>
 *     <li>{@code /depths land dump <radius> <step>} (0.45.0): the same grid as numbers, for drawing and measuring the land
 *     without the game: every step-th column's ground over the sea, the land and the sub-biome. In remix_land/
 *     (big endian: the columns a side, the first column's x and z, the step, the biomes' names, then a short and two
 *     bytes a column, row by row from the north, and from 0.46.0 a short a column each for ten thousand times the climate's
 *     temperature, humidity, continentalness, erosion and weirdness and for the pack's level over the sea);</li>
 *     <li>{@code /depths land offline <radius>} (0.45.9): all the Upper Caves' shapes read of the land, for drawing them
 *     without the game. In remix_land/.</li>
 *     <li>{@code /depths land entrances [radius] [step]} (default 2000 and 4, 0.45.8): every way in from the surface within the
 *     radius, by the land it lies in: a forest's sunken way, a sinkhole or a desert's hollow, its middle, its ground, how
 *     long and how wide it opens and how far the ground falls across it, and how many each land has for its size. In
 *     remix_land/.</li>
 *     <li>{@code /depths land buildings [radius] [set]} (0.45.9): what stands on the land and how near it comes to those ways in
 *     ({@link BuildingScan}).</li>
 * </ul>
 */
public final class LandScan {
    private LandScan() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("land").executes(LandScan::here)
                .then(Commands.literal("census").executes(c -> census(c, 3000, 16))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 20000))
                                .executes(c -> census(c, IntegerArgumentType.getInteger(c, "radius"), 16))
                                .then(Commands.argument("step", IntegerArgumentType.integer(4, 256))
                                        .executes(c -> census(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "step"))))))
                .then(Commands.literal("find").executes(c -> find(c, 4000, 16))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 20000))
                                .executes(c -> find(c, IntegerArgumentType.getInteger(c, "radius"), 16))
                                .then(Commands.argument("step", IntegerArgumentType.integer(4, 256))
                                        .executes(c -> find(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "step"))))))
                .then(Commands.literal("map").executes(c -> map(c, 1500, 4))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 12000))
                                .executes(c -> map(c, IntegerArgumentType.getInteger(c, "radius"), 4))
                                .then(Commands.argument("scale", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> map(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "scale"))))))
                .then(Commands.literal("pack").then(Commands.argument("radius", IntegerArgumentType.integer(16, 600))
                        .executes(c -> pack(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("entrances").executes(c -> entrances(c, 2000, 4))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 12000))
                                .executes(c -> entrances(c, IntegerArgumentType.getInteger(c, "radius"), 4))
                                .then(Commands.argument("step", IntegerArgumentType.integer(1, 16))
                                        .executes(c -> entrances(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "step"))))))
                .then(Commands.literal("buildings").executes(c -> BuildingScan.run(c, 2000, ""))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(64, 24000))
                                .executes(c -> BuildingScan.run(c, IntegerArgumentType.getInteger(c, "radius"), ""))
                                .then(Commands.argument("set", StringArgumentType.word())
                                        .executes(c -> BuildingScan.run(c, IntegerArgumentType.getInteger(c, "radius"), StringArgumentType.getString(c, "set"))))))
                .then(Commands.literal("offline").then(Commands.argument("radius", IntegerArgumentType.integer(16, 1024))
                        .executes(c -> offline(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("dump").then(Commands.argument("radius", IntegerArgumentType.integer(64, 12000))
                        .then(Commands.argument("step", IntegerArgumentType.integer(1, 64))
                                .executes(c -> dump(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "step"))))));
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
    }

    private static SurfaceOracle oracle(CommandContext<CommandSourceStack> c) {
        SurfaceOracle o = DeepWorld.installed() ? DeepWorld.oracle() : null;
        if (o == null || DeepWorld.bands() == null) {
            c.getSource().sendFailure(Component.literal("The deep world is not installed in this world, so there is no surface oracle (see the server log)."));
            return null;
        }
        return o;
    }

    static String id(Holder<Biome> h) { return h.unwrapKey().map(k -> k.location().toString()).orElse("?"); }

    private static int here(CommandContext<CommandSourceStack> c) {
        SurfaceOracle o = oracle(c);
        if (o == null) return 0;
        Vec3 at = c.getSource().getPosition();
        int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        HeightBands hb = DeepWorld.bands();
        Overhead.Surface s = o.at(x, z);
        int above = s.y() - o.seaLevel();
        float t = o.temperature(x, z);
        HeightBands.Band band = o.band(x, z, hb);
        Holder<Biome> parent = o.parent(x, z), biome = o.biome(x, z);
        StringBuilder b = new StringBuilder(String.format(Locale.ROOT,
                "Land at %d %d: %s%s; ground y %d (%+d over the sea), temperature %.2f, %s band (jitter %+.1f, bands %s by %+.1f)",
                x, z, id(parent), biome == parent ? "" : " -> " + id(biome), s.y(), above, t, band.getSerializedName(),
                hb.jitter(x, z), t >= 0 ? "risen" : "sunk", HeightBands.shift(t)));
        LandLayout.Air air = o.air(x, z);
        if (air != null) {
            net.minecraft.world.level.biome.Climate.TargetPoint at0 = o.climate(x, z);
            b.append(String.format(Locale.ROOT, "\nThe layout's place %s, warm %.3f, cold %.3f, wet %.3f",
                    LandLayout.Place.of(at0.continentalness() / 10000.0, at0.erosion() / 10000.0, at0.weirdness() / 10000.0).getSerializedName(),
                    air.warm(), air.cold(), air.wet()));
        }
        SubBiomes subs = o.subBiomes();
        if (subs == null) b.append("\nNo sub-biomes in this world's datapacks (or surface.subBiomes is off).");
        else {
            b.append(String.format(Locale.ROOT, "\nPatch %s, its number %.3f; %d sub-biomes in all", Long.toHexString(subs.partCell(x, z)),
                    subs.partValue(x, z), subs.all().size()));
            List<String> sites = subs.sitesNear(x, z);
            if (!sites.isEmpty()) b.append("\nHidden landscapes' sites in your cells: ").append(String.join("; ", sites));
        }
        say(c, b.toString());
        return 1;
    }

    /** One column sampled for the census. */
    private record Sample(String parent, String biome, int above, float temperature, HeightBands.Band band, boolean wet) {}

    private static int census(CommandContext<CommandSourceStack> c, int radius, int step) {
        SurfaceOracle o = oracle(c);
        if (o == null) return 0;
        HeightBands hb = DeepWorld.bands();
        Vec3 at = c.getSource().getPosition();
        int px = (int) Math.floor(at.x), pz = (int) Math.floor(at.z);
        long start = System.nanoTime();
        int n = 2 * (radius / step) + 1;
        Sample[] grid = new Sample[n * n];
        IntStream.range(0, n).parallel().forEach(i -> {
            for (int j = 0; j < n; j++) {
                int dx = (i - n / 2) * step, dz = (j - n / 2) * step;
                if ((long) dx * dx + (long) dz * dz > (long) radius * radius) continue;
                int x = px + dx, z = pz + dz;
                Overhead.Surface s = o.at(x, z);
                grid[i * n + j] = new Sample(id(o.parent(x, z)), id(o.biome(x, z)), s.y() - o.seaLevel(), o.temperature(x, z),
                        o.band(x, z, hb), s.wet());
            }
        });
        double secs = (System.nanoTime() - start) / 1e9;
        Map<String, List<Sample>> byParent = new TreeMap<>();
        Map<String, Integer> byBiome = new TreeMap<>();
        List<Integer> land = new ArrayList<>();
        int[] bandCount = new int[HeightBands.Band.values().length];
        int total = 0, wet = 0;
        for (Sample s : grid) {
            if (s == null) continue;
            total++;
            byParent.computeIfAbsent(s.parent, k -> new ArrayList<>()).add(s);
            byBiome.merge(s.biome, 1, Integer::sum);
            if (s.wet) {
                wet++;
                continue;
            }
            land.add(s.above);
            bandCount[s.band.ordinal()]++;
        }
        StringBuilder r = new StringBuilder();
        r.append(String.format(Locale.ROOT, "Land census round %d %d, radius %d, a column every %d blocks: %d columns (%d sea, rivers and beaches), %.1f s%n",
                px, pz, radius, step, total, wet, secs));
        r.append(String.format(Locale.ROOT, "Band edges (temperate) %s, shift %.0f per unit of temperature, jitter %.0f over %.0f blocks%n%n",
                Arrays.toString(HeightBands.EDGES), HeightBands.SHIFT, HeightBands.JITTER, HeightBands.JITTER_SCALE));
        r.append("Ground over the sea by the pack's biome: columns, mean temperature, least / p5 / p25 / p50 / p75 / p95 / most\n");
        List<Map.Entry<String, List<Sample>>> parents = new ArrayList<>(byParent.entrySet());
        parents.sort((a, b) -> Integer.compare(median(b.getValue()), median(a.getValue())));
        for (Map.Entry<String, List<Sample>> e : parents) {
            int[] h = e.getValue().stream().mapToInt(Sample::above).sorted().toArray();
            double mt = e.getValue().stream().mapToDouble(Sample::temperature).average().orElse(0);
            r.append(String.format(Locale.ROOT, "  %-40s %7d  %+.2f  %4d %4d %4d %4d %4d %4d %4d%n", e.getKey(), h.length, mt,
                    h[0], pct(h, 5), pct(h, 25), pct(h, 50), pct(h, 75), pct(h, 95), h[h.length - 1]));
        }
        r.append("\nThe land's heights over the sea (not the sea, rivers or beaches), 10-block bins: columns, share, the commonest biomes\n");
        int[] lh = land.stream().mapToInt(Integer::intValue).sorted().toArray();
        if (lh.length > 0) {
            Map<Integer, Map<String, Integer>> binBiomes = new HashMap<>();
            for (Sample s : grid) if (s != null && !s.wet) binBiomes.computeIfAbsent(Math.floorDiv(s.above, 10), k -> new HashMap<>()).merge(s.parent, 1, Integer::sum);
            for (int bin = Math.floorDiv(lh[0], 10); bin <= Math.floorDiv(lh[lh.length - 1], 10); bin++) {
                Map<String, Integer> m = binBiomes.getOrDefault(bin, Map.of());
                int count = m.values().stream().mapToInt(Integer::intValue).sum();
                List<Map.Entry<String, Integer>> top = new ArrayList<>(m.entrySet());
                top.sort((a, b) -> b.getValue() - a.getValue());
                StringBuilder names = new StringBuilder();
                for (int k = 0; k < Math.min(4, top.size()); k++)
                    names.append(k > 0 ? ", " : "").append(top.get(k).getKey().replace("minecraft:", "")).append(' ')
                            .append(Math.round(100.0 * top.get(k).getValue() / Math.max(1, count))).append('%');
                r.append(String.format(Locale.ROOT, "  %+5d..%+5d %7d %5.1f%%  %s%n", bin * 10, bin * 10 + 9, count, 100.0 * count / lh.length, names));
            }
        }
        r.append("\nThe land by band:\n");
        for (HeightBands.Band b : HeightBands.Band.values())
            r.append(String.format(Locale.ROOT, "  %-10s %7d %5.1f%%%n", b.getSerializedName(), bandCount[b.ordinal()], 100.0 * bandCount[b.ordinal()] / Math.max(1, land.size())));
        if (byBiome.size() != byParent.size() || !byBiome.keySet().equals(byParent.keySet())) {
            r.append("\nBiomes on the ground (sub-biomes included): columns\n");
            byBiome.forEach((k, v) -> r.append(String.format(Locale.ROOT, "  %-40s %7d%n", k, v)));
        }
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/census_" + px + "_" + pz + "_" + radius + "_" + step + ".txt");
        try {
            file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), r.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        StringBuilder sum = new StringBuilder(String.format(Locale.ROOT, "Wrote %s (%.1f s). Bands:", file.getPath(), secs));
        for (HeightBands.Band b : HeightBands.Band.values())
            sum.append(String.format(Locale.ROOT, " %s %.1f%%", b.getSerializedName(), 100.0 * bandCount[b.ordinal()] / Math.max(1, land.size())));
        c.getSource().sendSuccess(() -> Component.literal(sum.toString()).withStyle(ChatFormatting.GRAY), false);
        return total;
    }

    /** The find survey's cells: a patch is counted in cells this many blocks across. */
    private static final int FIND_CELL = 128;

    /**
     * {@code /depths land find}: where each land lies round you, sub-biomes and (0.44.0) the plain biomes left between them.
     * Every step-th column within the radius, counted by its biome in 128-block cells; for each the nearest column, the cells
     * it fills most (the middle of its columns there, so a spot well inside a patch, not on its rim) and how many columns
     * it has. For walking every sub-biome with the rig: the spots are teleport targets. In remix_land/.
     */
    private static int find(CommandContext<CommandSourceStack> c, int radius, int step) {
        SurfaceOracle o = oracle(c);
        if (o == null) return 0;
        Vec3 at = c.getSource().getPosition();
        int px = (int) Math.floor(at.x), pz = (int) Math.floor(at.z);
        long start = System.nanoTime();
        int n = 2 * (radius / step) + 1;
        String[] grid = new String[n * n];
        IntStream.range(0, n).parallel().forEach(i -> {
            for (int j = 0; j < n; j++) {
                int dx = (i - n / 2) * step, dz = (j - n / 2) * step;
                if ((long) dx * dx + (long) dz * dz > (long) radius * radius) continue;
                int x = px + dx, z = pz + dz;
                grid[i * n + j] = id(o.biome(x, z));
            }
        });
        // biome -> cell -> {columns, sum x, sum z}; biome -> nearest column {distance squared, x, z}
        Map<String, Map<Long, long[]>> cells = new TreeMap<>();
        Map<String, long[]> nearest = new HashMap<>();
        for (int i = 0; i < n; i++) for (int j = 0; j < n; j++) {
            String b = grid[i * n + j];
            if (b == null) continue;
            int x = px + (i - n / 2) * step, z = pz + (j - n / 2) * step;
            long key = ((long) Math.floorDiv(x, FIND_CELL) << 32) ^ (Math.floorDiv(z, FIND_CELL) & 0xFFFFFFFFL);
            long[] cell = cells.computeIfAbsent(b, k -> new HashMap<>()).computeIfAbsent(key, k -> new long[3]);
            cell[0]++;
            cell[1] += x;
            cell[2] += z;
            long d2 = (long) (x - px) * (x - px) + (long) (z - pz) * (z - pz);
            long[] near = nearest.get(b);
            if (near == null || d2 < near[0]) nearest.put(b, new long[] {d2, x, z});
        }
        double secs = (System.nanoTime() - start) / 1e9;
        int full = (FIND_CELL / step) * (FIND_CELL / step);
        StringBuilder r = new StringBuilder(String.format(Locale.ROOT,
                "Lands round %d %d, radius %d, a column every %d blocks (%.1f s). For each: its columns, the nearest one, and the\n"
                        + "middles of the %d-block cells it fills most (columns of the cell's %d), nearest first: x z, distance, fill%n%n",
                px, pz, radius, step, secs, FIND_CELL, full));
        StringBuilder sum = new StringBuilder(String.format(Locale.ROOT, "Wrote the lands' spots (%.1f s):", secs));
        if (cells.isEmpty()) r.append("No land within the radius.\n");
        for (Map.Entry<String, Map<Long, long[]>> e : cells.entrySet()) {
            long total = e.getValue().values().stream().mapToLong(v -> v[0]).sum();
            long[] near = nearest.get(e.getKey());
            long most = e.getValue().values().stream().mapToLong(v -> v[0]).max().orElse(0);
            // the fullest cells (at least three quarters of the fullest), nearest first
            List<long[]> best = new ArrayList<>();
            for (long[] v : e.getValue().values())
                if (v[0] * 4 >= most * 3) best.add(new long[] {v[1] / v[0], v[2] / v[0], v[0]});
            best.sort((a, b) -> Long.compare((a[0] - px) * (a[0] - px) + (a[1] - pz) * (a[1] - pz), (b[0] - px) * (b[0] - px) + (b[1] - pz) * (b[1] - pz)));
            r.append(String.format(Locale.ROOT, "%s: %d columns, nearest %d %d (%d blocks)%n", e.getKey(), total, near[1], near[2],
                    Math.round(Math.sqrt(near[0]))));
            for (int k = 0; k < Math.min(6, best.size()); k++) {
                long[] b = best.get(k);
                r.append(String.format(Locale.ROOT, "    %d %d, %d blocks, %d/%d%n", b[0], b[1],
                        Math.round(Math.hypot(b[0] - px, b[1] - pz)), b[2], full));
            }
            if (!best.isEmpty())
                sum.append(String.format(Locale.ROOT, " %s %d %d;", e.getKey().replace("esoterra_depths:", ""), best.get(0)[0], best.get(0)[1]));
        }
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/find_" + px + "_" + pz + "_" + radius + "_" + step + ".txt");
        try {
            file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), r.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + ex.getMessage()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal(sum + " in " + file.getPath()).withStyle(ChatFormatting.GRAY), false);
        return cells.size();
    }

    /**
     * Everything a coast's shapes read of the pack's land round the caller, for drawing them without a world: at every
     * fourth block the ground, the biome, the climate, how far inside each hidden landscape it lies and the pack's density
     * every 8 blocks from {@code low} up.
     */
    private static int pack(CommandContext<CommandSourceStack> c, int radius) {
        SurfaceOracle o = oracle(c);
        if (o == null || o.subBiomes() == null) return 0;
        Vec3 at = c.getSource().getPosition();
        int step = 4, n = 2 * (radius / step) + 1, x0 = Math.floorDiv((int) Math.floor(at.x) - radius, step) * step, z0 = Math.floorDiv((int) Math.floor(at.z) - radius, step) * step;
        int low = Math.floorDiv(o.seaLevel() - 40, 8) * 8, up = 16;
        List<Holder<Biome>> hidden = List.copyOf(o.subBiomes().all());
        String[] biomes = new String[n * n];
        SubBiomes.Site[][] in = new SubBiomes.Site[hidden.size()][n * n];
        int[] ground = new int[n * n];
        float[] warm = new float[n * n], rock = new float[n * n * up];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int x = x0 + i * step, z = z0 + j * step, k = j * n + i;
                ground[k] = o.at(x, z).y() - o.seaLevel();
                biomes[k] = id(o.biome(x, z));
                warm[k] = o.temperature(x, z);
                for (int h = 0; h < in.length; h++) in[h][k] = o.subBiomes().siteOf(hidden.get(h), x, z);
                for (int y = 0; y < up; y++) rock[k * up + y] = (float) o.packDensity(x, low + 8 * y, z);
            }
        });
        List<String> names = Arrays.stream(biomes).distinct().sorted().toList();
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/pack_" + (int) Math.floor(at.x) + "_" + (int) Math.floor(at.z) + "_" + radius + ".bin");
        file.getParentFile().mkdirs();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file)))) {
            for (int v : new int[]{n, x0, z0, o.seaLevel(), low, up, names.size()}) out.writeInt(v);
            for (String name : names) out.writeUTF(name);
            for (int k = 0; k < n * n; k++) {
                out.writeShort(ground[k]);
                out.writeShort(names.indexOf(biomes[k]));
                out.writeFloat(warm[k]);
                for (int y = 0; y < up; y++) out.writeFloat(rock[k * up + y]);
            }
            for (int h = 0; h < in.length; h++) {
                if (Arrays.stream(in[h]).allMatch(java.util.Objects::isNull)) continue;
                out.writeUTF(id(hidden.get(h)));
                for (SubBiomes.Site s : in[h]) {
                    out.writeInt(s == null ? 0 : s.x());
                    out.writeInt(s == null ? 0 : s.z());
                    out.writeFloat(s == null ? 0 : (float) s.radius());
                    out.writeFloat(s == null ? -1 : (float) s.inside());
                }
            }
            out.writeUTF("");
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Wrote " + file.getPath()).withStyle(ChatFormatting.GRAY), false);
        return n * n;
    }

    /** One way in: its kind, its columns in the grid, their box, the least and most of its ground, its middle and its land. */
    private record WayIn(int kind, int columns, int x0, int z0, int x1, int z1, int low, int high, int x, int z, String land) {}

    /**
     * Every way in from the surface round the caller ({@link UpperShapes#wayIn}): each patch of open columns on the grid is
     * one, listed under the land over its middle, nearest first.
     */
    private static int entrances(CommandContext<CommandSourceStack> c, int radius, int step) {
        SurfaceOracle o = oracle(c);
        UpperShapes sh = DeepWorld.shapes();
        if (o == null) return 0;
        if (sh == null) {
            c.getSource().sendFailure(Component.literal("The Upper Caves' noise shapes are off in this world (upperCaves.noiseShapes)."));
            return 0;
        }
        Vec3 at = c.getSource().getPosition();
        int px = (int) Math.floor(at.x), pz = (int) Math.floor(at.z);
        int n = 2 * (radius / step) + 1, gx = px - n / 2 * step, gz = pz - n / 2 * step;
        long start = System.nanoTime();
        byte[] way = new byte[n * n];
        Map<String, Integer> size = new java.util.concurrent.ConcurrentHashMap<>();
        // square by square, not row by row: a mouth's roof is worked out from the ground 56 blocks round it, which the
        // shapes keep for a square of ground at a time
        int side = Math.max(1, 256 / step), squares = (n + side - 1) / side;
        IntStream.range(0, squares * squares).parallel().forEach(q -> {
            Map<Holder<Biome>, Integer> here = new HashMap<>();
            for (int j = q / squares * side; j < Math.min(n, (q / squares + 1) * side); j++)
                for (int i = q % squares * side; i < Math.min(n, (q % squares + 1) * side); i++) {
                    int x = gx + i * step, z = gz + j * step;
                    way[j * n + i] = (byte) sh.wayIn(x, z);
                    if (i % 4 == 0 && j % 4 == 0) here.merge(o.biome(x, z), 1, Integer::sum);
                }
            here.forEach((b, k) -> size.merge(id(b), k, Integer::sum));
        });
        Map<String, List<WayIn>> byLand = new TreeMap<>();
        int[] queue = new int[n * n];
        for (int first = 0; first < n * n; first++) {
            int kind = way[first];
            if (kind == UpperShapes.NO_WAY_IN) continue;
            int head = 0, tail = 0;
            queue[tail++] = first;
            way[first] = 0;
            int i0 = n, j0 = n, i1 = 0, j1 = 0, low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
            long si = 0, sj = 0;
            while (head < tail) {
                int k = queue[head++], i = k % n, j = k / n, y = o.at(gx + i * step, gz + j * step).y();
                i0 = Math.min(i0, i);
                i1 = Math.max(i1, i);
                j0 = Math.min(j0, j);
                j1 = Math.max(j1, j);
                low = Math.min(low, y);
                high = Math.max(high, y);
                si += i;
                sj += j;
                if (i > 0 && way[k - 1] == kind) { way[k - 1] = 0; queue[tail++] = k - 1; }
                if (i < n - 1 && way[k + 1] == kind) { way[k + 1] = 0; queue[tail++] = k + 1; }
                if (j > 0 && way[k - n] == kind) { way[k - n] = 0; queue[tail++] = k - n; }
                if (j < n - 1 && way[k + n] == kind) { way[k + n] = 0; queue[tail++] = k + n; }
            }
            // its own open column nearest the patch's middle, which a winding way may not cover
            long best = Long.MAX_VALUE;
            int mid = first;
            for (int q = 0; q < tail; q++) {
                long di = (long) (queue[q] % n) * tail - si, dj = (long) (queue[q] / n) * tail - sj, d = di * di + dj * dj;
                if (d < best) {
                    best = d;
                    mid = queue[q];
                }
            }
            int x = gx + mid % n * step, z = gz + mid / n * step;
            String land = id(o.biome(x, z));
            byLand.computeIfAbsent(land, k -> new ArrayList<>()).add(new WayIn(kind, tail, gx + i0 * step, gz + j0 * step, gx + i1 * step, gz + j1 * step, low, high, x, z, land));
        }
        double secs = (System.nanoTime() - start) / 1e9;
        StringBuilder r = new StringBuilder(String.format(Locale.ROOT, "Ways in from the surface round %d %d, radius %d, a column every %d blocks (%.1f s).%n"
                + "Each: kind, middle x y z, open columns, box, how far its ground rises and falls%n%n", px, pz, radius, step, secs));
        int all = 0;
        for (String land : new java.util.TreeSet<>(size.keySet())) {
            List<WayIn> ways = byLand.getOrDefault(land, List.of());
            all += ways.size();
            double chunks = size.get(land) * 16.0 * step * step / 256;
            r.append(String.format(Locale.ROOT, "%s: %d in %.0f chunks%s%n", land, ways.size(), chunks,
                    ways.isEmpty() ? "" : String.format(Locale.ROOT, ", one to %.0f", chunks / ways.size())));
            ways.stream().sorted(java.util.Comparator.comparingDouble(w -> Math.hypot(w.x - px, w.z - pz))).forEach(w -> r.append(String.format(Locale.ROOT,
                    "    %s %d %d %d, %d open, %d %d to %d %d, ground %d to %d%n", UpperShapes.WAYS_IN[w.kind], w.x, o.at(w.x, w.z).y(), w.z,
                    w.columns * step * step, w.x0, w.z0, w.x1 + step - 1, w.z1 + step - 1, w.low, w.high)));
        }
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/entrances_" + px + "_" + pz + "_" + radius + "_" + step + ".txt");
        try {
            file.getParentFile().mkdirs();
            Files.writeString(file.toPath(), r.toString(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + ex.getMessage()));
            return 0;
        }
        String done = String.format(Locale.ROOT, "%d ways in under %d lands (%.1f s), in %s", all, byLand.size(), secs, file.getPath());
        c.getSource().sendSuccess(() -> Component.literal(done).withStyle(ChatFormatting.GRAY), false);
        return all;
    }

    /** The heights {@link #offline} writes the pack's density at: every 8 blocks from this one, this many. */
    private static final int OFFLINE_LOW = -64, OFFLINE_LEVELS = 49;

    /**
     * Everything the Upper Caves' shapes read of the land round the caller, for drawing and measuring them without the game
     * (0.45.9): for each 4 by 4 column its ground, its lowest ground and its biomes, and what the oracle makes of them; and the
     * pack's density at the corners of its noise cells, 4 blocks across and 8 up, which the terrain runs straight between.
     */
    private static int offline(CommandContext<CommandSourceStack> c, int radius) {
        SurfaceOracle o = oracle(c);
        UpperShapes s = DeepWorld.shapes();
        if (o == null || s == null || !s.merging()) return 0;
        Vec3 at = c.getSource().getPosition();
        int n = 2 * (radius / 4) + 1, x0 = Math.floorDiv((int) Math.floor(at.x), 4) * 4 - n / 2 * 4, z0 = Math.floorDiv((int) Math.floor(at.z), 4) * 4 - n / 2 * 4;
        Overhead.Surface[] top = new Overhead.Surface[n * n];
        int[] low = new int[n * n], host = new int[n * n];
        float[] soft = new float[n * n], rock = new float[n * n * OFFLINE_LEVELS];
        String[] parents = new String[n * n], biomes = new String[n * n];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int x = x0 + i * 4, z = z0 + j * 4, k = j * n + i;
                top[k] = o.at(x, z);
                low[k] = o.low(x, z);
                host[k] = o.host(x, z) == null ? -1 : o.host(x, z).ordinal();
                soft[k] = (float) o.softRims(x, z);
                parents[k] = id(o.parent(x, z));
                biomes[k] = id(o.biome(x, z));
                for (int u = 0; u < OFFLINE_LEVELS; u++) rock[k * OFFLINE_LEVELS + u] = (float) s.packDensity(x, OFFLINE_LOW + 8 * u, z);
            }
        });
        List<String> names = java.util.stream.Stream.concat(Arrays.stream(parents), Arrays.stream(biomes)).distinct().sorted().toList();
        Map<String, Integer> index = new HashMap<>();
        for (String name : names) index.put(name, index.size());
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/offline_" + (int) Math.floor(at.x) + "_" + (int) Math.floor(at.z) + "_" + radius + ".bin");
        file.getParentFile().mkdirs();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file), 1 << 20))) {
            for (int v : new int[]{0x4F464631, n, x0, z0, o.seaLevel(), s.packFloor, OFFLINE_LOW, OFFLINE_LEVELS, names.size()}) out.writeInt(v);
            out.writeLong(s.seed);
            for (String name : names) out.writeUTF(name);
            for (int k = 0; k < n * n; k++) {
                Overhead.Surface t = top[k];
                out.writeShort(t.y());
                out.writeShort(low[k]);
                out.writeByte((t.wet() ? 1 : 0) | (t.sea() ? 2 : 0) | (t.cold() ? 4 : 0) | (t.ravineOk() ? 8 : 0));
                for (int v : new int[]{t.cover().ordinal(), t.trees().ordinal(), host[k], index.get(parents[k]), index.get(biomes[k])}) out.writeByte(v);
                out.writeFloat(soft[k]);
            }
            for (float v : rock) out.writeFloat(v);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Wrote " + file.getPath()).withStyle(ChatFormatting.GRAY), false);
        return n * n;
    }

    private static int dump(CommandContext<CommandSourceStack> c, int radius, int step) {
        SurfaceOracle o = oracle(c);
        if (o == null) return 0;
        Vec3 at = c.getSource().getPosition();
        int n = 2 * (radius / step) + 1, x0 = (int) Math.floor(at.x) - n / 2 * step, z0 = (int) Math.floor(at.z) - n / 2 * step;
        short[] above = new short[n * n];
        String[] parents = new String[n * n], biomes = new String[n * n];
        short[][] climate = new short[6][n * n];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int x = x0 + i * step, z = z0 + j * step, k = j * n + i;
                above[k] = (short) (o.at(x, z).y() - o.seaLevel());
                parents[k] = id(o.parent(x, z));
                biomes[k] = id(o.biome(x, z));
                net.minecraft.world.level.biome.Climate.TargetPoint t = o.climate(x, z);
                long[] v = {t.temperature(), t.humidity(), t.continentalness(), t.erosion(), t.weirdness()};
                for (int q = 0; q < 5; q++) climate[q][k] = (short) Math.max(-32768, Math.min(32767, v[q]));
                climate[5][k] = (short) o.levelAbove(t);
            }
        });
        List<String> names = java.util.stream.Stream.concat(Arrays.stream(parents), Arrays.stream(biomes)).distinct().sorted().toList();
        Map<String, Integer> index = new HashMap<>();
        for (String name : names) index.put(name, index.size());
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/dump_" + (int) Math.floor(at.x) + "_" + (int) Math.floor(at.z) + "_" + radius + "_" + step + ".bin");
        file.getParentFile().mkdirs();
        try (java.io.DataOutputStream out = new java.io.DataOutputStream(new java.io.BufferedOutputStream(new java.io.FileOutputStream(file)))) {
            for (int v : new int[]{n, x0, z0, step, names.size()}) out.writeInt(v);
            for (String name : names) out.writeUTF(name);
            for (short v : above) out.writeShort(v);
            for (String[] grid : List.of(parents, biomes)) for (String name : grid) out.writeByte(index.get(name));
            for (short[] grid : climate) for (short v : grid) out.writeShort(v);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        c.getSource().sendSuccess(() -> Component.literal("Wrote " + file.getPath()).withStyle(ChatFormatting.GRAY), false);
        return n * n;
    }

    private static int median(List<Sample> l) {
        int[] h = l.stream().mapToInt(Sample::above).sorted().toArray();
        return pct(h, 50);
    }

    private static int pct(int[] sorted, int p) {
        if (sorted.length == 0) return 0;
        return sorted[Math.min(sorted.length - 1, (int) Math.floor(p / 100.0 * (sorted.length - 1) + 0.5))];
    }

    private static final int[] BAND_RGB = {0x5E8C46, 0x8A9A4C, 0x35603A, 0x9A9C92, 0xF2F4F6};

    private static int map(CommandContext<CommandSourceStack> c, int radius, int scale) {
        SurfaceOracle o = oracle(c);
        if (o == null) return 0;
        HeightBands hb = DeepWorld.bands();
        Vec3 at = c.getSource().getPosition();
        int cx = (int) Math.floor(at.x), cz = (int) Math.floor(at.z);
        int n = 2 * (radius / scale) + 1, sea = o.seaLevel();
        long start = System.nanoTime();
        int[] px = new int[n * n];
        Object[] parents = new Object[n * n];
        IntStream.range(0, n).parallel().forEach(j -> {
            for (int i = 0; i < n; i++) {
                int x = cx + (i - n / 2) * scale, z = cz + (j - n / 2) * scale;
                Overhead.Surface s = o.at(x, z);
                Holder<Biome> parent = o.parent(x, z), biome = o.biome(x, z);
                parents[j * n + i] = biome;
                int rgb;
                if (s.sea()) rgb = mix(0x2E5AA0, 0x10235A, Math.max(0, Math.min(1, (sea - s.y()) / 40.0)));
                else if (s.wet()) rgb = 0x5A8CC8;
                else {
                    HeightBands.Band b = o.band(x, z, hb);
                    rgb = BAND_RGB[b.ordinal()];
                    // a little lighter with height inside its band, so the slopes read
                    rgb = mix(rgb, 0xFFFFFF, Math.max(0, Math.min(0.25, (s.y() - sea) / 1200.0)));
                    if (biome != parent) rgb = mix(rgb, 0xFFF2B0, 0.35);
                }
                px[j * n + i] = rgb;
            }
        });
        // the borders between biomes, dark
        int[] out = px.clone();
        for (int j = 1; j < n - 1; j++) for (int i = 1; i < n - 1; i++) {
            Object b = parents[j * n + i];
            if (b != parents[j * n + i + 1] || b != parents[(j + 1) * n + i]) out[j * n + i] = mix(px[j * n + i], 0x000000, 0.45);
        }
        BufferedImage img = new BufferedImage(n, n, BufferedImage.TYPE_INT_RGB);
        img.setRGB(0, 0, n, n, out, 0, n);
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/land_" + cx + "_" + cz + "_" + radius + "_" + scale + ".png");
        try {
            BlockImages.write(img, file, 1);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        double secs = (System.nanoTime() - start) / 1e9;
        c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "Wrote %s (%.1f s): north up, a pixel every %d blocks", file.getPath(), secs, scale))
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int mix(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) + t * (((b >> 16) & 255) - ((a >> 16) & 255)));
        int g = (int) Math.round(((a >> 8) & 255) + t * (((b >> 8) & 255) - ((a >> 8) & 255)));
        int bl = (int) Math.round((a & 255) + t * ((b & 255) - (a & 255)));
        return (r << 16) | (g << 8) | bl;
    }
}
