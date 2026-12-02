package com.explorationremix.world.nether;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * /remix nether: the Nether's stone bands and quartz veins (0.33.3; operators only). Reads loaded chunks only, so it
 * never makes a chunk.
 * <ul>
 *     <li>{@code /remix nether [radius]}: the band rock and vein blocks in the loaded Nether chunks within that many chunks
 *     (6 if not given), the nearest lenses (worked out, loaded or not), and what the two passes laid since the game
 *     started</li>
 *     <li>{@code /remix nether tp bands [n]}: takes you to a spot in the open looking at the n-th nearest lens of bands
 *     that shows in a wall of the loaded ground (1 if not given), seeing as much of it as a spot in reach does</li>
 *     <li>{@code /remix nether tp veins [n]}: the same for the stretch of quartz vein within 8 chunks that shows the n-th most</li>
 * </ul>
 */
public final class NetherCommands {
    private NetherCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("nether").executes(c -> report(c, 6))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32)).executes(c -> report(c, IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("tp")
                        .then(Commands.literal("bands").executes(c -> tpBands(c, 1))
                                .then(Commands.argument("n", IntegerArgumentType.integer(1, 64)).executes(c -> tpBands(c, IntegerArgumentType.getInteger(c, "n")))))
                        .then(Commands.literal("veins").executes(c -> tpVeins(c, 1))
                                .then(Commands.argument("n", IntegerArgumentType.integer(1, 64)).executes(c -> tpVeins(c, IntegerArgumentType.getInteger(c, "n"))))));
    }

    private static ServerLevel nether(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        if (level.dimension() != Level.NETHER) {
            c.getSource().sendFailure(Component.literal("Run it in the Nether (execute in minecraft:the_nether run remix nether ...)."));
            return null;
        }
        return level;
    }

    private static NetherBands bands(ServerLevel level) {
        return NetherBands.of(level.getSeed(), level.getChunkSource().getGenerator().getMinY(), level.getChunkSource().getGenerator().getGenDepth());
    }

    private static int report(CommandContext<CommandSourceStack> c, int radius) {
        ServerLevel level = nether(c);
        if (level == null) return 0;
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        BlockState[] rocks = NetherBandsFeature.states();
        Map<NetherBands.Rock, Integer> counts = new EnumMap<>(NetherBands.Rock.class);
        int chunks = 0, crimsite = 0, quartz = 0;
        BlockState crim = NetherBandsFeature.create("crimsite") == null ? null : NetherBandsFeature.create("crimsite").defaultBlockState();
        for (int cx = (at.getX() >> 4) - radius; cx <= (at.getX() >> 4) + radius; cx++)
            for (int cz = (at.getZ() >> 4) - radius; cz <= (at.getZ() >> 4) + radius; cz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                chunks++;
                for (LevelChunkSection sec : ch.getSections()) {
                    if (sec == null || sec.hasOnlyAir()) continue;
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++)
                            for (int z = 0; z < 16; z++) {
                                BlockState s = sec.getBlockState(x, y, z);
                                if (s.is(Blocks.NETHER_QUARTZ_ORE)) quartz++;
                                else if (crim != null && s == crim) crimsite++;
                                else if (rocks != null && (s == rocks[NetherBands.Rock.SCORIA.ordinal()] || s == rocks[NetherBands.Rock.SCORCHIA.ordinal()]))
                                    counts.merge(s == rocks[NetherBands.Rock.SCORIA.ordinal()] ? NetherBands.Rock.SCORIA : NetherBands.Rock.SCORCHIA, 1, Integer::sum);
                            }
                }
            }
        say(c, String.format(Locale.ROOT, "Nether rock in %d loaded chunks within %d of %s: scoria %d, scorchia %d (the bands' own stones); "
                        + "crimsite %d, nether quartz ore %d", chunks, radius, at.toShortString(), counts.getOrDefault(NetherBands.Rock.SCORIA, 0),
                counts.getOrDefault(NetherBands.Rock.SCORCHIA, 0), crimsite, quartz));
        List<NetherBands.Formation> near = nearest(bands(level), at, 4);
        for (NetherBands.Formation f : near)
            say(c, String.format(Locale.ROOT, "  lens of %s bands at %.0f %.0f %.0f: %.0f by %.0f across, %.0f thick, %d bands (%.0f blocks off)",
                    f.kind.name().toLowerCase(Locale.ROOT), f.x, f.y, f.z, 2 * f.ru, 2 * f.rv, 2 * f.half, f.bands(),
                    Math.sqrt(at.distToCenterSqr(f.x, f.y, f.z))));
        say(c, String.format(Locale.ROOT, "Since the game started: %d chunks took %d band blocks; %d chunks took %d vein rock and %d quartz",
                NetherBandsFeature.CHUNKS.get(), NetherBandsFeature.BLOCKS.get(), NetherQuartzVeinsFeature.CHUNKS.get(),
                NetherQuartzVeinsFeature.FILLER.get(), NetherQuartzVeinsFeature.ORE.get()));
        return chunks;
    }

    /** The lenses nearest a spot, worked out from the seed (cells within two of its own). */
    private static List<NetherBands.Formation> nearest(NetherBands b, BlockPos at, int n) {
        List<NetherBands.Formation> all = new ArrayList<>();
        int cx = Math.floorDiv(at.getX(), NetherBands.CELL), cz = Math.floorDiv(at.getZ(), NetherBands.CELL);
        for (int i = cx - 2; i <= cx + 2; i++)
            for (int k = cz - 2; k <= cz + 2; k++) all.addAll(b.cell(i, k));
        all.sort(Comparator.comparingDouble(f -> at.distToCenterSqr(f.x, f.y, f.z)));
        return all.subList(0, Math.min(n, all.size()));
    }

    private static int tpBands(CommandContext<CommandSourceStack> c, int n) {
        ServerLevel level = nether(c);
        if (level == null || !(c.getSource().getEntity() instanceof ServerPlayer pl)) {
            if (level != null) c.getSource().sendFailure(Component.literal("Only a player can be taken to look at it."));
            return 0;
        }
        NetherBands b = bands(level);
        BlockState[] rocks = NetherBandsFeature.states();
        if (rocks == null) {
            c.getSource().sendFailure(Component.literal("No bands without Create."));
            return 0;
        }
        int seen = 0;
        for (NetherBands.Formation f : nearest(b, pl.blockPosition(), 24)) {
            List<BlockPos> faces = new ArrayList<>();
            List<NetherBands.Formation> one = List.of(f);
            for (int x = f.minX; x <= f.maxX; x++)
                for (int z = f.minZ; z <= f.maxZ; z++) {
                    LevelChunk ch = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
                    if (ch == null) continue;
                    for (int y = Math.max(f.minY, level.getMinBuildHeight()); y <= Math.min(f.maxY, level.getMaxBuildHeight() - 1); y++) {
                        BlockState s = ch.getBlockState(new BlockPos(x, y, z));
                        if (!isRock(s, rocks)) continue;
                        BlockPos p = new BlockPos(x, y, z);
                        if (open(level, p) && b.at(one, x, y, z) != null) faces.add(p);
                    }
                }
            if (faces.size() < 40) continue;
            if (++seen < n) continue;
            View v = view(level, pl, faces, new int[]{16, 24, 32, 44}, true);
            if (v == null) continue;
            teleport(level, pl, v.eye, v.look);
            say(c, String.format(Locale.ROOT, "Lens of %s bands at %.0f %.0f %.0f (%d faces showing in loaded ground), seen from %.1f %.1f %.1f: %d of %d sampled faces in sight",
                    f.kind.name().toLowerCase(Locale.ROOT), f.x, f.y, f.z, faces.size(), v.eye.x, v.eye.y, v.eye.z, v.score, v.sampled));
            return 1;
        }
        c.getSource().sendFailure(Component.literal("Only " + seen + " lenses show in the loaded ground near you."));
        return 0;
    }

    private static int tpVeins(CommandContext<CommandSourceStack> c, int n) {
        ServerLevel level = nether(c);
        if (level == null || !(c.getSource().getEntity() instanceof ServerPlayer pl)) {
            if (level != null) c.getSource().sendFailure(Component.literal("Only a player can be taken to look at it."));
            return 0;
        }
        BlockState crim = NetherBandsFeature.create("crimsite") == null ? null : NetherBandsFeature.create("crimsite").defaultBlockState();
        BlockPos at = pl.blockPosition();
        List<BlockPos> faces = new ArrayList<>();
        int r = 8;
        for (int cx = (at.getX() >> 4) - r; cx <= (at.getX() >> 4) + r; cx++)
            for (int cz = (at.getZ() >> 4) - r; cz <= (at.getZ() >> 4) + r; cz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                LevelChunkSection[] secs = ch.getSections();
                for (int si = 0; si < secs.length; si++) {
                    LevelChunkSection sec = secs[si];
                    if (sec == null || sec.hasOnlyAir()) continue;
                    int y0 = ch.getSectionYFromSectionIndex(si) << 4;
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++)
                            for (int z = 0; z < 16; z++) {
                                BlockState s = sec.getBlockState(x, y, z);
                                if (!(s.is(Blocks.NETHER_QUARTZ_ORE) || (crim != null && s == crim))) continue;
                                BlockPos p = new BlockPos((cx << 4) + x, y0 + y, (cz << 4) + z);
                                if (open(level, p)) faces.add(p);
                            }
                }
            }
        // stretches: showing vein blocks grouped within 12 blocks of a stretch's first, nearest first
        faces.sort(Comparator.comparingDouble(p -> p.distSqr(at)));
        List<List<BlockPos>> stretches = new ArrayList<>();
        for (BlockPos p : faces) {
            List<BlockPos> home = null;
            for (List<BlockPos> s : stretches) if (s.get(0).distSqr(p) <= 144) { home = s; break; }
            if (home == null) stretches.add(home = new ArrayList<>());
            home.add(p);
        }
        stretches.removeIf(s -> s.size() < 25);
        // the stretches that show most first
        stretches.sort(Comparator.comparingInt(s -> -s.size()));
        if (stretches.size() < n) {
            c.getSource().sendFailure(Component.literal("Only " + stretches.size() + " stretches of quartz vein show in the loaded ground within 8 chunks of you."));
            return 0;
        }
        // the n-th, or the next after it that a spot in the open sees
        for (int i = n - 1; i < stretches.size(); i++) {
            List<BlockPos> s = stretches.get(i);
            View v = view(level, pl, s, new int[]{7, 10, 14, 18}, false);
            if (v == null) continue;
            teleport(level, pl, v.eye, v.look);
            int ore = (int) s.stream().filter(p -> level.getBlockState(p).is(Blocks.NETHER_QUARTZ_ORE)).count();
            say(c, String.format(Locale.ROOT, "Quartz vein at %s (%d faces showing, %d of them quartz), seen from %.1f %.1f %.1f: %d of %d sampled faces in sight",
                    s.get(0).toShortString(), s.size(), ore, v.eye.x, v.eye.y, v.eye.z, v.score, v.sampled));
            return 1;
        }
        c.getSource().sendFailure(Component.literal("No spot in the open sees that stretch of vein, or any after it."));
        return 0;
    }

    private static boolean isRock(BlockState s, BlockState[] rocks) {
        for (BlockState r : rocks) if (r != null && s.getBlock() == r.getBlock()) return true;
        return false;
    }

    /** A block with open air (not lava) on one of its faces. */
    private static boolean open(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) if (level.getBlockState(p.relative(d)).isAir()) return true;
        return false;
    }

    private record View(Vec3 eye, Vec3 look, int score, int sampled) {}

    /**
     * The spot in open air that sees most of the faces: tried out level with each sampled face (for bands, of a wall:
     * rock three blocks tall with air before it), off its open side at the given distances and a few blocks up, scored by how many
     * sampled faces a straight look reaches inside the picture's frame (lava and rock block a look) and, for bands, by
     * how many rows they span (each band a row or more), looking at the middle of those it sees, never steeper than 35
     * degrees up or down.
     */
    private static View view(ServerLevel level, ServerPlayer pl, List<BlockPos> faces, int[] distances, boolean rows) {
        List<BlockPos> sample = new ArrayList<>(faces);
        Collections.shuffle(sample, new Random(faces.size()));
        sample = sample.subList(0, Math.min(160, sample.size()));
        double inFrameCos = Math.cos(Math.toRadians(38)), steepSin = Math.sin(Math.toRadians(35));
        View best = null;
        int bestScore = -1, tried = 0;
        for (BlockPos f : sample) {
            if (tried >= 50) break;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (rows ? !wall(level, f, d) : !level.getBlockState(f.relative(d)).isAir()) continue;
                tried++;
                for (int dist : distances)
                    for (int up = 0; up <= 6; up += 3) {
                        Vec3 eye = Vec3.atCenterOf(f).add(d.getStepX() * dist, up + 0.1, d.getStepZ() * dist);
                        BlockPos eb = BlockPos.containing(eye);
                        if (!level.isLoaded(eb) || !level.getBlockState(eb).isAir() || !level.getBlockState(eb.below()).isAir()) continue;
                        List<Vec3> seenAt = new ArrayList<>();
                        for (BlockPos t : sample) {
                            Vec3 mid = Vec3.atCenterOf(t);
                            BlockHitResult hit = level.clip(new ClipContext(eye, mid, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, pl));
                            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(t)) seenAt.add(mid);
                        }
                        if (seenAt.size() < 4) continue;
                        Vec3 look = seenAt.stream().reduce(Vec3.ZERO, Vec3::add).scale(1.0 / seenAt.size());
                        Vec3 ahead = look.subtract(eye).normalize();
                        if (Math.abs(ahead.y) > steepSin) continue;
                        int inFrame = 0;
                        java.util.BitSet ys = new java.util.BitSet();
                        for (Vec3 p : seenAt)
                            if (p.subtract(eye).normalize().dot(ahead) > inFrameCos) {
                                inFrame++;
                                ys.set(Math.floorMod((int) Math.floor(p.y), 4096));
                            }
                        int score = rows ? inFrame + 3 * ys.cardinality() : inFrame;
                        // the best score wins; of two alike, the farther spot shows more round it
                        if (score > bestScore || (score == bestScore && eye.distanceTo(look) > best.eye.distanceTo(best.look))) {
                            best = new View(eye, look, inFrame, sample.size());
                            bestScore = score;
                        }
                    }
            }
        }
        return best;
    }

    /** Rock three blocks tall (the block, the one above and the one below) with air before it on that side. */
    private static boolean wall(ServerLevel level, BlockPos f, Direction d) {
        for (int dy = -1; dy <= 1; dy++) {
            BlockPos p = f.above(dy);
            if (level.getBlockState(p).isAir() || !level.getBlockState(p.relative(d)).isAir()) return false;
        }
        return true;
    }

    /** Puts the player's eyes at {@code eye}, looking at {@code at}. */
    private static void teleport(ServerLevel level, ServerPlayer pl, Vec3 eye, Vec3 at) {
        Vec3 to = at.subtract(eye);
        float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
        float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
        pl.teleportTo(level, eye.x, eye.y - pl.getEyeHeight(), eye.z, yaw, pitch);
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s).withStyle(ChatFormatting.GRAY), false);
    }
}
