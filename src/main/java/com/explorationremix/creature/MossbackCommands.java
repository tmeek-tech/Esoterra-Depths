package com.explorationremix.creature;

import com.explorationremix.creature.climb.CaveRoute;
import com.explorationremix.creature.climb.ClimbNodeEvaluator;
import com.explorationremix.registry.EREntities;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.feature.MossbackGroundsFeature;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ClipContext;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * /depths mossback: looking after the Mossbacks while testing (operators only).
 * <ul>
 *     <li>{@code /depths mossback spawn [moss|frost]}: one on the floor where you look (no den)</li>
 *     <li>{@code /depths mossback list [radius]}: the Mossbacks round you and what each is doing</li>
 *     <li>{@code /depths mossback state <name> [ticks]}: sets the nearest one's state (roam, wait, chase, search...); wait
 *     has it lie in wait where it stands, crouched</li>
 *     <li>{@code /depths mossback put floor|wall|ceiling}: sets the nearest one on the nearest floor, wall or ceiling
 *     within 10 blocks (heading up a wall) and freezes it there (for pictures)</li>
 *     <li>{@code /depths view mossback [n]}: puts you a few blocks from the nearest one, looking at it (for the shot
 *     driver): even n from its side, odd n from in front; 4 + n / 2 blocks away</li>
 *     <li>{@code /depths mossback freeze|unfreeze}: holds the Mossbacks within 64 blocks still where they are, in the
 *     state they are in, or lets them go on (for pictures)</li>
 *     <li>{@code /depths mossback dens [chunks]}: the dens in the loaded chunks round you, nearest first, how each stands
 *     and its family (each member's role, and where it is or was last seen)</li>
 *     <li>{@code /depths mossback den}: takes you to the nearest den in the loaded chunks within 8 chunks, and lists its family</li>
 *     <li>{@code /depths mossback away <blocks>}: puts you on open floor about that far from the nearest den, in sight of
 *     it (far enough for the den to bring out its family, near enough for them to come for you)</li>
 *     <li>{@code /depths mossback catch}: gives the nearest roamer a chicken in its jaws and sends it home with it (to try
 *     following one home)</li>
 *     <li>{@code /depths mossback hold [what]}: the nearest Mossback holds that animal (a Cave Bat if not named) up in
 *     its jaws, still, for a minute, as just after a snap (to picture a catch)</li>
 *     <li>{@code /depths mossback foray}: sends the nearest roamer out on a foray now (a guard stays at home)</li>
 *     <li>{@code /depths mossback sight}: what the nearest one makes of you: how far off you are, how far round from the
 *     way it looks, sneaking or not, rock between, and whether it sees you and would notice you</li>
 *     <li>{@code /depths mossback trace [ticks]}: logs what every one within 64 blocks does every 4 ticks for that long
 *     (400 by default; 0 stops): its state, whether it rushes, where it is, how far it went a tick, its quarry and how
 *     far off ({@code [mossback trace]} lines in the server log)</li>
 *     <li>{@code /depths mossback watch [ticks] [mind|roam|hunt] [radius]}: logs how every Mossback within the radius (256
 *     by default) gets on for that long (6000 ticks by default; 0 stops): each stall, where it was sent somewhere and
 *     stayed put, with the rock round it, and a summary ({@code [mossback watch]} and {@code [mossback stall]} lines in
 *     the server log). {@code mind}: they go about as they would; {@code roam}: they keep on the move (no waits in the
 *     plants, short pauses); {@code hunt}: each chases a spot 10 to 24 blocks off as it would its quarry, and the spot
 *     moves on whenever it gets there</li>
 *     <li>{@code /depths mossback replay <from> <to> roam|hunt [ticks]}: sets one down at {@code from} and has it walk to
 *     {@code to} as it would roaming (one path, a new one when it runs out) or hunting (a fresh path every half second),
 *     watched; a {@code [mossback replay]} line says whether and when it got there (for going over a stall again)</li>
 *     <li>{@code /depths mossback scatter <count> [radius] [seed]}: sets that many down (no den) on cave floors under the
 *     rock in the loaded chunks round you, at least 24 blocks apart, never in dripstone caves (for watching them); with a
 *     seed, on the same spots each time</li>
 *     <li>{@code /depths mossback route [boxes] [weight]}: works out, there and then, the way through the caves from the
 *     nearest Mossback to its den as it would with no trail of its own ({@link CaveRoute}), looking at no more than that
 *     many boxes (30000 by default) with its guess at the distance left weighing that much (1.5), and says whether it
 *     found one, how long it is, how many boxes it looked at and how long that took</li>
 *     <li>{@code /depths mossback routes [radius]}: the same for every roamer in a hunting ground within the radius (256 by
 *     default), from where each stands to its den, and how many found a way, were cut off (their cave does not meet the
 *     den's), or could not tell (chunks not loaded, too far to look)</li>
 *     <li>{@code /depths mossback grounds [radius]}: the hunting grounds round you (160 blocks by default), nearest first:
 *     each one's cell, middle and height, its den gate, and how its roamer stands (out there now, held by a member last
 *     seen somewhere, owed by its den, or not yet checked in), with how many grounds' chunks were made and roamers set
 *     down since the game started</li>
 * </ul>
 */
public final class MossbackCommands {
    private MossbackCommands() {}

    /** The state names by id: the list {@link MossbackEntity#describe} reads too, so the two never drift apart. */
    private static final String[] STATES = MossbackEntity.STATE_NAMES;

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("mossback")
                .then(Commands.literal("spawn").executes(c -> spawn(c, MossbackEntity.MOSS))
                        .then(Commands.literal("moss").executes(c -> spawn(c, MossbackEntity.MOSS)))
                        .then(Commands.literal("frost").executes(c -> spawn(c, MossbackEntity.FROST))))
                .then(Commands.literal("list").executes(c -> list(c, 48))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 256)).executes(c -> list(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("state").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(STATES, b))
                        .executes(c -> state(c, StringArgumentType.getString(c, "name"), 200))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(1, 12000))
                                .executes(c -> state(c, StringArgumentType.getString(c, "name"), IntegerArgumentType.getInteger(c, "ticks"))))))
                .then(Commands.literal("put").then(Commands.argument("where", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"floor", "wall", "ceiling"}, b))
                        .executes(c -> put(c, StringArgumentType.getString(c, "where")))))
                .then(Commands.literal("freeze").executes(c -> freeze(c, true)))
                .then(Commands.literal("unfreeze").executes(c -> freeze(c, false)))
                .then(Commands.literal("dens").executes(c -> dens(c, 6, false))
                        .then(Commands.argument("chunks", IntegerArgumentType.integer(1, 16)).executes(c -> dens(c, IntegerArgumentType.getInteger(c, "chunks"), false))))
                .then(Commands.literal("den").executes(c -> dens(c, 8, true)))
                .then(Commands.literal("away").then(Commands.argument("blocks", IntegerArgumentType.integer(17, 90))
                        .executes(c -> away(c, IntegerArgumentType.getInteger(c, "blocks")))))
                .then(Commands.literal("catch").executes(MossbackCommands::giveCatch))
                .then(Commands.literal("hold").executes(c -> hold(c, MossbackEntity.BAT))
                        .then(Commands.argument("what", StringArgumentType.greedyString()).executes(c -> hold(c, StringArgumentType.getString(c, "what")))))
                .then(Commands.literal("foray").executes(MossbackCommands::foray))
                .then(Commands.literal("sight").executes(MossbackCommands::sight))
                .then(Commands.literal("trace").executes(c -> trace(c, 400))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0, 12000))
                                .executes(c -> trace(c, IntegerArgumentType.getInteger(c, "ticks")))))
                .then(Commands.literal("watch").executes(c -> watch(c, 6000, "", 256))
                        .then(Commands.argument("ticks", IntegerArgumentType.integer(0, 72000))
                                .executes(c -> watch(c, IntegerArgumentType.getInteger(c, "ticks"), "", 256))
                                .then(Commands.argument("how", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"mind", "roam", "hunt"}, b))
                                        .executes(c -> watch(c, IntegerArgumentType.getInteger(c, "ticks"), StringArgumentType.getString(c, "how"), 256))
                                        .then(Commands.argument("radius", IntegerArgumentType.integer(4, 1024))
                                                .executes(c -> watch(c, IntegerArgumentType.getInteger(c, "ticks"), StringArgumentType.getString(c, "how"),
                                                        IntegerArgumentType.getInteger(c, "radius")))))))
                .then(Commands.literal("replay").then(Commands.argument("from", net.minecraft.commands.arguments.coordinates.Vec3Argument.vec3(false))
                        .then(Commands.argument("to", net.minecraft.commands.arguments.coordinates.Vec3Argument.vec3(false))
                                .then(Commands.argument("how", StringArgumentType.word())
                                        .suggests((c, b) -> SharedSuggestionProvider.suggest(new String[]{"roam", "hunt"}, b))
                                        .executes(c -> replay(c, 1200))
                                        .then(Commands.argument("ticks", IntegerArgumentType.integer(20, 12000))
                                                .executes(c -> replay(c, IntegerArgumentType.getInteger(c, "ticks"))))))))
                .then(Commands.literal("scatter").then(Commands.argument("count", IntegerArgumentType.integer(1, 200))
                        .executes(c -> scatter(c, IntegerArgumentType.getInteger(c, "count"), 128, null))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(8, 512))
                                .executes(c -> scatter(c, IntegerArgumentType.getInteger(c, "count"), IntegerArgumentType.getInteger(c, "radius"), null))
                                .then(Commands.argument("seed", com.mojang.brigadier.arguments.LongArgumentType.longArg())
                                        .executes(c -> scatter(c, IntegerArgumentType.getInteger(c, "count"), IntegerArgumentType.getInteger(c, "radius"),
                                                com.mojang.brigadier.arguments.LongArgumentType.getLong(c, "seed")))))))
                .then(Commands.literal("route").executes(c -> route(c, 30000, 1.5F, 40, 40))
                        .then(Commands.argument("boxes", IntegerArgumentType.integer(100, 2_000_000)).executes(c -> route(c, IntegerArgumentType.getInteger(c, "boxes"), 1.5F, 40, 40))
                                .then(Commands.argument("weight", FloatArgumentType.floatArg(1.0F, 10.0F))
                                        .executes(c -> route(c, IntegerArgumentType.getInteger(c, "boxes"), FloatArgumentType.getFloat(c, "weight"), 40, 40))
                                        .then(Commands.argument("margin", IntegerArgumentType.integer(0, 512))
                                                .then(Commands.argument("up", IntegerArgumentType.integer(0, 512))
                                                        .executes(c -> route(c, IntegerArgumentType.getInteger(c, "boxes"),
                                                                FloatArgumentType.getFloat(c, "weight"),
                                                                IntegerArgumentType.getInteger(c, "margin"), IntegerArgumentType.getInteger(c, "up"))))))))
                .then(Commands.literal("routes").executes(c -> routes(c, 256))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 2048)).executes(c -> routes(c, IntegerArgumentType.getInteger(c, "radius")))))
                .then(Commands.literal("grounds").executes(c -> grounds(c, 160))
                        .then(Commands.argument("radius", IntegerArgumentType.integer(16, 512)).executes(c -> grounds(c, IntegerArgumentType.getInteger(c, "radius")))));
    }

    /** What the nearest Mossback makes of you: how far off and how far round from its look you are, and whether it sees you. */
    private static int sight(CommandContext<CommandSourceStack> c) {
        if (!(c.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity me)) {
            c.getSource().sendFailure(Component.literal("Run this as a player (or with execute as)."));
            return 0;
        }
        List<MossbackEntity> all = near(c, 64);
        if (all.isEmpty()) { c.getSource().sendFailure(Component.literal("No Mossback within 64 blocks.")); return 0; }
        say(c, all.get(0).sightOf(me));
        return 1;
    }

    /** Logs what every Mossback within 64 blocks does every few ticks for {@code ticks} ([mossback trace] lines in the server log). */
    private static int trace(CommandContext<CommandSourceStack> c, int ticks) {
        List<MossbackEntity> all = near(c, 64);
        for (MossbackEntity m : all) m.trace(ticks);
        say(c, (ticks == 0 ? "Stopped tracing " : "Tracing ") + all.size() + " Mossbacks" + (ticks == 0 ? "" : " for " + ticks + " ticks ([mossback trace] lines in the server log)"));
        return all.size();
    }

    private static int watch(CommandContext<CommandSourceStack> c, int ticks, String how, int radius) {
        boolean roam = how.equals("roam"), hunt = how.equals("hunt");
        List<MossbackEntity> all = near(c, radius);
        for (MossbackEntity m : all) m.watch(ticks, roam, hunt);
        say(c, ticks == 0 ? "Stopped watching " + all.size() + " Mossbacks"
                : "Watching " + all.size() + " Mossbacks for " + ticks + " ticks" + (hunt ? ", hunting a spot that moves on" : roam ? ", kept on the move" : "")
                + " ([mossback watch] and [mossback stall] lines in the server log)");
        return all.size();
    }

    /** Sets a Mossback down at {@code from} (no den) and has it walk to {@code to}, watched ([mossback replay] line at the end). */
    private static int replay(CommandContext<CommandSourceStack> c, int ticks) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 from = net.minecraft.commands.arguments.coordinates.Vec3Argument.getVec3(c, "from");
        Vec3 to = net.minecraft.commands.arguments.coordinates.Vec3Argument.getVec3(c, "to");
        boolean hunt = StringArgumentType.getString(c, "how").equals("hunt");
        MossbackEntity m = EREntities.MOSSBACK.get().create(level);
        if (m == null) return 0;
        Vec3 d = to.subtract(from);
        m.moveTo(from.x, from.y, from.z, (float) (Math.toDegrees(Math.atan2(d.z, d.x)) - 90.0), 0.0F);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(from)), MobSpawnType.COMMAND, null, null);
        level.addFreshEntity(m);
        m.replay(to, hunt, ticks);
        say(c, String.format(Locale.ROOT, "Replay #%d: from %.2f %.2f %.2f to %.2f %.2f %.2f, %s", m.getId(), from.x, from.y, from.z, to.x, to.y, to.z, hunt ? "hunting" : "roaming"));
        return 1;
    }

    /**
     * Sets {@code count} Mossbacks down on cave floors (under rock, not in dripstone caves) in the loaded chunks round the
     * source; with a seed, on the same spots each time the same chunks are loaded (to set two builds the same test).
     */
    private static int scatter(CommandContext<CommandSourceStack> c, int count, int radius, Long seed) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 p = c.getSource().getPosition();
        net.minecraft.util.RandomSource r = seed == null ? level.getRandom() : net.minecraft.util.RandomSource.create(seed);
        java.util.List<BlockPos> placed = new java.util.ArrayList<>();
        int apart = 24;
        java.util.List<Integer> floors = new java.util.ArrayList<>();
        for (int tries = 0; placed.size() < count && tries < count * 300; tries++) {
            int x = (int) Math.floor(p.x) + r.nextInt(2 * radius + 1) - radius, z = (int) Math.floor(p.z) + r.nextInt(2 * radius + 1) - radius;
            if (!level.hasChunksAt(x - 3, z - 3, x + 4, z + 4)) continue;
            boolean crowded = false;
            for (BlockPos q : placed) if (Math.abs(q.getX() - x) < apart && Math.abs(q.getZ() - z) < apart) { crowded = true; break; }
            if (crowded) continue;
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z);
            floors.clear();
            for (int y = top - 4; y >= -63; y--) {
                if (ClimbNodeEvaluator.classify(level, x, y, z, 2, 1, 2)
                        != ClimbNodeEvaluator.FLOOR) continue;
                BlockPos at = new BlockPos(x, y, z);
                if (level.canSeeSky(at) || level.getBiome(at).is(net.minecraft.world.level.biome.Biomes.DRIPSTONE_CAVES)) continue;
                floors.add(y);
            }
            if (floors.isEmpty()) continue;
            int y = floors.get(r.nextInt(floors.size()));
            MossbackEntity m = EREntities.MOSSBACK.get().create(level);
            if (m == null) return placed.size();
            m.moveTo(x + 1.0, y, z + 1.0, r.nextFloat() * 360.0F, 0.0F);
            if (!level.noCollision(m)) { m.discard(); continue; }
            m.finalizeSpawn(level, level.getCurrentDifficultyAt(new BlockPos(x, y, z)), MobSpawnType.COMMAND, null, null);
            level.addFreshEntity(m);
            placed.add(new BlockPos(x, y, z));
        }
        say(c, "Set down " + placed.size() + " of " + count + " Mossbacks on cave floors within " + radius + " blocks");
        for (BlockPos q : placed) say(c, "  " + q.toShortString() + " " + level.getBiome(q).unwrapKey().map(k -> k.location().getPath()).orElse("?"));
        return placed.size();
    }

    private static void say(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
    }

    private static int spawn(CommandContext<CommandSourceStack> c, byte variant) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 eye = c.getSource().getPosition();
        Vec3 look = Vec3.directionFromRotation(c.getSource().getRotation());
        if (c.getSource().getEntity() != null) eye = c.getSource().getEntity().getEyePosition();
        BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(look.scale(24)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        Vec3 at = hit.getType() == HitResult.Type.MISS ? eye.add(look.scale(6)) : hit.getLocation().subtract(look.scale(1.2));
        MossbackEntity m = EREntities.MOSSBACK.get().create(level);
        if (m == null) return 0;
        // on the nearest open floor round that point, where its whole box fits (never half in the rock)
        BlockPos near = BlockPos.containing(at);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -5; dx <= 5; dx++)
            for (int dy = -4; dy <= 4; dy++)
                for (int dz = -5; dz <= 5; dz++) {
                    BlockPos n = near.offset(dx, dy, dz);
                    if (ClimbNodeEvaluator.classify(level, n.getX(), n.getY(), n.getZ(), 2, 1, 2)
                            != ClimbNodeEvaluator.FLOOR) continue;
                    double d = Vec3.atLowerCornerOf(n).add(1.0, 0.0, 1.0).distanceToSqr(at);
                    if (d < bestD) { bestD = d; best = n; }
                }
        if (best != null) at = new Vec3(best.getX() + 1.0, best.getY(), best.getZ() + 1.0);
        m.moveTo(at.x, at.y, at.z, c.getSource().getRotation().y + 180.0F, 0.0F);
        if (!level.noCollision(m)) { c.getSource().sendFailure(Component.literal("No room for a Mossback near " + near.toShortString())); return 0; }
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(BlockPos.containing(at)), MobSpawnType.COMMAND, null, null);
        m.setVariant(variant);
        level.addFreshEntity(m);
        say(c, "Mossback (" + (variant == MossbackEntity.FROST ? "frost" : "moss") + ") at " + BlockPos.containing(at).toShortString());
        return 1;
    }

    private static List<MossbackEntity> near(CommandContext<CommandSourceStack> c, double radius) {
        Vec3 p = c.getSource().getPosition();
        List<MossbackEntity> all = c.getSource().getLevel().getEntitiesOfClass(MossbackEntity.class, new AABB(p, p).inflate(radius));
        all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
        return all;
    }

    private static int list(CommandContext<CommandSourceStack> c, int radius) {
        List<MossbackEntity> all = near(c, radius);
        if (all.isEmpty()) { say(c, "No Mossback within " + radius + " blocks."); return 0; }
        Vec3 p = c.getSource().getPosition();
        for (MossbackEntity m : all)
            say(c, String.format(Locale.ROOT, "%s, %.0f blocks: %s", m.blockPosition().toShortString(), Math.sqrt(m.distanceToSqr(p)), m.describe()));
        return all.size();
    }

    private static int state(CommandContext<CommandSourceStack> c, String name, int ticks) {
        int s = Arrays.asList(STATES).indexOf(name.toLowerCase(Locale.ROOT));
        if (s < 0) { c.getSource().sendFailure(Component.literal("No state " + name + "; one of " + String.join(", ", STATES))); return 0; }
        List<MossbackEntity> all = near(c, 64);
        if (all.isEmpty()) { c.getSource().sendFailure(Component.literal("No Mossback within 64 blocks.")); return 0; }
        MossbackEntity m = all.get(0);
        if (s == MossbackEntity.CHASE || s == MossbackEntity.ALERT || s == MossbackEntity.SEARCH) {
            if (c.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity me) m.setTarget(me);
        }
        // wait: it lies in wait where it stands, settled and crouched (as in its plants), rather than setting out for some
        if (s == MossbackEntity.WAIT) m.lieInWait(ticks);
        else m.forceState((byte) s, ticks);
        say(c, "Now: " + m.describe());
        return 1;
    }

    /** The nearest roamer of a den within 64 blocks, or null (with a message why). */
    @javax.annotation.Nullable
    private static MossbackEntity nearestRoamer(CommandContext<CommandSourceStack> c) {
        for (MossbackEntity m : near(c, 64)) if (m.isRoamer()) return m;
        c.getSource().sendFailure(Component.literal("No roamer within 64 blocks (a guard stays at home, and a stray has no den)."));
        return null;
    }

    /** Gives the nearest roamer a chicken in its jaws and sends it home with it, to follow it to its den. */
    private static int giveCatch(CommandContext<CommandSourceStack> c) {
        MossbackEntity m = nearestRoamer(c);
        if (m == null || !m.giveCatch(net.minecraft.world.entity.EntityType.CHICKEN)) return 0;
        say(c, "Carrying a chicken home: " + m.describe());
        return 1;
    }

    /** The nearest Mossback holds a catch up in its jaws (a Cave Bat if not named), still, for a minute: to picture it. */
    private static int hold(CommandContext<CommandSourceStack> c, String what) {
        List<MossbackEntity> all = near(c, 64);
        if (all.isEmpty()) { c.getSource().sendFailure(Component.literal("No Mossback within 64 blocks.")); return 0; }
        String id = what.contains(":") ? what : "minecraft:" + what;
        if (net.minecraft.world.entity.EntityType.byString(id).isEmpty()) { c.getSource().sendFailure(Component.literal("No such animal: " + id)); return 0; }
        MossbackEntity m = all.get(0);
        m.holdCatch(id, 1200);
        say(c, "Holding " + id + " in its jaws for a minute: " + m.describe());
        return 1;
    }

    /** Sends the nearest roamer out on a foray now. */
    private static int foray(CommandContext<CommandSourceStack> c) {
        MossbackEntity m = nearestRoamer(c);
        if (m == null || !m.sendOut()) return 0;
        say(c, "Out on a foray: " + m.describe());
        return 1;
    }

    /** Puts the player on open floor about {@code blocks} from the nearest loaded den, in sight of it. */
    private static int away(CommandContext<CommandSourceStack> c, int blocks) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer pl = c.getSource().getPlayerOrException();
        ServerLevel level = c.getSource().getLevel();
        Vec3 p = c.getSource().getPosition();
        ChunkPos centre = new ChunkPos(BlockPos.containing(p));
        BlockPos den = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -8; dx <= 8; dx++)
            for (int dz = -8; dz <= 8; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(centre.x + dx, centre.z + dz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values())
                    if (be instanceof MossbackDen.Tile && be.getBlockPos().distToCenterSqr(p) < bestD) { bestD = be.getBlockPos().distToCenterSqr(p); den = be.getBlockPos(); }
            }
        if (den == null) { c.getSource().sendFailure(Component.literal("No den in the loaded chunks within 8 chunks.")); return 0; }
        Vec3 seen = Vec3.atCenterOf(den).add(0, 0.6, 0);
        // open floor in sight of the den first, then any open floor, then the air above it
        for (int pass = 0; pass < 2; pass++)
        for (int ring = 0; ring < 6; ring++)
            for (int k = 0; k < 24; k++) {
                double a = Math.toRadians(15 * k), r = blocks + ring * 2;
                int x = den.getX() + (int) Math.round(Math.cos(a) * r), z = den.getZ() + (int) Math.round(Math.sin(a) * r);
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                for (int dy = -8; dy <= 8; dy++) {
                    BlockPos f = new BlockPos(x, den.getY() + dy, z);
                    if (!level.getBlockState(f.below()).isFaceSturdy(level, f.below(), Direction.UP)) continue;
                    if (!level.getBlockState(f).getCollisionShape(level, f).isEmpty() || !level.getBlockState(f.above()).getCollisionShape(level, f.above()).isEmpty()) continue;
                    if (!level.getFluidState(f).isEmpty()) continue;
                    Vec3 eye = new Vec3(x + 0.5, f.getY() + 1.62, z + 0.5);
                    if (pass == 0 && level.clip(new ClipContext(eye, seen, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pl)).getType() != HitResult.Type.MISS) continue;
                    Vec3 to = seen.subtract(eye);
                    float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
                    pl.teleportTo(level, x + 0.5, f.getY(), z + 0.5, yaw, 10.0F);
                    say(c, "Away from the den at " + den.toShortString() + ": at " + f.toShortString());
                    return 1;
                }
            }
        pl.teleportTo(level, den.getX() + 0.5, den.getY() + blocks, den.getZ() + 0.5, pl.getYRot(), 90.0F);
        say(c, "Away from the den at " + den.toShortString() + ": no open floor near, so " + blocks + " blocks above it");
        return 1;
    }

    /** Sets the nearest Mossback on the nearest floor, wall or ceiling node near it and freezes it there. */
    private static int put(CommandContext<CommandSourceStack> c, String where) {
        List<MossbackEntity> all = near(c, 64);
        if (all.isEmpty()) { c.getSource().sendFailure(Component.literal("No Mossback within 64 blocks.")); return 0; }
        MossbackEntity m = all.get(0);
        byte want = switch (where) {
            case "wall" -> ClimbNodeEvaluator.WALL;
            case "ceiling" -> ClimbNodeEvaluator.CEILING;
            default -> ClimbNodeEvaluator.FLOOR;
        };
        ServerLevel level = c.getSource().getLevel();
        BlockPos at = m.blockPosition();
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -10; dx <= 10; dx++)
            for (int dy = -6; dy <= 6; dy++)
                for (int dz = -10; dz <= 10; dz++) {
                    BlockPos n = at.offset(dx, dy, dz);
                    if (!level.isLoaded(n)) continue;
                    if (ClimbNodeEvaluator.classify(level, n.getX(), n.getY(), n.getZ(), 2, 1, 2) != want) continue;
                    double d = n.distSqr(at);
                    if (d < bestD) { bestD = d; best = n; }
                }
        if (best == null) { c.getSource().sendFailure(Component.literal("No " + where + " within 10 blocks of it.")); return 0; }
        // which side the rock is on, and where the box sits against it
        Direction rock = Direction.DOWN;
        double x = best.getX() + 1.0, y = best.getY(), z = best.getZ() + 1.0;
        if (want == ClimbNodeEvaluator.CEILING) {
            rock = Direction.UP;
            y = best.getY() + 1.0 - m.getBbHeight() - 0.01;
        } else if (want == ClimbNodeEvaluator.WALL) {
            double half = m.getBbWidth() / 2.0;
            rock = rockSide(level, best);
            switch (rock) {
                case WEST -> x = best.getX() + half + 0.01;
                case EAST -> x = best.getX() + 2.0 - half - 0.01;
                case NORTH -> z = best.getZ() + half + 0.01;
                default -> z = best.getZ() + 2.0 - half - 0.01;
            }
            y = best.getY() + 0.05;
        }
        Vec3 fwd = rock == Direction.DOWN || rock == Direction.UP ? Vec3.directionFromRotation(0, m.getYRot()) : new Vec3(0, 1, 0);
        m.pose(new Vec3(x, y, z), rock, fwd);
        say(c, "Put it on the " + where + " at " + BlockPos.containing(x, y, z).toShortString() + " (rock " + rock.getName() + "), frozen");
        return 1;
    }

    private static Direction rockSide(ServerLevel level, BlockPos n) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int ox = d == Direction.WEST ? -1 : d == Direction.EAST ? 2 : 0;
            int oz = d == Direction.NORTH ? -1 : d == Direction.SOUTH ? 2 : 0;
            for (int i = 0; i < 2; i++) {
                BlockPos q = new BlockPos(n.getX() + (ox != 0 ? ox : i), n.getY(), n.getZ() + (oz != 0 ? oz : i));
                if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return d;
            }
        }
        return Direction.SOUTH;
    }

    /** Puts the player a few blocks from the nearest Mossback, in open air with a clear view, looking at it. */
    public static int look(CommandContext<CommandSourceStack> c, net.minecraft.server.level.ServerPlayer pl, int n) {
        List<MossbackEntity> all = near(c, 96);
        if (all.isEmpty()) { c.getSource().sendFailure(Component.literal("No Mossback within 96 blocks.")); return 0; }
        MossbackEntity m = all.get(0);
        ServerLevel level = c.getSource().getLevel();
        Vec3 body = m.bodyCentre();
        Vec3 up = m.up(), fwd = m.lookDir();
        Vec3 side = fwd.cross(up);
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        double dist = 4.0 + n / 2;
        boolean front = n % 2 == 1;
        java.util.List<Vec3> dirs = new java.util.ArrayList<>();
        // side (or front) first, a little above its back; then round about it
        Vec3 main = front ? fwd.scale(0.8).add(side.scale(0.6)) : side;
        for (double lift : new double[]{0.45, 0.25, 0.7, 0.0})
            for (int k = 0; k < 12; k++) {
                double a = Math.toRadians(30 * ((k + 1) / 2) * (k % 2 == 0 ? 1 : -1));
                Vec3 d = rotate(main.normalize(), up, a).add(up.scale(lift));
                dirs.add(d.normalize());
            }
        for (Vec3 d : dirs) {
            Vec3 eye = body.add(d.scale(dist));
            BlockPos eb = BlockPos.containing(eye);
            if (!level.getBlockState(eb).getCollisionShape(level, eb).isEmpty()) continue;
            BlockHitResult hit = level.clip(new ClipContext(eye, body, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, m));
            if (hit.getType() != HitResult.Type.MISS && hit.getLocation().distanceTo(body) > 0.9) continue;
            Vec3 to = body.subtract(eye);
            float yaw = (float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90.0);
            float pitch = (float) -Math.toDegrees(Math.atan2(to.y, Math.sqrt(to.x * to.x + to.z * to.z)));
            pl.teleportTo(level, eye.x, eye.y - pl.getEyeHeight(), eye.z, yaw, pitch);
            say(c, String.format(Locale.ROOT, "Looking at the Mossback at %s from %.1f %.1f %.1f (%s)", m.blockPosition().toShortString(), eye.x, eye.y, eye.z, m.describe()));
            return 1;
        }
        c.getSource().sendFailure(Component.literal("No clear view of the Mossback at " + m.blockPosition().toShortString()));
        return 0;
    }

    /** Rotates v about the unit axis k by angle a (Rodrigues). */
    private static Vec3 rotate(Vec3 v, Vec3 k, double a) {
        double cos = Math.cos(a), sin = Math.sin(a);
        return v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1 - cos)));
    }

    private static int freeze(CommandContext<CommandSourceStack> c, boolean on) {
        List<MossbackEntity> all = near(c, 64);
        for (MossbackEntity m : all) m.setFrozen(on);
        say(c, (on ? "Froze " : "Let go of ") + all.size() + " Mossback" + (all.size() == 1 ? "" : "s"));
        return all.size();
    }

    private static int dens(CommandContext<CommandSourceStack> c, int radius, boolean go) {
        ServerLevel level = c.getSource().getLevel();
        Vec3 p = c.getSource().getPosition();
        ChunkPos centre = new ChunkPos(BlockPos.containing(p));
        record Found(BlockPos pos, MossbackDen.Tile tile) {}
        java.util.ArrayList<Found> found = new java.util.ArrayList<>();
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(centre.x + dx, centre.z + dz);   // loaded chunks only
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values())
                    if (be instanceof MossbackDen.Tile t) found.add(new Found(be.getBlockPos(), t));
            }
        found.sort(Comparator.comparingDouble(f -> f.pos.distToCenterSqr(p)));
        if (found.isEmpty()) { say(c, "No den within " + radius + " chunks."); return 0; }
        long now = level.getGameTime();
        if (go) {
            Found f = found.get(0);
            BlockPos at = f.pos;
            if (c.getSource().getEntity() != null)
                c.getSource().getEntity().teleportTo(at.getX() + 0.5, at.getY() + 0.1, at.getZ() + 0.5);
            say(c, "Den at " + at.toShortString() + " (" + level.getBiome(at).unwrapKey().map(k -> k.location().getPath()).orElse("?") + "): " + f.tile.describe(level, now));
            for (String line : f.tile.describeMembers(level)) say(c, "  " + line);
            return 1;
        }
        for (Found f : found) {
            BlockState den = level.getBlockState(f.pos);
            boolean frost = den.hasProperty(MossbackDen.FROST) && den.getValue(MossbackDen.FROST);
            say(c, String.format(Locale.ROOT, "%s, %.0f blocks, %s, %s den: %s", f.pos.toShortString(), Math.sqrt(f.pos.distToCenterSqr(p)),
                    level.getBiome(f.pos).unwrapKey().map(k -> k.location().getPath()).orElse("?"), frost ? "frost" : "moss",
                    f.tile.describe(level, now)));
            for (String line : f.tile.describeMembers(level)) say(c, "  " + line);
        }
        return found.size();
    }

    /** The hunting grounds round you, nearest first, and how each one's roamer stands. */
    private static int grounds(CommandContext<CommandSourceStack> c, int radius) {
        ServerLevel level = c.getSource().getLevel();
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        SurfaceOracle above = DeepWorld.oracle();
        if (t == null || above == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            c.getSource().sendFailure(Component.literal("No deep world here, so no hunting grounds."));
            return 0;
        }
        Vec3 p = c.getSource().getPosition();
        MossbackGrounds grounds = MossbackGrounds.of(t);
        List<MossbackGrounds.Ground> all = grounds.near(p.x, p.z, radius);
        say(c, String.format(Locale.ROOT, "%d hunting grounds within %d blocks; since the game started %d grounds' chunks made, %d roamers "
                        + "set down there (left for their dens to bring out: %d with no floor, %d with floors only in the Root Vaults or dripstone "
                        + "caves, %d with no room), %.1f ms a ground", all.size(), radius, MossbackGroundsFeature.GROUNDS.get(), MossbackGroundsFeature.PLACED.get(),
                MossbackGroundsFeature.NO_FLOOR.get(), MossbackGroundsFeature.SHUNNED_ONLY.get(), MossbackGroundsFeature.NO_ROOM.get(),
                MossbackGroundsFeature.NANOS.get() / 1e6 / Math.max(1, MossbackGroundsFeature.GROUNDS.get())));
        long found = MossbackEntity.ROUTES_FOUND.get(), none = MossbackEntity.ROUTES_NONE.get();
        say(c, String.format(Locale.ROOT, "Ways worked out through the caves since the game started: %d found, %d not, %d boxes looked at (%d a way)",
                found, none, MossbackEntity.ROUTE_BOXES.get(), MossbackEntity.ROUTE_BOXES.get() / Math.max(1, found + none)));
        if (all.isEmpty()) return 0;
        // the Mossbacks out in them now, by ground
        double reach = radius + MossbackGrounds.RADIUS + MossbackGrounds.STRAY_OUT + 32;
        java.util.Map<Long, MossbackEntity> out = new java.util.HashMap<>();
        for (MossbackEntity m : level.getEntities(EREntities.MOSSBACK.get(), new AABB(p, p).inflate(reach, 400, reach), m -> m.ground() != 0))
            out.merge(m.ground(), m, (a, b) -> a.position().distanceToSqr(p) <= b.position().distanceToSqr(p) ? a : b);
        DenRegistry reg = DenRegistry.get(level);
        long now = level.getGameTime();
        for (MossbackGrounds.Ground g : all) {
            int i = MossbackGrounds.idI(g.id()), j = MossbackGrounds.idJ(g.id());
            int y = grounds.height(g, above);
            Plans.Gate gate = g.gate();
            DenRegistry.Den den = reg.ofGate(g.gateKey());
            StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "(%d, %d) at %d %d %d, %.0f blocks%s; den gate %d %d %d%s",
                    i, j, g.x(), y, g.z(), g.distance(p.x, p.z), g.holds(p.x, p.z) ? " (you are in it)" : "",
                    (int) Math.floor(gate.ux), (int) Math.floor(gate.uFloor), (int) Math.floor(gate.uz), den == null ? ", den not seen yet" : ""));
            MossbackEntity m = out.get(g.id());
            DenRegistry.Member holder = den == null ? null : den.holder(g.id());
            if (m != null) {
                line.append(String.format(Locale.ROOT, "; its Mossback at %s (%s), %.0f from the middle, %s%s",
                        m.blockPosition().toShortString(), level.getBiome(m.blockPosition()).unwrapKey().map(k -> k.location().getPath()).orElse("?"),
                        g.distance(m.getX(), m.getZ()), STATES[Math.max(0, Math.min(STATES.length - 1, m.state()))],
                        m.denGuessed() ? ", not checked in yet" : m.hasGround() && m.carrying() ? ", carrying " + m.carried() : ""));
            } else if (holder != null) {
                line.append("; held by ").append(holder.id.toString(), 0, 8)
                        .append(holder.last != null ? ", last seen at " + holder.last.toShortString() : "")
                        .append(holder.missing > 0 ? ", missed " + holder.missing + " times" : "");
            } else if (den != null && den.vacant.containsKey(g.id())) {
                long due = den.vacant.get(g.id());
                line.append(due <= now ? "; owed a roamer now" : String.format(Locale.ROOT, "; owed a roamer in %d s", (due - now) / 20));
            } else if (den != null) {
                Integer seen = den.unseen.get(g.id());
                line.append("; no roamer checked in").append(seen != null ? ", watched " + seen + " of " + MossbackDen.CLAIM_TICKS + " ticks" : "");
            }
            say(c, line.toString());
        }
        return all.size();
    }

    /** Works out the way from the nearest Mossback with a den to that den there and then, and says how it went. */
    private static int route(CommandContext<CommandSourceStack> c, int boxes, float weight, int margin, int up) {
        List<MossbackEntity> all = near(c, 96);
        MossbackEntity m = all.stream().filter(e -> e.den() != null).findFirst().orElse(null);
        if (m == null) { c.getSource().sendFailure(Component.literal("No Mossback with a den within 96 blocks.")); return 0; }
        BlockPos den = m.den();
        int sx = Mth.floor(m.getX() - 0.5), sy = Mth.floor(m.getY() + 0.05), sz = Mth.floor(m.getZ() - 0.5);
        com.explorationremix.creature.climb.CaveRoute r = CaveRoute.toward(
                ClimbNodeEvaluator.routeCells(m.level()), sx, sy, sz, den.getX(), den.getY(), den.getZ(),
                2.5, 2, m.level().getMinBuildHeight(), boxes, weight, margin, up);
        long t0 = System.nanoTime();
        CaveRoute.Status st = r.step(Integer.MAX_VALUE);
        double ms = (System.nanoTime() - t0) / 1e6;
        int[] path = r.path();
        double[] n = r.nearest();
        say(c, String.format(Locale.ROOT, "From %d %d %d to its den at %s (%.0f blocks straight): %s%s, %d boxes long, %d looked at in %.0f ms%s; "
                        + "nearest it came: %.0f %.0f %.0f, %.0f off", sx, sy, sz, den.toShortString(), Math.sqrt(den.distToCenterSqr(m.position())), st,
                r.ranOut() ? " (ran out of boxes it may look at)" : st == CaveRoute.Status.NONE ? " (no more ways to try)" : "",
                path.length / 3, r.expanded(), ms, r.sawUnloaded() ? ", some of it in chunks not loaded" : "", n[0], n[1], n[2], n[3]));
        return st == CaveRoute.Status.FOUND ? 1 : 0;
    }

    /** For every roamer with a ground round you: whether a way home is found, and a tally. */
    private static int routes(CommandContext<CommandSourceStack> c, int radius) {
        List<MossbackEntity> all = near(c, radius).stream().filter(m -> m.den() != null && m.ground() != 0).toList();
        int found = 0, cut = 0, unsure = 0;
        long t0 = System.nanoTime();
        for (MossbackEntity m : all) {
            BlockPos den = m.den();
            int sx = Mth.floor(m.getX() - 0.5), sy = Mth.floor(m.getY() + 0.05), sz = Mth.floor(m.getZ() - 0.5);
            com.explorationremix.creature.climb.CaveRoute r = CaveRoute.toward(
                    ClimbNodeEvaluator.routeCells(m.level()), sx, sy, sz, den.getX(), den.getY(), den.getZ(),
                    2.5, 2, m.level().getMinBuildHeight(), 300_000, 1.5F, 60, 60);
            CaveRoute.Status st = r.step(Integer.MAX_VALUE);
            String how;
            if (st == CaveRoute.Status.FOUND) { found++; how = "found, " + r.path().length / 3 + " boxes long"; }
            else if (r.cutOff()) { cut++; how = "cut off"; }
            else { unsure++; how = r.ranOut() ? "ran out" : r.sawUnloaded() ? "chunks not loaded" : "cave goes on past the edge"; }
            say(c, String.format(Locale.ROOT, "%s at %d %d %d, %.0f from its den %s: %s (%d looked at)", m.getUUID().toString().substring(0, 8),
                    sx, sy, sz, Math.sqrt(den.distToCenterSqr(m.position())), den.toShortString(), how, r.expanded()));
        }
        say(c, String.format(Locale.ROOT, "%d roamers: %d found a way home, %d cut off, %d could not tell (%.0f ms in all)", all.size(), found, cut, unsure,
                (System.nanoTime() - t0) / 1e6));
        return found;
    }
}
