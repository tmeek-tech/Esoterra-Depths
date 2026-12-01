package com.explorationremix.combat.swing;

import com.explorationremix.combat.CombatEvents;
import com.explorationremix.combat.Poise;
import com.explorationremix.rune.cast.RuneHits;
import com.explorationremix.rune.effect.RuneFx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * An axe's jump attack coming down, on the server (Taran 2026-12-01: "Let axes do a heavy jump attack"). Its blow on the
 * creature in front is dealt as any swing's ({@link Swordplay}); then the shockwave runs out from where the axe met the
 * ground ({@link SlamRules}): every creature standing within its reach, in sight of that spot and not the one the blow
 * struck, takes a share of the blow (a player's melee hit: armour counts, and a kill drops what a player's kill drops),
 * is thrown up and away from the axe (into a wall hard enough, it is slammed, as any creature a player knocks back), and
 * any strike it was winding up is stopped. The shockwave comes whether or not the blow struck anything; it breaks no
 * blocks. Everyone near sees the ground heave and hears it ({@link RuneFx#heave}).
 */
public final class AxeSlam {
    /** A creature in the shockwave: its body, the box of it nearest the axe (a Skein's section), how far that is (blocks, flat). */
    record Caught(LivingEntity body, Entity box, double dist) {}

    /** The creature a shockwave hit is being dealt to now, and by whom (CombatEvents reads it for the hit's poise). */
    @Nullable private static LivingEntity hitting;
    @Nullable private static ServerPlayer hitter;

    private AxeSlam() {}

    /** Whether the hit {@code t} is taking now is {@code p}'s slam's shockwave. */
    public static boolean hitting(ServerPlayer p, LivingEntity t) { return hitting == t && hitter == p; }

    /**
     * {@code p}'s slam comes down, after a drop of {@code drop} blocks: its blow has been dealt, to the creatures (root ids)
     * in {@code struck}.
     */
    static void land(ServerPlayer p, ServerLevel level, double drop, Set<Integer> struck) {
        double groundY = p.getY();
        Vec3 at = where(p, level, groundY);
        double radius = SlamRules.radius(drop);
        BlockPos below = BlockPos.containing(at.x, groundY - 0.2, at.z);
        BlockState ground = level.getBlockState(below);
        if (ground.isAir()) {
            below = p.getOnPos();
            ground = level.getBlockState(below);
        }
        SoundEvent crack = ground.isAir() ? SoundEvents.STONE_BREAK : ground.getSoundType(level, below, p).getBreakSound();
        Vec3 look = p.getLookAngle();
        RuneFx.heave(level, at.add(0.0, 0.05, 0.0), new Vec3(look.x, 0.0, look.z), radius, SlamRules.strength(!struck.isEmpty(), drop), crack,
                Block.getId(ground), p.getId());
        for (Caught c : caught(p, level, at, groundY, radius, struck)) strike(p, c, at, radius, drop);
    }

    /**
     * Where the axe meets the ground: {@link SlamRules#AHEAD} in front of {@code p}, on the ground they came down on; at
     * their feet if a wall stands there (they slammed facing it).
     */
    static Vec3 where(ServerPlayer p, ServerLevel level, double groundY) {
        Vec3 look = p.getLookAngle();
        Vec3 flat = new Vec3(look.x, 0.0, look.z);
        Vec3 feet = new Vec3(p.getX(), groundY, p.getZ());
        if (flat.lengthSqr() < 1.0E-4) return feet;
        Vec3 at = feet.add(flat.normalize().scale(SlamRules.AHEAD));
        BlockPos in = BlockPos.containing(at.x, groundY + 0.5, at.z);
        return level.getBlockState(in).getCollisionShape(level, in).isEmpty() ? at : feet;
    }

    /**
     * The creatures the shockwave reaches, nearest first and at most {@link SlamRules#MOST}: any the player's runes may
     * strike (no pets, villagers or golems; other players only where runes may hurt them), within {@code radius} on the
     * flat of {@code at}, standing on the ground at {@code groundY} (or a step off it, or no more than a hop up), seen
     * from just over the spot, and not among {@code struck}.
     */
    static List<Caught> caught(ServerPlayer p, ServerLevel level, Vec3 at, double groundY, double radius, Set<Integer> struck) {
        AABB area = new AABB(at.x - radius - 1.0, groundY - SlamRules.BELOW - 0.5, at.z - radius - 1.0,
                at.x + radius + 1.0, groundY + SlamRules.ABOVE + 2.5, at.z + radius + 1.0);
        Vec3 from = new Vec3(at.x, groundY + 0.6, at.z);
        Map<LivingEntity, Caught> best = new LinkedHashMap<>();
        for (Entity e : level.getEntities(p, area, e -> RuneHits.canHit(p, e))) {
            LivingEntity b = RuneHits.body(e);
            if (b == null || b == p || struck.contains(b.getId())) continue;
            AABB box = e.getBoundingBox();
            double dx = Math.max(0.0, Math.max(box.minX - at.x, at.x - box.maxX));
            double dz = Math.max(0.0, Math.max(box.minZ - at.z, at.z - box.maxZ));
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > radius) continue;
            if (!SlamRules.caught(box.minY - groundY, b.onGround() || b.isPassenger())) continue;
            Vec3 to = new Vec3(Mth.clamp(at.x, box.minX, box.maxX), box.minY + Math.min(0.6, box.getYsize() * 0.5), Mth.clamp(at.z, box.minZ, box.maxZ));
            if (!RuneHits.clear(level, from, to, p)) continue;
            Caught c = best.get(b);
            if (c == null || d < c.dist()) best.put(b, new Caught(b, e, d));
        }
        List<Caught> out = new ArrayList<>(best.values());
        out.sort(Comparator.comparingDouble(Caught::dist));
        return out.size() > SlamRules.MOST ? new ArrayList<>(out.subList(0, SlamRules.MOST)) : out;
    }

    /**
     * One creature in the shockwave: its share of the slam's blow (the axe's own damage with its enchantments' bonus for
     * that creature, as the blow's, times the slam's), through the box nearest the axe; then thrown off, and its strike
     * stopped. Like a rune's hit it never waits out the creature's hurt immunity and gives it none.
     */
    private static void strike(ServerPlayer p, Caught c, Vec3 at, double radius, double drop) {
        LivingEntity t = c.body();
        if (!t.isAlive()) return;
        double k = SlamRules.out(c.dist(), radius);
        float base = (float) p.getAttributeValue(Attributes.ATTACK_DAMAGE) + EnchantmentHelper.getDamageBonus(p.getMainHandItem(), t.getMobType());
        float amount = base * Poise.jumpDamage(drop, true) * SlamRules.share(k);
        if (amount <= 0.0F) return;
        Vec3 v0 = t.getDeltaMovement();
        int immunity = t.invulnerableTime;
        t.invulnerableTime = 0;
        boolean ok;
        hitting = t;
        hitter = p;
        try {
            ok = c.box().hurt(p.damageSources().playerAttack(p), amount);
        } finally {
            hitting = null;
            hitter = null;
        }
        t.invulnerableTime = immunity;
        // the hurt's own knockback (away from the player) is replaced by the throw (away from the axe)
        t.setDeltaMovement(v0);
        if (!ok) return;
        p.setLastHurtMob(t);
        throwOff(t, at, k);
        if (t.isAlive()) CombatEvents.stopStrike(p, t);
    }

    /** Thrown up and away from where the axe struck, {@code k} of the way out, less as it shrugs off a knockback. */
    private static void throwOff(LivingEntity t, Vec3 at, double k) {
        double resist = t.getAttributes().hasAttribute(Attributes.KNOCKBACK_RESISTANCE) ? t.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) : 0.0;
        double s = Math.max(0.0, 1.0 - resist);
        if (s <= 0.0) return;
        Vec3 away = new Vec3(t.getX() - at.x, 0.0, t.getZ() - at.z);
        away = away.lengthSqr() < 1.0E-4 ? Vec3.ZERO : away.normalize();
        Vec3 v = t.getDeltaMovement();
        double out = SlamRules.throwOut(k) * s;
        t.setDeltaMovement(away.x * out + v.x * 0.2, Math.max(v.y, SlamRules.throwUp(k) * s), away.z * out + v.z * 0.2);
        t.hurtMarked = true;
    }
}
