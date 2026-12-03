package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Terrain;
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
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.Tags;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * /depths gold: where gold lies above the first band (0.28.7; operators only). Reads loaded chunks only, so it never
 * makes a chunk.
 * <ul>
 *     <li>{@code /depths gold [radius]}: the gold in the loaded chunks within that many chunks (8 if not given), and how
 *     many of them are badlands: Native Gold (vanilla's gold ores; how many, in how many chunks, its rows, the nearest),
 *     Esoterra: Core's gold quartz above the first band (none in ground made since 0.28.7; how much of it under
 *     badlands) and under it; and what the two passes did since the game started</li>
 *     <li>{@code /depths gold tp [n]}: takes you to look at the n-th nearest cluster of Native Gold showing in a wall
 *     (1 if not given), within reach, so the block under the cross is one of its ores</li>
 * </ul>
 */
public final class GoldCommands {
    private GoldCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("gold").executes(c -> report(c, 8))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32)).executes(c -> report(c, IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("tp").executes(c -> tp(c, 1))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 64)).executes(c -> tp(c, IntegerArgumentType.getInteger(c, "n")))));
    }

    /** Gold blocks found in loaded chunks. */
    private static final class Census {
        int chunks, badlands, nativeOres, nativeChunks, quartzUp, quartzUpBadlands, quartzDown, nativeLo = Integer.MAX_VALUE, nativeHi = Integer.MIN_VALUE;
        final List<BlockPos> natives = new ArrayList<>();
    }

    private static Census census(ServerLevel level, BlockPos at, int radius, int lowest) {
        Census k = new Census();
        SurfaceOracle oracle = DeepWorld.oracle();
        int cx0 = at.getX() >> 4, cz0 = at.getZ() >> 4;
        for (int cx = cx0 - radius; cx <= cx0 + radius; cx++)
            for (int cz = cz0 - radius; cz <= cz0 + radius; cz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                k.chunks++;
                // a badlands chunk as Native Gold reads it: badlands over the chunk's middle
                boolean badlands = oracle != null && oracle.biome((cx << 4) + 8, (cz << 4) + 8).is(BiomeTags.IS_BADLANDS);
                if (badlands) k.badlands++;
                int before = k.nativeOres;
                LevelChunkSection[] secs = ch.getSections();
                for (int si = 0; si < secs.length; si++) {
                    LevelChunkSection sec = secs[si];
                    if (sec == null || sec.hasOnlyAir() || !sec.maybeHas(s -> s.is(Tags.Blocks.ORES_GOLD))) continue;
                    int y0 = ch.getSectionYFromSectionIndex(si) << 4;
                    for (int y = 0; y < 16; y++)
                        for (int x = 0; x < 16; x++)
                            for (int z = 0; z < 16; z++) {
                                BlockState s = sec.getBlockState(x, y, z);
                                if (!s.is(Tags.Blocks.ORES_GOLD)) continue;
                                int wy = y0 + y;
                                if (NativeGoldFeature.nativeGold(s)) {
                                    k.nativeOres++;
                                    k.nativeLo = Math.min(k.nativeLo, wy);
                                    k.nativeHi = Math.max(k.nativeHi, wy);
                                    k.natives.add(new BlockPos((cx << 4) + x, wy, (cz << 4) + z));
                                } else if (wy >= lowest) {
                                    k.quartzUp++;
                                    if (badlands) k.quartzUpBadlands++;
                                } else k.quartzDown++;
                            }
                }
                if (k.nativeOres > before) k.nativeChunks++;
            }
        k.natives.sort(Comparator.comparingDouble(p -> p.distSqr(at)));
        return k;
    }

    private static int report(CommandContext<CommandSourceStack> c, int radius) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) {
            c.getSource().sendFailure(Component.literal("The deep world is not installed in this world (see the server log)."));
            return 0;
        }
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        int lowest = UpperNoGoldQuartzFeature.lowest(t);
        Census k = census(level, at, radius, lowest);
        say(c, String.format(Locale.ROOT, "Gold in %d loaded chunks within %d of %s (%d of them badlands):", k.chunks, radius, at.toShortString(),
                k.badlands));
        if (k.nativeOres == 0) say(c, "  Native Gold: none");
        else {
            BlockPos n = k.natives.get(0);
            say(c, String.format(Locale.ROOT, "  Native Gold: %d ores in %d chunks, y %d to %d; nearest %s (%.0f blocks)", k.nativeOres,
                    k.nativeChunks, k.nativeLo, k.nativeHi, n.toShortString(), Math.sqrt(n.distSqr(at))));
        }
        say(c, String.format(Locale.ROOT, "  gold quartz from the first band's bottom (y %d) up: %d (%d under badlands); under it: %d", lowest,
                k.quartzUp, k.quartzUpBadlands, k.quartzDown));
        say(c, String.format(Locale.ROOT, "Since the game started: %d badlands chunks looked at, %d clusters of Native Gold (%d ores); "
                        + "%d chunks passed over, %d gold quartz set back to rock above the first band",
                NativeGoldFeature.CHUNKS.get(), NativeGoldFeature.CLUSTERS.get(), NativeGoldFeature.ORES.get(),
                UpperNoGoldQuartzFeature.CHUNKS.get(), UpperNoGoldQuartzFeature.CLEARED.get()));
        return k.nativeOres;
    }

    private static int tp(CommandContext<CommandSourceStack> c, int n) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) {
            c.getSource().sendFailure(Component.literal("The deep world is not installed in this world (see the server log)."));
            return 0;
        }
        if (!(c.getSource().getEntity() instanceof ServerPlayer pl)) {
            c.getSource().sendFailure(Component.literal("Only a player can be taken to look at it."));
            return 0;
        }
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = pl.blockPosition();
        Census k = census(level, at, 12, UpperNoGoldQuartzFeature.lowest(t));
        // one ore per cluster: the nearest showing ore of each that a spot in reach sees, clusters apart by more than 6 blocks
        List<BlockPos> clusters = new ArrayList<>();
        int seen = 0;
        for (BlockPos p : k.natives) {
            if (!showing(level, p) || clusters.stream().anyMatch(q -> q.distSqr(p) <= 36)) continue;
            Vec3 eye = view(level, pl, p);
            if (eye == null) continue;   // under water, or in a crack too tight to stand in: the next one
            clusters.add(p);
            if (++seen < n) continue;
            teleport(level, pl, eye, Vec3.atCenterOf(p));
            say(c, String.format(Locale.ROOT, "Native Gold at %s, seen from %.1f %.1f %.1f (%d ores within 12 chunks).", p.toShortString(),
                    eye.x, eye.y, eye.z, k.nativeOres));
            return 1;
        }
        c.getSource().sendFailure(Component.literal("Only " + seen + " clusters of Native Gold can be seen from open air in the loaded chunks within 12 of you."));
        return 0;
    }

    /** An ore with open space on one of its faces. */
    private static boolean showing(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) if (NativeGoldFeature.open(level.getBlockState(p.relative(d)))) return true;
        return false;
    }

    /**
     * Where a player's eyes could see the ore straight from 2 to 4 blocks off (the first block the look meets is the
     * ore), standing in open air nearest 3 blocks away and level with it where it can; null where nothing in reach does.
     */
    private static Vec3 view(ServerLevel level, ServerPlayer pl, BlockPos ore) {
        Vec3 mid = Vec3.atCenterOf(ore);
        Vec3 best = null;
        double bestScore = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++)
            for (int dy = -3; dy <= 3; dy++)
                for (int dz = -4; dz <= 4; dz++) {
                    BlockPos feet = ore.offset(dx, dy, dz);
                    if (!level.getBlockState(feet).isAir() || !level.getBlockState(feet.above()).isAir()) continue;
                    Vec3 eye = new Vec3(feet.getX() + 0.5, feet.getY() + pl.getEyeHeight(), feet.getZ() + 0.5);
                    double d = eye.distanceTo(mid);
                    if (d < 2.0 || d > 4.2) continue;
                    BlockHitResult hit = level.clip(new ClipContext(eye, mid, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, pl));
                    if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(ore)) continue;
                    // nearest 3 blocks, and level rather than steep
                    double score = Math.abs(d - 3.0) + 0.15 * Math.abs(dy);
                    if (score < bestScore) { bestScore = score; best = eye; }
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
