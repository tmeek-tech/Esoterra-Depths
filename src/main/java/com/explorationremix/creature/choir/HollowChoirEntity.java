package com.explorationremix.creature.choir;

import com.explorationremix.combat.Poise;
import com.explorationremix.combat.WindUp;
import com.explorationremix.combat.guard.Guard;
import com.explorationremix.combat.guard.GuardRules;
import com.explorationremix.combat.guard.GuardedBlows;
import com.explorationremix.combat.swing.Swordplay;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.world.feature.ChoirArena;
import com.explorationremix.world.terrain.ChoirSites;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.entity.PartEntity;
import org.joml.Vector3d;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * The Hollow Choir (the remake, 0.26.5): the Deep Dark's boss, called into its own sunken arena ({@link ChoirSites}) by
 * three keys taken from three ancient cities. A six-legged beast of bone and sculk, ten blocks long, with a pale bone
 * mask for a face, a cage of ribs over a heart of light, two front legs that end in long blades, and a crest of bone
 * pipes along its back that it sings through. It drops out of the dark onto the dais when it is called, and it never
 * leaves its bowl.
 *
 * <p>The fight is a duel (Taran's card picks). Every hit on it hurts it a little; what wins is breaking it open. Each
 * blow it strikes is wound up long enough to read ({@link ChoirActs}), and a blow struck with a blade, its jaw or its
 * tail can be parried as it lands: the Choir is thrown back off the blade, can't strike for a second, and cracks. A
 * strong attack or a jump attack landing in a wind-up spoils the blow and cracks it too, a jump attack cracks it
 * whenever it lands (more the further the player came down onto it), and a charge into a pillar cracks it. Cracked
 * through, it crashes down onto its keel with its ribs sprung open, and for five seconds its heart takes triple.
 *
 * <p>Three phases, a third of its health each, and each turn of phase is a song: it rears and sings, the braziers of
 * one ring go out and the sculk comes further out over the floor ({@link ChoirSummon#dress}). The second phase brings
 * its charge, which smashes the pillars it meets (they are put back after) and leaves it dazed, and its song in two
 * rings; the third brings the bloom. Up on the seats it reaches up with a blade or draws you down with its breath; from
 * the seats you can jump down onto its back.
 *
 * <p>Lose, and nothing is spent: the Choir goes, the arena is put back as it was and the three keys stay in their
 * sockets, so the next try costs nothing. This class runs the fight on the server, and keeps for the player's own game
 * the walking body it draws ({@link ChoirBody}); the boxes a sword strikes are laid on both sides from the same frame
 * the body is drawn on ({@link ChoirFrame}).
 */
public class HollowChoirEntity extends Monster implements WindUp, GuardedBlows {
    // ------------------------------------------------------------------------------------------------------ numbers
    /** Its health, a third of it a phase. Tuned for diamond gear and a few runes: about five minutes. */
    public static final float HEALTH = 960;
    /** Phase borders, as a share of the health. */
    public static final float PHASE2 = 2 / 3F, PHASE3 = 1 / 3F;
    /**
     * What a blow on each part counts for: anywhere on its body, its head, its head while it lies low (a slam's
     * landing, dazed), and once it is cracked open, its chest (where the heart is) and the rest of it.
     */
    public static final float BODY = 0.4F, HEAD = 0.75F, HEAD_LOW = 1.5F, HEART = 3.0F, OPEN_BODY = 0.6F;
    /** How much crack breaks it open, by phase. */
    public static final float[] CRACK_MAX = {100, 110, 120};
    /**
     * What cracks it: a parry, a spoiled wind-up, a jump attack (and more for each block a player came down onto it), a
     * charge into a pillar, and a share of every hit's damage (twice that on its head, twice again while it lies low).
     */
    public static final float CRACK_PARRY = 25, CRACK_SPOIL = 22, CRACK_JUMP = 12, CRACK_PLUNGE = 24, CRACK_PILLAR = 40,
            CRACK_HIT = 0.3F;
    /** A crack nobody adds to for this long closes again, this much a tick. */
    public static final int CRACK_HOLD = 100;
    public static final float CRACK_FADE = 0.03F;
    /** Walking: how fast (blocks a tick) and how fast it turns (degrees a tick), by phase; how near it comes. */
    static final double[] WALK = {0.14, 0.17, 0.20};
    static final float[] TURN = {4.5F, 5.0F, 5.5F};
    static final double CLOSE = 5.5;
    /** Its middle stays this far inside the edge of the fighting floor. */
    static final double FLOOR_IN = 3.0;
    /** Its body, for keeping out of the pillars: from its hips to its chest's front, this thick either side. */
    static final double BACK_REACH = 2.6, FRONT_REACH = 3.2, GIRTH = 1.3;
    /** The rest after each blow, by phase. */
    static final int[] REST = {20, 14, 10};
    /** Nobody within this far of the dais for this long and the fight is let go. */
    public static final double KEEP = ChoirSites.RIM_R + 6;
    public static final int LEAVE_TICKS = 100;
    /** How often it strikes dumb any shrieker that has come into range since ({@link ChoirSummon#hush}). */
    private static final int HUSH_EVERY = 100;
    /** What it gives up: about twenty levels' worth of experience. */
    public static final int XP = 1400;
    /** It falls into the arena from this high at most, and this hard (blocks a tick, each tick). */
    public static final double DROP = 18, GRAVITY = 0.08;
    /** How long its death takes: it sings its last, falls, and the light goes out of it. */
    public static final int DEATH_TICKS = ChoirActs.DEATH_TICKS;

    // ------------------------------------------------------------------------------------------------------ the parts
    public static final int P_HEAD = 0, P_CHEST = 1, P_BELLY = 2, P_HIPS = 3, P_TAIL = 4, P_CREST = 5, PARTS = 6;
    public static final String[] PART_NAMES = {"head", "chest", "belly", "hips", "tail", "crest"};
    /** Each part's box: width and height (blocks). */
    static final float[][] PART_SIZE = ChoirFrame.BOX_SIZE;

    private static final EntityDataAccessor<Byte> DATA_PHASE =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.BYTE);
    /** The act: its number in the low five bits, the side a blow is struck from (set: its left), held by the dev tools. */
    private static final EntityDataAccessor<Byte> DATA_ACT =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> DATA_ACT_TICK =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.INT);
    /** The dais's middle and the bowl's floor, which everything else is measured from. */
    private static final EntityDataAccessor<Vector3f> DATA_DAIS =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.VECTOR3);
    /** The arena's own turn, and the ceiling over it. */
    private static final EntityDataAccessor<Float> DATA_TURN =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_TOP =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.FLOAT);
    /** A blow's mark, from the dais's middle at the bowl's floor: where a stab or a slam comes down, a charge's end. */
    private static final EntityDataAccessor<Vector3f> DATA_MARK =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.VECTOR3);
    /** Its head turned off its body (radians, toward its left). */
    private static final EntityDataAccessor<Float> DATA_AIM =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.FLOAT);
    /** How near it is to cracking: 0 to 255 of its whole crack. */
    private static final EntityDataAccessor<Byte> DATA_CRACK =
            SynchedEntityData.defineId(HollowChoirEntity.class, EntityDataSerializers.BYTE);

    private final ServerBossEvent bar = new ServerBossEvent(
            Component.translatable("entity.explorationremix.hollow_choir"), BossEvent.BossBarColor.BLUE,
            BossEvent.BossBarOverlay.PROGRESS);

    private final Part[] parts = new Part[PARTS];
    /** Laid out each tick on both sides, for its parts' boxes and its blows. */
    private final ChoirFrame frame = new ChoirFrame(ChoirSpec.shared());
    private final ChoirActs.Pose framePose = new ChoirActs.Pose();
    private final Vector3d tv = new Vector3d();

    // ---- the server's fight
    private int cellX, cellZ;
    @Nullable private ChoirSites.Site site;
    @Nullable private ChoirArena.Stump[] stumps;
    private boolean siteLooked;
    private int phase = 1, act = ChoirActs.STALK, actTicks, side = 1, rest = 10, lastBlow = -1, awayTicks, dazedFor;
    private float crack;
    private int crackIdle;
    private double markX, markY, markZ;
    /** The charge's lane (a unit direction along the floor), and the way a parry throws it back. */
    private double laneX, laneZ, backX, backZ;
    private float aim;
    private double fallSpeed;
    private int knockedAt = -100;
    /** Who each ring of a song (or the one stroke of any other blow) has struck already. */
    private final List<Set<UUID>> struck = List.of(new HashSet<>(), new HashSet<>());
    /** The blow landing on a player now, for a raised sword's sake ({@link GuardedBlows}). */
    @Nullable private Player striking;
    @Nullable private Vec3 strikingFrom;
    private boolean parried;
    private boolean lost;
    /** Dev tools: the fight held still; to be held again once the blow in play is over; a blow staged in a while. */
    private boolean frozen, holdAfter;
    private int devKind, devIn;
    /**
     * What stands in a song's way: for each slice of the floor round where it sings, how far out the nearest solid
     * thing is. Both sides work it out from the blocks as the first ring leaves, so the gap a player sees in a ring
     * behind a pillar is the gap it leaves.
     */
    public final float[] songWall = new float[ChoirActs.SLICES];
    public double songX, songZ;

    { java.util.Arrays.fill(songWall, Float.MAX_VALUE); }

    // ---- what the player's game keeps for the drawing (nothing here is the server's)
    @Nullable private ChoirBody body;
    /** The act's own clock as it was last heard, and a tick before, for the drawing to ease between. */
    public float actTime, actTimeO;
    private int actSeen = -1;
    /** A blow landing on it, fading; how full its crack is, eased. */
    public float flinch, flinchO, crackShown, crackShownO;
    /** The sculk lit by the bloom in play, as the player's game found it. */
    public final List<BlockPos> bloomTiles = new ArrayList<>();
    private boolean wallsFound, tilesFound, seen;
    private int hurtSeen;
    private final ChoirActs.Pose bodyPose = new ChoirActs.Pose();

    public HollowChoirEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        for (int i = 0; i < PARTS; i++) parts[i] = new Part(this, i);
        setId(getId());
        xpReward = XP;
        setNoGravity(true);
        noPhysics = true;
        setPersistenceRequired();
        bar.setDarkenScreen(false);
        bar.setCreateWorldFog(false);
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, HEALTH)
                .add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0)
                .add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_PHASE, (byte) 1);
        entityData.define(DATA_ACT, (byte) ChoirActs.STALK);
        entityData.define(DATA_ACT_TICK, 0);
        entityData.define(DATA_DAIS, new Vector3f());
        entityData.define(DATA_TURN, 0F);
        entityData.define(DATA_TOP, 0F);
        entityData.define(DATA_MARK, new Vector3f());
        entityData.define(DATA_AIM, 0F);
        entityData.define(DATA_CRACK, (byte) 0);
    }

    @Override
    protected void registerGoals() {
        // no goals: its turns are its own (customServerAiStep), and it walks the floor by its own rules
    }

    // ------------------------------------------------------------------------------------------------ what it is

    /** Sets the fight up on an arena: high over the dais, falling, facing whoever called it. */
    public void settle(ChoirSites.Site site, double ceil, @Nullable Player by) {
        this.site = site;
        siteLooked = true;
        cellX = site.cellX();
        cellZ = site.cellZ();
        entityData.set(DATA_DAIS, new Vector3f((float) site.x(), (float) site.floorY(), (float) site.z()));
        entityData.set(DATA_TURN, (float) site.turn());
        entityData.set(DATA_TOP, (float) ceil);
        double drop = Math.max(0, Math.min(DROP, ceil - site.floorY() - 8));
        float yaw = by == null ? (float) Math.toDegrees(site.turn()) : yawTo(by.getX() - site.x(), by.getZ() - site.z());
        moveTo(site.x(), site.floorY() + 1 + drop, site.z(), yaw, 0);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        start(drop > 0.5 ? ChoirActs.FALL : ChoirActs.ENTER);
    }

    public int phase() { return entityData.get(DATA_PHASE); }

    public int act() { return entityData.get(DATA_ACT) & 31; }

    /** The side the blow in play is struck from: +1 its left, -1 its right. */
    public int side() { return (entityData.get(DATA_ACT) & 0x20) != 0 ? 1 : -1; }

    /** True while the dev tools hold the act still at one tick of its clock, for a picture. */
    public boolean held() { return (entityData.get(DATA_ACT) & 0x80) != 0; }

    public int actTick() { return entityData.get(DATA_ACT_TICK); }

    public float aim() { return entityData.get(DATA_AIM); }

    /** How full its crack is, 0 to 1. */
    public float crackLevel() { return (entityData.get(DATA_CRACK) & 0xFF) / 255F; }

    public float top() { return entityData.get(DATA_TOP); }

    public float turn() { return entityData.get(DATA_TURN); }

    public double daisX() { return entityData.get(DATA_DAIS).x; }

    public double daisZ() { return entityData.get(DATA_DAIS).z; }

    /** The bowl's floor: the top block's y (it stands a block over it). */
    public int floorY() { return Math.round(entityData.get(DATA_DAIS).y); }

    /** A blow's mark in the world. */
    public Vec3 mark() {
        Vector3f m = entityData.get(DATA_MARK);
        return new Vec3(daisX() + m.x, floorY() + m.y, daisZ() + m.z);
    }

    /** True while its head lies low and open: a slam's landing, dazed. Both sides, from what is synced. */
    public boolean headLow() {
        int a = act(), t = actTick(), w = ChoirActs.wind(ChoirActs.SLAM, phase());
        return a == ChoirActs.DAZED || (a == ChoirActs.SLAM && t >= w + ChoirActs.SLAM_FALL
                && t < w + ChoirActs.SLAM_FALL + ChoirActs.SLAM_LOW);
    }

    /** True while it lies cracked open, its heart bare. */
    public boolean open() { return act() == ChoirActs.CRACKED && actTick() >= ChoirActs.CRASH; }

    /** True while nothing can touch it: falling in, landing, turning a phase, dying. */
    public boolean untouchable() {
        int a = act();
        return a == ChoirActs.FALL || a == ChoirActs.ENTER || a == ChoirActs.PHASE || isDeadOrDying();
    }

    // ------------------------------------------------------------------------------------------- the body's parts

    @Override public boolean isMultipartEntity() { return true; }

    @Override public PartEntity<?>[] getParts() { return parts; }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (parts != null) for (int i = 0; i < parts.length; i++) if (parts[i] != null) parts[i].setId(id + i + 1);
    }

    /** Its signs are drawn over the whole bowl, and its body is ten blocks long. */
    @Override
    public AABB getBoundingBoxForCulling() {
        double r = ChoirSites.RIM_R + 2;
        double x = daisX(), z = daisZ();
        if (x == 0 && z == 0) return getBoundingBox().inflate(8);
        return new AABB(x - r, floorY() - 2, z - r, x + r, Math.max(getY() + 9, floorY() + 12), z + r);
    }

    @Override public boolean isPickable() { return false; }

    @Override public boolean isPushable() { return false; }

    @Override protected void doPush(Entity e) { }

    @Override public boolean canBeCollidedWith() { return false; }

    @Override public boolean isNoGravity() { return true; }

    @Override protected boolean canRide(Entity e) { return false; }

    @Override public boolean canChangeDimensions() { return false; }

    @Override public boolean removeWhenFarAway(double d) { return false; }

    /**
     * The Choir stays on Peaceful. Vanilla takes every {@link Monster} off the world the tick the difficulty goes to
     * Peaceful, which for a summoned boss means the three keys are spent and the fight is gone with them; it is the one
     * thing in the mod a player goes looking for a fight with, so it is theirs to start and to finish whatever the
     * difficulty says (and a fresh test server starts on Peaceful).
     */
    @Override protected boolean shouldDespawnInPeaceful() { return false; }

    // --------------------------------------------------------------------------------------------------- the fight

    @Override
    public void tick() {
        super.tick();
        setDeltaMovement(Vec3.ZERO);
        // on both sides, from the same frame: a player's own game picks what a swing strikes from where the parts
        // stand in its own world
        layFrame();
        placeParts();
        if (level().isClientSide) clientTick();
        else if (isDeadOrDying()) setAct(ChoirActs.DEATH, deathTime);
    }

    @Override
    protected void customServerAiStep() {
        if (entityData.get(DATA_TOP) == 0) { discard(); return; }
        bar.setProgress(getHealth() / getMaxHealth());
        if (devIn > 0 && --devIn == 0) devAct(devKind);
        if (frozen) { setAct(act, actTicks); return; }
        if (act != ChoirActs.FALL && act != ChoirActs.ENTER && letGo()) return;
        if (tickCount % HUSH_EVERY == 0) ChoirSummon.hush(this);
        fadeCrack();
        actTicks++;
        switch (act) {
            case ChoirActs.FALL -> fall();
            case ChoirActs.ENTER -> enter();
            case ChoirActs.STALK -> stalk();
            case ChoirActs.RECOIL -> recoil();
            case ChoirActs.CRACKED -> {
                if (actTicks == ChoirActs.CRASH) ChoirSummon.crash(this);
                if (actTicks >= ChoirActs.length(act, phase)) start(ChoirActs.RISE);
            }
            case ChoirActs.RISE -> {
                if (actTicks >= ChoirActs.RISE_TICKS) settleDown(10);
            }
            case ChoirActs.DAZED -> {
                if (actTicks >= dazedFor) settleDown(REST[ph()]);
            }
            case ChoirActs.STALL -> {
                if (actTicks >= ChoirActs.STALL_TICKS) settleDown(6);
            }
            case ChoirActs.PHASE -> phaseStep();
            default -> {
                if (ChoirActs.blow(act)) blowStep();
                else settleDown(10);
            }
        }
        steerAim();
        setAct(act, actTicks);
    }

    private int ph() { return Mth.clamp(phase, 1, 3) - 1; }

    /** Nobody left in the bowl, or everybody dead: put the arena back and go, with the keys still in their sockets. */
    private boolean letGo() {
        Player near = nearestFighter();
        awayTicks = near == null ? awayTicks + 1 : 0;
        if (awayTicks < LEAVE_TICKS) return false;
        lost = true;
        ChoirSummon.give(this, false);
        discard();
        return true;
    }

    /**
     * The player nearest the dais who is in the fight, or null when nobody is: both who it hunts and whether anyone is
     * left to fight. A spectator is nobody; a creative player counts, so a fight called with the dev tools stands.
     */
    @Nullable
    private Player nearestFighter() {
        Player best = null;
        double bd = KEEP * KEEP, cx = daisX(), cz = daisZ();
        for (Player p : level().players()) {
            if (p.isSpectator() || !p.isAlive()) continue;
            if (p.distanceToSqr(cx, floorY() + 2, cz) > KEEP * KEEP) continue;
            double d = p.distanceToSqr(getX(), getY() + 2, getZ());
            if (d < bd || best == null) { bd = d; best = p; }
        }
        return best;
    }

    /** The arena's broken pillars, which it walks round and its charge smashes. */
    ChoirArena.Stump[] stumps() {
        if (stumps == null) {
            ChoirSites.Site s = site();
            stumps = s == null ? new ChoirArena.Stump[0] : ChoirArena.stumps(s);
        }
        return stumps;
    }

    /** The arena it fights in: looked up once (after a reload too). */
    @Nullable
    ChoirSites.Site site() {
        if (!siteLooked && !level().isClientSide) {
            siteLooked = true;
            site = ChoirSummon.siteAt(level(), BlockPos.containing(daisX(), floorY(), daisZ()));
        }
        return site;
    }

    // ---- coming down when it is called

    private void fall() {
        fallSpeed = Math.min(1.6, fallSpeed + GRAVITY);
        double y = getY() - fallSpeed, floor = floorY() + 1;
        if (y <= floor) {
            setPos(getX(), floor, getZ());
            start(ChoirActs.ENTER);
            ChoirSummon.land(this);
            return;
        }
        setPos(getX(), y, getZ());
    }

    private void enter() {
        if (actTicks == ChoirActs.LAND + ChoirActs.LAND_RISE) playOwn(ERSounds.CHOIR_SONG.get(), 1.6F, 0.85F);
        if (actTicks >= ChoirActs.ENTER_TICKS) settleDown(10);
        else turnTo(nearestFighter(), TURN[0] * 0.5F);
    }

    // ---- walking and choosing

    /** Between blows: turn to whoever it hunts, walk in on them, and once it has rested, strike. */
    private void stalk() {
        Player p = nearestFighter();
        if (p == null) return;
        double dx = p.getX() - getX(), dz = p.getZ() - getZ(), d = Math.hypot(dx, dz);
        float want = yawTo(dx, dz);
        turnTo(want, TURN[ph()]);
        double err = Math.abs(Mth.wrapDegrees(want - getYRot()));
        boolean seats = onSeats(p);
        double close = seats ? 0.8 : CLOSE;
        double speed = 0;
        if (d < 2.6 && !seats) speed = -WALK[ph()] * 0.7;
        else if (d > close && err < 70) speed = WALK[ph()] * Math.cos(Math.toRadians(err)) * Mth.clamp((d - close) / 2.5, 0.35, 1);
        if (speed != 0) walk(speed);
        if (rest > 0) { rest--; return; }
        choose(p, d);
    }

    /**
     * Picks the next blow by where its quarry stands. In front and near, the blades for the most part, with its bite,
     * a slam and a ring of song; further off, its breath and its song, and from the second phase its charge; behind it,
     * the tail. Up on the seats it reaches up with a blade where it can and draws them down with its breath where it
     * can't. Under it, it comes down on them. No blow but the sweep comes twice running.
     */
    private void choose(Player p, double d) {
        double rel = relAngle(p.getX(), p.getZ());
        double up = p.getY() - (floorY() + 1);
        List<Integer> roll = new ArrayList<>();
        boolean seats = onSeats(p);
        if (d < 2.4 && !seats) {
            roll.add(ChoirActs.SLAM);
        } else if (seats) {
            if (Math.abs(rel) > 0.7) return;
            if (stabReaches(p.getX(), up, p.getZ())) { roll.add(ChoirActs.STAB); roll.add(ChoirActs.STAB); }
            roll.add(ChoirActs.BREATH);
            if (phase >= 3) roll.add(ChoirActs.BLOOM);
        } else if (Math.abs(rel) > 1.9) {
            if (d < 7.5) { roll.add(ChoirActs.TAIL); roll.add(ChoirActs.TAIL); }
            if (d < 7.5 && phase >= 2) roll.add(ChoirActs.SONG);
            if (roll.isEmpty()) return;
        } else if (Math.abs(rel) > 0.75) {
            // off to its side: it turns to face them first, unless they are right at its flank
            if (d < 5) roll.add(ChoirActs.SONG);
            else return;
        } else if (d < 7.8) {
            roll.add(ChoirActs.SWEEP);
            roll.add(ChoirActs.SWEEP);
            roll.add(ChoirActs.STAB);
            roll.add(ChoirActs.SLAM);
            if (d < 7.2) roll.add(ChoirActs.BITE);
            roll.add(ChoirActs.SONG);
            if (phase >= 3) roll.add(ChoirActs.BLOOM);
        } else {
            if (d < ChoirActs.BREATH_RANGE) roll.add(ChoirActs.BREATH);
            roll.add(ChoirActs.SONG);
            if (d < 9.5 && stabReaches(p.getX(), up, p.getZ())) roll.add(ChoirActs.STAB);
            if (phase >= 2) { roll.add(ChoirActs.CHARGE); roll.add(ChoirActs.CHARGE); }
            if (phase >= 3) roll.add(ChoirActs.BLOOM);
        }
        List<Integer> fresh = new ArrayList<>(roll);
        fresh.removeIf(k -> k != ChoirActs.SWEEP && k == lastBlow);
        if (!fresh.isEmpty()) roll = fresh;
        begin(roll.get(random.nextInt(roll.size())), p);
    }

    /** Whether a stab can come down where a player stands: near enough its shoulders, and not too high up the seats. */
    private boolean stabReaches(double x, double up, double z) {
        Vec3 sh = along(ChoirSpec.SHOULDER, 0);
        return Math.hypot(x - sh.x, z - sh.z) <= ChoirActs.STAB_REACH && up <= ChoirActs.STAB_UP;
    }

    /** True for a player up on the seats, the ramps or the rim walk. */
    private boolean onSeats(Player p) {
        return Math.hypot(p.getX() - daisX(), p.getZ() - daisZ()) > ChoirSites.SEAT_R0 - 0.4 || p.getY() > floorY() + 2.4;
    }

    /** Starts a blow at a player: its side, its mark and its first sound. */
    private void begin(int blow, @Nullable Player p) {
        start(blow);
        lastBlow = blow;
        for (Set<UUID> s : struck) s.clear();
        double rel = p == null ? 0 : relAngle(p.getX(), p.getZ());
        switch (blow) {
            case ChoirActs.SWEEP -> {
                side = rel >= 0 ? 1 : -1;
                playAt(along(2.5, side * 2.5), ERSounds.CHOIR_BLADE.get(), 1.0F, 0.9F);
            }
            case ChoirActs.STAB -> {
                Vec3 sh = along(ChoirSpec.SHOULDER, 0);
                double tx = p == null ? getX() + forward().x * 5 : p.getX(), tz = p == null ? getZ() + forward().z * 5 : p.getZ();
                double ty = p == null ? floorY() + 1 : groundUnder(p);
                double ox = tx - sh.x, oz = tz - sh.z, od = Math.hypot(ox, oz);
                if (od > ChoirActs.STAB_REACH) { tx = sh.x + ox / od * ChoirActs.STAB_REACH; tz = sh.z + oz / od * ChoirActs.STAB_REACH; }
                ty = Math.min(ty, floorY() + 1 + ChoirActs.STAB_UP);
                markAt(tx, ty, tz);
                side = relAngle(tx, tz) >= 0 ? 1 : -1;
                playAt(new Vec3(tx, ty + 3, tz), ERSounds.CHOIR_BLADE.get(), 1.1F, 0.75F);
            }
            case ChoirActs.SLAM -> {
                side = 1;
                markSlam(p != null && Math.hypot(p.getX() - getX(), p.getZ() - getZ()) < 2.4);
                playOwn(ERSounds.CHOIR_BREATH.get(), 0.7F, 1.35F);
            }
            case ChoirActs.BITE -> {
                side = 1;
                playAt(headPoint(), ERSounds.CHOIR_BREATH.get(), 0.6F, 1.7F);
            }
            case ChoirActs.TAIL -> {
                // it winds its tail up away from them, so it swings through them
                double behind = Math.atan2(Math.sin(rel), -Math.cos(rel));
                side = behind >= 0 ? -1 : 1;
                playAt(along(-4, 0), ERSounds.CHOIR_TAIL.get(), 0.7F, 0.8F);
            }
            case ChoirActs.BREATH -> {
                side = 1;
                playAt(headPoint(), ERSounds.CHOIR_BREATH.get(), 1.4F, 1.0F);
            }
            case ChoirActs.SONG -> {
                side = 1;
                java.util.Arrays.fill(songWall, Float.MAX_VALUE);
            }
            case ChoirActs.CHARGE -> {
                side = 1;
                double dx = p == null ? forward().x : p.getX() - getX(), dz = p == null ? forward().z : p.getZ() - getZ();
                double dl = Math.max(1e-6, Math.hypot(dx, dz));
                laneX = dx / dl;
                laneZ = dz / dl;
                Vec3 end = laneEnd();
                markAt(end.x, floorY() + 1, end.z);
                playOwn(ERSounds.CHOIR_CHARGE.get(), 1.6F, 1.0F);
            }
            case ChoirActs.BLOOM -> {
                side = 1;
                playOwn(ERSounds.CHOIR_BLOOM.get(), 1.4F, 1.0F);
            }
            default -> { }
        }
        setAct(act, 0);
    }

    /** One tick of the blow in play: its turn toward its quarry through the wind-up, its strike, its end. */
    private void blowStep() {
        int w = ChoirActs.wind(act, phase), t = actTicks;
        Player p = nearestFighter();
        // it keeps turning to its quarry through the first of the wind-up, and holds still for the last of it
        boolean turns = act != ChoirActs.CHARGE && act != ChoirActs.TAIL && act != ChoirActs.STAB && act != ChoirActs.BREATH;
        if (turns && t < w - ChoirActs.LOCK) turnTo(p, TURN[ph()] * 0.6F);
        switch (act) {
            case ChoirActs.SWEEP -> sweep(t);
            case ChoirActs.STAB -> {
                if (t == ChoirActs.strikeAt(act, phase)) stab();
            }
            case ChoirActs.SLAM -> {
                if (t < w - ChoirActs.LOCK) markSlam(markX == getX() && markZ == getZ());
                if (t == ChoirActs.strikeAt(act, phase)) slam();
            }
            case ChoirActs.BITE -> bite(t, w);
            case ChoirActs.TAIL -> tail(t);
            case ChoirActs.BREATH -> {
                for (int k = 0; k < ChoirActs.BREATH_TUGS.length; k++)
                    if (t == w + ChoirActs.BREATH_TUGS[k]) ChoirSummon.breath(this, headPoint(), getYRot() + (float) Math.toDegrees(aim), k);
            }
            case ChoirActs.SONG -> song(t, w);
            case ChoirActs.CHARGE -> {
                if (charge(t, w)) return;
            }
            case ChoirActs.BLOOM -> {
                if (t == w) ChoirSummon.bloom(this);
            }
            default -> { }
        }
        if (act == ChoirActs.CHARGE && t < w) {
            // through the wind-up it squares up to its lane, and is set on it for the last ticks
            float want = yawTo(laneX, laneZ);
            if (t >= w - ChoirActs.LOCK) setYaw(want);
            else turnTo(want, TURN[ph()] * 1.5F);
        }
        if (ChoirActs.blow(act) && actTicks >= ChoirActs.length(act, phase)) settleDown(REST[ph()]);
    }

    // ---- the blows

    private void sweep(int t) {
        int w = ChoirActs.wind(ChoirActs.SWEEP, phase);
        if (t <= w || t > w + ChoirActs.SWEEP_SPAN || !(level() instanceof ServerLevel sl)) return;
        if (t == w + 1) playAt(along(3, 0), ERSounds.CHOIR_SWING.get(), 1.4F, 0.95F + random.nextFloat() * 0.1F);
        Vec3 f = forward(), l = left();
        double px = getX() + f.x * ChoirActs.SWEEP_AHEAD, pz = getZ() + f.z * ChoirActs.SWEEP_AHEAD;
        int was = act;
        for (Player p : targets(sl)) {
            if (struck.get(0).contains(p.getUUID())) continue;
            double dx = p.getX() - px, dz = p.getZ() - pz, r = Math.hypot(dx, dz);
            double up = p.getY() - (floorY() + 1);
            if (r < ChoirActs.SWEEP_R0 - 0.4 || r > ChoirActs.SWEEP_R1 + 0.4 || up < -0.5 || up > ChoirActs.SWEEP_TOP) continue;
            double a = Math.atan2(dx * l.x + dz * l.z, dx * f.x + dz * f.z);
            if (!ChoirActs.sweepCrosses(phase, side, t, a)) continue;
            struck.get(0).add(p.getUUID());
            double ca = Math.cos(a), sa = Math.sin(a), br = Math.min(r, ChoirActs.SWEEP_BLADE);
            Vec3 from = new Vec3(px + (f.x * ca + l.x * sa) * br, floorY() + 2.0, pz + (f.z * ca + l.z * sa) * br);
            // thrown on the way the blade goes, and out from it
            double tx = (-f.x * sa + l.x * ca) * -side, tz = (-f.z * sa + l.z * ca) * -side;
            if (hit(p, ChoirActs.SWEEP, from, (tx * 0.8 + dx / r * 0.45) * 1.0, 0.35, (tz * 0.8 + dz / r * 0.45) * 1.0)) return;
            if (act != was) return;
        }
    }

    private void stab() {
        if (!(level() instanceof ServerLevel sl)) return;
        playAt(new Vec3(markX, markY, markZ), ERSounds.CHOIR_STRIKE.get(), 1.3F, 1.0F);
        ChoirSummon.stabFx(this, markX, markY, markZ);
        Vec3 sh = along(ChoirSpec.SHOULDER, 0);
        Vec3 from = new Vec3(markX + (sh.x - markX) * 0.35, markY + 2.6, markZ + (sh.z - markZ) * 0.35);
        int was = act;
        for (Player p : targets(sl)) {
            double dx = p.getX() - markX, dz = p.getZ() - markZ, r = Math.hypot(dx, dz);
            double up = p.getY() - markY;
            if (r > ChoirActs.STAB_R + 0.3 || up < -0.6 || up > 2.2) continue;
            double ox = p.getX() - sh.x, oz = p.getZ() - sh.z, od = Math.max(1e-6, Math.hypot(ox, oz));
            if (hit(p, ChoirActs.STAB, from, ox / od * 0.6, 0.3, oz / od * 0.6)) return;
            if (act != was) return;
        }
    }

    private void slam() {
        if (!(level() instanceof ServerLevel sl)) return;
        playAt(new Vec3(markX, markY, markZ), ERSounds.CHOIR_SLAM.get(), 1.6F, 1.0F);
        ChoirSummon.slamFx(this, markX, markY, markZ);
        Vec3 from = new Vec3(getX() + (markX - getX()) * 0.6, floorY() + 4.5, getZ() + (markZ - getZ()) * 0.6);
        int was = act;
        for (Player p : targets(sl)) {
            double dx = p.getX() - markX, dz = p.getZ() - markZ, r = Math.hypot(dx, dz);
            double up = p.getY() - markY;
            if (r > ChoirActs.SLAM_R + 0.3 || up < -0.6 || up > 1.0) continue;
            if (r < 1e-3) { dx = forward().x; dz = forward().z; r = 1; }
            if (hit(p, ChoirActs.SLAM, from, dx / r * 1.1, 0.45, dz / r * 1.1)) return;
            if (act != was) return;
        }
    }

    private void bite(int t, int w) {
        if (t <= w || t > w + ChoirActs.BITE_LUNGE || !(level() instanceof ServerLevel sl)) return;
        Vec3 before = jawPoint();
        Vec3 f = forward();
        walkOn(f.x * ChoirActs.BITE_LUNGE_BY / ChoirActs.BITE_LUNGE, f.z * ChoirActs.BITE_LUNGE_BY / ChoirActs.BITE_LUNGE);
        layFrame();
        Vec3 now = jawPoint();
        if (t == w + 1) playAt(now, ERSounds.CHOIR_BITE.get(), 1.2F, 1.0F);
        int was = act;
        for (Player p : targets(sl)) {
            if (struck.get(0).contains(p.getUUID())) continue;
            double d = segmentDistance(p.getX(), p.getZ(), before.x, before.z, now.x, now.z);
            if (d > ChoirActs.BITE_R + 0.3 || p.getY() > now.y + 0.5 || p.getY() + 1.8 < now.y - 2.5) continue;
            struck.get(0).add(p.getUUID());
            if (hit(p, ChoirActs.BITE, now, f.x * 0.8, 0.3, f.z * 0.8)) return;
            if (act != was) return;
        }
    }

    private void tail(int t) {
        int w = ChoirActs.wind(ChoirActs.TAIL, phase);
        if (t <= w || t > w + ChoirActs.TAIL_SPAN || !(level() instanceof ServerLevel sl)) return;
        if (t == w + 1) playAt(along(-4, 0), ERSounds.CHOIR_TAIL.get(), 1.3F, 1.0F);
        Vec3 f = forward(), l = left();
        double px = getX() - f.x * ChoirActs.TAIL_BEHIND, pz = getZ() - f.z * ChoirActs.TAIL_BEHIND;
        int was = act;
        for (Player p : targets(sl)) {
            if (struck.get(0).contains(p.getUUID())) continue;
            double dx = p.getX() - px, dz = p.getZ() - pz, r = Math.hypot(dx, dz);
            double up = p.getY() - (floorY() + 1);
            if (r < ChoirActs.TAIL_R0 - 0.4 || r > ChoirActs.TAIL_R1 + 0.4 || up < -0.5 || up > 2.4) continue;
            double a = Math.atan2(dx * l.x + dz * l.z, -(dx * f.x + dz * f.z));
            if (!ChoirActs.tailCrosses(phase, side, t, a)) continue;
            struck.get(0).add(p.getUUID());
            double ca = Math.cos(a), sa = Math.sin(a), br = Math.min(r, 4.0);
            // the tail's way at that angle, off straight behind: it swings from side to -side
            double wx = -f.x * ca + l.x * sa, wz = -f.z * ca + l.z * sa;
            Vec3 from = new Vec3(px + wx * br, floorY() + 1.6, pz + wz * br);
            double tx = (f.x * sa + l.x * ca) * -side, tz = (f.z * sa + l.z * ca) * -side;
            if (hit(p, ChoirActs.TAIL, from, tx * 1.2 + wx * 0.3, 0.4, tz * 1.2 + wz * 0.3)) return;
            if (act != was) return;
        }
    }

    private void song(int t, int w) {
        if (!(level() instanceof ServerLevel sl)) return;
        if (t == w - 1) {
            songX = getX();
            songZ = getZ();
            ChoirSummon.songWalls(level(), songX, floorY(), songZ, songWall);
        }
        // its song gathering, heard for the last of the wind-up (the sound is cut off as the ring leaves)
        if (t == w - GATHER) playOwn(ERSounds.CHOIR_GATHER.get(), 1.5F, songPitch());
        for (int k = 0; k < ChoirActs.songRings(phase); k++) {
            if (t == w + k * ChoirActs.SONG_GAP) playOwn(ERSounds.CHOIR_SONG.get(), k == 0 ? 1.7F : 1.4F, songPitch() * (k == 0 ? 1F : 1.19F));
            double r = ChoirActs.songRadius(phase, k, t);
            if (Double.isNaN(r)) continue;
            Set<UUID> done = struck.get(k);
            for (Player p : targets(sl)) {
                if (done.contains(p.getUUID())) continue;
                double dx = p.getX() - songX, dz = p.getZ() - songZ, d = Math.hypot(dx, dz);
                float wall = songWall[ChoirActs.slice(dx, dz)];
                if (!ChoirActs.songStrikes(phase, r, d, p.getY() - (floorY() + 1), wall)) continue;
                done.add(p.getUUID());
                d = Math.max(1e-6, d);
                hit(p, ChoirActs.SONG, null, dx / d * 0.7, 0.35, dz / d * 0.7);
            }
        }
    }

    /** One tick of the charge. True when it is over and something else has begun. */
    private boolean charge(int t, int w) {
        if (t < w || !(level() instanceof ServerLevel sl)) return false;
        double speed = ChoirActs.chargeSpeed(phase);
        int run = t - w;
        if (run >= ChoirActs.CHARGE_RUN) speed *= Math.max(0, 1 - (run - ChoirActs.CHARGE_RUN + 1) / (double) ChoirActs.CHARGE_SLOW);
        if (speed <= 0) return false;
        if (run % 4 == 0) playOwn(ERSounds.CHOIR_STEP.get(), 1.4F, 0.8F);
        double nx = getX() + laneX * speed, nz = getZ() + laneZ * speed;
        // a pillar in its way: it smashes through the pillar and is dazed by it
        ChoirArena.Stump hitStump = ChoirSummon.stumpAt(this, nx + laneX * FRONT_REACH, nz + laneZ * FRONT_REACH, 0.7);
        if (hitStump != null) {
            ChoirSummon.smash(this, hitStump);
            daze(ChoirActs.DAZED_PILLAR);
            addCrack(CRACK_PILLAR);
            return true;
        }
        // the seats' edge: it rams the stone and is dazed a little
        double ox = nx - daisX(), oz = nz - daisZ(), max = ChoirSites.FLOOR_R - FLOOR_IN + 0.6;
        if (Math.hypot(ox, oz) > max) {
            playAt(along(FRONT_REACH, 0), ERSounds.CHOIR_SLAM.get(), 1.3F, 0.8F);
            ChoirSummon.slamFx(this, getX() + laneX * FRONT_REACH, floorY() + 1, getZ() + laneZ * FRONT_REACH);
            daze(ChoirActs.DAZED_WALL);
            return true;
        }
        setPos(nx, getY(), nz);
        layFrame();
        Vec3 from = along(FRONT_REACH + 0.3, 0).add(0, 2.0, 0);
        int was = act;
        for (Player p : targets(sl)) {
            if (struck.get(0).contains(p.getUUID())) continue;
            double dx = p.getX() - getX(), dz = p.getZ() - getZ();
            double fwd = dx * laneX + dz * laneZ, lat = -dx * laneZ + dz * laneX;
            if (fwd < -0.5 || fwd > FRONT_REACH + 1.4 || Math.abs(lat) > ChoirActs.CHARGE_HALF || p.getY() > floorY() + 3.5) continue;
            struck.get(0).add(p.getUUID());
            double s = lat >= 0 ? 1 : -1;
            if (hit(p, ChoirActs.CHARGE, from, -laneZ * s * 1.3 + laneX * 0.6, 0.5, laneX * s * 1.3 + laneZ * 0.6)) return true;
            if (act != was) return true;
        }
        return false;
    }

    private void daze(int ticks) {
        start(ChoirActs.DAZED);
        dazedFor = ticks;
        playOwn(ERSounds.CHOIR_COLLAPSE.get(), 1.0F, 1.25F);
    }

    /**
     * One blow landing on one player: hurt through the game's own way (so armour, a raised sword and the difficulty
     * all have their say), then thrown, at once and to the number. A blow taken on a blade throws half as hard; one
     * parried throws nobody, and the Choir is thrown back instead. True when it was parried (and the blow is over).
     */
    boolean hit(Player p, int blow, @Nullable Vec3 from, double tx, double ty, double tz) {
        if (!(level() instanceof ServerLevel sl)) return false;
        Vec3 was = p.getDeltaMovement();
        striking = p;
        strikingFrom = from;
        parried = false;
        try {
            p.hurt(sl.damageSources().mobAttack(this), ChoirActs.damage(blow));
        } finally {
            striking = null;
            strikingFrom = null;
        }
        if (parried) {
            p.setDeltaMovement(was);
            p.hurtMarked = false;
            return true;
        }
        double keep = ChoirSummon.unbraced(p) * (Guard.blockedNow(p) ? GuardRules.BLOCK_PUSH : 1);
        ChoirSummon.fling(p, was, tx * keep, ty * keep, tz * keep);
        return false;
    }

    /** Everyone a blow can land on: in the fight, alive, not watching. */
    private List<Player> targets(ServerLevel sl) {
        List<Player> out = new ArrayList<>();
        for (Player p : sl.players())
            if (!p.isSpectator() && p.isAlive() && p.distanceToSqr(daisX(), floorY() + 2, daisZ()) < KEEP * KEEP) out.add(p);
        return out;
    }

    // ---- parried, spoiled, cracked

    @Nullable
    @Override
    public Vec3 blowFrom(Player p) { return p == striking ? strikingFrom : null; }

    @Override
    public boolean parryable() { return ChoirActs.parryable(act); }

    /** Parried: thrown back off the blade, unable to strike for a second, and cracked. */
    @Override
    public void parriedBy(ServerPlayer p) {
        parried = true;
        if (!ChoirActs.parryable(act)) return;
        int s = side;
        double dx = getX() - p.getX(), dz = getZ() - p.getZ(), d = Math.max(1e-6, Math.hypot(dx, dz));
        start(ChoirActs.RECOIL);
        side = s;
        backX = dx / d;
        backZ = dz / d;
        playAt(along(3, s * 2), ERSounds.CHOIR_PARRIED.get(), 1.3F, 0.95F + random.nextFloat() * 0.1F);
        addCrack(CRACK_PARRY);
        setAct(act, 0);
    }

    private void recoil() {
        // thrown back over the first few ticks, a block and a half in all
        if (actTicks <= 8) walkOn(backX * 0.33 * (1 - actTicks / 9.0), backZ * 0.33 * (1 - actTicks / 9.0));
        if (actTicks >= ChoirActs.RECOIL_TICKS) settleDown(REST[ph()] / 2);
    }

    @Override public boolean windingUp() { return !level().isClientSide && ChoirActs.windingUp(act, phase, actTicks); }

    /** A strong attack or a jump attack in a wind-up: the blow is spoiled, it flinches, and it cracks. */
    @Override
    public void interrupt(LivingEntity by) {
        if (!windingUp()) return;
        start(ChoirActs.STALL);
        playOwn(ERSounds.CHOIR_HURT.get(), 1.1F, 0.8F);
        addCrack(CRACK_SPOIL);
        setAct(act, 0);
    }

    private float crackMax() { return CRACK_MAX[ph()]; }

    private void addCrack(float c) {
        if (c <= 0 || act == ChoirActs.CRACKED || act == ChoirActs.RISE || untouchable()) return;
        crack += c;
        crackIdle = 0;
        if (crack >= crackMax()) {
            crack = crackMax();
            start(ChoirActs.CRACKED);
            playOwn(ERSounds.CHOIR_CRACK.get(), 1.6F, 1.0F);
            ChoirSummon.crackFx(this);
        }
        tellCrack();
    }

    private void fadeCrack() {
        if (act == ChoirActs.CRACKED) return;
        if (act == ChoirActs.RISE) {
            if (crack > 0) { crack = 0; tellCrack(); }
            return;
        }
        if (++crackIdle > CRACK_HOLD && crack > 0) {
            crack = Math.max(0, crack - CRACK_FADE);
            if (crackIdle % 10 == 0) tellCrack();
        }
    }

    private void tellCrack() {
        int v = Mth.clamp(Math.round(crack / crackMax() * 255), 0, 255);
        if ((entityData.get(DATA_CRACK) & 0xFF) != v) entityData.set(DATA_CRACK, (byte) v);
    }

    // ---- turning phases

    private void phaseStep() {
        if (actTicks == 14) playOwn(ERSounds.CHOIR_SONG.get(), 1.8F, phase >= 3 ? 1.12F : 1.06F);
        if (actTicks >= ChoirActs.PHASE_TICKS) settleDown(14);
    }

    private void beginPhase(int next) {
        phase = Mth.clamp(next, 1, 3);
        entityData.set(DATA_PHASE, (byte) phase);
        crack = 0;
        tellCrack();
        start(ChoirActs.PHASE);
        playOwn(ERSounds.CHOIR_PHASE.get(), 1.8F, 1.0F);
        ChoirSummon.dress(this, phase);
    }

    // --------------------------------------------------------------------------------------------------- the hurt

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // whatever reaches its own box (a rune's burst, a splash) is a blow on its body
        return hurtPart(-1, source, amount);
    }

    /** A blow on one of its parts (or on its body as a whole, -1). */
    boolean hurtPart(int part, DamageSource source, float amount) {
        if (level().isClientSide || isInvulnerableTo(source) || isDeadOrDying()) return false;
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurt(source, amount);
        Entity by = source.getEntity();
        if (untouchable()) {
            if (by instanceof Player && tickCount - knockedAt > 8) {
                knockedAt = tickCount;
                playOwn(ERSounds.CHOIR_KNOCK.get(), 0.9F, 1.0F);
            }
            return false;
        }
        boolean open = open(), low = headLow();
        float k = part == P_HEAD ? (low ? HEAD_LOW : HEAD) : open ? (part == P_CHEST ? HEART : OPEN_BODY) : BODY;
        Swordplay.Landing swing = by instanceof ServerPlayer sp ? Swordplay.landing(sp) : null;
        if (by instanceof Player) {
            // a heavy blow in a wind-up spoils it (the combat layer does this too, but the Choir's hurt cooldown can
            // eat the event that tells it, and the spoiling with it)
            if (swing != null && (swing.strong() || swing.jump()) && windingUp()) interrupt(by instanceof LivingEntity le ? le : this);
            float c = amount * CRACK_HIT * (part == P_HEAD ? 2 : 1) * (low ? 2 : 1);
            if (source.getDirectEntity() instanceof Projectile) c *= 0.5F;
            if (swing != null && swing.jump()) c += CRACK_JUMP + CRACK_PLUNGE * (Poise.plunge(swing.drop()) - 1);
            addCrack(c);
        }
        boolean did = super.hurt(source, amount * k);
        if (did && invulnerableTime > 16) invulnerableTime = 16;
        return did;
    }

    /** A blow can take it to a phase's border and no further: the rest of that blow is spent on the turn of phase. */
    @Override
    protected void actuallyHurt(DamageSource source, float amount) {
        super.actuallyHurt(source, amount);
        if (phase >= 3 || isRemoved()) return;
        float border = getMaxHealth() * (phase == 1 ? PHASE2 : PHASE3);
        if (getHealth() <= border) {
            setHealth(border);
            beginPhase(phase + 1);
        }
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        // nothing in the world but a fighter can touch it: no fall, no drowning, no fire, no suffocation
        if (source.getEntity() == null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
        return super.isInvulnerableTo(source);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance e) {
        return !e.getEffect().equals(MobEffects.POISON) && !e.getEffect().equals(MobEffects.WITHER)
                && !e.getEffect().equals(MobEffects.LEVITATION) && super.canBeAffected(e);
    }

    /** Its death is not a puff of smoke: it sings its last and falls, and the light goes out of it. */
    @Override
    protected void tickDeath() {
        if (++deathTime >= DEATH_TICKS && !level().isClientSide() && !isRemoved()) {
            level().broadcastEntityEvent(this, (byte) 60);
            remove(RemovalReason.KILLED);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level().isClientSide) return;
        act = ChoirActs.DEATH;
        actTicks = 0;
        ChoirSummon.give(this, true);
    }

    // ---------------------------------------------------------------------------------------------- the dev tools

    /** Dev tools ({@code /remix choir act}): the next blow is this one, now. False when it cannot be struck now. */
    public boolean devAct(int kind) {
        if (level().isClientSide || !isAlive() || !ChoirActs.blow(kind)) return false;
        if (act == ChoirActs.FALL || act == ChoirActs.ENTER || act == ChoirActs.PHASE || act == ChoirActs.CRACKED
                || act == ChoirActs.RISE) return false;
        holdAfter = frozen || holdAfter;
        frozen = false;
        begin(kind, nearestFighter());
        return true;
    }

    /** Dev tools ({@code /remix choir act ... in}): that blow, begun in {@code ticks} ticks. */
    public boolean devActIn(int kind, int ticks) {
        if (level().isClientSide || !isAlive()) return false;
        if (ticks <= 0) return devAct(kind);
        devKind = kind;
        devIn = ticks;
        return true;
    }

    /** Dev tools ({@code /remix choir pose hold}): the fight held as it stands until {@code pose off} or a staged blow. */
    public boolean devHold() {
        if (level().isClientSide || !isAlive() || act == ChoirActs.FALL) return false;
        frozen = true;
        holdAfter = false;
        setAct(act, actTicks);
        return true;
    }

    /**
     * Dev tools ({@code /remix choir pose}): any act held still at one tick of its clock for a picture of it, or let go
     * again with a kind under 0. Nothing strikes while it is held.
     */
    public boolean devPose(int kind, int tick) {
        if (level().isClientSide || !isAlive() || act == ChoirActs.FALL) return false;
        if (kind < 0) {
            frozen = holdAfter = false;
            devIn = 0;
            settleDown(20);
            return true;
        }
        Player p = nearestFighter();
        if (ChoirActs.blow(kind) && !(frozen && act == kind)) begin(kind, p);
        else if (!ChoirActs.blow(kind)) {
            start(kind);
            if (kind == ChoirActs.DAZED) dazedFor = ChoirActs.DAZED_PILLAR;
        }
        act = kind;
        actTicks = Math.max(0, tick);
        frozen = true;
        if (kind == ChoirActs.SONG) {
            songX = getX();
            songZ = getZ();
            ChoirSummon.songWalls(level(), songX, floorY(), songZ, songWall);
        }
        setAct(act, actTicks);
        return true;
    }

    /** Dev tools ({@code /remix choir crack}): its crack filled, so it breaks open now. */
    public boolean devCrack() {
        if (level().isClientSide || !isAlive() || untouchable() || act == ChoirActs.CRACKED) return false;
        frozen = holdAfter = false;
        addCrack(crackMax() + 1);
        return act == ChoirActs.CRACKED;
    }

    /** Dev tools ({@code /remix choir phase}): the fight as it stands at the start of a phase. */
    public void devPhase(int want) {
        if (level().isClientSide || !isAlive()) return;
        phase = Mth.clamp(want, 1, 3);
        entityData.set(DATA_PHASE, (byte) phase);
        setHealth(getMaxHealth() * (phase == 3 ? PHASE3 : phase == 2 ? PHASE2 : 1F));
        ChoirSummon.dress(this, phase);
        holdAfter = false;
        devIn = 0;
        crack = 0;
        tellCrack();
        if (act == ChoirActs.FALL) setPos(getX(), floorY() + 1, getZ());
        settleDown(20);
        setAct(act, actTicks);
    }

    // --------------------------------------------------------------------------------------------------- the moves

    /** A new act from its first tick. */
    private void start(int a) {
        act = a;
        actTicks = 0;
        if (a == ChoirActs.FALL) fallSpeed = 0;
    }

    /** Back to stalking, after a rest. */
    private void settleDown(int restFor) {
        if (holdAfter) { holdAfter = false; frozen = true; }
        act = ChoirActs.STALK;
        actTicks = 0;
        rest = restFor;
    }

    private void setAct(int a, int ticks) {
        byte b = (byte) ((a & 31) | (side > 0 ? 0x20 : 0) | (frozen ? 0x80 : 0));
        if (entityData.get(DATA_ACT) != b) entityData.set(DATA_ACT, b);
        if (entityData.get(DATA_ACT_TICK) != ticks) entityData.set(DATA_ACT_TICK, ticks);
    }

    /** Walks along its own forward (back, for a negative speed), round a pillar where it can. */
    private void walk(double speed) {
        Vec3 f = forward();
        if (walkOn(f.x * speed, f.z * speed)) return;
        // blocked: a sidestep either way, a little and then more
        for (double turn : new double[]{35, -35, 70, -70}) {
            double a = Math.toRadians(turn), c = Math.cos(a), s = Math.sin(a);
            double dx = (f.x * c - f.z * s) * speed * 0.8, dz = (f.x * s + f.z * c) * speed * 0.8;
            if (walkOn(dx, dz)) return;
        }
    }

    /** Moves it by (dx, dz) over the floor, kept inside its edge and out of the pillars. False when it could not. */
    private boolean walkOn(double dx, double dz) {
        double nx = getX() + dx, nz = getZ() + dz;
        double ox = nx - daisX(), oz = nz - daisZ(), r = Math.hypot(ox, oz), max = ChoirSites.FLOOR_R - FLOOR_IN;
        if (r > max) {
            nx = daisX() + ox / r * max;
            nz = daisZ() + oz / r * max;
        }
        if (ChoirSummon.pillarsIn(this, nx, nz, getYRot())) return false;
        setPos(nx, getY(), nz);
        return true;
    }

    /** Turns toward a player (nothing when there is none). */
    private void turnTo(@Nullable Player p, float most) {
        if (p != null) turnTo(yawTo(p.getX() - getX(), p.getZ() - getZ()), most);
    }

    private void turnTo(float want, float most) {
        setYaw(getYRot() + Mth.clamp(Mth.wrapDegrees(want - getYRot()), -most, most));
    }

    private void setYaw(float yaw) {
        setYRot(yaw);
        yRotO = yaw;
        setYBodyRot(yaw);
        setYHeadRot(yaw);
    }

    /** Its head follows its quarry while it stalks and winds up, and holds while a blow is struck. */
    private void steerAim() {
        float want = 0;
        boolean holds = ChoirActs.blow(act) && actTicks >= ChoirActs.wind(act, phase) - 2;
        if (act == ChoirActs.BREATH) holds = actTicks >= 4;
        Player p = nearestFighter();
        if (p != null && (act == ChoirActs.STALK || (ChoirActs.blow(act) && !holds) || act == ChoirActs.ENTER))
            want = (float) Mth.clamp(relAngle(p.getX(), p.getZ()), -0.9, 0.9);
        if (holds || act == ChoirActs.CRACKED || act == ChoirActs.DAZED) want = act == ChoirActs.BREATH ? aim : 0;
        aim += (want - aim) * 0.3F;
        if (Math.abs(entityData.get(DATA_AIM) - aim) > 0.002F) entityData.set(DATA_AIM, aim);
    }

    /** A slam's mark: in front of it, or right under it when its quarry is under it. */
    private void markSlam(boolean under) {
        Vec3 at = under ? position() : along(ChoirActs.SLAM_AHEAD, 0);
        markAt(at.x, floorY() + 1, at.z);
    }

    private void markAt(double x, double y, double z) {
        markX = x;
        markY = y;
        markZ = z;
        entityData.set(DATA_MARK, new Vector3f((float) (x - daisX()), (float) (y - floorY()), (float) (z - daisZ())));
    }

    /** Where a charge down its lane would end: the first standing pillar in its way, or the edge of the floor. */
    private Vec3 laneEnd() {
        double max = ChoirSites.FLOOR_R - FLOOR_IN + 0.6;
        double x = getX(), z = getZ();
        for (double s = 0; s < 40; s += 0.5) {
            double nx = getX() + laneX * s, nz = getZ() + laneZ * s;
            if (Math.hypot(nx - daisX(), nz - daisZ()) > max) break;
            x = nx;
            z = nz;
            if (ChoirSummon.stumpAt(this, nx + laneX * FRONT_REACH, nz + laneZ * FRONT_REACH, 0.7) != null) break;
        }
        return new Vec3(x + laneX * FRONT_REACH, floorY() + 1, z + laneZ * FRONT_REACH);
    }

    /** The top of whatever a player stands on or is in the air over, a few blocks down at most. */
    private double groundUnder(Player p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int from = Mth.floor(p.getY() - 0.01);
        for (int i = 0; i < 6; i++) {
            at.set(Mth.floor(p.getX()), from - i, Mth.floor(p.getZ()));
            VoxelShape shape = level().getBlockState(at).getCollisionShape(level(), at);
            if (!shape.isEmpty()) return at.getY() + shape.max(Direction.Axis.Y);
        }
        return p.getY();
    }

    // ---- where things are

    public Vec3 forward() {
        double yr = Math.toRadians(getYRot());
        return new Vec3(-Math.sin(yr), 0, Math.cos(yr));
    }

    public Vec3 left() {
        double yr = Math.toRadians(getYRot());
        return new Vec3(Math.cos(yr), 0, Math.sin(yr));
    }

    /** A point on the floor this far ahead of its middle and this far to its left. */
    public Vec3 along(double ahead, double toLeft) {
        Vec3 f = forward(), l = left();
        return new Vec3(getX() + f.x * ahead + l.x * toLeft, floorY() + 1, getZ() + f.z * ahead + l.z * toLeft);
    }

    /** The angle of a point off its forward, toward its left (radians). */
    public double relAngle(double x, double z) {
        Vec3 f = forward(), l = left();
        double dx = x - getX(), dz = z - getZ();
        return Math.atan2(dx * l.x + dz * l.z, dx * f.x + dz * f.z);
    }

    public static float yawTo(double dx, double dz) { return (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90F; }

    /** Its head's middle, as laid out this tick. */
    public Vec3 headPoint() {
        Vector3d v = frame.head.point(0, 1, -13, tv);
        return new Vec3(v.x, v.y, v.z);
    }

    /** The front of its jaw, as laid out this tick. */
    private Vec3 jawPoint() {
        Vector3d v = frame.jaw.point(0, 3, -17, tv);
        return new Vec3(v.x, v.y, v.z);
    }

    private static double segmentDistance(double px, double pz, double ax, double az, double bx, double bz) {
        double vx = bx - ax, vz = bz - az, l2 = vx * vx + vz * vz;
        double t = l2 < 1e-9 ? 0 : Mth.clamp(((px - ax) * vx + (pz - az) * vz) / l2, 0, 1);
        return Math.hypot(px - (ax + vx * t), pz - (az + vz * t));
    }

    /**
     * Lays its frame out as the act in play has it now: the same on both sides, from what is synced, so a part's box is
     * where the body is drawn and a blow is struck from where it is seen.
     */
    private void layFrame() {
        int a = act(), t = level().isClientSide ? actTick() : actTicks;
        if (!level().isClientSide) a = act;
        Vec3 m = mark();
        Vec3 f = forward(), l = left();
        double dx = m.x - getX(), dz = m.z - getZ();
        ChoirActs.pose(framePose, a, phase(), level().isClientSide ? side() : side, t,
                dx * f.x + dz * f.z, m.y - getY(), dx * l.x + dz * l.z);
        frame.lay(getX(), getY(), getZ(), getYRot(), level().isClientSide ? aim() : aim, framePose, 0);
    }

    /** Each part's box round its place on the frame. */
    private void placeParts() {
        for (int i = 0; i < PARTS; i++) place(i, frame.boxCentre(i, tv));
    }

    private void place(int i, Vector3d centre) {
        Part p = parts[i];
        p.setPos(centre.x, centre.y - PART_SIZE[i][1] / 2.0, centre.z);
        p.setOldPosAndRot();
    }

    /** Where a part's box is now (for checks and the dev tools). */
    public AABB partBox(int i) { return parts[i].getBoundingBox(); }

    /** Its song climbs with each phase, as its song under the fight does (client.ChoirDrone). */
    private float songPitch() { return phase >= 3 ? 1.12F : phase == 2 ? 1.06F : 1.0F; }

    /** How long before a ring leaves its gathering is heard (ticks): the sound is a second long, cut off at its height. */
    private static final int GATHER = 18;

    private void playOwn(SoundEvent sound, float volume, float pitch) {
        level().playSound(null, getX(), getY() + 3, getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private void playAt(Vec3 at, SoundEvent sound, float volume, float pitch) {
        level().playSound(null, at.x, at.y, at.z, sound, SoundSource.HOSTILE, volume, pitch);
    }

    @Override protected SoundEvent getHurtSound(DamageSource s) { return ERSounds.CHOIR_HURT.get(); }

    @Override protected SoundEvent getDeathSound() { return ERSounds.CHOIR_DEATH.get(); }

    @Override protected SoundEvent getAmbientSound() { return ERSounds.CHOIR_IDLE.get(); }

    @Override public int getAmbientSoundInterval() { return 200; }

    @Override protected float getSoundVolume() { return 1.2F; }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        bar.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bar.removePlayer(p);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        Vector3f d = entityData.get(DATA_DAIS);
        tag.putFloat("DaisX", d.x);
        tag.putFloat("FloorY", d.y);
        tag.putFloat("DaisZ", d.z);
        tag.putFloat("Turn", turn());
        tag.putFloat("Top", top());
        tag.putInt("CellX", cellX);
        tag.putInt("CellZ", cellZ);
        tag.putInt("Phase", phase);
        tag.putFloat("Crack", crack);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(DATA_DAIS, new Vector3f(tag.getFloat("DaisX"), tag.getFloat("FloorY"), tag.getFloat("DaisZ")));
        entityData.set(DATA_TURN, tag.getFloat("Turn"));
        entityData.set(DATA_TOP, tag.getFloat("Top"));
        cellX = tag.getInt("CellX");
        cellZ = tag.getInt("CellZ");
        phase = Mth.clamp(tag.getInt("Phase"), 1, 3);
        entityData.set(DATA_PHASE, (byte) phase);
        crack = tag.getFloat("Crack");
        tellCrack();
        // after a reload it is back on its feet on the floor, whatever it was doing
        act = ChoirActs.STALK;
        rest = 20;
        siteLooked = false;
        if (hasCustomName()) bar.setName(getDisplayName());
    }

    @Override
    public void setCustomName(@Nullable Component name) {
        super.setCustomName(name);
        bar.setName(getDisplayName());
    }

    public int cellX() { return cellX; }

    public int cellZ() { return cellZ; }

    /** True when the fight was let go rather than won. */
    public boolean lost() { return lost; }

    // ------------------------------------------------------------------------------------------- client animation

    /**
     * How far ahead of what was last heard from the server its acts are drawn, in ticks. A picture is a tick behind the
     * game's own state, and the state a message's trip behind the server's; drawn that late, a blade would land on the
     * screen a moment after it had struck. Early is the fair side to be wrong on.
     */
    public static final float LEAD = 1.5F;

    /** The clock of the act in play as the drawing reads it: eased between ticks, and {@link #LEAD} ahead. */
    public float clock(float partial) {
        if (isDeadOrDying()) return deathTime + partial;
        return Mth.lerp(partial, actTimeO, actTime) + (held() ? 0 : LEAD);
    }

    /** The walking body the player's game draws, ticked with the entity. */
    @Nullable
    public ChoirBody drawnBody() { return body; }

    private final ChoirBody.Ground ground = this::groundTop;

    /** The top of the floor under a foot: what stands within a few blocks of the body's own floor. */
    private double groundTop(double x, double y, double z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int hi = Mth.floor(y + 3), lo = Mth.floor(y - 5);
        Level l = level();
        for (int yy = hi; yy >= lo; yy--) {
            at.set(Mth.floor(x), yy, Mth.floor(z));
            BlockState st = l.getBlockState(at);
            if (st.isAir()) continue;
            VoxelShape shape = st.getCollisionShape(l, at);
            if (shape.isEmpty()) continue;
            return yy + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    private void clientTick() {
        actTimeO = actTime;
        flinchO = flinch;
        crackShownO = crackShown;
        int a = act(), t = actTick();
        if (isDeadOrDying()) {
            a = ChoirActs.DEATH;
            t = deathTime;
        }
        // the act's own clock runs on by itself and is only nudged by what is heard, so a message that comes late, or
        // two that come together, do not make a blade stutter on its way round
        if (a != actSeen || t + 4 < actTime) {
            actSeen = a;
            actTime = actTimeO = t;
            wallsFound = tilesFound = false;
            if (a != ChoirActs.BLOOM) bloomTiles.clear();
        } else if (held()) {
            actTime = actTimeO = t;
        } else {
            actTime += 1;
            float off = t - actTime;
            actTime += Math.abs(off) > 3 ? off : off * 0.3F;
        }
        float now = actTime + (held() ? 0 : LEAD);
        // a blow landing on it: a shudder, and its light flares
        if (hurtTime > 0 && hurtTime != hurtSeen && hurtTime >= 9) flinch = 1;
        hurtSeen = hurtTime;
        flinch = Math.max(0, flinch - 0.12F);
        crackShown += (crackLevel() - crackShown) * 0.2F;

        // what stands in a song's way, found from the blocks as its first ring leaves (as the server finds it)
        if (a == ChoirActs.SONG && !wallsFound && now >= ChoirActs.wind(ChoirActs.SONG, phase()) - 1) {
            wallsFound = true;
            songX = getX();
            songZ = getZ();
            ChoirSummon.songWalls(level(), songX, floorY(), songZ, songWall);
        }
        if (a == ChoirActs.BLOOM && !tilesFound) {
            tilesFound = true;
            findBloomTiles();
        }

        // the walking body
        if (body == null) body = new ChoirBody(ChoirSpec.shared());
        Vec3 m = mark();
        Vec3 f = forward(), l = left();
        double dx = m.x - getX(), dz = m.z - getZ();
        ChoirActs.pose(bodyPose, a, phase(), side(), Math.max(0, now), dx * f.x + dz * f.z, m.y - getY(), dx * l.x + dz * l.z);
        body.tick(getX(), getY(), getZ(), getYRot(), aim(), bodyPose, a == ChoirActs.FALL, ground);
        // its feet on the stone: a tripod coming down, heavier the faster it goes
        if (seen && body.landed > 0 && !isDeadOrDying())
            level().playLocalSound(body.landedAt.x, body.landedAt.y, body.landedAt.z, ERSounds.CHOIR_STEP.get(), SoundSource.HOSTILE,
                    (float) (0.45 + 0.12 * body.landed + Math.min(0.5, body.speed)), 0.85F + random.nextFloat() * 0.2F, false);
        seen = true;
        // and its song under the fight, rising each phase
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> com.explorationremix.client.ChoirDrone.tick(this));
    }

    /** The sculk the bloom lights: every block of it in the bowl with open air over it. */
    private void findBloomTiles() {
        bloomTiles.clear();
        int r = (int) Math.ceil(ChoirSites.RIM_R), fy = floorY();
        int cx = Mth.floor(daisX()), cz = Mth.floor(daisZ());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = cx - r; x <= cx + r; x++)
            for (int z = cz - r; z <= cz + r; z++) {
                if (Math.hypot(x + 0.5 - daisX(), z + 0.5 - daisZ()) > ChoirSites.RIM_R) continue;
                for (int y = fy + (int) ChoirSites.DEPTH; y >= fy; y--) {
                    if (!level().getBlockState(p.set(x, y, z)).is(Blocks.SCULK)) continue;
                    if (!level().getBlockState(p.set(x, y + 1, z)).isSolidRender(level(), p))
                        bloomTiles.add(new BlockPos(x, y, z));
                    break;
                }
            }
    }

    /** Whether a player can see a point (for the breath, which draws in only who it can reach). */
    boolean sees(Player p, Vec3 from) {
        Vec3 eye = p.getEyePosition();
        return level().clip(new ClipContext(from, eye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this))
                .getType() == HitResult.Type.MISS;
    }

    /** One of its parts: the boxes a sword strikes. */
    public static final class Part extends PartEntity<HollowChoirEntity> {
        public final int which;
        private final EntityDimensions size;

        Part(HollowChoirEntity parent, int which) {
            super(parent);
            this.which = which;
            this.size = EntityDimensions.scalable(PART_SIZE[which][0], PART_SIZE[which][1]);
            refreshDimensions();
        }

        @Override protected void defineSynchedData() { }

        @Override protected void readAdditionalSaveData(CompoundTag tag) { }

        @Override protected void addAdditionalSaveData(CompoundTag tag) { }

        @Override public boolean shouldBeSaved() { return false; }

        @Override public boolean isPickable() { return getParent().isAlive() && getParent().act() != ChoirActs.FALL; }

        @Override public EntityDimensions getDimensions(Pose pose) { return size; }

        @Override public boolean is(Entity e) { return this == e || getParent() == e; }

        @Nullable @Override public ItemStack getPickResult() { return getParent().getPickResult(); }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            return !isInvulnerableTo(source) && getParent().hurtPart(which, source, amount);
        }
    }
}
