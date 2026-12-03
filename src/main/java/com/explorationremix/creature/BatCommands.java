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
 * /depths bats: looking after the Cave Bats while testing (operators only).
 * <ul>
 *     <li>{@code /depths bats spawn [count]}: a colony (kept for good) hanging at home from the ceiling over where you
 *     look (count 1 to 64; without one, 20 to 40 as the world's are)</li>
 *     <li>{@code /depths bats list [radius]}: the colonies round you, nearest first, and what each is doing</li>
 *     <li>{@code /depths bats startle}: the nearest colony is startled by you, as if you had walked up under it</li>
 *     <li>{@code /depths bats scatter}: the nearest colony bursts away from you, as if struck</li>
 *     <li>{@code /depths bats land}: the nearest colony hangs at once from the best ceiling within a few blocks</li>
 *     <li>{@code /depths bats home}: the nearest colony away from home flies home now, whatever is near its home</li>
 *     <li>{@code /depths bats homes}: the colonies set down with the world since the game started (and how many gave way
 *     to a colony near them), those loaded now, the spawner's in caves made before, and vanilla's bats, kept out of
 *     everywhere ({@link VanillaBats}): the biomes still listing them (none, when the biome modifier works) and those
 *     turned away</li>
 *     <li>{@code /depths bats view [distance]}: takes you into the air about that far from the colony that went up last
 *     (in the last half minute) or else the nearest (8 if not given), a little under it with a clear view of it, facing
 *     it</li>
 *     <li>{@code /depths bats lizard [distance] [hunt]}: sets a Mossback down on open floor about that far from the
 *     floor under the nearest colony (24 if not given; in its sight where there is such floor) and has it walk there,
 *     roaming (or hunting: running), to see the colony go up at it</li>
 *     <li>{@code /depths bats watch [ticks]}: every colony writes what it does to the server log ([bats] lines) for a
 *     while (0 stops it)</li>
 *     <li>{@code /depths bats density [radius] [samples]}: how many colonies a player would have round them: at random
 *     spots a player could stand on in the Upper Caves round you (in loaded chunks), the colonies within 32 and 64
 *     blocks of each and those in sight</li>
 *     <li>{@code /depths bats way}: the nearest colony's way to the sky from home, planned again now (its points, how far
 *     through the cave, where it comes out)</li>
 *     <li>{@code /depths bats ways [radius]}: every colony within the radius (160 if not given) plans its way to the sky
 *     now: how many have one, how long they are, and the nearest few that do</li>
 *     <li>{@code /depths bats dusk}: the nearest colony with a way to the sky goes out for the night now, along it (back
 *     home first if it is not)</li>
 *     <li>{@code /depths bats dawn}: the nearest colony out for the night comes home now, along its way</li>
 *     <li>{@code /depths bats ambush}: a Mossback set down lying still where the way to the sky of the nearest colony
 *     whose way passes low over a dry floor in its cave does (its jaws in reach of it), and for two minutes every
 *     Mossback in wait by a stream snaps a bat out of it; a player is taken to watch its jaws. Then send the colony out
 *     ({@code dusk}, or the time) to see it</li>
 *     <li>{@code /depths bats mouth [distance]}: takes you to watch the mouth of the nearest colony's way to the sky from
 *     outside, about that far (10 if not given) off the way its bats come out and a little over it</li>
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
                .then(Commands.literal("way").executes(BatCommands::way))
                .then(Commands.literal("ways").executes(c -> ways(c, 160))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 512)).executes(c -> ways(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("dusk").executes(BatCommands::dusk))
                .then(Commands.literal("dawn").executes(BatCommands::dawn))
                .then(Commands.literal("ambush").executes(BatCommands::ambush))
                .then(Commands.literal("mouth").executes(c -> mouth(c, 10))
                        .then(Commands.argument("distance", IntegerArgumentType.integer(3, 48)).executes(c -> mouth(c, IntegerArgumentType.getInteger(c, "distance")))))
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
        if (BatColony.shelter(level, anchor, Heightmap.Types.WORLD_SURFACE) == BatColony.IN_THE_OPEN)
            say(c, "That ceiling is out in the open, not deep in a cave: the colony moves to a cave near by once nobody is near.");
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

    /** /depths bats view follows a colony that went up within this many ticks. */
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
        Vec3 at = b.landed() ? BatColony.roostPoint(b.anchor()) : b.centre();
        Vec3 eye = lookAt(pl, at, distance, new int[]{-3, -4, -2, -5, -1, -6, 0, -7, 1}, null);
        if (eye == null) {
            c.getSource().sendFailure(Component.literal("No open air with a clear view of it near " + distance + " blocks off."));
            return 0;
        }
        say(c, String.format(Locale.ROOT, "Watching the colony at %s from %.1f %.1f %.1f (%.1f blocks off)", b.anchor().toShortString(),
                eye.x, eye.y, eye.z, eye.distanceTo(at)));
        return 1;
    }

    /**
     * Takes the player into open air about {@code distance} from {@code at}, facing it, where nothing at all stands
     * between (no rock, and no vines, leaves or water either), at the first of the heights {@code dys} (blocks over or
     * under it) that has such a spot, nearest the {@code heading} (radians, from {@code at}) where one is given. Where
     * its eyes are, or null where there is none.
     */
    @Nullable
    private static Vec3 lookAt(net.minecraft.server.level.ServerPlayer pl, Vec3 at, int distance, int[] dys, @Nullable Double heading) {
        ServerLevel level = pl.serverLevel();
        for (int ring = 0; ring < 5; ring++)
            for (int dy : dys)
                for (int k = 0; k < 24; k++) {
                    // round it from the heading wanted (if any), either side of it in turn
                    double a = heading == null ? Math.toRadians(15 * k + ring * 7)
                            : heading + Math.toRadians(15 * ((k + 1) / 2) * (k % 2 == 0 ? 1 : -1) + ring * 7), r = distance + ring * 1.5;
                    Vec3 eye = new Vec3(at.x + Math.cos(a) * r, at.y + dy, at.z + Math.sin(a) * r);
                    BlockPos e = BlockPos.containing(eye);
                    if (!level.isLoaded(e) || !level.getBlockState(e).isAir() || !BatColony.open(level, e.below())) continue;
                    // OUTLINE: hanging vines and leaves have no collision but hide the colony all the same
                    if (level.clip(new ClipContext(eye, at, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, pl)).getType() != HitResult.Type.MISS) continue;
                    Vec3 to = at.subtract(eye);
                    float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
                    float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
                    pl.teleportTo(level, eye.x, eye.y - pl.getEyeHeight(), eye.z, yaw, pitch);
                    return eye;
                }
        return null;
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
                        Vec3 from = new Vec3(x + 0.5, standY(level, f), z + 0.5);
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

    /**
     * Open feet and head over a sturdy floor, no water or lava. The feet may stand on a thin thing on the floor, as a
     * carpet of moss (the caves are full of them).
     */
    private static boolean standable(ServerLevel level, BlockPos f) {
        if (!level.getFluidState(f).isEmpty() || !level.getBlockState(f.above()).getCollisionShape(level, f.above()).isEmpty()) return false;
        net.minecraft.world.phys.shapes.VoxelShape s = level.getBlockState(f).getCollisionShape(level, f);
        if (!s.isEmpty()) return s.max(Direction.Axis.Y) <= 0.2;
        return level.getBlockState(f.below()).isFaceSturdy(level, f.below(), Direction.UP);
    }

    /** How high the feet stand in a {@link #standable} block: on its floor, or on the carpet in it. */
    private static double standY(ServerLevel level, BlockPos f) {
        net.minecraft.world.phys.shapes.VoxelShape s = level.getBlockState(f).getCollisionShape(level, f);
        return f.getY() + (s.isEmpty() ? 0.0 : s.max(Direction.Axis.Y));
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
        List<net.minecraft.resources.ResourceLocation> listing = VanillaBats.biomesListing(level.registryAccess());
        say(c, String.format(Locale.ROOT, "Vanilla bats, none anywhere: among the spawns of %d of %d biomes%s; since the game started %d places looked at for one to come out by itself, %d of them dark enough (kept out), %d stopped as something made one (a spawner, an egg, a command), %d from before gone as they loaded.",
                listing.size(), VanillaBats.biomeCount(level.registryAccess()), listing.isEmpty() ? "" : " " + listing.subList(0, Math.min(5, listing.size())),
                VanillaBats.LOOKED, VanillaBats.KEPT_OUT, VanillaBats.STOPPED, VanillaBats.CLEARED));
        int ways = 0, none = 0, unplanned = 0, out = 0;
        for (Entity e : level.getAllEntities()) {
            if (!(e instanceof BatColony b) || !b.isAlive()) continue;
            if (b.out()) out++;
            if (!b.wayKnown()) unplanned++;
            else if (b.noWay()) none++;
            else ways++;
        }
        say(c, String.format(Locale.ROOT, "Nights out: of those loaded, %d have a way to the sky, %d have none, %d not looked for yet; %d out now. Since the game started %d went out and %d came home where a player could see; %d bats snapped out of a stream by a Mossback lying in wait.",
                ways, none, unplanned, out, BatColony.WENT_OUT.get(), BatColony.CAME_HOME.get(), BatColony.SNAPPED.get()));
        int open = 0, homeless = 0;
        for (Entity e : level.getAllEntities()) {
            if (!(e instanceof BatColony b) || !b.isAlive()) continue;
            if (b.home() == null) homeless++;
            else if (BatColony.shelter(level, b.home(), Heightmap.Types.WORLD_SURFACE) == BatColony.IN_THE_OPEN) open++;
        }
        say(c, String.format(Locale.ROOT, "Out of the open: of those loaded, %d have a home out in the open and %d none (each moves to a cave once nobody is near). Since the game started %d loaded in the air and were home at once, %d lost their way back in from the open and went off across the sky, %d moved from the open to a cave, %d left with no cave near.",
                open, homeless, BatColony.SETTLED_ON_LOAD.get(), BatColony.STRAYED.get(), BatColony.MOVED_HOUSE.get(), BatColony.LEFT.get()));
        return loaded;
    }

    private static int way(CommandContext<CommandSourceStack> c) {
        BatColony b = nearest(c);
        if (b == null) return 0;
        if (!b.planWayNow()) {
            c.getSource().sendFailure(Component.literal("No way to the sky within " + (int) com.explorationremix.creature.bat.MouthRoute.REACH
                    + " blocks of cave from its home: " + b.describe()));
            return 0;
        }
        List<Vec3> w = b.way();
        Vec3 m = b.mouth(), e = w.get(w.size() - 1);
        say(c, String.format(Locale.ROOT, "Its way to the sky: %d points, %.0f blocks of cave to the mouth at %.1f %.1f %.1f, then across the sky to %.1f %.1f %.1f.",
                w.size(), b.wayCave(), m.x, m.y, m.z, e.x, e.y, e.z));
        StringBuilder sb = new StringBuilder("Points:");
        for (Vec3 p : w) sb.append(String.format(Locale.ROOT, " %.1f %.1f %.1f;", p.x, p.y, p.z));
        say(c, sb.toString());
        return w.size();
    }

    private static int ways(CommandContext<CommandSourceStack> c, int radius) {
        Vec3 o = c.getSource().getPosition();
        List<BatColony> l = near(c, radius);
        List<BatColony> with = new ArrayList<>();
        List<Double> lengths = new ArrayList<>();
        for (BatColony b : l) {
            if (b.out() || !b.planWayNow()) continue;
            with.add(b);
            lengths.add(b.wayCave());
        }
        lengths.sort(Double::compare);
        say(c, String.format(Locale.ROOT, "%d colonies within %d blocks, %d with a way to the sky%s.", l.size(), radius, with.size(),
                lengths.isEmpty() ? "" : String.format(Locale.ROOT, " (through the cave: shortest %.0f, middle %.0f, longest %.0f blocks)",
                        lengths.get(0), lengths.get(lengths.size() / 2), lengths.get(lengths.size() - 1))));
        for (BatColony b : with.subList(0, Math.min(8, with.size()))) {
            Vec3 m = b.mouth();
            say(c, String.format(Locale.ROOT, "%.0f blocks off: home %s, %.0f blocks of cave to the mouth at %.0f %.0f %.0f; %s",
                    Math.sqrt(b.centre().distanceToSqr(o)), b.home() == null ? "?" : b.home().toShortString(), b.wayCave(), m.x, m.y, m.z, b.describe()));
        }
        return with.size();
    }

    /** The nearest colony (within 96) that has a way to the sky, planned now where need be; null (with a message) when none has. */
    @Nullable
    private static BatColony nearestWithWay(CommandContext<CommandSourceStack> c) {
        for (BatColony b : near(c, 96)) if (b.wayKnown() ? !b.noWay() : b.planWayNow()) return b;
        c.getSource().sendFailure(Component.literal("No colony within 96 blocks has a way to the sky."));
        return null;
    }

    private static int dusk(CommandContext<CommandSourceStack> c) {
        BatColony b = nearestWithWay(c);
        if (b == null) return 0;
        if (!b.leaveNow()) {
            c.getSource().sendFailure(Component.literal("It would not go out: " + b.describe()));
            return 0;
        }
        say(c, "Out for the night: " + b.describe());
        return 1;
    }

    private static int dawn(CommandContext<CommandSourceStack> c) {
        for (BatColony b : near(c, 160)) {
            if (!b.backNow()) continue;
            say(c, "Home from the night: " + b.describe());
            return 1;
        }
        c.getSource().sendFailure(Component.literal("No colony within 160 blocks is out for the night."));
        return 0;
    }

    /** Two minutes of sure snaps. */
    private static final long SURE_SNAPS = 2400L;

    /** A Mossback set down in wait is at least this far from the roost across the floor: it does not startle the colony at home. */
    private static final double AMBUSH_APART = 10.0;

    /**
     * Sets a Mossback down lying still where the way to the sky of the nearest colony that has one passing low enough
     * through its cave (over a dry floor) does (its jaws in reach of a point of the way and facing it, the nearest such
     * floor to the mouth at least {@link #AMBUSH_APART} from the roost across the floor, so it never startles the roost),
     * and makes the next snaps sure. A player who set it down is taken to watch its jaws.
     */
    private static int ambush(CommandContext<CommandSourceStack> c) {
        int[] n = new int[5];                      // colonies, points looked under, floors, too tight, out of reach or sight
        for (BatColony b : near(c, 96)) {
            if (b.home() == null || b.out() || !(b.wayKnown() ? !b.noWay() : b.planWayNow())) continue;
            n[0]++;
            if (ambushBy(c, b, n)) return 1;
        }
        c.getSource().sendFailure(Component.literal(String.format(Locale.ROOT,
                "Of %d colonies within 96 blocks with a way to the sky, none's way passes over a floor a Mossback could lie on with its jaws in reach of it (%d or more blocks from the roost): %d points looked under, %d floors, %d too tight for it, %d out of its reach or sight.",
                n[0], (int) AMBUSH_APART, n[1], n[2], n[3], n[4])));
        return 0;
    }

    /**
     * The Mossback set down in wait by colony {@code b}'s way (true), the nearest place to the mouth there is, in its
     * cave or by its climb up out of the mouth; what it looked at counted in {@code n}.
     */
    private static boolean ambushBy(CommandContext<CommandSourceStack> c, BatColony b, int[] n) {
        ServerLevel level = c.getSource().getLevel();
        List<Vec3> w = b.way();
        Vec3 roost = BatColony.roostPoint(b.home());
        Vec3 mouth = b.mouth();
        int mouthAt = mouth == null ? w.size() - 1 : Math.max(0, w.indexOf(mouth)), last = Math.min(w.size() - 1, mouthAt + 2);
        // along the way a block at a time, through its cave and up out of its mouth, nearest the mouth first
        List<Vec3> along = new ArrayList<>(), back = new ArrayList<>();
        List<Double> fromMouth = new ArrayList<>();
        for (int i = 1; i <= last; i++) {
            Vec3 a = w.get(i - 1), d = w.get(i).subtract(a);
            int steps = Math.max(1, (int) Math.ceil(d.length()));
            for (int k = 1; k <= steps; k++) {
                along.add(a.add(d.scale(k / (double) steps)));
                back.add(d.scale(-1.0));
                fromMouth.add(Math.abs(i - mouthAt - (steps - k) / (double) steps) + 1.0E-3 * k);
            }
        }
        Integer[] order = new Integer[along.size()];
        for (int j = 0; j < order.length; j++) order[j] = j;
        Arrays.sort(order, Comparator.comparingDouble(fromMouth::get));
        for (int j : order) {
            Vec3 p = along.get(j);
            if (BatColony.flatDistance(p, roost) < AMBUSH_APART) continue;
            n[1]++;
            // the way it comes: a Mossback right under the way faces the stream coming at it
            Vec3 from = back.get(j);
            for (int ring = 0; ring <= 5; ring++) {
                double r = ring * 0.5;
                int steps = ring == 0 ? 1 : 8 + 4 * ring;
                for (int k = 0; k < steps; k++) {
                    double a = 2.0 * Math.PI * k / steps, x = p.x + Math.cos(a) * r, z = p.z + Math.sin(a) * r;
                    for (int y = Mth.floor(p.y); y >= Mth.floor(p.y) - 4; y--) {
                        BlockPos f = BlockPos.containing(x, y, z);
                        if (!standable(level, f)) continue;
                        n[2]++;
                        double fx = ring == 0 ? from.x : p.x - x, fz = ring == 0 ? from.z : p.z - z;
                        float yaw = (float) (Math.toDegrees(Math.atan2(fz, fx)) - 90.0);
                        MossbackEntity m = com.explorationremix.registry.EREntities.MOSSBACK.get().create(level);
                        if (m == null) return false;
                        m.moveTo(x, standY(level, f), z, yaw, 0.0F);
                        m.setYHeadRot(yaw);
                        m.setYBodyRot(yaw);
                        boolean fits = level.noCollision(m);
                        if (!fits || !m.canSnapAt(p)) {
                            n[fits ? 4 : 3]++;
                            m.discard();
                            continue;
                        }
                        m.finalizeSpawn(level, level.getCurrentDifficultyAt(f), net.minecraft.world.entity.MobSpawnType.COMMAND, null, null);
                        level.addFreshEntity(m);
                        m.lieInWait(6000);
                        BatColony.sureSnapsUntil = level.getGameTime() + SURE_SNAPS;
                        say(c, String.format(Locale.ROOT, "Mossback #%d lies in wait at %.1f %.1f %.1f, its jaws %.1f from the way to the sky of the colony at %s at %.1f %.1f %.1f (%.0f blocks from its roost, %.0f of its points from the mouth). Snaps are sure for %d ticks.",
                                m.getId(), x, m.getY(), z, m.mouth().distanceTo(p), b.home().toShortString(), p.x, p.y, p.z,
                                BatColony.flatDistance(p, roost), fromMouth.get(j), SURE_SNAPS));
                        // a player who set it down is taken to watch its jaws, a little over them and off to the side
                        if (c.getSource().getEntity() instanceof net.minecraft.server.level.ServerPlayer pl) {
                            Vec3 eye = lookAt(pl, m.mouth(), 6, new int[]{1, 2, 0, 3, -1}, null);
                            if (eye != null) say(c, String.format(Locale.ROOT, "Watching its jaws from %.1f %.1f %.1f", eye.x, eye.y, eye.z));
                        }
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /**
     * Takes the player to watch the mouth of the nearest colony's way to the sky from outside, about {@code distance}
     * off the way the bats come out of it and a little over it, facing it.
     */
    private static int mouth(CommandContext<CommandSourceStack> c, int distance) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer pl = c.getSource().getPlayerOrException();
        BatColony b = nearestWithWay(c);
        if (b == null) return 0;
        Vec3 m = b.mouth();
        List<Vec3> w = b.way();
        int i = w.indexOf(m);
        Vec3 out = i + 1 < w.size() ? w.get(i + 1).subtract(m) : m.subtract(w.get(Math.max(0, i - 1)));
        Vec3 eye = lookAt(pl, m, distance, new int[]{3, 4, 2, 5, 1, 6, 0, 7}, Math.atan2(out.z, out.x));
        if (eye == null) {
            c.getSource().sendFailure(Component.literal("No open air with a clear view of its mouth near " + distance + " blocks off."));
            return 0;
        }
        say(c, String.format(Locale.ROOT, "Watching the mouth at %.1f %.1f %.1f of the colony at %s from %.1f %.1f %.1f (%.1f blocks off)",
                m.x, m.y, m.z, b.home() == null ? "?" : b.home().toShortString(), eye.x, eye.y, eye.z, eye.distanceTo(m)));
        return 1;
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
