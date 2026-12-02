package com.explorationremix.combat.foes;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.Stagger;
import com.explorationremix.combat.swing.AxeSlam;
import com.explorationremix.combat.swing.Swordplay;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.rune.effect.RuneFx;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * A mob's sword held up in guard (0.33.4, Taran 2026-12-02; the numbers are {@link ArmedRules}'). It reads a light swing
 * as a player starts it at it (their game tells the server, Swordplay) and now and then answers it: its guard comes up
 * before the blow lands and blocks it (a third of it lands, and it pushes half as hard), held a moment after; or, raised
 * to catch it, parries it: none of it lands, the player is thrown back a step and can't swing for half a second (their
 * guard still works), and it cuts back at once. A strong attack, a jump attack or an axe's slam breaks its guard: the
 * blow lands in full and it reels. Only melee blows from in front and near are taken on its blade; arrows get through.
 * Never while it winds up, strikes, comes back from a blow or reels, nor for a while after its guard was broken.
 * <p>
 * Also here: a player's swings and guard held back for a moment after a parry or a strong blow through their guard (the
 * server refuses what their game was told not to do).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class FoeGuard {
    /** One mob's guard. Never saved: a guard lasts a second. */
    static final class State {
        /** It is up from {@code upAt} to {@code until}; up to parry until {@code parryUntil}; broken, none until {@code brokenUntil}. */
        long upAt = Long.MIN_VALUE / 4, until = Long.MIN_VALUE / 4, parryUntil = Long.MIN_VALUE / 4, brokenUntil = Long.MIN_VALUE / 4;
        /** Its last guard parried (the next only blocks); it took blows on this one (it strikes back as it comes down); it parried and cuts back. */
        boolean lastParried, took, riposte;

        /** Up, or on its way up. */
        boolean active(long now) { return now <= until; }

        boolean up(long now) { return now >= upAt && now <= until; }
    }

    private static final Map<LivingEntity, State> MAP = new WeakHashMap<>();
    /** Mobs whose guard every game round has been shown up (shown down again as it ends, whatever ends it). */
    private static final Map<LivingEntity, Boolean> SHOWN = new WeakHashMap<>();
    /** A blow being taken on a mob's blade now: whose, its source (its damage is cut once), and the tick (its push is halved). */
    @Nullable private static LivingEntity blocking;
    @Nullable private static DamageSource blockingSource;
    private static long blockingTick = Long.MIN_VALUE;
    /** Players who can't swing until then (game time): a mob parried them. */
    private static final Map<UUID, Long> SWING_LOCKS = new HashMap<>();

    private FoeGuard() {}

    private static State state(LivingEntity e) { return MAP.computeIfAbsent(e, k -> new State()); }

    private static long now(LivingEntity e) { return e.level().getGameTime(); }

    // ------------------------------------------------------------------------------------------------ for its fight

    /** Whether {@code mob}'s guard is up (or coming up) now: it stands its ground behind it, facing its quarry. */
    static boolean holding(Mob mob) {
        State s = MAP.get(mob);
        return s != null && s.active(now(mob)) && !Stagger.reeling(mob);
    }

    /** Whether {@code mob} parried a blow and is to cut back now (once). */
    static boolean takeRiposte(Mob mob) {
        State s = MAP.get(mob);
        if (s == null || !s.riposte) return false;
        s.riposte = false;
        return true;
    }

    /** Whether {@code mob}'s guard came down after it took blows on it: it strikes back soon (once). */
    static boolean takeCounter(Mob mob) {
        State s = MAP.get(mob);
        if (s == null || !s.took || s.active(now(mob))) return false;
        s.took = false;
        return true;
    }

    /** Its fight with its quarry is over, or it dropped its blade: its guard comes down (its last parry is remembered). */
    static void drop(Mob mob) {
        State s = MAP.get(mob);
        if (s == null) return;
        s.until = s.parryUntil = Long.MIN_VALUE / 4;
        s.took = s.riposte = false;
        lowered(mob);
    }

    // ------------------------------------------------------------------------------------------------ reading a swing

    /**
     * {@code p} starts a swing ({@code light}: a light one, not yet held into a strong attack): the mob with a sword that
     * it is aimed at, that fights them, may put its guard up to it.
     */
    public static void swung(ServerPlayer p, boolean light) {
        if (!light || !FoeArms.guards() || !(p.level() instanceof ServerLevel l)) return;
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        double most = Math.cos(Math.toRadians(ArmedRules.AIMED_DEGREES));
        Mob best = null;
        for (Mob m : l.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(ArmedRules.NOTICE),
                m -> m.isAlive() && m.getTarget() == p && FoeArms.style(m) == ArmedRules.Style.SWORD)) {
            Vec3 d = m.getBoundingBox().getCenter().subtract(eye);
            double len = d.length();
            if (len < 1.0E-4 || len > ArmedRules.NOTICE + m.getBbWidth() * 0.5) continue;
            double cos = look.dot(d) / len;
            if (cos > most) {
                most = cos;
                best = m;
            }
        }
        if (best != null) react(best, p);
    }

    /** {@code mob} sees {@code p}'s light swing coming: its guard stays up through it, or it rolls whether to put it up. */
    private static void react(Mob mob, ServerPlayer p) {
        long now = now(mob);
        State s = state(mob);
        if (now < s.brokenUntil || Stagger.reeling(mob) || Foes.busy(mob) || !facing(mob, p)) return;
        if (s.active(now)) {
            // already up: held through this one too
            s.until = Math.max(s.until, now + ArmedRules.REACT + ArmedRules.HOLD_AFTER);
            show(mob, s, now);
            return;
        }
        ArmedRules.Answer a = ArmedRules.answer(mob.getRandom().nextDouble(), ArmedRules.guardScale(mob.level().getDifficulty()), s.lastParried);
        if (FoeArms.TRACE) FoeArms.trace(mob, "reads a light swing: %s", a);
        if (a == ArmedRules.Answer.NONE) return;
        s.upAt = now + ArmedRules.REACT;
        s.until = s.upAt + ArmedRules.GUARD_HOLD;
        s.parryUntil = a == ArmedRules.Answer.PARRY ? s.upAt + ArmedRules.PARRY_WINDOW : Long.MIN_VALUE / 4;
        s.took = false;
        s.riposte = false;
        mob.getNavigation().stop();
        show(mob, s, now);
        mob.level().playSound(null, mob.getX(), mob.getEyeY() - 0.4, mob.getZ(), ERSounds.GUARD_RAISE.get(), SoundSource.HOSTILE, 0.5F,
                0.9F + mob.getRandom().nextFloat() * 0.1F);
    }

    /** Every game round poses its guard up, until it ends (shown again with its new end each time it is held on). */
    private static void show(Mob mob, State s, long now) {
        Foes.phase(mob, FoeMove.GUARD, FoeMove.Phase.STRIKE, (int) Math.max(1L, s.until - now + 1L));
        SHOWN.put(mob, Boolean.TRUE);
    }

    private static void lowered(LivingEntity mob) {
        if (SHOWN.remove(mob) == null || !(mob instanceof Mob m)) return;
        // (unless a move of its own has taken over since)
        if (Foes.showing(m, FoeMove.GUARD)) Foes.phase(m, FoeMove.GUARD, FoeMove.Phase.IDLE, 0);
    }

    /** Whether {@code mob} faces {@code p} (its body, within its guard's angle). */
    private static boolean facing(Mob mob, LivingEntity p) {
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        return ArmedRules.inFront(-Mth.sin(yaw), Mth.cos(yaw), p.getX() - mob.getX(), p.getZ() - mob.getZ());
    }

    /** {@code p} is within reach of its blade (to the nearest of them, from its middle). */
    private static boolean near(Mob mob, LivingEntity p) {
        AABB box = p.getBoundingBox();
        Vec3 c = mob.getBoundingBox().getCenter();
        double dx = Math.max(0.0, Math.max(box.minX - c.x, c.x - box.maxX));
        double dy = Math.max(0.0, Math.max(box.minY - c.y, c.y - box.maxY));
        double dz = Math.max(0.0, Math.max(box.minZ - c.z, c.z - box.maxZ));
        return dx * dx + dy * dy + dz * dz <= ArmedRules.GUARD_REACH * ArmedRules.GUARD_REACH;
    }

    // ------------------------------------------------------------------------------------------------ blows on its blade

    /**
     * A player's blow is about to land on a mob whose guard is up: a heavy one breaks it, one in its parry window is
     * parried (none of it lands), any other is blocked. After the handlers that cancel blows outright.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void attacked(LivingAttackEvent e) {
        if (MAP.isEmpty() || !(e.getEntity() instanceof Mob mob) || mob.level().isClientSide() || e.getAmount() <= 0.0F) return;
        State s = MAP.get(mob);
        long now = now(mob);
        if (s == null || !s.up(now) || Stagger.reeling(mob)) return;
        DamageSource src = e.getSource();
        if (!(src.getEntity() instanceof ServerPlayer p) || src.getDirectEntity() != p || !src.is(DamageTypes.PLAYER_ATTACK)
                || src.is(DamageTypeTags.IS_PROJECTILE) || src.is(DamageTypeTags.BYPASSES_SHIELD)) return;
        if (!near(mob, p) || !facing(mob, p)) return;
        Swordplay.Landing swing = Swordplay.landing(p);
        if ((swing != null && swing.heavy()) || AxeSlam.hitting(p, mob)) {
            broken(mob, s, p, now);
            if (FoeArms.TRACE) FoeArms.trace(mob, "guard broken by %s", swing != null && swing.heavy() ? swing.kind() : "a slam");
            return;
        }
        if (now <= s.parryUntil) {
            e.setCanceled(true);
            parried(mob, s, p, now);
            if (FoeArms.TRACE) FoeArms.trace(mob, "parried %.2f", e.getAmount());
            return;
        }
        if (FoeArms.TRACE) FoeArms.trace(mob, "blocked %.2f", e.getAmount());
        blocking = mob;
        blockingSource = src;
        blockingTick = now;
        s.took = true;
        s.lastParried = false;
        s.until = Math.max(s.until, now + ArmedRules.HOLD_AFTER);
        show(mob, s, now);
        Vec3 at = blade(mob);
        float k = Mth.clamp(e.getAmount() / 8.0F, 0.25F, 1.0F);
        RuneFx.block((ServerLevel) mob.level(), at, p.getEyePosition().subtract(at), k, mob.getId());
        mob.level().playSound(null, at.x, at.y, at.z, ERSounds.GUARD_BLOCK.get(), SoundSource.HOSTILE, 0.7F + 0.3F * k,
                0.85F + mob.getRandom().nextFloat() * 0.2F);
    }

    /** A blocked blow does a third of its damage. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void hurt(LivingHurtEvent e) {
        if (blocking == null || blockingSource == null || e.getEntity() != blocking || e.getSource() != blockingSource) return;
        e.setAmount(e.getAmount() * ArmedRules.BLOCK_KEEPS);
        blockingSource = null;
    }

    /** And pushes half as hard. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void knockBack(LivingKnockBackEvent e) {
        if (blocking != null && e.getEntity() == blocking && blocking.level().getGameTime() == blockingTick) {
            e.setStrength(e.getStrength() * ArmedRules.BLOCK_PUSH);
        }
    }

    /**
     * {@code p}'s blow parried off its blade: a bright clash, {@code p} thrown back a step with their swings held back
     * for half a second, and its cut back comes at once (its fight winds it up next tick).
     */
    private static void parried(Mob mob, State s, ServerPlayer p, long now) {
        ServerLevel l = (ServerLevel) mob.level();
        Vec3 at = blade(mob);
        RuneFx.parry(l, at, p.getBoundingBox().getCenter().subtract(at), mob.getId());
        l.playSound(null, at.x, at.y, at.z, ERSounds.GUARD_PARRY.get(), SoundSource.HOSTILE, 1.0F, 0.88F + mob.getRandom().nextFloat() * 0.1F);
        p.knockback(ArmedRules.PARRIED_PUSH, mob.getX() - p.getX(), mob.getZ() - p.getZ());
        p.hurtMarked = true;
        if (p.connection != null) p.connection.send(new ClientboundSetEntityMotionPacket(p));
        lockSwings(p, ArmedRules.SWING_LOCK);
        s.lastParried = true;
        s.took = false;
        s.riposte = true;
        s.until = s.parryUntil = now - 1L;
        // (its riposte's wind-up takes over from the guard's pose: no letting it down in between)
        SHOWN.remove(mob);
    }

    /** A heavy blow breaks its guard: it lands in full, the blade is knocked aside, and the mob reels. */
    private static void broken(Mob mob, State s, ServerPlayer p, long now) {
        s.until = s.parryUntil = now - 1L;
        s.brokenUntil = now + ArmedRules.BROKEN_TICKS;
        s.took = false;
        s.riposte = false;
        lowered(mob);
        ServerLevel l = (ServerLevel) mob.level();
        Vec3 at = blade(mob);
        RuneFx.block(l, at, p.getEyePosition().subtract(at), 1.0F, mob.getId());
        // (the stagger's own crack is the guard breaking; one already reeling hears it here)
        if (!Stagger.interrupt(mob)) l.playSound(null, at.x, at.y, at.z, SoundEvents.SHIELD_BREAK, SoundSource.HOSTILE, 0.9F, 0.8F);
    }

    /** Where its blade is held in guard: across in front of its chest. */
    static Vec3 blade(Mob mob) {
        float yaw = mob.yBodyRot * Mth.DEG_TO_RAD;
        Vec3 front = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw));
        return mob.position().add(0.0, mob.getBbHeight() * 0.68, 0.0).add(front.scale(mob.getBbWidth() * 0.5 + 0.3));
    }

    // ------------------------------------------------------------------------------------------------ the player held back

    /** {@code p} can't swing for {@code ticks}: their game is told (and drops what it had under way), the server refuses one. */
    static void lockSwings(ServerPlayer p, int ticks) {
        SWING_LOCKS.merge(p.getUUID(), p.level().getGameTime() + ticks, Math::max);
        FoeNet.lock(p, ticks, 0);
    }

    /** Whether {@code p}'s swings are held back now (a mob parried them a moment ago). */
    public static boolean swingLocked(ServerPlayer p) {
        if (SWING_LOCKS.isEmpty()) return false;
        Long until = SWING_LOCKS.get(p.getUUID());
        return until != null && p.level().getGameTime() < until;
    }

    // ------------------------------------------------------------------------------------------------ the rest

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        blocking = null;
        blockingSource = null;
        if (SHOWN.isEmpty()) return;
        // a guard shown up that has ended (it came down, it reels, it died) is shown down
        List<LivingEntity> done = new ArrayList<>(2);
        for (LivingEntity m : SHOWN.keySet()) {
            State s = MAP.get(m);
            if (s == null || !m.isAlive() || m.isRemoved() || !s.active(now(m)) || Stagger.reeling(m)) done.add(m);
        }
        for (LivingEntity m : done) lowered(m);
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent e) { SWING_LOCKS.remove(e.getEntity().getUUID()); }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        MAP.clear();
        SHOWN.clear();
        SWING_LOCKS.clear();
        blocking = null;
        blockingSource = null;
    }
}
