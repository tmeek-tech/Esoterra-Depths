package com.explorationremix.entity;

import com.explorationremix.combat.swing.BladePlants;
import com.explorationremix.combat.swing.SlamRules;
import com.explorationremix.config.ERClientConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The ground heaving round an axe's slam (2026-12-01; its numbers are {@link SlamRules}'): the top blocks of the floor
 * round where the axe met it jump up and settle again in a ring running out to the shockwave's edge, each tilted with
 * its side nearer the axe leading, and as the ring passes each one it throws up a puff of its own dust and now and then
 * a chip of it (under water, bubbles). Made on each client that sees the slam ({@code client.rune.fx.RuneFxClient}),
 * never on the server, never saved and never sent; its renderer ({@code client.render.GroundHeaveRenderer}) draws the
 * moving blocks, which in the world never move. A common class all the same (its type is registered on both sides),
 * naming no client type.
 */
public class GroundHeave extends Entity {
    /**
     * One block of the floor that jumps: where it is and what; a thin layer lying on it that rises with it (snow, a
     * carpet), if any; how far it is (blocks, on the flat) from where the axe struck; how high it jumps at its highest;
     * the way out from the axe (unit, on the flat; none at the axe); and whether water lies over it.
     */
    public record Lift(BlockPos pos, BlockState state, @Nullable BlockState cover, float dist, float top, float outX, float outZ, boolean wet) {}

    /** The blocks of the floor that jump: every one the ring crosses, nearest the axe first. */
    private List<Lift> lifts = Collections.emptyList();
    private float radius = 1.0F;
    private AABB box = new AABB(0, 0, 0, 0, 0, 0);
    /** Gone after this many ticks: the ring has run out and the last block has settled. */
    private int life = 1;

