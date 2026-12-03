package com.explorationremix.client.player;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.combat.SwingPoses;
import com.explorationremix.client.combat.SwingStance;
import com.explorationremix.client.foes.FoeBend;
import com.explorationremix.client.foes.FoeSpring;
import com.explorationremix.client.ragdoll.PlayerBodies;
import com.explorationremix.client.ragdoll.Ragdolls;
import com.explorationremix.config.ERClientConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Players as they are seen in third person (2026-12-03, Taran: "better third person animations"): yourself in F5 and
 * everyone else, never your own first-person view. On top of vanilla's walk, as the armed mobs move ({@code
 * client.foes.FoePoses}): the body bends at its hips while its feet stay where they stand, every part rides a damped
 * spring ({@link FoeSpring}) toward where its move aims it, so it carries on a little past and settles, and nothing
 * snaps.
 * <ul>
 * <li>Walking it leans into its way (more at a sprint, back a little backing up) and into its turns, its weight rolls
 * onto the leg it stands on and its shoulders swing against its steps; its arms swing a beat behind vanilla's.</li>
 * <li>On a ladder or vines it climbs hand over hand, each hand reaching up in turn and its legs stepping against them,
 * all kept to its height, so its hands hold still when it does.</li>
 * <li>Eating brings the food to its mouth and takes bites (one each four ticks, as vanilla's crunch); drinking tips the
 * bottle up and its head back as it empties.</li>
 * <li>Landing from a drop it crouches (deeper the longer the drop) and rises; a step or a hop doesn't.</li>
 * <li>In a fall its arms go out for balance; a long one has them waving and its legs pedalling.</li>
 * <li>Standing still it breathes and shifts its weight from foot to foot now and then, its free leg easing out.</li>
 * <li>A blow jolts it away from where the blow came from.</li>
 * </ul>
 * A timed swing or a sword's guard keeps its own poses ({@link SwingPoses}); vanilla's other arm poses (a bow drawn, a
 * shield up) keep theirs, and riding, swimming, gliding and sleeping are vanilla's. The client's config ({@code
 * players} in its file) turns each move off or scales them all. The layers that copy the body (armour, held items, the
 * cape, which hangs from the bent body) follow it.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class PlayerMotion {
    private PlayerMotion() {}

    /** A player's hips above their feet (blocks): the model's 12 pixels at the player renderer's 15/16. */
    static final float HIP = 12.0F / 16.0F * 0.9375F;
    /** A walk's speed (blocks a tick): a walk leans in this much, a sprint more. */
    static final float WALK_SPEED = 0.216F;
    /**
     * A landing crouch at its deepest (1, as deep as vanilla's sneak): bent this far at the hips (degrees), let down
     * this far (blocks; vanilla's sneak sinks the feet as much, its legs having no knees) and its hips back over its
     * feet this far.
     */
    static final float LAND_LEAN = 28.0F, LAND_SINK = 0.13F, LAND_BACK = 0.1F;

    /** What a player is using: nothing this moves, food or a drink. */
    static final int NONE = 0, EAT = 1, DRINK = 2;

    private static final Map<Player, Motion> MOTIONS = new WeakHashMap<>();
    /** Frames drawn: a body's springs are stepped at the first draw of each (the inventory's picture of you is a second one). */
    private static int frame;

    /** The frame being drawn (a count). */
    public static int frame() { return frame; }

    // ------------------------------------------------------------------------------------------------ what it is doing

    /** What a player's body is doing this frame, read from the game (or made up, in the tests). */
    static final class Drive {
        /** This game's time (ticks), and whether every spring is put where it is aimed (a picture). */
        float now;
        boolean held;
        /** Vanilla's walk (0 to 1) and its stride; its speed along its facing (blocks a tick, below 0 backing up); its turn (degrees a tick, to its right). */
        float walk, pos, fwd, turn;
        boolean sprint, crouch, ground = true, water;
        /** Climbing a ladder or vines (off the ground), and its height (blocks: its hands keep to it). */
        boolean climb;
        float climbY;
        /** In the air (a tick or more), how far below the top of its jump or drop (blocks), and on its way down. */
        boolean air, falling;
        float fallen;
        /** What it is using ({@link #NONE}, {@link #EAT} or {@link #DRINK}), how long so far and in all (ticks), and in its right hand. */
        int use;
        float useTicks, useLen = 32.0F;
        boolean useRight = true;
        /** A timed swing or a sword's guard poses its arms and body (SwingPoses). */
        boolean busy;
        /**
         * A swing's or a blow's pose (SwingStance's channels and how much of each group shows, SwingPoses), whether one
         * shows and is a jump attack's, how far the other hand is on an axe's handle, and the hand it swings with (1 the
         * right, -1 the left).
         */
        final float[] sw = new float[SwingStance.N], swW = new float[5];
        boolean swing, swingJump;
        float swBoth, side = 1.0F;
        /** How long it has stood still (ticks). */
        float still;
        /** When it last landed from a drop (ticks) and how deep that crouch goes (0 to 1 of vanilla's sneak, its size taken in). */
        float landAt = -1000.0F, landDepth;
        /** A number of its own (from its id): its own breath and shifts of weight. */
        long seed;
        /** Which moves are on, and how big they all are (the client's config). */
        boolean climbOn = true, eatOn = true, airOn = true, idleOn = true;
        float scale = 1.0F;
    }

    /** A player's springs and what the game's ticks keep of them. */
    static final class Motion {
        final Drive d = new Drive();
        /** The bend at its hips (degrees): forward, turned to its right, rolled to its left. */
        final FoeSpring lean = new FoeSpring(), twist = new FoeSpring(), roll = new FoeSpring();
        /** How much (0 to 1) it is climbing, has its arms out in the air, flails, eats or drinks, stands idle, and stands on its feet. */
        final FoeSpring climb = new FoeSpring(), air = new FoeSpring(), flail = new FoeSpring(), eat = new FoeSpring(),
                idle = new FoeSpring(), feet = new FoeSpring();
        /** A blow's jolt through its head (radians: a nod, a tilt) and its arms. */
        final FoeSpring headX = new FoeSpring(), headZ = new FoeSpring(), armKick = new FoeSpring();
        /** A swing letting it down, its knees giving (blocks). */
        final FoeSpring sink = new FoeSpring();
        /** How far its body is let down onto its lowest foot as its legs step apart in a swing (model pixels, last frame's). */
        float drop;
        /** Its arms' walk swing, a beat behind vanilla's (radians). */
        final FoeSpring armR = new FoeSpring(), armL = new FoeSpring();
        float coreAt = Float.NaN, partsAt = Float.NaN;
        int coreFrame = Integer.MIN_VALUE;
        /** This frame's landing crouch (0 to 1). */
        float crouch;
        /** What it ate or drank last, so the arm comes back down from it: which, how far in and how long, which hand. */
        int lastUse;
        float lastUseTicks, lastUseLen = 32.0F;
        boolean lastUseRight = true;

        // the game's ticks (not in the tests)
        boolean fresh = true, airborne, falling, climbing;
        double lastY, peak;
        int airTicks, lastHurt, stillTicks;
        float fwd, turn;
    }

    // ------------------------------------------------------------------------------------------------ the game's side

    private static ERClientConfig cfg() { return ERClientConfig.INSTANCE; }

    private static boolean flag(ForgeConfigSpec.BooleanValue v) {
        try {
            return v.get();
        } catch (IllegalStateException | NullPointerException notLoaded) {
            return true;
        }
    }

    static boolean on() { return flag(cfg().playerMotion); }

    private static float scale() {
        try {
            return (float) (double) cfg().playerMotionScale.get();
        } catch (IllegalStateException | NullPointerException notLoaded) {
            return 1.0F;
        }
    }

    private static ERClientConfig.Landing landing() {
        try {
            return cfg().landingMotion.get();
        } catch (IllegalStateException | NullPointerException notLoaded) {
            return ERClientConfig.Landing.SCALED;
        }
    }

    /** Whether player {@code p} is drawn as vanilla has them now (or isn't a living player at all). */
    static boolean skip(Player p) {
        return !p.isAlive() || p.isSleeping() || p.isPassenger() || p.isFallFlying() || p.isVisuallySwimming() || p.isAutoSpinAttack()
                || p.isSpectator() || PlayerBodies.isPuppet(p) || Ragdolls.isCorpse(p);
    }

    private static Motion motion(Player p) {
        Motion m = MOTIONS.get(p);
        if (m == null) {
            m = new Motion();
            m.d.seed = p.getUUID().getLeastSignificantBits() ^ p.getUUID().getMostSignificantBits() * 31L;
            MOTIONS.put(p, m);
        }
        return m;
    }

    @SubscribeEvent
    public static void renderTick(TickEvent.RenderTickEvent e) {
        if (e.phase == TickEvent.Phase.START) frame++;
    }

    /** What every player in this game does each tick: in the air or landing, climbing, standing still, hit. */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mc.isPaused() || !on()) return;
        for (AbstractClientPlayer p : level.players()) tick(p, motion(p));
    }

    private static void tick(Player p, Motion m) {
        double y = p.getY();
        if (m.fresh || Math.abs(y - m.lastY) > 8.0) {
            // new to this game, or moved far at once: nothing to land from
            m.fresh = false;
            m.lastY = m.peak = y;
            m.airborne = false;
            m.airTicks = 0;
            m.lastHurt = p.hurtTime;
        }
        double dy = y - m.lastY;
        // on the ground once its feet are there (another player's are a tick or two behind the word that they are)
        boolean planted = p.onGround() && (p.isLocalPlayer() || Math.abs(dy) < 0.02);
        boolean flying = p.getAbilities().flying;
        m.climbing = p.onClimbable() && !p.onGround() && !flying && !p.isSpectator();
        boolean held = planted || p.isPassenger() || p.isInWater() || p.isInLava() || m.climbing || flying || p.isFallFlying() || p.isSleeping()
                || p.isSpectator() || !p.isAlive();
        if (planted && m.airborne && p.isAlive() && !p.isInWater()) land(m, p, m.peak - y);
        if (held) {
            m.peak = y;
            m.airTicks = 0;
            m.airborne = false;
        } else {
            m.peak = Math.max(m.peak, y);
            m.airTicks++;
            m.airborne = true;
        }
        m.falling = m.airborne && dy < -0.05;
        m.lastY = y;
        // its speed along its facing and its turn, over a couple of ticks
        float yaw = p.yBodyRot * Mth.DEG_TO_RAD;
        float fwd = (float) (-(p.getX() - p.xo) * Mth.sin(yaw) + (p.getZ() - p.zo) * Mth.cos(yaw));
        m.fwd += (fwd - m.fwd) * 0.5F;
        m.turn += (Mth.wrapDegrees(p.yBodyRot - p.yBodyRotO) - m.turn) * 0.5F;
        m.stillTicks = p.onGround() && p.walkAnimation.speed() < 0.05F && !p.isCrouching() ? m.stillTicks + 1 : 0;
        if (p.hurtTime > m.lastHurt && p.isAlive() && flag(cfg().flinchMotion)) flinch(m, p);
        m.lastHurt = p.hurtTime;
    }

    /** Player {@code p} has landed {@code drop} blocks below the top of its jump or fall. */
    private static void land(Motion m, Player p, double drop) {
        ERClientConfig.Landing mode = landing();
        if (mode == ERClientConfig.Landing.NONE || p.isCrouching() || drop < PlayerMoves.LAND_MIN) return;
        // a slime block throws it back up: no crouch
        if (p.level().getBlockState(p.getOnPos()).is(Blocks.SLIME_BLOCK)) return;
        float depth = Math.min(1.0F, PlayerMoves.landing(drop, mode == ERClientConfig.Landing.SCALED) * scale());
        if (depth <= 0.0F) return;
        m.d.landAt = p.tickCount;
        m.d.landDepth = depth;
    }

    /** A blow has landed on player {@code p}: it jolts away from where the blow came from (a fall's is its landing's). */
    private static void flinch(Motion m, Player p) {
        DamageSource src = p.getLastDamageSource();
        if (src != null && src.is(DamageTypeTags.IS_FALL)) return;
        Vec3 at = src == null ? null : src.getSourcePosition();
        // no two blows quite alike
        float k = (0.85F + 0.3F * (float) ((m.d.seed * 31L + p.tickCount * 0x9E3779B9L >>> 40 & 0xFFFFFF) / (double) (1 << 24))) * scale();
        if (at != null) {
            float[] from = PlayerMoves.from(at.x - p.getX(), at.z - p.getZ(), p.yBodyRot);
            jolt(m, from[0], from[1], k);
        } else {
            // a hurt with nowhere it came from (burning, poison): a wince
            m.headX.kick(0.12F * k);
            m.armKick.kick(0.14F * k);
        }
    }

    /** A blow's jolt: from {@code front} along its front and {@code side} to its right (a unit), {@code k} hard. */
    static void jolt(Motion m, float front, float side, float k) {
        m.lean.kick(-front * 30.0F * k);
        m.roll.kick(side * 22.0F * k);
        m.twist.kick(Math.signum(front) * side * 16.0F * k);
        m.headX.kick(-front * 0.34F * k);
        m.headZ.kick(side * 0.24F * k);
        m.armKick.kick(0.36F * k);
    }

    /** What player {@code p} is doing this frame, into its drive. */
    private static void read(Player p, Motion m, float pt) {
        Drive d = m.d;
        ERClientConfig c = cfg();
        d.now = p.tickCount + pt;
        d.held = false;
        d.walk = Math.min(1.0F, p.walkAnimation.speed(pt));
        d.pos = p.walkAnimation.position(pt);
        d.fwd = m.fwd;
        d.turn = m.turn;
        d.sprint = p.isSprinting();
        d.crouch = p.isCrouching();
        d.water = p.isInWater();
        d.ground = p.onGround();
        d.climb = m.climbing;
        float y = (float) Mth.lerp(pt, p.yo, p.getY());
        d.climbY = y;
        d.air = m.airborne && m.airTicks >= 2;
        d.fallen = d.air ? (float) Math.max(0.0, m.peak - y) : 0.0F;
        d.falling = m.falling;
        d.use = NONE;
        if (p.isUsingItem()) {
            UseAnim a = p.getUseItem().getUseAnimation();
            d.use = a == UseAnim.EAT ? EAT : a == UseAnim.DRINK ? DRINK : NONE;
            if (d.use != NONE) {
                d.useLen = Math.max(1, p.getUseItem().getUseDuration());
                d.useTicks = Mth.clamp(d.useLen - p.getUseItemRemainingTicks() + pt, 0.0F, d.useLen);
                d.useRight = (p.getUsedItemHand() == InteractionHand.MAIN_HAND) == (p.getMainArm() == HumanoidArm.RIGHT);
            }
        }
        SwingPoses.Stance st = SwingPoses.stance(p, pt);
        d.swing = st.on;
        d.swingJump = st.jump;
        d.swBoth = st.both;
        System.arraycopy(st.v, 0, d.sw, 0, SwingStance.N);
        System.arraycopy(st.w, 0, d.swW, 0, 5);
        d.side = p.getMainArm() == HumanoidArm.RIGHT ? 1.0F : -1.0F;
        d.busy = SwingPoses.busy(p);
        d.still = m.stillTicks;
        d.climbOn = flag(c.climbMotion);
        d.eatOn = flag(c.eatMotion);
        d.airOn = flag(c.airMotion);
        d.idleOn = flag(c.idleMotion);
        d.scale = scale();
    }

    /** The whole body (after its turn to face its way, about its feet; its front is towards -z here): bent at its hips, let down to land. */
    public static void body(LivingEntity e, PoseStack ps, float pt) {
        if (!(e instanceof Player p) || !on() || skip(p)) return;
        Motion m = motion(p);
        if (m.coreFrame != frame) {
            m.coreFrame = frame;
            read(p, m, pt);
        }
        bodyFrame(m, ps);
    }

    /** Its parts, once vanilla has set them up for the draw (the layers that copy them, armour and held items, follow). */
    public static void parts(LivingEntity e, EntityModel<?> model, float pt) {
        if (!(e instanceof Player p) || !(model instanceof HumanoidModel<?> h)) return;
        // (its body is drawn first each frame, which reads what it is doing)
        Motion m = on() && !skip(p) ? MOTIONS.get(p) : null;
        if (m == null || m.coreFrame != frame) {
            // its moves are off, or it rides: a swing still shows, its arms and chest
            SwingPoses.alone(p, h, pt);
            return;
        }
        partsFrame(h, m);
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) MOTIONS.clear();
    }

    // ------------------------------------------------------------------------------------------------ the whole body

    /** How much it walks (0 to 1): its sways are full from a slow walk on. */
    static float gait(Drive d) { return PlayerMoves.ease(d.walk / 0.35F); }

    /** Whether it stands idle: on its feet, still a while, its hands and mouth free. */
    static boolean idle(Drive d) {
        return d.ground && !d.crouch && !d.water && !d.climb && !d.busy && d.use == NONE && d.walk < 0.05F && d.still > 30.0F;
    }

    /** This frame's landing crouch (0 to 1 of vanilla's sneak): none while it sneaks (vanilla's crouch is on). */
    static float crouch(Drive d) {
        if (d.landDepth <= 0.0F || d.crouch) return 0.0F;
        return d.landDepth * PlayerMoves.landEnv((d.now - d.landAt) / PlayerMoves.landTime(d.landDepth));
    }

    /** The whole body's springs stepped to now (once a frame), and the body drawn bent as they say. */
    static void bodyFrame(Motion m, PoseStack ps) {
        stepCore(m);
        Drive d = m.d;
        float k = crouch(d);
        // a jump attack lands into a crouch of its own
        if (d.swing && d.swingJump) k *= 1.0F - d.swW[SwingStance.G_CORE];
        m.crouch = k;
        float lean = m.lean.x + LAND_LEAN * k, twist = m.twist.x, roll = m.roll.x, sink = m.sink.x;
        if (k > 0.0F || sink != 0.0F) ps.translate(0.0F, -LAND_SINK * k - sink, LAND_BACK * k);
        if (lean != 0.0F || twist != 0.0F || roll != 0.0F) {
            // about its hips (let down onto its lowest foot as a swing steps its legs apart): its legs are turned back
            // against this (partsFrame), so its feet stay where they stand
            float hip = HIP - m.drop / 16.0F * 0.9375F;
            ps.translate(0.0F, hip, 0.0F);
            if (twist != 0.0F) ps.mulPose(Axis.YP.rotationDegrees(-twist));
            if (lean != 0.0F) ps.mulPose(Axis.XP.rotationDegrees(-lean));
            if (roll != 0.0F) ps.mulPose(Axis.ZP.rotationDegrees(roll));
            ps.translate(0.0F, -hip, 0.0F);
        }
    }

    /** The whole body's springs, a step to now: once a frame (snapped to their aim for a picture, or after a long gap). */
    static void stepCore(Motion m) {
        Drive d = m.d;
        float dt = Float.isNaN(m.coreAt) ? -1.0F : d.now - m.coreAt;
        boolean snap = d.held || dt < 0.0F || dt > 4.0F;
        if (!snap && dt == 0.0F) return;
        m.coreAt = d.now;
        float s = d.scale;
        // how far into each of its moves it is
        boolean inAir = d.airOn && d.air && !d.climb && !d.water;
        float climbAim = d.climbOn && d.climb ? 1.0F : 0.0F;
        float airAim = inAir ? PlayerMoves.arms(d.fallen) : 0.0F;
        float flailAim = inAir && d.falling ? PlayerMoves.flail(d.fallen) : 0.0F;
        float eatAim = d.eatOn && d.use != NONE ? 1.0F : 0.0F;
        float idleAim = d.idleOn && idle(d) ? 1.0F : 0.0F;
        boolean planted = d.ground && !d.climb && !d.water;
        if (snap) {
            m.climb.snap(climbAim);
            m.air.snap(airAim);
            m.flail.snap(flailAim);
            m.eat.snap(eatAim);
            m.idle.snap(idleAim);
        } else {
            m.climb.step(climbAim, dt, 0.9F, 1.0F);
            m.air.step(airAim, dt, 0.7F, 1.0F);
            m.flail.step(flailAim, dt, 0.5F, 1.0F);
            m.eat.step(eatAim, dt, 0.8F, 0.9F);
            m.idle.step(idleAim, dt, 0.15F, 1.0F);
        }
        // its feet are set down at once as it lands, and let go of over a few ticks as it leaves the ground
        if (planted || snap) m.feet.snap(planted ? 1.0F : 0.0F);
        else m.feet.step(0.0F, dt, 0.8F, 1.0F);

        // where the bend at its hips is aimed
        float lean = 0.0F, twist = 0.0F, roll = 0.0F;
        float c = m.climb.x;
        float g = gait(d) * (d.busy ? 0.35F : 1.0F) * (1.0F - c) * (d.crouch ? 0.5F : 1.0F);
        if (g > 0.0F) {
            // leaning into its way (more at a sprint, back a little backing up), rolling onto the leg it stands on, its
            // shoulders swinging against its steps
            float ph = d.pos * 0.6662F;
            float along = Mth.clamp(d.fwd / WALK_SPEED, -0.7F, 1.0F);
            lean += (2.5F * along + (d.sprint ? 4.5F : 0.0F)) * g;
            roll += 1.6F * Mth.sin(ph) * g;
            twist += -2.4F * Mth.cos(ph) * g;
        }
        // into its turns, as it walks more than standing
        roll += -Mth.clamp(d.turn * 0.3F, -5.0F, 5.0F) * (0.3F + 0.7F * g) * (1.0F - c);
        float i = m.idle.x;
        if (i > 0.001F) {
            // a breath, and its weight on one foot or the other (its hips turning a little with it)
            float sh = PlayerMoves.shift(d.now, d.seed);
            roll += 2.0F * sh * i;
            twist += 1.2F * sh * i;
            lean += 0.6F * PlayerMoves.breath(d.now, d.seed) * i;
        }
        if (c > 0.001F) {
            // in close to the ladder, swaying toward the hand that reaches
            lean += 5.0F * c;
            roll += -1.5F * PlayerMoves.climb(d.climbY) * c;
        }
        lean *= s;
        twist *= s;
        roll *= s;
        // a swing's or a blow's own bend at the hips (worked out scaled): the coil, the uncoil into the blow, the settle;
        // the springs a little quicker under it, so the hips lead the arm
        float sw = d.swing ? d.swW[SwingStance.G_CORE] : 0.0F, sink = 0.0F;
        if (sw > 0.0F) {
            lean += d.sw[SwingStance.LEAN] * sw;
            twist += d.sw[SwingStance.TWIST] * sw * d.side;
            roll += d.sw[SwingStance.TILT] * sw * d.side;
            sink = d.sw[SwingStance.SINK] * sw;
        }
        if (snap) {
            m.lean.snap(lean);
            m.twist.snap(twist);
            m.roll.snap(roll);
            m.sink.snap(sink);
            m.headX.snap(0.0F);
            m.headZ.snap(0.0F);
            m.armKick.snap(0.0F);
            return;
        }
        boolean quick = sw > 0.001F;
        m.lean.step(lean, dt, quick ? 2.1F : 1.5F, quick ? 0.62F : 0.7F);
        m.twist.step(twist, dt, quick ? 2.0F : 1.4F, quick ? 0.62F : 0.7F);
        m.roll.step(roll, dt, quick ? 2.0F : 1.4F, quick ? 0.62F : 0.65F);
        m.sink.step(sink, dt, 2.0F, 0.8F);
        m.headX.step(0.0F, dt, 1.1F, 0.45F);
        m.headZ.step(0.0F, dt, 1.1F, 0.45F);
        m.armKick.step(0.0F, dt, 1.0F, 0.4F);
    }

    // ------------------------------------------------------------------------------------------------ the parts

    private static final float[] UNBEND = new float[9];

    /** Whether vanilla poses an arm for its walk alone (nothing in it, or something just held), not a bow, a shield or the like. */
    private static boolean plain(HumanoidModel.ArmPose pose) {
        return pose == HumanoidModel.ArmPose.EMPTY || pose == HumanoidModel.ArmPose.ITEM;
    }

    /** The parts posed for this frame (their springs stepped once a frame), on top of vanilla's. */
    static void partsFrame(HumanoidModel<?> h, Motion m) {
        Drive d = m.d;
        float dt = Float.isNaN(m.partsAt) ? -1.0F : d.now - m.partsAt;
        boolean snap = d.held || dt < 0.0F || dt > 4.0F;
        boolean step = snap || dt > 0.0F;
        if (step) m.partsAt = d.now;
        float s = d.scale;
        // (vanilla never sets these: put back so nothing carries over)
        h.head.zRot = 0.0F;
        h.body.zRot = 0.0F;
        if (d.use != NONE) {
            m.lastUse = d.use;
            m.lastUseTicks = d.useTicks;
            m.lastUseLen = d.useLen;
            m.lastUseRight = d.useRight;
        }
        float e = m.eat.x;
        boolean eating = e > 0.001F && m.lastUse != NONE;
        boolean freeR = !d.busy && h.attackTime <= 0.0F && plain(h.rightArmPose) && !(eating && m.lastUseRight);
        boolean freeL = !d.busy && h.attackTime <= 0.0F && plain(h.leftArmPose) && !(eating && !m.lastUseRight);

        // the walk's swing a beat behind vanilla's, carried on a little past each turn
        lag(m.armR, h.rightArm, freeR, snap, step, dt);
        lag(m.armL, h.leftArm, freeL, snap, step, dt);

        float c = m.climb.x;
        if (c > 0.001F) climb(h, d, c, s, freeR, freeL);
        if (eating) eat(h, m, e, s);
        float a = m.air.x, f = m.flail.x;
        if (a > 0.001F || f > 0.001F) air(h, d, a * (1.0F - c), f * (1.0F - c), s, freeR, freeL);
        float k = m.crouch;
        if (k > 0.001F) {
            // arms out and forward to catch its balance
            if (freeR) {
                h.rightArm.zRot += 0.2F * k;
                h.rightArm.xRot -= 0.3F * k;
            }
            if (freeL) {
                h.leftArm.zRot -= 0.2F * k;
                h.leftArm.xRot -= 0.3F * k;
            }
        }
        float i = m.idle.x;
        if (i > 0.001F) {
            // the leg its weight is off eases out and forward
            float sh = PlayerMoves.shift(d.now, d.seed);
            float r = Math.max(0.0F, sh) * i * s, l = Math.max(0.0F, -sh) * i * s;
            h.rightLeg.zRot += 0.07F * r;
            h.rightLeg.xRot -= 0.06F * r;
            h.leftLeg.zRot -= 0.07F * l;
            h.leftLeg.xRot -= 0.06F * l;
        }
        // its head: jolted by a blow, and its eyes kept where it looks as its body bends under them (before a swing, whose
        // arms on an axe's handle keep out of the head where it is)
        float lean = (m.lean.x + LAND_LEAN * k) * Mth.DEG_TO_RAD, twist = m.twist.x * Mth.DEG_TO_RAD, roll = m.roll.x * Mth.DEG_TO_RAD;
        h.head.xRot += m.headX.x - 0.8F * lean;
        h.head.yRot -= 0.85F * twist;
        h.head.zRot += m.headZ.x - 0.5F * roll;
        // a swing or a blow: the chest, both arms, the legs stepping (standing; walking keeps its walk, and in the air
        // only a jump attack's legs ride), the head nodding into it, and its lowest foot kept on the ground
        float drop = 0.0F;
        if (d.swing) {
            boolean standing = d.ground && !d.climb && !d.water;
            float legs = standing ? (1.0F - gait(d)) * (d.crouch ? 0.5F : 1.0F) : d.swingJump && !d.climb && !d.water ? 1.0F : 0.0F;
            HumanoidModel.ArmPose off = d.side > 0.0F ? h.leftArmPose : h.rightArmPose;
            SwingPoses.pose(h, d.sw, d.swW, d.side, legs, plain(off) && !(eating && (m.lastUseRight == d.side < 0.0F)), true, d.swBoth);
            float lift = legs * m.feet.x;
            if (lift > 0.001F) {
                float foot = Math.max(FoeBend.reach(h.rightLeg, 12.0F, 2.0F), FoeBend.reach(h.leftLeg, 12.0F, 2.0F));
                drop = Mth.clamp(12.0F - foot, 0.0F, 3.0F) * lift;
            }
        }
        if (step) m.drop = drop;
        // a blow's jolt through its arms
        float kick = m.armKick.x;
        if (freeR) {
            h.rightArm.xRot -= kick;
            h.rightArm.zRot += 0.4F * kick;
        }
        if (freeL) {
            h.leftArm.xRot -= 0.8F * kick;
            h.leftArm.zRot -= 0.4F * kick;
        }

        // its legs turned back against the bend at its hips, so its feet stay where they stand (in the air they swing with it)
        float ft = m.feet.x;
        if (ft > 0.001F && (lean != 0.0F || twist != 0.0F || roll != 0.0F)) {
            FoeBend.unbend(lean * ft, twist * ft, roll * ft, UNBEND);
            FoeBend.turn(h.rightLeg, UNBEND);
            FoeBend.turn(h.leftLeg, UNBEND);
        }
        if (drop != 0.0F) {
            for (ModelPart q : new ModelPart[]{h.head, h.body, h.rightArm, h.leftArm, h.rightLeg, h.leftLeg}) q.y += drop;
        }

        h.hat.copyFrom(h.head);
        if (h instanceof PlayerModel<?> pm) {
            pm.leftSleeve.copyFrom(h.leftArm);
            pm.rightSleeve.copyFrom(h.rightArm);
            pm.leftPants.copyFrom(h.leftLeg);
            pm.rightPants.copyFrom(h.rightLeg);
            pm.jacket.copyFrom(h.body);
        }
    }

    /** An arm's walk swing through its spring (a free arm), or the spring kept on vanilla's (an arm posed otherwise). */
    private static void lag(FoeSpring sp, ModelPart arm, boolean free, boolean snap, boolean step, float dt) {
        if (!free || snap) {
            sp.snap(arm.xRot);
            return;
        }
        if (step) sp.step(arm.xRot, dt, 1.3F, 0.6F);
        arm.xRot = sp.x;
    }

    /** Part {@code p} {@code w} of the way from where it is to {@code x y z}. */
    private static void toward(ModelPart p, float w, float x, float y, float z) {
        p.xRot = Mth.lerp(w, p.xRot, x);
        p.yRot = Mth.lerp(w, p.yRot, y);
        p.zRot = Mth.lerp(w, p.zRot, z);
    }

    /**
     * Climbing ({@code c} of the way into it): both hands up on the rungs in front of its face, one reaching higher as
     * the other pulls, by its height so they hold still when it does; its legs stepping up against them.
     */
    static void climb(HumanoidModel<?> h, Drive d, float c, float s, boolean freeR, boolean freeL) {
        float sw = PlayerMoves.climb(d.climbY) * Math.min(1.0F, 0.4F + 0.6F * s);
        if (freeR) toward(h.rightArm, c, -2.5F - 0.32F * sw, -0.18F, 0.0F);
        if (freeL) toward(h.leftArm, c, -2.5F + 0.32F * sw, 0.18F, 0.0F);
        toward(h.rightLeg, c, -0.55F * (0.5F - 0.5F * sw), 0.0F, 0.02F);
        toward(h.leftLeg, c, -0.55F * (0.5F + 0.5F * sw), 0.0F, -0.02F);
    }

    /**
     * Eating or drinking ({@code e} of the way into it), with the hand it uses: food brought to its mouth (kept to where
     * its head looks) and bitten, a bite each four ticks once it is there, its head nodding into each; a drink tipped up
     * and its head back, more as it empties.
     */
    static void eat(HumanoidModel<?> h, Motion m, float e, float s) {
        boolean right = m.lastUseRight;
        ModelPart arm = right ? h.rightArm : h.leftArm;
        float side = right ? 1.0F : -1.0F;
        float yaw = Mth.clamp(h.head.yRot, -0.7F, 0.7F);
        if (m.lastUse == DRINK) {
            // (the bottle stands across the hand: raised to the mouth it tips toward it, more as the arm comes up)
            float p = PlayerMoves.ease(m.lastUseTicks / Math.max(1.0F, m.lastUseLen));
            float back = -0.2F - 0.4F * p;
            h.head.xRot = Mth.lerp(e, h.head.xRot, back);
            toward(arm, e, -1.9F - 0.3F * p, -0.5F * side + 0.6F * yaw, 0.0F);
        } else {
            float pitch = Mth.clamp(h.head.xRot, -0.6F, 0.8F);
            float b = PlayerMoves.bite(m.lastUseTicks) * Mth.clamp((m.lastUseTicks - 5.0F) / 3.0F, 0.0F, 1.0F) * Math.min(1.0F, s);
            toward(arm, e, -1.95F + 0.55F * pitch + 0.24F * b, -0.6F * side + 0.6F * yaw, 0.0F);
            h.head.xRot += 0.1F * b * e;
        }
    }

    /**
     * In the air ({@code a} of the way to its arms out, {@code f} to flailing): its arms out for balance, waving on a
     * long fall, its legs a little apart and pedalling.
     */
    static void air(HumanoidModel<?> h, Drive d, float a, float f, float s, boolean freeR, boolean freeL) {
        float out = (0.3F + 0.45F * f) * a * s, wave = f * s;
        float w = d.now * 0.5F;
        if (freeR) {
            h.rightArm.zRot += out + 0.25F * wave * (0.5F + 0.5F * Mth.sin(w * 1.3F + 1.0F));
            h.rightArm.xRot += -0.25F * a * s + 0.9F * wave * Mth.sin(w);
        }
        if (freeL) {
            h.leftArm.zRot -= out + 0.25F * wave * (0.5F + 0.5F * Mth.sin(w * 1.3F + 2.6F));
            h.leftArm.xRot += -0.25F * a * s + 0.9F * wave * Mth.sin(w + 2.4F);
        }
        h.rightLeg.zRot += 0.08F * a * s;
        h.leftLeg.zRot -= 0.08F * a * s;
        float pedal = 0.45F * wave * Mth.sin(w * 0.9F);
        h.rightLeg.xRot += pedal;
        h.leftLeg.xRot -= pedal;
    }
}
