package com.explorationremix.devtools;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.structure.KeepOff;
import com.explorationremix.world.structure.RuinPiece;
import com.explorationremix.world.terrain.RimGap;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

/**
 * {@code /depths land buildings [radius] [set]} (0.45.9): what stands on the land within the radius (2000), and how near it comes to the ways into the caves;
 * with {@code set}, only the structure sets with that in their names ({@code mansions}, over a wide radius say).
 * Worked out as the game does it but without making a chunk, each once as it is and once as it would be if nothing kept off the
 * openings ({@link KeepOff}), so it shows both that no house stands at an edge and that no village got lost. In remix_land/.
 */
final class BuildingScan {
    private BuildingScan() {}

    private record Find(String name, ChunkPos at, StructureStart is, StructureStart was, long nanos, long nanosWas) {}

    /** What was found of one kind of building. */
    private static final class Sum {
        int is, was, pieces, piecesWas, near, nearWas;
        double least = UpperShapes.SOLID, leastWas = UpperShapes.SOLID;
        long nanos, nanosWas;
        /** How far the land is heaped up and cut for each house (0.49.4). */
        final List<double[]> moved = new ArrayList<>();
    }

    static int run(CommandContext<CommandSourceStack> c, int radius, String only) {
        UpperShapes sh = DeepWorld.installed() ? DeepWorld.shapes() : null;
        if (sh == null) {
            c.getSource().sendFailure(Component.literal("The Upper Caves' noise shapes are off in this world (upperCaves.noiseShapes)."));
            return 0;
        }
        long t0 = System.nanoTime();
        ServerLevel level = c.getSource().getLevel();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        ChunkPos mid = new ChunkPos(net.minecraft.core.BlockPos.containing(c.getSource().getPosition()));
        int r = radius >> 4;
        record Spot(StructureSet set, ChunkPos at) {}
        List<Spot> spots = new ArrayList<>();
        for (Holder<StructureSet> h : state.possibleStructureSets()) {
            StructureSet set = h.value();
            if (!h.unwrapKey().map(k -> k.location().toString()).orElse("").contains(only)) continue;
            if (set.structures().stream().noneMatch(e -> e.structure().value().step() == GenerationStep.Decoration.SURFACE_STRUCTURES)) continue;
            for (int x = mid.x - r; x <= mid.x + r; x++)
                for (int z = mid.z - r; z <= mid.z + r; z++) if (set.placement().isStructureChunk(state, x, z)) spots.add(new Spot(set, new ChunkPos(x, z)));
        }
        List<Find> all = Collections.synchronizedList(new ArrayList<>());
        // (on the threads that make chunks: classes first met on Java's own pool are not found there)
        CompletableFuture.allOf(spots.stream().map(s -> CompletableFuture.runAsync(() -> {
            StructureStart is, was;
            long t1, t2, t3;
            // (first as it was, so that what the shapes keep from the first look round counts for the rule)
            KeepOff.IDLE.set(true);
            try {
                t1 = System.nanoTime();
                was = start(level, s.set, s.at);
                t2 = System.nanoTime();
            } finally {
                KeepOff.IDLE.set(false);
            }
            is = start(level, s.set, s.at);
            t3 = System.nanoTime();
            StructureStart any = is.isValid() ? is : was;
            if (any.isValid()) all.add(new Find(String.valueOf(level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(any.getStructure())), s.at, is, was, t3 - t2, t2 - t1));
        }, Util.backgroundExecutor())).toArray(CompletableFuture[]::new)).join();
        all.sort(java.util.Comparator.comparing(Find::name).thenComparing(f -> f.at.x).thenComparing(f -> f.at.z));
        Map<String, Sum> sums = new TreeMap<>();
        StringBuilder out = new StringBuilder();
        for (Find f : all) {
            Sum s = sums.computeIfAbsent(f.name, k -> new Sum());
            double[] is = near(sh, f.is), was = near(sh, f.was);
            if (f.is.isValid()) s.is++;
            if (f.was.isValid()) s.was++;
            s.nanos += f.nanos;
            s.nanosWas += f.nanosWas;
            s.pieces += (int) is[0];
            s.piecesWas += (int) was[0];
            s.near += (int) is[1];
            s.nearWas += (int) was[1];
            s.least = Math.min(s.least, is[2]);
            s.leastWas = Math.min(s.leastWas, was[2]);
            BoundingBox b = (f.is.isValid() ? f.is : f.was).getBoundingBox();
            List<double[]> moved = f.is.isValid() ? BuildingLand.moved(f.is, level.getChunkSource().getGenerator()) : List.of();
            s.moved.addAll(moved);
            out.append(String.format(Locale.ROOT, "%s at %d %d: %d pieces, %d within %d of an opening, the nearest %.1f; without the rule %d, %d, %.1f%s%s%n", f.name,
                    b.getCenter().getX(), b.getCenter().getZ(), (int) is[0], (int) is[1], RimGap.GAP, is[2], (int) was[0], (int) was[1], was[2],
                    was[1] > 0 ? String.format(Locale.ROOT, " (at %d %d)", (int) was[3], (int) was[4]) : "",
                    moved.isEmpty() ? "" : String.format(Locale.ROOT, "; %d houses, the land heaped up %s and cut %s", moved.size(), most(moved, 2), most(moved, 3))));
        }
        String sum = sums.entrySet().stream().map(e -> {
            Sum s = e.getValue();
            return String.format(Locale.ROOT, "%s: %d (without the rule %d), pieces %d (%d), too near an opening %d (%d), the nearest %.1f (%.1f), %.0f ms each (%.0f)", e.getKey(), s.is, s.was,
                    s.pieces, s.piecesWas, s.near, s.nearWas, s.least, s.leastWas, s.nanos / 1e6 / Math.max(1, Math.max(s.is, s.was)), s.nanosWas / 1e6 / Math.max(1, Math.max(s.is, s.was)));
        }).collect(Collectors.joining("\n"));
        for (Map.Entry<String, Sum> e : sums.entrySet()) if (!e.getValue().moved.isEmpty())
            sum += String.format(Locale.ROOT, "\n%s: %d houses, the land beside them heaped up %s, cut %s", e.getKey(), e.getValue().moved.size(), share(e.getValue().moved, 2), share(e.getValue().moved, 3));
        File file = new File(c.getSource().getServer().getServerDirectory(), "remix_land/buildings_" + mid.getMiddleBlockX() + "_" + mid.getMiddleBlockZ() + "_" + radius + (only.isEmpty() ? "" : "_" + only) + ".txt");
        file.getParentFile().mkdirs();
        try {
            Files.writeString(file.toPath(), sum + "\n\n" + out);
        } catch (IOException e) {
            c.getSource().sendFailure(Component.literal("Could not write " + file + ": " + e.getMessage()));
            return 0;
        }
        for (String line : sum.split("\n")) c.getSource().sendSuccess(() -> Component.literal(line), false);
        String done = String.format(Locale.ROOT, "%d buildings in %.1f s, in %s", all.size(), (System.nanoTime() - t0) / 1e9, file.getPath());
        c.getSource().sendSuccess(() -> Component.literal(done).withStyle(ChatFormatting.GRAY), false);
        return all.size();
    }