    public GroundHeave(EntityType<? extends GroundHeave> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /**
     * Lays the heave out round {@code at} (where the axe met the ground, just over it) for a shockwave {@code radius}
     * blocks across, at {@code strength} (0 to 1): in each column whose middle the ring reaches, the top block of the
     * floor on the ground there or a step off it, open to the air (or water) above or under no more than a thin layer;
     * not one walled in, and not one the game draws other than by its model (a chest, say).
     */
    public void start(Vec3 at, double radius, float strength) {
        setPos(at.x, at.y, at.z);
        xo = xOld = at.x;
        yo = yOld = at.y;
        zo = zOld = at.z;
        this.radius = (float) Math.max(0.5, radius);
        Level level = level();
        int base = Mth.floor(at.y - 0.1);
        int reach = Mth.ceil(radius + 0.5);
        List<Lift> found = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int bx = Mth.floor(at.x) + dx, bz = Mth.floor(at.z) + dz;
                double ox = bx + 0.5 - at.x, oz = bz + 0.5 - at.z;
                double dist = Math.sqrt(ox * ox + oz * oz);
                if (dist > radius + 0.35) continue;
                for (int y = base + 1; y >= base - 1; y--) {
                    m.set(bx, y, bz);
                    BlockState st = level.getBlockState(m);
                    if (!floor(level, m, st)) continue;
                    Lift l = lift(level, m.immutable(), st, dist, ox, oz, strength);
                    if (l != null) found.add(l);
                    break;
                }
            }
        }
        found.sort((a, b) -> Float.compare(a.dist(), b.dist()));
        lifts = List.copyOf(found);
        double r = radius + 1.5;
        box = new AABB(at.x - r, base - 1.5, at.z - r, at.x + r, base + 3.5, at.z + r);
        life = Mth.ceil(SlamRules.length(radius)) + 2;
    }

    /** The floor block {@code st} at {@code pos} as it jumps, or null if it can't: walled in, or not drawn by its model. */
    @Nullable
    private Lift lift(Level level, BlockPos pos, BlockState st, double dist, double ox, double oz, float strength) {
        if (st.getRenderShape() != RenderShape.MODEL) return null;
        BlockPos up = pos.above();
        BlockState above = level.getBlockState(up);
        BlockState cover = null;
        if (covers(level, up, above)) {
            // a thin layer on it rises with it; anything more walls it in
            VoxelShape s = above.getCollisionShape(level, up);
            if (s.max(Direction.Axis.Y) >= 0.5 || above.getRenderShape() != RenderShape.MODEL) return null;
            BlockPos up2 = up.above();
            if (covers(level, up2, level.getBlockState(up2))) return null;
            cover = above;
        }
        FluidState over = level.getFluidState(cover == null ? up : up.above());
        float k = dist < 0.25 ? 0.0F : (float) (1.0 / dist);
        return new Lift(pos, st, cover, (float) dist, SlamRules.height(dist, radius, strength), (float) ox * k, (float) oz * k,
                over.is(FluidTags.WATER));
    }

    /** Something one can stand on: a block with a collision shape that comes up to at least half its height. */
    private static boolean floor(Level level, BlockPos pos, BlockState st) {
        if (st.isAir()) return false;
        VoxelShape s = st.getCollisionShape(level, pos);
        return !s.isEmpty() && s.max(Direction.Axis.Y) >= 0.5;
    }

    /** Whether a block shuts the one below off from the air: a full face on its underside. */
    private static boolean covers(Level level, BlockPos pos, BlockState st) {
        if (st.isAir()) return false;
        return Block.isFaceFull(st.getCollisionShape(level, pos), Direction.DOWN);
    }

    /** The floor's moving blocks, nearest the axe first. */
    public List<Lift> lifts() { return lifts; }

    /** Ticks since it began, with the frame's part tick: the ring's clock (held still for a dev picture). */
    public float age(float partialTick) { return devHeld >= 0.0F ? devHeld : tickCount + partialTick; }

    /** Dev pictures only (the shot driver's "! heave" step): every heave's clock held still at this, or below 0: running. */
    private static float devHeld = -1.0F;

    public static void devHold(float tau) { devHeld = tau; }

    @Override
    public void tick() {
        if (devHeld >= 0.0F && level().isClientSide) return;
        // a client's own effect: never on a server, and gone once the last block has settled
        if (!level().isClientSide || tickCount > life) {
            discard();
            return;
        }
        // the blocks the ring reached since the last tick
        float now = tickCount - 1;
        for (Lift b : lifts) {
            float t = SlamRules.reach(b.dist());
            if (t < now) continue;
            if (t >= now + 1.0F) break;
            puff(b, random);
        }
    }

    /**
     * The ring reaches block {@code b}: dust off its top in its own colour, and now and then a chip of it thrown up; a
     * plant standing on it shakes, a few bits of it thrown up and out (2026-12-03, Taran's card pick; it stays whole).
     */
    private void puff(Lift b, RandomSource r) {
        Level level = level();
        BlockPos p = b.pos();
        double y = p.getY() + (b.cover() == null ? 1.02 : 1.15);
        double near = 1.0 - Math.min(1.0, b.dist() / radius);
        shake(level, b, b.cover() == null ? p.above() : p.above(2), near, r);
        if (b.wet()) {
            for (int i = 0; i < 1 + r.nextInt(2); i++) {
                level.addParticle(ParticleTypes.BUBBLE, p.getX() + r.nextDouble(), y + 0.05, p.getZ() + r.nextDouble(), b.outX() * 0.05,
                        0.08 + r.nextDouble() * 0.08, b.outZ() * 0.05);
            }
            return;
        }
        BlockState face = b.cover() != null ? b.cover() : b.state();
        int rgb = face.getMapColor(level, p).col;
        Vector3f c = new Vector3f((rgb >> 16 & 255) / 255.0F, (rgb >> 8 & 255) / 255.0F, (rgb & 255) / 255.0F);
        int dust = r.nextFloat() < 0.5F + 0.4F * near ? 2 : 1;
        for (int i = 0; i < dust; i++) {
            level.addParticle(new DustParticleOptions(c, 1.0F + r.nextFloat() * 0.7F), p.getX() + r.nextDouble(), y + r.nextDouble() * 0.25,
                    p.getZ() + r.nextDouble(), b.outX() * 0.6, 0.5, b.outZ() * 0.6);
        }
        if (r.nextFloat() < 0.25F + 0.5F * near) {
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, face), p.getX() + 0.2 + r.nextDouble() * 0.6, y,
                    p.getZ() + 0.2 + r.nextDouble() * 0.6, b.outX(), 1.6, b.outZ());
        }
    }

    /** Rig runs only ({@code ER_RUSTLE_TRACE} in the game's environment): each plant the ring shakes, logged. */
    private static final boolean RING_TRACE = System.getenv("ER_RUSTLE_TRACE") != null;

    /** The plant at {@code at} on block {@code b}, if one stands there that a blade would pass: bits of it thrown up and out. */
    private static void shake(Level level, Lift b, BlockPos at, double near, RandomSource r) {
        BlockState plant = level.getBlockState(at);
        if (!BladePlants.passes(plant, level, at) || !ERClientConfig.INSTANCE.plantRustle.get()) return;
        BlockParticleOption bits = new BlockParticleOption(ParticleTypes.BLOCK, plant).setPos(at);
        int n = 1 + r.nextInt(2) + (r.nextFloat() < near ? 1 : 0);
        if (RING_TRACE) com.explorationremix.ExplorationRemix.LOGGER.info("[rustle] ring shakes {} at {}: {} bit(s)", plant.getBlock(), at.toShortString(), n);
        for (int i = 0; i < n; i++) {
            level.addParticle(bits, at.getX() + 0.2 + r.nextDouble() * 0.6, at.getY() + 0.1 + r.nextDouble() * 0.5, at.getZ() + 0.2 + r.nextDouble() * 0.6,
                    b.outX() * 0.8, 1.4, b.outZ() * 0.8);
        }
    }

    @Override
    public AABB getBoundingBoxForCulling() { return box; }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) { return d < 64.0 * 64.0; }

    @Override
    public boolean isPickable() { return false; }

    @Override
    public boolean isAttackable() { return false; }

    @Override
    public boolean isPushable() { return false; }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
