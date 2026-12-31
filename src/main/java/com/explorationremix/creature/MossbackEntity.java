package com.explorationremix.creature;

import com.explorationremix.plating.Grudge;
import com.explorationremix.plating.Plating;
import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.Jaws;
import com.explorationremix.combat.WindUp;
import com.explorationremix.combat.swing.Swordplay;
import com.explorationremix.rune.effect.RuneFx;
import com.explorationremix.creature.climb.ClimbMoveControl;
import com.explorationremix.creature.climb.ClimbNavigation;
import com.explorationremix.creature.climb.CaveRoute;
import com.explorationremix.creature.climb.ClimbNodeEvaluator;
import com.explorationremix.creature.body.LevelTerrain;
import com.explorationremix.creature.body.MossbackBody;
import com.explorationremix.creature.body.MossbackRig;
import com.explorationremix.creature.body.Steps;
import com.explorationremix.creature.body.TerrainPatch;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.registry.ERTags;
import com.explorationremix.world.MadeLand;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * The Mossback: the Upper Caves' lizard. A heavy, territorial ambush hunter that walks floors, walls and ceilings,
 * with moss and ferns on its back. It mostly roams its patch of a plant cave and sometimes settles still among the
 * plants to wait; still, it is dim and blends in, and its green markings light up as soon as it moves again.
 *
 * <p>It sees what is in front of it and to its sides, not behind, and notices what comes close whichever way it faces;
 * a sneaking player it notices only half as far off, and not by coming close (0.26.8). It rushes a chase's first
 * seconds faster than a sprinting player and then runs just under a sprint (0.26.8; before, it chased slower than a
 * sprint all the way), gives up about twenty seconds after losing sight of you, and searches where it last saw you
 * first. Close in, it rears up for half a second
 * (trembling, a glint in its eyes, an intake swelling to a growl: 0.12.0), its throat open: a hit from in front then
 * does far more, and spoils the lunge unless it was a light sword swing; a strong attack stops it whichever way it
 * comes. Then it lunges, or drops from its wall or ceiling, and clamps on to shake its catch,
 * hurting it every second until the catch hits it hard enough or it lets go. A raised shield turns the lunge aside
 * but is knocked out of use for a while. In its jaws a player can't block or make a heavy attack until it lets go
 * (2026-12-02, {@link Jaws}): only light swings, and they still loosen its grip. It also hunts cave animals when
 * hungry, and fights other Mossbacks that cross its patch.
 *
 * <p>Mossbacks live in families at the dens on the den gates' landings ({@link MossbackDen}). The guard never goes
 * far from its den: it roams and lies in wait round it and chases no further than a short leash. Each roamer has a
 * hunting ground of its own out in the Upper Caves (0.38.4, {@link MossbackGrounds}; Taran: "give them each a hunting
 * ground so they stay spread out"): it lives there, roaming and lying in wait by turns, mostly low down, and never
 * chooses to walk into the Root Vaults. It takes any cave animal it sees and carries the catch home in its jaws, at a
 * pace a walking player can follow, minding nobody unless it is hurt or someone comes right up in front of it; it eats
 * it at the den, rests, and walks back out to its ground. It drops crumbs of the way as it goes ({@link Breadcrumbs})
 * and goes home along them; one with no trail yet goes by its den's doors (the gate's ramp, and the den's link to the
 * rifts). A roamer from before 0.38.4 with no ground goes out on forays instead, as they all did, and comes home after
 * a while with a catch or without. Den-mates never fight each other; other families' lizards are rivals.
 *
 * <p>Lying still in the plants it can snap a Cave Bat out of a colony's stream flying past (0.25.7, Taran's card: "now
 * and then, from ambush"; the colony decides it, {@link BatColony}): its jaws shoot open and shut on the bat, and a
 * roamer carries it home in its jaws as any catch; a guard or a stray eats it where it lies.
 */
public class MossbackEntity extends Monster implements ClimbMoveControl.Climber, WindUp {
    // ------------------------------------------------------------------------------------------------ tuning
    public static final double HEALTH = 80.0, ARMOR = 4.0, SPEED = 0.2;
    /**
     * Its paces, as speed modifiers on {@link #SPEED} (blocks a tick on a floor; 85% of it on walls and ceilings, 80%
     * swimming). 0.26.8 (Taran: faster, "they just seem like not really a threat"): it roams a brisker walk, 2.6 blocks
     * a second (was 2, a player walks 4.3), searches at 3.8 (was 3.4), and hunts with a rush: for the first
     * {@link #BURST_TICKS} of a chase 6.4 blocks a second, faster than a player's sprint (5.6), then 5.4, just under it
     * (it chased at 4.8 before). It rushes again only {@link #BURST_REST} after its last rush ended: it tires.
     */
    public static final double ROAM_SPEED = 0.65, SEARCH_SPEED = 0.95, CHASE_SPEED = 1.35, BURST_SPEED = 1.6;
    public static final int BURST_TICKS = 60, BURST_REST = 200;
    /** Heading home with a catch (2.6 blocks a second on a floor), or without one: a walking player keeps up. */
    static final double CARRY_SPEED = 0.65, HOME_SPEED = 0.6;
    static final int TERRITORY = 24, LEASH = 64;
    /** A guard keeps within this of its den, and chases no further from it than the leash. */
    static final int GUARD_RANGE = 14, GUARD_LEASH = 32;
    /** A foray: legs this long, leading away from the den until this far out, then wandering; home after this long. */
    static final int LEG_MIN = 16, LEG_MAX = 24, FORAY_TICKS = 20 * 60 * 10;
    static final double FORAY_OUT = 120.0;
    /** This near its den, the way home is a straight path to it rather than the crumbs. */
    static final double DIRECT_HOME = 32.0;
    /**
     * In its hunting ground it roams and lies in wait by turns: one stop in three is a wait in the plants, of 20 to 60
     * seconds (0.38.4, the card's first pick); its walks there are this long.
     */
    static final float GROUND_WAITS = 1.0F / 3.0F;
    static final int GROUND_WAIT_MIN = 400, GROUND_WAIT_MAX = 1200, GROUND_LEG_MIN = 8, GROUND_LEG_MAX = 22;
    /** Heading home by a door of its den: once this near the door's line, it follows the line in. */
    static final double DOOR_NEAR = 10.0;
    /**
     * Working out a way through the caves ({@link CaveRoute}): the boxes one Mossback looks at in a tick, and all of them
     * together in a tick; the least spacing of the crumbs it walks by along a way worked out.
     */
    static final int ROUTE_NODES = 300, ROUTE_NODES_ALL = 900;
    static final double ROUTE_SPACING = 8.0;
    /**
     * Ways home it works out on one walk home: where it cannot see all the way (chunks not loaded, the cave going on past
     * where it may look), it walks as far towards home as it can see and works it out again from there, this many times
     * in all; and how much nearer home that must bring it to be worth it (blocks).
     */
    static final int ROUTE_TRIES = 3;
    static final double ROUTE_GAIN = 16.0;
    private static long routeBudgetTick = Long.MIN_VALUE;
    private static int routeBudgetLeft;
    /** For /depths mossback grounds: ways worked out since the game started, found and not, and the boxes looked at. */
    public static final java.util.concurrent.atomic.AtomicLong ROUTES_FOUND = new java.util.concurrent.atomic.AtomicLong(),
            ROUTES_NONE = new java.util.concurrent.atomic.AtomicLong(), ROUTE_BOXES = new java.util.concurrent.atomic.AtomicLong();
    /** Within this of its den it counts as home: stuck {@link #HOME_NEAR_TICKS} on the way home, or eating its catch. */
    static final double HOME_NEAR = 8.0;
    static final int HOME_NEAR_TICKS = 300;
    /** How far and how long it may touch nothing (rounding an edge) before it falls. */
    static final double AIR_REACH = 1.5;
    static final int AIR_GRACE = 40;
    /** A den's lizards never choose a spot more than this far under the den's own height (the gate's passage). */
    static final int BELOW_DEN = 3;
    /** This long (five minutes) on the way home without reaching a crumb or getting nearer the den: it is lost. */
    static final int LOST_TICKS = 6000;
    /** Carrying, it turns only on a player this close in front of it (or on what hurts it). */
    static final double CARRY_NOTICE = 5.0;
    static final int MEAL_TICKS = 240;
    /**
     * Its senses (0.26.8; before, it saw only 65 degrees either side of the way it looked and noticed nothing behind it
     * short of a touch). It sees {@link #SIGHT} blocks ahead and to its sides, up to {@link #SIGHT_SIDE} degrees off
     * the way it looks, so it is blind only in the wedge behind it; it notices anything within {@link #NEAR} blocks
     * whichever way it faces (never through rock), and what touches it ({@link #TOUCH}) even round a corner. A sneaking
     * player it notices only within {@link #SIGHT_SNEAK} and never by its near sense; once it chases you, it keeps
     * track of you at its full sight, sneaking or not. Something invisible it notices only within {@link #INVISIBLE}.
     */
    public static final double SIGHT = 24.0, SIGHT_SIDE = 100.0, NEAR = 6.0, TOUCH = 1.8, SIGHT_SNEAK = 12.0, INVISIBLE = 6.0;
    static final double SIGHT_COS = Math.cos(Math.toRadians(SIGHT_SIDE));
    /** Carrying its catch home it turns only on a player right up in front of it: this far either side of its look. */
    static final double CARRY_COS = Math.cos(Math.toRadians(65));
    static final int GIVE_UP_TICKS = 400, SEARCH_AFTER_TICKS = 80;
    static final double LUNGE_RANGE = 3.4;
    /**
     * Its bite as it clamps on, and each shake of a player it holds (one a second, at most three in a hold): half again
     * as hard since 0.26.8 (was 5 and 2.5), as the tougher vanilla mobs were made, so a full hold costs about nine
     * hearts unarmoured (about five in iron) before regeneration.
     */
    static final float BITE = 7.5F, SHAKE_PLAYER = 3.75F, SHAKE_PREY = 4.0F, RIVAL_BITE = 6.0F;
    static final float BREAK_FREE = 8.0F, THROAT_MULTIPLIER = 2.5F;
    /**
     * The rear before every strike (0.12.0, Taran's pick: half a second, the same from the plants or from a wall): seen
     * (it rears, its throat swells, its jaw opens, it trembles, its eyes glint) and heard (an intake swelling to a
     * growl), so the strike can be timed. A strong attack landing in it stops the strike and stuns it (WindUp).
     */
    static final int REAR_TICKS = 10, LUNGE_TICKS = 10, MAX_HOLD = 80;
    /**
     * The snap at a bat flying past (0.25.7): its jaws close on it this many ticks in (the bat pulled in meanwhile, on the
     * clients), it shakes it for {@link #SNAP_SHAKE} ticks, and it holds still with it, its head up, until
     * {@link #SNAP_TICKS} before it goes on. It snaps at a bat within {@link #SNAP_REACH} of its jaws, not behind it (up
     * to {@link #SNAP_SIDE} degrees off the way it looks), once at most for each pass of a colony ({@link #SNAP_AGAIN}
     * ticks).
     */
    public static final int SNAP_BITE = 3, SNAP_SHAKE = 12, SNAP_TICKS = 50, SNAP_AGAIN = 200;
    /** Holding its catch up after the snap, it rears this far (0 to 1; under the 0.45 that lifts its front feet). */
    static final float SNAP_HOLD_REAR = 0.4F;
    public static final double SNAP_REACH = 3.0, SNAP_SIDE = 110.0;
    static final double SNAP_COS = Math.cos(Math.toRadians(SNAP_SIDE));
    /** What it carries home after a snap: vanilla's bat (the colonies are vanilla's bats, and drawn as one in its jaws). */
    public static final String BAT = "minecraft:bat";

