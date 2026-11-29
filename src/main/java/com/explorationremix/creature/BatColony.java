package com.explorationremix.creature;

import com.explorationremix.creature.bat.BatFlock;
import com.explorationremix.creature.bat.BatRules;
import com.explorationremix.creature.bat.FleeRoute;
import com.explorationremix.creature.bat.Roosts;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Cave Bats (0.25.2): one entity is a whole colony of them, 20 to 40 ({@link BatRules#colonySize}), hanging packed
 * close from a high cave ceiling in the Upper Caves. The prey alarm of Taran's first brief: a Mossback on the move
 * sends the colony off the rock while the lizard is still crossing the cave ({@link BatRules#HUNTER} blocks, more
 * running, measured to the nearest bat; one lying still in the plants goes unseen), so a rush of wings down the tunnel
 * and a river of bats pouring past tell the player a hunter is coming before they see it. A player only startles a
 * colony up close ({@link BatRules#PLAYER}, as vanilla's bats wake), so a colony bursting further off than that means
 * something else is moving.
 *
 * <p>The server moves only the colony's centre. Startled, it flies hard away from whatever startled it, a hop at a time
 * through the open air of the caves (each hop in clear sight of the last), until it is {@link #GOAL_MIN} to
 * {@link #GOAL_MAX} blocks off; it circles there a few seconds, then finds a ceiling near by and hangs from it. Once its
 * home roost is safe again (no Mossback near it, no player right under it) it flies back the way it came, along the
 * path it kept of its flight, and hangs at home again (Taran's card pick: back home once it's gone). On each client the
 * bats themselves ({@link BatFlock}) let go in a wave from the side nearest the threat, stream along the centre's path
 * as a ribbon, wheel round while the colony circles, and fly up one by one to hang from the ceiling's real faces
 * ({@link Roosts}).
 *
 * <p>It is no mob: it has no health, never blocks anyone, is not pushed, sets off nothing, and an arrow flies through
 * it; a hit or a blast only bursts it off its roost. Its type is MISC, as a firefly swarm's is: it counts against no mob
 * cap (an ambient one would crowd vanilla's lone bats out, which Taran's card leaves be) and wants no attributes.
 *
 * <p>The colonies set down with the world ({@link BatHomes}, world.feature.CaveBatsFeature) and those the spawner brings
 * out in caves made before 0.25.2 ({@link BatSpawner}) are {@link #kept()}: they stay for good. With no player within
 * {@link #REST_RANGE} a kept colony rests on its roost, its ticks skipped; one away from home when the last player goes
 * is back on its home roost when the next one comes. Any other colony (one a command made without {@code kept}) goes
 * away as ambient mobs do once no player has been near it a while.
 */
public class BatColony extends Entity {
    // ------------------------------------------------------------------------------------------------ tuning
    /** The most bats one colony holds. */
    public static final int MAX_COUNT = BatFlock.MAX;
    /** The centre's speeds (blocks a tick): fleeing, flying home, flying in to a roost, drifting as it circles. */
    static final double FLEE_SPEED = 0.3, HOME_SPEED = 0.17, APPROACH_SPEED = 0.15, MILL_DRIFT = 0.025;
    /** How much of the way to its wanted motion the centre turns a tick (the stream bends round with it). */
    static final double STEER = 0.2;
    /** Each hop goes this far (a hop away as little as {@link #HOP_SHORT}), and the next is chosen this near the last. */
    static final double HOP_MIN = 5.0, HOP_MAX = 10.0, HOP_REACHED = 1.6, HOP_SHORT = 3.0;
    /**
     * Fleeing, a hop scores what it gains from the threat across the floor and this much of what it gains from where
     * the colony went up (once clear of the threat, it is getting far from its roost that keeps the stream going).
     */
    static final double FROM_WEIGHT = 0.35;
    /**
     * Startled, it flies until this far from where it went up, across the floor (card: stream away 20 to 40 blocks), and at least
     * {@link #CLEAR_OF} from what startled it, or this long (ticks) at most.
     */
    public static final double GOAL_MIN = 20.0, GOAL_MAX = 40.0, CLEAR_OF = BatRules.HUNTER_RUN + 4.0;
    static final int FLEE_FLIGHT = 320;
    /** Following its way out: the furthest of the next this many points in clear sight within this is made for. */
    static final int ROUTE_LOOK = 8;
    static final double ROUTE_SIGHT = 12.0;
    /** Rock in its way this many times since it last made a point of its way out: a new way from where it is. */
    static final int ROUTE_BLOCKED = 3;
    /** Random hops tried for each hop away: this many mostly away from the threat, and as many again all round. */
    static final int FLEE_TRIES = 18;
    /** The flight over, it circles this long (ticks) before it looks for somewhere to hang. */
    static final int MILL_MIN = 40, MILL_MAX = 100;
    /** It looks for a ceiling within this of where it circles, this often (ticks), and gives up one it cannot reach in this long. */
    static final int ROOST_REACH = 8, ROOST_LOOK = 10, APPROACH_TICKS = 200;
    /** Columns tried for each look, and how far up each is looked along. */
    static final int ROOST_TRIES = 24, ROOST_UP = 12;
    /** A ceiling to hang from has at least this much open air under it, and this many faces of ceiling round it. */
    static final int ROOST_DROP = 3, ROOST_PATCH = 5;
    /** Looks that find nowhere to hang, before it moves on a little; and before it gives up and flies home anyway. */
    static final int WANDER_AFTER = 4, GIVE_UP_AFTER = 30;
    /**
     * Hung up away from home, it looks every {@link #HOME_LOOK} ticks, from {@link #HOME_AFTER} on, whether home is safe
     * (no Mossback within {@link #HOME_CLEAR}, no player within {@link #HOME_PLAYER}); after {@link #HOME_TRIES} looks
     * that find it not, where it hangs is its home now.
     */
    static final int HOME_AFTER = 400, HOME_LOOK = 40, HOME_TRIES = 45;
    static final double HOME_CLEAR = BatRules.HUNTER + 4.0, HOME_PLAYER = BatRules.PLAYER + 3.0;
    /** On its way home: a point of its path is made for if it lies in sight within this; and it gives up after this long. */
    static final double PATH_SIGHT = 24.0;
    static final int HOMING_MAX = 1200;
    /** Its path from home: a point each time it has flown this far from the last; at most this many. */
    static final double PATH_STEP = 3.0, PATH_SHORTCUT = 16.0;
    static final int PATH_MAX = 64;
    /** In the air, a Mossback on the move within this (in sight) turns it away again. */
    static final double FLY_SHY = 8.0;
    /** Its roost keeps this far from players it would startle at once, beyond the patch its bats cover. */
    static final double ROOST_SHY = BatRules.PLAYER_RUN + 2.0;
    /** Half the box's height: the box sits round the centre. */
    static final double HALF = 0.3;
    /** Drawn within this many blocks (times the view-distance scale): small dark bats are lost further off. */
    static final double SEEN_FROM = 80.0;
    /**
     * A kept colony with no player (any kind, a spectator too) within this rests: hanging on its roost, its ticks
     * skipped; away from home, it goes home first. Players are looked for every {@link #REST_LOOK} ticks.
     */
    public static final double REST_RANGE = 64.0;
    static final int REST_LOOK = 20;
    /**
     * A colony set down with the world that no player has met yet gives way to one within {@link #APART} in sight of it
     * that outranks it ({@link #giveWay}), looking every {@link #APART_LOOK} ticks; a player within {@link #MET_RANGE}
     * meets it, and from then on it stays.
     */
    static final double APART = 28.0, MET_RANGE = 48.0;
    static final int APART_LOOK = 40;
    /** How many set-down colonies gave way to another since the game started (for /remix bats homes). */
    public static final java.util.concurrent.atomic.AtomicLong GAVE_WAY = new java.util.concurrent.atomic.AtomicLong();
    /** As ambient mobs: gone at once with no player within {@link #DESPAWN_FAR}, in time with none within {@link #DESPAWN_NEAR}. */
    static final double DESPAWN_FAR = 128.0, DESPAWN_NEAR = 32.0;
    /**
     * The sounds' reach (blocks): the burst off the roost (card: 40), the stream going by, and the chitter of a colony
     * overhead (card: 12, played while a player is within it). A sound's reach is sixteen blocks times its volume.
     */
    static final float BURST_REACH = 40.0F, FLIGHT_REACH = 24.0F, HOME_FLIGHT_REACH = 16.0F;
    static final double CHITTER_NEAR = 12.0;
    /** The chitter every so often (ticks), and the stream's rush of wings every so often while it flees. */
    static final int CHITTER_MIN = 120, CHITTER_MAX = 400, FLIGHT_MIN = 16, FLIGHT_MAX = 26;
    /** Hanging, the bats still in the air circle this far under the roost. */
    static final double MILL_UNDER = 1.4;
    /** Bodies further than this beyond the colony's reach are not looked at by its bats. */
    static final double BODY_REACH = 4.0;

    // ------------------------------------------------------------------------------------------------ synced
    private static final EntityDataAccessor<Boolean> DATA_LANDED = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.BOOLEAN);
    /** The open block under the ceiling it hangs from. */
    private static final EntityDataAccessor<BlockPos> DATA_ANCHOR = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Integer> DATA_COUNT = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SEED = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.INT);
    /** How many times it has been startled off its roost or turned in the air, and from where (the clients flush the flock on each). */
    private static final EntityDataAccessor<Integer> DATA_FLUSHES = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_FLUSH_FROM = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.VECTOR3);
    /** How many times it has been struck, and from where (every bat lets go at once). */
    private static final EntityDataAccessor<Integer> DATA_SCATTERS = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_STRIKE = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.VECTOR3);
    /** How its bats fly: BatFlock's STREAM, MILL or CRUISE. */
    private static final EntityDataAccessor<Byte> DATA_FLIGHT = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.BYTE);

    // ------------------------------------------------------------------------------------------------ server
    @Nullable private BlockPos home;          // the roost it lives on, and goes back to
    private final List<Vec3> path = new ArrayList<>();   // its way from home to where it is, point by point
    @Nullable private Vec3 target;            // the point the centre flies to
    private int retarget;
    private Vec3 drift = Vec3.ZERO;           // the centre's motion (blocks a tick)
    // startled: by whom (and where they were, should they go), how far from them it wants to be, how long it has flown
    @Nullable private UUID threat;
    @Nullable private Vec3 startledFrom;
    private double goal;
    private int fleeTicks;
    private final List<Vec3> route = new ArrayList<>();   // its way out (FleeRoute), point by point
    private int blocked;                      // rock in its way since it last made a point of its way out
    // after a flight: circling round millAt, then flying in to hang at landPos
    @Nullable private Vec3 millAt;
    private int millTicks;
    @Nullable private BlockPos landPos;
    @Nullable private Vec3 landAt;
    private int approachTicks, roostFails;
    // away from home: how long it has hung elsewhere, the looks that found home unsafe; flying home along its path
    private int awayTicks, homeFails;
    private boolean homing;
    private int homingTicks;
    private int flightTicks, chitterIn = CHITTER_MIN, flightSoundIn;
    @Nullable private Vec3 fledFrom;          // where the centre was when it last went up (its flight is measured from there)
    private long wentUp = Long.MIN_VALUE;     // the game time it was last startled or struck (for /remix bats view)
    private int farTicks;
    private boolean kept, alone, resting;
    /** Set down with the world and no player has come near it yet (see {@link #giveWay}). */
    private boolean unmet;
    /** Unmet, it has looked round and found no colony near that outranks it: those it outranks give way to it now. */
    private boolean stands;

    // ------------------------------------------------------------------------------------------------ client
    @Nullable private BatFlock flock;
    private int flockSeed, seenFlushes, seenScatters;
    private boolean wasLanded, firstSight;
    @Nullable private BlockPos roostedAt;     // the anchor its bats were given points round (null while they fly)
    private int settleWait;
    private List<Roosts.Spot> spots = List.of();
    private int[] spotOrder = new int[0];
    private double lerpX, lerpY, lerpZ;
    private int lerpSteps;

    public BatColony(EntityType<? extends BatColony> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        if (!level.isClientSide) {
            entityData.set(DATA_SEED, random.nextInt());
            setCount(BatRules.colonySize(random.nextDouble()));
        }
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_LANDED, false);
        entityData.define(DATA_ANCHOR, BlockPos.ZERO);
        entityData.define(DATA_COUNT, BatRules.MIN);
        entityData.define(DATA_SEED, 0);
        entityData.define(DATA_FLUSHES, 0);
        entityData.define(DATA_FLUSH_FROM, new Vector3f());
        entityData.define(DATA_SCATTERS, 0);
        entityData.define(DATA_STRIKE, new Vector3f());
        entityData.define(DATA_FLIGHT, BatFlock.MILL);
    }

    /**
     * A colony of {@code count} bats (at most {@link #MAX_COUNT}) hanging from the ceiling over the open block
     * {@code anchor}, its home there, added to the level; {@code kept}, it stays for good. Null when there is no
     * ceiling to hang from there or the level would not take it.
     */
    @Nullable
    public static BatColony spawn(ServerLevel level, BlockPos anchor, int count, boolean kept) {
        if (count <= 0 || !ceiling(level, anchor)) return null;
        BatColony c = EREntities.BAT_COLONY.get().create(level);
        if (c == null) return null;
        c.setCount(count);
        c.hangAt(anchor);
        c.home = anchor.immutable();
        c.kept = kept;
        return level.addFreshEntity(c) ? c : null;
    }

    /**
     * Sets it down while its chunk is being made (world.feature.CaveBatsFeature), where the level is not to be read:
     * {@code count} bats drawn from {@code seed}, hanging at home from the ceiling over {@code anchor}. It stays for good.
     */
    public void setDownAtGeneration(BlockPos anchor, int count, int seed) {
        setCount(count);
        entityData.set(DATA_SEED, seed);
        hangAt(anchor);
        home = anchor.immutable();
        kept = true;
        unmet = true;
    }

    // ------------------------------------------------------------------------------------------------ the contract

    /** Whether it hangs on its roost. */
    public boolean landed() { return entityData.get(DATA_LANDED); }
    /** How many bats it has. */
    public int count() { return entityData.get(DATA_COUNT); }
    /** The open block under the ceiling it hangs from (meaningful while it hangs). */
    public BlockPos anchor() { return entityData.get(DATA_ANCHOR); }
    /** The seed every client builds its bats from. */
    public int seed() { return entityData.get(DATA_SEED); }
    /** How its bats fly now (BatFlock's STREAM, MILL or CRUISE). */
    public byte flight() { return entityData.get(DATA_FLIGHT); }
    /** The colony's centre: the middle of its box (hanging, just under its ceiling). */
    public Vec3 centre() { return position().add(0.0, HALF, 0.0); }
    /** The roost it lives on (null only before its first tick when made without one). */
    @Nullable public BlockPos home() { return home; }
    /** Whether it hangs at home. */
    public boolean atHome() { return landed() && home != null && home.equals(anchor()); }
    /** Whether it lives here for good: set down with the world, or brought out by the spawner. */
    public boolean kept() { return kept; }
    /** Server: hanging on its roost with no player near ({@link #REST_RANGE}), its ticks skipped. */
    public boolean resting() { return resting; }
    /** Whether it is flying off from a fright. */
    public boolean startled() { return startledFrom != null; }
    /** Whether it is on its way home. */
    public boolean homing() { return homing; }

    private void setCount(int n) { entityData.set(DATA_COUNT, Mth.clamp(n, 1, MAX_COUNT)); }
    private void setCentre(Vec3 c) { setPos(c.x, c.y - HALF, c.z); }
    private void setFlight(byte f) { if (flight() != f) entityData.set(DATA_FLIGHT, f); }

    /** Where the centre sits as the colony hangs from the ceiling over {@code anchor}: high in the open block, under the rock. */
    public static Vec3 roostPoint(BlockPos anchor) {
        return new Vec3(anchor.getX() + 0.5, anchor.getY() + 0.62, anchor.getZ() + 0.5);
    }

    /** Hangs it at once from the ceiling over {@code anchor}. */
    private void hangAt(BlockPos anchor) {
        Vec3 c = roostPoint(anchor);
        moveTo(c.x, c.y - HALF, c.z, 0.0F, 0.0F);
        entityData.set(DATA_ANCHOR, anchor.immutable());
        entityData.set(DATA_LANDED, true);
        setFlight(BatFlock.MILL);
        drift = Vec3.ZERO;
    }

    /** The patch its bats hang in reaches about this far from the anchor's middle. */
    public double extent() { return BatRules.patchExtent(count()); }

    // ------------------------------------------------------------------------------------------------ startled

    /**
     * {@code by} startled it: off its roost if it hangs (its bats in a wave from the side nearest {@code by}, with a
     * rush of wings heard far down the tunnels), or away again if it flies; then it flies hard away from {@code by}
     * until it has come {@link #GOAL_MIN} to {@link #GOAL_MAX} blocks from where it went up, well clear of it.
     */
    public void startle(Entity by) {
        if (level().isClientSide || isRemoved()) return;
        fleeFrom(by.getEyePosition(), by, false);
    }

    /** Something struck at it from {@code from}: every bat lets go at once, and the colony flies off. */
    public void scatter(Vec3 from, @Nullable Entity by) {
        if (level().isClientSide || isRemoved()) return;
        fleeFrom(from, by, true);
    }

    private void fleeFrom(Vec3 from, @Nullable Entity by, boolean struck) {
        boolean wasLanded = landed();
        if (level().getGameTime() <= watchUntil) {
            double d = by instanceof MossbackEntity ? flat(by.getBoundingBox(), centre()) - (wasLanded ? extent() : 0.0)
                    : by != null ? Math.sqrt(by.getBoundingBox().distanceToSqr(centre())) - (wasLanded ? extent() : 0.0) : from.distanceTo(centre());
            note(String.format(Locale.ROOT, "%s by %s %.1f blocks off%s (moving %.2f a tick)%s", struck ? "struck at" : wasLanded ? "startled off its roost" : "turned away",
                    who(by), d, by instanceof MossbackEntity ? String.format(Locale.ROOT, " across, %.1f under", -rise(by.getBoundingBox(), centre())) : "",
                    by != null ? moved(by) : 0.0, wasLanded ? (atHome() ? ", from home" : ", away from home") : ""));
        }
        if (wasLanded || fledFrom == null) fledFrom = centre();
        wentUp = level().getGameTime();
        Vector3f f = new Vector3f((float) from.x, (float) from.y, (float) from.z);
        if (struck) {
            entityData.set(DATA_STRIKE, f);
            entityData.set(DATA_SCATTERS, entityData.get(DATA_SCATTERS) + 1);
        } else {
            entityData.set(DATA_FLUSH_FROM, f);
            entityData.set(DATA_FLUSHES, entityData.get(DATA_FLUSHES) + 1);
        }
        if (wasLanded) leaveRoost();
        abandonLanding();
        homing = false;
        millTicks = 0;
        millAt = null;
        threat = by != null ? by.getUUID() : null;
        startledFrom = by != null ? by.position() : from;
        goal = GOAL_MIN + random.nextDouble() * (GOAL_MAX - GOAL_MIN);
        fleeTicks = 0;
        planRoute(centre());
        target = route.isEmpty() ? fleeHop(centre(), startledFrom) : nextOnRoute(centre());
        retarget = target == null ? 5 : 50;
        setFlight(BatFlock.STREAM);
        flightSoundIn = 8 + random.nextInt(6);
        if (wasLanded || struck) {
            // the burst off the rock: louder and lower for a bigger colony, heard far down the tunnels
            float size = Math.min(1.0F, count() / (float) BatRules.MAX);
            level().playSound(null, getX(), getY() + HALF, getZ(), ERSounds.BAT_BURST.get(), SoundSource.NEUTRAL,
                    BURST_REACH / 16.0F, 1.1F - 0.18F * size + (random.nextFloat() - 0.5F) * 0.08F);
        }
    }

    /** Off the roost: the centre drops a little under it, and it remembers the way from home if it left from there. */
    private void leaveRoost() {
        if (atHome() || path.isEmpty()) {
            path.clear();
            if (home != null) path.add(roostPoint(home));
        }
        entityData.set(DATA_LANDED, false);
        drift = new Vec3(0.0, -0.06, 0.0);
        flightTicks = 0;
        awayTicks = 0;
        homeFails = 0;
    }

    // ------------------------------------------------------------------------------------------------ what it is not

    @Override public boolean isPickable() { return !isRemoved(); }      // a swing at it bursts it (see hurt)
    @Override public boolean canBeHitByProjectile() { return false; }  // an arrow flies through
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean canChangeDimensions() { return false; }

    @Override
    public AABB getBoundingBoxForCulling() {
        return getBoundingBox().inflate(landed() ? Roosts.REACH + 1.0 : 9.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double r = SEEN_FROM * getViewScale();
        return d < r * r;
    }

    /** A hit does it no harm: it bursts away from whatever struck it. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source)) return false;
        Entity direct = source.getDirectEntity();
        Vec3 from = direct != null ? direct.getEyePosition() : source.getSourcePosition();
        if (from != null) scatter(from, source.getEntity());
        return false;
    }

    @Override
    public void checkDespawn() {
        if (kept) return;
        Player p = level().getNearestPlayer(this, -1.0);
        if (p == null) return;
        double d = p.distanceToSqr(this);
        if (d > DESPAWN_FAR * DESPAWN_FAR) { discard(); return; }
        if (d > DESPAWN_NEAR * DESPAWN_NEAR) {
            if (++farTicks > 600 && random.nextInt(800) == 0) discard();
        } else {
            farTicks = 0;
        }
    }

    // ------------------------------------------------------------------------------------------------ the server's tick

    @Override
    public void tick() {
        if (!level().isClientSide && unmet && giveWay()) return;
        if (!level().isClientSide && restingNow()) return;
        super.tick();
        if (level().isClientSide) {
            clientTick();
            return;
        }
        if (home == null && landed()) home = anchor();
        if (landed()) roostTick();
        else flyTick();
    }

    /**
     * Server: whether it rests this tick: kept, hanging, and no player within {@link #REST_RANGE} at the last look. A
     * kept colony away from home when that look finds nobody near goes home at once (nobody sees it go), and one in the
     * air hangs up on the nearest ceiling it finds.
     */
    private boolean restingNow() {
        if (!kept || isRemoved()) return resting = false;
        if ((tickCount + getId()) % REST_LOOK == 0) {
            alone = !playerWithin(REST_RANGE);
            if (alone && !atHome()) goHomeUnseen();
        }
        return resting = alone && landed();
    }

    /**
     * Server, for a colony set down with the world that no player has met: whether it gave way (and is gone) to another
     * colony within {@link #APART} in clear sight of it that outranks it: one a player has met, the spawner's or a
     * command's, or another set down unmet whose home ranks higher ({@link #rank}). The chunks' tallest ceilings often
     * fall close together in one big cave; this leaves it one or two colonies (Taran's card pick) whatever order its
     * chunks were made in. It gives way only to one that {@link #stands} (an unmet one may yet give way itself), so in
     * a chain of three the last is not lost to the middle one that gives way to the first. Only ever one no player has
     * seen, long before one comes near.
     */
    private boolean giveWay() {
        if ((level().getGameTime() + getId()) % APART_LOOK != 0) return false;
        if (playerWithin(MET_RANGE)) {
            unmet = false;
            return false;
        }
        Vec3 c = centre();
        boolean waiting = false;
        for (BatColony o : level().getEntitiesOfClass(BatColony.class, new AABB(c, c).inflate(APART), e -> e != this && e.isAlive())) {
            if (!o.outranks(this)) continue;
            Vec3 oc = o.centre();
            if (oc.distanceToSqr(c) > APART * APART || !inSightLoaded(c, oc)) continue;
            if (o.unmet && !o.stands) {
                waiting = true;
                continue;
            }
            note(String.format(Locale.ROOT, "gives way to the colony at %.1f %.1f %.1f (%.1f blocks off, in sight)", oc.x, oc.y, oc.z, oc.distanceTo(c)));
            GAVE_WAY.incrementAndGet();
            discard();
            return true;
        }
        if (!waiting) stands = true;
        return false;
    }

    /** Whether it outranks {@code other} (an unmet colony set down with the world) in {@link #giveWay}. */
    private boolean outranks(BatColony other) {
        if (!unmet) return true;
        long a = rank(), b = other.rank();
        return a != b ? a > b : getUUID().compareTo(other.getUUID()) > 0;
    }

    /** Its rank among unmet colonies: drawn from its home, so the same colonies stay whatever order they loaded in. */
    private long rank() {
        BlockPos h = home != null ? home : anchor();
        long k = h.asLong() * 0x9E3779B97F4A7C15L;
        k ^= k >>> 31;
        k *= 0x7FB5D329728EA185L;
        return k ^ (k >>> 27);
    }

    /**
     * Two roosts in one cave: a clear line between their centres, or between points a little under each (a ceiling
     * that sags between them hides the one from the other at the rock). False while any chunk between is unloaded.
     */
    private boolean inSightLoaded(Vec3 a, Vec3 b) {
        BlockPos lo = BlockPos.containing(Math.min(a.x, b.x), Math.min(a.y, b.y) - 3.0, Math.min(a.z, b.z));
        BlockPos hi = BlockPos.containing(Math.max(a.x, b.x), Math.max(a.y, b.y), Math.max(a.z, b.z));
        if (!level().hasChunksAt(lo, hi)) return false;
        if (clear(a, b)) return true;
        Vec3 a2 = a.add(0.0, -2.5, 0.0), b2 = b.add(0.0, -2.5, 0.0);
        return open(level(), BlockPos.containing(a2)) && open(level(), BlockPos.containing(b2)) && clear(a2, b2);
    }

    private void goHomeUnseen() {
        note("nobody near: home unseen");
        if (home != null && level().isLoaded(home) && ceiling(level(), home)) {
            clearFlight();
            hangAt(home);
            path.clear();
            awayTicks = 0;
            return;
        }
        if (landed()) return;
        // home is gone: the nearest ceiling it can find is home now
        BlockPos p = findRoost(centre(), ROOST_REACH + 4, false);
        if (p == null) return;
        clearFlight();
        hangAt(p);
        home = p.immutable();
        path.clear();
    }

    private void clearFlight() {
        abandonLanding();
        startledFrom = null;
        threat = null;
        homing = false;
        millTicks = 0;
        millAt = null;
        target = null;
    }

    private boolean playerWithin(double range) {
        Vec3 c = centre();
        for (Player p : level().players()) if (p.distanceToSqr(c) < range * range) return true;
        return false;
    }

    private void roostTick() {
        if (tickCount % 2 == 0) {
            Player p = startlingPlayer();
            if (p != null) { startle(p); return; }
            LivingEntity h = startlingHunter();
            if (h != null) { startle(h); return; }
        }
        if ((tickCount + getId()) % 20 == 0 && !roostHolds(anchor())) { takeOff(); return; }
        chitter();
        if (home != null && !home.equals(anchor())) {
            awayTicks++;
            if (awayTicks >= HOME_AFTER && (tickCount + getId()) % HOME_LOOK == 0) {
                if (homeSafe()) startHome();
                else if (++homeFails > HOME_TRIES) {
                    // home stays unsafe: here is home now
                    home = anchor();
                    path.clear();
                    awayTicks = 0;
                }
            }
        }
    }

    /** Hanging, with a player close under it: now and then the colony's thin chittering. */
    private void chitter() {
        if (--chitterIn > 0) return;
        chitterIn = CHITTER_MIN + random.nextInt(CHITTER_MAX - CHITTER_MIN + 1);
        Vec3 c = centre();
        Player p = level().getNearestPlayer(c.x, c.y, c.z, CHITTER_NEAR, EntitySelector.NO_SPECTATORS);
        if (p == null) return;
        level().playSound(null, c.x, c.y, c.z, ERSounds.BAT_CHITTER.get(), SoundSource.NEUTRAL, 0.5F,
                0.95F + random.nextFloat() * 0.12F);
    }

    /** Off the roost calmly (its ceiling went, or it goes home): its bats let go one after another. */
    private void takeOff() {
        note("its ceiling went: off calmly");
        leaveRoost();
        clearFlight();
        millAt = centre();
        millTicks = 20;
        setFlight(BatFlock.MILL);
    }

    /** Home is safe: no Mossback near it (still or not: one lying in wait keeps it away), no player right under it. */
    private boolean homeSafe() {
        if (home == null || !level().isLoaded(home) || !ceiling(level(), home)) return false;
        Vec3 h = roostPoint(home);
        if (mossbackAround(h, HOME_CLEAR + extent())) return false;
        Player p = level().getNearestPlayer(h.x, h.y, h.z, HOME_PLAYER + 2.0, EntitySelector.NO_SPECTATORS);
        return p == null || p.getBoundingBox().distanceToSqr(h) > HOME_PLAYER * HOME_PLAYER;
    }

    private void startHome() {
        note("flying home to " + (home != null ? home.toShortString() : "?") + " along " + path.size() + " points");
        leaveRoost();
        clearFlight();
        homing = true;
        homingTicks = 0;
        setFlight(BatFlock.CRUISE);
        flightSoundIn = 10;
    }

    /** For /remix bats home: off home now along its path, whatever is near home. False when it is at home or has none. */
    public boolean flyHome() {
        if (home == null || atHome()) return false;
        startHome();
        return true;
    }

    // ------------------------------------------------------------------------------------------------ in the air

    private void flyTick() {
        flightTicks++;
        if (retarget > 0) retarget--;
        Vec3 c = centre();
        // a Mossback on the move close by turns it away again
        if (tickCount % 4 == 0) {
            LivingEntity h = hunterNear(c, FLY_SHY);
            if (h != null && (startledFrom == null || h.position().distanceToSqr(c) + 1.0 < startledFrom.distanceToSqr(c))) {
                fleeFrom(h.getEyePosition(), h, false);
                return;
            }
        }
        if (startledFrom != null) fleeing(c);
        else if (homing) homingTick(c);
        else if (landAt == null) {
            // moving on from where it found nowhere to hang: there, it circles a little and looks again
            if (target != null && c.distanceToSqr(target) < HOP_REACHED * HOP_REACHED) {
                millAt = target;
                target = null;
                millTicks = 20 + random.nextInt(20);
                setFlight(BatFlock.MILL);
            }
            if (millTicks > 0) millTicks--;
            else if (target == null && (tickCount + getId()) % ROOST_LOOK == 0) planRoost(c);
        }
        if (landAt != null) {
            target = landAt;
            if (++approachTicks > APPROACH_TICKS) { abandonLanding(); roostFails++; }
        }
        steer(c);
        flightSound();
    }

    /** The centre's motion this tick: towards its target (or round where it circles), turning a share of the way. */
    private void steer(Vec3 c) {
        Vec3 aim = target != null ? target : millAt;
        double speed = startledFrom != null ? FLEE_SPEED : homing || (target != null && landAt == null) ? HOME_SPEED
                : landAt != null ? APPROACH_SPEED : MILL_DRIFT;
        Vec3 want = Vec3.ZERO;
        if (aim != null) {
            Vec3 to = aim.subtract(c);
            double d = to.length();
            if (landAt != null) speed = Math.min(speed, 0.03 + d * 0.08);     // slowing in to the roost
            if (millAt != null && target == null) speed = Math.min(speed, d * 0.05);
            if (d > 1.0E-4) want = to.scale(Math.min(speed, d) / d);
        }
        drift = drift.add(want.subtract(drift).scale(STEER));
        Vec3 next = c.add(drift);
        BlockPos here = BlockPos.containing(c);
        if (open(level(), here) && !open(level(), BlockPos.containing(next))) {
            // rock ahead: back off, and a new way at once
            drift = drift.scale(-0.3);
            if (landAt != null) { abandonLanding(); roostFails++; }
            if (startledFrom != null) blocked++;
            target = null;
            retarget = 0;
            return;
        }
        if (!open(level(), here)) next = c.add(0.0, 0.06, 0.0).add(drift);   // shut in: it works its way out
        setCentre(next);
        record(next);
        if (landAt != null && landPos != null && next.distanceToSqr(landAt) < 0.35 * 0.35) land();
    }

    /**
     * Startled: along its way out ({@link #planRoute}) until it is {@link #goal} blocks from where it went up (across
     * the floor) and {@link #CLEAR_OF} from the threat; with no way planned, or past its end, away from the threat a
     * hop at a time; or until the flight is long enough.
     */
    private void fleeing(Vec3 c) {
        fleeTicks++;
        Entity t = threat != null && level() instanceof ServerLevel l ? l.getEntity(threat) : null;
        if (t != null && t.isAlive() && t.level() == level()) startledFrom = t.position();
        if (fleeTicks > FLEE_FLIGHT) { endFlight(); return; }
        if (!route.isEmpty()) {
            if (blocked >= ROUTE_BLOCKED) planRoute(c);     // pushed off its way: a new way from here
            if (target == null || retarget <= 0 || c.distanceToSqr(target) < HOP_REACHED * HOP_REACHED) {
                target = nextOnRoute(c);
                retarget = target == null ? 0 : 50;
            }
            if (target != null) return;
        }
        double flown = flatDistance(c, fledFrom != null ? fledFrom : startledFrom);
        if (flown >= goal && c.distanceTo(startledFrom) >= CLEAR_OF) { endFlight(); return; }
        if (target == null ? retarget <= 0 : (retarget <= 0 || c.distanceToSqr(target) < HOP_REACHED * HOP_REACHED)) {
            target = fleeHop(c, startledFrom);
            retarget = target == null ? 5 : 50;
            if (target == null && fleeTicks > 30) endFlight();    // nowhere further to go: it circles here
        }
    }

    /**
     * Plans its way out from {@code c} ({@link FleeRoute}): through the cave's open air to {@link #goal} blocks from
     * where it went up, round the rock that stands between its roost and "away", never back toward the threat.
     */
    private void planRoute(Vec3 c) {
        route.clear();
        blocked = 0;
        target = null;
        if (startledFrom == null) return;
        Vec3 from = fledFrom != null ? fledFrom : c;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        FleeRoute.Air air = (x, y, z) -> {
            q.set(x, y, z);
            return level().isLoaded(q) && open(level(), q);
        };
        for (FleeRoute.Point p : FleeRoute.plan(air, point(c), point(from), point(startledFrom), goal)) route.add(new Vec3(p.x(), p.y(), p.z()));
        if (route.isEmpty()) note("no way out through the cave: it flies off hop by hop");
        else note(String.format(Locale.ROOT, "its way out: %d points, ending %.1f blocks from where it went up, %.1f from the threat across the floor",
                route.size(), flatDistance(route.get(route.size() - 1), from), flatDistance(route.get(route.size() - 1), startledFrom)));
    }

    private static FleeRoute.Point point(Vec3 v) {
        return new FleeRoute.Point(v.x, v.y, v.z);
    }

    /**
     * The next point to make for on its way out: of the next {@link #ROUTE_LOOK}, the furthest in clear sight within
     * {@link #ROUTE_SIGHT} (the ones before it are passed), else the next. Null when it has flown its way to the end.
     */
    @Nullable
    private Vec3 nextOnRoute(Vec3 c) {
        while (!route.isEmpty() && route.get(0).distanceToSqr(c) < HOP_REACHED * HOP_REACHED) {
            route.remove(0);
            blocked = 0;
        }
        if (route.isEmpty()) return null;
        for (int i = Math.min(route.size() - 1, ROUTE_LOOK); i > 0; i--) {
            Vec3 p = route.get(i);
            if (p.distanceToSqr(c) <= ROUTE_SIGHT * ROUTE_SIGHT && clear(c, p)) {
                route.subList(0, i).clear();
                return p;
            }
        }
        return route.get(0);
    }

    /** The flight is over: it circles where it is a few seconds, then looks for somewhere to hang. */
    private void endFlight() {
        if (startledFrom != null)
            note(String.format(Locale.ROOT, "flight over after %d ticks, %.1f blocks from where it went up (across), %.1f from the threat; circling",
                    fleeTicks, fledFrom != null ? flatDistance(fledFrom, centre()) : -1.0, startledFrom.distanceTo(centre())));
        startledFrom = null;
        threat = null;
        target = null;
        route.clear();
        blocked = 0;
        millAt = centre();
        millTicks = MILL_MIN + random.nextInt(MILL_MAX - MILL_MIN + 1);
        roostFails = 0;
        setFlight(BatFlock.MILL);
    }

    /**
     * A hop away from {@code threat}, {@link #HOP_SHORT} to {@link #HOP_MAX} blocks off and a little down when it has
     * just let go of the rock: of {@link #FLEE_TRIES} points mostly away from it and as many all round, the open, roomy
     * one in clear sight that scores best ({@link #FROM_WEIGHT}). The all-round points find the way out where rock
     * stands between the colony and "away" (a roost against the far wall of its cave): along the wall, never back
     * toward the threat across the floor. Null when no hop takes it anywhere.
     */
    @Nullable
    private Vec3 fleeHop(Vec3 c, Vec3 threat) {
        Vec3 off = c.subtract(threat).multiply(1.0, 0.0, 1.0);
        Vec3 away = off.lengthSqr() > 1.0E-4 ? off.normalize() : flatHeading();
        Vec3 from = fledFrom != null ? fledFrom : c;
        double now = flatDistance(c, threat), out = c.distanceTo(from);
        double sink = open(level(), BlockPos.containing(c).above()) ? 0.0 : 1.0;
        Vec3 best = null;
        double bestScore = 0.5;
        for (int i = 0; i < 2 * FLEE_TRIES; i++) {
            Vec3 heading = i < FLEE_TRIES ? away.add(random.nextGaussian() * 0.6, 0.0, random.nextGaussian() * 0.6) : flatHeading();
            if (heading.lengthSqr() < 1.0E-6) continue;
            Vec3 t = c.add(heading.normalize().scale(HOP_SHORT + random.nextDouble() * (HOP_MAX - HOP_SHORT)))
                    .add(0.0, random.nextGaussian() * 1.5 - sink, 0.0);
            double gain = flatDistance(t, threat) - now;
            if (gain < -0.5) continue;
            double score = gain + FROM_WEIGHT * (t.distanceTo(from) - out);
            if (score <= bestScore) continue;
            BlockPos tp = BlockPos.containing(t);
            if (!level().isLoaded(tp) || !roomy(level(), tp) || !clear(c, t)) continue;
            best = t;
            bestScore = score;
        }
        return best;
    }

    /** A level heading, any way round. */
    private Vec3 flatHeading() {
        double a = random.nextDouble() * Math.PI * 2.0;
        return new Vec3(Math.cos(a), 0.0, Math.sin(a));
    }

    static double flatDistance(Vec3 a, Vec3 b) {
        return Math.sqrt((a.x - b.x) * (a.x - b.x) + (a.z - b.z) * (a.z - b.z));
    }

    /** A hop of a few blocks anywhere in clear sight (moving on from where there is nowhere to hang). */
    @Nullable
    private Vec3 wanderHop(Vec3 c) {
        for (int i = 0; i < FLEE_TRIES; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.35, random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 t = c.add(dir.normalize().scale(HOP_MIN + random.nextDouble() * (HOP_MAX - HOP_MIN)));
            BlockPos tp = BlockPos.containing(t);
            if (level().isLoaded(tp) && roomy(level(), tp) && clear(c, t) && hunterNear(t, BatRules.HUNTER) == null) return t;
        }
        return null;
    }

    /** Looks for a ceiling to hang from near it; flies in to it when one is found, moves on a little when none is. */
    private void planRoost(Vec3 c) {
        BlockPos p = findRoost(c, ROOST_REACH, true);
        if (p != null) note("flying in to hang at " + p.toShortString() + " (" + drop(level(), p, BatHomes.DROP_LOOK) + " blocks of air under it)");
        else note("no ceiling to hang from in reach (" + (roostFails + 1) + " looks)");
        if (p != null) {
            landPos = p;
            landAt = roostPoint(p);
            approachTicks = 0;
            target = landAt;
            millAt = null;
            setFlight(BatFlock.CRUISE);
            return;
        }
        roostFails++;
        if (roostFails > GIVE_UP_AFTER && home != null) { startHome(); return; }
        if (roostFails % WANDER_AFTER == 0) {
            Vec3 t = wanderHop(c);
            if (t != null) {
                target = t;
                millAt = null;
                setFlight(BatFlock.CRUISE);
            }
        }
    }

    private void land() {
        BlockPos p = landPos;
        abandonLanding();
        if (p == null || !ceiling(level(), p)) return;
        hangAt(p);
        note("hung up at " + p.toShortString() + (home == null || p.equals(home) ? ", home" : String.format(Locale.ROOT, ", %.1f blocks from home", Math.sqrt(p.distSqr(home)))));
        fledFrom = null;
        roostFails = 0;
        homing = false;
        awayTicks = 0;
        if (home == null) home = p.immutable();
        if (p.equals(home)) path.clear();
    }

    private void abandonLanding() {
        landPos = null;
        landAt = null;
        approachTicks = 0;
    }

    /** Flying home: along its path back, the furthest point of it in clear sight first, and in to hang at home. */
    private void homingTick(Vec3 c) {
        if (++homingTicks > HOMING_MAX || home == null) {
            // it cannot find its way: wherever it hangs next is home
            note("lost its way home: wherever it hangs next is home");
            homing = false;
            home = null;
            path.clear();
            endFlight();
            return;
        }
        if (landAt != null) return;
        Vec3 hp = roostPoint(home);
        if (c.distanceToSqr(hp) < 7.0 * 7.0 && clear(c, hp)) {
            if (ceiling(level(), home) && homeSafe()) {
                landPos = home;
                landAt = hp;
                approachTicks = 0;
                target = hp;
            } else {
                // not safe after all (or its ceiling is gone): it hangs near by, and tries again later
                note("home not safe on arrival: hangs near by");
                homing = false;
                endFlight();
                if (!ceiling(level(), home)) home = null;
            }
            return;
        }
        if (target != null && retarget > 0 && c.distanceToSqr(target) > HOP_REACHED * HOP_REACHED) return;
        target = nextHomeward(c);
        if (target == null) target = homewardHop(c, hp);
        retarget = target == null ? 10 : 80;
    }

    /**
     * The next point on its way home: the earliest point of its path (home is the first) in clear sight within
     * {@link #PATH_SIGHT}, the path cut back to it; failing that its latest point, if in sight. Null when none is.
     */
    @Nullable
    private Vec3 nextHomeward(Vec3 c) {
        for (int j = 0; j < path.size(); j++) {
            Vec3 p = path.get(j);
            if (p.distanceToSqr(c) > PATH_SIGHT * PATH_SIGHT || !clear(c, p)) continue;
            // made for: the rest of the path beyond it is behind
            while (path.size() > j + 1) path.remove(path.size() - 1);
            if (p.distanceToSqr(c) < HOP_REACHED * HOP_REACHED && j > 0) {
                path.remove(j);
                continue;
            }
            return p;
        }
        return null;
    }

    /** A hop in clear sight that brings it nearer home (its path is broken: a block set in the way). */
    @Nullable
    private Vec3 homewardHop(Vec3 c, Vec3 home) {
        double now = c.distanceToSqr(home);
        Vec3 best = null;
        double bestD = now;
        for (int i = 0; i < FLEE_TRIES; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.4, random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 t = c.add(dir.normalize().scale(HOP_MIN + random.nextDouble() * (HOP_MAX - HOP_MIN)));
            double d = t.distanceToSqr(home);
            if (d >= bestD) continue;
            BlockPos tp = BlockPos.containing(t);
            if (!level().isLoaded(tp) || !roomy(level(), tp) || !clear(c, t)) continue;
            best = t;
            bestD = d;
        }
        return best;
    }

    /**
     * Keeps its way from home: a point each {@link #PATH_STEP} blocks it flies from the last, and any loop cut out (an
     * earlier point within {@link #PATH_SHORTCUT} in clear sight of where it is now is made the one before it). Not
     * while it flies home (it is using the path up), nor while it has none (it left from somewhere else than home).
     */
    private void record(Vec3 c) {
        if (homing || path.isEmpty()) return;
        Vec3 last = path.get(path.size() - 1);
        if (last.distanceToSqr(c) < PATH_STEP * PATH_STEP) return;
        for (int j = 0; j < path.size() - 1; j++) {
            Vec3 p = path.get(j);
            if (p.distanceToSqr(c) <= PATH_SHORTCUT * PATH_SHORTCUT && clear(p, c)) {
                while (path.size() > j + 1) path.remove(path.size() - 1);
                break;
            }
        }
        path.add(c);
        if (path.size() > PATH_MAX) path.remove(1);
    }

    /** While it flees, the rush of the stream going by now and then; quieter on the way home. */
    private void flightSound() {
        boolean fleeing = startledFrom != null;
        if (!fleeing && !homing) return;
        if (--flightSoundIn > 0) return;
        flightSoundIn = FLIGHT_MIN + random.nextInt(FLIGHT_MAX - FLIGHT_MIN + 1) + (fleeing ? 0 : 14);
        if (!fleeing && homingTicks > 200) return;
        Vec3 c = centre();
        level().playSound(null, c.x, c.y, c.z, ERSounds.BAT_FLIGHT.get(), SoundSource.NEUTRAL,
                (fleeing ? FLIGHT_REACH : HOME_FLIGHT_REACH) / 16.0F, 0.95F + random.nextFloat() * 0.12F);
    }

    // ------------------------------------------------------------------------------------------------ who startles it

    /**
     * The nearest player (no spectator) near enough to startle it off its roost: within {@link BatRules#playerRange}
     * of its nearest bats (about: {@link #extent} from the anchor), in its sight unless within {@link BatRules#HEARD}.
     */
    @Nullable
    private Player startlingPlayer() {
        Vec3 c = centre();
        double extent = extent();
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : level().players()) {
            if (!EntitySelector.NO_SPECTATORS.test(p) || !p.isAlive()) continue;
            double d = Math.sqrt(p.getBoundingBox().distanceToSqr(c)) - extent;
            if (d >= bestD || d >= BatRules.PLAYER_RUN) continue;
            boolean sneaking = p.isShiftKeyDown() || p.isCrouching();
            if (d >= BatRules.playerRange(sneaking, p.isSprinting())) continue;
            if (d >= BatRules.HEARD && !clear(p.getEyePosition(), c)) continue;
            best = p;
            bestD = d;
        }
        return best;
    }

    /**
     * The nearest Mossback on the move near enough to startle it off its roost: within its
     * {@link BatRules#hunterRange} of the nearest bats measured across the floor, in the band under the roost
     * ({@link BatRules#inBand}), in sight unless within {@link BatRules#HUNTER_HEARD} (that one counted straight). How
     * fast it moves is how far it went in its last tick. Null when there is none.
     */
    @Nullable
    private LivingEntity startlingHunter() {
        Vec3 c = centre();
        double extent = extent();
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (MossbackEntity h : level().getEntitiesOfClass(MossbackEntity.class, band(c, extent + BatRules.HUNTER_RUN + 2.0), LivingEntity::isAlive)) {
            AABB b = h.getBoundingBox();
            if (!BatRules.inBand(rise(b, c))) continue;
            double d = flat(b, c) - extent;
            if (d >= bestD || d >= BatRules.hunterRange(moved(h))) continue;
            if (Math.sqrt(b.distanceToSqr(c)) - extent >= BatRules.HUNTER_HEARD && !clear(h.getEyePosition(), c)) continue;
            best = h;
            bestD = d;
        }
        return best;
    }

    /** Whether any Mossback, still or not, lies within {@code range} of {@code at} across the floor, in the band under it. */
    private boolean mossbackAround(Vec3 at, double range) {
        for (MossbackEntity h : level().getEntitiesOfClass(MossbackEntity.class, band(at, range + 1.0), LivingEntity::isAlive)) {
            AABB b = h.getBoundingBox();
            if (BatRules.inBand(rise(b, at)) && flat(b, at) < range) return true;
        }
        return false;
    }

    /** The box round {@code at} that holds the band a Mossback counts in, {@code r} out to every side. */
    private static AABB band(Vec3 at, double r) {
        return new AABB(at.x - r, at.y - BatRules.BELOW - 1.0, at.z - r, at.x + r, at.y + BatRules.ABOVE + 1.0, at.z + r);
    }

    /** How far the box {@code b} lies from {@code at} across the floor (0 when it stands over or under it). */
    static double flat(AABB b, Vec3 at) {
        double dx = Math.max(0.0, Math.max(b.minX - at.x, at.x - b.maxX)), dz = Math.max(0.0, Math.max(b.minZ - at.z, at.z - b.maxZ));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** How far the box {@code b} lies over {@code at} (negative under it; 0 when its height spans at's). */
    static double rise(AABB b, Vec3 at) {
        return b.minY > at.y ? b.minY - at.y : b.maxY < at.y ? b.maxY - at.y : 0.0;
    }

    /** A Mossback on the move within {@code range} of {@code at}, in sight of it; null when there is none. */
    @Nullable
    private LivingEntity hunterNear(Vec3 at, double range) {
        for (MossbackEntity h : level().getEntitiesOfClass(MossbackEntity.class, new AABB(at, at).inflate(range + 1.0), LivingEntity::isAlive)) {
            if (moved(h) < BatRules.STILL) continue;
            if (h.getBoundingBox().distanceToSqr(at) > range * range) continue;
            if (clear(h.getEyePosition(), at)) return h;
        }
        return null;
    }

    /** How far it went in its last tick (blocks). */
    static double moved(Entity e) {
        return Math.sqrt(e.distanceToSqr(e.xo, e.yo, e.zo));
    }

    // ------------------------------------------------------------------------------------------------ roosts

    /** Whether its roost still holds: the anchor open, the ceiling over it still rock (or not loaded, so unknown). */
    private boolean roostHolds(BlockPos anchor) {
        return !level().isLoaded(anchor) || ceiling(level(), anchor);
    }

    /**
     * A ceiling to hang from within {@code reach} of {@code c}: of {@link #ROOST_TRIES} columns, the open block under
     * the first rock above each, with at least {@link #ROOST_DROP} blocks of open air under it and
     * {@link #ROOST_PATCH} faces of ceiling round it (a ceiling, not a crack), in clear sight; with {@code shy}, none
     * where a player would startle it at once or near a Mossback. The roomiest, nearest one, or null.
     */
    @Nullable
    private BlockPos findRoost(Vec3 c, int reach, boolean shy) {
        Level level = level();
        BlockPos at = BlockPos.containing(c);
        double keepOff = ROOST_SHY + extent();
        BlockPos best = null;
        double bestScore = -Double.MAX_VALUE;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int i = 0; i < ROOST_TRIES; i++) {
            int x = at.getX() + random.nextInt(2 * reach + 1) - reach, z = at.getZ() + random.nextInt(2 * reach + 1) - reach;
            int y0 = at.getY() - 3 + random.nextInt(4);
            q.set(x, y0, z);
            if (!level.isLoaded(q) || !open(level, q)) continue;
            // up to the rock above
            int k = 0;
            while (k < ROOST_UP && open(level, q.move(Direction.UP))) k++;
            if (k >= ROOST_UP) continue;
            BlockPos p = q.below().immutable();
            if (!ceiling(level, p)) continue;
            int drop = drop(level, p, 12);
            if (drop < ROOST_DROP) continue;
            int patch = ceilingPatch(level, p);
            if (patch < ROOST_PATCH) continue;
            Vec3 rp = roostPoint(p);
            if (shy) {
                Player pl = level.getNearestPlayer(rp.x, rp.y, rp.z, keepOff + 2.0, EntitySelector.NO_SPECTATORS);
                if (pl != null && pl.getBoundingBox().distanceToSqr(rp) < keepOff * keepOff) continue;
                if (mossbackAround(rp, BatRules.HUNTER + extent() + 2.0)) continue;
            }
            double score = Math.min(drop, 10) * 0.6 + patch * 0.25 - Math.sqrt(rp.distanceToSqr(c)) * 0.5;
            if (score <= bestScore || !clear(c, rp)) continue;
            best = p;
            bestScore = score;
        }
        return best;
    }

    /**
     * For /remix bats land: hangs it at once from the best ceiling within a few blocks (looked for as when it flies),
     * wherever the players are. Its home, if {@code home}. False when there is none.
     */
    public boolean landNow(boolean makeHome) {
        BlockPos p = landed() ? anchor() : null;
        for (int i = 0; i < 6 && p == null; i++) p = findRoost(centre(), ROOST_REACH + 2, false);
        if (p == null) return false;
        clearFlight();
        hangAt(p);
        awayTicks = 0;
        if (makeHome || home == null) { home = p.immutable(); path.clear(); }
        return true;
    }

    // ------------------------------------------------------------------------------------------------ blocks

    /** Open air a bat can be in: nothing to bump into, no water or lava. */
    public static boolean open(BlockGetter level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty() && s.getFluidState().isEmpty();
    }

    /** Open, with open air on at least three of its six sides: room to fly through. */
    static boolean roomy(BlockGetter level, BlockPos p) {
        if (!open(level, p)) return false;
        int shut = 0;
        for (Direction d : Direction.values()) if (!open(level, p.relative(d)) && ++shut > 3) return false;
        return true;
    }

    /** Whether {@code p} is open with rock over it whose underside a bat can grip: a ceiling to hang from. */
    public static boolean ceiling(BlockGetter level, BlockPos p) {
        if (!open(level, p)) return false;
        BlockPos up = p.above();
        BlockState s = level.getBlockState(up);
        return s.getFluidState().isEmpty() && s.isFaceSturdy(level, up, Direction.DOWN);
    }

    /** How many blocks of open air lie under {@code p} (up to {@code max}); -1 when lava is the first thing under it. */
    public static int drop(BlockGetter level, BlockPos p, int max) {
        BlockPos.MutableBlockPos q = p.mutable();
        for (int i = 0; i < max; i++) {
            q.move(Direction.DOWN);
            BlockState s = level.getBlockState(q);
            if (s.getCollisionShape(level, q).isEmpty() && s.getFluidState().isEmpty()) continue;
            return s.getFluidState().is(Fluids.LAVA) || s.getFluidState().is(Fluids.FLOWING_LAVA) ? -1 : i;
        }
        return max;
    }

    /** How many of the 5 by 5 blocks round {@code p} at its height (and one up, under a dome) are ceilings: up to 25. */
    public static int ceilingPatch(BlockGetter level, BlockPos p) {
        int n = 0;
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                q.set(p.getX() + dx, p.getY(), p.getZ() + dz);
                if (ceiling(level, q)) { n++; continue; }
                q.move(Direction.UP);
                if (ceiling(level, q)) n++;
            }
        return n;
    }

    /** Nothing solid, and no water, between the two points. */
    private boolean clear(Vec3 a, Vec3 b) {
        return level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this)).getType() == HitResult.Type.MISS;
    }

    // ------------------------------------------------------------------------------------------------ saving

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Count", count());
        tag.putInt("Seed", seed());
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putBoolean("Landed", landed());
        tag.put("Anchor", NbtUtils.writeBlockPos(anchor()));
        if (!path.isEmpty()) {
            ListTag l = new ListTag();
            for (Vec3 p : path) { l.add(DoubleTag.valueOf(p.x)); l.add(DoubleTag.valueOf(p.y)); l.add(DoubleTag.valueOf(p.z)); }
            tag.put("Path", l);
        }
        tag.putInt("Away", awayTicks);
        if (kept) tag.putBoolean("Kept", true);
        if (unmet) tag.putBoolean("Unmet", true);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        if (tag.contains("Count")) setCount(tag.getInt("Count"));
        if (tag.contains("Seed")) entityData.set(DATA_SEED, tag.getInt("Seed"));
        home = tag.contains("Home") ? NbtUtils.readBlockPos(tag.getCompound("Home")) : null;
        entityData.set(DATA_ANCHOR, NbtUtils.readBlockPos(tag.getCompound("Anchor")));
        entityData.set(DATA_LANDED, tag.getBoolean("Landed"));
        path.clear();
        ListTag l = tag.getList("Path", Tag.TAG_DOUBLE);
        for (int i = 0; i + 2 < l.size(); i += 3) path.add(new Vec3(l.getDouble(i), l.getDouble(i + 1), l.getDouble(i + 2)));
        awayTicks = tag.getInt("Away");
        kept = tag.getBoolean("Kept");
        unmet = tag.getBoolean("Unmet");
    }

    /** For /remix bats watch: until this game time every colony writes what it does to the server log. */
    public static long watchUntil = -1L;

    private void note(String what) {
        if (level().isClientSide || level().getGameTime() > watchUntil) return;
        Vec3 c = centre();
        com.explorationremix.ExplorationRemix.LOGGER.info(String.format(Locale.ROOT, "[bats] #%d at %.1f %.1f %.1f, t %d: %s",
                getId(), c.x, c.y, c.z, level().getGameTime(), what));
    }

    private static String who(@Nullable Entity e) {
        if (e == null) return "something";
        return e instanceof Player p ? "player " + p.getGameProfile().getName() : EntityType.getKey(e.getType()).getPath();
    }

    /** The game time it was last startled or struck; Long.MIN_VALUE when never since it loaded. */
    public long wentUp() { return wentUp; }

    /** For /remix bats list: what it is doing. */
    public String describe() {
        StringBuilder b = new StringBuilder();
        if (landed()) {
            b.append(atHome() ? "hanging at home" : "hanging away from home").append(" at ").append(anchor().toShortString());
            if (!atHome() && home != null) b.append(String.format(Locale.ROOT, " (%.0f blocks off, %ds there)",
                    Math.sqrt(anchor().distSqr(home)), awayTicks / 20));
        } else if (startledFrom != null) {
            Entity by = threat != null && level() instanceof ServerLevel l ? l.getEntity(threat) : null;
            b.append(String.format(Locale.ROOT, "fleeing%s, %.0f of %.0f blocks from where it went up%s", by != null ? " " + by.getName().getString() : "",
                    flatDistance(centre(), fledFrom != null ? fledFrom : startledFrom), goal,
                    route.isEmpty() ? "" : ", " + route.size() + " points of its way out left"));
        } else if (homing) {
            b.append(String.format(Locale.ROOT, "flying home, %d points of its path left, %.0f blocks off", path.size(),
                    home == null ? 0.0 : Math.sqrt(centre().distanceToSqr(roostPoint(home)))));
        } else if (landAt != null) {
            b.append("flying in to hang at ").append(landPos == null ? "?" : landPos.toShortString());
        } else {
            b.append(millTicks > 0 ? "circling" : "looking for a ceiling").append(roostFails > 0 ? " (" + roostFails + " looks found none)" : "");
        }
        b.append(", ").append(count()).append(" bats, seed ").append(seed());
        if (kept) b.append(resting ? ", kept, resting (no player within " + (int) REST_RANGE + ")" : ", kept");
        if (unmet) b.append(", no player met yet");
        if (home != null) b.append(", home ").append(home.toShortString());
        return b.toString();
    }

    // ------------------------------------------------------------------------------------------------ client

    /** The client's bats (null on the server, and before its first tick). */
    @Nullable public BatFlock flock() { return flock; }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        // glide to where the server says over the next few ticks instead of jumping there
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpSteps = Math.max(1, steps);
    }

    private void clientTick() {
        if (lerpSteps > 0) {
            setPos(getX() + (lerpX - getX()) / lerpSteps, getY() + (lerpY - getY()) / lerpSteps, getZ() + (lerpZ - getZ()) / lerpSteps);
            lerpSteps--;
        }
        Vec3 c = centre();
        boolean landed = landed();
        BatFlock f = flock;
        if (f == null || flockSeed != seed()) {
            // first sight of it: its bats already about it (hanging from the ceiling, if it roosts)
            f = flock = new BatFlock(seed());
            flockSeed = seed();
            seenFlushes = entityData.get(DATA_FLUSHES);
            seenScatters = entityData.get(DATA_SCATTERS);
            for (int i = 0; i < Math.min(BatFlock.MAX, count()); i++) f.add(c.x, c.y, c.z);
            wasLanded = landed;
            firstSight = true;
            roostedAt = null;
            settleWait = 0;
        }
        f.formation(flight());
        // startled or struck: the roost lets go in a wave (before the calm take-off below, which then leaves those
        // already letting go as they are)
        boolean frightened = false;
        int flushes = entityData.get(DATA_FLUSHES);
        if (flushes != seenFlushes) {
            seenFlushes = flushes;
            Vector3f s = entityData.get(DATA_FLUSH_FROM);
            f.flush(s.x, s.y, s.z);
            roostedAt = null;
            frightened = true;
        }
        int scatters = entityData.get(DATA_SCATTERS);
        if (scatters != seenScatters) {
            seenScatters = scatters;
            Vector3f s = entityData.get(DATA_STRIKE);
            f.burst(s.x, s.y, s.z);
            roostedAt = null;
            frightened = true;
        }
        if (landed) {
            // newly hung up (or somewhere else): each bat is given its point; with no ceiling found (the blocks not
            // there yet) it tries again in a second
            if (!anchor().equals(roostedAt) && --settleWait <= 0) {
                if (settle(f, firstSight)) roostedAt = anchor();
                else settleWait = 20;
            }
        } else if ((wasLanded || roostedAt != null) && !frightened) {
            f.takeOff();
            roostedAt = null;
        } else roostedAt = null;
        wasLanded = landed;
        firstSight = false;

        int want = Math.min(BatFlock.MAX, count());
        while (f.size() > want) f.remove(f.size() - 1);
        while (f.size() < want) {
            int i = f.add(c.x, c.y, c.z);
            if (roostedAt != null && i >= 0 && i < spotOrder.length) f.settleOn(i, spots.get(spotOrder[i]), 0);
        }
        gatherBodies(f, c);
        Level level = level();
        // hanging, those in the air (flying up to hang, or out on a loop) circle a little under the roost, not in its rock
        f.step(c.x, c.y - (landed ? MILL_UNDER : 0.0), c.z, (x, y, z) -> open(level, BlockPos.containing(x, y, z)));
    }

    /** Tells the flock about the bodies near enough to matter this tick (players and creatures), so its bats shy from them. */
    private void gatherBodies(BatFlock f, Vec3 c) {
        f.clearBodies();
        if (landed() && roostedAt != null && f.hurry() == 0.0 && f.flying() == 0) return;     // all hanging: nothing to dodge
        double r = (landed() ? Roosts.REACH : 9.0) + BODY_REACH;
        for (Entity e : level().getEntities(this, new AABB(c, c).inflate(r), BatColony::isBody)) {
            AABB b = e.getBoundingBox();
            f.addBody(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
            if (f.bodies() >= BatFlock.MAX_BODIES) break;
        }
    }

    private static boolean isBody(Entity e) {
        return e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || e instanceof PartEntity<?>);
    }

    /**
     * Gives every bat a point of its own under the ceiling round the anchor ({@link Roosts}): hung there at once on
     * first sight, else flying up one after another. False when there is no ceiling to hang from (they keep flying).
     */
    private boolean settle(BatFlock f, boolean atOnce) {
        BlockPos a = anchor();
        int n = Math.min(BatFlock.MAX, Math.max(f.size(), count()) + 4);
        spots = roostSpots(a);
        double ax = a.getX() + 0.5, ay = a.getY() + 1.0, az = a.getZ() + 0.5;
        spotOrder = Roosts.pick(spots, ax, ay, az, n, seed());
        if (spotOrder.length == 0) return false;
        boolean[] given = new boolean[f.size()];
        for (int k = 0; k < f.size(); k++) {
            Roosts.Spot s = spots.get(spotOrder[k]);
            int best = -1;
            double bestD = Double.MAX_VALUE;
            for (int i = 0; i < f.size(); i++) {
                if (given[i]) continue;
                double d = Mth.square(f.x(i) - s.x()) + Mth.square(f.y(i) - s.y()) + Mth.square(f.z(i) - s.z());
                if (d < bestD) { bestD = d; best = i; }
            }
            given[best] = true;
            if (atOnce) f.seat(best, s);
            else f.settleOn(best, s, random.nextInt(25) + k * 2);
        }
        f.roostAt(ax, a.getY() + 0.6, az);
        return true;
    }

    /**
     * The points the bats may hang from round the anchor: under the ceilings of the open blocks within
     * {@link Roosts#REACH} of it (two up or down at most) that open air joins to it, so none hangs behind a wall.
     */
    private List<Roosts.Spot> roostSpots(BlockPos anchor) {
        Level level = level();
        List<Roosts.Spot> out = new ArrayList<>();
        if (!open(level, anchor)) return out;
        int r = Mth.ceil(Roosts.REACH) + 1;
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> todo = new ArrayDeque<>();
        todo.add(anchor);
        seen.add(anchor);
        long seed = seed();
        while (!todo.isEmpty()) {
            BlockPos p = todo.poll();
            if (ceiling(level, p)) Roosts.face(p.getX(), p.getY(), p.getZ(), seed, out);
            for (Direction d : Direction.values()) {
                BlockPos q = p.relative(d);
                if (Math.abs(q.getX() - anchor.getX()) > r || Math.abs(q.getZ() - anchor.getZ()) > r || Math.abs(q.getY() - anchor.getY()) > 2) continue;
                if (seen.add(q) && open(level, q)) todo.add(q);
            }
        }
        return out;
    }
}
