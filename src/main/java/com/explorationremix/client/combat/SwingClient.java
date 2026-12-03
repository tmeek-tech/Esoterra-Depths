package com.explorationremix.client.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.combat.SwingAnim.Hand;
import com.explorationremix.client.rune.fx.RuneCamera;
import com.explorationremix.mixin.client.ItemInHandRendererAccessor;
import com.explorationremix.combat.swing.BladePlants;
import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.SwingMachine;
import com.explorationremix.combat.swing.SwingNet;
import com.explorationremix.combat.swing.WeaponProfile;
import com.explorationremix.combat.swing.Weapons;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.mixin.accessor.LivingEntityAccessor;
import com.explorationremix.registry.ERSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.entity.PartEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.LogicalSide;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The timed swings on the player's own game: the attack button, held or tapped, runs the swing machine
 * ({@link SwingMachine}) instead of vanilla's attack; a swing finds what it hits as it lands ({@link SwingAim}) and
 * tells the server; a strong attack's lunge moves the player, a jump attack plants them where they come down. The
 * swings of everyone in sight are kept here for drawing ({@link #swing}), the player's own and other players' (the
 * server says when theirs start and land).
 *
 * <p>A press on a block the weapon is meant for (an axe on wood, a sword on cobweb or leaves) with no creature in
 * reach still mines it the vanilla way, for as long as the button is held. Plants are the exception (Taran 2026-12-03:
 * "swing through plants instead of breaking them"): a press on grass, a flower, a vine always swings, its hit goes on
 * through to what stands behind, and the plants the blade crossed rustle ({@link PlantRustle}); sneaking, a press cuts
 * the plant as before.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class SwingClient {
    private static final SwingMachine MACHINE = new SwingMachine(WeaponProfile.SWORD);
    /** This game's ticks (they stop while it is paused): the swings' clock. */
    private static int clock;
    /** This hold of the attack button mines the vanilla way. */
    private static boolean mining;
    /** The item the machine is swinging, so another taken in hand drops the swing. */
    private static ItemStack swinging = ItemStack.EMPTY;
    private static int swingingSlot = -1;
    /** A strong attack's lunge: the way, and the creatures it already struck. */
    private static Vec3 lungeWay = Vec3.ZERO;
    private static final Set<Integer> lungeStruck = new HashSet<>();
    /** When a press could start nothing (for the HUD's flicker). */
    static int refusedAt = -100;
    /** When a Mossback's jaws last held back a heavy attack, a guard or a shield (2026-12-02; the HUD's grey blink). */
    static int lockedAt = -100;
    /** The swings' clock held still at this (dev pictures), or below 0: running. */
    private static float heldAt = -1.0F;

    /** One swing to draw: the player's own or another player's. */
    static final class Swing {
        SwingKind kind;
        /** What it was before it turned heavy (the same, if it never did). */
        SwingKind was;
        int combo;
        final int lightCombo;
        final WeaponProfile weapon;
        /** On the swings' clock, with the frame's part tick: when it started, when it became strong (ticks in), cancelled. */
        float start, upgradeAt = -1.0F, cancelAt = -1.0F;
        /** A jump attack: ticks in when it came down ({@link SwingAnim#NOT_YET} until it does). */
        float landAt = SwingAnim.NOT_YET;
        Hand from, cancelFrom = Hand.REST;
        /** Where the body was as it started (seen from outside, SwingStance). */
        SwingStance.From stanceFrom = SwingStance.From.NONE;
        int seq;

        Swing(int seq, SwingKind kind, int combo, WeaponProfile weapon, float start, Hand from) {
            this.seq = seq;
            this.kind = kind;
            this.was = kind;
            this.combo = combo;
            this.lightCombo = combo;
            this.weapon = weapon;
            this.start = start;
            this.from = from;
        }

        /** Ticks in when it lands: a jump attack's only once it has come down. */
        float land() { return kind == SwingKind.JUMP ? landAt : weapon.windup(kind); }

        /**
         * How long after landing the hand stays at the end of its cut: a light swing's recovery (a chained swing starts
         * from there), a strong attack's lunge, a jump attack's moment with the blade where it struck.
         */
        float hold() {
            return switch (kind) {
                case STRONG -> weapon.lungeTicks();
                case JUMP -> weapon.jumpRecover();
                default -> weapon.lightRecover();
            };
        }

        SwingAnim.Keys keys() { return SwingAnim.keys(kind, combo, weapon); }

        /**
         * Whether both hands are on the weapon {@code now}: an axe's slam or its heave (its strong attack), from as it
         * rises until it is on its way back.
         */
        boolean twoHanded(float now) {
            if (!SwingPoses.twoHanded(this) || cancelAt >= 0.0F || over(now)) return false;
            return SwingAnim.phase(shape(), Math.max(0.0F, now - start)).back() < 0.5F;
        }

        SwingAnim.Shape shape() {
            return new SwingAnim.Shape(kind, keys(), was, SwingAnim.keys(was, lightCombo, weapon), weapon.windup(was), upgradeAt, land(), hold());
        }

        boolean over(float now) {
            if (cancelAt >= 0.0F) return now - cancelAt > CANCEL_EASE;
            // a jump attack whose landing never came (the player who made it went out of sight): let go of it in time
            if (kind == SwingKind.JUMP && landAt < 0.0F) return now - start > SwingMachine.JUMP_MAX_AIR + 40;
            SwingAnim.Shape sh = shape();
            return now - start > Math.max(SwingAnim.length(sh), SwingStance.length(sh));
        }
    }

    /**
     * A blow with anything but a sword or an axe, to draw (2026-12-03): vanilla's own attack, which lands as it is
     * pressed, struck its own way seen from outside ({@link SwingStance.Strike}).
     */
    static final class Strike {
        final SwingStance.Strike style;
        /** On the swings' clock, with the frame's part tick. */
        final float start;
        /** Where the body was as it started. */
        final SwingStance.From from;

        Strike(SwingStance.Strike style, float start, SwingStance.From from) {
            this.style = style;
            this.start = start;
            this.from = from;
        }

        boolean over(float now) { return now - start > SwingStance.length(style) || now < start - 1.0F; }
    }

    /** Everyone's blows, by player id. */
    private static final Map<Integer, Strike> STRIKES = new HashMap<>();

    /** A dropped swing's hand goes back to rest in this many ticks. */
    static final float CANCEL_EASE = 4.0F;
    /**
     * Cleave's chain (0.27.0): its slashes are a sword's light swings, quick enough for five a second; its finisher's a
     * little longer, held at the end of its cut.
     */
    static final WeaponProfile RUNE_SLASH = WeaponProfile.SWORD.withLight(2, 2), RUNE_FINALE = WeaponProfile.SWORD.withLight(3, 5);
    /** A rune slash's swing number: no swing of the machine's, nor of the server's, ever has it. */
    static final int RUNE_SEQ = -2;

    /** Everyone's swings, by player id. */
    private static final Map<Integer, Swing> SWINGS = new HashMap<>();

    private SwingClient() {}

    /** The swings' clock now, with the frame's part tick (held still for a dev picture, see {@link #devPose}). */
    static float now(float partialTick) { return heldAt >= 0.0F ? heldAt : clock + partialTick; }

    @Nullable
    static Swing swing(int playerId) { return SWINGS.get(playerId); }

    @Nullable
    static Strike strike(int playerId) { return STRIKES.get(playerId); }

    static SwingMachine machine() { return MACHINE; }

    // ------------------------------------------------------------------------------------------------ the attack button

    /** Minecraft.startAttack, first thing: true if this press is a timed swing's (vanilla's attack is then skipped). */
    public static boolean press() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || p.isSpectator() || mc.level == null) return false;
        WeaponProfile w = Weapons.profile(p.getMainHandItem());
        if (w == null) return false;
        if (mines(mc, p, w)) {
            mining = true;
            if (PlantRustle.TRACE) trace(mc, p, "mines");
            return false;
        }
        if (PlantRustle.TRACE) trace(mc, p, "swings");
        mining = false;
        follow(p, w);
        // a press on the tick the jaws close already knows (the player's tick tells the machine again)
        MACHINE.inJaws(JawsClient.held(), OUT);
        MACHINE.press(OUT);
        return true;
    }

    /** Minecraft.continueAttack, first thing: true to skip vanilla's mining while the button is held for a swing. */
    public static boolean holdOnBlock(boolean held) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (!held || p == null || mining) return false;
        return Weapons.profile(p.getMainHandItem()) != null;
    }

    /**
     * Whether this press mines: the crosshair on a block the weapon is meant for (or, in creative, any block, with an
     * axe), and no creature in the swing's reach to swing at instead. A plant the blade passes through
     * ({@link BladePlants}) is never mined standing, as a creature walking up behind it is still out of reach when the
     * press for it comes (the swing winds up); sneaking, any plant is cut by either weapon (Taran's card pick,
     * 2026-12-03). Nothing is mined with what can't break blocks (a sword in creative): every press swings.
     */
    private static boolean mines(Minecraft mc, LocalPlayer p, WeaponProfile w) {
        HitResult hr = mc.hitResult;
        if (!(hr instanceof BlockHitResult bhr) || hr.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = bhr.getBlockPos();
        BlockState st = p.level().getBlockState(pos);
        if (st.isAir()) return false;
        ItemStack stack = p.getMainHandItem();
        if (!stack.getItem().canAttackBlock(st, p.level(), pos, p)) return false;
        boolean meant;
        if (ERClientConfig.INSTANCE.swingThroughPlants.get() && BladePlants.passes(st, p.level(), pos)) {
            if (!p.isShiftKeyDown()) return false;
            meant = true;
        } else {
            meant = stack.getDestroySpeed(st) > 1.0F || (p.isCreative() && !(stack.getItem() instanceof SwordItem));
        }
        return meant && SwingAim.best(p, reach(p, SwingKind.LIGHT, w), w.lightCone()) == null;
    }

    /** Rig runs only: what a press was on, and whether it mined it or swung. */
    private static void trace(Minecraft mc, LocalPlayer p, String what) {
        String on = mc.hitResult instanceof BlockHitResult bhr && mc.hitResult.getType() == HitResult.Type.BLOCK
                ? net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(p.level().getBlockState(bhr.getBlockPos()).getBlock()) + "@"
                + bhr.getBlockPos().toShortString() : String.valueOf(mc.hitResult == null ? null : mc.hitResult.getType());
        ExplorationRemix.LOGGER.info("[rustle] press on {} (sneaking {}): {}", on, p.isShiftKeyDown(), what);
    }

    static double reach(Player p, SwingKind kind, WeaponProfile w) {
        double base = p.getEntityReach();
        return switch (kind) {
            case STRONG -> base + w.strongReach();
            case JUMP -> base + w.jumpReach();
            default -> base + 0.25;
        };
    }

    /** The machine follows the weapon in hand: another one drops the swing under way (the cooldown carries on). */
    private static void follow(LocalPlayer p, WeaponProfile w) {
        ItemStack main = p.getMainHandItem();
        int slot = p.getInventory().selected;
        if (MACHINE.busy() && (slot != swingingSlot || !ItemStack.isSameItem(main, swinging) || MACHINE.profile() != w)) MACHINE.cancel(OUT);
        MACHINE.profile(w);
        swinging = main;
        swingingSlot = slot;
    }

    // ------------------------------------------------------------------------------------------------ time

    /** The player's own tick, before they move: the machine's tick, and a lunge's push. */
    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase != TickEvent.Phase.START || e.side != LogicalSide.CLIENT) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || e.player != p) return;
        WeaponProfile w = Weapons.profile(p.getMainHandItem());
        if (w != null) {
            // vanilla's charge is gone for these weapons: kept full, so its bar never shows and the hand never dips
            ((LivingEntityAccessor) p).er$setAttackStrengthTicker(1 << 16);
        }
        if (!p.isAlive()) {
            MACHINE.reset();
            return;
        }
        // held in a Mossback's jaws (2026-12-02): nothing turns heavy, and a heavy attack winding up is knocked loose
        MACHINE.inJaws(JawsClient.held(), OUT);
        if (MACHINE.busy()) {
            boolean other = w == null || p.getInventory().selected != swingingSlot || !ItemStack.isSameItem(p.getMainHandItem(), swinging);
            if (other || p.isUsingItem() || mc.screen != null || p.isSpectator()) MACHINE.cancel(OUT);
        }
        // a press that was waiting for the swing before it is dropped by a raised guard (or a bow drawn, food eaten)
        if (p.isUsingItem()) MACHINE.unbuffer();
        if (w != null) MACHINE.profile(w);
        boolean held = mc.screen == null && mc.options.keyAttack.isDown() && mc.mouseHandler.isMouseGrabbed();
        if (!held) mining = false;
        MACHINE.tick(held && !mining, footing(p), OUT);
    }

    /**
     * Where the player is, for a jump attack: on their feet, in the air on their own (a jump, a step off a ledge), or
     * neither (swimming, in lava, on a ladder or vines, gliding, flying, riding), where a jump attack is dropped. As the
     * server judges it (Fighters), but for lava.
     */
    static SwingMachine.Footing footing(LocalPlayer p) {
        if (p.isInWater() || p.isInLava() || p.onClimbable() || p.isFallFlying() || p.isPassenger() || p.getAbilities().flying)
            return SwingMachine.Footing.OTHER;
        return p.onGround() ? SwingMachine.Footing.GROUND : SwingMachine.Footing.AIR;
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        clock++;
        float now = now(0.0F);
        for (Iterator<Map.Entry<Integer, Swing>> it = SWINGS.entrySet().iterator(); it.hasNext(); ) {
            if (it.next().getValue().over(now)) it.remove();
        }
        STRIKES.values().removeIf(k -> k.over(now));
        // both hands on the axe for its slam: whatever the off hand holds dips out of view (as vanilla lowers a hand whose
        // item changes), and comes back up as the axe returns to rest
        Swing own = mc.player == null ? null : SWINGS.get(mc.player.getId());
        if (own != null && own.twoHanded(now)) {
            ItemInHandRendererAccessor hands = (ItemInHandRendererAccessor) mc.gameRenderer.itemInHandRenderer;
            hands.explorationremix$setOffHandHeight(Math.max(0.0F, hands.explorationremix$offHandHeightBefore() - OFF_HAND_DIP));
        }
    }

    /** How fast the off hand's item dips out of view for a slam (of its full height, a tick): as vanilla lowers a hand. */
    static final float OFF_HAND_DIP = 0.4F;

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut e) {
        MACHINE.reset();
        SWINGS.clear();
        STRIKES.clear();
        SwingPoses.reset();
        mining = false;
        GuardClient.reset();
        JawsClient.reset();
    }

    // ------------------------------------------------------------------------------------------------ the machine's news

    private static final SwingMachine.Out OUT = new SwingMachine.Out() {
        @Override
        public void start(int seq, SwingKind kind, int combo) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            begin(p.getId(), seq, kind, combo, MACHINE.profile());
            send(new SwingNet.Start(seq, SwingNet.STARTED, (byte) kind.ordinal(), (byte) combo));
        }

        @Override
        public void upgrade(int seq, SwingKind kind) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            upgraded(p.getId(), seq, kind);
            send(new SwingNet.Start(seq, SwingNet.UPGRADED, (byte) kind.ordinal(), (byte) 0));
            // the jump attack's blade rising overhead: the same charge, lower
            play(p, ERSounds.SWING_CHARGE.get(), 0.55F, kind == SwingKind.JUMP ? 0.8F : 1.0F);
        }

        @Override
        public void land(int seq, SwingKind kind, int combo) {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            if (p == null) return;
            WeaponProfile w = MACHINE.profile();
            landed(p.getId(), seq);
            double cone = switch (kind) {
                case STRONG -> w.strongCone();
                case JUMP -> w.jumpCone();
                default -> combo >= w.chain() - 1 ? w.lightCone() * 0.75 : w.lightCone();
            };
            List<SwingAim.Target> found = SwingAim.find(p, reach(p, kind, w), cone);
            int most = kind == SwingKind.STRONG ? 6 : 1;
            List<Integer> ids = new ArrayList<>();
            lungeStruck.clear();
            for (SwingAim.Target t : found) {
                if (ids.size() >= most) break;
                ids.add(t.entity().getId());
                lungeStruck.add(root(t.entity()).getId());
            }
            send(new SwingNet.Land(seq, (byte) kind.ordinal(), (byte) combo, false, ids.stream().mapToInt(Integer::intValue).toArray()));
            // the plants the blade went through stir as it passes
            PlantRustle.player(p, kind, combo, w, reach(p, kind, w));
            boolean finisher = kind == SwingKind.LIGHT && combo >= w.chain() - 1;
            if (kind == SwingKind.JUMP) {
                play(p, w.slam() ? ERSounds.SWING_SLAM.get() : ERSounds.SWING_SMASH.get(), 1.0F, 1.0F);
                // planted where they came down: no sliding on after the blow
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 0.25, v.y, v.z * 0.25);
                lungeWay = Vec3.ZERO;
                // an axe's slam jolts harder: the ground heaves under it, whatever it struck
                float jolt = w.slam() ? 1.35F : 1.0F;
                RuneCamera.kick((ids.isEmpty() ? 1.4F : 2.4F) * jolt, (p.getRandom().nextFloat() - 0.5F) * 0.4F);
                RuneCamera.shake((ids.isEmpty() ? 0.45F : 0.7F) * jolt);
                return;
            }
            if (kind == SwingKind.STRONG) {
                play(p, ERSounds.SWING_THRUST.get(), 0.9F, 1.0F);
                Vec3 look = p.getViewVector(1.0F);
                Vec3 flat = new Vec3(look.x, 0.0, look.z);
                lungeWay = flat.lengthSqr() < 1.0E-4 ? Vec3.ZERO : flat.normalize();
                RuneCamera.lunge();
            } else {
                play(p, finisher ? ERSounds.SWING_HEAVY.get() : ERSounds.SWING_LIGHT.get(), finisher ? 0.85F : 0.7F, 1.0F);
            }
            if (!ids.isEmpty()) {
                float k = kind == SwingKind.STRONG ? 1.8F : finisher ? 1.2F : 0.8F;
                RuneCamera.kick(k, (p.getRandom().nextFloat() - 0.5F) * 0.5F * k);
                if (kind == SwingKind.STRONG) RuneCamera.shake(0.3F);
            }
        }

        @Override
        public void lunge(int seq, int tick, double speed) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            push(p, speed);
            // what the thrust runs into as the lunge carries it
            WeaponProfile w = MACHINE.profile();
            List<Integer> ids = new ArrayList<>();
            for (SwingAim.Target t : SwingAim.find(p, reach(p, SwingKind.STRONG, w), w.strongCone())) {
                if (lungeStruck.size() >= 6) break;
                if (lungeStruck.add(root(t.entity()).getId())) ids.add(t.entity().getId());
            }
            if (!ids.isEmpty()) {
                // the blade bit: the lunge stops in it
                lungeWay = Vec3.ZERO;
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(v.x * 0.2, v.y, v.z * 0.2);
                send(new SwingNet.Land(seq, (byte) SwingKind.STRONG.ordinal(), (byte) 0, true, ids.stream().mapToInt(Integer::intValue).toArray()));
                RuneCamera.kick(1.8F, 0.0F);
            }
        }

        @Override
        public void cancel(int seq) {
            LocalPlayer p = Minecraft.getInstance().player;
            if (p == null) return;
            cancelled(p.getId(), seq);
            send(new SwingNet.Start(seq, SwingNet.CANCELLED, (byte) 0, (byte) 0));
        }

        @Override
        public void refused() {
            refusedAt = clock;
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null) play(p, SoundEvents.UI_BUTTON_CLICK.get(), 0.08F, 1.8F);
        }

        @Override
        public void locked() {
            // held in a Mossback's jaws, a held press stays light (Taran's card pick): the refused click, and the grey blink
            markLocked();
            LocalPlayer p = Minecraft.getInstance().player;
            if (p != null) play(p, SoundEvents.UI_BUTTON_CLICK.get(), 0.08F, 1.8F);
        }
    };

    /**
     * A mob parried the player's blow (0.33.4): what was under way is dropped and nothing swings for {@code ticks} (the
     * HUD shows it as a heavy attack's cooldown), the view jarred back. Their guard can go up at once.
     */
    public static void knocked(int ticks) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        MACHINE.knock(ticks, OUT);
        com.explorationremix.client.rune.fx.RuneCamera.kick(-0.9F, (p.getRandom().nextFloat() - 0.5F) * 0.5F);
    }

    /** A Mossback's jaws held back a heavy attack, a guard or a shield just now: the HUD's grey bar blinks. */
    static void markLocked() { lockedAt = clock; }

    /**
     * The lunge's push along its way, at {@code speed} blocks a tick. It stops short of a drop: never off a ledge more
     * than a couple of blocks high (a cave is full of them), and never while the player hangs on a ladder or swims.
     */
    private static void push(LocalPlayer p, double speed) {
        if (lungeWay == Vec3.ZERO || p.isInWater() || p.onClimbable() || p.isFallFlying() || p.isPassenger()) return;
        Vec3 step = lungeWay.scale(speed);
        // the thrust is in what it struck: no further into it
        AABB next = p.getBoundingBox().move(step.x * 1.5, 0.0, step.z * 1.5);
        if (!p.level().getEntities(p, next, e -> lungeStruck.contains(root(e).getId())).isEmpty()) {
            lungeWay = Vec3.ZERO;
            return;
        }
        if (p.onGround()) {
            AABB ahead = p.getBoundingBox().move(step.x * 2.0, 0.0, step.z * 2.0).expandTowards(0.0, -2.6, 0.0);
            if (p.level().noCollision(p, ahead)) {
                lungeWay = Vec3.ZERO;
                return;
            }
        }
        Vec3 v = p.getDeltaMovement();
        // never slower than the player already was going that way
        double along = v.x * lungeWay.x + v.z * lungeWay.z;
        if (along >= speed) return;
        p.setDeltaMovement(step.x + (v.x - lungeWay.x * along), v.y, step.z + (v.z - lungeWay.z * along));
    }

    private static Entity root(Entity e) { return e instanceof PartEntity<?> part ? part.getParent() : e; }

    private static void send(Object msg) {
        if (Minecraft.getInstance().getConnection() != null) SwingNet.CHANNEL.sendToServer(msg);
    }

    static void play(LocalPlayer p, SoundEvent s, float volume, float pitch) {
        p.level().playLocalSound(p.getX(), p.getEyeY() - 0.3, p.getZ(), s, SoundSource.PLAYERS, volume,
                pitch * (0.94F + p.getRandom().nextFloat() * 0.12F), false);
    }

    // ------------------------------------------------------------------------------------------------ swings to draw

    private static void begin(int player, int seq, SwingKind kind, int combo, WeaponProfile w) {
        float now = clock + Minecraft.getInstance().getFrameTime();
        Swing old = SWINGS.get(player);
        if (old != null && old.seq == seq && old.cancelAt < 0.0F) {
            // the same swing, changed (a strong attack out of the cooldown let go as the cooldown ran out: a light one)
            old.kind = kind;
            old.was = kind;
            old.combo = combo;
            old.upgradeAt = -1.0F;
            return;
        }
        // from where the hand is: the swing before still easing back, or the guard just let down (and the body, seen from
        // outside, from wherever it was: the swing or blow before, a guard on its way down)
        SwingStance.From body = SwingPoses.from(player, now);
        Hand from = Minecraft.getInstance().player != null && player == Minecraft.getInstance().player.getId() && GuardClient.lowering(now)
                ? GuardClient.takeHand(now) : old == null ? Hand.REST : SwingRender.handAt(old, now);
        Swing s = new Swing(seq, kind, combo, w, now, from);
        s.stanceFrom = body;
        SWINGS.put(player, s);
        STRIKES.remove(player);
    }

    private static void upgraded(int player, int seq, SwingKind kind) {
        Swing s = SWINGS.get(player);
        if (s == null || s.seq != seq || s.kind == kind || !kind.heavy()) return;
        s.upgradeAt = clock + Minecraft.getInstance().getFrameTime() - s.start;
        s.was = s.kind;
        s.kind = kind;
    }

    private static void landed(int player, int seq) {
        Swing s = SWINGS.get(player);
        if (s == null || s.seq != seq) return;
        float now = clock + Minecraft.getInstance().getFrameTime();
        float tau = now - s.start;
        if (s.kind == SwingKind.JUMP) {
            // it comes down now, as the player touches down
            if (s.landAt < 0.0F) s.landAt = Math.max(0.0F, tau);
            return;
        }
        // the cut is drawn crossing the middle as the swing lands
        if (Math.abs(tau - s.land()) > 0.5F) s.start = now - s.land();
    }

    private static void cancelled(int player, int seq) {
        Swing s = SWINGS.get(player);
        if (s == null || s.seq != seq || s.cancelAt >= 0.0F) return;
        float now = clock + Minecraft.getInstance().getFrameTime();
        s.cancelFrom = SwingRender.handAt(s, now);
        s.cancelAt = now;
    }

    // ------------------------------------------------------------------------------------------------ blows

    /** This press of the attack button may strike a blow (it is on a creature or the air, not a block to mine). */
    private static boolean strikePress;

    /** Minecraft.startAttack, first thing, when the press is vanilla's own attack: whether it is a blow (not mining). */
    public static void pressVanilla() {
        Minecraft mc = Minecraft.getInstance();
        HitResult hr = mc.hitResult;
        strikePress = hr != null && mc.player != null && mc.level != null && switch (hr.getType()) {
            case ENTITY, MISS -> true;
            // a press on air in the block's place swings at the air, as vanilla does
            case BLOCK -> mc.level.getBlockState(((BlockHitResult) hr).getBlockPos()).isAir();
        };
    }

    /**
     * Minecraft.startAttack, as vanilla swings the arm for a press: a blow at a creature or the air struck with anything
     * but a sword or an axe (2026-12-03) is shown its own way, here and to the players round (mining and placing keep
     * vanilla's swing).
     */
    public static void struck() {
        if (!strikePress) return;
        strikePress = false;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || Weapons.profile(p.getMainHandItem()) != null) return;
        SwingStance.Strike style = styleOf(p.getMainHandItem());
        strikeBy(p.getId(), style);
        send(new SwingNet.Strike((byte) style.ordinal()));
    }

    /**
     * How a blow with {@code stack} is struck: a bare fist jabs, a pickaxe or a hoe (or an axe that isn't swung the
     * timed way) chops, a shovel or a trident thrusts, anything else a short forehand.
     */
    static SwingStance.Strike styleOf(ItemStack stack) {
        if (stack.isEmpty()) return SwingStance.Strike.PUNCH;
        if (stack.canPerformAction(ToolActions.PICKAXE_DIG) || stack.canPerformAction(ToolActions.HOE_DIG)
                || stack.canPerformAction(ToolActions.AXE_DIG)) return SwingStance.Strike.CHOP;
        if (stack.canPerformAction(ToolActions.SHOVEL_DIG) || stack.getItem() instanceof TridentItem) return SwingStance.Strike.JAB;
        return SwingStance.Strike.FOREHAND;
    }

    /** Player {@code player} strikes a blow of {@code style} now, from wherever their body was. */
    private static void strikeBy(int player, SwingStance.Strike style) {
        float now = clock + Minecraft.getInstance().getFrameTime();
        Swing s = SWINGS.get(player);
        // a timed swing under way keeps the arm; one dropped as the item changed hands gives way, from where it was
        if (s != null && !s.over(now) && s.cancelAt < 0.0F) return;
        SwingStance.From from = SwingPoses.from(player, now);
        SWINGS.remove(player);
        STRIKES.put(player, new Strike(style, now, from));
    }

    /**
     * Dev pictures only (the shot driver's "! strike" step): the player's own blow of {@code style}, shown {@code tau}
     * ticks in and held there, the swings' clock stopped; {@code tau} below 0 lets the clock run again and drops it.
     */
    public static void devStrike(SwingStance.Strike style, float tau) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        SWINGS.remove(p.getId());
        if (tau < 0.0F) {
            heldAt = -1.0F;
            STRIKES.remove(p.getId());
            return;
        }
        heldAt = clock;
        STRIKES.put(p.getId(), new Strike(style, heldAt - tau, SwingStance.From.NONE));
    }

    /**
     * Dev pictures only (the shot driver's "! swing" step): the player's own swing of {@code kind}, {@code combo} in the
     * chain, shown {@code tau} ticks in and held there, the swings' clock stopped (a strong or jump attack became one
     * where a held press does; a jump attack comes down {@link #DEV_JUMP_LAND} ticks in); {@code chained}, a light one
     * starts where the swings before it in the chain left the hand, each pressed as soon as the one before allowed;
     * {@code tau} below 0 lets the clock run again and drops it.
     */
    public static void devPose(SwingKind kind, int combo, float tau, boolean chained) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        if (tau < 0.0F) {
            heldAt = -1.0F;
            SWINGS.remove(p.getId());
            return;
        }
        WeaponProfile w = Weapons.profile(p.getMainHandItem());
        if (w == null) return;
        heldAt = clock;
        SWINGS.remove(p.getId());
        STRIKES.remove(p.getId());
        int c = kind.heavy() ? 0 : Math.max(0, Math.min(combo, w.chain() - 1));
        Hand from = Hand.REST;
        SwingStance.From body = SwingStance.From.NONE;
        if (chained && kind == SwingKind.LIGHT) {
            for (int i = 0; i < c; i++) {
                SwingAnim.Keys k = SwingAnim.keys(SwingKind.LIGHT, i, w);
                SwingAnim.Shape sh = new SwingAnim.Shape(SwingKind.LIGHT, k, SwingKind.LIGHT, k, w.lightWindup(), -1.0F, w.lightWindup(), w.lightRecover());
                from = SwingAnim.hand(sh, from, w.lightWindup() + w.lightRecover(), 0.0F);
                float[] v = new float[SwingStance.N], wt = new float[5];
                SwingStance.swing(sh, w.slam(), w.chain(), i, i, body, w.lightWindup() + w.lightRecover(), SwingStance.Context.PLAIN, v, wt);
                body = new SwingStance.From(v, wt);
            }
        }
        Swing s = new Swing(-1, SwingKind.LIGHT, c, w, heldAt - tau, from);
        s.stanceFrom = body;
        if (kind.heavy()) {
            s.kind = kind;
            s.upgradeAt = w.holdAt() - 1.0F;
            if (kind == SwingKind.JUMP) s.landAt = DEV_JUMP_LAND;
        }
        SWINGS.put(p.getId(), s);
        swinging = p.getMainHandItem();
        swingingSlot = p.getInventory().selected;
    }

    /** A dev picture's jump attack comes down this many ticks in. */
    static final float DEV_JUMP_LAND = 12.0F;

    /**
     * A slash of Cleave's chain by {@code player} (0.27.0; Taran's pick: the sword swings with each): a quick light swing,
     * a forehand and a backhand in turn ({@code slash} 0 the first), already into its cut as the slash's light appears;
     * the {@code finale} a longer one. A swing of their own still under way, or a raised guard, is left as it is (it has
     * ended the chain anyway).
     */
    public static void runeSlash(int player, int slash, boolean finale) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.level.getEntity(player) instanceof net.minecraft.world.entity.player.Player p)) return;
        float now = clock + mc.getFrameTime();
        Swing old = SWINGS.get(player);
        if (old != null && old.seq != RUNE_SEQ && !old.over(now)) return;
        if (GuardClient.guarding(p) || (p == mc.player && (MACHINE.busy() || GuardClient.lowering(now)))) return;
        Hand from = old == null || old.over(now) ? Hand.REST : SwingRender.handAt(old, now);
        WeaponProfile w = finale ? RUNE_FINALE : RUNE_SLASH;
        SwingStance.From body = SwingPoses.from(player, now);
        Swing s = new Swing(RUNE_SEQ, SwingKind.LIGHT, Math.max(0, slash) % 2, w, now - (w.lightWindup() - 1.4F), from);
        s.stanceFrom = body;
        SWINGS.put(player, s);
    }

    /** Another player's swing, as the server tells it. */
    static void show(SwingNet.Show s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || (mc.player != null && s.player() == mc.player.getId())) return;
        Entity e = mc.level.getEntity(s.player());
        if (!(e instanceof net.minecraft.world.entity.player.Player other)) return;
        WeaponProfile w = Weapons.profile(other.getMainHandItem());
        if (w == null) w = WeaponProfile.SWORD;
        switch (s.what()) {
            case SwingNet.STARTED -> begin(s.player(), s.seq(), s.swingKind(), s.combo(), w);
            case SwingNet.UPGRADED -> upgraded(s.player(), s.seq(), s.swingKind());
            case SwingNet.LANDED -> {
                Swing sw = SWINGS.get(s.player());
                if (sw == null || sw.seq != s.seq()) begin(s.player(), s.seq(), s.swingKind(), s.combo(), w);
                landed(s.player(), s.seq());
                PlantRustle.player(other, s.swingKind(), s.combo(), w, reach(other, s.swingKind(), w));
            }
            case SwingNet.CANCELLED -> cancelled(s.player(), s.seq());
            case SwingNet.STRUCK -> strikeBy(s.player(), SwingStance.Strike.of(s.kind()));
            default -> {}
        }
    }
}