    /** How far the land is moved at most, and for which house. */
    private static String most(List<double[]> moved, int k) {
        double[] m = Collections.max(moved, java.util.Comparator.comparingDouble(a -> a[k]));
        return String.format(Locale.ROOT, "up to %.0f (at %.0f %.0f)", m[k], m[0], m[1]);
    }

    /** For how many of the houses the land is moved far. */
    private static String share(List<double[]> moved, int k) {
        return String.format(Locale.ROOT, "4 or more for %d, 8 or more for %d, 16 or more for %d", moved.stream().filter(a -> a[k] >= 4).count(),
                moved.stream().filter(a -> a[k] >= 8).count(), moved.stream().filter(a -> a[k] >= 16).count());
    }

    /** What the game would start in a chunk of a set's, as its generator picks it (ChunkGenerator.createStructures). */
    private static StructureStart start(ServerLevel level, StructureSet set, ChunkPos at) {
        List<StructureSet.StructureSelectionEntry> left = new ArrayList<>(set.structures());
        WorldgenRandom r = new WorldgenRandom(new LegacyRandomSource(0));
        r.setLargeFeatureSeed(level.getSeed(), at.x, at.z);
        while (!left.isEmpty()) {
            int k = 0;
            if (set.structures().size() > 1) {
                int j = r.nextInt(left.stream().mapToInt(StructureSet.StructureSelectionEntry::weight).sum());
                while ((j -= left.get(k).weight()) >= 0) k++;
            }
            Structure s = left.remove(k).structure().value();
            var cache = level.getChunkSource();
            StructureStart start = s.generate(level.registryAccess(), cache.getGenerator(), cache.getGenerator().getBiomeSource(), cache.randomState(), level.getStructureManager(),
                    level.getSeed(), at, 0, level, s.biomes()::contains);
            if (start.isValid()) return start;
        }
        return StructureStart.INVALID_START;
    }

    /** How many pieces of a building stand on the ground, how many of them within {@link RimGap#GAP} blocks of an opening, the least distance, and where. */
    private static double[] near(UpperShapes sh, StructureStart start) {
        double[] n = {0, 0, UpperShapes.SOLID, 0, 0};
        if (!start.isValid()) return n;
        for (StructurePiece p : start.getPieces()) {
            BoundingBox b = p.getBoundingBox();
            if (!KeepOff.onGround(sh, p)) continue;
            n[0]++;
            double least = UpperShapes.SOLID;
            SurfaceRuins.Site way = p instanceof RuinPiece ruin && ruin.site().kind.way() ? ruin.site() : null;
            // a road is as long as the way between its ends, not all of its box
            int steps = way == null ? 0 : 1 + (int) Math.hypot(way.bx - way.ax, way.bz - way.az);
            for (int i = 0; i <= steps && way != null; i++)
                least = Math.min(least, sh.openingOut(Mth.floor(Mth.lerp(i / (double) steps, way.ax, way.bx) + 0.5), Mth.floor(Mth.lerp(i / (double) steps, way.az, way.bz) + 0.5)));
            for (int x = b.minX(); x <= b.maxX() && way == null; x++)
                for (int z = b.minZ(); z <= b.maxZ(); z++) least = Math.min(least, sh.openingOut(x, z));
            if (least < RimGap.GAP) n[1]++;
            if (least < n[2]) {
                n[2] = least;
                n[3] = b.getCenter().getX();
                n[4] = b.getCenter().getZ();
            }
        }
        return n;
    }
}
