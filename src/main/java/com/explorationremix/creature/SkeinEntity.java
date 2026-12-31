package com.explorationremix.creature;

import com.explorationremix.plating.Grudge;
import com.explorationremix.plating.Plating;
import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.SilverCattailsBlock;
import com.explorationremix.combat.Stagger;
import com.explorationremix.combat.WindUp;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.creature.body.GiantCrawl;
import com.explorationremix.creature.body.LevelTerrain;
import com.explorationremix.creature.climb.ClimbMoveControl;
import com.explorationremix.creature.climb.ClimbNavigation;
import com.explorationremix.creature.climb.ClimbNodeEvaluator;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.MadeLand;
import com.explorationremix.world.terrain.Route;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.entity.IEntityAdditionalSpawnData;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.network.NetworkHooks;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.DoubleSupplier;

/**
 * The Skein: the Blue Reaches' cave crawler. A long, low, many-legged thing of overlapping cobalt-blue shell plates,
 * about eight blocks from the wedge of its head to the spurs of its tail, a seam of cyan light down its back. Most of
 * the time it lies motionless on a floor, a wall or the ceiling, only its feelers twitching; now and then it goes out
 * round the cave in erratic bursts, a cockroach's way: a dash, a dead stop, a snap to a new heading, another dash
 * ({@link SkeinGait}). Since 0.34.1 it crawls as the giant does ({@link GiantCrawl}, on its own sizes: {@link #CRAWL}):
 * the middle of its head held a set way out from the rock, over a smooth skin with no corners in it, so it runs up
 * walls and across ceilings as readily as over floors and never slips off them; it snaps round where it stands, darts
 * off along smooth curves (the climbing pathfinder finds its way, its head cuts the way's corners) and skids to a stop.
 * Its body follows its head's path ({@link SkeinTrail}), pouring over edges and round corners: along a smooth curve
 * through it ({@link SkeinSpine}), so however sharply the head snaps round, the body comes after it in a curve.
 *
 * <p>It minds a player only when they come close. Within about {@link #WATCH_RANGE} blocks it lifts its head and
 * watches them; within about {@link #STRIKE_RANGE}, if it can see or feel them, it rears its front into an S for half a
 * second (0.12.0 and 0.34.1: jaws wide, rattling faster and faster, trembling, eyes glinting; a strong attack landing
 * then stops the strike), its head snaps out of the S and its body lunges after ({@link SkeinStrike}), and it bites;
 * then it skitters round them and strikes again, two or three times, and leaves. Parried, or caught rearing by a strong
 * attack, it is thrown back along its rock, writhing. One by its tail gets the tail's lash, a light blow that throws
 * them back; one under it while it clings to a ceiling or high on a wall, it drops onto. It never chases: it strikes at
 * nobody further than {@link #STRIKE_LEASH} from where it first struck. Hurt from close by, it strikes back (or lashes
 * with its tail); from further off, it bolts. Hungry, it stalks a swarm of blue fireflies that has landed
 * near it ({@link FireflySwarm}), creeping up in short bursts and long freezes, strikes into it and eats a few; then it
 * is fed for a minute or three. It never goes into the Asurine Geodes, the Blue Reaches' refuge.
 *
 * <p>The head carries the main box; the body is {@link #SECTION_AT}.length sections along the trail, and one more for
 * its jaws ({@link Section}, Forge's multipart parts, as the ender dragon has), so any of it can be hit, and a hit on a
 * section hurts the Skein. The trail is saved with it and sent to each client that starts tracking it, so its body
 * comes back lying where it lay.
 */
public class SkeinEntity extends Monster implements ClimbMoveControl.Climber, IEntityAdditionalSpawnData, WindUp {
    // ------------------------------------------------------------------------------------------------ tuning
    /** Movement speed is blocks a tick at a speed of 1 (ClimbMoveControl): its bursts run at about a player's sprint. */
    public static final double HEALTH = 60.0, ARMOR = 6.0, SPEED = 0.29, KNOCKBACK_RESISTANCE = 0.8;
    static final float BITE = 6.0F;
    /** It strikes at a player this near its jaws that it can see, or nearer than {@link #TOUCH} (or touching its body). */
    static final double STRIKE_RANGE = 4.0, TOUCH = 1.6;
    /** It never lunges at anyone further than this from where it first struck (and never chases at all). */
    static final double STRIKE_LEASH = 8.0;
    /**
     * After this long without striking at a player (or once it has gone its own way beyond its leash from where it
     * struck), a new encounter starts where it next strikes.
     */
    static final int ENCOUNTER_TICKS = 600;
    /**
     * Half a second rearing at a player (0.12.0, Taran's pick, the same when it strikes back: its plates rattle faster
     * and faster, it trembles, its eyes glint, so the strike can be timed; a strong attack landing in it stops the
     * strike and stuns it, see WindUp), a quicker one at a swarm, the lunge, and four seconds before it strikes again:
     * one standing in reach is bitten every few seconds, not worried to death in a breath.
     */
    static final int REAR_TICKS = 10, SNAP_REAR_TICKS = 10, SWARM_REAR_TICKS = 5, LUNGE_TICKS = 8, STRIKE_COOLDOWN = 80;
    /**
     * The lunge (0.34.1, Taran's card "the head snaps out of the S, the body lunges after"): its body comes on after its
     * head at this pace (blocks a tick) for this many ticks, then skids to a stop: some four blocks in all. Its front
     * draws back down over this many ticks once the strike is over.
     */
    static final double LUNGE_PACE = 0.55;
    static final int LUNGE_DRIVE = 4, BACK_TICKS = 6;
    /**
     * After a strike at a player (Taran's card "circles and strikes again two or three times, then leaves"): it
     * skitters round them this far off, its goal this far round ahead of it, at this pace, for this long, then rears
     * again; after its last strike it bolts, and strikes at nobody for this long.
     */
    static final double CIRCLE_RADIUS = 3.4, CIRCLE_AHEAD = Math.toRadians(35), CIRCLE_PACE = 0.34;
    static final int CIRCLE_MIN = 14, CIRCLE_MAX = 28, AGAIN_MIN = 2, AGAIN_MAX = 3, LEAVE_COOLDOWN = 240;
    /**
     * Its tail's lash (Taran's card): at a player by its tail, not its head. Its tail swings away, then whips back
     * through where they stand: a light blow (this much) that throws them back (this hard). It lashes at a player within
     * this of the back half of its body, further than this from its jaws.
     */
    static final float LASH_HIT = 3.0F;
    static final double LASH_PUSH = 1.1, LASH_REACH = 1.7, LASH_HEAD_CLEAR = 2.5;
    static final int LASH_TICKS = 13, LASH_WHIP = 6, LASH_COOLDOWN = 40;
    /**
     * Its drop (Taran's card "drops on you from a ceiling or high wall"): clinging to a ceiling or a wall, with a player
     * below it this far down (blocks) and no further than this out across, it rears, lets go and falls on them, jaws
     * first; landed, it is dazed this long.
     */
    static final double DROP_BELOW_MIN = 2.2, DROP_BELOW_MAX = 12.0, DROP_ACROSS = 3.5;
    static final int DROP_DAZE = 8;
    /** A player this near that it can see it lifts its head to and watches (Taran's card), looked for this often. */
    static final double WATCH_RANGE = 10.0;
    static final int WATCH_LOOK = 10;
    /**
     * Parried, or caught rearing by a strong attack (Taran's card "thrown back, writhing"): it is thrown this far back
     * along its rock (blocks) over this many ticks, writhing while it reels; a plain blow shoves it this much a unit of
     * the blow's push (after its knockback resistance).
     */
    static final double THROWN = 1.8, SHOVED = 2.5;
    static final int THROWN_TICKS = 6;
    /** After a strike it skitters off this far before it freezes; hurt from afar, it bolts this far. */
    static final double AFTER_STRIKE_MIN = 3.0, AFTER_STRIKE_MAX = 6.0, BOLT_MIN = 10.0, BOLT_MAX = 20.0;
    /** A landed swarm this near draws it when hungry; it strikes into the swarm from this near. */
    static final double SWARM_SENSE = 12.0, SWARM_STRIKE = 2.6, SWARM_BITE = 1.4;
    /**
     * A stalk gives up after this long from its start (less than a swarm's longest stay, FireflySwarm.LAND_MAX, or it
     * never would), or once its bursts get nowhere; its outings are this long (it starts another while the swarm stays).
     */
    static final int STALK_GIVE_UP = 700;
    static final double STALK_BUDGET = 40.0;
    /** Ways it tries for a burst before it gives that pivot up (stalking only one: every way leads to the swarm). */
    static final int PATH_TRIES = 6;
    /**
     * Near the Deep Blue Rift's ledge path (this near it across, and this near its floor up or down) it now and then
     * sets out along the path as its rest ends (this share of them, and once a journey has started, none for a minute
     * or two after): to a spot this far along it, either way, keeping this far from its ends (and at least this far to
     * go, or it does not set out). It goes in runs of at most this many blocks, is there once within this far of it,
     * and gives the journey up after this long.
     */
    static final double JOURNEY_REACH = 16.0, JOURNEY_RISE = 12.0, JOURNEY_NEAR = 40.0, JOURNEY_FAR = 90.0, JOURNEY_END_GAP = 6.0,
            JOURNEY_LEAST = 24.0, JOURNEY_LEG = 14.0, JOURNEY_ARRIVE = 5.0, JOURNEY_CHANCE = 0.3;
    static final int JOURNEY_EVERY_MIN = 1200, JOURNEY_EVERY_MAX = 2400, JOURNEY_GIVE_UP = 2400;
    /**
     * The ways a journey's run tries in turn: how much of the run along the path it aims for, and how far that aim is
     * turned aside (degrees, the side drawn each snap). It goes straight on first, then shorter, then swerves round what
     * is in the way.
     */
    static final double[][] JOURNEY_TRIES = {{1, 0}, {0.5, 0}, {1, 35}, {1, -35}, {0.5, 70}, {0.5, -70}};
    /**
     * In the refuge it looks for the nearest open spot outside it on shells round it this far apart, out to this far,
     * with at most this many points to a shell (so they lie further apart far out; it looks again at every snap).
     */
    static final int WAY_OUT_STEP = 4, WAY_OUT_REACH = 48, WAY_OUT_POINTS = 200;
    /** A meal of fireflies keeps it fed for one to three minutes; it chews this long. */
    static final int MEAL_MIN = 1200, MEAL_MAX = 3600, EAT_TICKS = 50;
    /**
     * Lying still with no player (of any kind) within this, it lies dormant (0.17.0): its ticks are skipped until one
     * comes this near, or it is hurt. The Skeins set down with the world lie under every column, and each ticking costs
     * the server about as much as two sheep; this is further than a Skein is drawn at the default entity distance (83
     * blocks), so none is ever seen frozen, and as far as the caves round a player reach for the slow refill
     * ({@link BlueSpawnRules#REFILL_RADIUS}). Players are looked for once a second.
     */
    public static final double WAKE_RANGE = 96.0;
    static final int WAKE_LOOK = 20;
    /** Falling further than this, its body is laid afresh behind it where it lands (rather than left along its fall). */
    static final double AIR_REACH = 1.5;
    /** Landed: how far past its run through the air it looks back along its trail for the way its body lay; how much
     * keeping near that way counts against open rock (in half blocks of it) when it lays its body afresh. */
    static final double LANDING_LOOK_BACK = 2.0, LANDING_KEEP_WAY = 3.0;
    /** Half blocks of open rock a spawn spot needs behind the head ({@link #openLength}): room for most of its body. */
    public static final int BODY_ROOM = 10;
    /** A patter of feet every this many blocks it runs. */
    static final double PATTER_EVERY = 1.7;
    /** How much of the way to its new heading the drawn head turns each tick. */
    static final double HEAD_SNAP = 0.75;

    // ------------------------------------------------------------------------------------------------ crawling (0.34.1)
    /** How far out from the rock the middle of its head rides (blocks): about half its height. */
    public static final double RIDE = 0.35;
    /**
     * How it crawls (Taran's card "curved darts, quick stops"): over the rock as the giant does, on its own sizes
     * (GiantCrawl#SKEIN): its head {@link #RIDE} out from the rock over a skin with tight fillets; at a run it curves no
     * tighter than 1.4 blocks round (tighter as it slows to turn), standing it snaps round 43 degrees a tick; off at a run
     * in three ticks, skidding to a stop in four or five; a run taken in steps of a sixth of a block, so it hugs every
     * edge it pours over.
     */
    public static final GiantCrawl.Spec CRAWL = GiantCrawl.SKEIN;
    /**
     * Its way (as the pathfinder finds it, over the climbing nodes): its head heads for one node after another, on to
     * the next once within {@link #WAY_NEAR} of one (the last: {@link #WAY_END}), or within {@link #WAY_PASSED} and
     * behind it; with no headway for {@link #WAY_IDLE} ticks it gives the way up.
     */
    static final double WAY_NEAR = 1.1, WAY_END = 0.7, WAY_PASSED = 1.8;
    static final int WAY_IDLE = 20;

    // ------------------------------------------------------------------------------------------------ the body
    /** Its plates (the last one the tail's), each this far back along its body from the point under its head. */
    public static final int PLATES = 23;
    public static final double PLATE_START = 0.15, PLATE_STEP = 0.30;
    /** Its jaws are this far ahead of the point under its head. */
    public static final double HEAD_REACH = 0.8;
    /** Its length, head to spur tips (blocks). */
    public static final double BODY_LENGTH = PLATE_START + PLATE_STEP * (PLATES - 1) + 0.6;
    /** The trail it keeps: the whole body and the stretch behind it that the curve its body lies along looks to. */
    public static final double TRAIL_KEEP = BODY_LENGTH + 2.4;
    /** The hit sections along the body: how far back along it each lies, and its box (the head has the main box). */
    static final double[] SECTION_AT = {1.0, 2.0, 3.0, 4.0, 5.0, 6.0, 6.9};
    static final float[] SECTION_W = {1.25F, 1.15F, 1.05F, 0.95F, 0.85F, 0.75F, 0.6F},
            SECTION_H = {0.55F, 0.52F, 0.5F, 0.47F, 0.45F, 0.42F, 0.38F};
    /**
     * The stretch of trail the sections' boxes cover between them: from just inside the head's box (heading up or down
     * a wall, that box covers only its height of the body) to the tips of its spurs. Each box runs from half way to the
     * section before to half way to the one after.
     */
    static final double SECTIONS_FROM = 0.3, SECTIONS_TO = 7.3;
    /** Where each section's box starts and ends along the trail, after the head (0): see {@link #SECTIONS_FROM}. */
    private static final double[] SECTION_ENDS = sectionEnds();
    /**
     * The jaws' part: from the tips of its mandibles, this far ahead of the point under its head, back to this far
     * ahead, inside the head's box (heading up or down a wall, the head's box does not reach its jaws). The last part.
     */
    static final double JAWS_TIP = 1.0, JAWS_BACK = 0.25;
    static final float JAWS_W = 0.65F, JAWS_H = 0.4F;
    static final int JAWS = SECTION_AT.length;
    /**
     * Where along its trail its body is saved, and sent to a client that starts tracking it: its head, each of its
     * plates, and the end of what it keeps. A body laid back through these lies as it did, each plate where it was.
     */
    static final double[] KEPT_AT = keptAt();
    /** The joints of the curve its body lies along ({@link SkeinSpine}): far enough back for its tail and its last section. */
    public static final int SPINE_JOINTS = (int) Math.ceil(Math.max(PLATE_START + PLATE_STEP * (PLATES - 1) + 0.3, SECTIONS_TO) / SkeinSpine.LINK) + 1;

    public static double plateAt(int k) { return PLATE_START + PLATE_STEP * k; }

    private static double[] sectionEnds() {
        double[] e = new double[SECTION_AT.length + 2];
        e[1] = SECTIONS_FROM;
        for (int i = 1; i < SECTION_AT.length; i++) e[i + 1] = (SECTION_AT[i - 1] + SECTION_AT[i]) / 2.0;
        e[SECTION_AT.length + 1] = SECTIONS_TO;
        return e;
    }

    private static double[] keptAt() {
        double[] a = new double[PLATES + 2];
        for (int k = 0; k < PLATES; k++) a[k + 1] = plateAt(k);
        a[PLATES + 1] = TRAIL_KEEP;
        return a;
    }

