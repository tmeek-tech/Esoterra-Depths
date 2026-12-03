package com.explorationremix.world.nether;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Predicate;

/**
 * /remix nether: the Nether's quartz veins and nether gravel (0.34.6; operators only). Reads loaded chunks only, so it
 * never makes a chunk. The veins were the mod's from 0.33.3 to 0.36.1 (crimsite with vanilla's nether quartz ore in it)
 * and are Progression Remix's since 0.36.2 (crimsite with its crimsite nether quartz ore, and a fringe of vanilla's quartz
 * ore round them): this finds both, counting their quartz as quartz ore of any mod ({@code forge:ores/quartz}).
 * <ul>
 *     <li>{@code /remix nether [radius]}: the vein blocks in the loaded Nether chunks within that many chunks (6 if not
 *     given), any of Create's band stones there (none in chunks made since 0.33.9 took the bands out), the nether gravel,
 *     any gravel left there and Terrain Slabs' gravel slabs (none in new chunks), and what the gravel passes did since
 *     the game started</li>
 *     <li>{@code /remix nether tp veins [n]}: takes you to a spot in the open looking at the stretch of quartz vein
 *     within 8 chunks that shows the n-th most (1 if not given)</li>
 *     <li>{@code /remix nether tp gravel [n]}: the same for the stretches of nether gravel (a beach, a patch, a blob in a
 *     wall)</li>
 * </ul>
 */
public final class NetherCommands {
    /** Quartz ore of any mod: vanilla's nether quartz ore and Progression Remix's crimsite nether quartz ore. */
    private static final TagKey<Block> QUARTZ_ORES = BlockTags.create(new ResourceLocation("forge", "ores/quartz"));

