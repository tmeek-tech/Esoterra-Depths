package com.explorationremix.client.foes;

import com.explorationremix.client.rune.fx.RuneFxClient;
import com.explorationremix.combat.foes.ArmedRules;
import com.explorationremix.combat.foes.FoeArms;
import com.explorationremix.combat.foes.FoeKind;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.combat.foes.FoeRules;
import com.explorationremix.config.ERClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.IllagerModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.WeakHashMap;

import static com.explorationremix.client.foes.FoeMotion.ARMS;
import static com.explorationremix.client.foes.FoeMotion.BODY;
import static com.explorationremix.client.foes.FoeMotion.CH;
import static com.explorationremix.client.foes.FoeMotion.H;
import static com.explorationremix.client.foes.FoeMotion.HEAD;
import static com.explorationremix.client.foes.FoeMotion.LEG0;
import static com.explorationremix.client.foes.FoeMotion.L_ARM;
import static com.explorationremix.client.foes.FoeMotion.L_LEG;
import static com.explorationremix.client.foes.FoeMotion.R_ARM;
import static com.explorationremix.client.foes.FoeMotion.R_LEG;
import static com.explorationremix.client.foes.FoeMotion.SLOTS;
import static com.explorationremix.client.foes.FoeMotion.X;
import static com.explorationremix.client.foes.FoeMotion.Y;
import static com.explorationremix.client.foes.FoeMotion.Z;

/**
 * Vanilla's hostile mobs' bodies (0.23.8, moving naturally since 0.29.3), posed on top of vanilla's own animation each
 * draw: the wind-up before each blow, the blow, the stumble after a miss (the server says which move a mob is in and
 * since when, see {@link FoeClient}); a jolt away from each blow, a stagger while reeling, a zombie's shamble (each its
 * own), a skeleton's stalk, and a breath and a shift of weight while it stands.
 * <p>
 * How it moves (Taran 2026-11-30, "more natural"): the body bends at its hips while its feet stay planted (the bend is
 * drawn about the hips in {@link #body} and the legs are turned back against it in {@link #parts}), and since its legs
 * have no knees its body is let down between strides so a foot is always on the ground. Every part rides a damped
 * spring ({@link FoeSpring}) to where its pose aims it: the hips lead and the arms follow a beat behind and swing on
 * past the blow before they settle, the head lags and steadies itself on what it looks at, and nothing snaps when a
 * move is broken off. A blow landing on it shoves its springs away from where the blow came from.
 * <p>
 * Each move has a rest pose (vanilla's), a cocked one (the wind-up's end), the blow's, and for a miss a spent one; a
 * part is aimed from one to the next by the move's weights ({@link Beat}). Only fields vanilla sets each draw are moved,
 * or they are put back first, so nothing is left over into the next draw.
 */
public final class FoePoses {
    private FoePoses() {}

    private static final Map<LivingEntity, FoeMotion> MOTIONS = new WeakHashMap<>();

    /** The hips lead a move by this much (ticks), the limbs by this: their springs lag about a tick behind. */
    static final float CORE_LEAD = 1.6F, LIMB_LEAD = 0.9F;

    /**
     * How far a wind-up goes toward its full cocked pose (Taran's card, 2026-12-01: "a little smaller"): three quarters
     * of the way, the blow still landing in full. The tell keeps its sound and glint.
     */
    static final float WINDUP = 0.75F;

