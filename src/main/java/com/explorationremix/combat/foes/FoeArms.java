package com.explorationremix.combat.foes;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERSounds;
import com.explorationremix.rune.effect.RuneFx;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ToolActions;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * A mob with a blade in its hand (0.33.4, Taran 2026-12-02; the rules are {@link ArmedRules}): which blade it fights
 * with, its blows (a cut does part of its blow, a strong attack all of it and a shove, and breaks a player's guard), and
 * the tells and the whoosh of each. Its turns are {@link FoeFight}'s, its guard {@link FoeGuard}'s.
 * <p>
 * Zombies (husks, zombie villagers and drowned too), skeletons and strays, and vindicators fight this way with whatever
 * sword or axe is in their main hand (another mod's too, and one they picked up); with anything else, or nothing, they
 * fight as before. Mobs get their blades as vanilla gives them (the card's recommended answer). Since 0.34.0 the Nether's
 * too: wither skeletons with their stone swords, zombified piglins and piglins with golden ones, brutes with golden axes,
 * whoever they fight (each other and hoglins too, the card's answer).
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID)
public final class FoeArms {
    /** The armed blow being dealt now: whose, how much of its blow it does, and whether it is a strong attack. */
    @Nullable private static LivingEntity blowing;
    private static double blowShare = 1.0;
    private static boolean blowStrong;

    /** Each armed move, blow and guard written to the log as it happens ({@code ER_FOES_TRACE} set: the test rig's fights). */
    public static final boolean TRACE = System.getenv("ER_FOES_TRACE") != null;

    private FoeArms() {}

    static void trace(LivingEntity who, String what, Object... args) {
        ExplorationRemix.LOGGER.info("[armed] t{} {} {}: {}", who.level().getGameTime(), who.getType().getDescriptionId().replace("entity.minecraft.", ""),
                who.getId(), String.format(java.util.Locale.ROOT, what, args));
    }

    static boolean on() { return read(true, () -> ERConfig.INSTANCE.foesArmed.get()); }

    /** Whether a mob with a sword guards (blocks and parries); its cuts and thrusts come either way. */
    static boolean guards() { return read(true, () -> ERConfig.INSTANCE.foesArmedGuard.get()); }

    private static boolean read(boolean fallback, java.util.function.Supplier<Boolean> s) {
        try {
            return s.get();
        } catch (IllegalStateException notLoaded) {
            return fallback;
        }
    }

    /** The blade {@code mob} fights with now, or null: it fights as its kind does without one. */
    @Nullable
    public static ArmedRules.Style style(Mob mob) {
        FoeKind k = FoeKind.of(mob);
        if (k == null || !k.armed || !on() || !Foes.enabled(k)) return null;
        return style(mob.getMainHandItem());
    }

    /** A sword (any mod's, or anything that sweeps as one) or an axe; anything else is no blade. */
    @Nullable
    public static ArmedRules.Style style(ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.getItem() instanceof SwordItem || s.canPerformAction(ToolActions.SWORD_SWEEP)) return ArmedRules.Style.SWORD;
        if (s.getItem() instanceof AxeItem) return ArmedRules.Style.AXE;
        return null;
    }

    // ------------------------------------------------------------------------------------------------ blows

    /**
     * {@code mob}'s {@code move} lands on {@code t}: vanilla's blow (a raised guard parries, blocks, or for a strong
     * attack breaks under it, see combat.guard), a cut at part of its strength; a strong attack that lands shoves too.
     */
    static boolean blow(Mob mob, LivingEntity t, FoeMove move) {
        LivingEntity before = blowing;
        double share = blowShare;
        boolean strong = blowStrong;
        blowing = mob;
        blowShare = ArmedRules.damage(move);
        blowStrong = ArmedRules.strong(move);
        boolean hit;
        try {
            hit = mob.doHurtTarget(t);
        } finally {
            blowing = before;
            blowShare = share;
            blowStrong = strong;
        }
        if (hit && ArmedRules.strong(move) && t.isAlive()) shove(mob, t);
        if (TRACE) trace(mob, "%s blow on %s: %s, health now %.2f", move, t.getName().getString(), hit ? "hit" : "no hit", t.getHealth());
        return hit;
    }

    /** Whether the blow {@code e} is dealing now is a strong attack (a player's guard breaks under it). */
    public static boolean strongBlow(LivingEntity e) { return blowing == e && blowStrong; }

    /** A cut does part of the mob's blow (before any guard takes its share). */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent e) {
        if (blowing == null || e.getSource().getEntity() != blowing || e.getSource().getDirectEntity() != blowing) return;
        if (TRACE) trace(blowing, "blow of %.2f, %.0f%% of it", e.getAmount(), blowShare * 100.0);
        e.setAmount((float) (e.getAmount() * blowShare));
    }

    /** What a blow from or on an armed mob came to in the end (before armour), for the trace. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurtTrace(LivingHurtEvent e) {
        if (!TRACE) return;
        if (e.getSource().getEntity() instanceof Mob m && style(m) != null) trace(m, "dealt %.2f to %s", e.getAmount(), e.getEntity().getName().getString());
        else if (e.getEntity() instanceof Mob m && style(m) != null) trace(m, "took %.2f", e.getAmount());
    }

    /** A strong attack's shove, on top of the blow's own knockback. */
    private static void shove(Mob mob, LivingEntity t) {
        t.knockback(ArmedRules.STRONG_PUSH, mob.getX() - t.getX(), mob.getZ() - t.getZ());
        t.hurtMarked = true;
        // a player's game hears of a push a tick late otherwise, and with half of it gone
        if (t instanceof ServerPlayer p && p.connection != null) p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    // ------------------------------------------------------------------------------------------------ tells

    /**
     * {@code m} winds up {@code move} for {@code ticks}. A cut: a short rush stretched to its wind-up, its voice only on
     * a chain's first ({@code first}). A strong attack: its voice, the charge a player's strong attack makes, the rush,
     * and a glint on the blade (unless the server turned glints off).
     */
    static void tell(Mob m, FoeMove move, int ticks, boolean first) {
        if (!(m.level() instanceof ServerLevel l)) return;
        float stretch = Mth.clamp(10.0F / Math.max(1, ticks), 0.6F, 1.6F);
        boolean strong = ArmedRules.strong(move);
        if (first || strong) {
            SoundEvent voice = Foes.voice(m, move);
            if (voice != null) l.playSound(null, m.getX(), m.getEyeY(), m.getZ(), voice, SoundSource.HOSTILE, strong ? 1.15F : 0.9F,
                    Foes.voicePitch(m, move) * (0.95F + m.getRandom().nextFloat() * 0.1F));
        }
        l.playSound(null, m.getX(), m.getEyeY(), m.getZ(), ERSounds.FOE_WINDUP.get(), SoundSource.HOSTILE, strong ? 0.9F : 0.55F, stretch);
        if (!strong) return;
        Vec3 at = blade(m, move);
        l.playSound(null, at.x, at.y, at.z, ERSounds.SWING_CHARGE.get(), SoundSource.HOSTILE, 0.8F, move == FoeMove.HEAVE ? 0.8F : 0.95F);
        if (Foes.glint()) RuneFx.windup(l, at, m.getViewVector(1.0F), 0.85F);
    }

    /** The blade's whoosh as {@code m} strikes with {@code move}, as a player's swing of it sounds. */
    static void whoosh(Mob m, FoeMove move) {
        SoundEvent s;
        float volume = 0.8F, pitch = 1.0F;
        switch (move) {
            case THRUST -> s = ERSounds.SWING_THRUST.get();
            case HEAVE -> {
                s = ERSounds.SWING_HEAVY.get();
                volume = 1.0F;
                pitch = 0.78F;
            }
            case HACK -> {
                s = ERSounds.SWING_HEAVY.get();
                volume = 0.75F;
            }
            default -> {
                s = ERSounds.SWING_LIGHT.get();
                volume = 0.7F;
            }
        }
        m.level().playSound(null, m.getX(), m.getEyeY() - 0.3, m.getZ(), s, SoundSource.HOSTILE, volume, pitch * (0.92F + m.getRandom().nextFloat() * 0.16F));
    }

    /** A heave that found nothing: the axe bites into the ground before {@code m}, in a puff of what it stands on. */
    static void bite(Mob m) {
        if (!(m.level() instanceof ServerLevel l) || !m.onGround()) return;
        Vec3 flat = Vec3.directionFromRotation(0.0F, m.getYRot());
        Vec3 at = m.position().add(flat.scale(m.getBbWidth() * 0.5 + 1.0)).add(0.0, 0.05, 0.0);
        BlockPos below = BlockPos.containing(at.x, m.getY() - 0.2, at.z);
        BlockState ground = l.getBlockState(below);
        if (ground.isAir()) {
            below = m.getOnPos();
            ground = l.getBlockState(below);
        }
        SoundEvent crack = ground.isAir() ? SoundEvents.STONE_BREAK : ground.getSoundType(l, below, m).getBreakSound();
        RuneFx.smash(l, at, flat, 0.35F, crack, Block.getId(ground), m.getId());
    }

    /** About where {@code m}'s blade is as it holds it for {@code move}: drawn back at its hip, up over its head, or before it. */
    static Vec3 blade(Mob m, FoeMove move) {
        float yaw = m.yBodyRot * Mth.DEG_TO_RAD;
        // its front is (-sin, cos), its right (-cos, -sin)
        Vec3 front = new Vec3(-Mth.sin(yaw), 0.0, Mth.cos(yaw)), right = new Vec3(-Mth.cos(yaw), 0.0, -Mth.sin(yaw));
        double side = m.getMainArm() == HumanoidArm.LEFT ? -1.0 : 1.0, h = m.getBbHeight();
        return switch (move) {
            case THRUST -> m.position().add(0.0, h * 0.5, 0.0).add(right.scale(0.42 * side)).add(front.scale(-0.15));
            case HEAVE -> m.position().add(0.0, h * 1.12, 0.0).add(front.scale(-0.1));
            default -> m.position().add(0.0, h * 0.62, 0.0).add(right.scale(0.2 * side)).add(front.scale(0.45));
        };
    }
}
