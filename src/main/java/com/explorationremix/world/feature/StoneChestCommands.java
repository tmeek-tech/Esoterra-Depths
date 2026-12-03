package com.explorationremix.world.feature;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * /depths chests: the chests round you, wooden and stone (0.34.8; operators only). Reads loaded chunks only, so it never
 * makes a chunk.
 * <ul>
 *     <li>{@code /depths chests [radius]}: the chests in the loaded chunks within that many chunks (8 if not given), by
 *     kind (vanilla's chest, trapped chest, and each stone chest), the nearest of each with the loot it has yet to roll;
 *     how many wooden chests became each stone chest since the server started, and how many dungeons placed a mossy
 *     stone brick chest ({@link StoneChests})</li>
 *     <li>{@code /depths chests tp <kind> [n]}: stands you in front of the n-th nearest chest of that kind (its id, as
 *     {@code blackstone_chest} or {@code chest}; 1 if not given), facing it, for a picture</li>
 * </ul>
 */
public final class StoneChestCommands {
    private StoneChestCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("chests").executes(c -> report(c, 8))
                .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32)).executes(c -> report(c, IntegerArgumentType.getInteger(c, "radius"))))
                .then(Commands.literal("tp").then(Commands.argument("kind", StringArgumentType.word())
                        .executes(c -> tp(c, StringArgumentType.getString(c, "kind"), 1))
                        .then(Commands.argument("n", IntegerArgumentType.integer(1, 256))
                                .executes(c -> tp(c, StringArgumentType.getString(c, "kind"), IntegerArgumentType.getInteger(c, "n"))))));
    }

    /** The chests in the loaded chunks within radius chunks of at, by kind (the block's id path), nearest first. */
    static Map<String, List<BlockPos>> find(ServerLevel level, BlockPos at, int radius) {
        Map<String, List<BlockPos>> out = new TreeMap<>();
        int cx0 = at.getX() >> 4, cz0 = at.getZ() >> 4;
        for (int cx = cx0 - radius; cx <= cx0 + radius; cx++)
            for (int cz = cz0 - radius; cz <= cz0 + radius; cz++) {
                LevelChunk ch = level.getChunkSource().getChunkNow(cx, cz);
                if (ch == null) continue;
                for (BlockEntity be : ch.getBlockEntities().values())
                    if (be instanceof ChestBlockEntity)
                        out.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(be.getBlockState().getBlock()).getPath(), k -> new ArrayList<>())
                                .add(be.getBlockPos());
            }
        for (List<BlockPos> l : out.values()) l.sort(Comparator.comparingDouble(p -> p.distSqr(at)));
        return out;
    }

    private static int report(CommandContext<CommandSourceStack> c, int radius) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = BlockPos.containing(c.getSource().getPosition());
        Map<String, List<BlockPos>> found = find(level, at, radius);
        say(c, String.format(Locale.ROOT, "Chests in the loaded chunks within %d chunks of %s:%s", radius, at.toShortString(), found.isEmpty() ? " none" : ""));
        found.forEach((kind, l) -> {
            BlockPos n = l.get(0);
            BlockState s = level.getBlockState(n);
            String loot = level.getBlockEntity(n) instanceof ChestBlockEntity chest ? lootOf(chest) : "";
            say(c, String.format(Locale.ROOT, "  %s: %d; nearest %s (%.0f blocks)%s%s%s", kind, l.size(), n.toShortString(), Math.sqrt(n.distSqr(at)),
                    s.hasProperty(ChestBlock.TYPE) ? ", " + s.getValue(ChestBlock.TYPE).getSerializedName() : "",
                    s.hasProperty(ChestBlock.WATERLOGGED) && s.getValue(ChestBlock.WATERLOGGED) ? ", under water" : "", loot));
        });
        Map<String, Long> swapped = StoneChests.swapped();
        say(c, "  wooden chests made stone since the server started: " + (swapped.isEmpty() ? "none" : swapped));
        say(c, "  dungeons' chests placed as mossy stone brick chests since the server started: " + StoneChests.dungeonChests());
        return found.values().stream().mapToInt(List::size).sum();
    }

    /** The loot table a chest has yet to roll, as ", loot <table>", or "" when it has rolled it (or has none). */
    private static String lootOf(ChestBlockEntity chest) {
        String table = chest.saveWithoutMetadata().getString("LootTable");
        return table.isEmpty() ? "" : ", loot " + table;
    }

    private static int tp(CommandContext<CommandSourceStack> c, String kind, int n) {
        ServerPlayer player = c.getSource().getPlayer();
        if (player == null) {
            c.getSource().sendFailure(Component.literal("Only a player can be stood in front of a chest."));
            return 0;
        }
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = player.blockPosition();
        List<BlockPos> l = find(level, at, 32).get(kind);
        if (l == null || l.size() < n) {
            c.getSource().sendFailure(Component.literal("Only " + (l == null ? 0 : l.size()) + " " + kind + " in the loaded chunks within 32 chunks."));
            return 0;
        }
        BlockPos chest = l.get(n - 1);
        BlockState s = level.getBlockState(chest);
        Direction front = s.hasProperty(ChestBlock.FACING) ? s.getValue(ChestBlock.FACING) : Direction.NORTH;
        // a double chest's middle is half a block toward its other half
        double mx = chest.getX() + 0.5, mz = chest.getZ() + 0.5;
        if (s.hasProperty(ChestBlock.TYPE) && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            Direction toOther = ChestBlock.getConnectedDirection(s);
            mx += toOther.getStepX() * 0.5;
            mz += toOther.getStepZ() * 0.5;
        }
        // the first open spot in front of it, then to either side, then behind: two blocks of room to stand in
        List<Direction> order = List.of(front, front.getClockWise(), front.getCounterClockWise(), front.getOpposite());
        for (Direction d : order)
            for (int dist = 3; dist >= 2; dist--)
                for (int up = 0; up <= 1; up++) {
                    BlockPos feet = BlockPos.containing(mx + d.getStepX() * dist, chest.getY() + up, mz + d.getStepZ() * dist);
                    if (!room(level, feet)) continue;
                    double ex = mx + d.getStepX() * dist, ez = mz + d.getStepZ() * dist, ey = feet.getY();
                    double dx = mx - ex, dz = mz - ez, dy = chest.getY() + 0.45 - (ey + player.getEyeHeight());
                    float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90.0F;
                    float pitch = (float) -(Mth.atan2(dy, Math.sqrt(dx * dx + dz * dz)) * Mth.RAD_TO_DEG);
                    player.teleportTo(level, ex, ey, ez, yaw, pitch);
                    say(c, String.format(Locale.ROOT, "Standing %d blocks %s of the %s at %s", dist, d.getName(), kind, chest.toShortString()));
                    return 1;
                }
        c.getSource().sendFailure(Component.literal("No room to stand round the " + kind + " at " + chest.toShortString() + "."));
        return 0;
    }

    /** Whether a player fits with their feet at p: nothing to collide with there or above. */
    private static boolean room(ServerLevel level, BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
    }
}
