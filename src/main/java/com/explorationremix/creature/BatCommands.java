package com.explorationremix.creature;

import com.explorationremix.creature.bat.BatRules;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.feature.CaveBatsFeature;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * /remix bats: looking after the Cave Bats while testing (operators only).
 * <ul>
 *     <li>{@code /remix bats spawn [count]}: a colony (kept for good) hanging at home from the ceiling over where you
 *     look (count 1 to 64; without one, 20 to 40 as the world's are)</li>
 *     <li>{@code /remix bats list [radius]}: the colonies round you, nearest first, and what each is doing</li>
 *     <li>{@code /remix bats startle}: the nearest colony is startled by you, as if you had walked up under it</li>
 *     <li>{@code /remix bats scatter}: the nearest colony bursts away from you, as if struck</li>
 *     <li>{@code /remix bats land}: the nearest colony hangs at once from the best ceiling within a few blocks</li>
 *     <li>{@code /remix bats home}: the nearest colony away from home flies home now, whatever is near its home</li>
 *     <li>{@code /remix bats homes}: the colonies set down with the world since the game started (and how many gave way
 *     to a colony near them), those loaded now, the spawner's in caves made before, and the lone bats kept out of the
 *     Upper Caves ({@link LoneBats})</li>
 *     <li>{@code /remix bats view [distance]}: takes you into the air about that far from the colony that went up last
 *     (in the last half minute) or else the nearest (8 if not given), a little under it with a clear view of it, facing
 *     it</li>
 *     <li>{@code /remix bats lizard [distance] [hunt]}: sets a Mossback down on open floor about that far from the
 *     floor under the nearest colony (24 if not given; in its sight where there is such floor) and has it walk there,
 *     roaming (or hunting: running), to see the colony go up at it</li>
 *     <li>{@code /remix bats watch [ticks]}: every colony writes what it does to the server log ([bats] lines) for a
 *     while (0 stops it)</li>
 *     <li>{@code /remix bats density [radius] [samples]}: how many colonies a player would have round them: at random
 *     spots a player could stand on in the Upper Caves round you (in loaded chunks), the colonies within 32 and 64
 *     blocks of each and those in sight</li>
 * </ul>
 */
public final class BatCommands {
    private BatCommands() {}

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("bats")
                .then(Commands.literal("spawn").executes(c -> spawn(c, -1))
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, BatColony.MAX_COUNT))
                                .executes(c -> spawn(c, IntegerArgumentType.getInteger(c, "count")))))
                .then(Commands.literal("list").executes(c -> list(c, 64))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 512)).executes(c -> list(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("startle").executes(BatCommands::startle))
                .then(Commands.literal("scatter").executes(BatCommands::scatter))
                .then(Commands.literal("land").executes(BatCommands::land))
                .then(Commands.literal("home").executes(BatCommands::home))
                .then(Commands.literal("homes").executes(BatCommands::homes))
                .then(Commands.literal("view").executes(c -> view(c, 8))
                        .then(Commands.argument("distance", IntegerArgumentType.integer(3, 40))
                                .executes(c -> view(c, IntegerArgumentType.getInteger(c, "distance")))))
                .then(Commands.literal("lizard").executes(c -> lizard(c, 24, false))
                        .then(Commands.argument("distance", IntegerArgumentType.integer(4, 64))
                                .executes(c -> lizard(c, IntegerArgumentType.getInteger(c, "distance"), false))
                                .then(Commands.literal("hunt").executes(c -> lizard(c, IntegerArgumentType.getInteger(c, "distance"), true)))))
                .then(Commands.literal("watch").executes(c -> watch(c, 6000))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0, 72000))
                                .executes(c -> watch(c, IntegerArgumentType.getInteger(c, "ticks")))))
                .then(Commands.literal("density").executes(c -> density(c, 160, 600))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(32, 1024))
                                .executes(c -> density(c, IntegerArgumentType.getInteger(c, "radius"), 600))
                                .then(Commands.argument("samples", IntegerArgumentType.integer(10, 20000))
                                        .executes(c -> density(c, IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "samples"))))));
    }

    private static int spawn(CommandContext<CommandSourceStack> c, int count) {
        ServerLevel level = c.getSource().getLevel();
        BlockPos anchor = ceilingAhead(c.getSource());
        if (anchor == null) {
            c.getSource().sendFailure(Component.literal("No ceiling to hang from over where you look (within 16 blocks up)."));
            return 0;
        }
        int n = count > 0 ? count : BatRules.colonySize(level.random.nextDouble());
        BatColony b = BatColony.spawn(level, anchor, n, true);
        if (b == null) {
            c.getSource().sendFailure(Component.literal("The colony would not hang there."));
            return 0;
        }
        say(c, String.format(Locale.ROOT, "A colony of %d bats hangs at home at %s (drop %d, %d faces of ceiling round it).", b.count(),
                anchor.toShortString(), BatColony.drop(level, anchor, 32), BatColony.ceilingPatch(level, anchor)));
        return 1;
    }

    /** The open block under the ceiling over where the source looks: the block it looks at, then up to the rock. */
    @Nullable
    private static BlockPos ceilingAhead(CommandSourceStack src) {
        Entity e = src.getEntity();
        ServerLevel level = src.getLevel();
        BlockPos start;
        if (e != null) {
            Vec3 eye = e.getEyePosition();
            BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(e.getLookAngle().scale(64.0)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
            if (hit.getType() == HitResult.Type.MISS) return null;
            start = hit.getBlockPos().relative(hit.getDirection());
        } else {
            start = BlockPos.containing(src.getPosition());
        }
        BlockPos.MutableBlockPos q = start.mutable();
        for (int i = 0; i < 16; i++) {
            if (!BatColony.open(level, q)) return null;
            if (BatColony.ceiling(level, q)) return q.immutable();
            q.move(Direction.UP);
        }
        return null;
    }

    private static List<BatColony> near(CommandContext<CommandSourceStack> c, double radius) {
        Vec3 o = c.getSource().getPosition();
        List<BatColony> out = new ArrayList<>(c.getSource().getLevel().getEntitiesOfClass(BatColony.class, new AABB(o, o).inflate(radius), Entity::isAlive));
        out.sort(Comparator.comparingDouble(b -> b.centre().distanceToSqr(o)));
        return out;
    }

    @Nullable
    private static BatColony nearest(CommandContext<CommandSourceStack> c) {
        List<BatColony> l = near(c, 96);
        if (l.isEmpty()) c.getSource().sendFailure(Component.literal("No Cave Bats within 96 blocks."));
        return l.isEmpty() ? null : l.get(0);
    }

    private static int list(CommandContext<CommandSourceStack> c, int radius) {
        Vec3 o = c.getSource().getPosition();
        List<BatColony> l = near(c, radius);
        say(c, l.size() + " colonies within " + radius + " blocks.");
        for (BatColony b : l.subList(0, Math.min(12, l.size())))
            say(c, String.format(Locale.ROOT, "%.0f blocks off: %s", Math.sqrt(b.centre().distanceToSqr(o)), b.describe()));
        return l.size();
    }

    private static int startle(CommandContext<CommandSourceStack> c) {
        BatColony b = nearest(c);
        Entity e = c.getSource().getEntity();
        if (b == null || e == null) return 0;
        b.startle(e);
        say(c, "Startled: " + b.describe());
        return 1;
    }

    private static int scatter(CommandContext<CommandSourceStack> c) {
        BatColony b = nearest(c);
        if (b == null) return 0;
        Entity e = c.getSource().getEntity();
        b.scatter(e != null ? e.getEyePosition() : c.getSource().getPosition(), e);
        say(c, "Struck: " + b.describe());
        return 1;
    }

    private static int land(CommandContext<CommandSourceStack> c) {
        BatColony b = nearest(c);
        if (b == null) return 0;
        if (!b.landNow(false)) {
            c.getSource().sendFailure(Component.literal("No ceiling to hang from near it."));
            return 0;
        }
        say(c, "Hung up: " + b.describe());
        return 1;
    }

    private static int home(CommandContext<CommandSourceStack> c) {
        BatColony b = nearest(c);
        if (b == null) return 0;
        if (!b.flyHome()) {
            c.getSource().sendFailure(Component.literal("It is at home (or has none)."));
            return 0;
        }
        say(c, "Off home: " + b.describe());
        return 1;
    }

    /** /remix bats view follows a colony that went up within this many ticks. */
    private static final long FOLLOW = 600L;

    /**
     * Takes the player into the air about {@code distance} from the nearest colony (or the one that went up last),
     * facing it, where nothing at all stands between: no rock, and no vines, leaves or water either.
     */
    private static int view(CommandContext<CommandSourceStack> c, int distance) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer pl = c.getSource().getPlayerOrException();
        BatColony b = nearest(c);
        if (b == null) return 0;
        // the one that went up last (in the last half minute), if any: the colony a test is following
        long now = c.getSource().getLevel().getGameTime();
        for (BatColony o : near(c, 96))
            if (now - o.wentUp() < FOLLOW && (b.wentUp() < o.wentUp() || now - b.wentUp() >= FOLLOW)) b = o;
        ServerLevel level = c.getSource().getLevel();
        Vec3 at = b.landed() ? BatColony.roostPoint(b.anchor()) : b.centre();
        for (int ring = 0; ring < 5; ring++)
            for (int dy : new int[]{-3, -4, -2, -5, -1, -6, 0, -7, 1})
                for (int k = 0; k < 24; k++) {
                    double a = Math.toRadians(15 * k + ring * 7), r = distance + ring * 1.5;
                    Vec3 eye = new Vec3(at.x + Math.cos(a) * r, at.y + dy, at.z + Math.sin(a) * r);
                    BlockPos e = BlockPos.containing(eye);
                    if (!level.isLoaded(e) || !level.getBlockState(e).isAir() || !BatColony.open(level, e.below())) continue;
                    // OUTLINE: hanging vines and leaves have no collision but hide the colony all the same
                    if (level.clip(new ClipContext(eye, at, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, pl)).getType() != HitResult.Type.MISS) continue;
                    Vec3 to = at.subtract(eye);
                    float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
                    float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
                    pl.teleportTo(level, eye.x, eye.y - pl.getEyeHeight(), eye.z, yaw, pitch);
                    say(c, String.format(Locale.ROOT, "Watching the colony at %s from %.1f %.1f %.1f (%.1f blocks off)", b.anchor().toShortString(),
                            eye.x, eye.y, eye.z, eye.distanceTo(at)));
                    return 1;
                }
        c.getSource().sendFailure(Component.literal("No open air with a clear view of it near " + distance + " blocks off."));
        return 0;
    }

    /**
     * Sets a Mossback down on open floor about {@code distance} from the floor under the nearest colony (in sight of the
     * colony where it can) and has it walk to that floor, roaming or hunting.
     */
    private static int lizard(CommandContext<CommandSourceStack> c, int distance, boolean hunt) {
        BatColony b = nearest(c);
        if (b == null) return 0;
        ServerLevel level = c.getSource().getLevel();
        Vec3 at = b.landed() ? BatColony.roostPoint(b.anchor()) : b.centre();
        BlockPos under = null;
        for (BlockPos.MutableBlockPos q = BlockPos.containing(at).mutable(); q.getY() > at.y - 40; q.move(Direction.DOWN))
            if (standable(level, q)) { under = q.immutable(); break; }
        if (under == null) { c.getSource().sendFailure(Component.literal("No floor under the colony within 40 blocks.")); return 0; }
        for (int pass = 0; pass < 2; pass++)
            for (int ring = 0; ring < 6; ring++)
                for (int k = 0; k < 24; k++) {
                    double a = Math.toRadians(15 * k), r = distance + ring * 2;
                    int x = under.getX() + (int) Math.round(Math.cos(a) * r), z = under.getZ() + (int) Math.round(Math.sin(a) * r);
                    if (!level.hasChunksAt(x - 2, z - 2, x + 2, z + 2)) continue;
                    for (int dy = -8; dy <= 8; dy++) {
                        BlockPos f = new BlockPos(x, under.getY() + dy, z);
                        if (!standable(level, f)) continue;
                        Vec3 from = new Vec3(x + 0.5, f.getY(), z + 0.5);
                        if (pass == 0 && level.clip(new ClipContext(from.add(0.0, 0.8, 0.0), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                                b)).getType() != HitResult.Type.MISS) continue;
                        MossbackEntity m = com.explorationremix.registry.EREntities.MOSSBACK.get().create(level);
                        if (m == null) return 0;
                        Vec3 to = Vec3.atBottomCenterOf(under);
                        Vec3 d = to.subtract(from);
                        m.moveTo(from.x, from.y, from.z, (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0), 0.0F);
                        m.finalizeSpawn(level, level.getCurrentDifficultyAt(f), net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
                        level.addFreshEntity(m);
                        m.replay(to, hunt, 1200);
                        say(c, String.format(Locale.ROOT, "Mossback #%d set down at %s, %.1f blocks from the colony at %s%s, %s to the floor under it at %s",
                                m.getId(), f.toShortString(), from.distanceTo(at), b.anchor().toShortString(), pass == 0 ? " (in its sight)" : " (out of its sight)",
                                hunt ? "hunting" : "roaming", under.toShortString()));
                        return 1;
                    }
                }
        c.getSource().sendFailure(Component.literal("No open floor near " + distance + " blocks from the floor under it."));
        return 0;
    }

    /** Open feet and head over a sturdy floor, no water or lava. */
    private static boolean standable(ServerLevel level, BlockPos f) {
        return level.getBlockState(f.below()).isFaceSturdy(level, f.below(), Direction.UP)
                && level.getBlockState(f).getCollisionShape(level, f).isEmpty()
                && level.getBlockState(f.above()).getCollisionShape(level, f.above()).isEmpty()
                && level.getFluidState(f).isEmpty();
    }

    /** Every colony writes what it does ([bats] lines: startles, flights, roosts, homecomings) to the server log for a while. */
    private static int watch(CommandContext<CommandSourceStack> c, int ticks) {
        long now = c.getSource().getLevel().getGameTime();
        BatColony.watchUntil = ticks == 0 ? -1L : now + ticks;
        say(c, ticks == 0 ? "Stopped watching the Cave Bats" : "Watching every colony for " + ticks + " ticks ([bats] lines in the server log)");
        return 1;
    }

    private static int homes(CommandContext<CommandSourceStack> c) {
        ServerLevel level = c.getSource().getLevel();
        int loaded = 0, kept = 0, hanging = 0, atHome = 0, resting = 0;
        for (Entity e : level.getAllEntities()) {
            if (!(e instanceof BatColony b) || !b.isAlive()) continue;
            loaded++;
            if (b.kept()) kept++;
            if (b.landed()) hanging++;
            if (b.atHome()) atHome++;
            if (b.resting()) resting++;
        }
        long chunks = CaveBatsFeature.CHUNKS.get(), sites = CaveBatsFeature.SITES.get(), placed = CaveBatsFeature.PLACED.get();
        say(c, String.format(Locale.ROOT, "Chunks made since the game started: %d; %d rolled low enough to look and had a site; %d colonies set down (%.3f a chunk); %d sites too near a den; %d gave way to a colony near.",
                chunks, sites, placed, chunks == 0 ? 0.0 : placed / (double) chunks, CaveBatsFeature.NEAR_DEN.get(), BatColony.GAVE_WAY.get()));
        say(c, String.format(Locale.ROOT, "Loaded now: %d colonies, %d kept for good, %d hanging (%d at home), %d resting (no player within %d blocks).",
                loaded, kept, hanging, atHome, resting, (int) BatColony.REST_RANGE));
        say(c, String.format(Locale.ROOT, "Spawner in caves made before: %d looks round a player with none near, %d rolls came up, %d colonies came.",
                BatSpawner.LOOKS, BatSpawner.ROLLS, BatSpawner.IN));
        say(c, String.format(Locale.ROOT, "Lone bats in the Upper Caves: %d places looked at for one, %d of them dark enough (kept out), %d from before gone as they loaded.",
                LoneBats.LOOKED, LoneBats.KEPT_OUT, LoneBats.CLEARED));
        return loaded;
    }

    /**
     * How many colonies a player would find round them: at up to {@code samples} random spots a player could stand on
     * (open feet and head, a floor under them) in the Upper Caves within {@code radius} blocks (in loaded chunks), the
     * colonies within 32 and 64 blocks, and those within 64 in clear sight.
     */
    private static int density(CommandContext<CommandSourceStack> c, int radius, int samples) {
        ServerLevel level = c.getSource().getLevel();
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        int floor = t != null ? t.shape.packFloor + 2 : -62;
        Vec3 o = c.getSource().getPosition();
        var r = level.random;
        int got = 0;
        int[] near = new int[samples], far = new int[samples], seen = new int[samples];
        for (int i = 0; i < samples * 40 && got < samples; i++) {
            int x = Mth.floor(o.x + (r.nextDouble() * 2.0 - 1.0) * radius), z = Mth.floor(o.z + (r.nextDouble() * 2.0 - 1.0) * radius);
            if (!level.hasChunksAt(x - 64, z - 64, x + 64, z + 64)) continue;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 8;
            if (top <= floor) continue;
            BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos(x, floor + r.nextInt(top - floor), z);
            BlockPos stand = null;
            for (int k = 0; k < 24 && q.getY() > floor; k++, q.move(Direction.DOWN)) {
                if (BatColony.open(level, q) && BatColony.open(level, q.above())
                        && level.getBlockState(q.below()).isFaceSturdy(level, q.below(), Direction.UP)) { stand = q.immutable(); break; }
            }
            if (stand == null) continue;
            Vec3 eye = Vec3.atBottomCenterOf(stand).add(0.0, 1.6, 0.0);
            for (BatColony b : level.getEntitiesOfClass(BatColony.class, new AABB(eye, eye).inflate(64.0), Entity::isAlive)) {
                double d = b.centre().distanceTo(eye);
                if (d > 64.0) continue;
                far[got]++;
                if (d <= 32.0) near[got]++;
                if (level.clip(new ClipContext(eye, b.centre(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null)).getType() == HitResult.Type.MISS) seen[got]++;
            }
            got++;
        }
        if (got == 0) {
            c.getSource().sendFailure(Component.literal("No spots to stand on in loaded Upper Caves round you."));
            return 0;
        }
        say(c, String.format(Locale.ROOT, "%d spots in the Upper Caves within %d blocks: colonies within 32 blocks %s; within 64 %s; in sight within 64 %s.",
                got, radius, stats(near, got), stats(far, got), stats(seen, got)));
        return got;
    }

    /** The mean, the median, and the share above 0 of the first n counts. */
    private static String stats(int[] v, int n) {
        int[] s = Arrays.copyOf(v, n);
        Arrays.sort(s);
        double mean = 0.0;
        int some = 0;
        for (int x : s) { mean += x; if (x > 0) some++; }
        return String.format(Locale.ROOT, "mean %.2f, median %d, %.0f%% with any", mean / n, s[n / 2], 100.0 * some / n);
    }

    private static void say(CommandContext<CommandSourceStack> c, String s) {
        c.getSource().sendSuccess(() -> Component.literal(s), false);
    }
}