    private NetherCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("nether").executes(c -> report(c, 6))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32)).executes(c -> report(c, IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("tp")
                        .then(Commands.literal("veins").executes(c -> tpVeins(c, 1))
                                .then(Commands.argument("n", IntegerArgumentType.integer(1, 64)).executes(c -> tpVeins(c, IntegerArgumentType.getInteger(c, "n")))))
                        .then(Commands.literal("gravel").executes(c -> tpGravel(c, 1))
                                .then(Commands.argument("n", IntegerArgumentType.integer(1, 64)).executes(c -> tpGravel(c, IntegerArgumentType.getInteger(c, "n"))))));
    }

    private static ServerLevel nether(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        if (level.dimension() != Level.NETHER) {
            c.getSource().sendFailure(Component.literal("Run it in the Nether (execute in minecraft:the_nether run remix nether ...)."));
            return null;
        }
        return level;
    }

    private static BlockState crimsite() {
        Block b = create("crimsite");
        return b == null ? null : b.defaultBlockState();
    }

    /** A block of Create's by its id, or null without Create. */
    private static Block create(String id) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", id));
        return b == null || b == Blocks.AIR ? null : b;
    }

    private static int report(CommandContext<CommandSourceStack> c, int radius) {
        ServerLevel level = nether(c);
        if (level == null) return 0;
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        BlockState crim = crimsite();
        Block scoria = create("scoria"), scorchia = create("scorchia");
        BlockState red = com.explorationremix.registry.ERBlocks.NETHER_GRAVEL.get().defaultBlockState();
        // Terrain Slabs' grey gravel slab, which should lie nowhere in the Nether's biomes (air without the mod: never counted)
        Block gravelSlab = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("terrain_slabs", "gravel_slab"));
        if (gravelSlab == Blocks.AIR) gravelSlab = null;
        // 0.36.1: the nether gravel slab, and how many of those bear Terrain Slabs' mark of a slab its generation laid
        Block redSlab = com.explorationremix.registry.ERBlocks.NETHER_GRAVEL_SLAB.get();
        net.minecraft.world.level.block.state.properties.BooleanProperty laid = TerrainSlabsCompat.laidMark(redSlab);
        int chunks = 0, crimsite = 0, quartz = 0, bandStone = 0, netherGravel = 0, gravel = 0, gravelSlabs = 0, redSlabs = 0, laidSlabs = 0;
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
                                if (s.is(QUARTZ_ORES)) quartz++;
                                else if (crim != null && s == crim) crimsite++;
                                else if (s == red) netherGravel++;
                                else if (s.is(Blocks.GRAVEL)) gravel++;
                                else if (gravelSlab != null && s.is(gravelSlab)) gravelSlabs++;
                                else if (s.is(redSlab)) {
                                    redSlabs++;
                                    if (laid != null && s.getValue(laid)) laidSlabs++;
                                }
                                else if ((scoria != null && s.is(scoria)) || (scorchia != null && s.is(scorchia))) bandStone++;
                            }
                }
            }
        say(c, String.format(Locale.ROOT, "Nether rock in %d loaded chunks within %d of %s: crimsite %d, quartz ore %d; "
                + "Create's band stones (scoria, scorchia) %d", chunks, radius, at.toShortString(), crimsite, quartz, bandStone));
        say(c, String.format(Locale.ROOT, "Nether gravel %d, nether gravel slabs %d%s, gravel %d%s (%s)", netherGravel, redSlabs,
                laid == null ? " (Terrain Slabs lays none)" : " (" + laidSlabs + " laid)", gravel,
                gravelSlab == null ? "" : ", Terrain Slabs' gravel slabs " + gravelSlabs,
                NetherGravel.on() ? "the gravel passes are on" : "nether.gravel is off: new ground keeps vanilla's gravel"));
        say(c, String.format(Locale.ROOT, "Since the game started: %d chunks' surfaces had %d gravel swapped, %d gravel ores laid nether gravel, "
                        + "other features' and structures' gravel %d, Terrain Slabs' slabs set right %d",
                NetherGravel.CHUNKS.get(), NetherGravel.SURFACE.get(), NetherGravel.ORES.get(), NetherGravel.FEATURES.get(), NetherGravel.SLABS.get()));
        return chunks;
    }

    private static int tpVeins(CommandContext<CommandSourceStack> c, int n) {
        BlockState crim = crimsite();
        return tpStretch(c, n, s -> s.is(QUARTZ_ORES) || (crim != null && s == crim), s -> s.is(QUARTZ_ORES),
                "quartz vein", "quartz", 25);
    }

    /** 0.34.6: before a stretch of nether gravel: a beach by the lava sea, a patch, or a blob showing in a wall. */
    private static int tpGravel(CommandContext<CommandSourceStack> c, int n) {
        BlockState red = com.explorationremix.registry.ERBlocks.NETHER_GRAVEL.get().defaultBlockState();
        return tpStretch(c, n, s -> s == red, s -> false, "nether gravel", null, 12);
    }

    /**
     * Takes the player to a spot in the open looking at the n-th stretch (by faces showing) of blocks matching
     * {@code of} within 8 chunks; {@code counted}, if named, is the part of them the reply counts.
     */
    private static int tpStretch(CommandContext<CommandSourceStack> c, int n, Predicate<BlockState> of, Predicate<BlockState> counted,
                                 String what, String countedName, int fewest) {
        ServerLevel level = nether(c);
        if (level == null || !(c.getSource().getEntity() instanceof ServerPlayer pl)) {
            if (level != null) c.getSource().sendFailure(Component.literal("Only a player can be taken to look at it."));
            return 0;
        }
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
                                if (!of.test(s)) continue;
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
        stretches.removeIf(s -> s.size() < fewest);
        // the stretches that show most first
        stretches.sort(Comparator.comparingInt(s -> -s.size()));
        if (stretches.size() < n) {
            c.getSource().sendFailure(Component.literal("Only " + stretches.size() + " stretches of " + what + " show in the loaded ground within 8 chunks of you."));
            return 0;
        }
        // the n-th, or the next after it that a spot in the open sees
        for (int i = n - 1; i < stretches.size(); i++) {
            List<BlockPos> s = stretches.get(i);
            View v = view(level, pl, s, new int[]{7, 10, 14, 18});
            if (v == null) continue;
            teleport(level, pl, v.eye, v.look);
            int part = (int) s.stream().filter(p -> counted.test(level.getBlockState(p))).count();
            say(c, String.format(Locale.ROOT, "%s at %s (%d faces showing%s), seen from %.1f %.1f %.1f: %d of %d sampled faces in sight",
                    what.substring(0, 1).toUpperCase(Locale.ROOT) + what.substring(1), s.get(0).toShortString(), s.size(),
                    countedName == null ? "" : ", " + part + " of them " + countedName, v.eye.x, v.eye.y, v.eye.z, v.score, v.sampled));
            return 1;
        }
        c.getSource().sendFailure(Component.literal("No spot in the open sees that stretch of " + what + ", or any after it."));
        return 0;
    }

    /** A block with open air (not lava) on one of its faces. */
    private static boolean open(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) if (level.getBlockState(p.relative(d)).isAir()) return true;
        return false;
    }

    private record View(Vec3 eye, Vec3 look, int score, int sampled) {}

    /**
     * The spot in open air that sees most of the faces: tried out level with each sampled face, off its open side at the
     * given distances and a few blocks up, scored by how many sampled faces a straight look reaches inside the picture's
     * frame (lava and rock block a look), looking at the middle of those it sees, never steeper than 35 degrees up or
     * down.
     */
    private static View view(ServerLevel level, ServerPlayer pl, List<BlockPos> faces, int[] distances) {
        List<BlockPos> sample = new ArrayList<>(faces);
        Collections.shuffle(sample, new Random(faces.size()));
        sample = sample.subList(0, Math.min(160, sample.size()));
        double inFrameCos = Math.cos(Math.toRadians(38)), steepSin = Math.sin(Math.toRadians(35));
        View best = null;
        int tried = 0;
        for (BlockPos f : sample) {
            if (tried >= 50) break;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!level.getBlockState(f.relative(d)).isAir()) continue;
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
                        for (Vec3 p : seenAt) if (p.subtract(eye).normalize().dot(ahead) > inFrameCos) inFrame++;
                        // most in frame wins; of two alike, the farther spot shows more round it
                        if (best == null || inFrame > best.score || (inFrame == best.score && eye.distanceTo(look) > best.eye.distanceTo(best.look)))
                            best = new View(eye, look, inFrame, sample.size());
                    }
            }
        }
        return best;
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