    public static final ResourceKey<Biome> REFUGE = ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "asurine_geodes"));
    /**
     * The game's entity id counter (Entity.ENTITY_COUNTER, by its SRG name): ids for the sections are taken from it
     * right after the Skein's own, as the ender dragon takes its parts', so the client numbers them the same way.
     */
    @Nullable private static final AtomicInteger IDS = idCounter();

    // ------------------------------------------------------------------------------------------------ state
    public static final byte STILL = 0, SKITTER = 1, STALK = 2, REAR = 3, LUNGE = 4, BOLT = 5, EAT = 6, JOURNEY = 7, CIRCLE = 8,
            LASH = 9, DROP = 10;
    /** The state names, by id, for /depths skein. */
    public static final String[] STATE_NAMES = {"still", "skitter", "stalk", "rear", "lunge", "bolt", "eat", "journey", "circle",
            "lash", "drop"};
    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.BYTE);
    /** The side its rock is on (the nearest Direction's 3D value to its way in), or -1 while it falls. */
    private static final EntityDataAccessor<Byte> DATA_SURFACE = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.BYTE);
    /** The way its head points along its rock (the server's {@code forward}). */
    private static final EntityDataAccessor<Vector3f> DATA_FORWARD = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.VECTOR3);
    /** The way out from its rock under its head (its crawl's, 0.34.1): its box sits on the rock that way. */
    private static final EntityDataAccessor<Vector3f> DATA_UP = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.VECTOR3);
    /** What its strike, its lash or its drop is at (a point), for the client's drawing of its front and tail. */
    private static final EntityDataAccessor<Vector3f> DATA_AIM = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.VECTOR3);
    /** The player it watches (their entity id), or -1. */
    private static final EntityDataAccessor<Integer> DATA_WATCH = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.INT);
    /** Bit 1: it writhes (reeling); bit 2: its tail lashes to its right (else its left). */
    private static final EntityDataAccessor<Byte> DATA_FLAGS = SynchedEntityData.defineId(SkeinEntity.class, EntityDataSerializers.BYTE);
    private static final byte WRITHE = 1, LASH_RIGHT = 2;

    private final Section[] sections;
    private final SkeinTrail trail = new SkeinTrail(TRAIL_KEEP);
    private final SkeinSpine spine = new SkeinSpine(SPINE_JOINTS);
    private double airRun;                   // how far it has gone falling (each side reckons its own)
    // the point under its head where its trail runs, and its rock's way out there: each side its own (see followHead)
    @Nullable private Vec3 foot;
    private Vec3 footUp = new Vec3(0, 1, 0);
    private int trace;                       // ticks left to log its body's moves (/depths skein trace)
    private int laidAt = -1;                 // for the trace: the tick its trail was last laid afresh, and the way back from its head
    private Vec3 laidBack = Vec3.ZERO;
    private final SkeinGait gait = new SkeinGait();
    private final DoubleSupplier rnd = () -> random.nextDouble();
    private int stateTicks, stateLength;
    private Vec3 forward = new Vec3(0, 0, 1);
    // its crawl (0.34.1): on the server its head's, on the client only for the point under its head (footAt)
    private final GiantCrawl crawl = new GiantCrawl(CRAWL);
    private boolean crawlSet, falling;
    @Nullable private LevelTerrain rockView;
    private final Vector3d footV = new Vector3d(), footN = new Vector3d();
    @Nullable private Path way;              // the way its head crawls along now, node by node (see wayGoal)
    private int wayAt, wayIdle;
    private double wayBest;
    private boolean wayStuck;                // its last way was given up (no headway), not done
    private double pace;                     // the pace it means to go its way at (blocks a tick)
    @Nullable private Vec3 faceTo;           // with no way: a point it turns to where it stands (a snap, a rear)
    @Nullable private Vec3 runTo;            // with no way: a point it runs straight at over the rock (a lunge, a circle)
    private Vec3 shove = Vec3.ZERO;          // thrown back: the push left (blocks), spent over shoveTicks
    private int shoveTicks;
    private long thrownAt = -1;              // the game time it was last thrown back (a blow's own push after that is spent)
    @Nullable private Vec3 pivotWant;        // PIVOT: the way it snaps to
    @Nullable private Path pendingPath;      // PIVOT: the way the coming burst runs
    private double burstMoved;               // BURST: how far it has gone in this one
    private int strikesLeft;                 // strikes left at the player in this flurry, after this one (CIRCLE between)
    private double circleSide = 1.0;         // CIRCLE: which way round it goes (1 or -1)
    private int lashCooldown;
    private int circleFlips;                 // CIRCLE: how many times it has turned round the other way
    private boolean dropOn;                  // REAR: it means to drop on them, not lunge
    private boolean posed;                   // REAR: held coiled at where its aim was, for a picture (/depths skein state rear <ticks>)
    private boolean bitInDrop;               // DROP: it has bitten on the way down
    private int landedAt = -1;               // DROP: the state tick it landed on
    private int watched = -1;                // the player it watches (entity id), or -1
    // its front off the rock (each side alike, see frontTick): what it is doing, how many ticks into it, how high it may coil
    private int frontPhase = SkeinStrike.NONE, frontTicks;
    private double frontRise = SkeinStrike.COIL_RISE, frontFrom;
    private final SkeinStrike.Curve frontCurve = new SkeinStrike.Curve();
    @Nullable private Vec3 threat;           // BOLT: what it gets away from
    @Nullable private Vec3 dread;            // frozen at the sight of a giant Skein: where the giant is (it bolts from it)
    private int dreadTicks;
    @Nullable private FireflySwarm prey;     // STALK, and a strike into a swarm
    private long stalkSince;                 // STALK: when it set out after this swarm (its outings after it do not reset it)
    @Nullable private FireflySwarm shunned;  // a swarm it gave up on, left be while it sits where it was then
    @Nullable private BlockPos shunnedAt;
    private boolean outTried;                // where it keeps out of: it has set out for the way out (again only once a rest ends)
    @Nullable private Vec3 journeyTo;        // JOURNEY: where it is going
    @Nullable private Route journeyRift;     // JOURNEY: the rift whose ledge path it follows there
    private double journeyAt, journeyEnd;    // JOURNEY: how far along the path it has got, and where it is going
    private int journeyWay;                  // JOURNEY: which way along the path (1 or -1)
    private long journeyFrom;                // JOURNEY: when it set out
    private long nextJourney;                // the game time before which it sets out on no journey
    private boolean atSwarm;                 // REAR and LUNGE: the strike is at the swarm, not a player
    @Nullable private Vec3 strikeAt;         // LUNGE: where its head snaps out to (its aim as the strike began)
    @Nullable private Vec3 anchor;           // where it first struck in this encounter
    private long lastStrike = -ENCOUNTER_TICKS;
    private int strikeCooldown;
    private int hunger = 600;
    private double movedLast;
    private float stepDist;
    private boolean dormant;                 // server: lying still with no player near, its ticks skipped (WAKE_RANGE)

    // client-side animation state (see SkeinRenderer)
    public float run, runO, legPhase, legPhaseO, sway, swayO, shudder, shudderO, rear, rearO, jaw, jawO, glow, glowO;
    /** Client: how far through a rear at a player it is (0 to 1), for its tremble and its glow's flare; ticks into it. */
    public float windup, windupO;
    private int windupTicks;
    public float ripple = -1, rippleO = -1;
    public final float[] feelerYaw = new float[2], feelerYawO = new float[2], feelerPitch = new float[2], feelerPitchO = new float[2];
    private final float[] feelerYawT = new float[2], feelerPitchT = new float[2];
    private final int[] feelerTimer = new int[2];
    public final Quaternionf headOrient = new Quaternionf(), headOrientO = new Quaternionf();
    private Vec3 clientForward = new Vec3(0, 0, 1), clientUp = new Vec3(0, 1, 0);
    private double movedO;
    /**
     * Client: how much it writhes (reeling), how far through its tail's lash it is (0 to 1), how much it watches, and how
     * hard it grips (clinging to a wall or the ceiling).
     */
    public float writhe, writheO, lash, lashO, watch, watchO, grip, gripO;
    private int lashTicks;
    /** Client: where it watches (the player's eyes), and which way its tail lashes (1 its right, -1 its left). */
    private Vec3 watchAt = Vec3.ZERO;
    public float lashSide = 1.0F;

    public SkeinEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.sections = new Section[SECTION_AT.length + 1];
        for (int i = 0; i < SECTION_AT.length; i++) sections[i] = new Section(this, i, SECTION_W[i], SECTION_H[i]);
        sections[JAWS] = new Section(this, JAWS, JAWS_W, JAWS_H);
        if (IDS != null) setId(IDS.getAndAdd(sections.length + 1) + 1);
        // its head moves itself over the rock (moveHead): nothing of the game's own movement or collision
        this.noPhysics = true;
        this.xpReward = 25;
        gait.rest(40 + random.nextInt(200));
    }

    @Nullable
    private static AtomicInteger idCounter() {
        try {
            return (AtomicInteger) ObfuscationReflectionHelper.findField(Entity.class, "f_19843_").get(null);
        } catch (RuntimeException | IllegalAccessException e) {
            // without it the sections keep the ids they were made with (one after another all the same, as a rule)
            ExplorationRemix.LOGGER.warn("Skein: no entity id counter, its body sections take ids of their own", e);
            return null;
        }
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.ARMOR, ARMOR)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, BITE)
                .add(Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_RESISTANCE)
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_STATE, STILL);
        entityData.define(DATA_SURFACE, (byte) Direction.DOWN.get3DDataValue());
        entityData.define(DATA_FORWARD, new Vector3f(0, 0, 1));
        entityData.define(DATA_UP, new Vector3f(0, 1, 0));
        entityData.define(DATA_AIM, new Vector3f(0, 0, 0));
        entityData.define(DATA_WATCH, -1);
        entityData.define(DATA_FLAGS, (byte) 0);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new ClimbNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        // the Skein's mind is its own state machine (customServerAiStep), not goals
    }

    public byte state() { return entityData.get(DATA_STATE); }
    /**
     * Server: whether it is creeping up on swarm {@code s}, or striking into it. The swarm never sees that one coming,
     * though its fireflies flee every other hunter on the move ({@link FireflySwarm#hunterFlushRange}).
     */
    public boolean stalking(FireflySwarm s) {
        if (s == null || prey != s) return false;
        byte st = state();
        return st == STALK || (atSwarm && (st == REAR || st == LUNGE));
    }
    /** Server: lying dormant, no player near ({@link #WAKE_RANGE}). */
    public boolean dormant() { return dormant; }
    @Nullable public Direction surface() {
        byte b = entityData.get(DATA_SURFACE);
        return b < 0 ? null : Direction.from3DDataValue(b);
    }
    public SkeinTrail trail() { return trail; }
    /** The chain its body lies along, moved on each tick (see SkeinSpine). */
    public SkeinSpine spine() { return spine; }
    public SkeinGait gait() { return gait; }
    public Section[] sections() { return sections; }

    @Override public boolean onFloor() { return surface() == Direction.DOWN; }
    @Override public boolean canSteer() { return state() != LUNGE; }
    @Override public boolean airborne() { return falling; }
    @Override public boolean holdStill() { return clingsOffFloor(); }
    /** It climbs on its own; vines and ladders must not lift it the way they lift a player. */
    @Override public boolean onClimbable() { return false; }
    /** Nothing shoves it off its rock (it shoves, though). */
    @Override public boolean isPushable() { return false; }
    /** Its body trails eight blocks behind its box: keep drawing it while any of it is on screen. */
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(TRAIL_KEEP); }

    // ------------------------------------------------------------------------------------------------ the body's parts

    @Override public boolean isMultipartEntity() { return true; }
    @Override public PartEntity<?>[] getParts() { return sections; }

    @Override
    public void setId(int id) {
        super.setId(id);
        // the sections' ids follow the Skein's, on the server and on every client alike
        if (sections != null) for (int i = 0; i < sections.length; i++) sections[i].setId(id + i + 1);
    }

    /** A hit on a body section hurts the Skein. */
    boolean hurtFromSection(Section s, DamageSource source, float amount) {
        return hurt(source, amount);
    }

    /**
     * Sets each section's box over its stretch of the body ({@link #SECTIONS_FROM}), along the curve it is drawn along,
     * its underside on the rock there, thin across the rock and as wide as its part of the body whichever way the body
     * runs: a box kept upright would cover only its own height of a body running straight up a wall, and a blow at the
     * rest would go through to the rock. The jaws' part goes ahead of the head, the way the server has it heading.
     */
    private void placeSections() {
        double[] at = new double[6 * SECTION_ENDS.length], box = new double[6], head = new double[14];
        Vector3f sf = entityData.get(DATA_FORWARD);
        if (!spine.on(trail)) spine.lay(trail);
        spine.sampleAll(SECTION_ENDS, 1.0, at);
        // reared or striking (0.34.1), the boxes of its front go up with it, and its jaws' with its head: what is drawn
        // there can be hit there (its watching lifts its head too little to count)
        frontPose(1.0F, SECTION_ENDS, at, head, false);
        for (int i = 0; i < SECTION_AT.length; i++) {
            SkeinTrail.stretchBox(at, 6 * (i + 1), 6 * (i + 2), sections[i].getBbWidth(), sections[i].getBbHeight(), box);
            fit(sections[i], box);
        }
        double nx = at[3], ny = at[4], nz = at[5], fx, fy, fz;
        if (head[13] > 0.5) {
            // the way its head points off the rock, and its back faces
            fx = head[6]; fy = head[7]; fz = head[8];
            nx = head[9]; ny = head[10]; nz = head[11];
        } else {
            // along its rock at the head, or else the way the body runs into the head
            double along = sf.x * nx + sf.y * ny + sf.z * nz;
            fx = sf.x - nx * along; fy = sf.y - ny * along; fz = sf.z - nz * along;
            if (fx * fx + fy * fy + fz * fz < 1.0E-4) { fx = at[0] - at[6]; fy = at[1] - at[7]; fz = at[2] - at[8]; }
        }
        double fl = Math.max(1.0E-6, Math.sqrt(fx * fx + fy * fy + fz * fz));
        fx /= fl; fy /= fl; fz /= fl;
        double[] jaws = {at[0] + fx * JAWS_TIP, at[1] + fy * JAWS_TIP, at[2] + fz * JAWS_TIP, nx, ny, nz,
                at[0] + fx * JAWS_BACK, at[1] + fy * JAWS_BACK, at[2] + fz * JAWS_BACK, nx, ny, nz};
        SkeinTrail.stretchBox(jaws, 0, 6, JAWS_W, JAWS_H, box);
        fit(sections[JAWS], box);
    }

    /** Moves {@code s} to the box {minX, minY, minZ, maxX, maxY, maxZ}, its feet at the box's bottom middle. */
    private static void fit(Section s, double[] b) {
        s.xo = s.getX(); s.yo = s.getY(); s.zo = s.getZ();
        s.xOld = s.xo; s.yOld = s.yo; s.zOld = s.zo;
        s.setPos((b[0] + b[3]) / 2.0, b[1], (b[2] + b[5]) / 2.0);
        // after setPos, which sets the upright box its size gives (sections never tick, so it stays till the next)
        s.setBoundingBox(new AABB(b[0], b[1], b[2], b[3], b[4], b[5]));
    }

    /**
     * Whether it feels {@code e} against its body: {@code e}'s box against the head's box or a section's, with a clear
     * line from that part to it (it feels nobody through a door, a pane, bars or rock). Not by the jaws' box: that
     * reaches past its head, through a trapdoor it presses on, and a player at its jaws is near by the eyes' clip.
     */
    private boolean touches(Entity e) {
        AABB b = e.getBoundingBox();
        if (getBoundingBox().inflate(0.4).intersects(b) && clearTo(getBoundingBox().getCenter(), e)) return true;
        for (Section s : sections)
            if (s.index != JAWS && s.getBoundingBox().inflate(0.4).intersects(b) && clearTo(s.getBoundingBox().getCenter(), e)) return true;
        return false;
    }

    // ------------------------------------------------------------------------------------------------ geometry

    /** The way out from its rock under its head: its crawl's on the server, as the server sends it on the client. */
    public Vec3 up() {
        if (!level().isClientSide && crawlSet) return new Vec3(crawl.up.x, crawl.up.y, crawl.up.z);
        return syncedUp();
    }

    private Vec3 syncedUp() {
        Vector3f u = entityData.get(DATA_UP);
        double l = Math.sqrt(u.x * u.x + u.y * u.y + u.z * u.z);
        return l > 0.5 ? new Vec3(u.x / l, u.y / l, u.z / l) : new Vec3(0, 1, 0);
    }

    private static Vec3 normal(@Nullable Direction rock) {
        return rock == null ? new Vec3(0, 1, 0) : Vec3.atLowerCornerOf(rock.getOpposite().getNormal());
    }

    /** How far the middle of its box lies out from its rock along {@code up}: its box sits on the rock that way. */
    private double boxOut(Vec3 up) {
        double w = getBbWidth() / 2.0, h = getBbHeight() / 2.0;
        return Math.abs(up.x) * w + Math.abs(up.y) * h + Math.abs(up.z) * w;
    }

    /** The point on its rock under the middle of its head (its box sits on the rock there: its side against a wall). */
    public Vec3 feet(Vec3 up) {
        return position().add(0, getBbHeight() / 2.0, 0).subtract(up.scale(boxOut(up)));
    }

    /** The middle of its head, from its box and its way out {@code up} (the box sits on the rock under it). */
    private Vec3 headAt(Vec3 up) {
        return position().add(0, getBbHeight() / 2.0, 0).add(up.scale(RIDE - boxOut(up)));
    }

    /** The way its head points along its rock. */
    public Vec3 lookDir() { return forward; }
    public Vec3 bodyCentre() { return feet(up()).add(up().scale(0.25)); }

    /** Its jaws: ahead of its head on the rock, or where its front has put them, reared or striking. */
    public Vec3 mouth() {
        double[] h = new double[6];
        if (frontHead(1.0F, h) > 0.0) {
            double[] j = new double[3];
            SkeinStrike.jaws(h, j);
            return new Vec3(j[0], j[1], j[2]);
        }
        return feet(up()).add(forward.scale(HEAD_REACH)).add(up().scale(0.15));
    }

    public Vec3 eyes() { return feet(up()).add(forward.scale(0.5)).add(up().scale(0.35)); }

    private boolean clingsOffFloor() {
        Direction d = surface();
        return d != null && d != Direction.DOWN;
    }

    /** Whether there is rock against side {@code d} of {@code box} (for {@code who}'s collisions; null for anyone's). */
    private static boolean rockBeside(CollisionGetter level, @Nullable Entity who, AABB box, Direction d) {
        double e = 0.08, m = 0.06;
        AABB slab = switch (d) {
            case DOWN -> new AABB(box.minX + m, box.minY - e, box.minZ + m, box.maxX - m, box.minY, box.maxZ - m);
            case UP -> new AABB(box.minX + m, box.maxY, box.minZ + m, box.maxX - m, box.maxY + e, box.maxZ - m);
            // the sides reach almost to the box's bottom and top, so it keeps hold of a wall until it is over its edge
            case WEST -> new AABB(box.minX - e, box.minY + 0.02, box.minZ + m, box.minX, box.maxY - 0.02, box.maxZ - m);
            case EAST -> new AABB(box.maxX, box.minY + 0.02, box.minZ + m, box.maxX + e, box.maxY - 0.02, box.maxZ - m);
            case NORTH -> new AABB(box.minX + m, box.minY + 0.02, box.minZ - e, box.maxX - m, box.maxY - 0.02, box.minZ);
            case SOUTH -> new AABB(box.minX + m, box.minY + 0.02, box.maxZ, box.maxX - m, box.maxY - 0.02, box.maxZ + e);
        };
        return !level.noCollision(who, slab);
    }

    // ------------------------------------------------------------------------------------------------ moving (0.34.1)

    /** The rock round it as its head feels it (never loading a chunk to read it). */
    private LevelTerrain rock() {
        if (rockView == null) rockView = new LevelTerrain(level(), true);
        return rockView;
    }

    /** Its box where its head is: sitting on the rock under the middle of its head, its side against a wall. */
    private void placeBox() {
        Vector3d p = crawl.pos, u = crawl.up;
        double out = boxOut(new Vec3(u.x, u.y, u.z)) - RIDE;
        setPos(p.x + u.x * out, p.y + u.y * out - getBbHeight() / 2.0, p.z + u.z * out);
        setDeltaMovement(Vec3.ZERO);
        setOnGround(!falling && u.y > 0.7);
    }

    /**
     * Its head's crawl set down where its box is (loaded from a save; set down by the spawner, a command or an egg), out
     * from the rock nearest it; with no rock near, it falls.
     */
    private void setCrawl() {
        Vec3 u = syncedUp();
        Vec3 c = headAt(u);
        crawl.place(c.x, c.y, c.z, forward.x, forward.y, forward.z);
        crawl.up.set(u.x, u.y, u.z);
        crawlSet = true;
        if (crawl.settle(rock())) placeBox();
        else startFall(Vec3.ZERO);
    }

    /** It lets go of its rock, or the rock went from under it: it falls, at {@code v} (blocks a tick) to start with. */
    private void startFall(Vec3 v) {
        falling = true;
        crawl.fallVelocity.set(v.x, v.y, v.z);
        crawl.speed = 0.0;
        way = null;
        runTo = null;
        shoveTicks = 0;
    }

    /**
     * Server, each tick after its mind: its head crawls a step along its way at its pace (or straight at a point it runs
     * at, or turns where it stands to one it faces, or skids to a stop, or lies still), or is thrown back along its rock,
     * and its box goes where its head is. With the rock under it gone it falls, until it lands.
     */
    private void moveHead() {
        if (isPassenger()) {
            // carried off (a boat, a cart): it rides where it is put, and feels for rock again once let off
            crawlSet = false;
            falling = false;
            return;
        }
        if (!crawlSet) {
            setCrawl();
            if (falling) return;
        }
        if (falling) {
            // it turns over onto its feet as it falls
            Vector3d u = crawl.up;
            if (u.y < 0.999) {
                Vec3 nu = new Vec3(u.x, u.y, u.z);
                if (nu.y < -0.99) nu = nu.add(forward.cross(nu).scale(0.3));
                nu = nu.lerp(new Vec3(0, 1, 0), 0.3).normalize();
                crawl.up.set(nu.x, nu.y, nu.z);
                Vec3 h = new Vec3(crawl.heading.x, crawl.heading.y, crawl.heading.z);
                Vec3 f = h.subtract(nu.scale(h.dot(nu)));
                if (f.lengthSqr() > 1.0E-6) { f = f.normalize(); crawl.heading.set(f.x, f.y, f.z); }
            }
            if (crawl.fall(rock())) {
                falling = false;
                crawl.speed = 0.0;
            }
            placeBox();
            return;
        }
        if (shoveTicks > 0) {
            // thrown back: the most of the push at once, the rest eased out
            Vec3 d = shoveTicks == 1 ? shove : shove.scale(0.45);
            shove = shove.subtract(d);
            shoveTicks--;
            crawl.speed = 0.0;
            if (!crawl.slide(rock(), d.x, d.y, d.z)) { startFall(d.scale(0.5)); return; }
            placeBox();
            return;
        }
        if (Stagger.reeling(this)) { way = null; runTo = null; faceTo = null; pace = 0.0; }
        Vec3 goal = way != null ? wayGoal() : null;
        if (goal == null && runTo != null) goal = runTo;
        double want = goal == null ? 0.0 : pace;
        if (goal == null) goal = faceTo;
        boolean held = true;
        if (goal != null) held = crawl.step(rock(), goal.x, goal.y, goal.z, want);
        else if (crawl.speed > 1.0E-4 || (tickCount + getId()) % 10 == 0) {
            // skidding to a stop; or lying still it holds where it is (felt again now and then: the rock may have gone)
            Vector3d p = crawl.pos, h = crawl.heading;
            held = crawl.step(rock(), p.x + h.x * 4.0, p.y + h.y * 4.0, p.z + h.z * 4.0, 0.0);
        }
        if (!held) { startFall(Vec3.ZERO); return; }
        placeBox();
    }

    /**
     * The node of its way it heads for now (the middle of the node's box), moving on along the way as it comes to each
     * (or goes past it); null when it has no way, or its way is done, or given up ({@link #WAY_IDLE}).
     */
    @Nullable
    private Vec3 wayGoal() {
        Path p = way;
        if (p == null) return null;
        Vec3 at = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z), h = new Vec3(crawl.heading.x, crawl.heading.y, crawl.heading.z);
        while (wayAt < p.getNodeCount()) {
            Node n = p.getNode(wayAt);
            Vec3 c = new Vec3(n.x + 1.0, n.y + 0.5, n.z + 1.0);
            double d = at.distanceTo(c);
            boolean last = wayAt == p.getNodeCount() - 1;
            if (d < (last ? WAY_END : WAY_NEAR) || (!last && d < WAY_PASSED && c.subtract(at).dot(h) < 0.0)) {
                wayAt++;
                wayBest = Double.MAX_VALUE;
                wayIdle = 0;
                continue;
            }
            if (d < wayBest - 0.03) {
                wayBest = d;
                wayIdle = 0;
            } else if (++wayIdle > WAY_IDLE) {
                wayStuck = true;
                way = null;
                return null;
            }
            return c;
        }
        way = null;
        return null;
    }

    /** It sets off along {@code p} at {@code speed} (blocks a tick), its head crawling from node to node of it. */
    private void follow(Path p, double speed) {
        way = p;
        wayAt = 1;
        wayIdle = 0;
        wayBest = Double.MAX_VALUE;
        wayStuck = false;
        pace = speed;
        faceTo = null;
        runTo = null;
    }

    /**
     * Thrown back {@code dist} blocks, away along the rock from where the push came from ({@code (dx, dz)} the way it is
     * pushed): straight back along its body where the push would put it into its rock (it clings to a wall the player
     * stands before), over {@code ticks}.
     */
    private void throwBack(double dx, double dz, double dist, int ticks) {
        Vec3 up = up();
        Vec3 push = new Vec3(dx, 0.0, dz);
        if (push.lengthSqr() < 1.0E-8) push = forward.scale(-1.0);
        push = push.normalize();
        Vec3 along = push.subtract(up.scale(push.dot(up)));
        if (along.lengthSqr() < 0.25) along = forward.scale(-1.0);
        shove = shove.add(along.normalize().scale(dist));
        shoveTicks = Math.max(shoveTicks, ticks);
        way = null;
        runTo = null;
        faceTo = null;
        pace = 0.0;
        crawl.speed = 0.0;
    }

    /**
     * Its head thrown back (it went against the way it faces, which it never crawls): its body goes back with it as it
     * lies, a little behind it (SkeinSpine settles it over a few ticks), never folded over itself along its trail.
     */
    private void pushBody() {
        if (!spine.on(trail)) spine.lay(trail);
        float[] kept = spine.write(KEPT_AT, xo, yo, zo);
        if (kept.length > 0 && trail.read(kept, getX(), getY(), getZ())) {
            spine.lay(trail);
            laidAt = tickCount;
        }
    }

    /**
     * The way it points along its rock (its crawl's heading; falling, the way it had), and its way out and its rock's
     * side, sent to the client.
     */
    private void updateForward() {
        if (crawlSet && !falling) forward = new Vec3(crawl.heading.x, crawl.heading.y, crawl.heading.z);
        Vec3 up = up();
        if (up.y > 0.7) {
            float yaw = (float) (Mth.atan2(forward.z, forward.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
        }
        Vector3f sf = entityData.get(DATA_FORWARD);
        if (sf.x * forward.x + sf.y * forward.y + sf.z * forward.z < 0.998)
            entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
        Vector3f su = entityData.get(DATA_UP);
        if (su.x * up.x + su.y * up.y + su.z * up.z < 0.9995)
            entityData.set(DATA_UP, new Vector3f((float) up.x, (float) up.y, (float) up.z));
        byte side = falling ? -1 : (byte) Direction.getNearest(-up.x, -up.y, -up.z).get3DDataValue();
        if (entityData.get(DATA_SURFACE) != side) entityData.set(DATA_SURFACE, side);
        if (side >= 0) resetFallDistance();
        byte flags = (byte) ((entityData.get(DATA_FLAGS) & ~WRITHE) | (Stagger.reeling(this) ? WRITHE : 0));
        if (entityData.get(DATA_FLAGS) != flags) entityData.set(DATA_FLAGS, flags);
    }

    @Override
    public void travel(Vec3 input) {
        // its head moves itself (moveHead): nothing of the game's own movement
    }

    @Override
    public void knockback(double strength, double x, double z) {
        if (level().isClientSide || !crawlSet || falling) return;
        // thrown back already this tick (its strike parried, or a strong blow caught it rearing): the blow's own push is spent
        if (level().getGameTime() == thrownAt) return;
        // Forge's knockback event first, as the game's own knockback has it (a momentum hit's extra push, say)
        LivingKnockBackEvent ev = ForgeHooks.onLivingKnockBack(this, (float) strength, x, z);
        if (ev.isCanceled()) return;
        strength = ev.getStrength();
        x = ev.getRatioX();
        z = ev.getRatioZ();
        byte s = state();
        if (s == REAR || s == LUNGE || s == DROP) {
            // a parry (its bite thrown back off the blade) or a blow that caught it striking: thrown back, writhing
            thrownAt = level().getGameTime();
            throwBack(-x, -z, THROWN, THROWN_TICKS);
            return;
        }
        double k = strength * (1.0 - getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        if (k > 1.0E-3) throwBack(-x, -z, k * SHOVED, 2);
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    /** It crawls the floor of a flooded cave as it does a dry one (on its rock, never swimming), and never drowns there. */
    @Override
    public boolean canBreatheUnderwater() {
        return true;
    }

    // ------------------------------------------------------------------------------------------------ the mind

    private void toState(byte s, int length) {
        entityData.set(DATA_STATE, s);
        stateTicks = 0;
        stateLength = length;
        if (s != REAR && s != LUNGE) atSwarm = false;
        if (s != REAR) posed = false;
        if (s != JOURNEY) { journeyTo = null; journeyRift = null; }
        if (s != STILL && s != EAT) watch(null);
    }

    /** Plated players who struck it, fought until it loses them (0.29.0, plating.Grudge). */
    private final Grudge grudge = new Grudge();

    @Override
    protected void customServerAiStep() {
        grudge.tick(this);
        stateTicks++;
        if (hunger > 0) hunger--;
        if (strikeCooldown > 0) strikeCooldown--;
        if (lashCooldown > 0) lashCooldown--;
        // the encounter is over a while after its last strike, or once it has gone its own way (it never chases) beyond
        // its leash from where it struck: a player it then meets starts a new one
        byte s = state();
        if (anchor != null && (level().getGameTime() - lastStrike > ENCOUNTER_TICKS
                || s != REAR && s != LUNGE && s != BOLT && s != CIRCLE && s != DROP && position().distanceTo(anchor) > STRIKE_LEASH)) anchor = null;
        // falling it can do nothing (but bite, dropping on a player)
        if (falling && s != DROP) { stopDead(); return; }
        if (fearsGiant(s)) return;
        switch (state()) {
            case STILL -> still();
            case SKITTER, BOLT -> outing();
            case JOURNEY -> journey();
            case STALK -> stalk();
            case REAR -> rear();
            case LUNGE -> lunge();
            case EAT -> eat();
            case CIRCLE -> circle();
            case LASH -> lash();
            case DROP -> drop();
            default -> settle();
        }
    }

    // --- the giant Skein (0.18.8): small Skeins get out of its way (Taran's pick)

    /**
     * A giant Skein coming near (within GiantSkeinEntity.SCATTERS of any part of its body, or right by one lying
     * still): it freezes where it is for a moment, then bolts away from the giant. Looked for once a second; never in a
     * strike, nor while it is already bolting. True while it is frozen (this tick is spent).
     */
    private boolean fearsGiant(byte s) {
        if (dreadTicks > 0) {
            stopDead();
            if (--dreadTicks == 0 && dread != null) {
                Vec3 from = dread;
                dread = null;
                boltFrom(from, BOLT_MIN + random.nextDouble() * (BOLT_MAX - BOLT_MIN));
            }
            return true;
        }
        if (s == REAR || s == LUNGE || s == BOLT || s == LASH || s == DROP || (tickCount + getId()) % 20 != 0) return false;
        Vec3 g = giantNear();
        if (g == null) return false;
        dread = g;
        dreadTicks = DREAD_MIN + random.nextInt(DREAD_MAX - DREAD_MIN + 1);
        stopDead();
        return true;
    }

    /** How long it freezes at the sight of a giant before it bolts (ticks); how near one lying still it may be. */
    static final int DREAD_MIN = 10, DREAD_MAX = 25;
    static final double DREAD_RESTING = 6.0;

    /** The nearest part of a giant Skein's body near enough to scare it (its middle), or null. */
    @Nullable
    private Vec3 giantNear() {
        Vec3 c = bodyCentre();
        Vec3 best = null;
        double bestD = Double.MAX_VALUE;
        double reach = GiantSkeinEntity.SCATTERS + GiantSkeinEntity.BODY_LENGTH;
        for (GiantSkeinEntity g : level().getEntitiesOfClass(GiantSkeinEntity.class, getBoundingBox().inflate(reach))) {
            if (!g.isAlive()) continue;
            double r = g.state() == GiantSkeinEntity.REST ? DREAD_RESTING : GiantSkeinEntity.SCATTERS;
            double d = g.getBoundingBox().distanceToSqr(c);
            if (d < r * r && d < bestD) { bestD = d; best = g.getBoundingBox().getCenter(); }
            for (GiantSkeinEntity.Section sec : g.sections()) {
                d = sec.getBoundingBox().distanceToSqr(c);
                if (d < r * r && d < bestD) { bestD = d; best = sec.getBoundingBox().getCenter(); }
            }
        }
        return best;
    }

    // --- lying still, and going out

    private void still() {
        stopDead();
        if (tickCount % 2 == 0 && strikeAtPlayer()) return;
        if ((tickCount + getId()) % WATCH_LOOK == 0) watch(watchable());
        if (tickCount % 20 == 0 && (lookForSwarm() || leaveKeptOut())) return;
        if (!gait.outing() && gait.tick(0.0, rnd) && gait.outing()) {
            // its rest is over: out it goes, snapping to its first heading; by the rift, now and then far along it
            if (level().getGameTime() >= nextJourney && random.nextDouble() < JOURNEY_CHANCE && startJourney()) return;
            toState(SKITTER, 0);
            beginPivot();
        }
    }

    /**
     * Sets out along the Deep Blue Rift's ledge path, when it is by one: {@link #JOURNEY_NEAR} to {@link #JOURNEY_FAR}
     * blocks along it, the way there is room for (either way when both have), short of its ends and of unloaded
     * chunks, and never to where the Deep Dark opens onto the path (0.19.8). False when it is by no rift, or there is
     * too little way to go.
     */
    private boolean startJourney() {
        Terrain t = DeepWorld.installed() ? DeepWorld.terrain() : null;
        if (t == null) return false;
        Vec3 c = position();
        Route rift = null;
        double at = 0, bestD = Double.MAX_VALUE;
        for (Route r : t.network.riftsNear(c.x, c.z, JOURNEY_REACH)) {
            double s = r.walkArcNear(c.x, c.y, c.z, JOURNEY_REACH, JOURNEY_RISE);
            if (Double.isNaN(s)) continue;
            double[] q = r.pathAt(s);
            double d = Mth.square(q[0] - c.x) + Mth.square(q[1] - c.z);
            if (d < bestD) { bestD = d; rift = r; at = s; }
        }
        if (rift == null) return false;
        double want = JOURNEY_NEAR + random.nextDouble() * (JOURNEY_FAR - JOURNEY_NEAR);
        double ahead = rift.walkLength - JOURNEY_END_GAP - at, back = at - JOURNEY_END_GAP;
        int way = ahead >= want && back >= want ? (random.nextBoolean() ? 1 : -1) : ahead >= back ? 1 : -1;
        double go = Math.min(want, way > 0 ? ahead : back);
        // never on into chunks that are not loaded, nor to a stretch of the path where the Deep Dark opens onto it
        while (go >= JOURNEY_LEAST && (!loadedAt(rift.pathAt(at + way * go)) || darkOnPath(rift, at + way * go))) go -= JOURNEY_END_STEP;
        if (go < JOURNEY_LEAST) return false;
        journeyRift = rift;
        journeyAt = at;
        journeyWay = way;
        journeyEnd = at + way * go;
        journeyTo = pathPoint(rift, journeyEnd);
        journeyFrom = level().getGameTime();
        nextJourney = journeyFrom + JOURNEY_EVERY_MIN + random.nextInt(JOURNEY_EVERY_MAX - JOURNEY_EVERY_MIN + 1);
        // its way there is never straight: room for the swerves, after which it gives up
        gait.startOuting(SkeinGait.Mood.JOURNEY, go * 1.8 + 20.0, rnd);
        toState(JOURNEY, 0);
        beginPivot();
        return true;
    }

    /** A journey's end is drawn back along the path this far at a time, off unloaded chunks and the Deep Dark. */
    static final double JOURNEY_END_STEP = 4.0;

    /** Whether the rift's ledge path {@code s} blocks along it lies in the Deep Dark there (where a cavern opens onto it). */
    private boolean darkOnPath(Route r, double s) {
        BlockPos p = BlockPos.containing(pathPoint(r, s).add(0, 0.35, 0));
        return MadeLand.at(level(), p) && level().getBiome(p).is(Biomes.DEEP_DARK);
    }

    /** Where it stands on the rift's ledge path {@code s} blocks along it: {x, feet y, z} (see {@link Route#feetAt}). */
    private static Vec3 pathPoint(Route r, double s) {
        double[] q = r.pathAt(s);
        return new Vec3(q[0], Route.feetAt(q[2]), q[1]);
    }

    private boolean loadedAt(double[] q) {
        int x = Mth.floor(q[0]), z = Mth.floor(q[1]);
        return MadeLand.within(level(), x - 2, z - 2, x + 2, z + 2);
    }

    /**
     * On a journey: it runs on along the rift's ledge path towards where it is going, striking at whoever comes near
     * as it does roaming, but paying swarms no mind, until it gets there, its way runs out, or it has been at it too
     * long.
     */
    private void journey() {
        if (tickCount % 2 == 0 && strikeAtPlayer()) return;
        if (journeyTo == null || journeyRift == null || level().getGameTime() - journeyFrom > JOURNEY_GIVE_UP) {
            settle();
            return;
        }
        Vec3 c = position();
        double s = journeyRift.walkArcNear(c.x, c.y, c.z, JOURNEY_REACH * 1.5, JOURNEY_RISE * 1.5);
        if (!Double.isNaN(s)) journeyAt = s;
        if (Math.abs(journeyEnd - journeyAt) < JOURNEY_ARRIVE || c.distanceToSqr(journeyTo) < JOURNEY_ARRIVE * JOURNEY_ARRIVE) {
            settle();
            return;
        }
        stepGait();
        if (!gait.outing()) settle();
    }

    /** Out roaming (SKITTER) or getting away (BOLT): burst, freeze and snap until the outing's way is covered. */
    private void outing() {
        // roaming it strikes at whoever comes near; bolting, only once it has frozen again
        boolean bolting = state() == BOLT;
        if (tickCount % 2 == 0 && (!bolting || gait.still()) && strikeAtPlayer()) return;
        if (!bolting && tickCount % 20 == 0 && lookForSwarm()) return;
        stepGait();
        if (!gait.outing()) settle();
    }

    /** Back to lying still (the gait is resting already, or rests now). */
    private void settle() {
        stopDead();
        if (gait.outing()) gait.rest(rnd);
        threat = null;
        prey = null;
        setTarget(null);
        toState(STILL, 0);
    }

    /**
     * It finds itself in a place it keeps out of ({@link #keepsOut}: set down there, say, or carried in by a lunge): it
     * goes out at once, never to come back (its roaming there heads for the nearest way out, see beginPivot). Should
     * that outing end with it still inside, it tries again only when its rest is over, not every second.
     */
    private boolean leaveKeptOut() {
        if (!keepsOut(blockPosition())) { outTried = false; return false; }
        if (outTried) return false;
        outTried = true;
        startOuting(SKITTER, SkeinGait.Mood.ROAM, SkeinGait.OUTING_MAX);
        return true;
    }

    private void startOuting(byte state, SkeinGait.Mood mood, double blocks) {
        gait.startOuting(mood, blocks, rnd);
        toState(state, 0);
        beginPivot();
    }

    /** One tick of the gait: snap, run, freeze. */
    private void stepGait() {
        boolean changed = gait.tick(movedLast, rnd);
        switch (gait.phase()) {
            case PIVOT -> { if (changed) beginPivot(); }
            case BURST -> { if (changed) beginBurst(); else burstTick(); }
            case FREEZE, REST -> stopDead();
        }
    }

    /**
     * A snap: it stops (skidding, if it ran) and picks the way of its coming burst, and snaps its head round that way
     * where it stands over the pivot's ticks (the crawl turns it fast while it is all but still, so a snap it has not
     * finished, or one begun in a skid, it finishes curving off). Roaming where it keeps out of (the refuge, the Deep
     * Dark), it first tries for the nearest way out. Stalking, it asks the way only once: the swarm is where every snap
     * leads, so a second try would only search the same way again. On a journey it tries straight on along the rift's
     * path first, then shorter, then swerving ({@link #JOURNEY_TRIES}).
     */
    private void beginPivot() {
        stopDead();
        pendingPath = null;
        Vec3 out = gait.mood() == SkeinGait.Mood.ROAM && keepsOut(blockPosition()) ? wayOut() : null;
        int tries = gait.mood() == SkeinGait.Mood.STALK ? 1 : PATH_TRIES;
        boolean journey = gait.mood() == SkeinGait.Mood.JOURNEY;
        double side = random.nextBoolean() ? 1.0 : -1.0;
        for (int i = 0; i < tries && pendingPath == null; i++) {
            if (i > 0 && !journey) gait.reroll(rnd);
            double[] j = JOURNEY_TRIES[Math.min(i, JOURNEY_TRIES.length - 1)];
            pendingPath = burstPath(i == 0 ? out : null, journey ? j[0] : 1.0, journey ? side * Math.toRadians(j[1]) : 0.0);
        }
        pivotWant = pendingPath != null ? firstLeg(pendingPath) : null;
        if (pivotWant != null) faceTo = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z).add(pivotWant.scale(4.0));
    }

    /** The burst: off along its way at the burst's pace, never flickering (it darts, the crawl curving it along). */
    private void beginBurst() {
        if (pendingPath == null) {
            // nowhere to go that way: it twitches where it is, and tries again after a freeze
            gait.endBurst(true, rnd);
            stopDead();
            return;
        }
        follow(pendingPath, gait.speed() * SPEED);
        pendingPath = null;
        burstMoved = 0.0;
    }

    private void burstTick() {
        burstMoved += movedLast;
        boolean stalled = crawl.stalled > STALL_TICKS;
        if (way == null || stalled) {
            gait.endBurst(wayStuck || stalled || burstMoved < 0.5, rnd);
            stopDead();
        }
    }

    /** Ticks it may make no headway while it means to go before a burst counts as stalled. */
    static final int STALL_TICKS = 8;

    /** Stops: no way, nothing it runs at or turns to; it skids to a stop (its crawl brakes) and lies still. */
    private void stopDead() {
        getNavigation().stop();
        way = null;
        pace = 0.0;
        faceTo = null;
        runTo = null;
    }

    /**
     * The way the coming burst runs: roaming, a spot about the burst's length along its heading snapped by the gait's
     * turn; bolting, the same away from what it flees; stalking, towards the swarm; with {@code toward} (the way out
     * of where it keeps out of), towards that whatever the snap; on a journey, to the spot on the rift's ledge path a
     * run on (of up to {@link #JOURNEY_LEG} blocks, times {@code part}), turned {@code off} aside round it. Null when
     * there is no way there (rock, unloaded chunks, or a way through the refuge or the Deep Dark).
     */
    @Nullable
    private Path burstPath(@Nullable Vec3 toward, double part, double off) {
        Vec3 up = up();
        BlockPos goal;
        if (gait.mood() == SkeinGait.Mood.STALK) {
            if (prey == null) return null;
            goal = nodeNear(prey.centre(), 3);
        } else if (toward != null) {
            goal = nodeNear(toward, 3);
        } else if (gait.mood() == SkeinGait.Mood.JOURNEY) {
            if (journeyRift == null) return null;
            double left = Math.abs(journeyEnd - journeyAt);
            double run = Math.max(2.5, part * Math.min(Math.min(left, JOURNEY_LEG), gait.speed() * SPEED * gait.burstTicks() + 1.5));
            Vec3 aim = pathPoint(journeyRift, journeyAt + journeyWay * run).add(0, 0.35, 0), from = bodyCentre();
            if (off != 0.0) aim = from.add(rotate(aim.subtract(from), up, off));
            goal = nodeNear(aim, 3);
        } else {
            Vec3 base = gait.mood() == SkeinGait.Mood.BOLT ? awayFrom(threat, up) : forward;
            Vec3 heading = rotate(base, up, gait.turn());
            double dist = Math.min(gait.budget(), gait.speed() * SPEED * gait.burstTicks()) + 1.5;
            goal = nodeNear(bodyCentre().add(heading.scale(Math.max(2.5, dist))), 2);
        }
        if (goal == null) return null;
        Path p = getNavigation().createPath(goal.offset(1, 0, 1), 0);
        if (p == null || p.getNodeCount() < 2 || crossesKeptOut(p)) return null;
        Node end = p.getEndNode();
        if (end == null || Mth.square(end.x + 1.0 - getX()) + Mth.square(end.y - getY()) + Mth.square(end.z + 1.0 - getZ()) < 2.25) return null;
        return p;
    }

    /** The way along its rock away from {@code from} (or its own heading, with nothing to flee). */
    private Vec3 awayFrom(@Nullable Vec3 from, Vec3 up) {
        if (from == null) return forward;
        Vec3 a = position().subtract(from);
        a = a.subtract(up.scale(a.dot(up)));
        return a.lengthSqr() > 1.0E-4 ? a.normalize() : forward;
    }

    /** Where the path's first stretch leads from where it stands. */
    @Nullable
    private Vec3 firstLeg(Path p) {
        Vec3 at = crawlSet ? new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z) : position(), last = null;
        for (int i = 1; i < p.getNodeCount(); i++) {
            Node n = p.getNode(i);
            Vec3 to = new Vec3(n.x + 1.0, n.y + 0.5, n.z + 1.0).subtract(at);
            if (to.lengthSqr() > 2.25) return to.normalize();
            if (to.lengthSqr() > 0.3) last = to.normalize();
        }
        return last;
    }

    /**
     * The walkable node (floor, wall or ceiling, not water) whose box would sit nearest {@code p}, within {@code r}
     * blocks; never reading an unloaded chunk, never where it keeps out of (the refuge, the Deep Dark) unless it is in
     * there itself (set down by an egg or a command: the nearest open spot outside may lie behind the geodes' rock, and
     * roaming the refuge it finds the way out through its tunnel, never to come back).
     */
    @Nullable
    private BlockPos nodeNear(Vec3 p, int r) {
        boolean inside = keepsOutNow(blockPosition());
        int bx = Mth.floor(p.x - 1.0), by = Mth.floor(p.y - 0.35), bz = Mth.floor(p.z - 1.0);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int x = bx + dx, z = bz + dz;
                if (!MadeLand.within(level(), x - 1, z - 1, x + 2, z + 2)) continue;
                for (int dy = -r - 1; dy <= r; dy++) {
                    int y = by + dy;
                    double d = Mth.square(x + 1.0 - p.x) + Mth.square(y + 0.35 - p.y) + Mth.square(z + 1.0 - p.z);
                    if (d >= bestD) continue;
                    byte k = ClimbNodeEvaluator.classify(level(), x, y, z, 2, 1, 2);
                    if (k < ClimbNodeEvaluator.FLOOR || k == ClimbNodeEvaluator.WATER) continue;
                    BlockPos n = new BlockPos(x, y, z);
                    if (!inside && keepsOutNow(n.offset(1, 0, 1))) continue;
                    bestD = d;
                    best = n;
                }
            }
        return best;
    }

    /**
     * Whether a path runs into a place it keeps out of. For one that finds itself in there any path will do: it heads
     * for the way out first and roams there when that is shut, until it is out.
     */
    private boolean crossesKeptOut(Path p) {
        if (keepsOutNow(blockPosition())) return false;
        for (int i = 0; i < p.getNodeCount(); i++) {
            Node n = p.getNode(i);
            if (keepsOutNow(new BlockPos(n.x + 1, n.y, n.z + 1))) return true;
        }
        return false;
    }

    /** The Asurine Geodes are the Blue Reaches' refuge: no hunter goes there, and no one is struck there. */
    public boolean isRefuge(BlockPos p) {
        return MadeLand.at(level(), p) && level().getBiome(p).is(REFUGE);
    }

    /**
     * Where it never goes: the refuge, and since 0.19.8 the Deep Dark (Taran's ask: the Skeins keep out of it, which is
     * left to the Warden, dark and still). It sets no path into either and turns back at their edge, as at a wall (but
     * for the rift's ledge path on a journey, {@link #keepsOutNow}); one that finds itself inside (after a lunge, or set
     * down by an egg or a command) crawls out ({@link #leaveKeptOut}). A player in the Deep Dark is still struck at from
     * its edge: it is no refuge.
     */
    public boolean keepsOut(BlockPos p) {
        if (!MadeLand.at(level(), p)) return false;
        var b = level().getBiome(p);
        return b.is(REFUGE) || b.is(Biomes.DEEP_DARK);
    }

    /**
     * Where its ways are kept out of just now: {@link #keepsOut}, but on a journey only the refuge. The rift's ledge
     * path runs past the Deep Dark's caverns where they open onto it (about an eighth of it, in stretches of a few
     * blocks to a few dozen), and a journey keeps on along the path through them; it ends outside them
     * ({@link #startJourney}), and one that gives up inside crawls out as its rest ends.
     */
    private boolean keepsOutNow(BlockPos p) {
        return gait.mood() == SkeinGait.Mood.JOURNEY ? isRefuge(p) : keepsOut(p);
    }

    /** Whether it is in the Deep Dark (0.19.8): one left there by an older version leaves while nobody is near. */
    public boolean inDeepDark() {
        BlockPos p = blockPosition();
        return MadeLand.at(level(), p) && level().getBiome(p).is(Biomes.DEEP_DARK);
    }

    /**
     * The nearest open spot outside the places it keeps out of (the middle of a block with nothing solid in it), looked
     * for on shells round it {@link #WAY_OUT_STEP} blocks apart out to {@link #WAY_OUT_REACH}, points spread evenly over
     * each (a Fibonacci sphere), the one nearest its own level on the nearest shell that has any; never reading an
     * unloaded chunk. Null when there is none so near.
     */
    @Nullable
    private Vec3 wayOut() {
        Vec3 c = bodyCentre();
        double golden = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int r = WAY_OUT_STEP; r <= WAY_OUT_REACH; r += WAY_OUT_STEP) {
            int n = Math.min(WAY_OUT_POINTS, (int) Math.ceil(4.0 * Math.PI * Mth.square(r / (double) WAY_OUT_STEP)));
            Vec3 best = null;
            double bestRise = Double.MAX_VALUE;
            for (int i = 0; i < n; i++) {
                double y = 1.0 - 2.0 * (i + 0.5) / n, flat = Math.sqrt(1.0 - y * y), a = i * golden;
                if (Math.abs(y) >= bestRise) continue;
                BlockPos p = BlockPos.containing(c.x + Math.cos(a) * flat * r, c.y + y * r, c.z + Math.sin(a) * flat * r);
                if (!MadeLand.at(level(), p) || keepsOut(p) || !level().getBlockState(p).getCollisionShape(level(), p).isEmpty()) continue;
                bestRise = Math.abs(y);
                best = Vec3.atCenterOf(p);
            }
            if (best != null) return best;
        }
        return null;
    }

    /** {@code v} turned by {@code a} radians about the unit axis {@code k} (Rodrigues). */
    static Vec3 rotate(Vec3 v, Vec3 k, double a) {
        double cos = Math.cos(a), sin = Math.sin(a);
        return v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1 - cos)));
    }

    // --- senses and the strike

    /** A player it can strike at now: close to its jaws and seen, or right by it, or touching its body. */
    @Nullable
    private Player strikable() {
        if (strikeCooldown > 0) return null;
        Vec3 m = mouth();
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : level().players()) {
            if (!huntable(p) || p.distanceToSqr(this) > 100.0 || isRefuge(p.blockPosition())) continue;
            // it never goes for anyone beyond its leash from where it first struck
            if (anchor != null && p.position().distanceTo(anchor) > STRIKE_LEASH) continue;
            double d = Math.sqrt(p.getBoundingBox().distanceToSqr(m));
            // felt or seen, never through a door, a pane, bars or rock
            boolean near = touches(p) || (d < TOUCH && clearTo(eyes(), p)) || (d < STRIKE_RANGE && canSee(p));
            if (near && d < bestD) { bestD = d; best = p; }
        }
        return best;
    }

    /**
     * Strikes at a player near, if any (0.34.1): dropping onto one below it as it clings to a ceiling or high on a wall;
     * lashing its tail at one by its tail, not its head; else rearing into an S and lunging.
     */
    private boolean strikeAtPlayer() {
        Player d = droppable();
        if (d != null) {
            startStrike(d, REAR_TICKS, true);
            return true;
        }
        Player p = strikable();
        if (p == null) return false;
        if (lashCooldown <= 0 && byTail(p)) startLash(p);
        else startStrike(p, REAR_TICKS, false);
        return true;
    }

    /**
     * It sees what is in the open round its head (its feelers take in every side), not through rock, and not a player
     * hidden in silver cattails unless they are within its touch (0.21.7, Taran's card: "Hidden while you're in them").
     */
    public boolean canSee(LivingEntity t) {
        return !t.isInvisible() && !SilverCattailsBlock.hides(t, eyes(), TOUCH) && clearTo(eyes(), t);
    }

    /** Whether there is a clear line from {@code from} to {@code t}'s eyes or its middle. */
    private boolean clearTo(Vec3 from, Entity t) {
        return clear(from, t.getEyePosition()) || clear(from, t.getBoundingBox().getCenter());
    }

    /** Whether a straight line from {@code from} to {@code to} meets nothing solid (rock, a door, a pane, bars). */
    private boolean clear(Vec3 from, Vec3 to) {
        HitResult hit = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS;
    }

    /**
     * Whether it hunts {@code t}: anything alive here, but a player only in survival, and not one whose four pieces all
     * wear Skein Plate plating unless they struck it (0.29.0).
     */
    private boolean huntable(LivingEntity t) {
        if (!t.isAlive() || t.isRemoved() || t.level() != level()) return false;
        return !(t instanceof Player p) || (!p.isCreative() && !p.isSpectator() && !Plating.calms(p, Plating.Kind.SKEIN, grudge));
    }

    /**
     * It rears at {@code t}: its front coiled into an S, jaws wide, its rattle (half a second, then it lunges), or about
     * to let go and drop on them ({@code drop}). A first strike starts a flurry of two or three more; one from its
     * circling round them goes on with it.
     */
    private void startStrike(LivingEntity t, int rearTicks, boolean drop) {
        boolean again = state() == CIRCLE;
        stopDead();
        setTarget(t);
        atSwarm = false;
        prey = null;
        dropOn = drop;
        if (anchor == null) anchor = position();
        if (!again) strikesLeft = AGAIN_MIN + random.nextInt(AGAIN_MAX - AGAIN_MIN + 1);
        Vec3 aim = t.getBoundingBox().getCenter();
        setAim(aim);
        faceTo = aim;
        toState(REAR, rearTicks);
        playSound(ERSounds.SKEIN_WINDUP.get(), 1.4F, 0.95F + random.nextFloat() * 0.1F);
        if (level() instanceof ServerLevel l) RuneFx.windup(l, eyes(), forward, 0.9F);
    }

    private void startSwarmStrike(FireflySwarm s) {
        stopDead();
        setTarget(null);
        prey = s;
        dropOn = false;
        setAim(s.centre());
        faceTo = s.centre();
        toState(REAR, SWARM_REAR_TICKS);
        atSwarm = true;
        playSound(ERSounds.SKEIN_RATTLE.get(), 0.8F, 1.15F + random.nextFloat() * 0.2F);
    }

    /** What the strike is at: the player's middle, or the swarm's; null once that is gone. */
    @Nullable
    private Vec3 strikeAim() {
        if (atSwarm) return prey != null && prey.isAlive() && prey.count() > 0 ? prey.centre() : null;
        LivingEntity t = getTarget();
        return t != null && huntable(t) ? t.getBoundingBox().getCenter() : null;
    }

    /** What its front, its tail or its drop is at, for the client's drawing. */
    private void setAim(Vec3 a) {
        Vector3f v = entityData.get(DATA_AIM);
        if (Mth.square(v.x - a.x) + Mth.square(v.y - a.y) + Mth.square(v.z - a.z) > 0.0025)
            entityData.set(DATA_AIM, new Vector3f((float) a.x, (float) a.y, (float) a.z));
    }

    /**
     * Rearing: it turns to what it strikes at where it stands, coiled; then its head snaps out and its body lunges, at
     * where its aim is as it lets go (it strikes where you stood: one who steps aside as it rears is missed).
     */
    private void rear() {
        stopDead();
        if (posed) {
            // held for a picture: coiled at where its aim was, however its prey moves, then let down
            if (stateTicks >= stateLength || getTarget() == null) { posed = false; settle(); }
            return;
        }
        Vec3 aim = strikeAim();
        if (aim == null) { settle(); return; }
        setAim(aim);
        faceTo = aim;
        if (stateTicks >= stateLength) {
            if (dropOn && !atSwarm) { startDrop(aim); return; }
            // off at once, at the lunge's pace: its body comes on after its head
            strikeAt = aim;
            runTo = aim;
            pace = LUNGE_PACE;
            faceTo = null;
            crawl.speed = Math.max(crawl.speed, LUNGE_PACE);
            toState(LUNGE, LUNGE_TICKS);
        }
    }

    /**
     * The lunge: its head out of the S at what it strikes at (SkeinStrike), its body after it along the rock for
     * {@link #LUNGE_DRIVE} ticks and then skidding to a stop; it bites what its jaws reach in the open.
     */
    private void lunge() {
        Vec3 aim = strikeAim();
        if (aim == null || strikeAt == null) { afterStrike(null); return; }
        runTo = strikeAt;
        pace = stateTicks <= LUNGE_DRIVE ? LUNGE_PACE : 0.0;
        // never past its leash from where it struck at a player (a swarm it strikes at wherever it is)
        if (!atSwarm && anchor != null && position().distanceTo(anchor) > STRIKE_LEASH) { afterStrike(aim); return; }
        // it bites only what it reaches in the open: not through a door, a pane, bars or rock
        Vec3 m = mouth();
        if (atSwarm) {
            if (prey != null && m.distanceTo(prey.centre()) < SWARM_BITE && clear(eyes(), prey.centre())) { eatFrom(prey); return; }
        } else {
            LivingEntity t = getTarget();
            if (t != null && new AABB(m, m).inflate(0.6).intersects(t.getBoundingBox()) && clearTo(eyes(), t)) { bite(t); return; }
        }
        if (stateTicks >= stateLength) afterStrike(aim);
    }

    private void bite(LivingEntity t) {
        playSound(ERSounds.SKEIN_BITE.get(), 1.4F, 0.9F + random.nextFloat() * 0.2F);
        t.hurt(damageSources().mobAttack(this), BITE);
        afterStrike(t.position());
    }

    /**
     * The strike is over, bitten or missed (or parried, or stopped by a strong blow). At a player with strikes left in
     * the flurry, it skitters round them and strikes again (Taran's card); after its last it leaves, bolting off, and
     * strikes at nobody for a while. A swarm it struck at and missed takes off all the same, and it skitters a few blocks
     * off and freezes. Only a strike at a player keeps the encounter (and its leash) going.
     */
    private void afterStrike(@Nullable Vec3 from) {
        runTo = null;
        pace = 0.0;
        LivingEntity t = getTarget();
        if (!atSwarm) lastStrike = level().getGameTime();
        else if (prey != null && prey.isAlive()) prey.scatter(mouth());
        if (!atSwarm && t != null && strikesLeft > 0 && stillAfter(t)) {
            strikesLeft--;
            startCircle(t);
            return;
        }
        boolean flurry = !atSwarm;
        strikesLeft = 0;
        strikeCooldown = flurry ? LEAVE_COOLDOWN : STRIKE_COOLDOWN;
        setTarget(null);
        double far = flurry ? BOLT_MIN + random.nextDouble() * (BOLT_MAX - BOLT_MIN)
                : AFTER_STRIKE_MIN + random.nextDouble() * (AFTER_STRIKE_MAX - AFTER_STRIKE_MIN);
        boltFrom(from != null ? from : position().add(forward), far);
    }

    /** Whether it goes on at {@code t} after a strike: still to be hunted, near, out of the refuge, within its leash. */
    private boolean stillAfter(LivingEntity t) {
        return huntable(t) && !isRefuge(t.blockPosition()) && t.distanceToSqr(this) < 12.0 * 12.0
                && (anchor == null || t.position().distanceTo(anchor) <= STRIKE_LEASH);
    }

    private void boltFrom(Vec3 from, double blocks) {
        threat = from;
        prey = null;
        startOuting(BOLT, SkeinGait.Mood.BOLT, blocks);
    }

    /** The flurry is over: it bolts from {@code t} and strikes at nobody for a while. */
    private void leave(@Nullable LivingEntity t) {
        strikesLeft = 0;
        strikeCooldown = LEAVE_COOLDOWN;
        setTarget(null);
        boltFrom(t != null ? t.position() : position().add(forward), BOLT_MIN + random.nextDouble() * (BOLT_MAX - BOLT_MIN));
    }

    // --- circling between strikes (0.34.1)

    /** Round {@code t} it goes, the way it faces most, for a second or so; then it rears again. */
    private void startCircle(LivingEntity t) {
        stopDead();
        setTarget(t);
        Vec3 up = up(), rel = feet(up).subtract(t.position());
        double s = up.cross(rel).dot(forward);
        circleSide = Math.abs(s) > 0.2 ? Math.signum(s) : (random.nextBoolean() ? 1.0 : -1.0);
        circleFlips = 0;
        toState(CIRCLE, CIRCLE_MIN + random.nextInt(CIRCLE_MAX - CIRCLE_MIN + 1));
    }

    /**
     * Circling: it runs at a point {@link #CIRCLE_AHEAD} on round them from where it is, so its head curves round them
     * {@link #CIRCLE_RADIUS} off (running at a point an angle a on round a ring of radius r settles on the ring of radius
     * r cos a, so the point lies on one of radius CIRCLE_RADIUS / cos a; from nearer in or further out it spirals onto
     * its ring). Where that way is shut (rock it cannot get past, water, a place it keeps out of) it turns and goes
     * round the other way, and after a few turns it strikes from where it is.
     */
    private void circle() {
        LivingEntity t = getTarget();
        if (t == null || !stillAfter(t)) { leave(t); return; }
        if (stateTicks >= stateLength) {
            if (canSee(t) || touches(t)) startStrike(t, REAR_TICKS, false);
            else leave(t);
            return;
        }
        Vec3 up = up(), at = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z), c = t.position();
        Vec3 rel = at.subtract(c);
        rel = rel.subtract(up.scale(rel.dot(up)));
        if (rel.lengthSqr() < 1.0E-4) rel = forward.scale(-1.0);
        Vec3 goal = c.add(rotate(rel.normalize(), up, circleSide * CIRCLE_AHEAD).scale(CIRCLE_RADIUS / Math.cos(CIRCLE_AHEAD)));
        goal = goal.add(up.scale(at.subtract(goal).dot(up)));
        BlockPos gp = BlockPos.containing(goal);
        boolean shut = !MadeLand.at(level(), gp) || keepsOut(gp) || !level().getFluidState(gp).isEmpty();
        if (shut || crawl.stalled > 5) {
            crawl.stalled = 0;
            if (++circleFlips > 2) stateLength = stateTicks;
            else circleSide = -circleSide;
            return;
        }
        runTo = goal;
        pace = CIRCLE_PACE;
    }

    // --- its tail's lash (0.34.1)

    /** Whether {@code t} is by its tail and not its head: within {@link #LASH_REACH} of its back half, clear of its jaws. */
    private boolean byTail(LivingEntity t) {
        AABB b = t.getBoundingBox();
        if (Math.sqrt(b.distanceToSqr(mouth())) < LASH_HEAD_CLEAR) return false;
        return nearRear(b, LASH_REACH);
    }

    /** Whether box {@code b} comes within {@code r} of the back half of its body. */
    private boolean nearRear(AABB b, double r) {
        for (int i = LASH_SECTIONS; i < SECTION_AT.length; i++) if (gap(sections[i].getBoundingBox(), b) < r) return true;
        return false;
    }

    /** The sections of its back half, which its lash swings. */
    static final int LASH_SECTIONS = 3;

    /** The middle of the stretch of its body its lash swings, and the way it runs there (towards its head): {x, y, z, nx, ny, nz, dx, dy, dz}. */
    private double[] tailAt() {
        double[] s = new double[12];
        if (!spine.on(trail)) spine.lay(trail);
        spine.sampleAll(new double[]{LASH_MIDDLE, LASH_MIDDLE - 0.3}, 1.0, s);
        double dx = s[6] - s[0], dy = s[7] - s[1], dz = s[8] - s[2], l = Math.max(1.0E-6, Math.sqrt(dx * dx + dy * dy + dz * dz));
        return new double[]{s[0], s[1], s[2], s[3], s[4], s[5], dx / l, dy / l, dz / l};
    }

    /** How far back along its body the middle of its lash is (blocks). */
    static final double LASH_MIDDLE = 5.4;

    /** Its tail swings away from {@code t}, then whips back through where they stand. */
    private void startLash(LivingEntity t) {
        stopDead();
        setTarget(t);
        double[] a = tailAt();
        Vec3 c = t.getBoundingBox().getCenter();
        // its right, as it is drawn: the way it runs crossed with its back's way out
        double rx = a[7] * a[5] - a[8] * a[4], ry = a[8] * a[3] - a[6] * a[5], rz = a[6] * a[4] - a[7] * a[3];
        boolean right = (c.x - a[0]) * rx + (c.y - a[1]) * ry + (c.z - a[2]) * rz > 0.0;
        byte f = entityData.get(DATA_FLAGS);
        entityData.set(DATA_FLAGS, (byte) (right ? f | LASH_RIGHT : f & ~LASH_RIGHT));
        setAim(c);
        toState(LASH, LASH_TICKS);
        playSound(ERSounds.SKEIN_RATTLE.get(), 1.0F, 0.75F + random.nextFloat() * 0.1F);
    }

    /** The lash: the whip lands on {@link #LASH_WHIP}, a light blow that throws them back; then it lies still again. */
    private void lash() {
        stopDead();
        LivingEntity t = getTarget();
        if (stateTicks == LASH_WHIP) {
            playSound(ERSounds.SWING_LIGHT.get(), 1.0F, 1.35F + random.nextFloat() * 0.15F);
            double[] a = tailAt();
            Vec3 tail = new Vec3(a[0], a[1], a[2]).add(a[3] * 0.3, a[4] * 0.3, a[5] * 0.3);
            if (t != null && huntable(t) && nearRear(t.getBoundingBox(), LASH_REACH + 0.3) && clearTo(tail, t)
                    && t.hurt(damageSources().mobAttack(this), LASH_HIT)) {
                t.knockback(LASH_PUSH, tail.x - t.getX(), tail.z - t.getZ());
                t.hurtMarked = true;
                // a player's game hears of a push a tick late otherwise, and with half of it gone
                if (t instanceof ServerPlayer sp) sp.connection.send(new ClientboundSetEntityMotionPacket(sp));
            }
        }
        if (stateTicks >= stateLength) {
            lashCooldown = LASH_COOLDOWN;
            setTarget(null);
            settle();
        }
    }

    // --- its drop (0.34.1)

    /**
     * A player it can drop on now (Taran's card): it clings to a ceiling or a wall, and they stand below its head
     * ({@link #DROP_BELOW_MIN} to {@link #DROP_BELOW_MAX} down, no further than {@link #DROP_ACROSS} out across), seen,
     * out of water, lava and the refuge, within its leash.
     */
    @Nullable
    private Player droppable() {
        if (strikeCooldown > 0 || falling || !crawlSet || up().y > 0.35) return null;
        Vec3 head = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z);
        Player best = null;
        double bestD = Double.MAX_VALUE;
        for (Player p : level().players()) {
            if (!huntable(p) || isRefuge(p.blockPosition()) || p.isInWater() || p.isInLava()) continue;
            if (anchor != null && p.position().distanceTo(anchor) > STRIKE_LEASH) continue;
            double below = head.y - p.getY(), across = Math.sqrt(Mth.square(head.x - p.getX()) + Mth.square(head.z - p.getZ()));
            if (below < DROP_BELOW_MIN || below > DROP_BELOW_MAX || across > DROP_ACROSS || !canSee(p)) continue;
            if (across < bestD) { bestD = across; best = p; }
        }
        return best;
    }

    /**
     * It lets go over {@code aim} (their middle, as it lets go): it falls on them jaws first, pushed across so that it
     * lands where they stood.
     */
    private void startDrop(Vec3 aim) {
        Vec3 head = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z), up = up();
        strikeAt = aim;
        // the ticks its fall takes, near enough, and the push across that carries it there against the air's drag
        double fall = Math.max(1.0, head.y - aim.y + 0.9), ticks = Math.max(3.0, Math.sqrt(2.0 * fall / GiantCrawl.GRAVITY));
        double share = (1.0 - AIR_DRAG) / (1.0 - Math.pow(AIR_DRAG, ticks));
        Vec3 across = new Vec3(aim.x - head.x, 0.0, aim.z - head.z).scale(share);
        // off a wall: out from it first
        Vec3 v = across.add(up.x * 0.12, 0.0, up.z * 0.12);
        startFall(v);
        bitInDrop = false;
        landedAt = -1;
        toState(DROP, 0);
        playSound(ERSounds.SKEIN_RATTLE.get(), 1.2F, 1.3F + random.nextFloat() * 0.1F);
    }

    /** How much of its pace across it keeps a tick as it falls (GiantCrawl#fall). */
    static final double AIR_DRAG = 0.91;

    /** Dropping: it bites what it falls onto; landed, it is dazed a moment, then goes on as after any strike. */
    private void drop() {
        LivingEntity t = getTarget();
        if (falling) {
            if (!bitInDrop && t != null && huntable(t)) {
                Vec3 head = new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z);
                if (new AABB(head, head).inflate(0.8).intersects(t.getBoundingBox())) {
                    bitInDrop = true;
                    playSound(ERSounds.SKEIN_BITE.get(), 1.4F, 0.85F + random.nextFloat() * 0.1F);
                    t.hurt(damageSources().mobAttack(this), BITE);
                }
            }
            return;
        }
        stopDead();
        if (landedAt < 0) {
            landedAt = stateTicks;
            playSound(ERSounds.SWING_SLAM.get(), 0.5F, 1.5F + random.nextFloat() * 0.2F);
        }
        if (stateTicks - landedAt >= DROP_DAZE) afterStrike(t != null ? t.position() : null);
    }

    // --- watching (0.34.1)

    /** The player it watches: the nearest within {@link #WATCH_RANGE} it can see that it hunts (out of the refuge), or null. */
    @Nullable
    private Player watchable() {
        Player best = null;
        double bestD = WATCH_RANGE * WATCH_RANGE;
        Vec3 e = eyes();
        for (Player p : level().players()) {
            if (!huntable(p) || isRefuge(p.blockPosition())) continue;
            double d = p.getEyePosition().distanceToSqr(e);
            if (d < bestD && canSee(p)) { bestD = d; best = p; }
        }
        return best;
    }

    /** It watches {@code p} (its head lifted and turned to them), or no one. */
    private void watch(@Nullable Player p) {
        watched = p == null ? -1 : p.getId();
        if (entityData.get(DATA_WATCH) != watched) entityData.set(DATA_WATCH, watched);
    }

    // --- its front off the rock (0.34.1)

    /**
     * Both sides alike, once a tick (the client from the state the server sends): what its front is doing
     * ({@link SkeinStrike}). Coiled as it rears, snapped out as it lunges or drops; once that is over, drawn back down
     * from wherever it had got (the strike's end, or a coil cut short). A new coil starts from where its front is.
     */
    private void frontTick() {
        byte s = state();
        boolean held = level().isClientSide ? surface() != null : !falling;
        int want = s == REAR ? SkeinStrike.COIL : s == LUNGE || (s == DROP && !held) ? SkeinStrike.OUT : SkeinStrike.NONE;
        int was = frontPhase;
        if (want == SkeinStrike.COIL) {
            if (was != SkeinStrike.COIL) {
                frontFrom = was == SkeinStrike.NONE ? 0.0 : SkeinStrike.weight(was, frontK(1.0F), frontFrom);
                startFront(SkeinStrike.COIL);
                frontRise = coilRise();
            }
        } else if (want == SkeinStrike.OUT) {
            if (was != SkeinStrike.OUT) startFront(SkeinStrike.OUT);
        } else if (was == SkeinStrike.OUT) {
            frontFrom = SkeinStrike.snapped(frontK(1.0F));
            startFront(SkeinStrike.BACK);
        } else if (was == SkeinStrike.COIL) {
            frontFrom = SkeinStrike.weight(SkeinStrike.COIL, frontK(1.0F), frontFrom);
            startFront(SkeinStrike.UNCOIL);
        } else if ((was == SkeinStrike.BACK || was == SkeinStrike.UNCOIL) && frontTicks >= BACK_TICKS) {
            frontPhase = SkeinStrike.NONE;
        }
        frontTicks++;
    }

    private void startFront(int phase) {
        frontPhase = phase;
        frontTicks = 0;
    }

    /** How far through what its front is doing it is ({@code pt} through the tick, 0 to 1). */
    private double frontK(float pt) {
        int length = switch (frontPhase) {
            case SkeinStrike.COIL -> REAR_TICKS;
            case SkeinStrike.OUT -> LUNGE_TICKS;
            default -> BACK_TICKS;
        };
        return Mth.clamp((frontTicks - 1 + pt) / length, 0.0, 1.0);
    }

    /**
     * How far it may coil off its rock: the open air straight out from its rock where its S rises, less room for its
     * head (it rears no higher than a low roof lets it).
     */
    private double coilRise() {
        if (!trail.laid()) return SkeinStrike.COIL_RISE;
        if (!spine.on(trail)) spine.lay(trail);
        double[] a = new double[6];
        spine.sample(SkeinStrike.NECK * 0.6, 1.0, a, 0);
        Vec3 n = new Vec3(a[3], a[4], a[5]);
        if (n.lengthSqr() < 1.0E-6) return SkeinStrike.COIL_RISE;
        n = n.normalize();
        Vec3 from = new Vec3(a[0], a[1], a[2]).add(n.scale(0.15));
        double most = SkeinStrike.COIL_RISE + SkeinStrike.HEAD_ROOM;
        HitResult hit = level().clip(new ClipContext(from, from.add(n.scale(most)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        double room = hit.getType() == HitResult.Type.MISS ? most : hit.getLocation().distanceTo(from) + 0.15;
        return SkeinStrike.rise(room);
    }

    /**
     * Its head's place and the way it points as its strike has it (out[0..5], see SkeinStrike#head), {@code pt} through
     * the tick, and how much of its front lies along the curve: 0 (out untouched) while it lies on its rock.
     */
    private double frontHead(float pt, double[] out) {
        if (frontPhase == SkeinStrike.NONE || frontPhase == SkeinStrike.WATCH || !trail.laid()) return 0.0;
        double k = frontK(pt), w = SkeinStrike.weight(frontPhase, k, frontFrom);
        if (w <= 1.0E-4) return 0.0;
        if (!spine.on(trail)) spine.lay(trail);
        double[] s = new double[18];
        spine.sample(SkeinStrike.NECK, pt, s, 0);
        spine.sample(SkeinStrike.NECK - 0.2, pt, s, 6);
        spine.sample(0.0, pt, s, 12);
        double[] a = {s[0], s[1], s[2]}, n = {s[3], s[4], s[5]}, h0 = {s[12], s[13], s[14]};
        double[] d = GiantStrike.unit(new double[]{s[6] - s[0], s[7] - s[1], s[8] - s[2]}, new double[]{forward.x, forward.y, forward.z});
        Vector3f aim = entityData.get(DATA_AIM);
        SkeinStrike.head(a, n, d, h0, new double[]{aim.x, aim.y, aim.z}, frontPhase, k, frontFrom, frontRise, out);
        return w;
    }

    /** Client: its head's place and the way it points as it watches (out[0..5]), and how much it watches (0 for not). */
    private double watchHead(float pt, double[] out) {
        float k = Mth.lerp(pt, watchO, watch);
        if (k <= 1.0E-3 || !level().isClientSide || !trail.laid()) return 0.0;
        if (!spine.on(trail)) spine.lay(trail);
        double[] s = new double[12];
        spine.sample(0.0, pt, s, 0);
        spine.sample(0.3, pt, s, 6);
        double[] d = GiantStrike.unit(new double[]{s[0] - s[6], s[1] - s[7], s[2] - s[8]},
                new double[]{clientForward.x, clientForward.y, clientForward.z});
        SkeinStrike.watch(new double[]{s[3], s[4], s[5]}, d, new double[]{s[0], s[1], s[2]},
                new double[]{watchAt.x, watchAt.y, watchAt.z}, k, out);
        return SkeinStrike.weight(SkeinStrike.WATCH, k, 0.0);
    }

    /**
     * Its front this frame ({@code pt}) laid over {@code at}, samples of its body at {@code arcs} (blocks back from its
     * head, rising) as SkeinSpine#sampleAll gives them: each within its neck moved onto its front's curve as far as its
     * front is off the rock, the way its back faces turned with it. Into {@code head} (14 long): the way its head points
     * and its back faces as it watches (0..5) and as it strikes (6..11), and how much of each (12, 13). With
     * {@code watching} (drawing it), its watching as well as its strike; else (its hit boxes) only its strike. Returns
     * the most it moved any of it (0: none of it moved).
     */
    public double frontPose(float pt, double[] arcs, double[] at, double[] head, boolean watching) {
        head[12] = 0.0;
        head[13] = 0.0;
        if (!trail.laid()) return 0.0;
        double[] h = new double[6], c = new double[9];
        double ww = watching ? watchHead(pt, h) : 0.0;
        if (ww > 0.0) {
            layFront(pt, SkeinStrike.WATCH_NECK, h, ww, arcs, at);
            frontCurve.sampleBack(0.0, c, 0);
            pointHead(h, c, head, 0);
            head[12] = ww;
        }
        double ws = frontHead(pt, h);
        if (ws > 0.0) {
            layFront(pt, SkeinStrike.NECK, h, ws, arcs, at);
            frontCurve.sampleBack(0.0, c, 0);
            pointHead(h, c, head, 6);
            head[13] = ws;
        }
        return Math.max(ww, ws);
    }

    /**
     * Into head[o..o+5]: its head pointing the way {@code h} (3..5) has it (at what it strikes at or watches, tilting
     * on from where its neck comes into it), its back as the curve's there ({@code c}, 6..8) turned square to that.
     */
    private static void pointHead(double[] h, double[] c, double[] head, int o) {
        double fx = h[3], fy = h[4], fz = h[5], fl = Math.sqrt(fx * fx + fy * fy + fz * fz);
        double bx = c[6], by = c[7], bz = c[8];
        if (fl > 1.0E-6) {
            fx /= fl; fy /= fl; fz /= fl;
            double d = bx * fx + by * fy + bz * fz;
            bx -= fx * d; by -= fy * d; bz -= fz * d;
            double bl = Math.sqrt(bx * bx + by * by + bz * bz);
            if (bl > 1.0E-3) {
                head[o] = fx; head[o + 1] = fy; head[o + 2] = fz;
                head[o + 3] = bx / bl; head[o + 4] = by / bl; head[o + 5] = bz / bl;
                return;
            }
        }
        System.arraycopy(c, 3, head, o, 6);
    }

    /**
     * The samples (in {@code at}, at {@code arcs}) within {@code neck} of its head moved {@code w} of the way onto the
     * curve from where its front leaves the rock to {@code head} (its place and the way it points).
     */
    private void layFront(float pt, double neck, double[] head, double w, double[] arcs, double[] at) {
        double[] s = new double[12];
        spine.sample(neck, pt, s, 0);
        spine.sample(neck - 0.2, pt, s, 6);
        double[] a = {s[0], s[1], s[2]}, n = {s[3], s[4], s[5]};
        double[] d = GiantStrike.unit(new double[]{s[6] - s[0], s[7] - s[1], s[8] - s[2]}, new double[]{head[3], head[4], head[5]});
        // its S leans aside at its middle, each Skein its own way
        frontCurve.set(a, n, d, head, neck, neck == SkeinStrike.NECK ? ((getId() & 1) == 0 ? SkeinStrike.LEAN : -SkeinStrike.LEAN) : 0.0);
        double[] c = new double[9];
        for (int i = 0; i < arcs.length; i++) {
            if (arcs[i] >= neck) continue;
            frontCurve.sampleBack(Math.max(0.0, arcs[i]) / neck, c, 0);
            int o = 6 * i;
            for (int j = 0; j < 3; j++) at[o + j] += (c[j] - at[o + j]) * w;
            double nx = at[o + 3] + (c[6] - at[o + 3]) * w, ny = at[o + 4] + (c[7] - at[o + 4]) * w, nz = at[o + 5] + (c[8] - at[o + 5]) * w;
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l > 1.0E-6) { at[o + 3] = nx / l; at[o + 4] = ny / l; at[o + 5] = nz / l; }
        }
    }

    // --- fireflies

    private boolean stalkable(@Nullable FireflySwarm s) {
        return s != null && s.isAlive() && !s.isRemoved() && s.level() == level() && s.landed() && s.count() > 0
                && s.centre().distanceToSqr(bodyCentre()) < Mth.square(SWARM_SENSE + 6.0) && !keepsOut(BlockPos.containing(s.centre()));
    }

    /** Hungry, it goes for the nearest swarm that has landed within {@link #SWARM_SENSE} blocks. */
    private boolean lookForSwarm() {
        if (hunger > 0) return false;
        FireflySwarm s = nearestSwarm();
        if (s == null) return false;
        startStalk(s);
        return true;
    }

    /** It sets out after swarm {@code s}, for {@link #STALK_GIVE_UP} at most however many outings it takes. */
    private void startStalk(FireflySwarm s) {
        prey = s;
        stalkSince = level().getGameTime();
        startOuting(STALK, SkeinGait.Mood.STALK, STALK_BUDGET);
    }

    /** It gives up on the swarm it stalks, and leaves it be while it sits where it is now. */
    private void shun(FireflySwarm s) {
        shunned = s;
        shunnedAt = s.anchor();
    }

    /** Whether it gave up on {@code s} where it sits (it forgets that once the swarm flies off, or lands elsewhere). */
    private boolean shuns(FireflySwarm s) {
        if (shunned != null && !(shunned.isAlive() && shunned.landed() && shunned.anchor().equals(shunnedAt))) {
            shunned = null;
            shunnedAt = null;
        }
        return s == shunned;
    }

    /** The nearest landed swarm within {@link #SWARM_SENSE} blocks, but not one it gave up on. */
    @Nullable
    private FireflySwarm nearestSwarm() {
        FireflySwarm best = null;
        double bestD = SWARM_SENSE * SWARM_SENSE;
        Vec3 c = bodyCentre();
        for (FireflySwarm s : level().getEntitiesOfClass(FireflySwarm.class, getBoundingBox().inflate(SWARM_SENSE))) {
            if (!stalkable(s) || shuns(s)) continue;
            double d = s.centre().distanceToSqr(c);
            if (d < bestD) { bestD = d; best = s; }
        }
        return best;
    }

    private void stalk() {
        if (tickCount % 2 == 0 && strikeAtPlayer()) return;
        boolean gone = !stalkable(prey);
        if (gone || level().getGameTime() - stalkSince > STALK_GIVE_UP) {
            // it took off, or was eaten up; or it has crept after it long enough, and leaves it be
            if (!gone) shun(prey);
            gait.rest(SkeinGait.SHORT_REST_MIN + random.nextInt(SkeinGait.SHORT_REST_MAX - SkeinGait.SHORT_REST_MIN));
            settle();
            return;
        }
        // it strikes only at a swarm it has a clear line to, never through rock
        if (mouth().distanceTo(prey.centre()) < SWARM_STRIKE && clear(eyes(), prey.centre())) { startSwarmStrike(prey); return; }
        stepGait();
        if (gait.outing()) return;
        if (gait.gaveUp()) {
            // its bursts got nowhere: there is no way to it from here; it rests a little (the gait does) and leaves it be
            shun(prey);
            settle();
        } else startOuting(STALK, SkeinGait.Mood.STALK, STALK_BUDGET);    // the swarm is still there
    }

    private void eatFrom(FireflySwarm s) {
        playSound(ERSounds.SKEIN_BITE.get(), 1.0F, 1.2F + random.nextFloat() * 0.2F);
        // a mouthful: a few more from a big swarm (0.16.0: swarms are 30 to 160), so a meal still shows in it
        int got = s.bite(2 + random.nextInt(4) + s.count() / 16, this);
        prey = null;
        if (got <= 0) { afterStrike(s.centre()); return; }
        hunger = MEAL_MIN + random.nextInt(MEAL_MAX - MEAL_MIN + 1);
        toState(EAT, EAT_TICKS);
    }

    private void eat() {
        stopDead();
        if (tickCount % 2 == 0 && strikeAtPlayer()) return;
        if (stateTicks % 14 == 0) playSound(ERSounds.SKEIN_CHITTER.get(), 0.45F, 1.5F + random.nextFloat() * 0.2F);
        if (stateTicks >= stateLength) {
            gait.rest(rnd);
            settle();
        }
    }

    // ------------------------------------------------------------------------------------------------ damage

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            Entity attacker = source.getEntity();
            // a plated player who strikes it is fought all the same, until it loses them (0.29.0)
            if (attacker instanceof Player p) grudge.struck(p.getUUID(), level().getGameTime());
            if (attacker instanceof LivingEntity le && le != this && huntable(le)) answer(le);
        }
        return hurt;
    }

    /**
     * Hurt by {@code by}: struck back at once if it is close (and not in the refuge), otherwise it bolts. Close is by
     * its jaws or within striking range of any of its body: a blade at its tail is as near as one at its head.
     */
    private void answer(LivingEntity by) {
        byte s = state();
        // striking already, or falling; reeling (a strong attack caught its strike, or its poise broke) it can do nothing
        if (s == REAR || s == LUNGE || s == LASH || s == DROP || falling || Stagger.reeling(this)) return;
        double d = Math.sqrt(by.getBoundingBox().distanceToSqr(mouth()));
        if ((d < STRIKE_RANGE + 0.5 || nearBody(by.getBoundingBox(), STRIKE_RANGE)) && !isRefuge(by.blockPosition())) {
            anchor = position();
            // struck at its tail, it lashes; else it rears and strikes
            if (lashCooldown <= 0 && byTail(by)) startLash(by);
            else startStrike(by, SNAP_REAR_TICKS, false);
        } else {
            boltFrom(by.position(), BOLT_MIN + random.nextDouble() * (BOLT_MAX - BOLT_MIN));
        }
    }

    @Override
    public boolean windingUp() { return !level().isClientSide && state() == REAR && !atSwarm; }

    /**
     * A strong attack caught it rearing: no strike; it is thrown back along its rock, writhing while it reels (Taran's
     * card), and once it stops reeling it goes on as after a strike. The blow's own push after this is spent (see
     * knockback).
     */
    @Override
    public void interrupt(LivingEntity by) {
        if (crawlSet && !falling) {
            thrownAt = level().getGameTime();
            throwBack(getX() - by.getX(), getZ() - by.getZ(), THROWN, THROWN_TICKS);
        }
        afterStrike(by.position());
        playSound(ERSounds.SKEIN_HURT.get(), 1.4F, 1.25F);
    }

    /** Whether box {@code b} comes within {@code r} of its body: the head's box or a section's. */
    private boolean nearBody(AABB b, double r) {
        if (gap(getBoundingBox(), b) < r) return true;
        for (Section s : sections) if (gap(s.getBoundingBox(), b) < r) return true;
        return false;
    }

    /** The distance between two boxes (0 where they meet or overlap). */
    static double gap(AABB a, AABB b) {
        double dx = Math.max(0.0, Math.max(a.minX - b.maxX, b.minX - a.maxX));
        double dy = Math.max(0.0, Math.max(a.minY - b.maxY, b.minY - a.maxY));
        double dz = Math.max(0.0, Math.max(a.minZ - b.maxZ, b.minZ - a.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    // ------------------------------------------------------------------------------------------------ sounds

    @Override
    protected SoundEvent getAmbientSound() {
        // it chitters now and then while it lies still; on the move you hear its feet instead
        return gait.still() || state() == EAT ? ERSounds.SKEIN_CHITTER.get() : null;
    }

    @Override public int getAmbientSoundInterval() { return 220; }
    @Override protected float getSoundVolume() { return 0.9F; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ERSounds.SKEIN_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ERSounds.SKEIN_DEATH.get(); }
    @Override protected void playStepSound(BlockPos pos, BlockState state) { }

    /** The dry patter of many feet while it runs. */
    private void patter() {
        stepDist += (float) movedLast;
        if (stepDist > PATTER_EVERY && surface() != null) {
            stepDist = 0;
            playSound(ERSounds.SKEIN_PATTER.get(), 0.6F, 0.9F + random.nextFloat() * 0.3F);
        }
    }

    // ------------------------------------------------------------------------------------------------ life

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        hunger = random.nextInt(MEAL_MAX);
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }

    /**
     * Sets it down at {@code pos} on {@code rock} (the side its rock is on), heading along {@code fwd}, its body laid
     * straight behind it, lying still (for the spawner and /depths skein spawn).
     */
    public void placeOn(Vec3 pos, Direction rock, Vec3 fwd) {
        aim(pos, rock, fwd);
        layTrail(null);
    }

    /**
     * Sets it down as {@link #placeOn} does while its chunk is being made (world.feature.SkeinsFeature), where the
     * level is not to be read: its body is laid straight back from its head on its first tick, as for one loaded
     * without a trail. It stays put when no one is near, as the animals a world starts with do.
     */
    public void setDownAtGeneration(Vec3 pos, Direction rock, Vec3 fwd) {
        aim(pos, rock, fwd);
        setPersistenceRequired();
    }

    /** At {@code pos} on {@code rock}, heading along {@code fwd} (flattened onto the rock), still: nothing of the level read. */
    private void aim(Vec3 pos, Direction rock, Vec3 fwd) {
        moveTo(pos.x, pos.y, pos.z, getYRot(), 0.0F);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(DATA_SURFACE, (byte) rock.get3DDataValue());
        Vec3 up = normal(rock);
        entityData.set(DATA_UP, new Vector3f((float) up.x, (float) up.y, (float) up.z));
        Vec3 f = fwd.subtract(up.scale(fwd.dot(up)));
        forward = f.lengthSqr() > 1.0E-4 ? f.normalize() : (Math.abs(up.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0));
        entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
        // its crawl is set down afresh where its box now is, on its next tick
        crawlSet = false;
        falling = false;
        if (rock == Direction.DOWN) {
            float yaw = (float) (Mth.atan2(forward.z, forward.x) * Mth.RAD_TO_DEG) - 90.0F;
            setYRot(yaw); yBodyRot = yaw; yHeadRot = yaw;
        }
    }

    /**
     * Its body laid straight from its head along {@code back} on its rock (straight behind its head when null): set down,
     * first seen, or landed after a fall.
     */
    private void layTrail(@Nullable Vec3 back) {
        boolean client = level().isClientSide;
        foot = null;
        Vec3 f = footHere(client ? surface() != null : !falling), up = footUp;
        Vec3 fwd = forward;
        if (client) {
            // the way the server has it heading (the client's own easing towards it has not begun)
            fwd = syncedForward();
            clientForward = fwd;
        }
        Vec3 b = back != null ? back : fwd.scale(-1.0);
        trail.lay(f.x, f.y, f.z, b.x, b.y, b.z, up.x, up.y, up.z);
        laidAt = tickCount;
        laidBack = b;
        placeSections();
    }

    /** The way the server has its head pointing (DATA_FORWARD), at unit length. */
    private Vec3 syncedForward() {
        Vector3f sf = entityData.get(DATA_FORWARD);
        Vec3 f = new Vec3(sf.x, sf.y, sf.z);
        return f.lengthSqr() > 1.0E-4 ? f.normalize() : forward;
    }

    /**
     * Landed after a fall or a lunge: the way to lay its body on the rock it landed on. The way its body lay before it
     * left the rock, flattened onto this rock (its head may have turned in the air, to bolt, so straight behind the head
     * could put the body on the far side of it, or back into the wall it lunged off); of eight ways along the rock, the
     * one nearest that with the most open rock behind.
     */
    private Vec3 landingBack(Vec3 up) {
        Vec3 f = feet(up);
        double[] s = new double[6];
        trail.sample(airRun + LANDING_LOOK_BACK, s);
        Vec3 prefer = flatten(new Vec3(s[0] - f.x, s[1] - f.y, s[2] - f.z), up);
        if (prefer == null) prefer = flatten(forward.scale(-1.0), up);
        Vec3 a = Math.abs(up.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 b = up.cross(a);
        if (prefer == null) prefer = a;
        Vec3 best = prefer;
        double bestScore = -Double.MAX_VALUE;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            Vec3 back = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
            double score = openBehind(level(), f, back.scale(-1.0), up) + LANDING_KEEP_WAY * back.dot(prefer);
            if (score > bestScore) { bestScore = score; best = back; }
        }
        return best;
    }

    /** {@code v} with its part along {@code up} taken out, at unit length; null when little is left. */
    @Nullable
    private static Vec3 flatten(Vec3 v, Vec3 up) {
        Vec3 f = v.subtract(up.scale(v.dot(up)));
        return f.lengthSqr() > 0.09 ? f.normalize() : null;
    }

    /** Where a Skein set down on a climbing node sits: its position (its box's bottom middle) and its rock's side. */
    public record Placement(Vec3 pos, Direction rock) {}

    /**
     * Where a Skein set down on the climbing node with low corner {@code n} (a 2 x 1 x 2 cell, as its pathfinder reads
     * them) sits, pressed against its rock: on the floor, on the ceiling, or against the wall beside it. Null when the
     * node is none of these, or its box does not fit there.
     */
    @Nullable
    public static Placement placement(LevelReader level, EntityType<?> type, BlockPos n) {
        byte k = ClimbNodeEvaluator.classify(level, n.getX(), n.getY(), n.getZ(), 2, 1, 2);
        float w = type.getWidth(), h = type.getHeight();
        Vec3 mid = new Vec3(n.getX() + 1.0, n.getY(), n.getZ() + 1.0);
        Placement p = switch (k) {
            case ClimbNodeEvaluator.FLOOR -> new Placement(mid, Direction.DOWN);
            case ClimbNodeEvaluator.CEILING -> new Placement(mid.add(0, 1.0 - h, 0), Direction.UP);
            case ClimbNodeEvaluator.WALL -> wallPlacement(level, mid, w, h);
            default -> null;
        };
        if (p == null || !level.noCollision(type.getDimensions().makeBoundingBox(p.pos()))) return null;
        return p;
    }

    /** Against whichever wall beside the cell its box touches once moved over to it. */
    @Nullable
    private static Placement wallPlacement(LevelReader level, Vec3 mid, float w, float h) {
        double gap = 1.0 - w / 2.0;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            Vec3 at = mid.add(d.getStepX() * gap, 0, d.getStepZ() * gap);
            AABB box = new AABB(at.x - w / 2.0, at.y, at.z - w / 2.0, at.x + w / 2.0, at.y + h, at.z + w / 2.0);
            if (rockBeside(level, null, box, d)) return new Placement(at, d);
        }
        return null;
    }

    /**
     * The heading to set a Skein down with at {@code p}: of eight ways along its rock, the one with the most rock
     * behind it for its body to lie on in the open (a body laid into a wall would stick out of it until it walked),
     * ties broken by {@code r}.
     */
    public static Vec3 openHeading(LevelReader level, EntityType<?> type, Placement p, DoubleSupplier r) {
        Vec3 up = normal(p.rock());
        Vec3 a = Math.abs(up.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 b = up.cross(a);
        Vec3 feet = placedFeet(type, p);
        Vec3 best = a;
        double bestScore = -1;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4.0;
            Vec3 fwd = a.scale(Math.cos(ang)).add(b.scale(Math.sin(ang)));
            double score = openBehind(level, feet, fwd, up) + r.getAsDouble() * 0.5;
            if (score > bestScore) { bestScore = score; best = fwd; }
        }
        return best;
    }

    /**
     * How many half blocks of open rock there are behind a Skein set down at {@code p} with the best heading {@link
     * #openHeading} finds. Its body is laid straight back from its head, and stays so until it has walked its length:
     * the spawner wants {@link #BODY_ROOM} of it, not a body laid into a step or out over a drop.
     */
    public static int openLength(LevelReader level, EntityType<?> type, Placement p) {
        Vec3 feet = placedFeet(type, p);
        return openBehind(level, feet, openHeading(level, type, p, () -> 0.0), normal(p.rock()));
    }

    /** The point on its rock under the middle of the box of a Skein set down at {@code p}, as feet() has it. */
    private static Vec3 placedFeet(EntityType<?> type, Placement p) {
        Vec3 up = normal(p.rock());
        double w = type.getWidth() / 2.0, h = type.getHeight() / 2.0;
        double ext = Math.abs(up.x) * w + Math.abs(up.y) * h + Math.abs(up.z) * w;
        return p.pos().add(0, h, 0).subtract(up.scale(ext));
    }

    /** How many half blocks back from {@code feet} (against {@code fwd}) there is open air over rock, up to its length. */
    private static int openBehind(LevelReader level, Vec3 feet, Vec3 fwd, Vec3 up) {
        int open = 0;
        for (double d = 0.5; d <= BODY_LENGTH; d += 0.5) {
            Vec3 q = feet.subtract(fwd.scale(d));
            BlockPos air = BlockPos.containing(q.add(up.scale(0.3))), rock = BlockPos.containing(q.subtract(up.scale(0.3)));
            if (!loaded(level, air) || !loaded(level, rock)) break;
            if (!level.getBlockState(air).getCollisionShape(level, air).isEmpty()) break;
            if (level.getBlockState(rock).getCollisionShape(level, rock).isEmpty()) break;
            open++;
        }
        return open;
    }

    /** A live level's loaded chunks; a world being made has the chunks in reach of the one being made. */
    @SuppressWarnings("deprecation")
    private static boolean loaded(LevelReader level, BlockPos p) {
        return level instanceof Level l ? MadeLand.at(l, p) : MadeLand.column(level, p);
    }

    @Override public boolean canBeLeashed(Player player) { return false; }
    @Override public int getMaxAirSupply() { return 600; }
    @Nullable @Override public ItemStack getPickResult() { return super.getPickResult(); }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        // its body as it lies, so that it does not come back laid straight through the rock
        float[] kept = kept();
        if (kept.length > 0) tag.put("Trail", newFloatList(kept));
        tag.putInt("Hunger", hunger);
        tag.putFloat("ForwardX", (float) forward.x);
        tag.putFloat("ForwardY", (float) forward.y);
        tag.putFloat("ForwardZ", (float) forward.z);
        // its rock's way out (0.34.1), so its crawl is set down again on the same side of the rock
        Vec3 u = up();
        tag.putFloat("UpX", (float) u.x);
        tag.putFloat("UpY", (float) u.y);
        tag.putFloat("UpZ", (float) u.z);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        // (its position is read by now; without a trail, or a bad one, it lays one straight on its first tick)
        ListTag kept = tag.getList("Trail", Tag.TAG_FLOAT);
        float[] t = new float[kept.size()];
        for (int i = 0; i < t.length; i++) t[i] = kept.getFloat(i);
        trail.read(t, getX(), getY(), getZ());
        hunger = tag.getInt("Hunger");
        Vec3 f = new Vec3(tag.getFloat("ForwardX"), tag.getFloat("ForwardY"), tag.getFloat("ForwardZ"));
        if (f.lengthSqr() > 1.0E-4) {
            forward = f.normalize();
            entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
        }
        Vec3 u = new Vec3(tag.getFloat("UpX"), tag.getFloat("UpY"), tag.getFloat("UpZ"));
        if (u.lengthSqr() > 0.25) {
            u = u.normalize();
            entityData.set(DATA_UP, new Vector3f((float) u.x, (float) u.y, (float) u.z));
        }
        // (older saves have none: its crawl settles out from the rock nearest it)
        crawlSet = false;
        falling = false;
    }

    /**
     * Its body as it lies, at {@link #KEPT_AT} along it, as a trail to lay it along again (none before it has one): the
     * curve it lies in, not the way its head went, so the body read back lies as it did, not folded where it swung round.
     */
    private float[] kept() {
        if (!trail.laid()) return new float[0];
        if (!spine.on(trail)) spine.lay(trail);
        return spine.write(KEPT_AT, getX(), getY(), getZ());
    }

    /** Forge's spawn packet, so that it carries its body as it lies to each client that starts tracking it. */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    /** The way its head points, and its trail at {@link #KEPT_AT} (none when it has none yet): see readSpawnData. */
    @Override
    public void writeSpawnData(FriendlyByteBuf buf) {
        buf.writeFloat((float) forward.x);
        buf.writeFloat((float) forward.y);
        buf.writeFloat((float) forward.z);
        float[] kept = kept();
        buf.writeVarInt(kept.length);
        for (float v : kept) buf.writeFloat(v);
    }

    /**
     * On the client, as it first sees it (its position set, its synced data not yet come): its body lies as the
     * server's does, never laid straight back from its head through whatever rock is there, and its head is in its
     * pose already. Without a trail it lays one straight on its first tick, as the server did.
     */
    @Override
    public void readSpawnData(FriendlyByteBuf buf) {
        Vec3 fwd = new Vec3(buf.readFloat(), buf.readFloat(), buf.readFloat());
        int n = buf.readVarInt();
        if (n < 0 || n > 6 * KEPT_AT.length) return;
        float[] kept = new float[n];
        for (int i = 0; i < n; i++) kept[i] = buf.readFloat();
        if (!trail.read(kept, getX(), getY(), getZ())) return;
        spine.lay(trail);
        placeSections();
        double[] head = new double[6];
        trail.sample(0.0, head);
        poseHead(fwd, new Vec3(head[3], head[4], head[5]));
    }

    // ------------------------------------------------------------------------------------------------ dev commands

    /** For /depths skein: what it is doing. */
    public String describe() {
        byte s = state();
        Direction d = surface();
        StringBuilder b = new StringBuilder();
        b.append(s >= 0 && s < STATE_NAMES.length ? STATE_NAMES[s] : "?").append(" (").append(gait.describe()).append(')')
                .append(" on ").append(d == null ? "nothing" : d == Direction.DOWN ? "floor" : d == Direction.UP ? "ceiling" : "wall " + d.getName())
                .append(", health ").append(Math.round(getHealth()))
                .append(Stagger.reeling(this) ? ", reeling" : "")
                .append(", hunger ").append(hunger / 20).append('s');
        if (prey != null) b.append(", after a swarm of ").append(prey.count());
        if (dreadTicks > 0) b.append(", frozen at the sight of a giant");
        if (journeyTo != null) b.append(String.format(Locale.ROOT, ", going along the rift to %.0f %.0f %.0f (%.0f blocks along it to go, %ds on the way)",
                journeyTo.x, journeyTo.y, journeyTo.z, Math.abs(journeyEnd - journeyAt), (level().getGameTime() - journeyFrom) / 20));
        if (anchor != null) b.append(String.format(Locale.ROOT, ", struck from %.0f %.0f %.0f", anchor.x, anchor.y, anchor.z));
        level().getBiome(blockPosition()).unwrapKey().ifPresent(k -> b.append(", in ").append(k.location().getPath()));
        if (isInWater()) b.append(", in water");
        if (airborne()) b.append(", falling");
        if (crawlSet && !falling) b.append(String.format(Locale.ROOT, ", pace %.2f, %.2f off its rock", crawl.speed, crawl.gap()));
        if (crawlSet && crawl.stalled > 0) b.append(", stalled ").append(crawl.stalled);
        if (strikesLeft > 0) b.append(", ").append(strikesLeft).append(strikesLeft == 1 ? " more strike" : " more strikes");
        if (watched >= 0) b.append(", watching ").append(level().getEntity(watched) instanceof Player p ? p.getGameProfile().getName() : "?");
        if (dormant) b.append(", dormant (no player within ").append((int) WAKE_RANGE).append(" blocks)");
        return b.toString();
    }

    /**
     * For /depths skein state: puts it in state {@code s} for about {@code ticks} (STILL, SKITTER, BOLT and JOURNEY go
     * by the gait; -1 for as long as usual); a strike or a bolt is at or from {@code who}, a rear (or a drop's) held
     * coiled for {@code ticks} when given, so that a picture can be taken of it. Returns false when that state cannot
     * be started now.
     */
    public boolean forceState(byte s, int ticks, @Nullable LivingEntity who) {
        int rear = ticks > 0 ? Math.max(REAR_TICKS, ticks) : REAR_TICKS;
        if (ticks < 0) ticks = 400;
        switch (s) {
            case STILL -> { gait.rest(ticks); settle(); }
            case SKITTER -> startOuting(SKITTER, SkeinGait.Mood.ROAM, SkeinGait.OUTING_MAX);
            case BOLT -> boltFrom(who != null ? who.position() : position().add(forward), BOLT_MAX);
            case STALK -> {
                shunned = null;     // told to, it tries again what it gave up on
                FireflySwarm sw = nearestSwarm();
                if (sw == null) return false;
                startStalk(sw);
            }
            case REAR, LUNGE -> {
                if (who == null || !huntable(who)) return false;
                startStrike(who, s == REAR ? rear : REAR_TICKS, false);
                // a rear for a picture: held at where they were, and let down after, no lunge
                posed = s == REAR && ticks > 0 && rear > REAR_TICKS;
            }
            case CIRCLE -> {
                if (who == null || !huntable(who)) return false;
                if (anchor == null) anchor = position();
                strikesLeft = AGAIN_MAX;
                startCircle(who);
            }
            case LASH -> {
                if (who == null || !huntable(who)) return false;
                startLash(who);
            }
            case DROP -> {
                // only clinging to a ceiling or high on a wall
                if (who == null || !huntable(who) || falling || up().y > 0.35) return false;
                startStrike(who, rear, true);
            }
            case EAT -> toState(EAT, Math.max(1, ticks));
            case JOURNEY -> { if (!startJourney()) return false; }
            default -> { return false; }
        }
        return true;
    }

    /** For /depths skein state: makes it hungry now (so it goes for the nearest landed swarm). */
    public void starve() { hunger = 0; }

    // ------------------------------------------------------------------------------------------------ tick

    @Override
    public void tick() {
        if (!level().isClientSide && dormantNow()) return;
        if (rockView != null) rockView.fresh();
        super.tick();
        boolean client = level().isClientSide;
        if (!client && isAlive()) {
            // its mind has had its say (customServerAiStep): its head crawls, and its box goes where its head is
            moveHead();
            movedLast = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
            updateForward();
            patter();
        }
        frontTick();
        followHead();
        if (client) clientTick();
        moveBody();
    }

    /**
     * Server: whether it lies dormant this tick ({@link #WAKE_RANGE}): lying still on its rock, its body laid, unhurt,
     * out of water, lava and fire, with no player near. It stays where it is, as a creature in a chunk no one is near
     * does; the first look that finds a player near (or a hurt) wakes it as it was. Peaceful still takes it, from the
     * level's own despawn pass.
     *
     * <p>One lying in the Deep Dark goes instead, unseen (0.19.8: the Skeins an older version set down there, in a world
     * made before it, leave the Deep Dark to the Warden while nobody is near; it is further than a Skein is drawn). A
     * named one stays, as named creatures do.
     */
    private boolean dormantNow() {
        if (state() != STILL || !trail.laid() || !isAlive() || hurtTime > 0 || isOnFire() || isInWater() || isInLava()
                || surface() == null || isPassenger() || trace > 0) return dormant = false;
        if ((tickCount + getId()) % WAKE_LOOK == 0) {
            dormant = !playerWithin(WAKE_RANGE);
            if (dormant && !hasCustomName() && inDeepDark()) {
                LEFT_DEEP_DARK++;
                discard();
                return true;
            }
        }
        return dormant;
    }

    /** For /depths skein homes, since the game started: Skeins that left the Deep Dark unseen ({@link #dormantNow}). */
    public static long LEFT_DEEP_DARK;

    /** Whether any player (a spectator too: one flying round to look sees it move) is within {@code range}. */
    private boolean playerWithin(double range) {
        for (Player p : level().players()) if (p.distanceToSqr(this) < range * range) return true;
        return false;
    }

    /**
     * The point under its head goes on its trail (footHere), and the body's sections move along it. Landed after a fall
     * further than {@link #AIR_REACH} (it fell, or dropped from the ceiling), its body is laid afresh behind it on the
     * rock it landed on rather than left hanging along the way it fell. Its head thrown back (against the way it faces,
     * which it never crawls), its body goes back with it as it lies (pushBody), never folded back over itself. Each side
     * does this for itself: the client from where its box is and the way out the server sends.
     */
    private void followHead() {
        boolean client = level().isClientSide;
        boolean held = client ? surface() != null : !falling;
        if (!trail.laid()) {
            layTrail(null);
            // first seen: its head starts in the pose it lies in, not rolling into it from upright
            if (client) poseHead(clientForward, footUp);
            return;
        }
        if (held && airRun > AIR_REACH) {
            footHere(true);
            Vec3 back = landingBack(footUp);
            airRun = 0.0;
            layTrail(back);
            return;
        }
        Vec3 was = foot;
        Vec3 f = footHere(held);
        Vec3 fwd = client ? syncedForward() : forward;
        if (held && was != null && f.subtract(was).dot(fwd) < -BACKED) pushBody();
        trail.record(f.x, f.y, f.z, footUp.x, footUp.y, footUp.z);
        if (held) airRun = 0.0;
        else airRun += Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
    }

    /** Its head gone back further than this (blocks, against the way it faces) in a tick: thrown back (see pushBody). */
    static final double BACKED = 0.05;

    /**
     * The point under its head this tick, where its trail goes next, and (in {@link #footUp}) the rock's way out there.
     * On the server its crawl's (GiantCrawl#foot); on the client, or before its crawl is set down, found the same way
     * from where its box is and the way out the server sends (GiantCrawl#footAt, the client's own crawl only placed
     * for it); falling, or with no rock in reach, the middle of its head less its ride.
     */
    private Vec3 footHere(boolean held) {
        boolean client = level().isClientSide;
        Vec3 f = null, n = null;
        if (held) {
            if (!client && crawlSet) {
                if (crawl.foot(rock(), footV, footN)) {
                    f = new Vec3(footV.x, footV.y, footV.z);
                    n = new Vec3(footN.x, footN.y, footN.z);
                }
            } else {
                Vec3 u = syncedUp(), c = headAt(u);
                if (crawl.footAt(rock(), c.x, c.y, c.z, u.x, u.y, u.z, footV, footN)) {
                    f = new Vec3(footV.x, footV.y, footV.z);
                    n = new Vec3(footN.x, footN.y, footN.z);
                }
            }
        }
        if (f == null) {
            Vec3 u = client ? syncedUp() : up();
            Vec3 c = !client && crawlSet ? new Vec3(crawl.pos.x, crawl.pos.y, crawl.pos.z) : headAt(u);
            f = c.subtract(u.scale(RIDE));
            n = u;
        }
        if (n.lengthSqr() < 1.0E-6) n = new Vec3(0, 1, 0);
        foot = f;
        footUp = n.normalize();
        return f;
    }

    /**
     * Its body comes after its head, once a tick, and its sections with it: after the client has turned its drawn head
     * (the neck comes round after the way that points).
     */
    private void moveBody() {
        if (!trail.laid()) return;
        Vec3 fwd = level().isClientSide ? clientForward : forward;
        spine.follow(trail, fwd.x, fwd.y, fwd.z);
        placeSections();
        if (trace > 0 && !level().isClientSide) {
            trace--;
            // and what went into the trail and the body this tick, so that a replay of the log lays them as here
            Vec3 f = foot == null ? Vec3.ZERO : foot;
            ExplorationRemix.LOGGER.info(String.format(Locale.ROOT, "[skein trace] %d %s, %s on %s, foot %.2f %.2f %.2f, step %.3f, %s | rec %.4f %.4f %.4f up %.4f %.4f %.4f fwd %.4f %.4f %.4f%s",
                    tickCount, STATE_NAMES[state()], gait.describe(), surface() == null ? "nothing" : surface().getName(), foot == null ? 0.0 : foot.x,
                    foot == null ? 0.0 : foot.y, foot == null ? 0.0 : foot.z, trail.lastStep(), spine.moves(),
                    f.x, f.y, f.z, footUp.x, footUp.y, footUp.z, fwd.x, fwd.y, fwd.z,
                    laidAt == tickCount ? String.format(Locale.ROOT, " laid back %.4f %.4f %.4f", laidBack.x, laidBack.y, laidBack.z) : ""));
        } else if (CLIENT_TRACE && level().isClientSide) {
            ExplorationRemix.LOGGER.info(String.format(Locale.ROOT, "[skein client trace] %d id %d on %s, foot %.2f %.2f %.2f, step %.3f, %s",
                    tickCount, getId(), surface() == null ? "nothing" : surface().getName(), foot == null ? 0.0 : foot.x,
                    foot == null ? 0.0 : foot.y, foot == null ? 0.0 : foot.z, trail.lastStep(), spine.moves()));
        }
    }

    /** For testing only: with ER_SKEIN_TRACE set, the client logs how each Skein's body moves each tick, as the server does for /depths skein trace. */
    private static final boolean CLIENT_TRACE = System.getenv("ER_SKEIN_TRACE") != null;

    /** For /depths skein trace: logs how its body moves each tick for the next {@code ticks}. */
    public void trace(int ticks) { trace = Math.max(0, ticks); }

    // ------------------------------------------------------------------------------------------------ client

    private void clientTick() {
        runO = run; legPhaseO = legPhase; swayO = sway; shudderO = shudder; rearO = rear; jawO = jaw; glowO = glow; rippleO = ripple;
        windupO = windup; writheO = writhe; lashO = lash; watchO = watch; gripO = grip;
        byte s = state();
        windupTicks = s == REAR ? windupTicks + 1 : 0;
        windup = windupTicks == 0 ? Math.max(0.0F, windup - 0.34F) : Math.min(1.0F, windupTicks / (float) REAR_TICKS);
        System.arraycopy(feelerYaw, 0, feelerYawO, 0, 2);
        System.arraycopy(feelerPitch, 0, feelerPitchO, 0, 2);
        headOrientO.set(headOrient);
        Vec3 wasForward = clientForward;
        orientHead();
        double moved = trail.lastStep();
        // its legs step as it snaps round where it stands, too (its front legs swing round with its head)
        double turned = Math.acos(Mth.clamp(wasForward.dot(clientForward), -1.0, 1.0));
        boolean running = moved > 0.04 || turned > 0.06;
        // the legs start and stop at once
        run += ((running ? 1.0F : 0.0F) - run) * (running ? 0.7F : 0.5F);
        legPhase += (float) ((moved + Math.min(0.35, turned * TURN_STEP)) * STRIDE_RATE);
        sway += (float) (moved * 2.6);
        // stopped dead: a shudder runs through it
        if (movedO > 0.07 && moved < 0.02) shudder = 1.0F;
        else shudder *= 0.72F;
        // coiled to strike: a tremble through it that grows to the strike
        if (windupTicks > 0) shudder = Math.max(shudder, 0.25F + 0.5F * windup * windup);
        movedO = moved;
        float rearT = s == REAR ? 1.0F : s == LUNGE ? 0.55F : s == DROP ? 0.8F : 0.0F;
        rear += (rearT - rear) * (rearT > rear ? 0.6F : 0.25F);
        // thrown back, it writhes, its jaws working
        boolean writhing = (entityData.get(DATA_FLAGS) & WRITHE) != 0;
        writhe += ((writhing ? 1.0F : 0.0F) - writhe) * (writhing ? 0.5F : 0.12F);
        float jawT = switch (s) {
            case REAR -> 1.0F;
            case LUNGE, DROP -> 0.8F;
            case EAT -> 0.35F + 0.35F * Mth.sin(tickCount * 1.4F);
            case CIRCLE -> 0.3F;
            default -> 0.05F;
        };
        if (writhing) jawT = 0.35F + 0.3F * Mth.sin(tickCount * 1.9F);
        jaw += (jawT - jaw) * 0.5F;
        // its tail's lash, from the first tick of it: the side it whips to as the server sent it
        if (s == LASH) {
            if (lashTicks == 0) lashSide = (entityData.get(DATA_FLAGS) & LASH_RIGHT) != 0 ? 1.0F : -1.0F;
            lashTicks++;
            lash = Math.min(1.0F, lashTicks / (float) LASH_TICKS);
        } else {
            // (a lash ends with its tail straight again: none of it drawn between)
            lashTicks = 0;
            lash = lashO = 0.0F;
        }
        // watching: lying still, its head lifted and turned to the player it watches
        Entity w = s == STILL ? level().getEntity(entityData.get(DATA_WATCH)) : null;
        if (w != null) watchAt = w.getEyePosition();
        watch += ((w != null ? 1.0F : 0.0F) - watch) * (w != null ? 0.18F : 0.3F);
        if (watch < 1.0E-3) watch = 0.0F;
        // on a wall or the ceiling it holds on harder: its legs spread and pressed to the rock
        Vec3 u = syncedUp();
        float gripT = surface() == null ? 0.0F : (float) Mth.clamp(1.0 - u.y, 0.0, 1.0);
        grip += (gripT - grip) * 0.2F;
        float glowT = isDeadOrDying() ? 0.0F : running || s == REAR || s == LUNGE || s == BOLT || s == DROP || s == LASH ? 1.0F : 0.35F;
        glow += (glowT - glow) * (glowT > glow ? 0.3F : 0.05F);
        feelers(running);
        ripples(running);
    }

    /** Its legs' phase goes on this much (radians) a block it runs: each leg's foot planted while it sweeps back (see SkeinRenderer). */
    public static final double STRIDE_RATE = 9.0;
    /** Snapping round where it stands, its legs step as if it ran this far a radian it turns. */
    static final double TURN_STEP = 0.8;

    /** The feelers twitch in small fast jerks: a new aim every few ticks, reached almost at once. */
    private void feelers(boolean running) {
        for (int i = 0; i < 2; i++) {
            if (--feelerTimer[i] <= 0) {
                feelerTimer[i] = 2 + random.nextInt(running ? 4 : 10);
                // swept back while it runs; still, they sweep about and flick
                feelerYawT[i] = running ? 0.45F + (random.nextFloat() - 0.5F) * 0.2F : (random.nextFloat() - 0.5F) * 0.9F;
                feelerPitchT[i] = running ? 0.15F : (random.nextFloat() - 0.5F) * 0.7F;
            }
            feelerYaw[i] += (feelerYawT[i] - feelerYaw[i]) * 0.65F;
            feelerPitch[i] += (feelerPitchT[i] - feelerPitch[i]) * 0.65F;
        }
    }

    /** Now and then, lying still, a twitch runs down a few of its legs. */
    private void ripples(boolean running) {
        if (ripple >= 0) {
            ripple += 1.0F;
            if (ripple > PLATES + 1 || running) ripple = rippleO = -1;
        } else if (!running && run < 0.1F && !isDeadOrDying() && random.nextInt(80) == 0) {
            ripple = rippleO = random.nextInt(PLATES / 2);
        }
    }

    /** Its head's turn: belly to its rock, pointing the way the server says, easing quickly from one to the next. */
    private void orientHead() {
        Vec3 upT = syncedUp();
        if (clientUp.dot(upT) < -0.99) clientUp = clientUp.add(clientForward.cross(clientUp).scale(0.3));
        clientUp = clientUp.lerp(upT, 0.4);
        if (clientUp.lengthSqr() < 1.0E-4) clientUp = upT;
        clientUp = clientUp.normalize();
        Vector3f sf = entityData.get(DATA_FORWARD);
        Vec3 want = new Vec3(sf.x, sf.y, sf.z);
        if (clientForward.dot(want) < -0.99) clientForward = clientForward.add(clientUp.cross(clientForward).scale(0.3));
        // its head snaps round in a tick or two, not a smooth turn
        clientForward = clientForward.lerp(want, HEAD_SNAP);
        Vec3 f = clientForward.subtract(clientUp.scale(clientForward.dot(clientUp)));
        if (f.lengthSqr() < 1.0E-4) f = Math.abs(clientUp.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
        clientForward = f.normalize();
        headOrient.set(basis(clientForward, clientUp));
        if (tickCount < 2) headOrientO.set(headOrient);
    }

    /**
     * Puts its head straight into its pose, belly to {@code up}, pointing along {@code fwd} as it lies along that rock:
     * as the client first sees it, so that one on a wall or the ceiling does not roll into its pose from upright.
     */
    private void poseHead(Vec3 fwd, Vec3 up) {
        Vec3 u = up.normalize();
        Vec3 f = fwd.subtract(u.scale(fwd.dot(u)));
        if (u.lengthSqr() < 0.5 || f.lengthSqr() < 1.0E-4) return;
        clientUp = u;
        clientForward = f.normalize();
        headOrient.set(basis(clientForward, clientUp));
        headOrientO.set(headOrient);
    }

    /** The rotation that turns a model's back up along {@code up} and its head along {@code fwd}. */
    public static Quaternionf basis(Vec3 fwd, Vec3 up) {
        // JOML takes the columns: the model's x (right), y (back) and z (tail) in the world
        Vec3 right = fwd.cross(up).normalize();
        Vec3 uu = up.subtract(fwd.scale(up.dot(fwd))).normalize();
        Matrix3f m = new Matrix3f(
                (float) right.x, (float) right.y, (float) right.z,
                (float) uu.x, (float) uu.y, (float) uu.z,
                (float) -fwd.x, (float) -fwd.y, (float) -fwd.z);
        return new Quaternionf().setFromNormalized(m);
    }

    public float run(float pt) { return Mth.lerp(pt, runO, run); }
    public float legPhase(float pt) { return Mth.lerp(pt, legPhaseO, legPhase); }
    public float sway(float pt) { return Mth.lerp(pt, swayO, sway); }
    public float shudder(float pt) { return Mth.lerp(pt, shudderO, shudder); }
    public float windup(float pt) { return Mth.lerp(pt, windupO, windup); }
    public float rear(float pt) { return Mth.lerp(pt, rearO, rear); }
    public float jaw(float pt) { return Mth.lerp(pt, jawO, jaw); }
    public float glow(float pt) { return Mth.lerp(pt, glowO, glow); }
    public float writhe(float pt) { return Mth.lerp(pt, writheO, writhe); }
    public float lash(float pt) { return Mth.lerp(pt, lashO, lash); }
    public float grip(float pt) { return Mth.lerp(pt, gripO, grip); }
    public float ripple(float pt) { return ripple < 0 ? -1 : rippleO < 0 ? ripple : Mth.lerp(pt, rippleO, ripple); }
    public float feelerYaw(int i, float pt) { return Mth.lerp(pt, feelerYawO[i], feelerYaw[i]); }
    public float feelerPitch(int i, float pt) { return Mth.lerp(pt, feelerPitchO[i], feelerPitch[i]); }

    // ------------------------------------------------------------------------------------------------ the sections

    /**
     * One section of the Skein's long body: a box on its trail that can be hit (and is hit by arrows and blades like
     * any entity), handing the damage to the Skein. Never saved, never sent: the Skein makes its own on each side and
     * places them by its trail (which is saved and sent).
     */
    public static final class Section extends PartEntity<SkeinEntity> {
        public final int index;
        private final EntityDimensions size;

        Section(SkeinEntity parent, int index, float width, float height) {
            super(parent);
            this.index = index;
            this.size = EntityDimensions.scalable(width, height);
            refreshDimensions();
        }

        @Override protected void defineSynchedData() { }
        @Override protected void readAdditionalSaveData(CompoundTag tag) { }
        @Override protected void addAdditionalSaveData(CompoundTag tag) { }
        /** Hit like any entity while the Skein lives (not once it lies dying). */
        @Override public boolean isPickable() { return getParent().isAlive(); }
        @Override public boolean shouldBeSaved() { return false; }
        @Override public EntityDimensions getDimensions(Pose pose) { return size; }
        @Override public boolean is(Entity e) { return this == e || getParent() == e; }
        @Nullable @Override public ItemStack getPickResult() { return getParent().getPickResult(); }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return !isInvulnerableTo(source) && getParent().hurtFromSection(this, source, amount);
        }
    }
}
