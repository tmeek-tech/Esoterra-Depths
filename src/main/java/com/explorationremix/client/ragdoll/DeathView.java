package com.explorationremix.client.ragdoll;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERClientConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;

/**
 * The death view (2026-12-03, Taran's card: the view pulls back to watch your body until you respawn): as you die the
 * camera eases out of your eyes to a little behind and above your body and stays on it as it falls and lies, turning
 * slowly round it, kept out of the rock as vanilla's third-person camera is. No hand, no crosshair, and none of
 * vanilla's sideways roll of a dead player's view. It ends when you respawn.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class DeathView {
    private DeathView() {}

    /** Implemented by the camera (mixin.client.CameraMixin): at {@code at}, looking {@code yaw pitch}, the player's body drawn or not. */
    public interface Placeable {
        void explorationremix$placeOutside(Vec3 at, float yaw, float pitch, boolean drawn);
    }

    /** How far behind the body the view settles (blocks), how high over it, and how far down it looks then. */
    static final double BACK = 3.4, UP = 1.6;
    /** Ticks the view takes to pull back. */
    static final float EASE = 28.0F;
    /** How fast it turns round the body once it is out (degrees a tick: a full turn in about three minutes). */
    static final float TURN = 0.1F;
    /** How far from where the eyes were the view must be before this player's own body is drawn (blocks): nearer, it fills the view. */
    static final double CLEAR = 1.2;
    /**
     * How far over the body the view looks once out (degrees): the body lies in the lower part of the screen, under the
     * death screen's buttons rather than behind them (at the usual field of view, about three quarters of the way down).
     */
    static final float FRAME = 17.0F;

    /** Ticks since this player died, or -1 while they live. */
    private static int dead = -1;
    private static Vec3 eye = Vec3.ZERO;
    private static float yaw0, pitch0;
    /** Where the view looks (the body's middle), followed smoothly. */
    @Nullable private static Vec3 aim;
    private static long lastFrame;
    /** The view is still within {@link #CLEAR} of where the eyes were. */
    private static boolean near;

    static boolean on() {
        try {
            return ERClientConfig.INSTANCE.deathView.get();
        } catch (IllegalStateException ex) {
            return true;
        }
    }

    /** Whether the view is on this player's body now. */
    public static boolean active() {
        return dead >= 0;
    }

    /** Whether the view has only just left this player's eyes: their own body isn't drawn yet (it would fill the view). */
    public static boolean near() {
        return dead >= 0 && near;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || p.isAlive() || !on() || p.isSpectator()) {
            dead = -1;
            aim = null;
            near = false;
            return;
        }
        if (mc.isPaused()) return;
        if (dead < 0) {
            dead = 0;
            eye = p.getEyePosition(1.0F);
            yaw0 = p.getYRot();
            pitch0 = p.getXRot();
            aim = null;
        } else {
            dead++;
        }
    }

    /** The camera has been set up for this frame: while this player is dead it is moved to watch their body. */
    public static void camera(Camera cam, float pt) {
        if (dead < 0) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        Level level = mc.level;
        if (p == null || level == null || !(cam instanceof Placeable place)) return;
        Vec3 body = PlayerBodies.own(p.getUUID(), pt);
        if (body == null) body = p.getPosition(pt).add(0.0, 0.3, 0.0);
        long now = System.nanoTime();
        double dt = lastFrame == 0L ? 0.05 : Math.min(0.1, (now - lastFrame) / 1.0E9);
        lastFrame = now;
        if (aim == null) aim = body;
        else aim = aim.lerp(body, 1.0 - Math.exp(-dt * 7.0));
        float t = Math.min(1.0F, (dead + pt) / EASE);
        // out of the eyes at once, slowing as it comes to its place (eased in, it lingered in the falling head)
        double s = 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t);
        // from behind where the player faced, turning slowly round once out
        float turn = yaw0 + Math.max(0.0F, dead + pt - EASE) * TURN;
        double yr = Math.toRadians(turn);
        Vec3 back = new Vec3(Math.sin(yr) * BACK, UP, -Math.cos(yr) * BACK);
        double len = back.length();
        Vec3 out = back.scale(1.0 / len);
        double reach = clear(level, aim, out, len, p);
        Vec3 want = aim.add(out.scale(reach));
        Vec3 at = eye.lerp(want, s);
        near = at.distanceToSqr(eye) < CLEAR * CLEAR;
        Vec3 look = aim.subtract(at);
        float lookYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float lookPitch = (float) -Math.toDegrees(Math.atan2(look.y, Math.sqrt(look.x * look.x + look.z * look.z))) - FRAME;
        if (look.lengthSqr() < 1.0E-4) {
            lookYaw = yaw0;
            lookPitch = pitch0;
        }
        float yaw = yaw0 + Mth.wrapDegrees(lookYaw - yaw0) * (float) s;
        float pitch = Mth.lerp((float) s, pitch0, lookPitch);
        place.explorationremix$placeOutside(at, yaw, pitch, !near);
    }

    /** How far the view can be from {@code from} along {@code dir} (up to {@code most}) before the rock: as vanilla's own. */
    private static double clear(Level level, Vec3 from, Vec3 dir, double most, LocalPlayer p) {
        double d = most;
        for (int i = 0; i < 8; i++) {
            double fx = ((i & 1) * 2 - 1) * 0.1, fy = ((i >> 1 & 1) * 2 - 1) * 0.1, fz = ((i >> 2 & 1) * 2 - 1) * 0.1;
            Vec3 a = from.add(fx, fy, fz), b = a.add(dir.scale(most));
            HitResult hit = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
            if (hit.getType() != HitResult.Type.MISS) d = Math.min(d, hit.getLocation().distanceTo(a));
        }
        return Math.max(0.3, d - 0.15);
    }

    @SubscribeEvent
    public static void hand(RenderHandEvent e) {
        if (dead >= 0) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void crosshair(RenderGuiOverlayEvent.Pre e) {
        if (dead >= 0 && e.getOverlay().id().equals(VanillaGuiOverlay.CROSSHAIR.id())) e.setCanceled(true);
    }

    /** Vanilla rolls a dead player's view onto its side as they fall: the view on the body stays level. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void roll(ViewportEvent.ComputeCameraAngles e) {
        if (dead < 0) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        float f = Math.min(p.deathTime + (float) e.getPartialTick(), 20.0F);
        e.setRoll(e.getRoll() - (40.0F - 8000.0F / (f + 200.0F)));
    }
}
