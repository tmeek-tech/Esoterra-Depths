package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.gen.FarBuildings;
import com.explorationremix.world.structure.RuinPiece;
import com.explorationremix.world.terrain.SurfaceRuins;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * {@code /depths samebuildings [radius] [most] [chunks]} (0.50.9): whether the villages, ruins and other buildings of the first rough far land
 * ({@link FarBuildings}) are the ones that the game will build. The nearest of them are planned both ways, as the rough land plans
 * them close by and far off, and held against the plans of the world's own chunks, piece by piece. Those far off may lie a block higher or lower, and have
 * none of the roads between the ruins. With {@code chunks} the blocks of those
 * that reach over no more chunks than that are held against finished ones too, which takes a second for each. Run it in a world of its own.
 */
final class SameBuildings {
    private SameBuildings() {}

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("samebuildings").executes(c -> run(c.getSource(), 2000, 40, 0))
                .then(Commands.argument("radius", IntegerArgumentType.integer(64, 20000)).executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "radius"), 40, 0))
                        .then(Commands.argument("most", IntegerArgumentType.integer(1, 2000))
                                .executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "most"), 0))
                                .then(Commands.argument("chunks", IntegerArgumentType.integer(1, 400)).executes(c -> run(c.getSource(), IntegerArgumentType.getInteger(c, "radius"),
                                        IntegerArgumentType.getInteger(c, "most"), IntegerArgumentType.getInteger(c, "chunks"))))));
    }

    /** How often the plans are the game's own, and what they took. */
    private static final class Tally {
        int both, same, one;
        long plan, build;

        String line(String which) {
            return String.format(Locale.ROOT, "%s: %d stand where the game puts one, %d of them the same piece by piece, %d in one of the two only; planned in %.0f ms each, built in %.0f",
                    which, both, same, one, plan / 1e6 / Math.max(1, both), build / 1e6 / Math.max(1, both));
        }
    }

    private static int run(CommandSourceStack source, int radius, int most, int chunks) {
        ServerLevel level = source.getLevel();
        FarBuildings buildings = FarBuildings.of(level);
        if (buildings == null) {
            source.sendFailure(Component.literal("The deep world is not installed in this world, or it is one without buildings."));
            return 0;
        }
        BlockPos here = BlockPos.containing(source.getPosition());
        Tally close = new Tally(), far = new Tally();
        int empty = 0;
        for (FarBuildings.Site s : buildings.round(here.getX(), here.getZ(), radius)) {
            if (close.both + close.one >= most) break;
            StructureStart its = own(level, s);
            // (what is built as it is close by is told from afar, too)
            boolean any = hold(level, s, its, false, far);
            if (hold(level, s, its, true, close) | any) {
                if (chunks > 0) blocks(level, s, chunks);
            } else empty++;
        }
        tell(close.line("close by"));
        tell(far.line("far off"));
        String sum = String.format(Locale.ROOT, "%d of %d buildings are planned as the game plans them (%d far off), %d places stay empty", close.same, close.both + close.one, far.same, empty);
        tell(sum);
        source.sendSuccess(() -> Component.literal(sum + "; each one that is not is in the log"), false);
        return close.same;
    }

    private static void tell(String line) { ExplorationRemix.LOGGER.info("[samebuildings] {}", line); }

    private static String name(ServerLevel level, StructureStart s) {
        return level.registryAccess().registryOrThrow(Registries.STRUCTURE).getKey(s.getStructure()) + " at " + s.getChunkPos().getMiddleBlockX() + " " + s.getChunkPos().getMiddleBlockZ();
    }

    /** What the world's own chunk starts at a place, as far as it shows on the land; null for nothing. */
    private static StructureStart own(ServerLevel level, FarBuildings.Site s) {
        ChunkAccess chunk = level.getChunk(s.at.x, s.at.z, ChunkStatus.STRUCTURE_STARTS);
        return s.set.structures().stream().map(e -> e.structure().value()).filter(FarBuildings::shows).map(chunk::getStartForStructure)
                .filter(o -> o != null && o.isValid()).findFirst().orElse(null);
    }

    /** Whether anything is planned at a place, by the rough land or by the game. */
    private static boolean hold(ServerLevel level, FarBuildings.Site s, StructureStart its, boolean close, Tally all) {
        long t = System.nanoTime();
        StructureStart ours = s.start(close);
        if (ours == null && its == null) return false;
        String which = close ? "close by" : "far off";
        if (ours == null || its == null) {
            all.one++;
            tell(which + " " + name(level, ours == null ? its : ours) + " stands only in " + (ours == null ? "the game" : "the rough land"));
            return true;
        }
        all.both++;
        long planned = System.nanoTime();
        all.plan += planned - t;
        s.building(close);
        all.build += System.nanoTime() - planned;
        List<StructurePiece> a = ours.getPieces(), b = its.getPieces().stream().filter(p -> close || !byTheRoad(p)).toList();
        int there = 0, level0 = 0;
        for (StructurePiece p : a)
            for (StructurePiece q : b) {
                BoundingBox i = p.getBoundingBox(), j = q.getBoundingBox();
                // (a village comes back from a saved world without the room over its pieces that their boxes had)
                if (i.minX() != j.minX() || i.minZ() != j.minZ() || i.maxX() != j.maxX() || i.maxZ() != j.maxZ() || !kind(p).equals(kind(q))) continue;
                there++;
                if (Math.abs(i.minY() - j.minY()) <= (close ? 0 : 1)) level0++;
                break;
            }
        if (level0 == a.size() && a.size() == b.size()) all.same++;
        else tell(String.format(Locale.ROOT, "%s %s: %d pieces and the game's %d, %d of them at the same place and %d as high too", which, name(level, ours), a.size(), b.size(), there, level0));
        return true;
    }

    private static boolean byTheRoad(StructurePiece p) { return p instanceof RuinPiece r && (r.site().kind.way() || r.site().has(SurfaceRuins.WAYSIDE)); }

    private static String kind(StructurePiece p) { return p instanceof PoolElementStructurePiece q ? q.getElement() + " " + q.getRotation() : p.getClass().getName(); }

    /** Holds what a building shows over the ground against its finished chunks. */
    private static void blocks(ServerLevel level, FarBuildings.Site s, int most) {
        FarBuildings.Building b = s.building(true);
        if (b == null) return;
        BoundingBox box = b.start.getBoundingBox();
        int x0 = box.minX() >> 4, z0 = box.minZ() >> 4, x1 = box.maxX() >> 4, z1 = box.maxZ() >> 4;
        if ((x1 - x0 + 1) * (z1 - z0 + 1) > most) return;
        int[] same = new int[2];
        Map<String, Integer> other = new HashMap<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int cx = x0; cx <= x1; cx++) for (int cz = z0; cz <= z1; cz++) {
            ChunkAccess chunk = level.getChunk(cx, cz);
            for (int c = 0; c < 256; c++) {
                int x = (cx << 4) + (c & 15), z = (cz << 4) + (c >> 4);
                for (long run : b.runs(x, z).toArray()) for (int y = FarBuildings.from(run); y < FarBuildings.to(run); y++) {
                    BlockState ours = FarBuildings.block(run), its = chunk.getBlockState(p.set(x, y, z));
                    same[ours == its ? 0 : 1]++;
                    if (ours != its) other.merge(id(ours.getBlock()) + " for " + id(its.getBlock()), 1, Integer::sum);
                }
            }
        }
        tell(String.format(Locale.ROOT, "%s: %d blocks as in its chunks, %d otherwise %s", name(level, b.start), same[0], same[1], other.entrySet().stream()
                .sorted((e, f) -> f.getValue() - e.getValue()).limit(6).map(e -> e.getValue() + " " + e.getKey()).collect(Collectors.joining(", "))));
    }

    private static String id(Block b) { return BuiltInRegistries.BLOCK.getKey(b).getPath(); }
}
