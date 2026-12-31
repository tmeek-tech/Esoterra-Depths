package com.explorationremix.creature;

import com.explorationremix.creature.bat.BatFlock;
import com.explorationremix.creature.bat.BatRules;
import com.explorationremix.creature.bat.FleeRoute;
import com.explorationremix.creature.bat.MouthRoute;
import com.explorationremix.creature.bat.Roosts;
import com.explorationremix.registry.EREntities;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.MadeLand;
import com.explorationremix.world.feature.CaveBatsFeature;
import com.explorationremix.world.terrain.Terrain;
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
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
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
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntBinaryOperator;

/**
 * Cave Bats (0.25.3): one entity is a whole colony of them, 20 to 40 ({@link BatRules#colonySize}), hanging packed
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
 * <p>Out at night (0.25.7, Taran's card: "roosts near a mouth stream out into the evening sky and come home by
 * morning: a stream of bats shows you a way in"): a colony whose home roost has a way to the sky within
 * {@link MouthRoute#REACH} blocks of cave ({@link MouthRoute}, planned once and kept) lets go of its roost at dusk, one
 * bat after another, and pours along that way as a long ribbon, out of the cave's mouth and up across the evening sky,
 * where its bats spread out each its own way; it is out for the night (drawn nowhere, its ticks skipped), and by morning
 * it gathers in from across the sky, streams back in through the mouth and hangs at home. Where no player is near to see
 * it go or come, it is simply out, or home. A Mossback lying still in the plants by its way may snap one of its bats out
 * of the stream as it goes by (Taran's card: "now and then, from ambush"): the stream bursts away from the snap, and the
 * lizard shakes the bat, holds it up a moment, and carries it home in its jaws (a den's roamer) or eats it there. A
 * colony a bat short grows back by one a day to the size it was.
 *
 * <p>It is no mob: it has no health, never blocks anyone, is not pushed, sets off nothing, and an arrow flies through
 * it; a hit or a blast only bursts it off its roost. Its type is MISC, as a firefly swarm's is: it counts against no mob
 * cap and wants no attributes. Since 0.30.7 the colonies are the only bats in the world ({@link VanillaBats}).
 *
 * <p>The colonies set down with the world ({@link BatHomes}, world.feature.CaveBatsFeature) and those the spawner brings
 * out in caves made before 0.25.3 ({@link BatSpawner}) are {@link #kept()}: they stay for good. With no player within
 * {@link #REST_RANGE} a kept colony rests on its roost, its ticks skipped; one away from home when the last player goes
 * is back on its home roost when the next one comes. Any other colony (one a command made without {@code kept}) goes
 * away as ambient mobs do once no player has been near it a while.
 *
 * <p>Never stuck outside (0.34.4, Taran: "Cave bats sometimes get stuck on the surface"). Out of its cave it only ever
 * flies its night out: a fright never sends it out of a mouth ({@link #FLEE_OUTSIDE}); it hangs, and makes its home,
 * only from a cave's ceiling, deep in the hill ({@link BatHomes#sheltered}); its flight over out in the open, it flies
 * straight home (or is out for the night, at its time), and should it lose its way back in it goes off across the sky
 * and is home unseen ({@link #strayed}). It never flies on into the world past every player's simulation distance
 * (there it would wait frozen in the sky, its bats milling): its way out ends there, home from the night it starts
 * back where the world runs, and should the world stop running round it out in the open (the players going off), it is
 * out or home at once ({@link #offTheEdge}). Saved in the air (the game left mid-flight), it is home when it loads.
 * One whose home an older build let it take out in the open (under an overhang or a roof) moves to a cave near by when
 * nobody is near ({@link #moveHouse}).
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
    /** How many set-down colonies gave way to another since the game started (for /depths bats homes). */
    public static final java.util.concurrent.atomic.AtomicLong GAVE_WAY = new java.util.concurrent.atomic.AtomicLong();
    /** As ambient mobs: gone at once with no player within {@link #DESPAWN_FAR}, in time with none within {@link #DESPAWN_NEAR}. */
    static final double DESPAWN_FAR = 128.0, DESPAWN_NEAR = 32.0;
    /**
     * The sounds' reach (blocks): the burst off the roost (card: 40), the stream going by, and the chitter of a colony
     * overhead (card: 12, played while a player is within it). A sound's reach is sixteen blocks times its volume.
     */
    static final float BURST_REACH = 40.0F, FLIGHT_REACH = 24.0F, HOME_FLIGHT_REACH = 16.0F;
    /**
     * Hanging, with a player within {@link #CHITTER_NEAR} blocks, a spectator too, a colony chitters now and then
     * (card "Soft chittering", 0.25.3). From 0.30.5 to 0.36.3 it gave vanilla's bat squeak instead: the chitter had been
     * taken for the bird chirps Taran still heard in the Upper Caves after 0.28.1 ("It wasn't the cricket noises. The
     * upper caves still have bird chirps."), which turned out to be the caves' water drips (no ringing tone since
     * 0.31.2). It came back in 0.36.4 (Taran: "Can you bring the cave bat chittering back please?"), now heard in
     * spectator mode as well, as a mob's own sounds are.
     */
    static final double CHITTER_NEAR = 12.0;
    /** The chitter every so often (ticks), and the stream's rush of wings every so often while it flees. */
    static final int CHITTER_MIN = 120, CHITTER_MAX = 400, FLIGHT_MIN = 16, FLIGHT_MAX = 26;
    /**
     * In the air its bats chitter as they go (0.38.8, Taran: "Have bats chitter while flying"): every so often (ticks,
     * by BatFlock.chitterGap) one of them within {@link #CHITTER_NEAR} of the listener gives the roost's chitter, from
     * where it flies, so a stream pouring past chatters along its length; streaming away from a fright, higher, at
     * {@link #ALARM_PITCH}. With none near enough it looks again {@link #AIR_LOOK_AGAIN} ticks later.
     */
    static final int AIR_LOOK_AGAIN = 6;
    static final float CHITTER_VOLUME = 0.5F, CHITTER_PITCH = 0.95F, ALARM_PITCH = 1.05F, PITCH_SPREAD = 0.12F;
    /** Hanging, the bats still in the air circle this far under the roost. */
    static final double MILL_UNDER = 1.4;
    /** Bodies further than this beyond the colony's reach are not looked at by its bats. */
    static final double BODY_REACH = 4.0;
    /** The night is looked at this often (ticks), resting or not: whether it is time to go out, or come home, and growing back. */
    static final int NIGHT_LOOK = 20;
    /** Out to the sky and home again, the centre flies this fast (blocks a tick), for this long at most (ticks). */
    static final double TRIP_SPEED = 0.25;
    /** Flown exactly through the cave on its way, a point of it is reached this close. */
    static final double EXACT_REACHED = 0.1;
    static final int TRIP_MAX = 1600;
    /** Rock in its way this many times since it last reached a point of its way: the way is shut, and planned again. */
    static final int TRIP_BLOCKED = 10;
    /** A way to the sky, once planned, is kept this long (ticks: a week of days); one the unloaded world hid is looked for again after this. */
    static final long WAY_KEEP = 7L * BatRules.DAY, WAY_RETRY = 1200L;
    /** Home from the night, its bats come in from this far across the sky round where it starts back. */
    static final double GATHER = 12.0;
    /** The clients' bats spread across the sky this long (ticks) once it is out, then are let go. */
    static final int DISPERSE_TICKS = 120;
    /** The chance a Mossback lying in wait by its stream snaps a bat out of it, as the stream goes by within its reach. */
    static final double SNAP_CHANCE = 0.5;
    /** A move further than this in one go is a jump (out for the night, or back), not a flight: the clients put it there at once. */
    static final double LEAP = 16.0;
    /** What it does about the night: nothing, flying out to the sky, or flying home from it. */
    static final byte STAY = 0, LEAVING = 1, RETURNING = 2;
    /** For /depths bats homes, since the game started: bats snapped out of a stream; nights out begun and ended where a player could see. */
    public static final AtomicLong SNAPPED = new AtomicLong(), WENT_OUT = new AtomicLong(), CAME_HOME = new AtomicLong();
    /** For /depths bats ambush: until this game time a Mossback lying in wait by a stream always snaps a bat out of it. */
    public static long sureSnapsUntil = Long.MIN_VALUE;
    /** The game time a way to the sky was last planned: one colony plans its way in a tick, at most. */
    private static long lastWayPlan = Long.MIN_VALUE;
    /**
     * Whether a fright may send its stream out of the cave's mouth into the open (0.34.4: no, Taran's card "they stay in
     * the cave"; the way out of a fright keeps under the land, unless it was out in the open already).
     */
    static final boolean FLEE_OUTSIDE = false;
    /**
     * A colony whose home is out in the open, or that has none, looks for a home in a cave (by the world's own rules,
     * {@link CaveBatsFeature#site}) this far round it, at least this far from any other colony: this many columns a look,
     * and this many looks before it leaves for good (Taran's card: "move to a cave near by, unseen").
     */
    static final double HOUSE_REACH = 48.0, HOUSE_APART = 24.0;
    static final int HOUSE_TRIES = 16, HOUSE_LOOKS = 10;
    /**
     * Gone off across the sky having lost its way back in, it comes home once no player is within this of home, nor has
     * home in clear sight (a player at a base up on the land over its cave does not keep it out for good).
     */
    static final double STRAY_UNSEEN = 24.0;
    /** What {@link #shelter} finds over a roost: a cave's ceiling, one out in the open, or not known yet (some of the land round it is not loaded). */
    static final int SHELTERED = 1, IN_THE_OPEN = 0, UNKNOWN = -1;
    /**
     * For /depths bats homes, since the game started: colonies that loaded in the air and were home at once, went off
     * across the sky having lost their way back in, moved from a home in the open to a cave, and left with no cave near.
     */
    public static final AtomicLong SETTLED_ON_LOAD = new AtomicLong(), STRAYED = new AtomicLong(), MOVED_HOUSE = new AtomicLong(),
            LEFT = new AtomicLong();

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
    /** How its bats fly: BatFlock's STREAM, MILL, CRUISE or EMERGE. */
    private static final EntityDataAccessor<Byte> DATA_FLIGHT = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.BYTE);
    /** Out for the night: its bats are out across the sky, drawn nowhere (the entity waits at its home roost). */
    private static final EntityDataAccessor<Boolean> DATA_OUT = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.BOOLEAN);
    /** How many of its bats Mossbacks have snapped out of its stream, and where the last one's jaws were (the clients pull that bat in). */
    private static final EntityDataAccessor<Integer> DATA_SNAPS = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3f> DATA_JAWS = SynchedEntityData.defineId(BatColony.class, EntityDataSerializers.VECTOR3);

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
    private long wentUp = Long.MIN_VALUE;     // the game time it was last startled or struck, or set off out or home for the night (for /depths bats view)
    private int farTicks;
    private boolean kept, alone, resting;
    /** Set down with the world and no player has come near it yet (see {@link #giveWay}). */
    private boolean unmet;
    /** Unmet, it has looked round and found no colony near that outranks it: those it outranks give way to it now. */
    private boolean stands;
    // the night: what it does about it, along which points, how long it has flown them
    private byte trip = STAY;
    private final List<Vec3> tripRoute = new ArrayList<>();
    private int tripTicks;
    /** In the cave on its way (or about to go in at the mouth): flown point to point exactly, not by the stream's swing. */
    private boolean tripExact;
    // its way to the sky from home (MouthRoute): the points, which is the mouth, how far through the cave; the home and
    // game time it was planned for (null: not yet), none found, and when to look again after the unloaded world hid it
    private final List<Vec3> way = new ArrayList<>();
    private int wayMouth;
    private double wayCave;
    @Nullable private BlockPos wayFor;
    private long wayAt, wayRetryAt = Long.MIN_VALUE;
    private boolean wayNone;
    // the size it grows back to, a bat a day, and the day it last grew
    private int full = BatRules.MIN;
    private long grownDay = Long.MIN_VALUE;
    /** Loaded in the air (saved mid-flight): home at its first tick, as nobody saw the rest of its flight. */
    private boolean settleOnLoad;
    /** Out across the sky having lost its way back in from the open: home once nobody near home, or in sight of it, sees it come. */
    private boolean strayed;
    /** Looks for a cave home that found none (see {@link #moveHouse}). */
    private int houseLooks;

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
    private int seenSnaps, disperseTicks;
    private boolean dispersing, wasOut;
    /** Ticks till one of its bats in the air chitters (see {@link #airChitter}). */
    private int airChitterIn = AIR_LOOK_AGAIN;
    /** For the shot driver's "! bats" (BatColonyRenderer.devLog): chitters from the air since the last look, all colonies. */
    public static int devAirChitters;
    private final double[] flockBox = new double[6];
    /** The flock {@link #flockBox} was last worked out for, and the tick: once a tick, not each time it is drawn. */
    @Nullable private BatFlock boxedFlock;
    private int boxedAt;
    private boolean boxed;
    /**
     * Client (0.38.1): a colony this many blocks past its sight range ({@link #SEEN_FROM}, scaled) from the camera has no
     * bats on this client, nor their flight to work out each tick, till the camera comes back within
     * {@link #FAR_BACK} of the range, when they are there again as on first sight (hanging from the ceiling at once, or
     * about the centre in the air) well before any could be seen.
     */
    static final double FAR_OFF = 48.0, FAR_BACK = 32.0;

    public BatColony(EntityType<? extends BatColony> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        setNoGravity(true);
        if (!level.isClientSide) {
            entityData.set(DATA_SEED, random.nextInt());
            setCount(BatRules.colonySize(random.nextDouble()));
            full = count();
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
        entityData.define(DATA_OUT, false);
        entityData.define(DATA_SNAPS, 0);
        entityData.define(DATA_JAWS, new Vector3f());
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
        c.full = c.count();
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
        full = count();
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
    /** Whether it is out for the night (its bats out across the sky, drawn nowhere). */
    public boolean out() { return entityData.get(DATA_OUT); }
    /** Whether it is flying out to the sky for the night, or home from it. */
    public boolean leaving() { return trip == LEAVING; }
    public boolean returning() { return trip == RETURNING; }
    /** Its way to the sky from home, as planned (empty when it has none, or none was planned yet). */
    public List<Vec3> way() { return wayNone ? List.of() : List.copyOf(way); }
    /** Whether its way to the sky has been looked for (from its home as it is now), and found none. */
    public boolean wayKnown() { return home != null && home.equals(wayFor); }
    public boolean noWay() { return wayKnown() && wayNone; }
    /** The size it grows back to. */
    public int fullSize() { return full; }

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
        trip = STAY;                               // a fright puts off the night out (or home): it flees first
        tripRoute.clear();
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

    @Override public boolean isPickable() { return !isRemoved() && !out(); }      // a swing at it bursts it (see hurt)
    @Override public boolean canBeHitByProjectile() { return false; }  // an arrow flies through
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override public boolean isIgnoringBlockTriggers() { return true; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean canChangeDimensions() { return false; }

    /**
     * Never in water or lava (0.38.1): a colony is its bats, which fly through whatever they meet, never swim or burn,
     * and nothing of it asks what it is in, so vanilla's fluid tests over its box each tick (both sides) are left out.
     */
    @Override protected boolean updateInWaterStateAndDoFluidPushing() { return false; }
    @Override public void updateSwimming() {}
    @Override public boolean canSpawnSprintParticle() { return false; }

    /**
     * Client: the box round its bats as they stand this tick, worked out once a tick (they only move in its tick) rather
     * than each time the game asks, twice a frame; false with no bats.
     */
    private boolean flockBoxed(BatFlock f) {
        if (f != boxedFlock || tickCount != boxedAt) {
            boxed = f.bounds(flockBox);
            boxedFlock = f;
            boxedAt = tickCount;
        }
        return boxed;
    }

    /** Client: round its bats where it has them (a long ribbon, or bats spread across the sky), else round its box. */
    @Override
    public AABB getBoundingBoxForCulling() {
        BatFlock f = flock;
        if (level().isClientSide && f != null && flockBoxed(f))
            return new AABB(flockBox[0], flockBox[1], flockBox[2], flockBox[3], flockBox[4], flockBox[5]).inflate(1.0);
        return getBoundingBox().inflate(landed() ? Roosts.REACH + 1.0 : 9.0);
    }

    /** Drawn while the nearest of its bats is in sight range (out for the night, only while they spread across the sky). */
    @Override
    public boolean shouldRender(double x, double y, double z) {
        BatFlock f = flock;
        if (f == null) return !out() && super.shouldRender(x, y, z);
        if (!flockBoxed(f)) return false;
        double dx = Math.max(0.0, Math.max(flockBox[0] - x, x - flockBox[3])), dy = Math.max(0.0, Math.max(flockBox[1] - y, y - flockBox[4])),
                dz = Math.max(0.0, Math.max(flockBox[2] - z, z - flockBox[5]));
        return shouldRenderAtSqrDistance(dx * dx + dy * dy + dz * dz);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        double r = SEEN_FROM * getViewScale();
        return d < r * r;
    }

    /** A hit does it no harm: it bursts away from whatever struck it. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source) || out()) return false;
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
        if (!level().isClientSide) {
            if (settleOnLoad) {
                settleOnLoad = false;
                settleAfterLoad();
                if (isRemoved()) return;
            }
            if ((tickCount + getId()) % NIGHT_LOOK == 0) nightLook();
            if (out() || isRemoved()) return;      // out for the night: nothing to do here till morning
        }
        if (!level().isClientSide && (restingNow() || out() || isRemoved())) return;    // (out: sent out unseen just now)
        super.tick();
        if (level().isClientSide) {
            clientTick();
            return;
        }
        // hanging with no home: where it hangs is home, if that is a cave's ceiling (else it moves to one, unseen)
        if (home == null && landed() && shelter(level(), anchor(), Heightmap.Types.MOTION_BLOCKING_NO_LEAVES) == SHELTERED) home = anchor();
        if (landed()) roostTick();
        else flyTick();
    }

    /**
     * Its first tick after loading in the air (saved mid-flight: the game was left, or its chunk let go, as it flew; what
     * it was about in the air is not kept, and found again it would look for a ceiling out in the sky). Nobody saw the
     * rest of its flight, so it is home now, hanging; with its home's ceiling gone, at a cave ceiling near by.
     */
    private void settleAfterLoad() {
        if (landed() || out()) return;
        note("loaded in the air: home unseen");
        SETTLED_ON_LOAD.incrementAndGet();
        goHomeUnseen();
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
            if (alone && trip != STAY) {
                // on its way out or home with nobody near it: on while a player may see the rest of its way, or there now
                if (!seenOnItsWay()) tripUnseen();
            } else if (alone && !homeIsCave()) moveHouse();    // its home is out in the open (or it has none): to a cave
            else if (alone && !atHome()) goHomeUnseen();
        }
        return resting = alone && landed() && !isRemoved();
    }

    /** On its way out for the night or home from it, with nobody near any of its way: out now, or home and hanging. */
    private void tripUnseen() {
        note("nobody near its way: " + (trip == LEAVING ? "out" : "home") + " unseen");
        if (trip == LEAVING) outNow();
        else homeNow();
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
        if (!MadeLand.within(level(), lo, hi)) return false;
        if (clear(a, b)) return true;
        Vec3 a2 = a.add(0.0, -2.5, 0.0), b2 = b.add(0.0, -2.5, 0.0);
        return open(level(), BlockPos.containing(a2)) && open(level(), BlockPos.containing(b2)) && clear(a2, b2);
    }

    private void goHomeUnseen() {
        note("nobody near: home unseen");
        if (home != null && MadeLand.at(level(), home) && ceiling(level(), home)) {
            clearFlight();
            hangAt(home);
            path.clear();
            awayTicks = 0;
            return;
        }
        if (landed()) return;
        if (home != null && !MadeLand.at(level(), home) && inTheOpen(centre())) {
            // far out over the land with its home not loaded (loaded in the air out there): out of sight now, and home
            // once the world runs there and nobody is near it
            note("out in the open, its home not loaded: out of sight till it can be home unseen");
            outNow();
            strayed = true;
            return;
        }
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
        trip = STAY;
        tripRoute.clear();
        tripExact = false;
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
                    // home stays unsafe: here is home now, if here is a cave's ceiling (never one out in the open)
                    homeFails = 0;
                    if (shelter(level(), anchor(), Heightmap.Types.MOTION_BLOCKING_NO_LEAVES) == SHELTERED) {
                        home = anchor();
                        path.clear();
                        awayTicks = 0;
                    }
                }
            }
        }
    }

    /**
     * Hanging, with a player close under it (a spectator too, so it is heard flying about in spectator mode): now and
     * then the colony's thin chittering.
     */
    private void chitter() {
        if (--chitterIn > 0) return;
        chitterIn = CHITTER_MIN + random.nextInt(CHITTER_MAX - CHITTER_MIN + 1);
        Vec3 c = centre();
        Player p = level().getNearestPlayer(c.x, c.y, c.z, CHITTER_NEAR, EntitySelector.ENTITY_STILL_ALIVE);
        if (p == null) return;
        level().playSound(null, c.x, c.y, c.z, ERSounds.BAT_CHITTER.get(), SoundSource.NEUTRAL, CHITTER_VOLUME,
                CHITTER_PITCH + random.nextFloat() * PITCH_SPREAD);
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
        if (home == null || !MadeLand.at(level(), home) || !ceiling(level(), home)) return false;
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

    /** For /depths bats home: off home now along its path, whatever is near home. False when it is at home or has none. */
    public boolean flyHome() {
        if (home == null || atHome()) return false;
        startHome();
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the night

    /**
     * Server, every {@link #NIGHT_LOOK} ticks, resting or not: a bat grows back if a day has come round, and the night is
     * looked at. Out, once its time to come home has come ({@link BatRules#backAt}), it comes home. Hanging at home at
     * night with a way to the sky (planned now if it must be, one colony a tick), it goes out.
     */
    private void nightLook() {
        grow();
        // out with no cave to come home to (its home out in the open, or none): it settles in a cave near by, unseen
        if (out() && !homeIsCave()) { moveHouse(); return; }
        if (home == null) return;
        boolean night = BatRules.nightOut(level().getDayTime(), seed());
        if (out()) {
            if (!night) comeHome(false);
            return;
        }
        if (!night || !atHome() || trip != STAY || !hasWay(false)) return;
        goOut(false);
    }

    /** A bat back for each day that has come round since it last grew, up to the size it was. */
    private void grow() {
        long day = Math.floorDiv(level().getDayTime(), (long) BatRules.DAY);
        if (grownDay == Long.MIN_VALUE || day < grownDay) { grownDay = day; return; }
        if (day == grownDay) return;
        if (count() < full) {
            int n = (int) Math.min(full - count(), day - grownDay);
            setCount(count() + n);
            note("grew back " + n + (n == 1 ? " bat: " : " bats: ") + count() + " of " + full);
        }
        grownDay = day;
    }

    /**
     * Whether it has a way to the sky from home: planned now if it has none for its home as it is (or one older than
     * {@link #WAY_KEEP}), by one colony a tick at most unless {@code now}.
     */
    private boolean hasWay(boolean now) {
        if (home == null) return false;
        long t = level().getGameTime();
        boolean planned = home.equals(wayFor);
        if (planned && t - wayAt < WAY_KEEP) return !wayNone;
        if (!now && (t < wayRetryAt || lastWayPlan == t)) return planned && !wayNone;
        planWay(t);
        return !wayNone;
    }

    /**
     * Plans its way to the sky from home ({@link MouthRoute}) and keeps it. Only loaded blocks are read: when the
     * unloaded world may have hidden a mouth, a way not found is looked for again after {@link #WAY_RETRY}. A chunk that is
     * still being made counts as not loaded: {@code isLoaded} says it is, but reading it held the whole server up until it
     * was done, in new land at nightfall for a minute and more (0.49.2).
     */
    private void planWay(long t) {
        lastWayPlan = t;
        Level level = level();
        boolean[] hidden = {false};
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        FleeRoute.Air air = (x, y, z) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) { hidden[0] = true; return false; }
            return open(chunk, q.set(x, y, z));
        };
        MouthRoute.Ground ground = (x, z) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) { hidden[0] = true; return level.getMaxBuildHeight(); }
            return chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15) + 1;
        };
        Vec3 r = roostPoint(home);
        MouthRoute.Way w = MouthRoute.plan(air, ground, new FleeRoute.Point(r.x, r.y, r.z));
        way.clear();
        wayFor = home.immutable();
        wayAt = t;
        if (w == null) {
            wayNone = true;
            wayMouth = 0;
            wayCave = 0.0;
            if (hidden[0]) { wayFor = null; wayRetryAt = t + WAY_RETRY; }
            note("no way to the sky within " + (int) MouthRoute.REACH + " blocks of cave" + (hidden[0] ? " (some of it not loaded: looked for again later)" : ""));
            return;
        }
        for (FleeRoute.Point p : w.points()) way.add(new Vec3(p.x(), p.y(), p.z()));
        wayNone = false;
        wayMouth = w.mouth();
        wayCave = w.cave();
        note(String.format(Locale.ROOT, "its way to the sky: %d points, %.0f blocks of cave to the mouth at %.1f %.1f %.1f, ending at %.1f %.1f %.1f",
                way.size(), wayCave, w.exit().x(), w.exit().y(), w.exit().z(), w.end().x(), w.end().y(), w.end().z()));
    }

    /** Where its way comes out of the cave (null without one). */
    @Nullable
    public Vec3 mouth() {
        return wayNone || way.isEmpty() ? null : way.get(Math.min(wayMouth, way.size() - 1));
    }

    /** How far its way runs through the cave to the mouth (blocks; 0 without one). */
    public double wayCave() { return wayNone ? 0.0 : wayCave; }

    /** Whether a player (a spectator too) may see it go or come: within {@link #REST_RANGE} of its roost, its way's mouth or its end. */
    private boolean seenOnItsWay() {
        if (home != null && playerNear(roostPoint(home), REST_RANGE)) return true;
        if (wayNone || way.isEmpty()) return false;
        return playerNear(way.get(Math.min(wayMouth, way.size() - 1)), REST_RANGE) || playerNear(way.get(way.size() - 1), REST_RANGE);
    }

    private boolean playerNear(Vec3 at, double range) {
        for (Player p : level().players()) if (p.distanceToSqr(at) < range * range) return true;
        return false;
    }

    /** A player near its home ({@link #STRAY_UNSEEN}), or with its home in clear sight. */
    private boolean homeWatched() {
        Vec3 h = roostPoint(home);
        return playerNear(h, STRAY_UNSEEN) || (level() instanceof ServerLevel l && MadeLand.at(level(), home) && BatSpawner.seenByAnyone(l, h));
    }

    /** Out for the night: off along its way where a player may see it go (or always, {@code seen}), else out at once. */
    private void goOut(boolean seen) {
        if (seen || seenOnItsWay()) leaveForTheNight();
        else outNow();
    }

    /**
     * Home from the night: back along its way where a player may see it come soon after its time (or always,
     * {@code seen}), else home at once.
     */
    private void comeHome(boolean seen) {
        if (strayed && !seen) {
            // off across the sky having lost its way back in: home once nobody near home, nor in sight of it, sees it come
            if (home != null && homeWatched()) return;
            note("strayed out of the open: home now, unseen");
            homeNow();
            return;
        }
        boolean soon = BatRules.since(level().getDayTime(), BatRules.backAt(seed())) < BatRules.SEEN_WINDOW;
        if ((seen || (soon && seenOnItsWay())) && home != null && hasWay(seen)) homeFromTheNight();
        else homeNow();
    }

    /** Off its roost calmly, one bat after another, and along its way out of the cave and up into the evening sky. */
    private void leaveForTheNight() {
        note("off out for the night along its way to the sky (" + way.size() + " points)");
        WENT_OUT.incrementAndGet();
        wentUp = level().getGameTime();
        if (landed()) leaveRoost();
        clearFlight();
        trip = LEAVING;
        tripTicks = 0;
        blocked = 0;
        tripRoute.addAll(way);
        retarget = 0;
        setFlight(BatFlock.EMERGE);
        flightSoundIn = 30 + random.nextInt(20);
    }

    /** Out for the night now: drawn nowhere, waiting at its home roost (so its chunk stays its home's) till morning. */
    private void outNow() {
        note("out for the night");
        clearFlight();
        entityData.set(DATA_LANDED, false);
        entityData.set(DATA_OUT, true);
        if (home != null) setCentre(roostPoint(home));
        drift = Vec3.ZERO;
        path.clear();
        awayTicks = 0;
        fledFrom = null;
        setFlight(BatFlock.MILL);
    }

    /**
     * Back from the far end of its way across the sky (its bats gathering in), along it into the cave, and in to hang at
     * home. It starts back from the furthest of its way the world still runs round (past every player's simulation
     * distance it would wait there frozen, its bats milling in the sky); where not even its mouth does, it is home now.
     */
    private void homeFromTheNight() {
        int k = MouthRoute.furthestRunning(way, Math.min(wayMouth, way.size() - 1), this::runsRound);
        if (k < 0) {
            note("home from the night: the world does not run round its way's mouth, so home now");
            homeNow();
            return;
        }
        Vec3 start = way.get(k);
        note(String.format(Locale.ROOT, "home from the night along its way, from %.1f %.1f %.1f (%d of its %d points across the sky)", start.x, start.y, start.z,
                k - Math.min(wayMouth, way.size() - 1), way.size() - 1 - Math.min(wayMouth, way.size() - 1)));
        CAME_HOME.incrementAndGet();
        wentUp = level().getGameTime();
        clearFlight();
        strayed = false;
        entityData.set(DATA_OUT, false);
        entityData.set(DATA_LANDED, false);
        setCentre(start);
        drift = Vec3.ZERO;
        trip = RETURNING;
        tripTicks = 0;
        blocked = 0;
        for (int i = k - 1; i >= 0; i--) tripRoute.add(way.get(i));
        // its way home should a fright turn it off it: home, then out along its way
        path.clear();
        path.add(roostPoint(home));
        for (Vec3 p : way) { if (path.size() >= PATH_MAX) break; path.add(p); }
        fledFrom = null;
        retarget = 0;
        setFlight(BatFlock.EMERGE);
        flightSoundIn = 20;
    }

    /** Home now, hanging at once. With its home's ceiling gone, it flies about where home was and hangs where it can (home then). */
    private void homeNow() {
        note("home from the night");
        clearFlight();
        strayed = false;
        entityData.set(DATA_OUT, false);
        if (home != null && MadeLand.at(level(), home) && ceiling(level(), home)) {
            hangAt(home);
            path.clear();
            awayTicks = 0;
            return;
        }
        if (home != null) setCentre(roostPoint(home));
        home = null;
        entityData.set(DATA_LANDED, false);
        millAt = centre();
        millTicks = 20;
        setFlight(BatFlock.MILL);
    }

    /**
     * On its way out or home: on to the next point of its way ({@link #nextOnTrip}); at the end of it, out for the night,
     * or in to hang at home. Its way shut ({@link #TRIP_BLOCKED}; the way is planned again) it is out for the night if it
     * is out under the open sky already, else it circles and finds somewhere to hang; too long on it ({@link #TRIP_MAX})
     * it is out, or off it.
     */
    private void tripTick(Vec3 c) {
        tripTicks++;
        if (blocked >= TRIP_BLOCKED) {
            note("its way is shut: it will be planned again");
            wayFor = null;
            // out under the open sky already, it is out for the night
            if (trip == LEAVING && c.y >= level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(c.x), Mth.floor(c.z))) outNow();
            else endTrip();
            return;
        }
        if (tripTicks > TRIP_MAX) {
            note("too long on its way");
            if (trip == LEAVING) outNow();
            else endTrip();
            return;
        }
        double reach = tripExact ? EXACT_REACHED : HOP_REACHED;
        if (target == null || retarget <= 0 || c.distanceToSqr(target) < reach * reach) {
            target = nextOnTrip(c);
            retarget = target == null ? 0 : 60;
            if (target == null) tripDone();
        }
    }

    /**
     * The next point of its way out or home: across the open sky the furthest of the next few in clear sight, but never
     * on past the mouth into the cave; in the cave (and on the way in, from its mouth), one point after another, as the
     * way was planned through it, flown to exactly ({@link #tripExact}: a stream swinging wide at a bend there, or
     * diving in at the mouth, runs into its rock).
     */
    @Nullable
    private Vec3 nextOnTrip(Vec3 c) {
        List<Vec3> r = tripRoute;
        double reach = tripExact ? EXACT_REACHED : HOP_REACHED;
        while (!r.isEmpty() && r.get(0).distanceToSqr(c) < reach * reach) {
            r.remove(0);
            blocked = 0;
        }
        tripExact = false;
        if (r.isEmpty()) return null;
        // in the cave, or with the cave next after the point it makes for (its mouth, on the way in): exactly to that point
        tripExact = underCover(c) || underCover(r.get(0)) || (r.size() > 1 && underCover(r.get(1)));
        if (tripExact) return r.get(0);
        for (int i = Math.min(r.size() - 1, ROUTE_LOOK); i > 0; i--) {
            Vec3 p = r.get(i);
            if (p.distanceToSqr(c) > ROUTE_SIGHT * ROUTE_SIGHT || !clear(c, p)) continue;
            boolean inside = false;
            for (int j = 0; j <= i && !inside; j++) inside = underCover(r.get(j));
            if (inside) continue;
            r.subList(0, i).clear();
            blocked = 0;
            return p;
        }
        return r.get(0);
    }

    /** Under the land's cover (rock, earth or trees over it): in the cave, not out under the open sky. */
    private boolean underCover(Vec3 p) {
        return p.y < level().getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z));
    }

    /** At the end of its way: out over the land, it is out for the night; home again, it flies in to hang at home (if safe). */
    private void tripDone() {
        if (trip == LEAVING) { outNow(); return; }
        trip = STAY;
        if (home != null && ceiling(level(), home) && homeSafe()) {
            note("back in: flying in to hang at home");
            landPos = home;
            landAt = roostPoint(home);
            approachTicks = 0;
            target = landAt;
            millAt = null;
            setFlight(BatFlock.CRUISE);
        } else {
            note("back in, but home is not safe: it hangs near by");
            endFlight();
        }
    }

    private void endTrip() {
        trip = STAY;
        tripRoute.clear();
        endFlight();
    }

    /** For /depths bats dusk: off out for the night now, along its way (planned now if need be). False when it has none or is out. */
    public boolean leaveNow() {
        if (out() || home == null || !hasWay(true)) return false;
        if (!atHome()) {
            clearFlight();
            hangAt(home);
        }
        goOut(true);
        return true;
    }

    /** For /depths bats dawn: home from the night now, along its way. False when it is not out. */
    public boolean backNow() {
        if (!out()) return false;
        comeHome(true);
        return true;
    }

    /** For /depths bats way: plans its way to the sky from home again now. False when it has none. */
    public boolean planWayNow() {
        if (home == null) return false;
        planWay(level().getGameTime());
        return !wayNone;
    }

    // ------------------------------------------------------------------------------------------------ the ambush

    /**
     * Server, every other tick its bats stream along: a Mossback lying still in the plants with its jaws within reach of
     * the stream ({@link MossbackEntity#canSnapAt}), not behind it, has its one try at it as it goes by, and snaps a bat
     * out of it {@link #SNAP_CHANCE} of the time.
     */
    private void ambush(Vec3 c) {
        long now = level().getGameTime();
        for (MossbackEntity m : level().getEntitiesOfClass(MossbackEntity.class, new AABB(c, c).inflate(MossbackEntity.SNAP_REACH + 3.0),
                MossbackEntity::lyingInWait)) {
            if (!m.canSnapAt(c) || !m.triesFor(getId(), now)) continue;
            if (now > sureSnapsUntil && random.nextDouble() >= SNAP_CHANCE) {
                note("went by a Mossback lying in wait #" + m.getId() + ": its snap missed");
                continue;
            }
            snapped(m, c);
            return;
        }
    }

    /**
     * Mossback {@code m} snapped a bat out of the stream at {@code at}: one bat fewer (the colony is gone with its last),
     * the clients pull that bat into its jaws, and the stream bursts away from the snap.
     */
    private void snapped(MossbackEntity m, Vec3 at) {
        Vec3 jaws = m.mouth();
        note(String.format(Locale.ROOT, "a Mossback lying in wait #%d snapped a bat out of the stream (%.1f blocks from its jaws): %d left",
                m.getId(), jaws.distanceTo(at), count() - 1));
        SNAPPED.incrementAndGet();
        m.snapBat(at);
        entityData.set(DATA_JAWS, new Vector3f((float) jaws.x, (float) jaws.y, (float) jaws.z));
        entityData.set(DATA_SNAPS, entityData.get(DATA_SNAPS) + 1);
        if (count() <= 1) { discard(); return; }
        setCount(count() - 1);
        scatter(jaws, m);
    }

    /** Whether its bats are in a stream (fleeing, flying home or in, out to the sky or back): what a Mossback in wait can snap at. */
    private boolean streaming() {
        byte f = flight();
        return f == BatFlock.STREAM || f == BatFlock.CRUISE || f == BatFlock.EMERGE;
    }

    // ------------------------------------------------------------------------------------------------ in the air

    private void flyTick() {
        flightTicks++;
        if (retarget > 0) retarget--;
        Vec3 c = centre();
        // out in the open with the world about to stop running round it: never left frozen there, milling in the sky
        if (inTheOpen(c) && !runsRound(c)) {
            offTheEdge();
            return;
        }
        // a Mossback on the move close by turns it away again
        if (tickCount % 4 == 0) {
            LivingEntity h = hunterNear(c, FLY_SHY);
            if (h != null && (startledFrom == null || h.position().distanceToSqr(c) + 1.0 < startledFrom.distanceToSqr(c))) {
                fleeFrom(h.getEyePosition(), h, false);
                return;
            }
        }
        // a Mossback lying in wait by the stream may snap one of its bats out of it
        if (tickCount % 2 == 0 && streaming()) {
            ambush(c);
            if (isRemoved()) return;
        }
        if (startledFrom != null) fleeing(c);
        else if (homing) homingTick(c);
        else if (trip != STAY) {
            tripTick(c);
            if (out()) return;                     // out for the night now, parked at home: not to be steered back
        } else if (landAt == null) {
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
        double speed = startledFrom != null ? FLEE_SPEED : trip != STAY ? TRIP_SPEED : homing || (target != null && landAt == null) ? HOME_SPEED
                : landAt != null ? APPROACH_SPEED : MILL_DRIFT;
        Vec3 want = Vec3.ZERO;
        if (aim != null) {
            Vec3 to = aim.subtract(c);
            double d = to.length();
            if (landAt != null) speed = Math.min(speed, 0.03 + d * 0.08);     // slowing in to the roost
            if (millAt != null && target == null) speed = Math.min(speed, d * 0.05);
            if (d > 1.0E-4) want = to.scale(Math.min(speed, d) / d);
        }
        // in the cave, on its way out or in and flying home alike, it flies its points exactly: a centre swinging wide
        // at a bend, or diving in at the mouth, runs into the rock (and flying home, gave up at a mouth it bounced off)
        boolean exact = (trip != STAY && tripExact) || (homing && underCover(c));
        drift = exact ? want : drift.add(want.subtract(drift).scale(STEER));
        Vec3 next = c.add(drift);
        BlockPos here = BlockPos.containing(c);
        if (!runs(BlockPos.containing(next)) || (trip == LEAVING && !tripExact && !runsRound(next))) {
            // the world past here is not running (past every player's simulation distance): flown on into it, it would
            // wait there frozen, its bats milling in the sky. On its way out, out over the land, it is out for the night
            // here; else it turns back as from rock
            if (trip == LEAVING) {
                note("its way out runs on past where the world runs: out for the night here");
                outNow();
                return;
            }
            drift = drift.scale(-0.3);
            if (startledFrom != null || trip != STAY) blocked++;
            target = null;
            retarget = 0;
            return;
        }
        if (open(level(), here) && !open(level(), BlockPos.containing(next))) {
            // rock ahead: back off, and a new way at once
            drift = drift.scale(-0.3);
            if (landAt != null) { abandonLanding(); roostFails++; }
            if (startledFrom != null || trip != STAY) blocked++;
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
        // in the cave it keeps to the cave: under the land, never out of its mouth into the open (FLEE_OUTSIDE); and it
        // keeps to where the world runs
        boolean inside = !FLEE_OUTSIDE && !inTheOpen(c);
        FleeRoute.Air air = (x, y, z) -> {
            q.set(x, y, z);
            return MadeLand.at(level(), q) && runs(q) && open(level(), q) && !(inside && openSky(x, y, z));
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
        return nextOn(route, c);
    }

    /** As {@link #nextOnRoute}, along any way {@code r} (its points passed are taken off it). */
    @Nullable
    private Vec3 nextOn(List<Vec3> r, Vec3 c) {
        while (!r.isEmpty() && r.get(0).distanceToSqr(c) < HOP_REACHED * HOP_REACHED) {
            r.remove(0);
            blocked = 0;
        }
        if (r.isEmpty()) return null;
        for (int i = Math.min(r.size() - 1, ROUTE_LOOK); i > 0; i--) {
            Vec3 p = r.get(i);
            if (p.distanceToSqr(c) <= ROUTE_SIGHT * ROUTE_SIGHT && clear(c, p)) {
                r.subList(0, i).clear();
                blocked = 0;
                return p;
            }
        }
        return r.get(0);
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
        boolean inside = !FLEE_OUTSIDE && !inTheOpen(c);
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
            if (!MadeLand.at(level(), tp) || !runs(tp) || !roomy(level(), tp) || (inside && inTheOpen(t)) || !clear(c, t)) continue;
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

    /** A hop of a few blocks anywhere in clear sight in its cave (moving on from where there is nowhere to hang). */
    @Nullable
    private Vec3 wanderHop(Vec3 c) {
        boolean inside = !inTheOpen(c);
        for (int i = 0; i < FLEE_TRIES; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.35, random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 t = c.add(dir.normalize().scale(HOP_MIN + random.nextDouble() * (HOP_MAX - HOP_MIN)));
            BlockPos tp = BlockPos.containing(t);
            if (MadeLand.at(level(), tp) && runs(tp) && roomy(level(), tp) && !(inside && inTheOpen(t)) && clear(c, t)
                    && hunterNear(t, BatRules.HUNTER) == null) return t;
        }
        return null;
    }

    /**
     * Looks for a ceiling to hang from near it; flies in to it when one is found, moves on a little when none is. Out in
     * the open no ceiling is for it ({@link #outside}).
     */
    private void planRoost(Vec3 c) {
        if (inTheOpen(c)) { outside(); return; }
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

    /**
     * Its flight over out in the open (a fright on its way out at dusk or in at dawn, its way in shut, or loaded there):
     * no ceiling out here is for it, and it never wanders the sky looking. At its time out at night it is out for the
     * night (its bats spread across the sky; home by morning); by day it flies straight home along its path (its way to
     * the sky, where its path is gone), in through the mouth. With no home in a cave it goes off across the sky, and
     * settles in a cave near by unseen ({@link #moveHouse}).
     */
    private void outside() {
        if (!homeIsCave()) {
            note("out in the open with no home in a cave: off across the sky, to settle in a cave near by");
            outNow();
            return;
        }
        if (BatRules.nightOut(level().getDayTime(), seed())) {
            note("out in the open at its time out: out for the night");
            outNow();
            return;
        }
        if (path.size() < 2 && hasWay(true)) {
            // its path from home is gone: home along its way to the sky, which comes in through the mouth
            path.clear();
            path.add(roostPoint(home));
            for (Vec3 p : way) { if (path.size() >= PATH_MAX) break; path.add(p); }
        }
        note("out in the open by day: straight home");
        startHome();
    }

    /**
     * Out in the open with the world about to stop running round it (every player going off past their simulation
     * distance): left to freeze there, its bats would mill on in the sky to anyone still in sight of it. On its way out
     * it is out for the night now; else it is home now, hanging (or, its home not loaded, off across the sky till it can
     * be home unseen).
     */
    private void offTheEdge() {
        if (trip == LEAVING) {
            note("out in the open where the world stops running: out for the night here");
            outNow();
            return;
        }
        if (home != null && MadeLand.at(level(), home) && ceiling(level(), home)) {
            note("out in the open where the world stops running: home now");
            clearFlight();
            strayed = false;
            hangAt(home);
            path.clear();
            awayTicks = 0;
            return;
        }
        note("out in the open where the world stops running, its home not loaded: off across the sky till it can be home unseen");
        outNow();
        strayed = true;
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
        if (++homingTicks > HOMING_MAX && home != null && inTheOpen(c)) {
            // it cannot find its way back in from out in the open: it never stays out there, nor takes a home there, but
            // goes off across the sky and is home once nobody is near home to see it come
            note("cannot find its way back in from the open: off across the sky, home unseen");
            STRAYED.incrementAndGet();
            outNow();
            strayed = true;
            return;
        }
        if (homingTicks > HOMING_MAX || home == null) {
            // it cannot find its way: wherever it hangs next is home (a cave's ceiling: never one out in the open)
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
        boolean inside = !inTheOpen(c);
        Vec3 best = null;
        double bestD = now;
        for (int i = 0; i < FLEE_TRIES; i++) {
            Vec3 dir = new Vec3(random.nextGaussian(), random.nextGaussian() * 0.4, random.nextGaussian());
            if (dir.lengthSqr() < 1.0E-6) continue;
            Vec3 t = c.add(dir.normalize().scale(HOP_MIN + random.nextDouble() * (HOP_MAX - HOP_MIN)));
            double d = t.distanceToSqr(home);
            if (d >= bestD) continue;
            BlockPos tp = BlockPos.containing(t);
            if (!MadeLand.at(level(), tp) || !runs(tp) || !roomy(level(), tp) || (inside && inTheOpen(t)) || !clear(c, t)) continue;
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
        boolean fleeing = startledFrom != null, tripping = trip != STAY;
        if (!fleeing && !homing && !tripping) return;
        if (--flightSoundIn > 0) return;
        flightSoundIn = FLIGHT_MIN + random.nextInt(FLIGHT_MAX - FLIGHT_MIN + 1) + (fleeing ? 0 : 14);
        if (!fleeing && !tripping && homingTicks > 200) return;
        Vec3 c = centre();
        level().playSound(null, c.x, c.y, c.z, ERSounds.BAT_FLIGHT.get(), SoundSource.NEUTRAL,
                (fleeing || tripping ? FLIGHT_REACH : HOME_FLIGHT_REACH) / 16.0F, 0.95F + random.nextFloat() * 0.12F);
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
        return !MadeLand.at(level(), anchor) || ceiling(level(), anchor);
    }

    /**
     * A ceiling to hang from within {@code reach} of {@code c}: of {@link #ROOST_TRIES} columns, the open block under
     * the first rock above each, with at least {@link #ROOST_DROP} blocks of open air under it and
     * {@link #ROOST_PATCH} faces of ceiling round it (a ceiling, not a crack), a cave's ({@link #shelter}: since 0.34.4,
     * never one out in the open), in clear sight; with {@code shy}, none where a player would startle it at once or near
     * a Mossback. The roomiest, nearest one, or null.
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
            if (!MadeLand.at(level, q) || !open(level, q)) continue;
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
            // a cave's ceiling, deep in the hill: never one under an overhang, a tree or a roof out in the open
            if (shelter(level, p, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES) != SHELTERED) continue;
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
     * For /depths bats land: hangs it at once from the best ceiling within a few blocks (looked for as when it flies),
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

    // ------------------------------------------------------------------------------------------------ in a cave, not out in the open

    /**
     * Whether the ceiling over {@code anchor} is a cave's ({@link BatHomes#sheltered}): the land's top ({@code type}'s
     * height, a column's first open block over its highest block of that kind) far enough over it in its own column and
     * all round. {@link #UNKNOWN} while any of the land it reads is not loaded.
     */
    static int shelter(Level level, BlockPos anchor, Heightmap.Types type) {
        int x = anchor.getX(), z = anchor.getZ(), r = BatHomes.ROUND;
        if (!MadeLand.at(level, x, z) || !MadeLand.at(level, x + r, z) || !MadeLand.at(level, x - r, z) || !MadeLand.at(level, x, z + r)
                || !MadeLand.at(level, x, z - r)) return UNKNOWN;
        return BatHomes.sheltered((hx, hz) -> level.getHeight(type, hx, hz), x, anchor.getY(), z) ? SHELTERED : IN_THE_OPEN;
    }

    /**
     * Whether it has a home in a cave to go to: one, and not out in the open as the world's own homes are judged (the
     * land's top with its trees: the homes the world set down all pass). False for a home an older build let it take
     * under an overhang or a roof, or one whose cave was dug open; true while what it reads round it is not loaded.
     */
    private boolean homeIsCave() {
        return home != null && shelter(level(), home, Heightmap.Types.WORLD_SURFACE) != IN_THE_OPEN;
    }

    /** Out in the open: nothing of the land (leaves aside) over {@code p}. False where its column is not loaded. */
    private boolean inTheOpen(Vec3 p) {
        int x = Mth.floor(p.x), z = Mth.floor(p.z);
        return MadeLand.at(level(), x, z) && p.y >= level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /** The block (x, y, z), in a loaded chunk, has nothing of the land (leaves aside) over it: open sky. */
    private boolean openSky(int x, int y, int z) {
        return y >= level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    /**
     * Whether the world runs at {@code p}: its chunk ticks entities (inside some player's simulation distance, or kept
     * loaded). A colony flown on past that waits frozen where it is (its bats milling in the sky, to anyone who sees it),
     * so it never goes there.
     */
    private boolean runs(BlockPos p) {
        return !(level() instanceof ServerLevel l) || l.isPositionEntityTicking(p);
    }

    /** Whether the world runs at {@code p} and a chunk all round it: a player stepping a little further off does not leave it frozen. */
    private boolean runsRound(Vec3 p) {
        BlockPos b = BlockPos.containing(p);
        return runs(b) && runs(b.offset(16, 0, 0)) && runs(b.offset(-16, 0, 0)) && runs(b.offset(0, 0, 16)) && runs(b.offset(0, 0, -16));
    }

    /**
     * It has no home in a cave (one an older build let it take out in the open, under an overhang or a roof; the rock
     * over it dug away; or none at all), and nobody is near or its bats are out of sight: it moves to a cave near by
     * (Taran's card: "move to a cave near by, unseen"), at a home found by the world's own rules
     * ({@link CaveBatsFeature#site}) within {@link #HOUSE_REACH}, out of every player's sight and {@link #HOUSE_APART} from
     * any other colony, and hangs there. After {@link #HOUSE_LOOKS} looks that find none, it has left for good.
     */
    private void moveHouse() {
        BlockPos p = findCaveHome(home != null ? roostPoint(home) : centre());
        // lost in its cave with no home: a cave's ceiling near where it is does as well
        if (p == null && !out() && !inTheOpen(centre())) p = findRoost(centre(), ROOST_REACH + 4, false);
        if (p == null) {
            if (++houseLooks < HOUSE_LOOKS) return;
            note("no cave near to make its home in: it has left for good");
            LEFT.incrementAndGet();
            discard();
            return;
        }
        note("moves house to a cave at " + p.toShortString() + (home == null ? " (it had no home)" : " (its home at " + home.toShortString() + " was out in the open)"));
        MOVED_HOUSE.incrementAndGet();
        houseLooks = 0;
        clearFlight();
        strayed = false;
        entityData.set(DATA_OUT, false);
        hangAt(p);
        home = p.immutable();
        path.clear();
        awayTicks = 0;
        homeFails = 0;
        fledFrom = null;
        wayFor = null;                             // its way to the sky is looked for again, from its new home
        way.clear();
        wayNone = false;
    }

    /**
     * A home in a cave round {@code around}, by the rules the world's own homes keep ({@link CaveBatsFeature#site}: a
     * high ceiling over a drop, deep under the land, away from a Mossback den), in loaded chunks, out of every player's
     * sight and apart from other colonies. Null when the columns tried have none.
     */
    @Nullable
    private BlockPos findCaveHome(Vec3 around) {
        if (!(level() instanceof ServerLevel level)) return null;
        Terrain t = DeepWorld.terrain();
        IntBinaryOperator surface = (x, z) -> level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        int floor = (t != null ? t.shape.packFloor : level.getMinBuildHeight()) + BatHomes.FLOOR_CLEAR;
        for (int i = 0; i < HOUSE_TRIES; i++) {
            double a = random.nextDouble() * Math.PI * 2.0, r = 4.0 + random.nextDouble() * (HOUSE_REACH - 4.0);
            int x = Mth.floor(around.x + Math.cos(a) * r), z = Mth.floor(around.z + Math.sin(a) * r);
            // all the rock it reads round the column loaded (reading past it would make the chunks there)
            if (!MadeLand.within(level, x - 8, z - 8, x + 8, z + 8)) continue;
            int top = Math.min(surface.applyAsInt(x, z) - BatHomes.COVER, Mth.floor(around.y) + 24);
            int bottom = Math.max(floor, Mth.floor(around.y) - 96);
            CaveBatsFeature.Site s = CaveBatsFeature.site(level, x, z, top, bottom, surface);
            if (s == null || (t != null && CaveBatsFeature.nearDen(t, s.anchor()))) continue;
            Vec3 c = roostPoint(s.anchor());
            if (!level.getEntitiesOfClass(BatColony.class, new AABB(c, c).inflate(HOUSE_APART), e -> e != this && e.isAlive()).isEmpty()) continue;
            if (BatSpawner.seenByAnyone(level, c)) continue;
            return s.anchor();
        }
        return null;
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
        tag.putInt("Full", full);
        if (grownDay != Long.MIN_VALUE) tag.putLong("Grown", grownDay);
        if (out()) tag.putBoolean("Out", true);
        if (wayFor != null) {
            tag.put("WayFor", NbtUtils.writeBlockPos(wayFor));
            tag.putLong("WayAt", wayAt);
            if (wayNone) tag.putBoolean("WayNone", true);
            else {
                ListTag w = new ListTag();
                for (Vec3 p : way) { w.add(DoubleTag.valueOf(p.x)); w.add(DoubleTag.valueOf(p.y)); w.add(DoubleTag.valueOf(p.z)); }
                tag.put("Way", w);
                tag.putInt("WayMouth", wayMouth);
                tag.putDouble("WayCave", wayCave);
            }
        }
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
        full = tag.contains("Full") ? Math.max(tag.getInt("Full"), count()) : count();
        grownDay = tag.contains("Grown") ? tag.getLong("Grown") : Long.MIN_VALUE;
        entityData.set(DATA_OUT, tag.getBoolean("Out"));
        way.clear();
        wayFor = tag.contains("WayFor") ? NbtUtils.readBlockPos(tag.getCompound("WayFor")) : null;
        wayAt = tag.getLong("WayAt");
        wayNone = tag.getBoolean("WayNone");
        ListTag w = tag.getList("Way", Tag.TAG_DOUBLE);
        for (int i = 0; i + 2 < w.size(); i += 3) way.add(new Vec3(w.getDouble(i), w.getDouble(i + 1), w.getDouble(i + 2)));
        wayMouth = Mth.clamp(tag.getInt("WayMouth"), 0, Math.max(0, way.size() - 1));
        wayCave = tag.getDouble("WayCave");
        if (wayFor != null && !wayNone && way.isEmpty()) wayFor = null;      // a way that did not come back: planned again
        // saved in the air: what it was about there is not kept, so it is home at its first tick (settleAfterLoad)
        settleOnLoad = !landed() && !out();
    }

    /** For /depths bats watch: until this game time every colony writes what it does to the server log. */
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

    /** For /depths bats list: what it is doing. */
    public String describe() {
        StringBuilder b = new StringBuilder();
        if (out()) {
            b.append("out for the night (home from ").append(BatRules.backAt(seed())).append(" of the day's time)");
        } else if (trip == LEAVING) {
            b.append("leaving for the night, ").append(tripRoute.size()).append(" points of its way to the sky left");
        } else if (trip == RETURNING) {
            b.append("home from the night, ").append(tripRoute.size()).append(" points of its way left");
        } else if (landed()) {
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
        b.append(", ").append(count()).append(" bats");
        if (count() < full) b.append(" (").append(full).append(" before Mossbacks took some)");
        b.append(", seed ").append(seed());
        if (!wayKnown()) b.append(", its way to the sky not looked for yet");
        else if (wayNone) b.append(", no way to the sky");
        else b.append(String.format(Locale.ROOT, ", a way to the sky %.0f blocks of cave long (out %d to %d of the day's time)", wayCave,
                BatRules.leaveAt(seed()), BatRules.backAt(seed())));
        if (kept) b.append(resting ? ", kept, resting (no player within " + (int) REST_RANGE + ")" : ", kept");
        if (unmet) b.append(", no player met yet");
        if (strayed) b.append(", strayed out of the open (home once nobody near home, or in sight of it, would see it come)");
        if (!landed() && !out() && inTheOpen(centre())) b.append(", out in the open");
        if (home != null) b.append(", home ").append(home.toShortString()).append(homeIsCave() ? "" : " (out in the open: it moves to a cave once nobody is near)");
        else b.append(", no home (it settles in a cave once nobody is near)");
        return b.toString();
    }

    // ------------------------------------------------------------------------------------------------ client

    /** The client's bats (null on the server, and before its first tick). */
    @Nullable public BatFlock flock() { return flock; }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps, boolean teleport) {
        if (Mth.square(x - getX()) + Mth.square(y - getY()) + Mth.square(z - getZ()) > LEAP * LEAP) {
            // moved, not flown (out for the night, or back from it): there at once
            setPos(x, y, z);
            setOldPosAndRot();
            lerpSteps = 0;
            return;
        }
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
        if (out()) {
            outOnClient(c);
            return;
        }
        if (dispersing) {
            // back before its bats were let go: they come anew
            flock = null;
            dispersing = false;
        }
        if (farOff(c)) {
            // far out of this client's sight: no bats here till it comes back near (0.38.1)
            flock = null;
            return;
        }
        boolean landed = landed();
        BatFlock f = flock;
        if (f == null || flockSeed != seed()) {
            // first sight of it: its bats already about it (hanging from the ceiling, if it roosts); home from the
            // night, gathering in from across the sky round where it starts back
            f = flock = new BatFlock(seed());
            flockSeed = seed();
            seenFlushes = entityData.get(DATA_FLUSHES);
            seenScatters = entityData.get(DATA_SCATTERS);
            seenSnaps = entityData.get(DATA_SNAPS);
            boolean gather = wasOut && !landed;
            for (int i = 0; i < Math.min(BatFlock.MAX, count()); i++) {
                if (!gather) { f.add(c.x, c.y, c.z); continue; }
                double a = random.nextDouble() * Math.PI * 2.0, r = GATHER * Math.sqrt(random.nextDouble());
                f.add(c.x + Math.cos(a) * r, c.y + (random.nextDouble() - 0.3) * GATHER * 0.5, c.z + Math.sin(a) * r);
            }
            wasLanded = landed;
            firstSight = true;
            roostedAt = null;
            settleWait = 0;
        }
        wasOut = false;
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
        // a Mossback lying in wait snapped one out of the stream: the bat nearest its jaws is pulled in (after the burst
        // the snap set off, which would only send it flying again)
        int snaps = entityData.get(DATA_SNAPS);
        if (snaps != seenSnaps) {
            seenSnaps = snaps;
            Vector3f j = entityData.get(DATA_JAWS);
            f.snatch(j.x, j.y, j.z);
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

        // those being pulled into a Mossback's jaws are still drawn, a few ticks more
        int want = Math.min(BatFlock.MAX, count()) + f.snatched();
        while (f.size() > want) f.remove(f.size() - 1);
        while (f.size() < want) {
            int i = f.add(c.x, c.y, c.z);
            if (roostedAt != null && i >= 0 && i < spotOrder.length) f.settleOn(i, spots.get(spotOrder[i]), 0);
        }
        gatherBodies(f, c);
        Level level = level();
        // hanging, those in the air (flying up to hang, or out on a loop) circle a little under the roost, not in its rock
        f.step(c.x, c.y - (landed ? MILL_UNDER : 0.0), c.z, (x, y, z) -> open(level, BlockPos.containing(x, y, z)));
        airChitter(f, landed);
    }

    /**
     * Client: now and then one of its bats in the air near the listener chitters, from where it flies (BatFlock.chitterGap;
     * the server knows only the centre, so each client picks from its own bats). Hanging, the roost's own chitter is the
     * server's ({@link #chitter}), and only a bat out on a loop chitters here.
     */
    private void airChitter(BatFlock f, boolean landed) {
        if (--airChitterIn > 0) return;
        boolean loops = landed && f.onlyLoops();
        if (landed && !loops) {
            airChitterIn = AIR_LOOK_AGAIN;
            return;
        }
        FarSight.Eye eye = FarSight.eye;
        Vec3 ear = eye == null ? null : eye.at();
        int i = ear == null ? -1 : f.inTheAirNear(ear.x, ear.y, ear.z, CHITTER_NEAR, random.nextDouble());
        if (i < 0) {
            airChitterIn = AIR_LOOK_AGAIN;
            return;
        }
        byte how = loops ? BatFlock.CRUISE : flight();
        airChitterIn = BatFlock.chitterGap(how, random.nextDouble());
        float pitch = (how == BatFlock.STREAM ? ALARM_PITCH : CHITTER_PITCH) + random.nextFloat() * PITCH_SPREAD;
        level().playLocalSound(f.x(i), f.y(i), f.z(i), ERSounds.BAT_CHITTER.get(), SoundSource.NEUTRAL, CHITTER_VOLUME, pitch, false);
        devAirChitters++;
    }

    /**
     * Client: whether this colony is too far from the camera for its bats to be wanted here ({@link #FAR_OFF} past its
     * sight range from the nearest of them; with none, {@link #FAR_BACK} past it from its centre, so they come back
     * before they could be seen and a colony on the edge does not come and go).
     */
    private boolean farOff(Vec3 c) {
        BatFlock f = flock;
        if (f == null || !flockBoxed(f)) return FarSight.beyond(c.x, c.y, c.z, SEEN_FROM, FAR_BACK);
        return FarSight.beyond(Math.min(c.x, flockBox[0]), Math.min(c.y, flockBox[1]), Math.min(c.z, flockBox[2]),
                Math.max(c.x, flockBox[3]), Math.max(c.y, flockBox[4]), Math.max(c.z, flockBox[5]), SEEN_FROM, FAR_OFF);
    }

    /**
     * Out for the night: bats still in the air, out across the sky, spread each its own way for {@link #DISPERSE_TICKS}
     * and are let go; a flock still hanging (out where nobody was near) is simply gone.
     */
    private void outOnClient(Vec3 c) {
        wasOut = true;
        BatFlock f = flock;
        if (f == null) return;
        if (!dispersing) {
            if (f.flying() * 2 < f.size()) { flock = null; return; }
            f.disperse();
            dispersing = true;
            disperseTicks = DISPERSE_TICKS;
        }
        f.clearBodies();
        Level level = level();
        f.step(c.x, c.y, c.z, (x, y, z) -> open(level, BlockPos.containing(x, y, z)));
        if (--disperseTicks <= 0) {
            flock = null;
            dispersing = false;
        }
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
