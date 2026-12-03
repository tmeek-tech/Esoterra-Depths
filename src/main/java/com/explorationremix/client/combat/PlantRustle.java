package com.explorationremix.client.combat;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.combat.foes.FoeMove;
import com.explorationremix.combat.swing.BladePath;
import com.explorationremix.combat.swing.BladePlants;
import com.explorationremix.combat.swing.SwingKind;
import com.explorationremix.combat.swing.WeaponProfile;
import com.explorationremix.config.ERClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The plants a blade passes through rustle (Taran 2026-12-03; the cards: a few bits of leaf fly off along the blade's
 * path with a quiet rustle and the plant stays whole, and armed mobs' blades do it too). Each cut is followed across the
 * view of whoever swings it ({@link BladePath}) out to its reach; where it crosses a plant ({@link BladePlants}) a few
 * bits of that plant fly off the way the blade was going, and the first plant it crossed gives its own soft hit sound
 * (a second kind of plant, its own too, quieter). Rock stops the blade: nothing behind a wall rustles. Each game works it
 * out for itself from where the swinger looks, so everyone near sees the same plants stir; nothing is sent.
 */
public final class PlantRustle {
    private PlantRustle() {}

    /** Turns along a cut, and the most plants one cut stirs, and bits it throws (with every particle on). */
    static final int SAMPLES = 13, MOST_PLANTS = 10, MOST_BITS = 26;
    /** The blade starts this far out from the eye (the arm and the hilt come before it). */
    static final double FROM = 0.6;
    /** How far a strong attack's thrust carries on in its lunge (blocks), over its reach. */
    static final double LUNGE = 1.5;
    /** An armed mob's blade reaches this far from its eye; its thrust as far again as its lunge. */
    static final double FOE_REACH = 2.6, FOE_LUNGE = 1.0;
    /** A cut farther than this from the camera stirs nothing anyone would see (blocks; as vanilla culls particles). */
    static final double SEEN = 32.0;

    /** Rig runs only ({@code ER_RUSTLE_TRACE} in the game's environment): each cut's plants, and each press on a plant, logged. */
    static final boolean TRACE = System.getenv("ER_RUSTLE_TRACE") != null;

    /** A plant the blade crossed: where, what, the point it went in, and which way the blade was going. */
    record Crossing(BlockPos pos, BlockState state, Vec3 at, Vec3 way) {}

    /** A player's swing landing ({@code reach} its reach): this game's own player's, or another's the server told of. */
    public static void player(Player p, SwingKind kind, int combo, WeaponProfile w, double reach) {
        BladePath.Cut cut = BladePath.of(kind, combo, w);
        double cone = switch (kind) {
            case STRONG -> w.strongCone();
            case JUMP -> w.jumpCone();
            default -> w.lightCone();
        };
        cut(p.level(), p.getEyePosition(), p.getYRot(), p.getXRot(), p.getMainArm() == HumanoidArm.LEFT, cut, cone,
                cut == BladePath.Cut.THRUST ? reach + LUNGE : reach);
    }

    /** An armed mob's blow coming (the strike of {@code move}): its blade's cut in front of it. */
    public static void foe(LivingEntity mob, FoeMove move) {
        BladePath.Cut cut = switch (move) {
            case SLASH -> BladePath.Cut.SLASH;
            case BACKHAND -> BladePath.Cut.BACKHAND;
            case THRUST -> BladePath.Cut.THRUST;
            case HACK, HEAVE, CHOP -> BladePath.Cut.CHOP;
            default -> null;
        };
        if (cut == null) return;
        double cone = cut == BladePath.Cut.CHOP ? 30.0 : 35.0;
        cut(mob.level(), mob.getEyePosition(), mob.getYHeadRot(), mob.getXRot(), mob.getMainArm() == HumanoidArm.LEFT, cut, cone,
                cut == BladePath.Cut.THRUST ? FOE_REACH + FOE_LUNGE : FOE_REACH);
    }

    /**
     * A blade's cut from {@code eye} looking at {@code yaw}, {@code pitch}, out to {@code reach}; {@code lefty}, swung
     * from the left hand (the sweep goes the other way): the plants it crosses rustle.
     */
    static void cut(Level level, Vec3 eye, float yaw, float pitch, boolean lefty, BladePath.Cut cut, double cone, double reach) {
        Minecraft mc = Minecraft.getInstance();
        if (!level.isClientSide || !ERClientConfig.INSTANCE.plantRustle.get()) return;
        if (mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(eye) > SEEN * SEEN) return;
        double[][] turns = BladePath.turns(cut, cone, cut == BladePath.Cut.THRUST ? 7 : SAMPLES);
        Vec3[] dirs = new Vec3[turns.length];
        for (int i = 0; i < turns.length; i++) {
            if (lefty) turns[i][0] = -turns[i][0];
            dirs[i] = BladePath.direction(yaw, pitch, turns[i]);
        }
        Map<BlockPos, Crossing> crossed = new LinkedHashMap<>();
        for (int i = 0; i < dirs.length && crossed.size() < MOST_PLANTS; i++) {
            trace(level, eye.add(dirs[i].scale(FROM)), eye.add(dirs[i].scale(reach)), BladePath.going(cut, dirs, i), crossed);
        }
        if (TRACE) {
            ExplorationRemix.LOGGER.info("[rustle] {} cut {} cone {} reach {}: {} plant(s) {}", String.format("%.1f %.1f %.1f", eye.x, eye.y, eye.z), cut,
                    Math.round(cone), String.format("%.2f", reach), crossed.size(),
                    crossed.values().stream().map(c -> net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(c.state().getBlock()) + "@" + c.pos().toShortString()).toList());
        }
        if (crossed.isEmpty()) return;
        RandomSource r = level.random;
        float amount = amount(mc);
        if (amount > 0.0F) {
            int each = Math.max(1, Math.min(3, Math.round(MOST_BITS * amount / crossed.size())));
            for (Crossing c : crossed.values()) bits(mc, c, Math.max(1, Math.round(each * (0.75F + r.nextFloat() * 0.5F))), r);
        }
        rustle(level, crossed, r);
    }

    /**
     * Along the blade from {@code from} to {@code to}: each plant it goes into (once), up to the first thing solid, which
     * stops it.
     */
    private static void trace(Level level, Vec3 from, Vec3 to, Vec3 way, Map<BlockPos, Crossing> crossed) {
        BlockGetter.traverseBlocks(from, to, level, (l, pos) -> {
            BlockState st = l.getBlockState(pos);
            if (st.isAir()) return null;
            VoxelShape solid = st.getCollisionShape(l, pos);
            if (!solid.isEmpty()) return solid.clip(from, to, pos) != null ? Boolean.TRUE : null;
            if (crossed.size() >= MOST_PLANTS || crossed.containsKey(pos) || !BladePlants.passes(st, l, pos)) return null;
            VoxelShape shape = st.getShape(l, pos);
            BlockHitResult hit = shape.isEmpty() ? null : shape.clip(from, to, pos);
            if (hit != null) {
                BlockPos at = pos.immutable();
                crossed.put(at, new Crossing(at, st, hit.getLocation(), way));
            }
            return null;
        }, l -> Boolean.FALSE);
    }

    /** {@code n} bits of the plant crossed at {@code c}, thrown off the way the blade went, a little up, and falling. */
    private static void bits(Minecraft mc, Crossing c, int n, RandomSource r) {
        BlockParticleOption kind = new BlockParticleOption(ParticleTypes.BLOCK, c.state()).setPos(c.pos());
        AABB box = c.state().getShape(mc.level, c.pos()).bounds().move(c.pos());
        for (int i = 0; i < n; i++) {
            double x = clamp(c.at().x + (r.nextDouble() - 0.5) * 0.35, box.minX + 0.02, box.maxX - 0.02);
            double y = clamp(c.at().y + (r.nextDouble() - 0.5) * 0.3, box.minY + 0.02, box.maxY - 0.02);
            double z = clamp(c.at().z + (r.nextDouble() - 0.5) * 0.35, box.minZ + 0.02, box.maxZ - 0.02);
            Particle bit = mc.particleEngine.createParticle(kind, x, y, z, 0.0, 0.0, 0.0);
            if (bit == null) continue;
            double speed = 0.1 + r.nextDouble() * 0.12;
            bit.setParticleSpeed(c.way().x * speed + (r.nextDouble() - 0.5) * 0.05, c.way().y * speed * 0.6 + 0.05 + r.nextDouble() * 0.08,
                    c.way().z * speed + (r.nextDouble() - 0.5) * 0.05);
            bit.scale(1.0F + r.nextFloat() * 0.45F);
            bit.setLifetime(10 + r.nextInt(14));
        }
    }

    /**
     * The rustle: the first plant crossed gives its own hit sound (grass its grass, a vine its vine), a little louder for
     * more plants; another kind of plant crossed too, its own, quieter.
     */
    private static void rustle(Level level, Map<BlockPos, Crossing> crossed, RandomSource r) {
        SoundType first = null;
        int played = 0;
        for (Crossing c : crossed.values()) {
            SoundType s = c.state().getSoundType(level, c.pos(), null);
            if (s == first) continue;
            float volume = (first == null ? 0.32F + 0.05F * Math.min(5, crossed.size()) : 0.22F) * (s.getVolume() + 1.0F) * 0.5F;
            level.playLocalSound(c.at().x, c.at().y, c.at().z, s.getHitSound(), SoundSource.BLOCKS, volume,
                    s.getPitch() * (1.05F + r.nextFloat() * 0.2F), false);
            if (first == null) first = s;
            if (++played >= 2) break;
        }
    }

    /** How many bits, by the game's particle setting: all, half, or a few. */
    private static float amount(Minecraft mc) {
        ParticleStatus s = mc.options.particles().get();
        return s == ParticleStatus.ALL ? 1.0F : s == ParticleStatus.DECREASED ? 0.5F : 0.15F;
    }

    private static double clamp(double v, double lo, double hi) { return lo > hi ? (lo + hi) * 0.5 : Math.max(lo, Math.min(hi, v)); }
}