    private static boolean on() {
        try {
            return ERClientConfig.INSTANCE.foePoses.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    // ------------------------------------------------------------------------------------------------ what it is doing

    /**
     * Where a mob is in its move: how far into its wind-up ({@code wound}) and so into the cocked pose (that times the
     * wind-up's size), the blow's, and the spent one after a miss.
     */
    static final class Beat {
        FoeMove move = FoeMove.NONE;
        FoeMove.Phase phase = FoeMove.Phase.IDLE;
        float wound, cock, hit, spent, el, t;

        void clear() {
            move = FoeMove.NONE;
            phase = FoeMove.Phase.IDLE;
            wound = cock = hit = spent = el = t = 0.0F;
        }

        /** How busy the body is with a move (walks and sways give way to it, all of the way however small the wind-up). */
        float busy() { return Math.max(wound, Math.max(hit, spent)); }
    }

    /** What a mob's body is doing this frame, read from the game (or made up, in the tests). */
    static final class Drive {
        FoeKind kind = FoeKind.ZOMBIE;
        /** This game's time (ticks). */
        float now;
        /** Its move as the server told it: which, which phase, ticks into it, the phase's length; held still for a picture. */
        FoeMove move = FoeMove.NONE;
        FoeMove.Phase phase = FoeMove.Phase.IDLE;
        float el, len = 1.0F;
        boolean held;
        /** Vanilla's walk: how much (0 to 1) and how far along its stride (a baby's three times as quick). */
        float walk, pos;
        boolean ground = true, water, riding, dead, aggressive, bow, using, leftHanded;
        /** Its flinch (1 as a blow lands, 0 half a second on), and its hurt time in ticks (a fresh blow raises it). */
        float hurt;
        int hurtTime;
        /** Where the last blow came from: along its front and to its right (a unit), if known. */
        float hitFront = 1.0F, hitSide;
        boolean hitKnown;
        /** How deep in its reel (1 most of it, eased out at the end); a creeper's swell. */
        float reel, swell;
        /** Its hips' height above its feet, its legs' length and half its feet's width (model pixels), and blocks to a model pixel. */
        float hipPx = 12.0F, legPx = 12.0F, footPx = 2.0F, px = 1.0F / 16.0F;
        /** A number of its own (its entity id), for small differences between mobs. */
        int id;
        /** How far its wind-ups go toward their full cocked pose ({@link #WINDUP}; 1 in the tests' pictures of 0.29.3). */
        float windup = WINDUP;
        /** The blade in its hand (0.33.4): none, a sword or an axe; and its guard just struck (up to 1 flicked out by a parry, below 0 a block). */
        int armed;
        float guardFlick;
    }

    /** A blade in a mob's hand, as {@link Drive#armed} says it. */
    static final int SWORD = 1, AXE = 2;

    private static FoeMotion motion(LivingEntity e) {
        FoeMotion m = MOTIONS.get(e);
        if (m == null) {
            m = new FoeMotion(FoeMotion.Traits.of(e.getUUID().getMostSignificantBits(), e.getUUID().getLeastSignificantBits()));
            MOTIONS.put(e, m);
        }
        return m;
    }

    /**
     * The body a kind moves with (0.34.0): a wither skeleton's is a skeleton's (drawn a fifth bigger), a zombified piglin's
     * a zombie's, and a brute's a piglin's; the rest their own.
     */
    static FoeKind bodyOf(FoeKind k) {
        return switch (k) {
            case WITHER_SKELETON -> FoeKind.SKELETON;
            case ZOMBIFIED_PIGLIN -> FoeKind.ZOMBIE;
            case PIGLIN_BRUTE -> FoeKind.PIGLIN;
            default -> k;
        };
    }

    /** Reads what {@code e} is doing into {@code d}. */
    private static void read(LivingEntity e, FoeKind k, float pt, Drive d) {
        d.kind = bodyOf(k);
        d.id = e.getId();
        d.now = FoeClient.now(pt);
        FoeClient.State s = FoeClient.state(e.getId());
        boolean alive = e.isAlive();
        if (s == null || !alive) {
            d.move = FoeMove.NONE;
            d.phase = FoeMove.Phase.IDLE;
            d.el = 0.0F;
            d.len = 1.0F;
            d.held = false;
        } else {
            d.move = s.move();
            d.phase = s.phase();
            d.el = FoeClient.elapsed(s, pt);
            d.len = s.ticks();
            d.held = s.held() >= 0.0F;
        }
        d.riding = e.isPassenger();
        d.dead = !alive || e.deathTime > 0;
        d.walk = alive && !d.riding ? Math.min(1.0F, e.walkAnimation.speed(pt)) : 0.0F;
        d.pos = e.walkAnimation.position(pt) * (e.isBaby() ? 3.0F : 1.0F);
        d.ground = e.onGround();
        d.water = e.isInWater();
        d.aggressive = e instanceof Mob mob && mob.isAggressive();
        d.bow = e.isHolding(is -> is.getItem() instanceof BowItem);
        d.using = e.isUsingItem();
        d.leftHanded = e.getMainArm() == HumanoidArm.LEFT;
        ArmedRules.Style style = k.armed ? FoeArms.style(e.getMainHandItem()) : null;
        d.armed = style == ArmedRules.Style.SWORD ? SWORD : style == ArmedRules.Style.AXE ? AXE : 0;
        d.guardFlick = d.armed == SWORD ? com.explorationremix.client.combat.GuardClient.flickOf(e.getId()) : 0.0F;
        d.hurtTime = e.hurtTime;
        d.hurt = e.hurtTime > 0 && e.hurtDuration > 0 ? Mth.clamp((e.hurtTime - pt) / e.hurtDuration, 0.0F, 1.0F) : 0.0F;
        d.hitKnown = false;
        if (e.hurtTime > 0) {
            DamageSource src = e.getLastDamageSource();
            Vec3 at = src == null ? null : src.getSourcePosition();
            if (at != null) {
                double dx = at.x - e.getX(), dz = at.z - e.getZ(), len = Math.sqrt(dx * dx + dz * dz);
                if (len > 0.01) {
                    float yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD;
                    // its front is (-sin, cos), its right (-cos, -sin)
                    d.hitFront = (float) ((-dx * Mth.sin(yaw) + dz * Mth.cos(yaw)) / len);
                    d.hitSide = (float) ((-dx * Mth.cos(yaw) - dz * Mth.sin(yaw)) / len);
                    d.hitKnown = true;
                }
            }
        }
        d.reel = Mth.clamp(RuneFxClient.reelLeft(e.getId(), pt) / 6.0F, 0.0F, 1.0F);
        d.swell = e instanceof Creeper c ? c.getSwelling(pt) : 0.0F;
        d.hipPx = hipPx(d.kind);
        d.legPx = legPx(d.kind);
        d.footPx = footPx(d.kind);
        float px = 1.0F / 16.0F;
        if (e.isBaby()) px *= 0.5F;
        if (e.getType() == EntityType.HUSK) px *= 1.0625F;
        if (k == FoeKind.WITHER_SKELETON) px *= 1.2F;
        if (k == FoeKind.CAVE_SPIDER) px *= 0.7F;
        // (illagers and witches are drawn at 15/16; a swelling creeper is stretched a little taller)
        if (k == FoeKind.VINDICATOR || k == FoeKind.PILLAGER || k == FoeKind.WITCH) px *= 0.9375F;
        if (k == FoeKind.CREEPER) {
            float sw = Mth.clamp(d.swell, 0.0F, 1.0F);
            px *= 1.0F + sw * sw * sw * sw * 0.1F;
        }
        d.px = px;
    }

    /** Its hips' height above its feet (model pixels): where its body bends. */
    static float hipPx(FoeKind k) {
        return switch (k) {
            case ENDERMAN -> 29.0F;
            case CREEPER -> 6.0F;
            case SPIDER, CAVE_SPIDER -> 9.0F;
            case SLIME -> 0.0F;
            default -> 12.0F;
        };
    }

    /** Half its feet's width and depth (model pixels): a foot swung out rests on its toe or its heel. */
    static float footPx(FoeKind k) { return k == FoeKind.ENDERMAN || k == FoeKind.SKELETON ? 1.0F : 2.0F; }

    /** Its legs' length (model pixels). */
    static float legPx(FoeKind k) {
        return switch (k) {
            case ENDERMAN -> 30.0F;
            case CREEPER -> 6.0F;
            default -> 12.0F;
        };
    }

    // ------------------------------------------------------------------------------------------------ timing

    static float ease(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /** Fast out of the gate, settling at the end: a blow. */
    static float snap(float x) {
        x = 1.0F - Mth.clamp(x, 0.0F, 1.0F);
        return 1.0F - x * x * x;
    }

    /** A recovery longer than this (ticks) follows a miss. */
    private static int whiffAbove(FoeMove m) {
        return switch (m) {
            case SLAM -> (FoeRules.ZOMBIE.recover() + FoeRules.ZOMBIE.whiff()) / 2;
            case SWIPE -> (FoeRules.SKELETON.recover() + FoeRules.SKELETON.whiff()) / 2;
            case CHOP -> (FoeRules.VINDICATOR.recover() + FoeRules.VINDICATOR.whiff()) / 2;
            case CLAW -> (FoeRules.ENDERMAN.recover() + FoeRules.ENDERMAN.whiff()) / 2;
            case KICK -> (FoeRules.KICK.recover() + FoeRules.KICK.whiff()) / 2;
            case BITE -> (FoeRules.BITE.recover() + FoeRules.BITE.whiff()) / 2;
            case POUNCE, DROP -> 16;
            case SLASH, BACKHAND, THRUST, HACK, HEAVE -> ArmedRules.whiffAbove(m);
            default -> Integer.MAX_VALUE;
        };
    }

    /** The move's weights {@code lead} ticks ahead of now (none while it is held for a picture). */
    static Beat beat(Drive d, float lead, Beat b) {
        b.clear();
        if (d.move == FoeMove.NONE || d.phase == FoeMove.Phase.IDLE || d.dead) return b;
        float el = d.held ? d.el : d.el + lead, len = Math.max(1.0F, d.len), p = el / len, over = el - len;
        boolean leap = d.move == FoeMove.POUNCE || d.move == FoeMove.DROP;
        b.move = d.move;
        b.phase = d.phase;
        b.el = el;
        b.t = Mth.clamp(p, 0.0F, 1.0F);
        if (d.move == FoeMove.GUARD) {
            // a sword's guard: up over its first three ticks, held, let down over four once its time is up; a pose of its
            // own, not a wind-up's, so held in full
            float up = ease(el / 3.0F), down = over <= 0.0F ? 1.0F : 1.0F - ease(over / 4.0F);
            b.wound = up * down;
            b.cock = b.wound;
            return b;
        }
        switch (d.phase) {
            case WINDUP -> {
                // held a moment at its end if the blow is late in coming, then let go
                b.wound = over <= 0.0F ? ease(p) : over < 6.0F ? 1.0F : Math.max(0.0F, 1.0F - (over - 6.0F) / 4.0F);
            }
            case STRIKE -> {
                b.wound = 1.0F;
                // a leap's legs reach out as it leaves the ground, however long it is told to fly
                b.hit = leap ? snap(el / 5.0F) : over <= 0.0F ? snap(p) : 1.0F;
                if (over > 10.0F) {
                    float f = Math.max(0.0F, 1.0F - (over - 10.0F) / 5.0F);
                    b.wound *= f;
                    b.hit *= f;
                }
            }
            case RECOVER -> {
                boolean whiff = d.len > whiffAbove(d.move);
                // after a miss it stays down a while before it comes back
                float r = whiff ? 1.0F - ease((p - 0.35F) / 0.65F) : 1.0F - ease(p);
                b.hit = r;
                if (whiff) b.spent = r * Math.min(1.0F, el / 3.0F);
            }
            default -> {}
        }
        b.cock = b.wound * d.windup;
        return b;
    }

    /** {@code rest}, then {@code cock}ed, then the blow's, then spent, by the beat's weights. */
    static float steps(Beat b, float rest, float cock, float hit, float spent) {
        float v = Mth.lerp(b.cock, rest, cock);
        v = Mth.lerp(b.hit, v, hit);
        return Mth.lerp(b.spent, v, spent);
    }

    /** A wobble with no rhythm to it (about -1 to 1): two swings that never fall into step. */
    static float wobble(float t, float a, float b, float phase) {
        return 0.65F * Mth.sin(t * a + phase) + 0.35F * Mth.sin(t * b + phase * 1.7F + 1.3F);
    }

    /**
     * How much it walks (0 to 1): all of it at a walking pace (vanilla's walk is a third or so of its full swing then),
     * so a gait's sway and roll are its own at any pace and not half of it.
     */
    static float gait(Drive d) { return ease(d.walk / 0.35F); }

    /** How much it stands idle (not walking, in a move, reeling or dead): it breathes and shifts its weight. */
    static float idle(Drive d, Beat b) {
        if (d.dead || d.riding) return 0.0F;
        return Mth.clamp(1.0F - d.walk * 4.0F, 0.0F, 1.0F) * (1.0F - b.busy()) * (1.0F - d.reel);
    }

    /** Its breath now (-1 to 1). */
    static float breath(Drive d, FoeMotion.Traits tr) { return Mth.sin(Mth.TWO_PI * d.now / tr.breath + tr.phase); }

    /**
     * Which leg its weight is on now (-1 its right to 1 its left, 0 both), held a while and then shifted over the last
     * quarter of each spell.
     */
    static float shift(Drive d, FoeMotion.Traits tr) {
        float u = (d.now + tr.phase * 40.0F) / tr.shift;
        int k = Mth.floor(u);
        float f = u - k;
        float a = side(tr, k), c = side(tr, k + 1);
        return Mth.lerp(ease((f - 0.75F) / 0.25F), a, c);
    }

    private static float side(FoeMotion.Traits tr, int k) {
        float r = tr.roll(k);
        return r < 0.3F ? -1.0F : r < 0.6F ? 1.0F : r < 0.8F ? 0.0F : r < 0.9F ? -0.5F : 0.5F;
    }

    // ------------------------------------------------------------------------------------------------ the whole body

    /** Where the whole body is aimed this frame (degrees, blocks, scale). */
    static final class Core {
        float lean, twist, roll, swayX, swayZ, lift, wide, tall;

        void clear() {
            lean = twist = roll = swayX = swayZ = lift = 0.0F;
            wide = tall = 1.0F;
        }
    }

    private static final Beat BEAT_CORE = new Beat(), BEAT_LIMBS = new Beat();
    private static final Core CORE = new Core();

    /**
     * The whole body (after its turn to face its way, about its feet; its front is towards -z here): a sway about its
     * feet, a dip, the bend at its hips, a slime's squash.
     */
    public static void body(LivingEntity e, PoseStack ps, float pt) {
        FoeKind k = FoeKind.of(e);
        if (k == null || !on()) return;
        FoeMotion m = motion(e);
        read(e, k, pt, m.d);
        bodyFrame(m, ps);
    }

    /** The whole body's springs stepped to now (once a frame), and the body drawn bent as they say. */
    static void bodyFrame(FoeMotion m, PoseStack ps) {
        stepCore(m, m.d);
        Drive d = m.d;
        float lift = m.lift.x, swayX = m.swayX.x, swayZ = m.swayZ.x;
        float lean = m.lean.x, twist = m.twist.x, roll = m.roll.x, wide = m.wide.x, tall = m.tall.x;
        if (lift != 0.0F) ps.translate(0.0F, lift, 0.0F);
        if (swayX != 0.0F) ps.mulPose(Axis.XP.rotationDegrees(-swayX));
        if (swayZ != 0.0F) ps.mulPose(Axis.ZP.rotationDegrees(swayZ));
        if (lean != 0.0F || twist != 0.0F || roll != 0.0F) {
            // about its hips, where they are drawn (let down between strides)
            float h = (d.hipPx - m.drop) * d.px;
            ps.translate(0.0F, h, 0.0F);
            if (twist != 0.0F) ps.mulPose(Axis.YP.rotationDegrees(-twist));
            if (lean != 0.0F) ps.mulPose(Axis.XP.rotationDegrees(-lean));
            if (roll != 0.0F) ps.mulPose(Axis.ZP.rotationDegrees(roll));
            ps.translate(0.0F, -h, 0.0F);
        }
        if (wide != 1.0F || tall != 1.0F) ps.scale(wide, tall, wide);
    }

    /** The whole body's springs, a step to now: once a frame (snapped to their aim for a picture, or after a long gap). */
    static void stepCore(FoeMotion m, Drive d) {
        float dt = Float.isNaN(m.coreAt) ? -1.0F : d.now - m.coreAt;
        boolean snap = d.held || dt < 0.0F || dt > 4.0F;
        if (!snap && dt == 0.0F) return;
        m.coreAt = d.now;
        Beat b = beat(d, CORE_LEAD, BEAT_CORE);
        Core c = CORE;
        c.clear();
        aim(m, d, b, c);
        if (!snap) events(m, d);
        m.lastHurt = d.hurtTime;
        m.lastMove = d.move;
        m.lastPhase = d.phase;
        boolean slime = d.kind == FoeKind.SLIME;
        if (snap) {
            m.lean.snap(c.lean);
            m.twist.snap(c.twist);
            m.roll.snap(c.roll);
            m.swayX.snap(c.swayX);
            m.swayZ.snap(c.swayZ);
            m.lift.snap(c.lift);
            m.wide.snap(c.wide);
            m.tall.snap(c.tall);
            m.headKickX.snap(0.0F);
            m.headKickZ.snap(0.0F);
            m.armKick.snap(0.0F);
            return;
        }
        m.lean.step(c.lean, dt, 1.4F, 0.62F);
        m.twist.step(c.twist, dt, 1.3F, 0.6F);
        m.roll.step(c.roll, dt, 1.3F, 0.6F);
        m.swayX.step(c.swayX, dt, 0.9F, 0.55F);
        m.swayZ.step(c.swayZ, dt, 0.9F, 0.55F);
        m.lift.step(c.lift, dt, 1.5F, 0.5F);
        // a slime's jelly wobbles a while; a spider's body is barely squashed at all
        m.wide.step(c.wide, dt, slime ? 1.25F : 1.6F, slime ? 0.22F : 0.7F);
        m.tall.step(c.tall, dt, slime ? 1.25F : 1.6F, slime ? 0.22F : 0.7F);
        m.headKickX.step(0.0F, dt, 1.1F, 0.4F);
        m.headKickZ.step(0.0F, dt, 1.1F, 0.4F);
        m.armKick.step(0.0F, dt, 1.0F, 0.38F);
    }

    /** Where the whole body is aimed now: its move, its walk, standing idle, reeling. */
    static void aim(FoeMotion m, Drive d, Beat b, Core c) {
        FoeMotion.Traits tr = m.traits;
        float free = 1.0F - b.busy();
        float ph = d.pos * 0.6662F, sin = Mth.sin(ph), cos = Mth.cos(ph);
        if (d.armed != 0 && armedKind(d.kind)) armedCore(d, b, c);
        switch (d.kind) {
            case ZOMBIE -> {
                if (b.move == FoeMove.SLAM) {
                    // arched back under its raised fists, thrown forward into the blow, bent double after a miss
                    c.lean = steps(b, 0.0F, -12.0F, 30.0F, 44.0F);
                    float turn = tr.leftLead ? 4.0F : -4.0F;
                    c.twist = steps(b, 0.0F, -turn, turn, turn * 1.5F);
                }
                float shamble = gait(d) * free;
                if (shamble > 0.0F) {
                    // it rolls onto the leg it stands on (and drops onto a bad one), leans into its walk, and its
                    // shoulders swing against its steps
                    float stanceR = Math.max(0.0F, -sin), stanceL = Math.max(0.0F, sin);
                    float bad = tr.limpSide > 0 ? stanceR : stanceL;
                    c.roll += (sin * tr.sway - tr.limpSide * bad * tr.limp * 7.0F) * shamble;
                    c.lean += (tr.lurch + 2.0F) * shamble;
                    c.twist += -cos * tr.swing * shamble;
                    c.lift -= bad * tr.limp * 0.045F * shamble;
                }
            }
            case SKELETON -> {
                switch (b.move) {
                    case SWIPE -> {
                        // wound up turned to its right, its arm out behind; it uncoils through the swipe
                        c.twist = steps(b, 0.0F, 30.0F, -26.0F, -32.0F);
                        c.lean = steps(b, 0.0F, -4.0F, 10.0F, 16.0F);
                    }
                    case KICK -> {
                        // leaning back over its standing leg to throw the other out
                        c.lean = steps(b, 0.0F, -12.0F, -20.0F, -20.0F);
                        c.roll = steps(b, 0.0F, 4.0F, 5.0F, 5.0F);
                    }
                    case SHOT -> c.lean = -2.0F * b.cock - 5.0F * b.hit;
                    default -> {}
                }
                float stalk = stalking(d) * free;
                c.lean += 7.0F * stalk;
                float walk = gait(d) * free * (1.0F - stalk * 0.6F);
                c.roll += sin * 1.5F * walk;
                c.twist += -cos * 2.5F * walk;
            }
            case ENDERMAN -> {
                if (b.move == FoeMove.CLAW) c.lean = steps(b, 0.0F, -10.0F, 24.0F, 32.0F);
                float walk = gait(d) * free;
                c.roll += sin * 1.0F * walk;
                c.twist += -cos * 1.5F * walk;
            }
            case VINDICATOR, PILLAGER -> {
                float s = d.leftHanded ? -1.0F : 1.0F;
                if (b.move == FoeMove.CHOP) {
                    // its axe side drawn back as it rears, then turned through the chop
                    c.lean = steps(b, 0.0F, -8.0F, 24.0F, 30.0F);
                    c.twist = steps(b, 0.0F, 14.0F * s, -12.0F * s, -14.0F * s);
                } else if (b.move == FoeMove.BOLT) {
                    c.lean = 3.0F * b.cock;
                }
                float walk = gait(d) * free;
                c.roll += sin * 1.5F * walk;
                c.twist += -cos * 2.0F * walk;
            }
            case PIGLIN -> {
                // a piglin (or a brute): upright and light on its feet, its weight rocking from foot to foot as it trots;
                // its crossbow settled on its quarry before a bolt
                if (b.move == FoeMove.BOLT) c.lean = 3.0F * b.cock;
                float walk = gait(d) * free;
                c.roll += sin * 2.0F * walk;
                c.twist += -cos * 2.0F * walk;
            }
            case WITCH -> {
                if (b.move == FoeMove.THROW) {
                    c.twist = steps(b, 0.0F, 22.0F, -16.0F, -16.0F);
                    c.lean = steps(b, 0.0F, -8.0F, 12.0F, 12.0F);
                }
                float walk = gait(d) * free;
                c.roll += sin * 2.0F * walk;
            }
            case SPIDER, CAVE_SPIDER -> {
                switch (b.move) {
                    case POUNCE -> {
                        // front up off the ground, crouched; front down as it flies; flat after a miss
                        c.lean = steps(b, 0.0F, -12.0F, 6.0F, 4.0F);
                        c.lift = steps(b, 0.0F, -0.06F, 0.0F, -0.1F);
                    }
                    case DROP -> {
                        c.lean = steps(b, 0.0F, 12.0F, 14.0F, 0.0F);
                        c.lift = steps(b, 0.0F, -0.04F, 0.0F, -0.1F);
                    }
                    case BITE -> c.lean = steps(b, 0.0F, -14.0F, 8.0F, 4.0F);
                    default -> {}
                }
                // a little sway from side to side as its legs go round
                c.roll += Mth.sin(ph * 2.0F) * 1.2F * gait(d) * free;
            }
            case CREEPER -> {
                // its swell is its wind-up: the crouch and the shudder as small as the others'
                float s = ease(d.swell) * d.windup;
                // hunched over and shuddering as it swells
                c.lean += 6.0F * s + Mth.sin(d.now * 7.3F) * 1.1F * s * s;
                c.roll += Mth.sin(d.now * 9.1F) * 1.6F * s * s;
                c.roll += sin * 1.2F * gait(d);
            }
            case SLIME -> {
                if (b.move == FoeMove.SQUASH) {
                    // squashed down to spring; stretched as it leaves the ground; squashed again as it lands
                    if (b.phase == FoeMove.Phase.WINDUP) {
                        c.tall = Mth.lerp(b.cock, 1.0F, 0.62F);
                        c.wide = Mth.lerp(b.cock, 1.0F, 1.28F) + Mth.sin(d.now * 3.0F) * 0.02F * b.cock * b.t;
                    } else if (b.phase == FoeMove.Phase.STRIKE) {
                        float st = b.el < 3.0F ? snap(b.el / 3.0F) : Math.max(0.15F, 1.0F - (b.el - 3.0F) / 8.0F);
                        c.tall = Mth.lerp(st, 1.0F, 1.3F);
                        c.wide = Mth.lerp(st, 1.0F, 0.85F);
                    } else if (b.phase == FoeMove.Phase.RECOVER) {
                        c.tall = 1.0F - 0.3F * b.hit;
                        c.wide = 1.0F + 0.25F * b.hit;
                    }
                }
            }
        }
        float idle = idle(d, b);
        if (idle > 0.0F) {
            // a slow breath, and now and then its weight shifted onto one leg
            float br = breath(d, tr);
            if (d.kind == FoeKind.SLIME) {
                c.tall += 0.025F * br * idle;
                c.wide -= 0.02F * br * idle;
            } else {
                c.lean += (d.kind == FoeKind.SKELETON ? 0.5F : 0.9F) * br * idle;
                if (d.kind != FoeKind.SPIDER && d.kind != FoeKind.CAVE_SPIDER) {
                    float sh = shift(d, tr);
                    c.roll += 2.2F * sh * idle;
                    c.twist += 1.5F * sh * idle;
                }
                if (d.kind == FoeKind.ZOMBIE) {
                    // the dead sway where they stand
                    c.roll += wobble(d.now, 0.05F, 0.083F, tr.phase) * 1.5F * idle;
                    c.lean += tr.lurch * 0.5F * idle;
                }
            }
        }
        if (d.reel > 0.0F) {
            // reeling: slumped, and swaying as it fights to keep its feet
            float r = d.reel;
            float w1 = wobble(d.now, 0.13F, 0.29F, tr.phase), w2 = wobble(d.now, 0.11F, 0.23F, tr.phase + 2.1F);
            float w3 = wobble(d.now, 0.09F, 0.19F, tr.phase + 4.2F), w4 = wobble(d.now, 0.15F, 0.27F, tr.phase + 5.3F);
            switch (d.kind) {
                case SLIME -> {
                    c.tall += 0.08F * w1 * r;
                    c.wide -= 0.06F * w1 * r;
                }
                case SPIDER, CAVE_SPIDER -> {
                    c.lean += 5.0F * r;
                    c.roll += 6.0F * w1 * r;
                    c.lift -= 0.04F * r;
                }
                default -> {
                    c.lean += 12.0F * r;
                    c.roll += 8.0F * w1 * r;
                    c.twist += 5.0F * w2 * r;
                    c.swayX += 2.5F * w3 * r;
                    c.swayZ += 3.0F * w4 * r;
                }
            }
        }
        if (d.dead) {
            // vanilla's fall takes it from here
            c.lean = c.twist = c.roll = c.swayX = c.swayZ = 0.0F;
        }
    }

    /** A skeleton walking with its bow up at a quarry: how much it stalks. */
    private static float stalking(Drive d) { return d.aggressive && d.bow ? gait(d) : 0.0F; }

    /** Things that happen at once: a blow landing on it, a landing from a leap, fists into the ground. */
    private static void events(FoeMotion m, Drive d) {
        if (d.hurtTime > m.lastHurt && !d.dead) flinch(m, d);
        if (d.move == m.lastMove && d.phase == m.lastPhase) return;
        if (d.phase != FoeMove.Phase.RECOVER) return;
        boolean whiff = d.len > whiffAbove(d.move);
        switch (d.move) {
            case POUNCE, DROP -> {
                // it lands: its body sinks onto its legs and comes up again
                m.lift.kick(-0.045F);
                m.lean.kick(whiff ? 8.0F : 5.0F);
            }
            case SQUASH -> {
                m.tall.kick(-0.08F);
                m.wide.kick(0.06F);
            }
            case SLAM, CLAW, CHOP, HEAVE -> {
                // the blow meets something (a body, or the ground after a miss): a jolt back up through it
                m.lean.kick(whiff ? -12.0F : -6.0F);
                m.armKick.kick(whiff ? 0.25F : 0.12F);
            }
            case SLASH, BACKHAND, HACK -> {
                // a cut meets its quarry (or nothing, and carries on round)
                m.lean.kick(whiff ? 3.0F : -3.0F);
                m.armKick.kick(whiff ? 0.0F : 0.08F);
            }
            case THRUST -> {
                // the point driven home jars it back; a miss carries it on a little further
                m.lean.kick(whiff ? 4.0F : -7.0F);
                m.armKick.kick(whiff ? 0.0F : 0.14F);
            }
            default -> {}
        }
    }

    /**
     * A blow lands on it: its body is shoved away from where the blow came from and wobbles back, the head and arms a
     * beat behind (less while it powers through a blow of its own).
     */
    static void flinch(FoeMotion m, Drive d) {
        float k = d.phase == FoeMove.Phase.WINDUP || d.phase == FoeMove.Phase.STRIKE ? 0.45F : 1.0F;
        // no two blows quite alike
        k *= 0.85F + 0.3F * (FoeMotion.Traits.mix(m.traits.seed + d.hurtTime * 31L + (long) d.now) >>> 40) / (float) (1L << 24);
        float f = d.hitKnown ? d.hitFront : 1.0F, s = d.hitKnown ? d.hitSide : 0.0F;
        switch (d.kind) {
            case SLIME -> {
                m.tall.kick(-0.1F * k);
                m.wide.kick(0.08F * k);
            }
            case SPIDER, CAVE_SPIDER -> {
                m.lean.kick(-f * 20.0F * k);
                m.roll.kick(s * 18.0F * k);
                m.lift.kick(0.02F * k);
            }
            default -> {
                m.lean.kick(-f * 26.0F * k);
                m.roll.kick(s * 22.0F * k);
                m.twist.kick(Math.signum(f) * s * 22.0F * k);
                m.headKickX.kick(-f * 0.32F * k);
                m.headKickZ.kick(s * 0.22F * k);
                m.armKick.kick(0.35F * k);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the parts

    /** The parts being posed this draw, by slot: vanilla's channels under them, and how much each one's aim follows vanilla's. */
    static final class Rig {
        final ModelPart[] p = new ModelPart[SLOTS];
        final float[] vanilla = new float[SLOTS * CH], follow = new float[SLOTS * CH];
        final boolean[] live = new boolean[SLOTS];

        void clear() {
            for (int s = 0; s < SLOTS; s++) {
                p[s] = null;
                live[s] = false;
            }
        }

        void put(int s, @Nullable ModelPart part) {
            p[s] = part;
            live[s] = part != null && part.visible;
        }

        /** Notes vanilla's pose of every part, once what vanilla leaves alone has been put back. */
        void begin() {
            for (int s = 0; s < SLOTS; s++) {
                ModelPart q = p[s];
                if (q == null) continue;
                for (int ch = 0; ch < CH; ch++) {
                    vanilla[s * CH + ch] = get(s, ch);
                    follow[s * CH + ch] = 1.0F;
                }
            }
        }

        float get(int s, int ch) {
            ModelPart q = p[s];
            if (q == null) return 0.0F;
            return switch (ch) {
                case X -> q.xRot;
                case Y -> q.yRot;
                case Z -> q.zRot;
                default -> q.y;
            };
        }

        void set(int s, int ch, float v) {
            ModelPart q = p[s];
            if (q == null) return;
            switch (ch) {
                case X -> q.xRot = v;
                case Y -> q.yRot = v;
                case Z -> q.zRot = v;
                default -> q.y = v;
            }
        }

        /** Turns slot {@code s} {@code w} of the way to {@code (x, y, z)}. */
        void rot(int s, float w, float x, float y, float z) {
            if (p[s] == null || w == 0.0F) return;
            toward(s, X, w, x);
            toward(s, Y, w, y);
            toward(s, Z, w, z);
        }

        /** One channel {@code w} of the way to {@code to}. */
        void toward(int s, int ch, float w, float to) {
            if (p[s] == null || w == 0.0F) return;
            set(s, ch, Mth.lerp(w, get(s, ch), to));
            follow[s * CH + ch] *= 1.0F - w;
        }

        void add(int s, int ch, float a) {
            if (p[s] == null || a == 0.0F) return;
            set(s, ch, get(s, ch) + a);
        }

        /** A channel scaled by {@code f} (vanilla's swing made smaller). */
        void scale(int s, int ch, float f) {
            if (p[s] == null || f == 1.0F) return;
            set(s, ch, get(s, ch) * f);
            follow[s * CH + ch] *= f;
        }
    }

    /** How quick and how springy each slot's parts are this draw (radians a tick, damping). */
    static final class Springs {
        final float[] w = new float[SLOTS], z = new float[SLOTS];

        Springs set(int s, float w, float z) {
            this.w[s] = w;
            this.z[s] = z;
            return this;
        }
    }

    private static final Rig RIG = new Rig();
    private static final Springs SPRINGS = new Springs();
    private static final float[] UNBEND = new float[9], HANG = new float[9], HANG_OUT = new float[9], ANGLES = new float[3];

    /** Poses the model's parts for the mob's move, flinch, reel, walk and breath (after vanilla's setupAnim). */
    public static void parts(LivingEntity e, EntityModel<?> model, float pt) {
        FoeKind k = FoeKind.of(e);
        if (k == null || !on()) return;
        FoeMotion m = MOTIONS.get(e);
        // (its body is drawn first each frame, which reads what it is doing)
        if (m == null || m.d.kind != bodyOf(k)) return;
        partsFrame(model, m);
    }

    /** The parts posed for this frame (their springs stepped once a frame; a layer's copy of the model posed alike). */
    static void partsFrame(EntityModel<?> model, FoeMotion m) {
        Drive d = m.d;
        float dt = Float.isNaN(m.partsAt) ? -1.0F : d.now - m.partsAt;
        m.partsSnap = d.held || dt < 0.0F || dt > 4.0F;
        m.partsStep = m.partsSnap || dt > 0.0F;
        m.partsDt = Math.max(0.0F, dt);
        if (m.partsStep) {
            m.partsAt = d.now;
            boolean planted = d.ground && !d.water && !d.riding && !d.dead;
            if (m.partsSnap) m.ground.snap(planted ? 1.0F : 0.0F);
            else m.ground.step(planted ? 1.0F : 0.0F, m.partsDt, 0.8F, 1.0F);
        }
        Beat b = beat(d, LIMB_LEAD, BEAT_LIMBS);
        switch (d.kind) {
            case ZOMBIE, SKELETON, ENDERMAN, PIGLIN -> {
                if (model instanceof HumanoidModel<?> h) humanoid(h, m, d, b);
            }
            case VINDICATOR, PILLAGER -> {
                if (model instanceof IllagerModel<?> il) illager(il, m, d, b);
            }
            case WITCH -> {
                if (model instanceof HierarchicalModel<?> hm) witch(hm.root(), m, d, b);
            }
            case SPIDER, CAVE_SPIDER -> {
                if (model instanceof HierarchicalModel<?> hm) spider(hm.root(), m, d, b);
            }
            case CREEPER -> {
                if (model instanceof HierarchicalModel<?> hm) creeper(hm.root(), m, d, b);
            }
            default -> {}
        }
    }

    @Nullable
    private static ModelPart child(@Nullable ModelPart root, String name) {
        return root != null && root.hasChild(name) ? root.getChild(name) : null;
    }

    // ------------------------------------------------------------------------------------------------ humanoids

    /**
     * Zombies, skeletons, endermen and piglins (the Nether's on the body they move with, {@link #bodyOf}): their kind's
     * move, then what every body does, smoothed, legs kept planted.
     */
    private static void humanoid(HumanoidModel<?> h, FoeMotion m, Drive d, Beat b) {
        Rig r = RIG;
        r.clear();
        // (vanilla never sets these: put back so nothing carries over)
        h.head.zRot = 0.0F;
        h.body.zRot = 0.0F;
        r.put(HEAD, h.head);
        r.put(BODY, h.body);
        r.put(R_ARM, h.rightArm);
        r.put(L_ARM, h.leftArm);
        r.put(R_LEG, h.rightLeg);
        r.put(L_LEG, h.leftLeg);
        r.begin();
        switch (d.kind) {
            case ZOMBIE -> zombie(r, m, d, b);
            case SKELETON -> skeleton(r, d, b);
            case ENDERMAN -> enderman(r, d, b);
            case PIGLIN -> {
                // its head steadied on its quarry along its crossbow before the bolt
                if (b.move == FoeMove.BOLT) r.add(HEAD, X, 0.06F * b.cock);
            }
            default -> {}
        }
        armed(r, m, d, b);
        upright(r, m, d, b, d.kind == FoeKind.ZOMBIE ? 0.85F : 1.0F);
        Springs sp = SPRINGS;
        boolean leftLead = m.traits.leftLead;
        float reel = d.reel;
        float armW = Mth.lerp(reel, 1.15F, 0.55F), armZ = Mth.lerp(reel, 0.5F, 0.28F);
        sp.set(HEAD, Mth.lerp(reel, 0.95F, 0.5F), Mth.lerp(reel, 0.6F, 0.3F))
                .set(BODY, 1.4F, 0.7F)
                .set(R_ARM, armW * (leftLead ? 0.9F : 1.1F), armZ)
                .set(L_ARM, armW * (leftLead ? 1.1F : 0.9F), armZ)
                .set(R_LEG, 1.9F, 0.85F)
                .set(L_LEG, 1.9F, 0.85F);
        smooth(r, m, sp);
        bothHands(r, d, b);
        stepGrip(m);
        float drop = drop(r, m, d, R_LEG, L_LEG);
        unbend(r, m, R_LEG, L_LEG);
        if (drop != 0.0F) {
            for (ModelPart q : new ModelPart[]{h.head, h.body, h.rightArm, h.leftArm, h.rightLeg, h.leftLeg}) q.y += drop;
        }
        h.hat.copyFrom(h.head);
        if (h instanceof PlayerModel<?> pm) {
            // a piglin's outer layer (its sleeves, trousers and jerkin) is drawn as parts of its own: posed as what it covers
            pm.leftSleeve.copyFrom(h.leftArm);
            pm.rightSleeve.copyFrom(h.rightArm);
            pm.leftPants.copyFrom(h.leftLeg);
            pm.rightPants.copyFrom(h.rightLeg);
            pm.jacket.copyFrom(h.body);
        }
    }

    /**
     * What every upright body does besides its moves: the jolt of a blow through its head and arms, legs that don't
     * flail as it is hit, a stagger (arms hanging straight down, head lolling, feet braced), a breath and a shift of
     * weight, vanilla's twist of a swing given over to its hips, and a head that steadies itself on what it looks at.
     */
    private static void upright(Rig r, FoeMotion m, Drive d, Beat b, float steady) {
        FoeMotion.Traits tr = m.traits;
        float kick = m.armKick.x;
        r.add(HEAD, X, m.headKickX.x);
        r.add(HEAD, Z, m.headKickZ.x);
        r.add(R_ARM, X, -kick);
        r.add(L_ARM, X, -kick * 0.8F);
        r.add(R_ARM, Z, kick * 0.4F);
        r.add(L_ARM, Z, -kick * 0.4F);
        if (d.hurt > 0.0F) {
            r.scale(R_LEG, X, 1.0F - 0.7F * d.hurt);
            r.scale(L_LEG, X, 1.0F - 0.7F * d.hurt);
        }
        float lean = m.lean.x * Mth.DEG_TO_RAD, twist = m.twist.x * Mth.DEG_TO_RAD, roll = m.roll.x * Mth.DEG_TO_RAD;
        if (d.reel > 0.0F) {
            float rl = d.reel;
            hang(r, R_ARM, rl * 0.85F, 0.06F, 0.1F, lean, twist, roll);
            hang(r, L_ARM, rl * 0.85F, 0.06F, -0.1F, lean, twist, roll);
            r.add(HEAD, X, 0.45F * rl);
            r.add(HEAD, Z, 0.3F * rl * wobble(d.now, 0.17F, 0.31F, tr.phase + 1.0F));
            float step = wobble(d.now, 0.21F, 0.43F, tr.phase + 2.0F);
            r.add(R_LEG, Z, 0.1F * rl);
            r.add(L_LEG, Z, -0.1F * rl);
            r.add(R_LEG, X, 0.18F * rl * step);
            r.add(L_LEG, X, -0.18F * rl * step);
        }
        float idle = idle(d, b);
        if (idle > 0.0F) {
            float br = breath(d, tr);
            r.add(R_ARM, Z, 0.025F * br * idle);
            r.add(L_ARM, Z, -0.025F * br * idle);
            // the leg its weight is off eases out and forward
            float sh = shift(d, tr);
            r.add(R_LEG, Z, 0.07F * Math.max(0.0F, sh) * idle);
            r.add(R_LEG, X, -0.06F * Math.max(0.0F, sh) * idle);
            r.add(L_LEG, Z, -0.07F * Math.max(0.0F, -sh) * idle);
            r.add(L_LEG, X, -0.06F * Math.max(0.0F, -sh) * idle);
        }
        // vanilla twists the body for a swing: its hips do that here
        r.toward(BODY, Y, b.busy(), 0.0F);
        // its eyes kept on what it looks at as its body bends under them (less so bent double, looking at the ground)
        float k = 0.75F * steady * (1.0F - 0.45F * b.spent);
        r.add(HEAD, X, -k * lean);
        if (d.bow && d.aggressive) {
            // and a drawn bow kept on it too
            r.add(R_ARM, X, -k * lean);
            r.add(L_ARM, X, -k * lean);
        }
        r.add(HEAD, Y, -0.6F * steady * twist);
        r.add(HEAD, Z, -0.5F * steady * roll);
    }

    /** Slot {@code s} {@code w} of the way to hanging straight down from a body bent so (a little forward and out). */
    private static void hang(Rig r, int s, float w, float x, float z, float lean, float twist, float roll) {
        if (r.p[s] == null || w <= 0.0F) return;
        FoeBend.unbend(lean, twist, roll, UNBEND);
        FoeBend.matrix(x, 0.0F, z, HANG);
        FoeBend.angles(FoeBend.mul(UNBEND, HANG, HANG_OUT), ANGLES);
        r.rot(s, w, ANGLES[0], ANGLES[1], ANGLES[2]);
    }

    /**
     * A zombie: its own shamble (short steps, a limp or a lurch, its arms held unevenly and swinging a beat behind its
     * steps, its head lolling); its slam: both arms up over its head as it arches back (a tremor as it holds them), then
     * down together in front as its hips throw it forward; after a miss, bent double over its fists.
     */
    private static void zombie(Rig r, FoeMotion m, Drive d, Beat b) {
        FoeMotion.Traits tr = m.traits;
        float busy = b.busy(), free = 1.0F - busy, c = b.cock, hi = b.hit, sp = b.spent;
        float ph = d.pos * 0.6662F, shamble = gait(d) * free;
        if (!d.using) {
            r.add(R_ARM, X, tr.armR * free);
            r.add(L_ARM, X, tr.armL * free);
            r.add(R_ARM, Z, tr.spreadR * free);
            r.add(L_ARM, Z, -tr.spreadL * free);
            if (shamble > 0.0F) {
                float swing = Mth.sin(ph + 1.2F) * 0.1F * shamble;
                r.add(R_ARM, X, swing);
                r.add(L_ARM, X, -swing);
                float out = Mth.sin(ph + 0.6F) * 0.05F * shamble;
                r.add(R_ARM, Z, out);
                r.add(L_ARM, Z, out);
            }
        }
        if (shamble > 0.0F) {
            shamble(r, R_LEG, tr.limpSide > 0 ? tr.limp : 0.0F, shamble);
            shamble(r, L_LEG, tr.limpSide < 0 ? tr.limp : 0.0F, shamble);
            r.add(HEAD, Z, Mth.sin(ph) * tr.loll * shamble);
            r.add(HEAD, X, 0.06F * shamble);
        }
        r.add(HEAD, Z, tr.headTilt * (1.0F - 0.6F * busy));
        if (b.move != FoeMove.SLAM) return;
        float lead = tr.leftLead ? -1.0F : 1.0F;
        int front = tr.leftLead ? L_LEG : R_LEG, back = tr.leftLead ? R_LEG : L_LEG;
        // up over its head, a little back and apart (the leading arm a little higher)
        r.rot(R_ARM, c, -3.05F - 0.07F * lead, 0.0F, -0.3F);
        r.rot(L_ARM, c, -3.05F + 0.07F * lead, 0.0F, 0.3F);
        if (b.phase == FoeMove.Phase.WINDUP && b.t > 0.55F) {
            float tremor = Mth.sin(d.now * 2.3F) * 0.035F * c;
            r.add(R_ARM, X, tremor);
            r.add(L_ARM, X, -tremor);
        }
        // its weight back on its back foot
        r.rot(front, c, -0.22F, 0.0F, 0.04F * lead);
        r.rot(back, c, 0.28F, 0.0F, -0.04F * lead);
        r.add(HEAD, X, -0.12F * c);
        // down in front, fists together, stepping into it
        r.rot(R_ARM, hi, -1.25F, 0.0F, -0.06F);
        r.rot(L_ARM, hi, -1.25F, 0.0F, 0.06F);
        r.rot(front, hi, -0.55F, 0.0F, 0.02F * lead);
        r.rot(back, hi, 0.42F, 0.0F, -0.02F * lead);
        r.add(HEAD, X, 0.1F * hi);
        // a miss: its fists driven into the ground in front of it, its feet spread
        r.rot(R_ARM, sp, -0.95F, 0.0F, -0.12F);
        r.rot(L_ARM, sp, -0.95F, 0.0F, 0.12F);
        r.rot(front, sp, -0.5F, 0.0F, 0.03F * lead);
        r.rot(back, sp, 0.48F, 0.0F, -0.03F * lead);
        r.add(HEAD, X, 0.35F * sp);
    }

    /** A zombie's leg as it shambles: shorter steps, and on a bad leg a shorter step forward still (a limp). */
    private static void shamble(Rig r, int s, float limp, float w) {
        float v = r.get(s, X);
        r.scale(s, X, 1.0F - (0.2F + (v < 0.0F ? 0.45F * limp : 0.0F)) * w);
    }

    /**
     * A skeleton: with nothing to shoot with, its arm drawn out behind it as it turns away, then swept across as it
     * uncoils; its kick (a leg raised and shot out, leaning back over the other, arms out for balance); the last of its
     * draw pulled further back before the arrow goes, and the recoil. Stalking with its bow up, it takes shorter steps.
     */
    private static void skeleton(Rig r, Drive d, Beat b) {
        float c = b.cock, hi = b.hit, sp = b.spent;
        switch (b.move) {
            case SWIPE -> {
                r.rot(R_ARM, c, -1.75F, 1.45F, 0.0F);
                r.rot(L_ARM, c, -0.7F, 0.0F, -0.25F);
                r.rot(R_LEG, c, 0.22F, 0.0F, 0.03F);
                r.rot(L_LEG, c, -0.2F, 0.0F, -0.03F);
                r.rot(R_ARM, hi, -1.5F, -0.7F, 0.0F);
                r.rot(L_ARM, hi, -0.3F, 0.0F, -0.1F);
                r.rot(R_LEG, hi, -0.3F, 0.0F, 0.03F);
                r.rot(L_LEG, hi, 0.25F, 0.0F, -0.03F);
                r.rot(R_ARM, sp, -0.85F, -0.8F, 0.0F);
            }
            case KICK -> {
                r.rot(R_LEG, c, -0.95F, 0.0F, 0.02F);
                r.rot(L_LEG, c, 0.1F, 0.0F, -0.03F);
                r.rot(R_ARM, c, -0.35F, 0.0F, 0.55F);
                r.rot(L_ARM, c, -0.35F, 0.0F, -0.55F);
                r.rot(R_LEG, hi, -1.5F, 0.0F, 0.02F);
                r.rot(L_LEG, hi, 0.18F, 0.0F, -0.03F);
                r.rot(R_ARM, hi, -0.2F, 0.0F, 0.75F);
                r.rot(L_ARM, hi, -0.2F, 0.0F, -0.75F);
            }
            case SHOT -> {
                // the string pulled the last bit back; after the arrow goes, the bow kicks up and the hand flies back
                r.add(L_ARM, Y, 0.16F * c);
                r.add(R_ARM, Y, -0.05F * c);
                r.add(HEAD, X, 0.04F * c);
                r.add(R_ARM, X, -0.3F * hi);
                r.add(L_ARM, X, -0.25F * hi);
                r.add(L_ARM, Y, 0.3F * hi);
            }
            default -> {}
        }
        float stalk = stalking(d) * (1.0F - b.busy());
        if (stalk > 0.0F) {
            r.scale(R_LEG, X, 1.0F - 0.35F * stalk);
            r.scale(L_LEG, X, 1.0F - 0.35F * stalk);
        }
    }

    /** An enderman's blow: both long arms raised high and apart as it rears, then brought down together; hunched after a miss. */
    private static void enderman(Rig r, Drive d, Beat b) {
        if (b.move != FoeMove.CLAW) return;
        float c = b.cock, hi = b.hit, sp = b.spent;
        r.rot(R_ARM, c, -3.0F, 0.0F, -0.42F);
        r.rot(L_ARM, c, -3.0F, 0.0F, 0.42F);
        r.rot(R_LEG, c, -0.15F, 0.0F, 0.03F);
        r.rot(L_LEG, c, 0.2F, 0.0F, -0.03F);
        r.add(HEAD, X, -0.15F * c);
        r.rot(R_ARM, hi, -1.15F, 0.0F, -0.1F);
        r.rot(L_ARM, hi, -1.15F, 0.0F, 0.1F);
        r.rot(R_LEG, hi, -0.4F, 0.0F, 0.03F);
        r.rot(L_LEG, hi, 0.3F, 0.0F, -0.03F);
        r.rot(R_ARM, sp, -0.75F, 0.0F, -0.18F);
        r.rot(L_ARM, sp, -0.75F, 0.0F, 0.18F);
        r.rot(R_LEG, sp, -0.42F, 0.0F, 0.03F);
        r.rot(L_LEG, sp, 0.42F, 0.0F, -0.03F);
        r.add(HEAD, X, 0.3F * sp);
    }

    // ------------------------------------------------------------------------------------------------ armed (0.33.4)

    /** The kinds (or the bodies) that fight with a blade in hand (combat.foes.FoeArms). */
    static boolean armedKind(FoeKind k) { return k.armed; }

    /** Whether it holds its blade out to fight: armed, angry and alive. */
    private static boolean ready(Drive d) { return d.armed != 0 && d.aggressive && !d.dead && !d.riding; }

    /**
     * An armed mob's body (Taran 2026-12-02; its blade side mirrored for a left-handed one): squared up behind its blade
     * while it fights; wound round to its blade side for a cut and uncoiled through it (back the other way for the next);
     * for a thrust, its blade side drawn back and its weight on its back foot, trembling, then thrown forward into the
     * lunge; for a heave, leaning back under the axe, trembling, then bent over into the blow; braced behind its guard,
     * rocked back by a blow on it.
     */
    private static void armedCore(Drive d, Beat b, Core c) {
        float s = d.leftHanded ? -1.0F : 1.0F;
        float rl = ready(d) ? 1.0F : 0.0F, rt = -6.0F * rl, rlean = 3.0F * rl;
        switch (b.move) {
            case SLASH -> {
                c.lean = steps(b, rlean, -5.0F, 9.0F, 15.0F);
                c.twist = s * steps(b, rt, 22.0F, -20.0F, -26.0F);
                c.roll = s * steps(b, 0.0F, -3.0F, 2.0F, 3.0F);
            }
            case BACKHAND -> {
                c.lean = steps(b, rlean, -3.0F, 8.0F, 14.0F);
                c.twist = s * steps(b, rt, -24.0F, 18.0F, 24.0F);
                c.roll = s * steps(b, 0.0F, 2.0F, -2.0F, -3.0F);
            }
            case THRUST -> {
                c.lean = steps(b, rlean, -5.0F, 16.0F, 23.0F);
                c.twist = s * steps(b, rt, 26.0F, -18.0F, -20.0F);
                c.lift = steps(b, 0.0F, -0.035F, -0.02F, -0.03F);
            }
            case HACK -> {
                c.lean = steps(b, rlean, -6.0F, 15.0F, 22.0F);
                c.twist = s * steps(b, rt, 12.0F, -10.0F, -12.0F);
            }
            case HEAVE -> {
                c.lean = steps(b, rlean, -14.0F, 26.0F, 33.0F);
                c.twist = s * steps(b, rt, 4.0F, -4.0F, -4.0F);
                c.lift = steps(b, 0.0F, -0.02F, -0.05F, -0.07F);
            }
            case GUARD -> {
                float g = b.cock, f = d.guardFlick;
                c.lean = Mth.lerp(g, rlean, -3.0F) - 7.0F * Math.abs(f) * g;
                c.twist = s * (Mth.lerp(g, rt, 12.0F) + 8.0F * Math.max(0.0F, f) * g);
            }
            default -> {
                c.lean = rlean * (1.0F - b.busy());
                c.twist = s * rt * (1.0F - b.busy());
            }
        }
        if (b.phase == FoeMove.Phase.WINDUP && ArmedRules.strong(b.move) && b.t > 0.35F) {
            // the strong attack's draw trembles, more as it comes
            float k = b.cock * ease((b.t - 0.35F) / 0.4F);
            c.roll += Mth.sin(d.now * 2.9F) * 1.4F * k;
            c.lean += Mth.sin(d.now * 2.3F + 1.0F) * 0.8F * k;
        }
    }

    /**
     * An armed mob's arms and legs: its blade held out before it, point up at its quarry, while it fights (a zombie's
     * other arm still reaching for it); a cut flicked back over its blade shoulder and swept across, the next back the
     * other way; a thrust drawn back low at its hip with its other hand out before it, trembling, then driven straight
     * out as it lunges off its back foot; an axe's chop from beside its head, short; its heave up over its head in both
     * hands, trembling, then down in front, bent over it after a miss; its guard across its body, the blade rising past
     * its other shoulder, knocked back by a blow on it or flicked out by a parry. Its blade's turn in its fist goes with
     * each ({@link #grip}).
     */
    private static void armed(Rig r, FoeMotion m, Drive d, Beat b) {
        m.gripK = 0.0F;
        m.gripAdd = 0.0F;
        m.wristAim = 0.0F;
        m.rollAim = 0.0F;
        if (d.armed == 0 || !armedKind(d.kind)) return;
        float s = d.leftHanded ? -1.0F : 1.0F;
        int main = d.leftHanded ? L_ARM : R_ARM, off = d.leftHanded ? R_ARM : L_ARM;
        int mainLeg = d.leftHanded ? L_LEG : R_LEG, offLeg = d.leftHanded ? R_LEG : L_LEG;
        boolean axe = d.armed == AXE, zombie = d.kind == FoeKind.ZOMBIE;
        // a strong attack's draw is its tell, so it goes all the way where other wind-ups stop short (WINDUP)
        float c = ArmedRules.strong(b.move) ? b.wound : b.cock, hi = b.hit, sp = b.spent, busy = b.busy(), free = 1.0F - busy;
        float rd = ready(d) ? 1.0F : 0.0F;
        if (rd > 0.0F) {
            limb(r, main, rd, s, axe ? -1.05F : -0.9F, axe ? 0.05F : -0.12F, 0.0F);
            if (zombie) limb(r, off, rd, s, -1.15F, 0.0F, -0.05F);
            else limb(r, off, rd, s, -0.42F, 0.1F, -0.12F);
            // its blade side's foot a little forward, standing; its arms swing a little as it walks
            float stand = rd * (1.0F - gait(d)) * free;
            r.toward(mainLeg, X, stand, -0.14F);
            r.toward(offLeg, X, stand, 0.12F);
            float ph = d.pos * 0.6662F, walk = gait(d) * free * rd;
            r.add(off, X, Mth.cos(ph) * 0.3F * walk * (d.leftHanded ? -1.0F : 1.0F));
            r.add(main, X, -Mth.cos(ph) * 0.1F * walk * (d.leftHanded ? -1.0F : 1.0F));
        }
        float k = 0.4F * rd, roll = 0.0F, wrist = 0.0F;
        switch (b.move) {
            case SLASH -> {
                limb(r, main, c, s, -2.35F, 0.75F, 0.1F);
                limb(r, off, c, s, -0.6F, 0.2F, -0.25F);
                legs(r, mainLeg, offLeg, c, s, 0.18F, -0.2F, 0.0F);
                r.add(HEAD, X, -0.05F * c);
                limb(r, main, hi, s, -1.3F, -0.95F, 0.0F);
                limb(r, off, hi, s, -0.25F, -0.2F, -0.35F);
                legs(r, mainLeg, offLeg, hi, s, -0.3F, 0.28F, 0.0F);
                limb(r, main, sp, s, -0.85F, -1.15F, 0.0F);
                limb(r, off, sp, s, -0.15F, -0.2F, -0.4F);
                legs(r, mainLeg, offLeg, sp, s, -0.32F, 0.3F, 0.0F);
                r.add(HEAD, X, 0.15F * sp);
                k = Mth.lerp(busy, k, 0.75F);
                // its edge leads the sweep: the blade laid nearly flat across it, rolled part way as it is drawn back
                // (its flat still shows from in front, the tell) and the rest of the way as it cuts
                roll = keyed(c, hi, sp, ROLL_SLASH * DRAWN_ROLL, ROLL_SLASH, ROLL_SLASH);
            }
            case BACKHAND -> {
                limb(r, main, c, s, -2.0F, -1.05F, -0.15F);
                limb(r, off, c, s, -0.4F, -0.1F, -0.3F);
                legs(r, mainLeg, offLeg, c, s, -0.25F, 0.2F, 0.0F);
                limb(r, main, hi, s, -1.35F, 0.85F, 0.05F);
                limb(r, off, hi, s, -0.5F, 0.25F, -0.15F);
                legs(r, mainLeg, offLeg, hi, s, 0.2F, -0.25F, 0.0F);
                limb(r, main, sp, s, -0.9F, 1.1F, 0.1F);
                legs(r, mainLeg, offLeg, sp, s, 0.25F, -0.3F, 0.0F);
                r.add(HEAD, X, 0.12F * sp);
                k = Mth.lerp(busy, k, 0.75F);
                roll = keyed(c, hi, sp, ROLL_BACKHAND * DRAWN_ROLL, ROLL_BACKHAND, ROLL_BACKHAND);
            }
            case THRUST -> {
                limb(r, main, c, s, 0.45F, 0.05F, 0.12F);
                limb(r, off, c, s, -1.05F, 0.15F, -0.05F);
                legs(r, mainLeg, offLeg, c, s, 0.38F, -0.35F, 0.0F);
                r.add(HEAD, X, 0.08F * c);
                tremble(r, d, b, main, 0.05F);
                limb(r, main, hi, s, -1.55F, -0.08F, 0.0F);
                limb(r, off, hi, s, 0.35F, 0.0F, -0.2F);
                legs(r, mainLeg, offLeg, hi, s, 0.5F, -0.62F, 0.0F);
                limb(r, main, sp, s, -1.25F, 0.0F, 0.0F);
                legs(r, mainLeg, offLeg, sp, s, 0.55F, -0.7F, 0.0F);
                r.add(HEAD, X, 0.1F * sp);
                k = Mth.lerp(busy, k, 1.0F);
                // drawn back, its point raised at its quarry; level as it drives it out
                m.gripAdd = c * Mth.lerp(hi, 0.5F, 0.3F);
            }
            case HACK -> {
                limb(r, main, c, s, -2.75F, 0.3F, -0.1F);
                limb(r, off, c, s, -0.5F, 0.0F, -0.2F);
                legs(r, mainLeg, offLeg, c, s, 0.15F, -0.18F, 0.0F);
                limb(r, main, hi, s, -1.0F, -0.15F, 0.0F);
                limb(r, off, hi, s, -0.2F, 0.0F, -0.2F);
                legs(r, mainLeg, offLeg, hi, s, -0.32F, 0.28F, 0.0F);
                limb(r, main, sp, s, -0.65F, -0.2F, 0.0F);
                r.add(HEAD, X, 0.15F * sp);
                k = Mth.lerp(busy, k, 0.5F);
                // the axe's bit leads the chop down
                roll = keyed(c, hi, sp, ROLL_HACK_DRAWN, ROLL_HACK, ROLL_HACK);
            }
            case HEAVE -> {
                // both hands on the haft (Taran 2026-12-02: the whole heave): the arms up over its head, leaning in until
                // the fists meet; brought down in front of it still together, the arms closing in as they fall, and after
                // a miss down low before it, bent over the axe in the ground (the other arm is drawn as this one's mirror
                // once the springs have swung it, see bothHands)
                limb(r, main, c, s, -3.0F, 0.0F, 0.45F);
                limb(r, off, c, s, -3.0F, 0.0F, -0.45F);
                legs(r, mainLeg, offLeg, c, s, 0.25F, -0.3F, 0.08F);
                r.add(HEAD, X, -0.1F * c);
                tremble(r, d, b, main, 0.04F);
                tremble(r, d, b, off, -0.04F);
                limb(r, main, hi, s, -0.95F, -0.554F, 0.0F);
                limb(r, off, hi, s, -0.95F, 0.554F, 0.0F);
                legs(r, mainLeg, offLeg, hi, s, 0.42F, -0.5F, 0.08F);
                limb(r, main, sp, s, -0.6F, -0.812F, 0.0F);
                limb(r, off, sp, s, -0.6F, 0.812F, 0.0F);
                legs(r, mainLeg, offLeg, sp, s, 0.5F, -0.5F, 0.1F);
                r.add(HEAD, X, 0.3F * sp);
                // held up, its head tipped back behind it; brought down head first and down the middle between the
                // fists (the wrist turns it in from the closing arms), its bit leading
                k = Mth.lerp(c, k, 0.09F);
                k = Mth.lerp(hi, k, 0.715F);
                k = Mth.lerp(sp, k, 0.94F);
                wrist = keyed(c, hi, sp, -0.391F, -1.057F, -1.212F);
                roll = keyed(c, hi, sp, ROLL_HEAVE_DRAWN, ROLL_HEAVE, ROLL_HEAVE_SPENT);
            }
            case GUARD -> {
                // as a player's guard sits: the arm up and in across the body, the fist rolled so the blade leans past
                // the other shoulder
                float g = c, f = d.guardFlick;
                limb(r, main, g, s, -1.3F, -0.7F, 0.6F);
                limb(r, off, g, s, -0.45F, 0.2F, -0.15F);
                legs(r, mainLeg, offLeg, g, s, -0.2F, 0.2F, 0.0F);
                // a blow on it knocks the blade down and in; a parry flicks it up and out (as a player's)
                r.add(main, X, -0.55F * f * g);
                r.add(main, Y, 0.45F * f * g * s);
                k = Mth.lerp(g, k, 0.0F);
            }
            default -> {}
        }
        m.gripK = k;
        m.wristAim = s * wrist;
        m.rollAim = s * roll;
    }

    /**
     * Each move's blade roll about its own length (radians, a right-handed mob's; Taran 2026-12-02, "the blade angled in
     * the direction of the swing"): worked out in the held-item model (the rig's held_sword_pose.py, through each move's
     * draw and blow, the springs' targets) so that the flat of the blade is square to where the blade is going and its
     * edge leads, an axe's bit. Nearly constant through each cut; a cut's blade is rolled only {@link #DRAWN_ROLL} of the
     * way while it is drawn back, so from in front its flat still shows, the tell, and the rest as it cuts.
     */
    static final float ROLL_SLASH = 72.5F * Mth.DEG_TO_RAD, ROLL_BACKHAND = -81.5F * Mth.DEG_TO_RAD, DRAWN_ROLL = 0.55F;
    static final float ROLL_HACK_DRAWN = 19.0F * Mth.DEG_TO_RAD, ROLL_HACK = 28.0F * Mth.DEG_TO_RAD;
    static final float ROLL_HEAVE_DRAWN = -33.0F * Mth.DEG_TO_RAD, ROLL_HEAVE = -48.0F * Mth.DEG_TO_RAD, ROLL_HEAVE_SPENT = -46.0F * Mth.DEG_TO_RAD;

    /** Nothing at rest, then {@code drawn} as it is drawn, {@code hit} with the blow, {@code spent} after a miss. */
    private static float keyed(float c, float hi, float sp, float drawn, float hit, float spent) {
        float v = drawn * c;
        v = Mth.lerp(hi, v, hit);
        return Mth.lerp(sp, v, spent);
    }

    /**
     * An axe heaved in both hands: the other arm drawn as the blade arm's mirror, once the springs have swung them, so
     * both fists stay on the haft from the draw to the end of the heave; let go as it comes back.
     */
    private static void bothHands(Rig r, Drive d, Beat b) {
        if (b.move != FoeMove.HEAVE || d.armed != AXE || !armedKind(d.kind)) return;
        float w = b.busy();
        int main = d.leftHanded ? L_ARM : R_ARM, off = d.leftHanded ? R_ARM : L_ARM;
        if (w <= 0.0F || r.p[main] == null || r.p[off] == null || !r.live[main] || !r.live[off]) return;
        r.set(off, X, Mth.lerp(w, r.get(off, X), r.get(main, X)));
        r.set(off, Y, Mth.lerp(w, r.get(off, Y), -r.get(main, Y)));
        r.set(off, Z, Mth.lerp(w, r.get(off, Z), -r.get(main, Z)));
    }

    /** Its blade's wrist and roll ride their springs to where its move aims them (once a frame; snapped for a picture). */
    private static void stepGrip(FoeMotion m) {
        if (m.partsSnap) {
            m.wrist.snap(m.wristAim);
            m.bladeRoll.snap(m.rollAim);
        } else if (m.partsStep) {
            m.wrist.step(m.wristAim, m.partsDt, 1.3F, 0.8F);
            m.bladeRoll.step(m.rollAim, m.partsDt, 1.3F, 0.8F);
        }
    }

    /** Slot {@code s} (a right-handed mob's arm; mirrored for a left-handed one by {@code side}) {@code w} of the way to a pose. */
    private static void limb(Rig r, int slot, float w, float side, float x, float y, float z) {
        if (w <= 0.0F) return;
        r.rot(slot, w, x, y * side, z * side);
    }

    /** Both legs {@code w} of the way to a stride: the blade side's turned {@code main}, the other's {@code other}, both spread {@code out}. */
    private static void legs(Rig r, int mainLeg, int offLeg, float w, float side, float main, float other, float out) {
        if (w <= 0.0F) return;
        r.toward(mainLeg, X, w, main);
        r.toward(offLeg, X, w, other);
        if (out != 0.0F) {
            r.toward(mainLeg, Z, w, out * side);
            r.toward(offLeg, Z, w, -out * side);
        }
    }

    /** A strong attack's draw trembles, more as it comes. */
    private static void tremble(Rig r, Drive d, Beat b, int slot, float amount) {
        if (b.phase != FoeMove.Phase.WINDUP || b.t <= 0.35F) return;
        float k = b.cock * ease((b.t - 0.35F) / 0.4F);
        r.add(slot, X, Mth.sin(d.now * 2.7F) * amount * k);
        r.add(slot, Z, Mth.sin(d.now * 3.4F + 0.7F) * amount * 0.6F * k);
    }

    /**
     * How {@code e}'s blade is turned in the fist of {@code arm}, raised {@code armX} (into {@code out}, radians, as
     * BladeGrip turns it): its wrist, its turn about the arm's own side axis (as a player's swing turns theirs) and its
     * roll about its own length, as its stance and its move last set them. Nothing for anything but an armed mob's blade
     * hand.
     */
    public static void grip(LivingEntity e, HumanoidArm arm, float armX, float[] out) {
        out[0] = out[1] = out[2] = 0.0F;
        if (!on() || arm != e.getMainArm()) return;
        FoeMotion m = MOTIONS.get(e);
        if (m == null || m.d.armed == 0) return;
        grip(m, armX, out);
    }

    /** The same from its body as last posed (the tests' pictures draw it so). */
    static void grip(FoeMotion m, float armX, float[] out) {
        out[0] = m.wrist.x;
        out[1] = m.gripK * armX + m.gripAdd;
        out[2] = m.bladeRoll.x;
    }

    // ------------------------------------------------------------------------------------------------ illagers and witches

    /**
     * A vindicator's chop (its axe raised over its head as it rears and turns its axe side back, then down as it
     * steps in and turns through), and a pillager settling its crossbow on its quarry before the bolt.
     */
    private static void illager(IllagerModel<?> il, FoeMotion m, Drive d, Beat b) {
        ModelPart root = il.root();
        ModelPart head = il.getHead();
        ModelPart ra = child(root, "right_arm"), la = child(root, "left_arm"), rl = child(root, "right_leg"), ll = child(root, "left_leg");
        ModelPart body = child(root, "body"), arms = child(root, "arms");
        if (ra == null || la == null || rl == null || ll == null) return;
        Rig r = RIG;
        r.clear();
        head.zRot = 0.0F;
        // (vanilla never moves its parts' heights)
        for (ModelPart q : new ModelPart[]{head, body, arms, ra, la, rl, ll}) if (q != null) q.y = q.getInitialPose().y;
        r.put(HEAD, head);
        r.put(R_ARM, ra);
        r.put(L_ARM, la);
        r.put(R_LEG, rl);
        r.put(L_LEG, ll);
        r.begin();
        float s = d.leftHanded ? -1.0F : 1.0F, c = b.cock, hi = b.hit, sp = b.spent;
        int main = d.leftHanded ? L_ARM : R_ARM, off = d.leftHanded ? R_ARM : L_ARM;
        int mainLeg = d.leftHanded ? L_LEG : R_LEG, offLeg = d.leftHanded ? R_LEG : L_LEG;
        if (b.move == FoeMove.CHOP) {
            // the axe up over its head and a little out (a raised arm rolls out the other way from a hanging one)
            r.rot(main, c, -3.1F, 0.0F, -0.12F * s);
            r.rot(off, c, -0.95F, 0.0F, -0.2F * s);
            r.rot(mainLeg, c, 0.25F, 0.0F, 0.03F * s);
            r.rot(offLeg, c, -0.2F, 0.0F, -0.03F * s);
            r.rot(main, hi, -1.2F, 0.15F * s, 0.05F * s);
            r.rot(off, hi, 0.2F, 0.0F, -0.1F * s);
            r.rot(offLeg, hi, -0.45F, 0.0F, -0.02F * s);
            r.rot(mainLeg, hi, 0.35F, 0.0F, 0.02F * s);
            r.rot(main, sp, -0.7F, 0.2F * s, 0.05F * s);
            r.rot(off, sp, 0.25F, 0.0F, -0.1F * s);
        } else if (b.move == FoeMove.BOLT) {
            r.add(HEAD, X, 0.06F * c);
        }
        armed(r, m, d, b);
        upright(r, m, d, b, 1.0F);
        Springs sp2 = SPRINGS;
        float reel = d.reel;
        sp2.set(HEAD, Mth.lerp(reel, 0.95F, 0.5F), Mth.lerp(reel, 0.6F, 0.3F))
                .set(R_ARM, Mth.lerp(reel, 1.15F, 0.55F), Mth.lerp(reel, 0.5F, 0.28F))
                .set(L_ARM, Mth.lerp(reel, 1.05F, 0.55F), Mth.lerp(reel, 0.5F, 0.28F))
                .set(R_LEG, 1.9F, 0.85F)
                .set(L_LEG, 1.9F, 0.85F);
        smooth(r, m, sp2);
        bothHands(r, d, b);
        stepGrip(m);
        float drop = drop(r, m, d, R_LEG, L_LEG);
        unbend(r, m, R_LEG, L_LEG);
        if (drop != 0.0F) for (ModelPart q : new ModelPart[]{head, body, arms, ra, la, rl, ll}) if (q != null) q.y += drop;
    }

    /**
     * A witch's throw: its arms (vanilla's crossed pair) raised and drawn back over its shoulder as it turns, then flung
     * forward as it turns back. The arms keep no pose of their own in vanilla, so theirs is put back first each draw.
     */
    private static void witch(ModelPart root, FoeMotion m, Drive d, Beat b) {
        ModelPart arms = child(root, "arms"), head = child(root, "head"), body = child(root, "body");
        ModelPart rl = child(root, "right_leg"), ll = child(root, "left_leg");
        if (arms == null || head == null || rl == null || ll == null) return;
        Rig r = RIG;
        r.clear();
        arms.resetPose();
        rl.zRot = 0.0F;
        ll.zRot = 0.0F;
        for (ModelPart q : new ModelPart[]{head, body, rl, ll}) if (q != null) q.y = q.getInitialPose().y;
        r.put(HEAD, head);
        r.put(ARMS, arms);
        r.put(R_LEG, rl);
        r.put(L_LEG, ll);
        r.begin();
        if (b.move == FoeMove.THROW) {
            float c = b.cock;
            r.rot(ARMS, c, -2.3F, 0.5F, -0.2F);
            r.toward(ARMS, H, c, 1.0F);
            r.rot(ARMS, b.hit, -0.6F, -0.35F, 0.1F);
            r.toward(ARMS, H, b.hit, 3.0F);
        }
        upright(r, m, d, b, 1.0F);
        if (d.reel > 0.0F) r.toward(ARMS, X, d.reel, -0.35F);
        float reel = d.reel;
        Springs sp = SPRINGS;
        sp.set(HEAD, Mth.lerp(reel, 0.95F, 0.5F), Mth.lerp(reel, 0.6F, 0.3F))
                .set(ARMS, 1.1F, 0.5F)
                .set(R_LEG, 1.9F, 0.85F)
                .set(L_LEG, 1.9F, 0.85F);
        smooth(r, m, sp);
        float drop = drop(r, m, d, R_LEG, L_LEG);
        unbend(r, m, R_LEG, L_LEG);
        if (drop != 0.0F) for (ModelPart q : new ModelPart[]{head, body, arms, rl, ll}) if (q != null) q.y += drop;
    }

    // ------------------------------------------------------------------------------------------------ spiders and creepers

    /**
     * A spider: crouched to pounce, its front legs up and trembling and its hind legs gathered to push; in the air, front
     * legs reaching and hind legs trailing; sprawled after a miss. Its bite: front raised and legs up, then down on its
     * quarry. Dropping from above, it peers over the edge, legs gathered under it. Its legs keep their feet as its body
     * tips above them.
     */
    private static void spider(ModelPart root, FoeMotion m, Drive d, Beat b) {
        ModelPart head = child(root, "head");
        String[] names = {"right_front_leg", "left_front_leg", "right_middle_front_leg", "left_middle_front_leg",
                "right_middle_hind_leg", "left_middle_hind_leg", "right_hind_leg", "left_hind_leg"};
        Rig r = RIG;
        r.clear();
        if (head == null) return;
        head.zRot = 0.0F;
        r.put(HEAD, head);
        for (int i = 0; i < 8; i++) {
            ModelPart leg = child(root, names[i]);
            if (leg == null) return;
            leg.xRot = 0.0F;
            r.put(LEG0 + i, leg);
        }
        ModelPart abdomen = child(root, "body1");
        r.begin();
        int rf = LEG0, lf = LEG0 + 1, rmf = LEG0 + 2, lmf = LEG0 + 3, rmh = LEG0 + 4, lmh = LEG0 + 5, rh = LEG0 + 6, lh = LEG0 + 7;
        float c = b.cock;
        switch (b.move) {
            case POUNCE -> {
                legs(r, rf, lf, c, 0.25F, -1.05F);
                legs(r, rmf, lmf, c, -0.35F, -0.45F);
                legs(r, rmh, lmh, c, -0.5F, 0.45F);
                legs(r, rh, lh, c, -0.55F, 0.95F);
                r.add(HEAD, X, -0.35F * c);
                if (b.phase == FoeMove.Phase.WINDUP && b.t > 0.4F) {
                    float tremor = Mth.sin(d.now * 2.4F) * 0.07F * c;
                    r.add(rf, Z, tremor);
                    r.add(lf, Z, -tremor);
                }
                flight(r, b.hit);
                sprawl(r, b.spent);
            }
            case DROP -> {
                legs(r, rf, lf, c, -1.0F, -0.9F);
                legs(r, rmf, lmf, c, -0.9F, -0.4F);
                legs(r, rmh, lmh, c, -0.9F, 0.4F);
                legs(r, rh, lh, c, -0.9F, 0.8F);
                r.add(HEAD, X, 0.35F * c);
                flight(r, b.hit);
                sprawl(r, b.spent);
            }
            case BITE -> {
                legs(r, rf, lf, c, 0.15F, -1.0F);
                r.add(HEAD, X, -0.45F * c);
                legs(r, rf, lf, b.hit, -1.0F, -1.15F);
                r.add(HEAD, X, 0.4F * b.hit);
                legs(r, rf, lf, b.spent, -0.9F, -1.0F);
            }
            default -> {}
        }
        // a blow snatches its legs in under it; reeling they sag
        droop(r, 0.25F * d.hurt + 0.35F * d.reel);
        if (d.hurt > 0.0F) r.add(HEAD, X, -0.2F * d.hurt);
        if (d.reel > 0.0F) r.toward(HEAD, X, d.reel, 0.4F);
        Springs sp = SPRINGS;
        sp.set(HEAD, 1.2F, 0.6F);
        for (int i = 0; i < 8; i++) sp.set(LEG0 + i, i < 2 ? 1.4F : 1.6F, i < 2 ? 0.5F : 0.65F);
        smooth(r, m, sp);
        int[] all = new int[8];
        for (int i = 0; i < 8; i++) all[i] = LEG0 + i;
        unbend(r, m, all);
        if (abdomen != null) {
            // its abdomen swells and settles with its breath
            float br = 1.0F + 0.03F * breath(d, m.traits) * idle(d, b);
            abdomen.xScale = br;
            abdomen.yScale = br;
            abdomen.zScale = br;
        }
    }

    /**
     * A pair of spider legs {@code w} of the way to a droop of {@code z} (the right leg's; above 0 raises its tip) and a
     * swing of {@code y} (the right leg's; below 0 forward), the left leg mirrored.
     */
    private static void legs(Rig r, int right, int left, float w, float z, float y) {
        if (w <= 0.0F) return;
        r.toward(right, Z, w, z);
        r.toward(right, Y, w, y);
        r.toward(left, Z, w, -z);
        r.toward(left, Y, w, -y);
    }

    /** In the air: front legs reaching forward, the rest swept back. */
    private static void flight(Rig r, float w) {
        legs(r, LEG0, LEG0 + 1, w, -0.05F, -1.35F);
        legs(r, LEG0 + 2, LEG0 + 3, w, -0.3F, -0.75F);
        legs(r, LEG0 + 4, LEG0 + 5, w, -0.35F, 0.55F);
        legs(r, LEG0 + 6, LEG0 + 7, w, -0.3F, 1.25F);
    }

    /** Flat on the ground after a miss, every leg splayed. */
    private static void sprawl(Rig r, float w) {
        if (w <= 0.0F) return;
        for (int i = 0; i < 8; i++) r.toward(LEG0 + i, Z, w, i % 2 == 0 ? -0.2F : 0.2F);
    }

    /** Every leg's tip pulled down by {@code d} (radians). */
    private static void droop(Rig r, float d) {
        if (d == 0.0F) return;
        for (int i = 0; i < 8; i++) r.add(LEG0 + i, Z, i % 2 == 0 ? -d : d);
    }

    /** How far a swelling creeper's legs splay (radians, front legs forward and hind legs back). */
    private static final float CREEPER_SPLAY = 0.75F;

    /**
     * A creeper as it swells: its legs splay out front and back as it crouches (let down onto them, so its feet stay on
     * the ground), its head dips and twitches, its body hunched and shuddering above.
     */
    private static void creeper(ModelPart root, FoeMotion m, Drive d, Beat b) {
        ModelPart head = child(root, "head"), body = child(root, "body");
        ModelPart rf = child(root, "right_front_leg"), lf = child(root, "left_front_leg");
        ModelPart rh = child(root, "right_hind_leg"), lh = child(root, "left_hind_leg");
        if (head == null || rf == null || lf == null || rh == null || lh == null) return;
        Rig r = RIG;
        r.clear();
        head.zRot = 0.0F;
        for (ModelPart q : new ModelPart[]{head, body, rf, lf, rh, lh}) {
            if (q == null) continue;
            q.y = q.getInitialPose().y;
            if (q != head && q != body) {
                q.yRot = 0.0F;
                q.zRot = 0.0F;
            }
        }
        r.put(HEAD, head);
        r.put(LEG0, rf);
        r.put(LEG0 + 1, lf);
        r.put(LEG0 + 2, rh);
        r.put(LEG0 + 3, lh);
        r.begin();
        float s = ease(d.swell) * d.windup;
        if (s > 0.0F) {
            r.toward(LEG0, X, s, -CREEPER_SPLAY);
            r.toward(LEG0 + 1, X, s, -CREEPER_SPLAY);
            r.toward(LEG0 + 2, X, s, CREEPER_SPLAY);
            r.toward(LEG0 + 3, X, s, CREEPER_SPLAY);
            r.add(HEAD, X, 0.28F * s);
            r.add(HEAD, Y, Mth.sin(d.now * 1.9F) * 0.06F * s);
        }
        r.add(HEAD, X, m.headKickX.x);
        if (d.reel > 0.0F) r.toward(HEAD, X, d.reel, 0.5F);
        // its head kept on what it looks at as its body tips under it
        r.add(HEAD, X, -0.6F * m.lean.x * Mth.DEG_TO_RAD);
        Springs sp = SPRINGS;
        sp.set(HEAD, 1.1F, 0.55F);
        for (int i = 0; i < 4; i++) sp.set(LEG0 + i, 1.9F, 0.85F);
        smooth(r, m, sp);
        float drop = drop(r, m, d, LEG0, LEG0 + 1, LEG0 + 2, LEG0 + 3);
        unbend(r, m, LEG0, LEG0 + 1, LEG0 + 2, LEG0 + 3);
        if (drop != 0.0F) for (ModelPart q : new ModelPart[]{head, body, rf, lf, rh, lh}) if (q != null) q.y += drop;
    }

    // ------------------------------------------------------------------------------------------------ smoothing, bending, planting

    /** Turns the jump a part may make in a frame without counting as a jump of vanilla's own (radians; pixels for height). */
    private static float jump(int ch, float dt) { return ch == H ? 3.0F + 2.0F * dt : 0.45F + 1.0F * dt; }

    /**
     * Each part's channel rides its spring to where it was aimed. Where the aim follows vanilla's own motion (its walk)
     * the spring is carried along with it, so a walk is drawn as vanilla has it and only what was added lags; a jump of
     * vanilla's (an arm snapped up to a bow) is not carried, so the spring eases over it.
     */
    private static void smooth(Rig r, FoeMotion m, Springs sp) {
        for (int s = 0; s < SLOTS; s++) {
            if (r.p[s] == null) continue;
            if (!r.live[s]) {
                // a hidden part (an illager's arms while crossed) starts afresh when it is shown again
                for (int ch = 0; ch < CH; ch++) m.seen[s * CH + ch] = false;
                continue;
            }
            for (int ch = 0; ch < CH; ch++) {
                int i = s * CH + ch;
                float aim = r.get(s, ch), van = r.vanilla[i];
                FoeSpring f = m.part[i];
                if (m.partsSnap || !m.seen[i] || !f.set()) {
                    f.snap(aim);
                    m.lastVanilla[i] = van;
                } else if (m.partsStep) {
                    float dv = van - m.lastVanilla[i];
                    if (Math.abs(dv) < jump(ch, m.partsDt)) f.x += r.follow[i] * dv;
                    m.lastVanilla[i] = van;
                    f.step(aim, m.partsDt, sp.w[s], sp.z[s]);
                }
                m.seen[i] = true;
                r.set(s, ch, f.x);
            }
        }
    }

    /** The legs turned back against the bend drawn at the hips (see {@link #bodyFrame}), so they stand where they stood. */
    private static void unbend(Rig r, FoeMotion m, int... legs) {
        float lean = m.lean.x * Mth.DEG_TO_RAD, twist = m.twist.x * Mth.DEG_TO_RAD, roll = m.roll.x * Mth.DEG_TO_RAD;
        if (lean == 0.0F && twist == 0.0F && roll == 0.0F) return;
        FoeBend.unbend(lean, twist, roll, UNBEND);
        for (int s : legs) if (r.p[s] != null && r.live[s]) FoeBend.turn(r.p[s], UNBEND);
    }

    /**
     * How far to let the body down (model pixels) so its lowest foot is on the ground: legs without knees lift their
     * feet as they swing, so between strides the body sinks onto them (the fall of a walk); in the air, in water or
     * riding it hangs free. Measured from the legs as they stand in the world, before they are turned back against the
     * bend at the hips, to the lowest corner of each foot (a foot swung out rests on its toe or its heel).
     */
    private static float drop(Rig r, FoeMotion m, Drive d, int... legs) {
        float foot = 0.0F;
        boolean any = false;
        for (int s : legs) {
            if (r.p[s] == null) continue;
            foot = Math.max(foot, FoeBend.reach(r.p[s], d.legPx, d.footPx));
            any = true;
        }
        float drop = any ? Mth.clamp(d.legPx - foot, 0.0F, d.legPx * 0.25F) * m.ground.x : 0.0F;
        if (m.partsStep) m.drop = drop;
        return drop;
    }

    /** Forgets every mob's body (a world left). */
    static void clear() { MOTIONS.clear(); }
}
