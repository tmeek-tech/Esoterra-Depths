package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.dh.DeepView;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.density.CellSpans;
import com.explorationremix.world.density.RouterTemplate;
import com.explorationremix.world.gen.FarLand;
import com.explorationremix.world.gen.FarRows;
import com.explorationremix.world.terrain.Shape;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.Registry;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldGenerationContext;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Predicate;

/**
 * {@code /depths samechunks [count] [whole]} (0.45.7): makes {@code count} chunks' biomes, rock and ground both the game's
 * own way and with this mod's short cuts, in rising rings round you and outside the world, and compares them block for
 * block, with their biomes, heights and the fluids they leave to flow; and tells how long each way took. They are made as
 * Distant Horizons' far land, from the pack's floor up; with {@code whole} (slow: each must plan its deep layers) every
 * row, and the far land seen from the surface and from each deep layer against those too. No structures stand in them.
 */
final class SameChunks {
    private SameChunks() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("samechunks").executes(c -> tried(c.getSource(), 16, false))
                .then(Commands.argument("count", IntegerArgumentType.integer(1, 1024))
                        .executes(c -> tried(c.getSource(), IntegerArgumentType.getInteger(c, "count"), false))
                        .then(Commands.literal("whole").executes(c -> tried(c.getSource(), IntegerArgumentType.getInteger(c, "count"), true))));
    }

    /** The game only says that a command failed, not why. */
    private static int tried(CommandSourceStack source, int count, boolean whole) {
        try {
            return run(source, count, whole);
        } catch (RuntimeException e) {
            ExplorationRemix.LOGGER.error("[samechunks] failed", e);
            throw e;
        }
    }

    /** A way to make a chunk: with the short cuts or without, and which rows of it. */
    private record Way(String name, boolean shortCuts, @Nullable FarRows rows) {}

    /** One chunk and the nanoseconds its biomes, rock and ground took. */
    private record Made(ProtoChunk chunk, long[] took) {}

    private static int run(CommandSourceStack source, int count, boolean whole) {
        ServerLevel level = source.getLevel();
        FarRows rows = FarLand.surfaceRows();
        if (rows == null || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen)) {
            source.sendFailure(Component.literal("Only in a deep overworld."));
            return 0;
        }
        List<Way> ways = new ArrayList<>();
        ways.add(whole ? new Way("whole, the game's own way", false, null) : new Way("far land, the game's own way", false, rows));
        if (whole) {
            ways.add(new Way("whole, with short cuts", true, null));
            Shape s = DeepWorld.shape();
            for (DeepView.Zone z : DeepView.zones(s)) {
                int from = DeepView.madeFrom(s, z);
                if (from > s.floorY) ways.add(new Way("far land from " + from + " up, with short cuts", true, FarLand.from(from)));
            }
        }
        ways.add(new Way("far land, with short cuts", true, rows));
        ChunkPos at = new ChunkPos(BlockPos.containing(source.getPosition()));
        long[][] took = new long[ways.size()][3];
        int same = 0;
        for (int i = 0; i < count; i++) {
            double a = i * 2.399963, r = 40 * Math.sqrt(i + 1);
            ChunkPos pos = new ChunkPos(at.x + (int) Math.round(r * Math.cos(a)), at.z + (int) Math.round(r * Math.sin(a)));
            // the first to come here also works out the land around, which neighbours share: that one is not timed
            make(level, gen, pos, ways.get(ways.size() - 1));
            Made[] made = new Made[ways.size()];
            for (int k = 0; k < made.length; k++) {
                int way = (i + k) % made.length;
                made[way] = make(level, gen, pos, ways.get(way));
                for (int s = 0; s < 3; s++) took[way][s] += made[way].took[s];
            }
            boolean ok = true;
            for (int way = 1; way < made.length; way++) {
                String d = difference(made[0].chunk, made[way].chunk, ways.get(way).rows);
                if (d == null) continue;
                ok = false;
                tell(source, "chunk " + pos.x + " " + pos.z + " differs as " + ways.get(way).name + ": " + d, ChatFormatting.RED);
            }
            if (ok) same++;
        }
        for (int way = 0; way < took.length; way++)
            tell(source, String.format(Locale.ROOT, "%s: biomes %.1f ms, rock %.1f ms, ground %.1f ms a chunk", ways.get(way).name,
                    took[way][0] / 1e6 / count, took[way][1] / 1e6 / count, took[way][2] / 1e6 / count), ChatFormatting.GRAY);
        tell(source, same + " of " + count + " chunks are the same every way", ChatFormatting.WHITE);
        return same;
    }

    private static void tell(CommandSourceStack source, String line, ChatFormatting colour) {
        ExplorationRemix.LOGGER.info("[samechunks] {}", line);
        source.sendSuccess(() -> Component.literal(line).withStyle(colour), false);
    }

    private static Made make(ServerLevel level, NoiseBasedChunkGenerator gen, ChunkPos pos, Way way) {
        RandomState random = level.getChunkSource().randomState();
        Registry<Biome> biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        StructureManager none = new StructureManager(level, level.getServer().getWorldData().worldGenOptions(), null) {
            @Override
            public List<StructureStart> startsForStructure(ChunkPos p, Predicate<Structure> which) { return List.of(); }

            @Override
            public List<StructureStart> startsForStructure(SectionPos p, Structure s) { return List.of(); }
        };
        ProtoChunk chunk;
        FarRows.begin(way.rows);
        try {
            chunk = new ProtoChunk(pos, UpgradeData.EMPTY, level, biomes, null);
        } finally {
            FarRows.end();
        }
        BiomeManager land = level.getBiomeManager().withDifferentSource((x, y, z) ->
                QuartPos.toSection(x) == pos.x && QuartPos.toSection(z) == pos.z ? chunk.getNoiseBiome(x, y, z)
                        : gen.getBiomeSource().getNoiseBiome(x, y, z, random.sampler()));
        RouterTemplate.enabled = CellSpans.enabled = way.shortCuts;
        try {
            long t0 = System.nanoTime();
            gen.createBiomes(Runnable::run, random, Blender.empty(), none, chunk).join();
            chunk.setStatus(ChunkStatus.BIOMES);
            long t1 = System.nanoTime();
            gen.fillFromNoise(Runnable::run, Blender.empty(), random, none, chunk).join();
            chunk.setStatus(ChunkStatus.NOISE);
            long t2 = System.nanoTime();
            gen.buildSurface(chunk, new WorldGenerationContext(gen, level), random, none, land, biomes, Blender.empty());
            return new Made(chunk, new long[]{t1 - t0, t2 - t1, System.nanoTime() - t2});
        } finally {
            RouterTemplate.enabled = CellSpans.enabled = true;
        }
    }

    /** What is not the same in {@code b}, in the rows it holds, or null. */
    @Nullable
    private static String difference(ProtoChunk a, ProtoChunk b, @Nullable FarRows rows) {
        int blocks = 0, places = 0, flows = 0, heights = 0;
        String first = null;
        for (int y = a.getMinBuildHeight(); y < a.getMaxBuildHeight(); y++) {
            if (rows != null && !rows.holds(y)) continue;
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) {
                    BlockPos p = a.getPos().getBlockAt(x, y, z);
                    BlockState s = a.getBlockState(p), t = b.getBlockState(p);
                    if (s != t) {
                        blocks++;
                        if (first == null) first = p.toShortString() + " is " + t.getBlock() + ", not " + s.getBlock();
                    }
                    if (((x | y | z) & 3) == 0 && a.getNoiseBiome(QuartPos.fromBlock(p.getX()), QuartPos.fromBlock(y), QuartPos.fromBlock(p.getZ()))
                            != b.getNoiseBiome(QuartPos.fromBlock(p.getX()), QuartPos.fromBlock(y), QuartPos.fromBlock(p.getZ()))) places++;
                }
        }
        ShortList[] fa = a.getPostProcessing(), fb = b.getPostProcessing();
        for (int i = 0; i < fa.length; i++) {
            if (rows != null && !rows.holds(a.getSectionYFromSectionIndex(i) << 4)) continue;
            if (!Objects.equals(fa[i] == null || fa[i].isEmpty() ? null : fa[i], fb[i] == null || fb[i].isEmpty() ? null : fb[i])) flows++;
        }
        for (Heightmap.Types type : new Heightmap.Types[]{Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG})
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) if (a.getHeight(type, x, z) != b.getHeight(type, x, z)) heights++;
        if (blocks + places + flows + heights == 0) return null;
        return blocks + " blocks" + (first == null ? "" : " (" + first + ")") + ", " + places + " biomes, " + heights + " heights, " + flows + " sections' flowing fluids";
    }
}
