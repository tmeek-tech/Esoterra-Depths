package com.explorationremix.creature;

import com.explorationremix.mixin.accessor.LivingEntityAccessor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * (0.38.1) Whether a creature is too far from the client's camera for anything of it to be seen or heard there, so that
 * the client's tick of it can leave out what is only for the eye and the ear. The game's client ticks every creature
 * in the chunks it holds, however deep: the server sends it every one within its tracking range across, and in a
 * world eleven hundred blocks deep that is every Ember Urchin, Stilt Mantis, bat colony and firefly swarm hundreds of
 * blocks under the player as well (a walk down through the layers on the test rig: a fifth of the client's own work,
 * most of it vanilla's fluid tests and every mod's living-tick handlers, for creatures nobody could see). Only the
 * client's tick is ever cut short; the server's decides what they do and is never skipped.
 *
 * <p>Far means past where the game would draw it ({@code drawn}, its own sight range, scaled by the entity distance
 * setting as the game scales it) and {@link #MARGIN} blocks more, so a creature has its ticks again some way before it
 * can come into view; its footsteps (a few blocks) and particles (32 blocks at most) stop far nearer than that.
 */
public final class FarSight {
    private FarSight() {}

    /** Blocks past a creature's sight range before its client tick is cut short. */
    public static final double MARGIN = 32.0;

    /** The client's camera, as the client sets it (ClientSetup); none on a dedicated server. */
    public interface Eye {
        /** Where the camera is; null while it has no place yet. */
        @Nullable Vec3 at();
    }

    /** Set once by the client's setup. */
    public static volatile Eye eye;

    /**
     * Client: whether (x, y, z) is further from the camera than {@code drawn} blocks (times the entity distance setting)
     * and {@code margin} more. False with no camera (a server, or a client before its first frame).
     */
    public static boolean beyond(double x, double y, double z, double drawn, double margin) {
        return beyond(x, y, z, x, y, z, drawn, margin);
    }

    /** Client: as {@link #beyond(double, double, double, double, double)}, for the nearest point of a box. */
    public static boolean beyond(double x0, double y0, double z0, double x1, double y1, double z1, double drawn, double margin) {
        Eye e = eye;
        Vec3 p = e == null ? null : e.at();
        if (p == null) return false;
        double dx = Math.max(0.0, Math.max(x0 - p.x, p.x - x1)), dy = Math.max(0.0, Math.max(y0 - p.y, p.y - y1)),
                dz = Math.max(0.0, Math.max(z0 - p.z, p.z - z1));
        double r = drawn * Entity.getViewScale() + margin;
        return dx * dx + dy * dy + dz * dz > r * r;
    }

    /** Vanilla's sight range for an entity of its box's size (Entity.shouldRenderAtSqrDistance at a distance setting of 1). */
    public static double drawnFrom(Entity e) {
        double size = e.getBoundingBox().getSize();
        return (Double.isNaN(size) ? 1.0 : size) * 64.0;
    }

    /**
     * Client, at the start of a creature's tick: whether it is too far off to be seen or heard ({@link #beyond}, from
     * vanilla's sight range for its size), and if so, its tick for this time done: only the glide to where the server
     * last put it is kept, done at once (head and all), and a hurt flash runs out. A dying one is never cut short.
     */
    public static boolean unseen(LivingEntity e) {
        if (e.isDeadOrDying() || !beyond(e.getX(), e.getY(), e.getZ(), drawnFrom(e), MARGIN)) return false;
        LivingEntityAccessor a = (LivingEntityAccessor) e;
        if (a.er$lerpSteps() > 0) {
            e.setPos(a.er$lerpX(), a.er$lerpY(), a.er$lerpZ());
            e.setYRot((float) a.er$lerpYRot());
            e.setXRot((float) a.er$lerpXRot());
            a.er$setLerpSteps(0);
        }
        if (a.er$lerpHeadSteps() > 0) {
            e.setYHeadRot((float) a.er$lyHeadRot());
            a.er$setLerpHeadSteps(0);
        }
        if (e.hurtTime > 0) e.hurtTime--;
        return true;
    }
}