    public static final TagKey<EntityType<?>> PREY = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(ExplorationRemix.MOD_ID, "mossback_prey"));
    /**
     * What it leaves be, whatever happens (0.38.8, Taran: "Have mossbacks ignore axolotls and creepers"): never prey, and
     * not fought when it hurts the lizard either (a creeper's blast going off by it, an axolotl's bite).
     */
    public static final TagKey<EntityType<?>> IGNORES = TagKey.create(Registries.ENTITY_TYPE, new ResourceLocation(ExplorationRemix.MOD_ID, "mossback_ignores"));
    private static final UUID HELD_SLOW = UUID.fromString("7d3c6b1e-2f4a-4c55-9a1b-6a0d7b1c9e21");

    // ------------------------------------------------------------------------------------------------ state
    public static final byte ROAM = 0, WAIT = 1, ALERT = 2, CHASE = 3, REAR = 4, LUNGE = 5, GRAB = 6, RECOIL = 7, SEARCH = 8,
            EAT = 9, DROP = 10, CARRY = 11, HOME = 12, SNAP = 13;
    /** The state names, by id, for /depths mossback (MossbackCommands keeps its list in step with this one). */
    public static final String[] STATE_NAMES = {"roam", "wait", "alert", "chase", "rear", "lunge", "grab", "recoil", "search", "eat",
            "drop", "carry", "home", "snap"};
    private static final EntityDataAccessor<Byte> DATA_STATE = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.BYTE);
    /** The side its rock is on (a Direction's 3D value), or -1 while it falls or swims. */
    private static final EntityDataAccessor<Byte> DATA_SURFACE = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Byte> DATA_VARIANT = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_HELD = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.INT);
    /** The way its head points along a wall or ceiling (the server's {@code forward}), for drawing it there. */
    private static final EntityDataAccessor<Vector3f> DATA_FORWARD = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.VECTOR3);
    /** The kind of animal it carries home in its jaws (an entity type id), empty when it carries nothing. */
    private static final EntityDataAccessor<String> DATA_CARRY = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.STRING);
    /** It lies crouched in wait: settled still in the plants (WAIT, there), so the clients draw it pressed low. */
    private static final EntityDataAccessor<Boolean> DATA_CROUCH = SynchedEntityData.defineId(MossbackEntity.class, EntityDataSerializers.BOOLEAN);

    public static final byte MOSS = 0, FROST = 1;
    /** A roamer's trip: at home (resting between forays), out on a foray, or on its way back. */
    static final byte AT_HOME = 0, OUT = 1, RETURN = 2;

    @Nullable private BlockPos den;
    @Nullable private BlockPos home;
    private int stateTicks, stateLength;
    private boolean ambushing;               // WAIT: settled in the plants (false while it walks there)
    @Nullable private BlockPos waitSpot;
    private int pauseTicks;
    @Nullable private Vec3 lastSeen;
    private long lastSeenTime, chaseStart;
    private long burstUntil = Long.MIN_VALUE / 2;   // the game time its rush (at the start of a chase) ends
    private int hunger = 1200;
    private float grabDamage;
    @Nullable private LivingEntity heldRef;  // the catch itself, so it can be let go even after it left this level
    private boolean waitPathSent;
    private int unreachable;                 // CHASE: paths in a row that could not reach the quarry
    private Vec3 lungeDir = Vec3.ZERO;
    private int detachTicks;
    private int legFails;                    // foray legs in a row that got it nowhere
    @Nullable private Vec3 legFrom;          // where the last foray leg began
    private int airTicks;                    // ticks in a row touching no rock and no water
    private double airDist;                  // how far it has gone in that time
    @Nullable private BlockPos kinDen;       // a stray's old den: it and that den's family leave each other be
    private Vec3 forward = new Vec3(0, 0, 1);
    private long ignoreRivalsUntil;
    private boolean throatHit;
    /** The rear under way ends in a drop from its wall or ceiling, not a lunge. */
    private boolean rearToDrop;
    private boolean frozen;                  // /depths mossback freeze: holds still where it is, in the state it is in
    private long traceUntil;                 // /depths mossback trace: logs what it does every few ticks until then
    @Nullable private MossbackWatch watch;   // /depths mossback watch: how it gets on, logged
    private int snapTriedOn = -1;            // the colony it last had a try at as it flew past, and when
    private long snapTriedAt = Long.MIN_VALUE / 2;

    // its family's den (see MossbackDen and DenRegistry; the den's record says which role it has)
    @Nullable private DenRegistry.Role role;
    private byte trip = AT_HOME;
    private int forayTicks, restTicks;       // ticks out on this foray (only while it ticks); ticks of rest left at home
    private boolean calledHome;              // its guard is gone: home, where the first back becomes the guard
    private final Breadcrumbs crumbs = new Breadcrumbs();
    private double legHeading;
    @Nullable private BlockPos chaseFrom;    // a roamer's leash runs from where its chase began
    // its hunting ground (0.38.4, MossbackGrounds): which it is and where it lives (its middle, at its height); whether
    // it has got there on this trip out; and the trails between the ground and the den: the way it is walking home,
    // from where it set off, and the way it last came home, which it walks back out (its ground's end first)
    private long ground;
    @Nullable private BlockPos groundAt;
    private boolean inGround;
    private final Breadcrumbs homeTrail = new Breadcrumbs();
    private final Breadcrumbs way = new Breadcrumbs();
    @Nullable private BlockPos wayGoal;      // the crumb of its way out it walks to, and walks that missed it
    private int wayFails;
    private double travelBest = Double.MAX_VALUE;   // walking to its ground: the nearest it has got, and walks since
    private int travelStall;
    // its way out ended short of its ground (the caves from its den do not reach it): where, as it hunts round there;
    // and where it stood when it was nearest its ground on this walk out
    @Nullable private BlockPos strandAt, travelBestAt;
    // set down in its ground before its den was made: its den is its gate's landing until it learns where the den is
    private boolean denGuessed;
    private long gate = -1;                  // its family's den gate (Terrain.denKey), worked out when first asked
    // heading home by one of its den's doors: across the caves to the door's line first; which door it tries
    private boolean approach;
    private int doorTry;
    // a way it is working out through the caves (CaveRoute, 0.38.4): home with no trail of its own, or out to its
    // ground with no way out; which of the two; and whether it has worked one out on this walk home already. Not saved:
    // after a reload it works it out again.
    @Nullable private CaveRoute route;
    private boolean routeOut;
    private int routeTries;                  // ways home worked out on this walk home (one, or a few as far as it can see)
    // whether it has looked to see that its cave is more than a sealed pocket (once each time it is loaded), and found
    // it is one: it then leaves, unseen, and its den brings out another for its ground
    private boolean roomChecked, sealed;
    // heading home: the leg's goal, when it began, and how the walk is going
    @Nullable private BlockPos legGoal;
    private int legStart, crumbFails, denFails, homeStall;
    private double homeBest = Double.MAX_VALUE;
    // ticks since the walk home last got anywhere (a crumb reached, or the den a few blocks nearer than at the last
    // crumb reached), and that distance
    private int homeLost;
    private double lostBest = Double.MAX_VALUE;

    // client-side animation state (see MossbackModel and MossbackRenderer)
    public float glow, glowO, jaw, jawO, rear, rearO, frill, frillO;
    /** Client: how far through its rear it is (0 to 1), for the tremble and the eyes' blaze, and ticks into it. */
    public float windup, windupO;
    private int windupTicks;
    /** Client: ticks into a snap at a bat flying past. */
    private int snapTicks;
    /**
     * Client: how far it has crouched (0 to 1; the body eases it at both ends). Lying in wait (0.37.4, Taran's ask) it
     * sinks onto the rock over about a second ({@link #CROUCH_SINK} a tick); it springs up to strike, hiss or run at what
     * hurt it in a few ticks ({@link #CROUCH_SPRING}), and gets up more slowly to move on ({@link #CROUCH_RISE}).
     */
    public float crouch, crouchO;
    static final float CROUCH_SINK = 0.05F, CROUCH_SPRING = 0.34F, CROUCH_RISE = 0.1F;
    /** Client: whether it has ticked here yet (one first seen lying in wait is already down: it does not sink in sight). */
    private boolean crouchKnown;
    // client: the way it heads and the way out of its rock, eased; the way it heads now (its head leads with it)
    private Vec3 clientForward = new Vec3(0, 0, 1);
    private Vec3 clientUp = new Vec3(0, 1, 0);
    private Vec3 clientLead = new Vec3(0, 0, 1);
    private boolean oriented;
    /**
     * Client: its body as it lies on the rock, its feet on the blocks under them (creature.body, 0.15.0). It is kept
     * while it is drawn (and {@link #BODY_KEEP} ticks after) or while a player is near enough to hear its feet, and
     * laid out afresh when it is wanted again.
     */
    @Nullable private MossbackBody body;
    @Nullable private MossbackBody.Drive bodyDrive;
    @Nullable private TerrainPatch bodyRock;
    @Nullable private LevelTerrain bodyTerrain;
    @Nullable private int[] bodyBounds;
    private int drawnAt = Integer.MIN_VALUE / 2;
    /** Client: ticks its box has touched no rock in a row; the body lets go of the rock after more than BODY_AIR_GRACE. */
    private int bodyAir;
    /**
     * Client: its box is off its floor at a step (see {@link Steps}): rising up a riser the game has it cling to like a
     * wall, or coming down off one. Its body walks the step on its feet instead of rearing up against it.
     */
    private boolean atStep;
    /** Client: a box touching nothing that drops more than this in a tick (blocks) is falling, not at a step. */
    static final double STEP_FALL = 0.25;
    static final int BODY_AIR_GRACE = 2;
    static final int BODY_KEEP = 60;
    static final double BODY_HEAR = 20.0;

    public MossbackEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.moveControl = new ClimbMoveControl(this);
        this.xpReward = 40;
        setMaxUpStep(1.0F);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.ARMOR, ARMOR)
                .add(Attributes.MOVEMENT_SPEED, SPEED)
                .add(Attributes.ATTACK_DAMAGE, BITE)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.75)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_STATE, ROAM);
        entityData.define(DATA_SURFACE, (byte) Direction.DOWN.get3DDataValue());
        entityData.define(DATA_VARIANT, MOSS);
        entityData.define(DATA_HELD, -1);
        entityData.define(DATA_FORWARD, new Vector3f(0, 0, 1));
        entityData.define(DATA_CARRY, "");
        entityData.define(DATA_CROUCH, false);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new ClimbNavigation(this, level);
    }

    @Override
    protected void registerGoals() {
        // the Mossback's mind is its own state machine (customServerAiStep), not goals
    }

    public byte state() { return entityData.get(DATA_STATE); }
    public byte variant() { return entityData.get(DATA_VARIANT); }
    public void setVariant(byte v) { entityData.set(DATA_VARIANT, v); }
    @Nullable public Direction surface() {
        byte b = entityData.get(DATA_SURFACE);
        return b < 0 ? null : Direction.from3DDataValue(b);
    }
    @Nullable public Entity held() {
        int id = entityData.get(DATA_HELD);
        return id < 0 ? null : level().getEntity(id);
    }
    public int heldId() { return entityData.get(DATA_HELD); }
    /** Whether it holds {@code e} in its jaws now (both sides: its state and its catch are synched). */
    public boolean holds(Entity e) { return state() == GRAB && heldId() == e.getId(); }
    /** The entity type id of what it carries home in its jaws, or "" when it carries nothing. */
    public String carried() { return entityData.get(DATA_CARRY); }
    /** Whether it lies crouched in wait (both sides: synched). */
    public boolean crouched() { return entityData.get(DATA_CROUCH); }
    public boolean carrying() { return !carried().isEmpty(); }
    private void setCarried(String id) { entityData.set(DATA_CARRY, id); }
    @Nullable public BlockPos den() { return den; }
    /** A den's lizards all take the den as home, so den-mates are never rivals. */
    public void setDen(@Nullable BlockPos pos) {
        if (pos == null && den != null) { kinDen = den; familyGate(); }   // its den is gone: its old family are still kin
        this.den = pos;
        denGuessed = false;
        if (pos != null) { this.home = pos; gate = -1; }
        else leaveFamily();
    }
    /** No den any more: its patch becomes wherever it is now (so a newcomer at its old den is a rival). */
    void becomeStray() {
        familyGate();                                      // its old family are still kin
        this.kinDen = den != null && !denGuessed ? den : kinDen;
        this.den = null;
        this.home = blockPosition();
        leaveFamily();
    }

    private void leaveFamily() {
        role = null;
        trip = AT_HOME;
        calledHome = false;
        crumbs.clear();
        denGuessed = false;
        loseGround();
    }

    private void loseGround() {
        ground = 0;
        groundAt = null;
        inGround = false;
        way.clear();
        homeTrail.clear();
        approach = false;
    }

    /** Its hunting ground's id ({@link MossbackGrounds#id}), 0 for none (a guard, a stray, a roamer from before 0.38.4). */
    public long ground() { return ground; }
    /** Where it lives in its hunting ground (the ground's middle, at its height), or null. */
    @Nullable public BlockPos groundAt() { return groundAt; }
    /** Whether it has a hunting ground of its own to live in. */
    public boolean hasGround() { return isRoamer() && groundAt != null; }

    /** Set down in its ground before its den was made: its den is its gate's landing until it learns better. */
    boolean denGuessed() { return den != null && denGuessed; }

    /**
     * Its family's den gate ({@code Terrain.denKey}) from its den (or the one it left), worked out once: kin know each
     * other by it, and a lizard set down in its ground finds its den by it. -1 off any den gate.
     */
    long familyGate() {
        BlockPos d = den != null ? den : kinDen;
        if (gate == -1 && d != null) {
            com.explorationremix.world.terrain.Plans.Gate g = MossbackDen.gateOf(level(), d);
            gate = g != null ? com.explorationremix.world.terrain.Terrain.denKey(g) : -2;      // -2: worked out, none
        }
        return gate >= 0 ? gate : -1;
    }

    /** It knows where its den is now (it was set down in its ground before the den was made). */
    void foundDen(BlockPos pos) {
        den = pos;
        home = pos;
        denGuessed = false;
        if (trip != OUT) crumbs.clear();                  // a trail from the landing it guessed at is no trail from the den
    }

    /**
     * Its den gives it hunting ground {@code id} (0: none): it lives there from now on. One that is out goes there; one
     * with a ground no longer its own forgets the way to it.
     */
    void learnGround(long id) {
        if (id == ground && (id == 0) == (groundAt == null)) return;
        BlockPos at = id == 0 ? null : MossbackDen.groundHome(id);
        loseGround();
        if (at == null) return;
        ground = id;
        groundAt = at;
        inGround = inReachOfGround(position(), 0.0);
        travelBest = Double.MAX_VALUE;
        travelStall = 0;
    }

    /**
     * Set down as the caves of its hunting ground are made (MossbackGroundsFeature): a roamer of its den gate's family
     * living in ground {@code id} at {@code at}, out hunting there already. Its den is not made yet, or not known: it
     * takes the gate's landing ({@code landing}, the den's two by two's low corner there) for its den until it checks in
     * and learns where the den is.
     */
    public void settleInGround(BlockPos landing, long id, BlockPos at, long gateKey) {
        den = landing;
        home = landing;
        denGuessed = true;
        gate = gateKey;
        role = DenRegistry.Role.ROAMER;
        ground = id;
        groundAt = at;
        trip = OUT;
        inGround = true;
        crumbs.clear();
    }

    /** Its role in its den's family, or null for a lizard with no den (a stray, or one set down by a command). */
    @Nullable public DenRegistry.Role role() { return den == null ? null : role; }
    public boolean isGuard() { return den != null && role == DenRegistry.Role.GUARD; }
    public boolean isRoamer() { return den != null && role == DenRegistry.Role.ROAMER; }

    /** Within {@code r} blocks of its den. */
    boolean nearDen(double r) {
        return den != null && position().distanceToSqr(den.getX() + 1.0, den.getY(), den.getZ() + 1.0) < r * r;
    }

    /**
     * What its den's record says (from {@link MossbackDen}): its role in the family, and whether the family is called
     * home. A new guard stays at home from now on; a roamer called home goes, with or without a catch.
     */
    void learn(DenRegistry.Role r, boolean comeHome) {
        DenRegistry.Role was = role;
        role = r;
        if (r == DenRegistry.Role.GUARD) {
            calledHome = false;
            if (was != DenRegistry.Role.GUARD) { trip = AT_HOME; crumbs.clear(); }
            if (ground != 0 || groundAt != null) loseGround();     // a guard has no ground: the den's patch is its
            return;
        }
        if (was != DenRegistry.Role.ROAMER) {
            // a new roamer rests a little first; one taken in far from the den goes home before its first foray
            trip = nearDen(2 * GUARD_RANGE) ? AT_HOME : RETURN;
            restTicks = 60 + random.nextInt(200);
        }
        if (comeHome && !calledHome) {
            calledHome = true;
            if (trip != RETURN) {
                trip = RETURN;
                if (state() == ROAM || state() == WAIT) toState(HOME, 0);
            }
        } else if (!comeHome) {
            calledHome = false;
        }
    }

    @Override public boolean onFloor() { return surface() == Direction.DOWN; }
    @Override public boolean canSteer() { byte s = state(); return s != LUNGE && s != DROP && hurtTime < 6; }
    /** Rounding an edge it touches nothing for a moment; further than {@link #AIR_REACH} or longer than that, it falls. */
    @Override public boolean airborne() { return airDist > AIR_REACH || airTicks > AIR_GRACE; }
    @Override public boolean holdStill() {
        Direction d = surface();
        return d != null && d != Direction.DOWN && !(state() == RECOIL && stateTicks < 10);
    }
    /** It climbs on its own; vines and ladders must not lift it the way they lift a player. */
    @Override public boolean onClimbable() { return false; }
    /** Its snout and long tail reach well past its box: keep drawing it while any of it is on screen. */
    @Override public AABB getBoundingBoxForCulling() { return getBoundingBox().inflate(2.5); }

    // ------------------------------------------------------------------------------------------------ geometry

    /** The way its head points: along the floor its head's turn, elsewhere the way it last moved. */
    public Vec3 lookDir() {
        if (onFloor()) return Vec3.directionFromRotation(0, getYHeadRot());
        return forward;
    }

    /** The outward normal of the rock it clings to (up on a floor). */
    public Vec3 up() {
        Direction d = surface();
        return d == null ? new Vec3(0, 1, 0) : Vec3.atLowerCornerOf(d.getOpposite().getNormal());
    }

    /** The middle of its body, which lies against its rock rather than in the middle of its square box. */
    public Vec3 bodyCentre() {
        Vec3 up = up();
        double w = getBbWidth() / 2.0, h = getBbHeight() / 2.0;
        double ext = Math.abs(up.x) * w + Math.abs(up.y) * h + Math.abs(up.z) * w;
        Vec3 c = position().add(0, h, 0);
        return c.subtract(up.scale(ext)).add(up.scale(0.45));
    }

    public Vec3 mouth() { return bodyCentre().add(lookDir().scale(1.25)); }
    public Vec3 eyes() { return bodyCentre().add(lookDir().scale(1.0)).add(up().scale(0.25)); }

    // ------------------------------------------------------------------------------------------------ surface

    private boolean touching(AABB box, Direction d) {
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
        return !level().noCollision(this, slab);
    }

    /** Which rock it clings to: the floor when it touches one, else the wall or ceiling it was on, else any wall, else the ceiling. */
    private void updateSurface() {
        if (detachTicks > 0) detachTicks--;
        AABB box = getBoundingBox();
        Direction cur = surface();
        Direction next = null;
        if (onGround() || touching(box, Direction.DOWN)) next = Direction.DOWN;
        else if (isInWater()) next = null;
        else if (detachTicks > 0) next = null;
        else if (cur != null && cur != Direction.DOWN && touching(box, cur)) next = cur;
        else {
            Vec3 m = getDeltaMovement();
            Direction best = null;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                if (!touching(box, d)) continue;
                if (best == null || m.dot(Vec3.atLowerCornerOf(d.getNormal())) > m.dot(Vec3.atLowerCornerOf(best.getNormal()))) best = d;
            }
            next = best != null ? best : (touching(box, Direction.UP) ? Direction.UP : null);
        }
        entityData.set(DATA_SURFACE, (byte) (next == null ? -1 : next.get3DDataValue()));
        // the distance it goes while touching nothing is added up after each move (in tick)
        if (next == null && !isInWater()) airTicks++;
        else {
            airTicks = 0;
            airDist = 0.0;
        }
        setNoGravity(next != null && next != Direction.DOWN);
        if (next != null && next != Direction.DOWN) resetFallDistance();
    }

    /**
     * The way it points along its rock: the way it moved this tick, or, while it faces its quarry (alert, rearing,
     * holding), turning towards it. Runs after travel, when this tick's motion is known.
     */
    private void updateForward() {
        Vec3 up = up();
        Vec3 mv = position().subtract(xo, yo, zo);
        Vec3 along = mv.subtract(up.scale(mv.dot(up)));
        LivingEntity t = getTarget();
        byte s = state();
        Vec3 want = null;
        double rate = 1.0;
        if (t != null && (s == ALERT || s == REAR || s == GRAB)) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(bodyCentre());
            Vec3 flat = to.subtract(up.scale(to.dot(up)));
            if (flat.lengthSqr() > 1.0E-4) { want = flat.normalize(); rate = 0.35; }
        } else if (along.lengthSqr() > 1.0E-4) want = along.normalize();
        if (want != null) {
            if (forward.dot(want) < -0.99) forward = forward.add(up.cross(forward).scale(0.3));   // never lerp through zero
            forward = forward.lerp(want, rate);
        }
        Vec3 f = forward.subtract(up.scale(forward.dot(up)));
        forward = f.lengthSqr() > 1.0E-3 ? f.normalize() : Vec3.directionFromRotation(0, getYRot());
        Vector3f synced = entityData.get(DATA_FORWARD);
        if (synced.x * forward.x + synced.y * forward.y + synced.z * forward.z < 0.995)
            entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
    }

    @Override
    public void travel(Vec3 input) {
        // press against the wall or ceiling so it stays in touch with it
        Direction d = surface();
        if (d != null && d != Direction.DOWN && !level().isClientSide) {
            Vec3 n = Vec3.atLowerCornerOf(d.getNormal());
            setDeltaMovement(getDeltaMovement().add(n.scale(0.04)));
        }
        super.travel(input);
    }

    @Override
    public void calculateEntityAnimation(boolean includeHeight) {
        super.calculateEntityAnimation(true);             // climbing counts as walking
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    // ------------------------------------------------------------------------------------------------ the mind

    private void toState(byte s, int length) {
        entityData.set(DATA_STATE, s);
        stateTicks = 0;
        stateLength = length;
        rearToDrop = false;
        waitPathSent = false;
        if (s != CHASE) unreachable = 0;
        if (s != WAIT) { ambushing = false; waitSpot = null; }
        if (s == CARRY || s == HOME) {
            // the walk home starts afresh (not down whatever path the last state left it on)
            resetHoming();
            getNavigation().stop();
        }
    }

    /** Plated players who struck it, fought until it loses them (0.29.0, plating.Grudge). */
    private final Grudge grudge = new Grudge();

    @Override
    protected void customServerAiStep() {
        if (frozen) {                                   // held in place for a picture (/depths mossback freeze)
            getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        grudge.tick(this);
        updateSurface();
        // in water deeper than its legs it swims up and keeps its head out, as other land beasts do
        if (isInWater() && getFluidHeight(FluidTags.WATER) > getFluidJumpThreshold()) getJumpControl().jump();
        if (home == null) home = blockPosition();
        stateTicks++;
        if (watch != null && watch.hunt) { watchHunt(watch); return; }
        if (hunger > 0) hunger--;
        tripTick();
        LivingEntity t = getTarget();
        if (t != null && state() == GRAB && t.getId() == heldId() && t.isDeadOrDying()) {
            // the shake killed its catch: it eats
            release(false);
            afterKill(t);
            t = null;
        } else if (t != null && !huntable(t)) {
            release(false);
            setTarget(null);
            t = null;
            if (state() != ROAM && state() != WAIT && state() != EAT) toState(ROAM, 0);
        }
        switch (state()) {
            case ROAM -> roam();
            case WAIT -> waitInPlants();
            case ALERT -> alert(t);
            case CHASE -> chase(t);
            case REAR -> rear(t);
            case LUNGE -> lunge(t);
            case GRAB -> grab();
            case RECOIL -> recoil(t);
            case SEARCH -> search(t);
            case EAT -> eat();
            case DROP -> drop(t);
            case CARRY -> headHome(true);
            case HOME -> headHome(false);
            case SNAP -> snap();
            default -> toState(ROAM, 0);
        }
        if (den != null && tickCount % 100 == 0) MossbackDen.checkIn(this);
    }

    /**
     * A roamer's trip goes on: rest at home counts down; out from the den it drops crumbs (on a trail from the den),
     * and a forayer in time turns for home, while one with a hunting ground stays out until it catches something. On
     * its way home a roamer with a ground marks the way it walks, to walk back out by next time.
     */
    private void tripTick() {
        if (!isRoamer()) return;
        if (route != null) routeTick();
        if (ground != 0 && tickCount % 20 == 0) {
            if (!roomChecked) checkRoom();
            if (sealed && level().getNearestPlayer(this, 48.0) == null) { discard(); return; }
        }
        boolean marks = tickCount % 10 == 0 && surface() != null && !isInWater();
        if (trip != RETURN && !homeTrail.isEmpty()) homeTrail.clear();
        if (trip == AT_HOME) {
            if (restTicks > 0) restTicks--;
        } else if (trip == OUT) {
            forayTicks++;
            if (marks && !crumbs.isEmpty()) crumbs.record(nodeX(), nodeY(), nodeZ());
            if (groundAt != null) {
                if (!inGround && tickCount % 20 == 0 && inReachOfGround(position(), 0.0)) { inGround = true; way.clear(); strandAt = null; }
            } else if (forayTicks >= FORAY_TICKS) {
                trip = RETURN;                     // nothing caught all this while: home with empty jaws
            }
        } else if (groundAt != null && marks && (state() == CARRY || state() == HOME)) {
            if (homeTrail.isEmpty()) homeTrail.start(nodeX(), nodeY(), nodeZ());
            else homeTrail.record(nodeX(), nodeY(), nodeZ());
        }
    }

    /** The low corner of the path node it stands on (its box fills 2 x 1 x 2 cells; see ClimbNodeEvaluator). */
    private int nodeX() { return Mth.floor(getX() - 0.5); }
    private int nodeY() { return Mth.floor(getY() + 0.05); }
    private int nodeZ() { return Mth.floor(getZ() - 0.5); }

    // --- roaming and waiting

    private void roam() {
        // a roamer on its way back goes on home after whatever stopped it; a guard far from its den goes straight back
        if (carrying() || (isRoamer() && trip == RETURN)) { toState(carrying() ? CARRY : HOME, 0); return; }
        if (isGuard() && !nearDen(2 * GUARD_RANGE + 8)) { toState(HOME, 0); return; }
        // working out its way out to its ground: it stands and gets its bearings (a second or two)
        if (route != null && routeOut) { getNavigation().stop(); return; }
        if (tickCount % 5 == 0 && spot(true)) return;
        PathNavigation nav = getNavigation();
        if (pauseTicks > 0) { pauseTicks--; return; }
        if (nav.isDone() || nav.isStuck()) {
            if (stateTicks > 40) {
                if (isRoamer() && trip == AT_HOME && restTicks <= 0) startForay();
                boolean out = onForay();
                // in its hunting ground it roams and waits by turns; on its way out to it, it keeps going (unless it has
                // long stopped getting nearer: then it hunts where it got to)
                boolean hunting = out && groundAt != null && (inGround || travelStall >= 8);
                boolean travelling = out && groundAt != null && !hunting;
                // a leg is done: sometimes settle in the plants to wait (a guard often, a roamer out on a foray seldom
                // and not for long), otherwise pause and pick the next leg
                float waits = isGuard() ? 0.35F : hunting ? GROUND_WAITS : travelling ? 0.0F : out ? 0.1F : 0.25F;
                boolean keepOn = watch != null && watch.roam;          // watched on the move: no waits, short pauses
                if (!keepOn && random.nextFloat() < waits && findWaitSpot()) {
                    toState(WAIT, hunting ? GROUND_WAIT_MIN + random.nextInt(GROUND_WAIT_MAX - GROUND_WAIT_MIN + 1)
                            : out ? 200 + random.nextInt(400) : 600 + random.nextInt(1200));
                    return;
                }
                pauseTicks = keepOn ? 5 : out ? 10 + random.nextInt(25) : 20 + random.nextInt(50);
                stateTicks = 0;
                // a foray leg that got it nowhere (water or rock it cannot cross that way): the next one fans wider
                if (out) {
                    legFails = legFrom != null && position().distanceTo(legFrom) < 4.0 ? legFails + 1 : 0;
                    legFrom = position();
                }
                Vec3 to = roamTarget();
                if (to != null) nav.moveTo(to.x, to.y, to.z, ROAM_SPEED);
            } else if (stateTicks == 1) {
                Vec3 to = roamTarget();
                if (to != null) nav.moveTo(to.x, to.y, to.z, ROAM_SPEED);
            }
        }
    }

    private boolean onForay() { return isRoamer() && trip == OUT; }

    /**
     * Out from the den: a fresh trail of crumbs, starting at the den, and a way to set off. One with a hunting ground
     * walks out to it along the way it last came home (backwards), or with none yet by its den's door nearest the
     * ground.
     */
    private void startForay() {
        trip = OUT;
        forayTicks = 0;
        legFails = 0;
        legFrom = null;
        if (den != null) crumbs.start(den.getX(), den.getY(), den.getZ());
        else crumbs.clear();
        legHeading = random.nextDouble() * Math.PI * 2.0;
        if (groundAt != null) {
            inGround = inReachOfGround(position(), 0.0);
            travelBest = Double.MAX_VALUE;
            travelStall = 0;
            strandAt = travelBestAt = null;
            wayGoal = null;
            wayFails = 0;
            // no way out of its own: it works one out through the caves (by its den's door if there is none)
            if (way.size() < 2 && den != null) startRoute(true);
        }
    }

    /** Its way out, with none of its own: along its den's door whose far end lies nearest its ground, from the den. */
    private void wayOutByDoor() {
        way.clear();
        int[] best = null;
        double bd = Double.MAX_VALUE;
        for (int[] d : MossbackDen.doors(level(), den)) {
            int n = d.length / 3;
            double dist = Math.hypot(d[3 * n - 3] - groundAt.getX(), d[3 * n - 1] - groundAt.getZ());
            if (dist < bd) { bd = dist; best = d; }
        }
        if (best == null) return;
        // only if the door gets it nearer its ground than the den itself lies
        if (bd >= Math.hypot(den.getX() - groundAt.getX(), den.getZ() - groundAt.getZ())) return;
        for (int k = best.length / 3 - 1; k >= 0; k--) way.append(best[3 * k], best[3 * k + 1], best[3 * k + 2]);
    }

    /**
     * Where to walk next: out on a foray, the next leg; otherwise a random walkable spot in its patch (towards home
     * when it has strayed). A den's lizards keep close to the den while at home; a stray keeps its old territory.
     */
    @Nullable
    private Vec3 roamTarget() {
        // a den's lizard down its gate's passage (after a chase): back up to the den first
        if (den != null && belowDen(blockPosition())) return new Vec3(den.getX() + 1.0, den.getY(), den.getZ() + 1.0);
        if (onForay() && groundAt != null) {
            // its walks out stopped getting it nearer: it hunts where it got to, round the spot it stopped at
            if (!inGround && travelStall >= 8 && strandAt == null) strandAt = travelBestAt != null ? travelBestAt : blockPosition();
            return inGround || travelStall >= 8 ? groundLeg() : wayOutLeg();
        }
        if (onForay()) {
            Vec3 leg = forayTarget();
            return leg != null ? leg : spotNear(blockPosition(), 12, 4);
        }
        BlockPos h = home != null ? home : blockPosition();
        int range = den != null ? GUARD_RANGE : TERRITORY;
        boolean strayed = blockPosition().distSqr(h) > (double) range * range;
        return strayed ? spotNear(h, 4, 2) : spotNear(h, range, 8);
    }

    /** A random walkable spot within {@code r} blocks across and {@code ry} up or down of {@code c}, in loaded chunks. */
    @Nullable
    private Vec3 spotNear(BlockPos c, int r, int ry) {
        for (int i = 0; i < 12; i++) {
            Vec3 v = walkableNear(c.offset(random.nextInt(2 * r + 1) - r, random.nextInt(2 * ry + 1) - ry, random.nextInt(2 * r + 1) - r));
            if (v != null) return v;
        }
        return null;
    }

    /**
     * Whether {@code p} lies within its hunting ground's reach across ({@link MossbackGrounds#RADIUS} round the middle,
     * and {@code more} past that).
     */
    private boolean inReachOfGround(Vec3 p, double more) {
        if (groundAt == null) return false;
        double r = MossbackGrounds.RADIUS + more;
        return Mth.square(p.x - (groundAt.getX() + 0.5)) + Mth.square(p.z - (groundAt.getZ() + 0.5)) <= r * r;
    }

    /**
     * Where to walk next in its hunting ground: {@link #GROUND_LEG_MIN} to {@link #GROUND_LEG_MAX} blocks to a spot
     * inside it, or one walk in five ({@link MossbackGrounds#STRAY_CHANCE}, Taran's card) up to
     * {@link MossbackGrounds#STRAY_OUT} out past its edge; drawn up or down towards its height there, and never onto its
     * den's own patch, which is the guard's. Out past where it may go (after a chase, say), its walks lead back in.
     */
    @Nullable
    private Vec3 groundLeg() {
        // short of its ground, where its den's caves do not reach it: round the spot its way out ended, half as far
        boolean stranded = !inGround && strandAt != null;
        BlockPos middle = stranded ? strandAt : groundAt;
        double gx = middle.getX() + 0.5, gz = middle.getZ() + 0.5;
        double reach = (stranded ? MossbackGrounds.RADIUS * 0.5 : MossbackGrounds.RADIUS)
                + (random.nextFloat() < MossbackGrounds.STRAY_CHANCE ? MossbackGrounds.STRAY_OUT : 0.0);
        double now = Math.hypot(getX() - gx, getZ() - gz);
        int y0 = nodeY(), gy = middle.getY();
        for (int i = 0; i < 16; i++) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double len = GROUND_LEG_MIN + random.nextInt(GROUND_LEG_MAX - GROUND_LEG_MIN + 1);
            double x = getX() + Math.cos(a) * len, z = getZ() + Math.sin(a) * len;
            double d = Math.hypot(x - gx, z - gz);
            if (d > reach && d > now - 4.0) continue;           // inside its reach, or at least back towards it
            int dy = y0 > gy + MossbackGrounds.BAND ? -(3 + random.nextInt(6)) : y0 < gy - MossbackGrounds.BAND ? 3 + random.nextInt(6)
                    : random.nextInt(9) - 4;
            Vec3 v = walkableNear(BlockPos.containing(x, y0 + dy, z));
            if (v == null || onDenPatch(v)) continue;
            return v;
        }
        return now > reach ? legToward(middle) : spotNear(blockPosition(), 8, 4);
    }

    /** Whether {@code v} lies on its den's own patch (round the den as far as the guard roams, and a little more). */
    private boolean onDenPatch(Vec3 v) {
        return den != null && v.distanceToSqr(den.getX() + 1.0, den.getY(), den.getZ() + 1.0) < Mth.square(GUARD_RANGE + 6.0);
    }

    /**
     * Walking out to its hunting ground: along its way out crumb by crumb (a crumb missed twice is skipped), then legs
     * towards the ground's middle.
     */
    @Nullable
    private Vec3 wayOutLeg() {
        if (!way.isEmpty()) {
            way.reached(nodeX(), nodeY(), nodeZ(), 3.0);
            if (!way.isEmpty()) {
                int i = way.size() - 1;
                BlockPos c = new BlockPos(way.x(i), way.y(i), way.z(i));
                if (c.equals(wayGoal) && ++wayFails > 2) {
                    way.pop();
                    wayGoal = null;
                    wayFails = 0;
                    return wayOutLeg();
                }
                if (!c.equals(wayGoal)) { wayGoal = c; wayFails = 0; }
                return new Vec3(c.getX() + 1.0, c.getY(), c.getZ() + 1.0);
            }
        }
        return legToward(groundAt);
    }

    /**
     * A leg of {@link #LEG_MIN} to {@link #LEG_MAX} blocks towards {@code goal}, fanning out wider when the way straight
     * on is rock, and wider still once its legs have stopped getting it nearer; drawn up or down towards its height.
     */
    @Nullable
    private Vec3 legToward(BlockPos goal) {
        double gx = goal.getX() + 0.5, gz = goal.getZ() + 0.5;
        double d = Math.hypot(gx - getX(), gz - getZ());
        if (d < travelBest - 2.0) { travelBest = d; travelStall = 0; travelBestAt = blockPosition(); }
        else travelStall++;
        double toward = Math.atan2(gz - getZ(), gx - getX());
        int y0 = nodeY();
        for (int i = 0; i < 12; i++) {
            double spread = 60 + 20 * i + 50 * legFails + (travelStall >= 3 ? 120 : 0);
            double a = spread < 360 ? toward + (random.nextDouble() - 0.5) * Math.toRadians(spread) : random.nextDouble() * Math.PI * 2.0;
            double len = Math.min(d + 2.0, LEG_MIN + random.nextInt(LEG_MAX - LEG_MIN + 1));
            int dy = Mth.clamp(goal.getY() - y0, -5, 5) + random.nextInt(7) - 3;
            Vec3 v = walkableNear(BlockPos.containing(getX() + Math.cos(a) * len, y0 + dy, getZ() + Math.sin(a) * len));
            if (v != null) return v;
        }
        return spotNear(blockPosition(), 12, 4);
    }

    /**
     * A foray's next leg, {@link #LEG_MIN} to {@link #LEG_MAX} blocks: within {@link #FORAY_OUT} of the den it leads
     * away from the den (fanning out wider when the way straight on is rock or unloaded), past that any way at all.
     */
    @Nullable
    private Vec3 forayTarget() {
        if (den == null) return null;
        double dx = getX() - (den.getX() + 1.0), dz = getZ() - (den.getZ() + 1.0);
        double out = Math.sqrt(dx * dx + dz * dz);
        double away = out > 2.0 ? Math.atan2(dz, dx) : legHeading;
        for (int i = 0; i < 12; i++) {
            double spread = 100 + 15 * i + 70 * legFails;
            double a = out < FORAY_OUT && spread < 360 ? away + (random.nextDouble() - 0.5) * Math.toRadians(spread) : random.nextDouble() * Math.PI * 2.0;
            double len = LEG_MIN + random.nextInt(LEG_MAX - LEG_MIN + 1);
            Vec3 v = walkableNear(BlockPos.containing(getX() + Math.cos(a) * len, getY() + random.nextInt(9) - 4, getZ() + Math.sin(a) * len));
            if (v != null) { legHeading = a; return v; }
        }
        return null;
    }

    /** The walkable node nearest {@code c} up or down, as a place to walk to, never reading an unloaded chunk. */
    @Nullable
    private Vec3 walkableNear(BlockPos c) {
        if (!loadedAround(c)) return null;
        BlockPos n = nearestWalkable(c, 6);
        if (n == null || !MadeLand.at(level(), n) || isRefuge(n) || belowDen(n) || shunned(n)) return null;
        return new Vec3(n.getX() + 1.0, n.getY(), n.getZ() + 1.0);
    }

    /**
     * The Root Vaults, the root warrens just under the ground (0.38.4, Taran: "have almost none in the rootvaults"): it
     * never chooses to walk or wait there, though a chase or the way home may take it through. One that finds itself
     * in them anyway (after a chase) may choose any way out.
     */
    private boolean shunned(BlockPos p) {
        return isRootVault(p) && !isRootVault(blockPosition());
    }

    static boolean isRootVault(net.minecraft.world.level.LevelReader level, BlockPos p) {
        var b = level.getBiome(p);
        return b.is(ROOTVAULTS) || b.is(FROZEN_ROOTVAULTS);
    }

    private boolean isRootVault(BlockPos p) { return isRootVault(level(), p); }

    public static final ResourceKey<Biome> ROOTVAULTS = ResourceKey.create(Registries.BIOME, com.explorationremix.world.gen.DeepBiomes.ROOTVAULTS),
            FROZEN_ROOTVAULTS = ResourceKey.create(Registries.BIOME, com.explorationremix.world.gen.DeepBiomes.FROZEN_ROOTVAULTS);

    /**
     * Under its den's floor: down the gate's passage, or the Blue Reaches beyond it. A den's lizards hunt the Upper
     * Caves round the den and never choose to walk down there, so the way they lead a player home ends at the gate.
     */
    private boolean belowDen(BlockPos p) {
        return den != null && p.getY() < den.getY() - BELOW_DEN;
    }

    /** Whether the columns a node test round {@code c} reads are all loaded (reading others would load them). */
    private boolean loadedAround(BlockPos c) {
        return MadeLand.within(level(), c.getX() - 1, c.getZ() - 1, c.getX() + 2, c.getZ() + 2);
    }

    @Nullable
    private BlockPos nearestWalkable(BlockPos c, int reach) {
        for (int dy = 0; dy <= reach; dy++) {
            for (int sign : new int[]{-1, 1}) {
                int y = c.getY() + sign * dy;
                byte k = ClimbNodeEvaluator.classify(level(), c.getX(), y, c.getZ(), 2, 1, 2);
                if (k >= ClimbNodeEvaluator.FLOOR && k != ClimbNodeEvaluator.WATER) return new BlockPos(c.getX(), y, c.getZ());
                if (dy == 0) break;
            }
        }
        return null;
    }

    /** Dripstone caves are the Upper Caves' refuge: it never chooses to go there. */
    private boolean isRefuge(BlockPos p) {
        return level().getBiome(p).is(net.minecraft.world.level.biome.Biomes.DRIPSTONE_CAVES);
    }

    /** A spot among thick plants near it, on a floor, wall or ceiling, from which to ambush. */
    private boolean findWaitSpot() {
        BlockPos best = null;
        int bestScore = 5;
        BlockPos me = blockPosition();
        for (int i = 0; i < 24; i++) {
            BlockPos c = me.offset(random.nextInt(21) - 10, random.nextInt(9) - 4, random.nextInt(21) - 10);
            if (!loadedAround(c)) continue;
            BlockPos n = nearestWalkable(c, 3);
            if (n == null || isRefuge(n) || belowDen(n) || shunned(n)) continue;
            // at home it waits by its den: never further out than a guard roams
            if (den != null && !onForay() && n.distSqr(den) > (double) GUARD_RANGE * GUARD_RANGE) continue;
            // out in its hunting ground it leaves its den's own patch to the guard
            if (onForay() && groundAt != null && onDenPatch(new Vec3(n.getX() + 1.0, n.getY(), n.getZ() + 1.0))) continue;
            int score = plantsAround(n);
            if (score > bestScore) { bestScore = score; best = n; }
        }
        if (best == null) return false;
        waitSpot = best;
        ambushing = false;
        return true;
    }

    private int plantsAround(BlockPos n) {
        int score = 0;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -1; dx <= 2; dx++)
            for (int dy = -1; dy <= 1; dy++)
                for (int dz = -1; dz <= 2; dz++) {
                    BlockState s = level().getBlockState(p.set(n.getX() + dx, n.getY() + dy, n.getZ() + dz));
                    if (s.is(ERTags.PLANTS) || s.is(BlockTags.LEAVES) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.BIG_DRIPLEAF)
                            || s.is(Blocks.BIG_DRIPLEAF_STEM) || s.is(Blocks.SMALL_DRIPLEAF)) score++;
                }
        return score;
    }

    private void waitInPlants() {
        if (waitSpot == null || (isRoamer() && trip == RETURN)) { toState(ROAM, 0); return; }
        PathNavigation nav = getNavigation();
        if (!ambushing) {
            if (tickCount % 5 == 0 && spot(true)) return;
            if (stateTicks > 400) { toState(ROAM, 0); return; }
            if (nav.isDone()) {
                if (position().distanceToSqr(waitSpot.getX() + 1.0, waitSpot.getY(), waitSpot.getZ() + 1.0) < 2.5) {
                    ambushing = true;
                    stateTicks = 0;
                } else if (waitPathSent) {
                    toState(ROAM, 0);                      // it got as near as it could: not near enough, so it moves on
                } else if (stateTicks > 10) {
                    waitPathSent = true;
                    // to the spot's own node (moveTo's usual reach of one node would stop it a step short)
                    if (!nav.moveTo(nav.createPath(waitSpot.offset(1, 0, 1), 0), ROAM_SPEED)) toState(ROAM, 0);
                }
            }
            return;
        }
        // still among the plants: it watches, and strikes at what comes close
        nav.stop();
        if (tickCount % 4 == 0 && spot(false)) return;
        if (stateTicks > stateLength) toState(ROAM, 0);
    }

    // --- the snap at a bat flying past (BatColony decides it)

    /** Whether it lies still in the plants with its jaws empty: a bat flying past it may be snapped. */
    public boolean lyingInWait() {
        return state() == WAIT && ambushing && !carrying() && !frozen && isAlive() && !isDeadOrDying();
    }

    /** Whether a bat at {@code at} lies where its jaws can reach: near them, not behind it, nothing between. */
    public boolean canSnapAt(Vec3 at) {
        Vec3 m = mouth();
        if (m.distanceToSqr(at) > SNAP_REACH * SNAP_REACH) return false;
        Vec3 to = at.subtract(eyes());
        double d = to.length();
        if (d > 1.0E-3 && to.scale(1.0 / d).dot(lookDir()) < SNAP_COS) return false;
        return level().clip(new ClipContext(eyes(), at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
    }

    /** Its one try at colony {@code colony}'s stream as it flies past: false when it already had it this pass. */
    public boolean triesFor(int colony, long now) {
        if (colony == snapTriedOn && now - snapTriedAt < SNAP_AGAIN) return false;
        snapTriedOn = colony;
        snapTriedAt = now;
        return true;
    }

    /**
     * It snaps a bat out of the stream at {@code at}: it turns to it, its jaws shoot open (a bat's squeak, a snap), and
     * {@link #SNAP_BITE} ticks on they shut on it; then it goes on with the bat in its jaws ({@link #snap}).
     */
    public void snapBat(Vec3 at) {
        Vec3 to = at.subtract(bodyCentre());
        Vec3 up = up();
        Vec3 flat = to.subtract(up.scale(to.dot(up)));
        if (flat.lengthSqr() > 1.0E-4) {
            if (onFloor()) {
                float yaw = (float) (Mth.atan2(flat.z, flat.x) * Mth.RAD_TO_DEG) - 90.0F;
                setYRot(yaw);
                yHeadRot = yaw;
                yBodyRot = yaw;
            } else {
                forward = flat.normalize();
                entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
            }
        }
        getNavigation().stop();
        toState(SNAP, SNAP_TICKS);
        playSound(ERSounds.MOSSBACK_BITE.get(), 1.3F, 1.15F + random.nextFloat() * 0.15F);
        level().playSound(null, at.x, at.y, at.z, SoundEvents.BAT_HURT, getSoundSource(), 0.9F, 0.9F + random.nextFloat() * 0.2F);
    }

    /**
     * The snap: its jaws shut on the bat, it shakes it and holds it up a moment, and then home with it (a roamer) or eats
     * it here. (Given its catch already, by /depths mossback hold, it keeps that one.)
     */
    private void snap() {
        getNavigation().stop();
        if (!onFloor()) setDeltaMovement(Vec3.ZERO);
        if (stateTicks == SNAP_BITE && !carrying()) {
            setCarried(BAT);
            playSound(ERSounds.MOSSBACK_SHAKE.get(), 0.9F, 1.3F + random.nextFloat() * 0.15F);
        }
        if (stateTicks < stateLength) return;
        if (!carrying()) setCarried(BAT);
        hunger = 20 * 60 * (3 + random.nextInt(4));
        if (isRoamer()) {
            trip = RETURN;
            toState(CARRY, 0);
        } else {
            toState(EAT, MEAL_TICKS);
        }
    }

    /** For /depths bats ambush: it settles still in the plants where it is, to wait this long. */
    public void lieInWait(int ticks) {
        release(false);
        setTarget(null);
        setCarried("");
        toState(WAIT, ticks);
        waitSpot = blockPosition();
        ambushing = true;
    }

    // --- senses

    /** Looks for something to hunt; on finding it, turns to face it. Returns true when the state changed. */
    private boolean spot(boolean roaming) {
        LivingEntity seen = scan();
        if (seen == null) return false;
        notice(seen, !roaming && ambushing);
        return true;
    }

    @Nullable
    private LivingEntity scan() {
        if (state() == CARRY) return closeInFront();
        AABB around = getBoundingBox().inflate(SIGHT);
        Player player = null;
        double best = Double.MAX_VALUE;
        for (Player p : level().players()) {
            if (!huntable(p) || !around.contains(p.position()) || !withinLeash(p)) continue;
            double d = p.distanceToSqr(this);
            if (d < best && (d < TOUCH * TOUCH || notices(p))) { best = d; player = p; }
        }
        if (player != null) return player;
        long now = level().getGameTime();
        if (now >= ignoreRivalsUntil && home != null) {
            // its patch: round its den, or out in its hunting ground the ground's middle
            BlockPos patch = onForay() && groundAt != null ? groundAt : home;
            for (MossbackEntity m : level().getEntitiesOfClass(MossbackEntity.class, getBoundingBox().inflate(12), m -> m != this && m.isAlive())) {
                if (m.home != null && !m.home.equals(home) && !denMate(m) && m.blockPosition().distSqr(patch) < (double) TERRITORY * TERRITORY && canSee(m)) return m;
            }
        }
        // out on a foray a roamer takes any cave animal it sees, hungry or not: it is hunting for the den
        if (hunger <= 0 || (isRoamer() && !calledHome && !carrying())) {
            List<LivingEntity> prey = level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(16), e -> e.getType().is(PREY) && !e.getType().is(IGNORES) && e.isAlive());
            LivingEntity near = null;
            double nb = Double.MAX_VALUE;
            for (LivingEntity e : prey) {
                double d = e.distanceToSqr(this);
                if (d < nb && withinLeash(e) && canSee(e)) { nb = d; near = e; }
            }
            return near;
        }
        return null;
    }

    /** Carrying its catch home it minds nobody but a player right up in front of it (or touching it). */
    @Nullable
    private Player closeInFront() {
        Player near = null;
        double best = CARRY_NOTICE * CARRY_NOTICE;
        for (Player p : level().players()) {
            if (!huntable(p)) continue;
            double d = p.distanceToSqr(this);
            if (d < best && (d < TOUCH * TOUCH || sees(p, CARRY_NOTICE, CARRY_COS, 0.0))) { best = d; near = p; }
        }
        return near;
    }

    /** A guard goes for nothing further from its den than its leash; every other lizard, anything it sees. */
    private boolean withinLeash(Entity e) {
        return !isGuard() || e.blockPosition().distSqr(den) <= (double) GUARD_LEASH * GUARD_LEASH;
    }

    /**
     * It sees what is in the open in front of it and to its sides, not behind it, and senses what is close by whichever
     * way it faces: how it keeps track of what it hunts, sneaking or not.
     */
    public boolean canSee(LivingEntity t) {
        return sees(t, t.isInvisible() ? INVISIBLE : SIGHT, SIGHT_COS, NEAR);
    }

    /**
     * Whether it notices {@code t} (a first sight, or finding it again while it searches): as {@link #canSee}, but a
     * sneaking player only within {@link #SIGHT_SNEAK}, and never by its near sense.
     */
    public boolean notices(LivingEntity t) {
        if (!sneaking(t)) return canSee(t);
        return sees(t, t.isInvisible() ? Math.min(INVISIBLE, SIGHT_SNEAK) : SIGHT_SNEAK, SIGHT_COS, TOUCH);
    }

    static boolean sneaking(LivingEntity t) {
        return t instanceof Player p && (p.isShiftKeyDown() || p.isCrouching());
    }

    /**
     * Whether {@code t}'s eyes lie within {@code range} of its own, in the open (no rock between), and either within
     * {@code near} or no further off the way it looks than the angle whose cosine is {@code cos}.
     */
    private boolean sees(LivingEntity t, double range, double cos, double near) {
        Vec3 eye = eyes();
        Vec3 to = t.getEyePosition().subtract(eye);
        double dist = to.length();
        if (dist > range) return false;
        if (dist > Math.max(near, TOUCH) && to.scale(1.0 / dist).dot(lookDir()) < cos) return false;
        HitResult hit = level().clip(new ClipContext(eye, t.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS;
    }

    /**
     * Whether it hunts {@code t}: a player in survival, unless all four of their pieces wear Mossback Hide plating and
     * they have not struck it (0.29.0; a den's guards too, so they let a plated player through the gate); anything else
     * within its leash.
     */
    private boolean huntable(LivingEntity t) {
        if (!t.isAlive() || t.isRemoved() || t.level() != level()) return false;
        if (t instanceof Player p) return !p.isCreative() && !p.isSpectator() && !Plating.calms(p, Plating.Kind.MOSSBACK, grudge);
        return t.distanceToSqr(this) < (double) LEASH * LEASH;
    }

    private void notice(LivingEntity t, boolean fromAmbush) {
        dropCatch();                               // its jaws are wanted
        setTarget(t);
        lastSeen = t.position();
        lastSeenTime = level().getGameTime();
        chaseStart = lastSeenTime;
        chaseFrom = blockPosition();
        Direction s = surface();
        if (fromAmbush) {
            // from the plants: it strikes at once if the quarry is close (after its rear), dropping on it from a wall or
            // ceiling
            if (s != null && s != Direction.DOWN && t.getY() < getY() - 0.5 && horizontalDistance(t) < 3.0) { startRear(true); return; }
            if (inStrikingReach(t, LUNGE_RANGE + 1.0)) { startRear(false); return; }
        }
        toState(ALERT, 15);
        playSound(ERSounds.MOSSBACK_HISS.get(), 1.4F, 0.9F + random.nextFloat() * 0.2F);
    }

    /**
     * Close enough to lunge, and not round an edge of the rock it clings to: from a wall, quarry standing on top of
     * that wall lies behind the wall's own plane, and a lunge would only drive it into the rock. It climbs over first.
     */
    private boolean inStrikingReach(LivingEntity t, double range) {
        Vec3 c = t.getBoundingBox().getCenter();
        if (mouth().distanceTo(c) >= range) return false;
        return !clingsOffFloor() || c.subtract(bodyCentre()).dot(up()) > -0.3;
    }

    private double horizontalDistance(Entity e) {
        return Math.sqrt(Mth.square(e.getX() - getX()) + Mth.square(e.getZ() - getZ()));
    }

    // --- the hunt

    private void alert(@Nullable LivingEntity t) {
        getNavigation().stop();
        if (t == null) { toState(ROAM, 0); return; }
        getLookControl().setLookAt(t, 40.0F, 40.0F);
        if (stateTicks >= stateLength) startChase();
    }

    /**
     * A chase begins (its hiss over, something hurt it, or it found its quarry again while it searched): it rushes,
     * unless its last rush ended less than {@link #BURST_REST} ago. A chase it takes up again after a recoil (a lunge
     * that missed or was turned aside, a hold let go) goes on at its usual pace.
     */
    private void startChase() {
        long now = level().getGameTime();
        if (now >= burstUntil + BURST_REST) burstUntil = now + BURST_TICKS;
        toState(CHASE, 0);
    }

    /** Whether it is rushing: the first seconds of a chase. */
    public boolean rushing() {
        return state() == CHASE && level().getGameTime() < burstUntil;
    }

    /** Its pace in a chase: the rush, then just under a player's sprint. */
    private double chasePace() {
        return level().getGameTime() < burstUntil ? BURST_SPEED : CHASE_SPEED;
    }

    private void chase(@Nullable LivingEntity t) {
        if (t == null) { toState(SEARCH, 0); return; }
        long now = level().getGameTime();
        getLookControl().setLookAt(t, 30.0F, 30.0F);
        boolean sees = canSee(t);
        if (sees) { lastSeen = t.position(); lastSeenTime = now; }
        if (t instanceof MossbackEntity && getHealth() < getMaxHealth() * 0.4F) { flee(); return; }
        if (sees && inStrikingReach(t, LUNGE_RANGE)) {
            startRear(false);
            return;
        }
        if (now - lastSeenTime > SEARCH_AFTER_TICKS) { toState(SEARCH, 0); return; }
        if (pastLeash(t, sees)) { giveUp(); return; }
        PathNavigation nav = getNavigation();
        double pace = chasePace();
        // the rush ends between paths: on at its usual pace at once
        if (nav.isInProgress()) nav.setSpeedModifier(pace);
        // a fresh path every half second, or as soon as one that reached its goal is walked; when the quarry is out of
        // reach (up a pillar, behind a crack) only every two seconds
        Path cur = nav.getPath();
        int every = unreachable >= 2 ? 40 : 10;
        if (stateTicks % every == 1 || (nav.isDone() && (cur == null || cur.canReach()) && unreachable == 0)) {
            Vec3 at = sees ? t.position() : lastSeen;
            Path p = nav.createPath(BlockPos.containing(at), 1);
            if (p != null) nav.moveTo(p, pace);
            unreachable = p != null && p.canReach() ? 0 : unreachable + 1;
        }
    }

    /**
     * Whether a chase has gone too far. A guard turns back at its leash from the den (or once its quarry is well past
     * it), whatever it sees; a roamer's leash runs from where the chase began, since it hunts far from home; a stray's
     * from its home. Those two give up only once they have also lost sight of the quarry.
     */
    private boolean pastLeash(LivingEntity t, boolean sees) {
        if (isGuard()) {
            double far = (double) GUARD_LEASH * GUARD_LEASH, farther = (GUARD_LEASH + 4.0) * (GUARD_LEASH + 4.0);
            return blockPosition().distSqr(den) > far || t.blockPosition().distSqr(den) > farther;
        }
        BlockPos from = isRoamer() ? (chaseFrom != null ? chaseFrom : blockPosition()) : home;
        return from != null && blockPosition().distSqr(from) > (double) LEASH * LEASH && !sees;
    }

    /**
     * It rears to strike at its target: half a second that can be seen and heard (an intake swelling to a growl, a
     * glint in its eyes), then the lunge, or from a wall or ceiling ({@code thenDrop}) the drop.
     */
    private void startRear(boolean thenDrop) {
        toState(REAR, REAR_TICKS);
        rearToDrop = thenDrop;
        playSound(ERSounds.MOSSBACK_WINDUP.get(), 1.4F, 0.95F + random.nextFloat() * 0.1F);
        if (level() instanceof ServerLevel l) RuneFx.windup(l, eyes(), lookDir(), 1.0F);
    }

    private void rear(@Nullable LivingEntity t) {
        getNavigation().stop();
        if (t == null) { toState(ROAM, 0); return; }
        getLookControl().setLookAt(t, 60.0F, 60.0F);
        Vec3 dm = getDeltaMovement();
        setDeltaMovement(0, clingsOffFloor() ? 0 : dm.y, 0);
        if (stateTicks >= stateLength && rearToDrop) {
            // still over its quarry: it drops on it; it moved off: it lunges if it can, else gives chase
            Direction s = surface();
            if (s != null && s != Direction.DOWN && t.getY() < getY() - 0.5 && horizontalDistance(t) < 3.5) { startDrop(t); return; }
            rearToDrop = false;
            if (!inStrikingReach(t, LUNGE_RANGE + 1.0)) { toState(CHASE, 0); return; }
        }
        if (stateTicks >= stateLength) {
            Vec3 to = t.getBoundingBox().getCenter().subtract(mouth());
            lungeDir = to.lengthSqr() > 1.0E-4 ? to.normalize() : lookDir();
            if (!onFloor()) detachTicks = 20;
            toState(LUNGE, LUNGE_TICKS);
            playSound(ERSounds.MOSSBACK_BITE.get(), 1.2F, 0.8F + random.nextFloat() * 0.2F);
        }
    }

    /** On a wall or ceiling (gravity off), not on the floor and not falling. */
    private boolean clingsOffFloor() {
        Direction d = surface();
        return d != null && d != Direction.DOWN;
    }

    private void lunge(@Nullable LivingEntity t) {
        if (t == null) { toState(RECOIL, 15); return; }
        double sp = stateTicks < 5 ? 0.55 : 0.3;
        Vec3 v = lungeDir.scale(sp);
        setDeltaMovement(v.x, onFloor() ? Math.max(getDeltaMovement().y, v.y + 0.04) : v.y, v.z);
        AABB jaws = new AABB(mouth(), mouth()).inflate(0.7);
        if (jaws.intersects(t.getBoundingBox())) { strike(t); return; }
        if (stateTicks >= stateLength) toState(RECOIL, 15);
    }

    private void startDrop(LivingEntity t) {
        detachTicks = 30;
        setNoGravity(false);
        Vec3 to = t.position().subtract(position());
        setDeltaMovement(to.x * 0.12, -0.1, to.z * 0.12);
        toState(DROP, 40);
        playSound(ERSounds.MOSSBACK_BITE.get(), 1.2F, 0.75F + random.nextFloat() * 0.15F);
    }

    private void drop(@Nullable LivingEntity t) {
        if (t == null) { toState(ROAM, 0); return; }
        if (onGround() || isInWater() || stateTicks > stateLength) {
            if (mouth().distanceTo(t.getBoundingBox().getCenter()) < 2.4) strike(t);
            else toState(CHASE, 0);
        }
    }

    /** The jaws reach their quarry: a shield turns them aside, a rival is bitten, anything else is held. */
    private void strike(LivingEntity t) {
        DamageSource src = damageSources().mobAttack(this);
        if (t instanceof Player p && p.isBlocking() && p.isDamageSourceBlocked(src)) {
            p.disableShield(true);
            p.knockback(0.6, getX() - p.getX(), getZ() - p.getZ());
            p.hurtMarked = true;
            toState(RECOIL, 25);
            return;
        }
        if (t instanceof MossbackEntity rival) {
            rival.hurt(src, RIVAL_BITE);
            toState(RECOIL, 20);
            return;
        }
        if (!t.hurt(src, BITE)) { toState(RECOIL, 15); return; }
        if (!t.isAlive()) { afterKill(t); return; }
        entityData.set(DATA_HELD, t.getId());
        heldRef = t;
        grabDamage = 0;
        AttributeInstance speed = t.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(HELD_SLOW) == null)
            speed.addTransientModifier(new AttributeModifier(HELD_SLOW, "Held by a Mossback", -0.7, AttributeModifier.Operation.MULTIPLY_TOTAL));
        toState(GRAB, MAX_HOLD);
        // a guard that only blocked the bite (a parry would have stopped it) comes down in its jaws
        if (t instanceof Player p) Jaws.lower(p);
        playSound(ERSounds.MOSSBACK_SHAKE.get(), 1.3F, 0.9F + random.nextFloat() * 0.2F);
    }

    private void grab() {
        Entity e = held();
        getNavigation().stop();
        if (!(e instanceof LivingEntity t) || !t.isAlive()) {
            boolean killed = e instanceof LivingEntity le && !le.isAlive();
            release(false);
            if (killed) afterKill((LivingEntity) e);
            else toState(getTarget() != null ? CHASE : ROAM, 0);
            return;
        }
        getLookControl().setLookAt(t, 60.0F, 60.0F);
        Vec3 dm = getDeltaMovement();
        setDeltaMovement(0, clingsOffFloor() ? 0 : dm.y, 0);
        Vec3 m = mouth();
        if (t.getBoundingBox().getCenter().distanceTo(m) > 3.5 || grabDamage >= BREAK_FREE || stateTicks >= stateLength) {
            release(true);
            return;
        }
        // nothing blocks in its jaws: a guard or a shield the player gets up anyway comes straight down
        if (t instanceof Player p) Jaws.lower(p);
        // shake: it jerks its catch from side to side and holds it at its jaws
        Vec3 side = lookDir().cross(up());
        if (side.lengthSqr() < 1.0E-4) side = new Vec3(1, 0, 0);
        double sway = ((stateTicks / 6) % 2 == 0 ? 1 : -1) * (stateTicks % 6 == 0 ? 0.35 : 0.0);
        Vec3 pull = new Vec3(m.x - t.getX(), 0, m.z - t.getZ()).scale(0.45);
        if (pull.length() > 0.5) pull = pull.normalize().scale(0.5);
        Vec3 v = pull.add(side.normalize().scale(sway));
        if (t instanceof Player) {
            t.setDeltaMovement(v.x, t.getDeltaMovement().y, v.z);
            t.hurtMarked = true;
        } else {
            double y = m.y - t.getBbHeight() * 0.5;
            // falling with it, the catch goes down in its jaws; on rock it is never pushed into the ground
            t.setPos(m.x, surface() == null ? y : Math.max(t.getY(), y), m.z);
            t.setDeltaMovement(Vec3.ZERO);
            if (t instanceof Mob mob) mob.getNavigation().stop();
        }
        if (stateTicks % 20 == 0) {
            t.hurt(damageSources().mobAttack(this), t instanceof Player ? SHAKE_PLAYER : SHAKE_PREY);
            playSound(ERSounds.MOSSBACK_SHAKE.get(), 1.0F, 0.85F + random.nextFloat() * 0.3F);
        }
    }

    private void release(boolean backOff) {
        LivingEntity t = heldRef;
        if (t == null && held() instanceof LivingEntity le) t = le;
        if (t != null) {
            AttributeInstance speed = t.getAttribute(Attributes.MOVEMENT_SPEED);
            int id = t.getId();
            boolean heldByAnother = !t.level().getEntitiesOfClass(MossbackEntity.class, t.getBoundingBox().inflate(6),
                    m -> m != this && m.heldId() == id).isEmpty();
            if (speed != null && !heldByAnother) speed.removeModifier(HELD_SLOW);
        }
        heldRef = null;
        entityData.set(DATA_HELD, -1);
        if (backOff) {
            Vec3 back = lookDir().scale(-0.35);
            setDeltaMovement(back.x, onFloor() ? 0.25 : back.y, back.z);
            toState(RECOIL, 30);
        }
    }

    private void afterKill(LivingEntity t) {
        setTarget(null);
        if (t instanceof Player) { toState(ROAM, 0); return; }
        hunger = 20 * 60 * (3 + random.nextInt(4));
        if (isRoamer() && !carrying() && t.getType().is(PREY)) {
            // a roamer takes its catch home to the den: the body goes (what it drops already fell where it died), and
            // the catch is drawn in its jaws instead (MossbackRenderer)
            setCarried(EntityType.getKey(t.getType()).toString());
            t.discard();
            trip = RETURN;
            toState(CARRY, 0);
            return;
        }
        toState(EAT, MEAL_TICKS);
    }

    private void recoil(@Nullable LivingEntity t) {
        if (t != null && stateTicks < 10) {
            Vec3 away = position().subtract(t.position());
            if (away.lengthSqr() > 1.0E-4 && canSteer()) {
                away = away.normalize().scale(0.12);
                setDeltaMovement(away.x, getDeltaMovement().y, away.z);
            }
        }
        if (stateTicks < stateLength) return;
        if (t == null) toState(ROAM, 0);
        else if (canSee(t)) toState(CHASE, 0);
        else toState(SEARCH, 0);
    }

    private void search(@Nullable LivingEntity t) {
        long now = level().getGameTime();
        // finding you again is noticing you: a player sneaking in hiding stays hidden unless it comes close
        if (t != null && notices(t)) { lastSeen = t.position(); lastSeenTime = now; startChase(); return; }
        if (now - lastSeenTime > GIVE_UP_TICKS || lastSeen == null) { giveUp(); return; }
        // a guard never searches beyond its leash
        if (isGuard() && lastSeen.distanceToSqr(den.getX() + 1.0, den.getY(), den.getZ() + 1.0) > (double) GUARD_LEASH * GUARD_LEASH) { giveUp(); return; }
        PathNavigation nav = getNavigation();
        if (stateTicks == 1) nav.moveTo(lastSeen.x, lastSeen.y, lastSeen.z, SEARCH_SPEED);
        else if (nav.isDone() && stateTicks % 30 == 0) {
            // look about where it lost you, a few steps either way
            Vec3 at = lastSeen.add(random.nextInt(9) - 4, 0, random.nextInt(9) - 4);
            nav.moveTo(at.x, at.y, at.z, SEARCH_SPEED);
        }
        if (tickCount % 5 == 0) {
            LivingEntity seen = scan();
            if (seen != null) { setTarget(seen); lastSeen = seen.position(); lastSeenTime = now; startChase(); }
        }
    }

    private void giveUp() {
        setTarget(null);
        lastSeen = null;
        toState(ROAM, 0);
    }

    private void flee() {
        setTarget(null);
        ignoreRivalsUntil = level().getGameTime() + 600;
        toState(RECOIL, 40);
        if (home != null) getNavigation().moveTo(home.getX() + 1.0, home.getY(), home.getZ() + 1.0, CHASE_SPEED);
    }

    private void eat() {
        getNavigation().stop();
        if (stateTicks % 25 == 0) playSound(SoundEvents.GENERIC_EAT, 0.8F, 0.6F);
        if (stateTicks > 20 && tickCount % 5 == 0) {
            // eating, it still turns on a player close by
            for (Player p : level().players()) {
                if (huntable(p) && p.distanceToSqr(this) < 36 && notices(p)) { notice(p, false); return; }
            }
        }
        if (stateTicks >= stateLength) {
            if (carrying()) finishMeal();
            toState(ROAM, 0);
        }
    }

    /**
     * The catch it brought home is eaten, leaving nothing (since 0.32.4, Taran's card pick: its bones once went among
     * the den's scraps), and a roamer rests before going out again.
     */
    private void finishMeal() {
        setCarried("");
        // its guard died while it ate: it takes the guard's place now, rather than after another foray
        if (nearDen(HOME_NEAR) && calledHome) MossbackDen.arrivedHome(this);
        if (!isRoamer()) return;
        // one with a hunting ground that ate out in the caves (it lost its way home) goes back to hunting there
        if (groundAt != null && !nearDen(DIRECT_HOME)) backToGround();
        else restAtHome(400 + random.nextInt(800));
    }

    /** Out in the caves away from home, it goes back to its hunting ground (no trail from the den any more). */
    private void backToGround() {
        trip = OUT;
        forayTicks = 0;
        crumbs.clear();
        inGround = inReachOfGround(position(), MossbackGrounds.STRAY_OUT);
        travelBest = Double.MAX_VALUE;
        travelStall = 0;
        strandAt = travelBestAt = null;
    }

    private void restAtHome(int ticks) {
        trip = AT_HOME;
        restTicks = ticks;
        crumbs.clear();
    }

    /**
     * It lets go of the catch it carries (to fight, or because it was hurt): it is gone. At the den a roamer rests; on
     * the way home it goes back to hunting.
     */
    private void dropCatch() {
        if (!carrying()) return;
        boolean atDen = nearDen(HOME_NEAR);
        setCarried("");
        if (isRoamer() && trip == RETURN && !calledHome) {
            if (atDen) restAtHome(200 + random.nextInt(400));
            else if (groundAt != null) backToGround();
            else trip = OUT;
        }
    }

    // --- home

    /**
     * Back to the den, with a catch or without: along its crumbs in reverse, a path to each in turn, skipping one it
     * cannot reach; within {@link #DIRECT_HOME} of the den, straight to it. With no crumbs (a roamer set down in its
     * hunting ground, which has never walked from the den) it goes by one of the den's doors: greedy legs across the
     * caves to the door's line, going round sideways when those stop getting it nearer, then along the line in. With
     * none of that, greedy legs towards the den itself.
     */
    private void headHome(boolean withCatch) {
        if (withCatch && !carrying()) { toState(HOME, 0); return; }        // nothing in its jaws after all
        if (den == null) {
            // no den to go to any more: it eats where it is
            if (carrying()) toState(EAT, MEAL_TICKS);
            else toState(ROAM, 0);
            return;
        }
        if (tickCount % 5 == 0 && spot(true)) return;
        Vec3 goal = new Vec3(den.getX() + 1.0, den.getY(), den.getZ() + 1.0);
        Vec3 at = position();
        if (Mth.square(at.x - goal.x) + Mth.square(at.z - goal.z) < 2.5 * 2.5 && Math.abs(at.y - goal.y) < 2.0) { arriveHome(); return; }
        double toDen = at.distanceTo(goal);
        // no trail from the den to follow, and far from it: it works out a way home through the caves, standing still
        // to get its bearings a second or two; if there is none it can find, by one of the den's doors
        if (crumbs.size() <= 1 && !approach && toDen > DIRECT_HOME) {
            if (route == null && routeTries < ROUTE_TRIES) startRoute(false);
            if (route != null && !routeOut) { getNavigation().stop(); return; }
            if (crumbs.size() <= 1) doorHome();
        }
        // past any crumb it now stands near (and every later one: the trail behind it)
        if (crumbs.reached(nodeX(), nodeY(), nodeZ(), 3.0)) {
            crumbFails = 0; denFails = 0; legGoal = null; homeLost = 0; lostBest = Double.MAX_VALUE;
            if (approach) { approach = false; homeBest = Double.MAX_VALUE; homeStall = 0; }
        }
        // by a door: across the caves to the nearest point of the door's line first
        Vec3 doorAt = null;
        if (approach) {
            if (crumbs.size() <= 1) approach = false;
            else {
                BlockPos c = lastCrumb();
                doorAt = new Vec3(c.getX() + 1.0, c.getY(), c.getZ() + 1.0);
                if (at.distanceTo(doorAt) < DOOR_NEAR) {
                    approach = false;
                    doorAt = null;
                    lostBest = Double.MAX_VALUE;
                    homeLost = 0;
                    homeBest = Double.MAX_VALUE;
                    homeStall = 0;
                }
            }
        }
        double toGoal = doorAt != null ? at.distanceTo(doorAt) : toDen;
        if (toGoal < lostBest - 4.0) { lostBest = toGoal; homeLost = 0; }
        PathNavigation nav = getNavigation();
        // stuck a while close to home (a ledge it cannot get down from, say), with no way on: near enough
        Path way = nav.getPath();
        boolean noWay = nav.isDone() || nav.isStuck() || (way != null && !way.canReach());
        if (++homeLost > HOME_NEAR_TICKS && toDen < HOME_NEAR && noWay) { arriveHome(); return; }
        if (homeLost > LOST_TICKS) { lostOnWayHome(); return; }
        double speed = carrying() ? CARRY_SPEED : HOME_SPEED;
        if (!nav.isDone() && !nav.isStuck() && stateTicks - legStart < 200) return;      // on its way (a fresh look every ten seconds)
        // a path used up at once (it stands at the end of the nearest it can get) waits a moment before the next
        if (stateTicks - legStart < 10) return;
        if (nav.isStuck()) nav.stop();
        // the last leg ended short of its goal: a crumb missed twice is skipped, and the next one tried
        if (legGoal != null) {
            if (legGoal.equals(den)) denFails++;
            else if (!crumbs.isEmpty() && legGoal.equals(lastCrumb()) && ++crumbFails >= 2) { crumbs.pop(); crumbFails = 0; }
        }
        legStart = stateTicks;
        // the first crumb is the den itself: once only that is left, the greedy legs below take over
        BlockPos target = toDen < DIRECT_HOME && denFails < 3 ? den : doorAt == null && crumbs.size() > 1 ? lastCrumb() : null;
        if (target != null) {
            legGoal = target;
            Path p = nav.createPath(target.offset(1, 0, 1), 1);
            if (p != null) nav.moveTo(p, speed);         // no way at all from here: missed, and counted on the next look
            return;
        }
        legGoal = null;
        Vec3 aim = doorAt != null ? doorAt : goal;
        if (toGoal < homeBest - 2.0) { homeBest = toGoal; homeStall = 0; }
        else homeStall++;
        Vec3 to = aim;
        if (homeStall >= 2) {
            Vec3 side = sideLeg(aim);
            if (side != null) to = side;
            homeStall = 0;
            denFails = 0;
        }
        nav.moveTo(to.x, to.y, to.z, speed);
    }

    /**
     * Whether the cave it stands in is more than a pocket ({@link MossbackGrounds#ROOMY}): a roamer set down as the caves
     * were made can find the cave sealed round it by what grew there after (the rig found one, 0.38.4). Sealed in, it
     * can never hunt nor go home: it leaves, when no one is near to see it go, and its den brings out another.
     */
    private void checkRoom() {
        roomChecked = true;
        CaveRoute.Goal nowhere = new CaveRoute.Goal() {
            @Override public boolean reached(int x, int y, int z) { return false; }
            @Override public double estimate(int x, int y, int z) { return 0.0; }
        };
        int x = nodeX(), y = nodeY(), z = nodeZ();
        CaveRoute r = new CaveRoute(ClimbNodeEvaluator.routeCells(level()), x, y, z, nowhere, x - 48, y - 48, z - 48, x + 48, y + 48, z + 48,
                MossbackGrounds.ROOMY);
        r.step(MossbackGrounds.ROOMY + 1);
        sealed = r.cutOff();
    }

    /**
     * Sets to work out a way through the caves from where it stands ({@link CaveRoute}): home to its den, or out into its
     * hunting ground (within three quarters of its reach of the middle, and its height band). A little of it each tick
     * ({@link #routeTick}).
     */
    private void startRoute(boolean out) {
        if (out ? groundAt == null : den == null) return;
        CaveRoute.Cells cells = ClimbNodeEvaluator.routeCells(level());
        int floor = level().getMinBuildHeight();
        route = out ? CaveRoute.toward(cells, nodeX(), nodeY(), nodeZ(), groundAt.getX(), groundAt.getY(), groundAt.getZ(),
                MossbackGrounds.RADIUS * 0.75, MossbackGrounds.BAND, floor)
                : CaveRoute.toward(cells, nodeX(), nodeY(), nodeZ(), den.getX(), den.getY(), den.getZ(), 2.5, 2, floor);
        routeOut = out;
        if (!out) routeTries++;
    }

    /**
     * A little more of the way it is working out, its share of {@link #ROUTE_NODES_ALL} this tick. Found, the way home
     * becomes its trail from the den (crumbs at least {@link #ROUTE_SPACING} apart), the way out its way out; none found,
     * it goes by its den's door as before.
     */
    private void routeTick() {
        long now = level().getGameTime();
        if (now != routeBudgetTick) { routeBudgetTick = now; routeBudgetLeft = ROUTE_NODES_ALL; }
        int n = Math.min(ROUTE_NODES, routeBudgetLeft);
        if (n <= 0) return;
        routeBudgetLeft -= n;
        int before = route.expanded();
        CaveRoute.Status s = route.step(n);
        ROUTE_BOXES.addAndGet(route.expanded() - before);
        if (s == CaveRoute.Status.RUNNING) return;
        CaveRoute r = route;
        boolean out = routeOut;
        route = null;
        (s == CaveRoute.Status.FOUND ? ROUTES_FOUND : ROUTES_NONE).incrementAndGet();
        BlockPos goal = out ? groundAt : den;
        if (goal == null || (out ? trip != OUT : trip != RETURN)) return;
        // the way runs from the goal's end back to where it stood; with none found, as far towards the goal as it can
        // see, if that brings it a good deal nearer (and the goal is not cut off from its cave altogether)
        int[] path = r.path();
        if (s != CaveRoute.Status.FOUND && !r.cutOff()) {
            double[] near = r.nearest();
            double here = out ? Math.hypot(getX() - goalX(goal), getZ() - goalZ(goal)) : position().distanceTo(Vec3.atLowerCornerOf(goal));
            double there = out ? Math.hypot(near[0] + 1.0 - goalX(goal), near[2] + 1.0 - goalZ(goal))
                    : new Vec3(near[0], near[1], near[2]).distanceTo(Vec3.atLowerCornerOf(goal));
            if (there < here - ROUTE_GAIN) path = r.partialPath();
        }
        int[] pts = path.length >= 6 ? CaveRoute.points(path, ROUTE_SPACING, Breadcrumbs.MAX - 1) : null;
        if (out) {
            if (pts == null) { if (den != null) wayOutByDoor(); return; }
            way.clear();                                    // its ground's end first, as a way walked home is kept
            for (int i = 0; i < pts.length; i += 3) way.append(pts[i], pts[i + 1], pts[i + 2]);
            wayGoal = null;
            wayFails = 0;
            return;
        }
        if (r.cutOff()) {
            // its cave does not meet its den's: it cannot go home from here, and eats its catch where it is
            routeTries = ROUTE_TRIES;
            if (state() == CARRY || state() == HOME) lostOnWayHome();
            return;
        }
        if (pts == null) { routeTries = ROUTE_TRIES; return; }     // nothing nearer it can see: by its den's door
        crumbs.start(den.getX(), den.getY(), den.getZ());        // the den first, as a trail walked out is kept
        for (int i = 0; i < pts.length; i += 3) crumbs.append(pts[i], pts[i + 1], pts[i + 2]);
        approach = false;
        legGoal = null;
        crumbFails = denFails = homeStall = 0;
        homeBest = Double.MAX_VALUE;
        homeLost = 0;
        lostBest = Double.MAX_VALUE;
    }

    private static double goalX(BlockPos g) { return g.getX() + 0.5; }
    private static double goalZ(BlockPos g) { return g.getZ() + 0.5; }

    /**
     * With no trail of its own from the den, it goes home by one of the den's doors ({@link MossbackDen#doors}: its
     * gate's ramp, its link to the rifts): its trail becomes the door's line from the den out to the point of it nearest
     * where it stands, which it makes for across the caves first. The nearest door first; after losing its way by one,
     * the next. None where the den itself lies nearer than any door.
     */
    private void doorHome() {
        List<int[]> doors = MossbackDen.doors(level(), den);
        if (doors.isEmpty()) return;
        int n = doors.size();
        double[] near = new double[n];
        int[] at = new int[n];
        Integer[] order = new Integer[n];
        for (int d = 0; d < n; d++) {
            int[] l = doors.get(d);
            near[d] = Double.MAX_VALUE;
            for (int k = 0; k < l.length / 3; k++) {
                double dist = position().distanceTo(new Vec3(l[3 * k] + 1.0, l[3 * k + 1], l[3 * k + 2] + 1.0));
                if (dist < near[d]) { near[d] = dist; at[d] = k; }
            }
            order[d] = d;
        }
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(d -> near[d]));
        int pick = order[Math.floorMod(doorTry, n)];
        if (near[pick] >= position().distanceTo(new Vec3(den.getX() + 1.0, den.getY(), den.getZ() + 1.0))) return;
        int[] l = doors.get(pick);
        crumbs.start(den.getX(), den.getY(), den.getZ());
        for (int k = 0; k <= at[pick]; k++) crumbs.append(l[3 * k], l[3 * k + 1], l[3 * k + 2]);
        approach = true;
        homeBest = Double.MAX_VALUE;
        homeStall = 0;
    }

    private BlockPos lastCrumb() {
        int i = crumbs.size() - 1;
        return new BlockPos(crumbs.x(i), crumbs.y(i), crumbs.z(i));
    }

    /** A leg off to one side of the way to {@code goal}, to get round whatever stopped it going straight. */
    @Nullable
    private Vec3 sideLeg(Vec3 goal) {
        double base = Math.atan2(goal.z - getZ(), goal.x - getX());
        for (int i = 0; i < 8; i++) {
            double a = base + (random.nextBoolean() ? 1 : -1) * Math.toRadians(50 + random.nextInt(80));
            double len = 12 + random.nextInt(9);
            Vec3 v = walkableNear(BlockPos.containing(getX() + Math.cos(a) * len, getY() + random.nextInt(9) - 4, getZ() + Math.sin(a) * len));
            if (v != null) return v;
        }
        return spotNear(blockPosition(), 12, 4);
    }

    private void resetHoming() {
        routeTries = 0;
        legGoal = null;
        legStart = -10;
        crumbFails = denFails = homeStall = 0;
        homeBest = Double.MAX_VALUE;
        homeLost = 0;
        lostBest = Double.MAX_VALUE;
    }

    /**
     * {@link #LOST_TICKS} on the way home without getting anywhere: it has lost the way. It eats what it carries where
     * it stands. A roamer with a hunting ground then goes back to hunting there, and tries another of its den's doors
     * next time; any other leaves its family to roam on alone, and the den brings out another in its place a day later.
     */
    private void lostOnWayHome() {
        getNavigation().stop();
        boolean meal = carrying();
        approach = false;
        if (hasGround()) {
            doorTry++;
            calledHome = false;                    // called home, it tries again at its next check-in
            if (meal) { toState(EAT, MEAL_TICKS); return; }        // the meal over, back to its ground (finishMeal)
            backToGround();
            toState(ROAM, 0);
            return;
        }
        MossbackDen.lizardStrayed(this);
        becomeStray();
        if (meal) toState(EAT, MEAL_TICKS);
        else toState(ROAM, 0);
    }

    /**
     * At the den: a catch is eaten there; a roamer rests; one called home may find it is the guard now. A roamer with a
     * hunting ground keeps the way it walked home, to walk back out by.
     */
    private void arriveHome() {
        getNavigation().stop();
        MossbackDen.arrivedHome(this);
        crumbs.clear();
        approach = false;
        if (groundAt != null && homeTrail.size() >= 2) way.copyFrom(homeTrail);
        homeTrail.clear();
        if (carrying()) { toState(EAT, MEAL_TICKS); return; }
        if (isRoamer()) restAtHome(200 + random.nextInt(400));
        toState(ROAM, 0);
    }

    // ------------------------------------------------------------------------------------------------ damage

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (isInvulnerableTo(source)) return false;
        Entity attacker = source.getEntity();
        throatHit = false;
        // where the blow came from: the arrow or rune that struck, else whoever struck
        Vec3 from = source.getSourcePosition();
        if (from == null && attacker != null) from = attacker.position();
        if (state() == REAR && from != null) {
            Vec3 to = from.subtract(position());
            if (to.lengthSqr() > 1.0E-4 && to.normalize().dot(lookDir()) > 0.3) {
                amount *= THROAT_MULTIPLIER;
                throatHit = true;
            }
        }
        float before = getHealth();
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide && isAlive()) {
            if (state() == GRAB && attacker != null && attacker.getId() == heldId()) grabDamage += Math.max(0.0F, before - getHealth());
            // a throat hit spoils the lunge, except a timed light swing's (0.12.0: only a strong attack stops a strike;
            // a light one still lands on the throat for its extra damage, and the lunge comes all the same)
            // (a strong one has already stopped it: see interrupt)
            Swordplay.Landing swing = attacker instanceof ServerPlayer sp ? Swordplay.landing(sp) : null;
            if (throatHit && swing == null && state() == REAR) {
                toState(RECOIL, 25);
                playSound(ERSounds.MOSSBACK_HURT.get(), 1.5F, 1.3F);
            }
            // a plated player who strikes it is fought all the same, until it loses them (0.29.0)
            if (attacker instanceof Player p) grudge.struck(p.getUUID(), level().getGameTime());
            if (attacker instanceof LivingEntity le && le != this && huntable(le) && !denMate(le) && !le.getType().is(IGNORES)
                    && state() != GRAB && getTarget() != le && (getTarget() == null || !(getTarget() instanceof Player))) {
                dropCatch();                       // hurt while it carries its catch home: it lets go and fights
                setTarget(le);
                lastSeen = le.position();
                lastSeenTime = level().getGameTime();
                byte s = state();
                if (s == ROAM || s == WAIT || s == EAT || s == SEARCH || s == CARRY || s == HOME || s == SNAP) {
                    chaseFrom = blockPosition();
                    startChase();
                }
            }
        }
        return hurt;
    }

    /** Whether the last blow it took landed on its throat (for runes that pay back on a weak spot). */
    public boolean lastHitWasThroat() { return throatHit; }

    // ------------------------------------------------------------------------------------------------ WindUp

    @Override
    public boolean windingUp() { return !level().isClientSide && state() == REAR; }

    /** A strong attack caught it rearing: the strike is dropped and it backs off a moment once it stops reeling. */
    @Override
    public void interrupt(LivingEntity by) {
        toState(RECOIL, 10);
        playSound(ERSounds.MOSSBACK_HURT.get(), 1.5F, 0.8F);
    }

    /** One of its own family (they share the den as home), or of the family one of them left: kin never fight. */
    private boolean denMate(Entity e) {
        if (!(e instanceof MossbackEntity m)) return false;
        BlockPos mine = den != null ? den : kinDen, theirs = m.den != null ? m.den : m.kinDen;
        if (mine != null && mine.equals(theirs)) return true;
        // the same den gate's family (a roamer set down in its ground knows its den only by its gate at first)
        long a = familyGate();
        return a >= 0 && a == m.familyGate();
    }

    @Override
    public void die(DamageSource source) {
        if (!level().isClientSide) {
            release(false);
            setCarried("");
            MossbackDen.lizardDied(this);
        }
        super.die(source);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide) {
            release(false);
            if (watch != null) { watch.drop(this); watch = null; }
            // taken out of the level without dying (Peaceful, the void, another dimension): it leaves its family
            if ((reason == RemovalReason.DISCARDED || reason == RemovalReason.CHANGED_DIMENSION) && !isDeadOrDying()) MossbackDen.lizardGone(this);
        }
        super.remove(reason);
    }

    // ------------------------------------------------------------------------------------------------ sounds

    @Override
    protected SoundEvent getAmbientSound() {
        byte s = state();
        // silent while it lies in wait; otherwise you hear it coming
        if ((s == WAIT && ambushing) || s == EAT) return null;
        return ERSounds.MOSSBACK_CALL.get();
    }

    @Override public int getAmbientSoundInterval() { return 140; }
    @Override protected float getSoundVolume() { return 1.6F; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return ERSounds.MOSSBACK_HURT.get(); }
    @Override protected SoundEvent getDeathSound() { return ERSounds.MOSSBACK_DEATH.get(); }
    /** Its steps are its feet's own: each foot sounds as it lands (see {@link #footfall}), not the box's walk. */
    @Override protected void playStepSound(BlockPos pos, BlockState state) { }

    // ------------------------------------------------------------------------------------------------ life

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, MobSpawnType reason,
                                        @Nullable SpawnGroupData data, @Nullable CompoundTag tag) {
        if (isColdPlace(level, blockPosition())) setVariant(FROST);
        if (home == null) home = blockPosition();
        return super.finalizeSpawn(level, difficulty, reason, data, tag);
    }

    public static boolean isColdPlace(ServerLevelAccessor level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "frost_fern_grotto")))
                || biome.is(ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, "frozen_rootvaults")))
                || biome.value().coldEnoughToSnow(pos);
    }

    @Override public boolean removeWhenFarAway(double distance) { return false; }
    @Override public boolean canBeLeashed(Player player) { return false; }
    /** It holds its breath twice as long as a player (it surfaces long before that). */
    @Override public int getMaxAirSupply() { return 600; }
    @Override public int getMaxHeadYRot() { return 50; }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte("Variant", variant());
        if (den != null) tag.put("Den", NbtUtils.writeBlockPos(den));
        if (kinDen != null) tag.put("KinDen", NbtUtils.writeBlockPos(kinDen));
        if (home != null) tag.put("Home", NbtUtils.writeBlockPos(home));
        tag.putInt("Hunger", hunger);
        // the synced catch and the trip are not saved with the state (it reloads roaming, and goes on from there)
        if (carrying()) tag.putString("Carry", carried());
        if (role != null) tag.putString("Role", role.name());
        tag.putByte("Trip", trip);
        tag.putInt("Foray", forayTicks);
        tag.putInt("Rest", restTicks);
        tag.putBoolean("CalledHome", calledHome);
        if (!crumbs.isEmpty()) tag.putIntArray("Crumbs", crumbs.toArray());
        // its hunting ground and the ways between it and the den (0.38.4)
        if (ground != 0 && groundAt != null) {
            tag.putLong("Ground", ground);
            tag.put("GroundAt", NbtUtils.writeBlockPos(groundAt));
            tag.putBoolean("InGround", inGround);
            if (strandAt != null) tag.put("StrandAt", NbtUtils.writeBlockPos(strandAt));
        }
        if (denGuessed) tag.putBoolean("DenGuessed", true);
        if (gate >= 0) tag.putLong("Gate", gate);
        if (!way.isEmpty()) tag.putIntArray("Way", way.toArray());
        if (!homeTrail.isEmpty()) tag.putIntArray("HomeTrail", homeTrail.toArray());
        if (approach) tag.putBoolean("Approach", true);
        if (doorTry != 0) tag.putInt("DoorTry", doorTry);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setVariant(tag.getByte("Variant"));
        den = tag.contains("Den") ? NbtUtils.readBlockPos(tag.getCompound("Den")) : null;
        kinDen = tag.contains("KinDen") ? NbtUtils.readBlockPos(tag.getCompound("KinDen")) : null;
        home = tag.contains("Home") ? NbtUtils.readBlockPos(tag.getCompound("Home")) : den;
        hunger = tag.getInt("Hunger");
        setCarried(tag.getString("Carry"));
        try {
            role = tag.contains("Role") ? DenRegistry.Role.valueOf(tag.getString("Role")) : null;
        } catch (IllegalArgumentException e) {
            role = null;                           // its den tells it again at its next check-in
        }
        trip = tag.getByte("Trip");
        forayTicks = tag.getInt("Foray");
        restTicks = tag.getInt("Rest");
        calledHome = tag.getBoolean("CalledHome");
        crumbs.fromArray(tag.getIntArray("Crumbs"));
        ground = tag.getLong("Ground");
        groundAt = ground != 0 && tag.contains("GroundAt") ? NbtUtils.readBlockPos(tag.getCompound("GroundAt")) : null;
        if (groundAt == null) ground = 0;
        inGround = tag.getBoolean("InGround");
        strandAt = groundAt != null && tag.contains("StrandAt") ? NbtUtils.readBlockPos(tag.getCompound("StrandAt")) : null;
        denGuessed = tag.getBoolean("DenGuessed");
        gate = tag.contains("Gate") ? tag.getLong("Gate") : -1;
        way.fromArray(tag.getIntArray("Way"));
        homeTrail.fromArray(tag.getIntArray("HomeTrail"));
        approach = tag.getBoolean("Approach");
        doorTry = tag.getInt("DoorTry");
    }

    /** For /depths mossback: what it is doing. */
    public String describe() {
        byte s = state();
        Direction d = surface();
        return (s >= 0 && s < STATE_NAMES.length ? STATE_NAMES[s] : "?") + (s == WAIT ? (ambushing ? " (still)" : " (going)") : "")
                + " on " + (d == null ? "nothing" : d == Direction.DOWN ? "floor" : d == Direction.UP ? "ceiling" : "wall " + d.getName())
                + ", health " + Math.round(getHealth()) + ", target " + (getTarget() == null ? "none" : getTarget().getName().getString())
                + ", den " + (den == null ? "none" : den.toShortString()) + family() + (carrying() ? ", carrying " + carried() : "")
                + (rushing() ? ", rushing" : "") + (com.explorationremix.combat.Stagger.reeling(this) ? ", reeling" : "")
                + ", hunger " + hunger / 20 + "s" + motionNote();
    }

    /** How it is moving, for {@link #describe}: in water or in the air, wedged, and where its path leads next. */
    private String motionNote() {
        StringBuilder b = new StringBuilder();
        if (isInWater()) b.append(String.format(java.util.Locale.ROOT, ", in water %.2f deep", getFluidHeight(FluidTags.WATER)));
        if (airborne()) b.append(", falling");
        if (getMoveControl() instanceof ClimbMoveControl mc && mc.wedged() > 0) b.append(", wedged ").append(mc.wedged());
        PathNavigation nav = getNavigation();
        Path p = nav.getPath();
        if (p == null || p.isDone()) b.append(", no path");
        else {
            net.minecraft.core.Vec3i n = p.getNextNodePos();
            b.append(", next ").append(n.getX()).append(' ').append(n.getY()).append(' ').append(n.getZ())
                    .append(" (").append(p.getNextNodeIndex()).append('/').append(p.getNodeCount())
                    .append(p.canReach() ? "" : ", short").append(nav.isStuck() ? ", stuck" : "").append(')');
        }
        return b.toString();
    }

    /** Its place in its family, for {@link #describe}. */
    private String family() {
        if (den == null) return "";
        if (role == null) return " (no role yet)";
        if (role == DenRegistry.Role.GUARD) return " (guard)";
        int far = (int) Math.round(Math.sqrt(position().distanceToSqr(den.getX() + 1.0, den.getY(), den.getZ() + 1.0)));
        String where = switch (trip) {
            case OUT -> groundAt == null ? "out " + forayTicks / 20 + "s of " + FORAY_TICKS / 20 + "s"
                    : inGround ? "hunting in its ground" : travelStall >= 8 ? "hunting where it got to on its way out"
                    : route != null && routeOut ? "working out its way out to its ground (" + route.expanded() + " looked at)"
                    : "walking out to its ground (" + way.size() + " crumbs of its way left)";
            case RETURN -> (calledHome ? "called home" : "heading home") + (route != null && !routeOut ? ", working out its way ("
                    + route.expanded() + " looked at)" : approach ? " by a door of its den" : "");
            default -> restTicks > 0 ? "resting " + restTicks / 20 + "s more" : "about to go out";
        };
        String g = groundAt == null ? "" : String.format(java.util.Locale.ROOT, ", its ground's middle %d %d %d (%.0f blocks off across, %d up or down)",
                groundAt.getX(), groundAt.getY(), groundAt.getZ(), Math.hypot(getX() - groundAt.getX() - 0.5, getZ() - groundAt.getZ() - 0.5),
                nodeY() - groundAt.getY());
        return " (roamer, " + where + ", " + far + " blocks from " + (denGuessed ? "its gate's landing, its den not known yet" : "it") + g
                + ", " + crumbs.size() + " crumbs, " + way.size() + " on its way out)";
    }

    public void forceState(byte s, int length) {
        if ((s == CARRY || s == HOME) && isRoamer()) trip = RETURN;
        toState(s, length);
    }

    /** For /depths mossback catch: a roamer is given a catch (as if it had just killed one) and heads home with it. */
    public boolean giveCatch(EntityType<?> type) {
        if (!isRoamer()) return false;
        release(false);
        setTarget(null);
        setCarried(EntityType.getKey(type).toString());
        trip = RETURN;
        toState(CARRY, 0);
        return true;
    }

    /**
     * For /depths mossback hold: it holds a catch of kind {@code id} up in its jaws, still, for {@code ticks}, as after a
     * snap (and then goes on as after one).
     */
    public void holdCatch(String id, int ticks) {
        release(false);
        setTarget(null);
        getNavigation().stop();
        setCarried(id);
        toState(SNAP, ticks);
    }

    /** For /depths mossback foray: a roamer sets out on a foray now, whatever it was doing. */
    public boolean sendOut() {
        if (!isRoamer()) return false;
        release(false);
        setTarget(null);
        setCarried("");
        calledHome = false;
        startForay();
        toState(ROAM, 0);
        return true;
    }

    /** For /depths mossback freeze: holds it still where it is, gravity off, in the state it is in (for pictures). */
    public void setFrozen(boolean f) {
        frozen = f;
        if (f) setNoGravity(true);
        else setNoGravity(surface() != null && surface() != Direction.DOWN);
    }
    public boolean frozen() { return frozen; }

    /** For /depths mossback put: sets it on a rock face, heading along {@code fwd}, and freezes it there (for pictures). */
    public void pose(Vec3 pos, Direction rock, Vec3 fwd) {
        moveTo(pos.x, pos.y, pos.z, getYRot(), 0.0F);
        setDeltaMovement(Vec3.ZERO);
        entityData.set(DATA_SURFACE, (byte) rock.get3DDataValue());
        forward = fwd.normalize();
        entityData.set(DATA_FORWARD, new Vector3f((float) forward.x, (float) forward.y, (float) forward.z));
        if (rock == Direction.DOWN) { setYRot((float) (Mth.atan2(fwd.z, fwd.x) * Mth.RAD_TO_DEG) - 90.0F); yBodyRot = getYRot(); yHeadRot = getYRot(); }
        setFrozen(true);
    }

    // ------------------------------------------------------------------------------------------------ client

    @Override
    public void tick() {
        if (level().isClientSide && FarSight.unseen(this)) {
            // far out of sight of this client (0.38.1): its body is laid out afresh when it comes back, as on first sight
            body = null;
            return;
        }
        super.tick();
        if (level().isClientSide) clientTick();
        else if (isAlive()) {
            if (airTicks > 0) airDist += Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
            updateForward();
            entityData.set(DATA_CROUCH, state() == WAIT && ambushing);
            if (watch != null && !watch.tick(this)) watch = null;
            traceTick();
        }
    }

    /** For /depths mossback trace: logs what it does every 4 ticks for {@code ticks} (0 stops). */
    public void trace(int ticks) {
        traceUntil = ticks <= 0 ? 0 : level().getGameTime() + ticks;
    }

    private void traceTick() {
        if (traceUntil == 0 || level().getGameTime() % 4 != 0) return;
        if (level().getGameTime() > traceUntil) { traceUntil = 0; return; }
        LivingEntity t = getTarget();
        double moved = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
        Direction d = surface();
        ExplorationRemix.LOGGER.info(String.format(java.util.Locale.ROOT, "[mossback trace] #%d t %d %s%s on %s at %.2f %.2f %.2f, moved %.3f a tick%s",
                getId(), level().getGameTime(), STATE_NAMES[Math.max(0, Math.min(STATE_NAMES.length - 1, state()))], rushing() ? " (rushing)" : "",
                d == null ? "nothing" : d.getName(), getX(), getY(), getZ(), moved,
                t == null ? "" : String.format(java.util.Locale.ROOT, ", quarry %s %.1f off%s%s", t.getName().getString(), Math.sqrt(t.distanceToSqr(this)),
                        canSee(t) ? ", in sight" : ", out of sight", sneaking(t) ? " sneaking" : "")));
    }

    /**
     * For /depths mossback sight: what it makes of {@code t}, in words: how far its eyes are from t's, how many degrees
     * round from the way it looks, sneaking or not, rock between or not, and whether it sees it (as it keeps track of
     * what it hunts) and would notice it (a first sight).
     */
    public String sightOf(LivingEntity t) {
        Vec3 to = t.getEyePosition().subtract(eyes());
        double dist = to.length();
        double off = dist < 1.0E-4 ? 0.0 : Math.toDegrees(Math.acos(Mth.clamp(to.scale(1.0 / dist).dot(lookDir()), -1.0, 1.0)));
        boolean open = level().clip(new ClipContext(eyes(), t.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS;
        return String.format(java.util.Locale.ROOT, "%.1f blocks off, %.0f degrees round from its look (it sees %.0f each way, %.0f blocks; anything within %.0f any way), %s, %s: it %s you, and %s",
                dist, off, SIGHT_SIDE, SIGHT, NEAR, sneaking(t) ? "sneaking (seen within " + (int) SIGHT_SNEAK + ", no near sense)" : "not sneaking",
                open ? "nothing between" : "rock between", canSee(t) ? "sees" : "does not see", notices(t) ? "would notice you" : "would not notice you");
    }

    /** For /depths mossback watch: logs how it gets on for {@code ticks} (0 stops); with {@code roam} it keeps on the move. */
    public void watch(int ticks, boolean roam, boolean hunt) {
        if (watch != null) watch.drop(this);
        watch = ticks > 0 ? new MossbackWatch(this, ticks, roam, hunt) : null;
        if (watch == null && state() == CHASE && getTarget() == null) toState(ROAM, 0);
    }

    /** For /depths mossback replay: walks to {@code goal} (hunting it, or roaming there) for at most {@code ticks}, watched. */
    public void replay(Vec3 goal, boolean chase, int ticks) {
        watch(ticks, true, true);
        watch.goal = goal;
        watch.chase = chase;
    }

    /**
     * Watched hunting (/depths mossback watch ... hunt): it chases a spot as it would its quarry, a fresh path every half
     * second at its hunting pace; once there (or after half a minute), the spot moves on 10 to 24 blocks.
     */
    private void watchHunt(MossbackWatch w) {
        PathNavigation nav = getNavigation();
        if (w.goal != null) {
            // a replay: to the one goal, a fresh path every half second hunting, or whenever the last ran out roaming
            byte want = w.chase ? CHASE : ROAM;
            if (state() != want) toState(want, 0);
            if (Mth.square(getX() - w.goal.x) + Mth.square(getZ() - w.goal.z) < 1.5 * 1.5 && Math.abs(getY() - w.goal.y) < 1.0) {
                if (w.arrivedAt < 0) w.arrivedAt = w.ticks();
                nav.stop();
                return;
            }
            if ((w.chase && w.decoyTicks % 10 == 0) || nav.isDone()) {
                Path p = nav.createPath(BlockPos.containing(w.goal), w.chase ? 1 : 0);
                if (p != null) nav.moveTo(p, w.chase ? CHASE_SPEED : ROAM_SPEED);
            }
            w.decoyTicks++;
            return;
        }
        if (state() != CHASE) toState(CHASE, 0);
        w.decoyTicks++;
        if (w.decoy == null || position().distanceToSqr(w.decoy) < 2.5 * 2.5 || w.decoyTicks > 600) {
            Vec3 next = null;
            for (int i = 0; i < 12 && next == null; i++) {
                Vec3 v = spotNear(blockPosition(), 24, 6);
                if (v != null && v.distanceToSqr(position()) > 10 * 10) next = v;
            }
            if (next == null) return;
            w.decoy = next;
            w.decoyTicks = 0;
            nav.stop();
        }
        if (w.decoyTicks % 10 == 1 || nav.isDone()) {
            Path p = nav.createPath(BlockPos.containing(w.decoy), 1);
            if (p != null) nav.moveTo(p, CHASE_SPEED);
        }
    }

    public boolean watched() { return watch != null; }

    private void clientTick() {
        glowO = glow; jawO = jaw; rearO = rear; frillO = frill; windupO = windup;
        windupTicks = state() == REAR ? windupTicks + 1 : 0;
        snapTicks = state() == SNAP ? snapTicks + 1 : 0;
        windup = windupTicks == 0 ? Math.max(0.0F, windup - 0.34F) : Math.min(1.0F, windupTicks / (float) REAR_TICKS);
        byte s = state();
        double moved = Math.sqrt(Mth.square(getX() - xo) + Mth.square(getY() - yo) + Mth.square(getZ() - zo));
        boolean lit = moved > 0.012 || s == ALERT || s == REAR || s == LUNGE || s == GRAB || s == DROP || s == SNAP || isDeadOrDying();
        if (isDeadOrDying()) lit = deathTime < 10;
        glow = lit ? Math.min(1.0F, glow + 0.25F) : Math.max(0.0F, glow - 0.035F);
        float jawT = switch (s) {
            case REAR -> 0.6F;
            case LUNGE -> 1.0F;
            case GRAB -> 0.3F + 0.12F * Mth.sin(tickCount * 0.9F);
            case ALERT -> 0.3F;
            case EAT -> 0.25F + 0.2F * Mth.sin(tickCount * 0.45F);
            case CARRY -> 0.22F;                      // a little open round the catch in its jaws
            case SNAP -> snapTicks <= SNAP_BITE ? 1.0F : 0.22F;   // wide at the bat, then shut on it
            default -> 0.0F;
        };
        if (carrying()) jawT = Math.max(jawT, 0.22F);
        // a snap is quick: the jaws and the lunge of its head come at once
        jaw += (jawT - jaw) * (s == SNAP ? 0.7F : 0.35F);
        float rearT = s == REAR ? 1.0F : s == ALERT ? 0.35F : s == SNAP ? (snapTicks <= SNAP_BITE + 2 ? 0.9F : SNAP_HOLD_REAR) : 0.0F;
        rear += (rearT - rear) * (s == SNAP ? 0.6F : 0.3F);
        float frillT = (s == ALERT || s == REAR || s == LUNGE || s == GRAB || s == CHASE || s == DROP || s == SNAP) ? 1.0F : 0.0F;
        frill += (frillT - frill) * 0.25F;
        crouchO = crouch;
        if (!crouchKnown) {
            crouchKnown = true;
            if (crouched()) crouch = crouchO = 1.0F;
        }
        if (crouched() && !isDeadOrDying()) crouch = Math.min(1.0F, crouch + CROUCH_SINK);
        else if (!isDeadOrDying()) {
            // up at once to hiss, strike or run at what hurt it; slower to get up and move on
            boolean springs = s == ALERT || s == CHASE || s == REAR || s == LUNGE || s == DROP || s == GRAB || s == SNAP;
            crouch = Math.max(0.0F, crouch - (springs ? CROUCH_SPRING : CROUCH_RISE));
        }

        orientation();
        // its body: while it is drawn, or near enough to a player to be heard
        if (body != null && tickCount - drawnAt > BODY_KEEP && level().getNearestPlayer(this, BODY_HEAR) == null) body = null;
        else if (body != null || level().getNearestPlayer(this, BODY_HEAR) != null) tickBody();
    }

    /** Client: its belly to its rock, its head the way it goes, both eased (outright the first time). */
    private void orientation() {
        Direction d = surface();
        atStep = stepAt(d);
        Vec3 upT = d == null || atStep ? new Vec3(0, 1, 0) : Vec3.atLowerCornerOf(d.getOpposite().getNormal());
        Vector3f sf = entityData.get(DATA_FORWARD);
        Vec3 want;
        if (d == Direction.DOWN || d == null || atStep) {
            want = Vec3.directionFromRotation(0, yBodyRot);
            clientLead = Vec3.directionFromRotation(0, getYRot());
        } else {
            want = new Vec3(sf.x, sf.y, sf.z);
            clientLead = want;
        }
        if (!oriented) {
            oriented = true;
            clientUp = upT;
            clientForward = want;
        }
        if (clientUp.dot(upT) < -0.99) clientUp = clientUp.add(clientForward.cross(clientUp).scale(0.3));   // roll over, keeping its heading
        clientUp = clientUp.lerp(upT, 0.35);
        if (clientUp.lengthSqr() < 1.0E-4) clientUp = upT;
        clientUp = clientUp.normalize();
        if (clientForward.dot(want) < -0.99) clientForward = clientForward.add(clientUp.cross(clientForward).scale(0.3));
        clientForward = clientForward.lerp(want, 0.3);
        Vec3 f = clientForward.subtract(clientUp.scale(clientForward.dot(clientUp)));
        if (f.lengthSqr() < 1.0E-4) f = Vec3.directionFromRotation(0, yBodyRot);
        f = f.subtract(clientUp.scale(f.dot(clientUp)));
        if (f.lengthSqr() < 1.0E-4) f = Math.abs(clientUp.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
        clientForward = f.normalize();
    }

    /**
     * Client: whether its box, off its floor clinging to a wall or to nothing, is at a step rather than on a wall or in
     * the air (a floor within reach under it, any wall beside it no higher than a step over that floor).
     */
    private boolean stepAt(@Nullable Direction d) {
        if (d == Direction.DOWN || d == Direction.UP || isInWater()) return false;
        // touching nothing and dropping fast, it is falling, not coming down a step
        if (d == null && yo - getY() > STEP_FALL) return false;
        if (bodyTerrain == null) bodyTerrain = new LevelTerrain(level());
        int side = d == null ? Steps.NONE : switch (d) {
            case WEST -> Steps.WEST;
            case EAST -> Steps.EAST;
            case NORTH -> Steps.NORTH;
            default -> Steps.SOUTH;
        };
        AABB b = getBoundingBox();
        return Steps.at(bodyTerrain, b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, side);
    }

    /**
     * Client: its body for drawing this frame, laid out on the spot if it has none (just come into sight, or never
     * ticked yet). Drawing it keeps it.
     */
    public MossbackBody drawnBody() {
        drawnAt = tickCount;
        if (body == null) {
            if (!oriented) orientation();
            tickBody();
        }
        return body;
    }

    /** Client: moves its body on a tick (laying it out afresh when it is new, or was put somewhere new). */
    private void tickBody() {
        if (bodyDrive == null) {
            bodyDrive = new MossbackBody.Drive();
            bodyRock = new TerrainPatch();
            if (bodyTerrain == null) bodyTerrain = new LevelTerrain(level());
            bodyBounds = new int[6];
        }
        if (body == null) {
            body = new MossbackBody(MossbackRig.shared().spec);
            body.setFootfalls(this::footfall);
        }
        MossbackBody.Drive in = bodyDrive;
        in.x = getX(); in.y = getY() + getBbHeight() / 2.0; in.z = getZ();
        in.halfWidth = getBbWidth() / 2.0; in.halfHeight = getBbHeight() / 2.0;
        in.up.set(clientUp.x, clientUp.y, clientUp.z);
        in.forward.set(clientForward.x, clientForward.y, clientForward.z);
        in.lead.set(clientLead.x, clientLead.y, clientLead.z);
        byte s = state();
        // off the rock for a tick or two (cresting a wall's top) it keeps its footing, and at a step for as long as it
        // takes; leaping, dropping or falling longer it lets go
        bodyAir = surface() == null && !atStep ? bodyAir + 1 : 0;
        if (isDeadOrDying()) in.mode = MossbackBody.Mode.DEAD;
        // swimming: afloat, or in water deeper than it wades (as the server swims it); a film of spring water is floor
        else if (isInWater() && (surface() == null || getFluidHeight(FluidTags.WATER) > getFluidJumpThreshold())) in.mode = MossbackBody.Mode.WATER;
        else if (s == LUNGE || s == DROP || bodyAir > BODY_AIR_GRACE) in.mode = MossbackBody.Mode.AIR;
        else in.mode = MossbackBody.Mode.GROUND;
        in.rear = rear;
        in.crouch = crouch;
        in.hurry = s == CHASE;
        in.step = atStep && in.mode == MossbackBody.Mode.GROUND;
        int[] b = bodyBounds;
        body.bounds(in, b);
        bodyRock.build(bodyTerrain, b[0], b[1], b[2], b[3], b[4], b[5]);
        body.tick(bodyRock, in);
    }

    /** Client: a foot lands (Taran's pick: a soft step for each one), a little louder trotting, the hind feet a little deeper. */
    private void footfall(MossbackBody.Foot foot, boolean trotting, double speed) {
        if (isSilent()) return;
        float volume = trotting ? 0.4F : 0.28F;
        float pitch = (foot.leg.front ? 1.0F : 0.9F) * (0.9F + random.nextFloat() * 0.2F);
        level().playLocalSound(foot.at.x, foot.at.y, foot.at.z, ERSounds.MOSSBACK_STEP.get(), getSoundSource(), volume, pitch, false);
    }

    public float glow(float pt) { return Mth.lerp(pt, glowO, glow); }
    public float jaw(float pt) { return Mth.lerp(pt, jawO, jaw); }
    public float rear(float pt) { return Mth.lerp(pt, rearO, rear); }
    public float frill(float pt) { return Mth.lerp(pt, frillO, frill); }
    public float windup(float pt) { return Mth.lerp(pt, windupO, windup); }
    public float crouch(float pt) { return Mth.lerp(pt, crouchO, crouch); }
    /** Client: it shakes the bat it has just snapped (as it thrashes a catch it holds, briefly). */
    public boolean shakingCatch() { return state() == SNAP && snapTicks > SNAP_BITE && snapTicks <= SNAP_BITE + SNAP_SHAKE; }
}
