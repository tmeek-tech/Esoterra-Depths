package com.explorationremix.client.render;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.rune.fx.GlowRender;
import com.explorationremix.creature.choir.ChoirActs;
import com.explorationremix.creature.choir.ChoirFrame;
import com.explorationremix.creature.choir.ChoirPose;
import com.explorationremix.creature.choir.HollowChoirEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;

import javax.annotation.Nullable;

/**
 * The warnings the Hollow Choir's blows draw in the world (0.22.3; the remake, 0.26.5): where each will land, and a
 * count down to when. Each is drawn from the same clock the server strikes by ({@link ChoirActs}), so a sign and its
 * blow cannot drift apart, and each is light added onto the floor in the Choir's own light blue, flat on the stone or
 * low over it: nothing here stands in the way of the view.
 * <ul>
 * <li><b>Sweep, tail.</b> The ground the blade or the tail will cross, a fan off its front or its back, with a bright
 * edge on the side it is drawn back to; a wash fills the fan from that side as the wind-up runs out, and the edge runs
 * across it as the blow is struck.
 * <li><b>Stab, slam.</b> A circle where it comes down, with a low rim of light so it shows from inside it, and a disc
 * that fills it and meets its edge the tick the blow lands.
 * <li><b>Bite.</b> A short lane off its jaw, filling to its far end.
 * <li><b>Breath.</b> The cone it draws in from, its edges on the floor, and streams of light running in to its mouth.
 * <li><b>Song.</b> A ring of light gathering under it, then each ring running out over the floor as a low wall, broken
 * off behind anything solid, as the blow is.
 * <li><b>Charge.</b> Its lane, from its chest to where it will meet a pillar or the seats, filling as it gathers itself.
 * <li><b>Bloom.</b> Every block of sculk in the bowl lit, brightening to the pulse.
 * </ul>
 *
 * <p>The light is in the corners, not in the sheet: every shape is drawn in a few strips with a strength at each corner,
 * and the game fades one into the next, so a glow is smooth however wide it is drawn.
 */
final class ChoirSigns {
    private ChoirSigns() {}

    static final ResourceLocation SHEET =
            new ResourceLocation(ExplorationRemix.MOD_ID, "textures/entity/hollow_choir/hollow_choir_signs.png");

    // the sheet's pieces (tools/hollow_choir.py, SIGN_*), in shares of its 64 pixels: the middle of its patch of plain
    // light, and its four squares of sculk veins, a hair inside each square's edge
    private static final float PX = 1 / 64F, IN = 0.02F / 64F;
    private static final float WHITE_U = 60 * PX, WHITE_V = 4 * PX;
    private static final float TILE_V0 = 24 * PX, TILE = 16 * PX;
    private static final int[] CORNER_U = {0, 0, 1, 1}, CORNER_V = {0, 1, 1, 0};

    /**
     * The colour of the light, for its red and green (its blue is all of its strength): the Choir's own light blue,
     * a shade deeper than its glow since light added onto lit stone pales, running to a paler blue only where it is at
     * its very brightest, from {@link #HOT_FROM} of full strength up.
     */
    private static final float RED = 0.50F, GREEN = 0.74F, RED_HOT = 0.80F, GREEN_HOT = 0.92F, HOT_FROM = 0.72F;

    /** Everything round is cut into the song's own slices, so a ring is broken exactly where the blow is. */
    private static final int N = ChoirActs.SLICES;
    private static final float[] COS = new float[N + 1], SIN = new float[N + 1];

    static {
        for (int i = 0; i <= N; i++) {
            double a = i * Math.PI * 2 / N;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    /** Across a ring lying on the floor, edge to edge: a bright line down its middle and a soft skirt either side. */
    private static final float[] ACROSS = {-1F, -0.36F, 0F, 0.36F, 1F}, ACROSS_LIGHT = {0F, 0.36F, 1F, 0.36F, 0F};
    /** Out along a disc, middle to edge: a faint wash and a bright leading edge, which dies away just past it. */
    private static final float[] OUT = {0F, 0.62F, 0.90F, 1F}, OUT_LIGHT = {0.10F, 0.16F, 0.42F, 1F};
    private static final float OUT_SKIRT = 0.14F;
    /** Up a wall of light, foot to top: brightest at the floor, gone at its top. */
    private static final float[] UP = {0F, 0.3F, 1F}, UP_LIGHT = {0.8F, 0.3F, 0F};

    /** A sign lies this far over the stone; a song's wall of light stands this tall, a circle's rim this tall. */
    private static final double LIFT = 0.03, WALL_H = 0.6, RIM_H = 0.9;
    /** A line of light lying on the floor: this wide either side. */
    private static final double LINE = 0.22;
    /** A fan is drawn in this many pieces round. */
    private static final int FAN = 28;
    /** The breath's streams: this many across its cone, this wide. */
    private static final int STREAMS = 9;
    private static final double STREAM_W = 0.06;

    private static final Vector3d tv = new Vector3d();

    /** Draws whatever signs the fight is showing now. (ex, ey, ez) is where the Choir is drawn, which all is measured from. */
    static void draw(HollowChoirEntity e, ChoirPose drawn, float pt, PoseStack pose, MultiBufferSource buffers,
                     double ex, double ey, double ez) {
        if (e.isDeadOrDying()) return;
        int act = e.act(), phase = e.phase(), side = e.side();
        if (!ChoirActs.blow(act) && act != ChoirActs.PHASE && act != ChoirActs.ENTER) return;
        float t = e.clock(pt);
        int w = ChoirActs.wind(act, phase);

        VertexConsumer vc = buffers.getBuffer(GlowRender.glow(SHEET));
        Matrix4f m = pose.last().pose();
        double floor = e.floorY() + 1 + LIFT - ey;
        double yr = Math.toRadians(Mth.rotLerp(pt, e.yRotO, e.getYRot()));
        double fx = -Math.sin(yr), fz = Math.cos(yr), lx = Math.cos(yr), lz = Math.sin(yr);
        // everything is drawn from where the Choir is drawn, which is (ex, ey, ez) itself
        double cx = 0, cz = 0;

        switch (act) {
            case ChoirActs.SWEEP -> {
                if (t > w + ChoirActs.SWEEP_SPAN + 3) return;
                double px = cx + fx * ChoirActs.SWEEP_AHEAD, pz = cz + fz * ChoirActs.SWEEP_AHEAD;
                double from = side * ChoirActs.SWEEP_ARC, to = -from;
                double k = Mth.clamp(t / (double) w, 0, 1);
                float light = (float) (0.35 + 0.65 * k);
                // the ground it will cross, filling from the side the blade is drawn back to
                fan(m, vc, px, floor, pz, fx, fz, lx, lz, from, to, ChoirActs.SWEEP_R0, ChoirActs.SWEEP_R1, 0.10F * light);
                fan(m, vc, px, floor + 0.004, pz, fx, fz, lx, lz, from, from + (to - from) * k * k, ChoirActs.SWEEP_R0,
                        ChoirActs.SWEEP_R1, 0.16F * light);
                arc(m, vc, px, floor + 0.008, pz, fx, fz, lx, lz, from, to, ChoirActs.SWEEP_R1, 0.55F * light);
                double edge = t <= w ? from : ChoirActs.sweepAngle(phase, side, t);
                float bright = t <= w ? light : (float) Math.max(0, 1 - (t - w - ChoirActs.SWEEP_SPAN) / 3.0);
                spoke(m, vc, px, floor + 0.012, pz, fx, fz, lx, lz, edge, ChoirActs.SWEEP_R0, ChoirActs.SWEEP_R1, bright);
            }
            case ChoirActs.TAIL -> {
                if (t > w + ChoirActs.TAIL_SPAN + 3) return;
                double px = cx - fx * ChoirActs.TAIL_BEHIND, pz = cz - fz * ChoirActs.TAIL_BEHIND;
                // its angles are off straight behind toward its left: the fan's own forward is its back
                double from = side * ChoirActs.TAIL_FROM, to = -side * ChoirActs.TAIL_TO;
                double k = Mth.clamp(t / (double) w, 0, 1);
                float light = (float) (0.35 + 0.65 * k);
                fan(m, vc, px, floor, pz, -fx, -fz, lx, lz, from, to, ChoirActs.TAIL_R0, ChoirActs.TAIL_R1, 0.10F * light);
                fan(m, vc, px, floor + 0.004, pz, -fx, -fz, lx, lz, from, from + (to - from) * k * k, ChoirActs.TAIL_R0,
                        ChoirActs.TAIL_R1, 0.16F * light);
                arc(m, vc, px, floor + 0.008, pz, -fx, -fz, lx, lz, from, to, ChoirActs.TAIL_R1, 0.55F * light);
                double edge = t <= w ? from : ChoirActs.tailAngle(phase, side, Math.min(t, w + ChoirActs.TAIL_SPAN));
                float bright = t <= w ? light : (float) Math.max(0, 1 - (t - w - ChoirActs.TAIL_SPAN) / 3.0);
                spoke(m, vc, px, floor + 0.012, pz, -fx, -fz, lx, lz, edge, ChoirActs.TAIL_R0, ChoirActs.TAIL_R1, bright);
            }
            case ChoirActs.STAB, ChoirActs.SLAM -> {
                int at = ChoirActs.strikeAt(act, phase);
                if (t > at + 6) return;
                Vec3 mk = e.mark();
                double r = act == ChoirActs.STAB ? ChoirActs.STAB_R : ChoirActs.SLAM_R;
                double mx = mk.x - ex, my = mk.y + LIFT - ey, mz = mk.z - ez;
                if (t <= at) {
                    float fill = (float) Mth.clamp(t / at, 0, 1);
                    // the circle throbs, and the throb quickens as the disc closes on it
                    float throb = 0.84F + 0.16F * Mth.sin(fill * fill * 32F);
                    ring(m, vc, mx, my, mz, r, 0.5, (0.6F + 0.4F * fill) * throb, null);
                    wall(m, vc, mx, my, mz, r, RIM_H, (0.25F + 0.55F * fill) * throb, null);
                    disc(m, vc, mx, my + 0.008, mz, r * fill, 0.5F + 0.5F * fill);
                } else {
                    // its landing: a flash on the stone that widens and fades
                    float flash = (float) (1 - (t - at) / 6.0);
                    ring(m, vc, mx, my, mz, r * (1 + 0.3 * (1 - flash)), 0.6, flash, null);
                    disc(m, vc, mx, my + 0.008, mz, r, flash * 0.7F);
                }
            }
            case ChoirActs.BITE -> {
                int at = ChoirActs.strikeAt(act, phase) + ChoirActs.BITE_LUNGE - 1;
                if (t > at + 2) return;
                ChoirFrame fr = drawn.frame;
                Vector3d jaw = fr.head.point(0, 4, -24, tv);
                double jx = jaw.x - ex, jz = jaw.z - ez;
                double reach = ChoirActs.BITE_REACH + ChoirActs.BITE_LUNGE_BY;
                double k = Mth.clamp(t / (double) at, 0, 1);
                double ax = Math.cos(e.aim()), as = Math.sin(e.aim());
                double dx = fx * ax + lx * as, dz = fz * ax + lz * as;
                lane(m, vc, jx, floor, jz, dx, dz, reach, ChoirActs.BITE_R, k, (float) (0.4 + 0.6 * k));
            }
            case ChoirActs.BREATH -> breath(e, drawn, t, w, m, vc, floor, ex, ey, ez, fx, fz, lx, lz);
            case ChoirActs.SONG, ChoirActs.PHASE, ChoirActs.ENTER -> song(e, act, phase, t, m, vc, floor, ex, ez);
            case ChoirActs.CHARGE -> {
                if (t > w + 4) return;
                Vec3 mk = e.mark();
                double sx = cx + fx * 3.0, sz = cz + fz * 3.0;
                double dx = mk.x - ex - sx, dz = mk.z - ez - sz, len = Math.hypot(dx, dz);
                if (len < 0.5) return;
                double k = Mth.clamp(t / (double) w, 0, 1);
                float light = t <= w ? (float) (0.35 + 0.65 * k) : (float) (1 - (t - w) / 4.0);
                lane(m, vc, sx, floor, sz, dx / len, dz / len, len, ChoirActs.CHARGE_HALF, k, light);
            }
            case ChoirActs.BLOOM -> {
                if (e.bloomTiles.isEmpty()) return;
                float light = t < w ? (float) (0.12 + 0.6 * Math.pow(t / (double) w, 2)) : (float) Math.max(0, 1 - (t - w) / 12.0);
                if (t >= w - 1 && t < w + 2) light = 1;
                if (light <= 0.004F) return;
                for (BlockPos b : e.bloomTiles) {
                    int h = Mth.murmurHash3Mixer(b.getX() * 73856093 ^ b.getZ() * 19349663);
                    tile(m, vc, b.getX() - ex, b.getY() + 1 + 0.012 - ey, b.getZ() - ez, h & 3, (h >>> 2) & 3, light);
                }
            }
            default -> { }
        }
    }

    /** The breath: its cone's edges on the floor, an arc at its reach, and streams of light running in to its mouth. */
    private static void breath(HollowChoirEntity e, ChoirPose drawn, float t, int w, Matrix4f m, VertexConsumer vc,
                               double floor, double ex, double ey, double ez, double fx, double fz, double lx, double lz) {
        double end = ChoirActs.length(ChoirActs.BREATH, e.phase());
        if (t > end) return;
        float up = (float) Mth.clamp(t / w, 0, 1), down = (float) Mth.clamp((end - t) / 8.0, 0, 1);
        float light = up * down;
        if (light <= 0.01F) return;
        Vector3d mouth = drawn.frame.head.point(0, 4, -24, tv);
        double mx = mouth.x - ex, my = mouth.y - ey, mz = mouth.z - ez;
        double a = e.aim(), ca = Math.cos(a), sa = Math.sin(a);
        // the cone's own forward and left, turned with the head
        double cfx = fx * ca + lx * sa, cfz = fz * ca + lz * sa, clx = lx * ca - fx * sa, clz = lz * ca - fz * sa;
        double half = ChoirActs.BREATH_HALF, range = ChoirActs.BREATH_RANGE;
        spoke(m, vc, mx, floor, mz, cfx, cfz, clx, clz, half, 2.5, range, 0.45F * light);
        spoke(m, vc, mx, floor, mz, cfx, cfz, clx, clz, -half, 2.5, range, 0.45F * light);
        arc(m, vc, mx, floor, mz, cfx, cfz, clx, clz, -half, half, range, 0.35F * light);
        if (t < w) return;
        // the streams, running in faster as it draws harder
        double run = (t - w) * 0.045;
        for (int k = 0; k < STREAMS; k++) {
            double ang = -half + 2 * half * (k + 0.5) / STREAMS;
            double far = range * (0.75 + 0.25 * Math.sin(k * 2.7));
            double px = mx + (cfx * Math.cos(ang) + clx * Math.sin(ang)) * far, pz = mz + (cfz * Math.cos(ang) + clz * Math.sin(ang)) * far;
            for (int d = 0; d < 2; d++) {
                double s = (run + k * 0.37 + d * 0.5) % 1.0;
                double s0 = Math.max(0, s - 0.16), s1 = s;
                double x0 = px + (mx - px) * s0, y0 = floor + 0.4 + (my - floor - 0.4) * s0 * s0, z0 = pz + (mz - pz) * s0;
                double x1 = px + (mx - px) * s1, y1 = floor + 0.4 + (my - floor - 0.4) * s1 * s1, z1 = pz + (mz - pz) * s1;
                streak(m, vc, x0, y0, z0, x1, y1, z1, 0.2F * light, (0.5F + 0.5F * (float) s) * light);
            }
        }
    }

    /** The song: a ring gathering under it through the wind-up, then each ring running out over the floor. */
    private static void song(HollowChoirEntity e, int act, int phase, float t, Matrix4f m, VertexConsumer vc, double floor,
                             double ex, double ez) {
        if (act != ChoirActs.SONG) {
            // a phase's turn and its coming: a ring of light out over the floor as it sings, which strikes nothing
            double at = act == ChoirActs.PHASE ? 14 : ChoirActs.LAND + ChoirActs.LAND_RISE;
            double r = ChoirActs.SONG_R0 + (t - at) * 0.6;
            if (t < at || r > 17) return;
            ring(m, vc, e.getX() - ex, floor, e.getZ() - ez, r, 0.5, (float) (0.6 * (1 - r / 17)), null);
            return;
        }
        int w = ChoirActs.wind(ChoirActs.SONG, phase);
        double x = e.songX - ex, z = e.songZ - ez;
        if (t < w) {
            double k = t / (double) w;
            ring(m, vc, e.getX() - ex, floor, e.getZ() - ez, ChoirActs.SONG_R0 * (2.4 - 1.4 * k), 0.4, (float) (0.25 + 0.6 * k), null);
            return;
        }
        for (int k = 0; k < ChoirActs.songRings(phase); k++) {
            double r = ChoirActs.songRadius(phase, k, t);
            if (Double.isNaN(r)) continue;
            // it dies away over its last blocks
            float light = (float) Mth.clamp((ChoirActs.SONG_MAX - r) / 3.0 + 0.2, 0, 1);
            ring(m, vc, x, floor, z, r, ChoirActs.songHalf(phase), light, e.songWall);
            wall(m, vc, x, floor, z, r, WALL_H, light, e.songWall);
        }
    }

    // ------------------------------------------------------------------------------------------------- the shapes

    /** The point at angle {@code a} (off forward toward left) and radius {@code r} round (x, z). */
    private static double fanX(double x, double fx, double lx, double a, double r) { return x + (fx * Math.cos(a) + lx * Math.sin(a)) * r; }

    private static double fanZ(double z, double fz, double lz, double a, double r) { return z + (fz * Math.cos(a) + lz * Math.sin(a)) * r; }

    /** A flat fan from angle a0 to a1 and radius r0 to r1 round (x, z), an even wash of light. */
    private static void fan(Matrix4f m, VertexConsumer vc, double x, double y, double z, double fx, double fz, double lx,
                            double lz, double a0, double a1, double r0, double r1, float light) {
        if (light <= 0.004F || Math.abs(a1 - a0) < 1e-3) return;
        for (int i = 0; i < FAN; i++) {
            double b0 = a0 + (a1 - a0) * i / FAN, b1 = a0 + (a1 - a0) * (i + 1) / FAN;
            put(m, vc, fanX(x, fx, lx, b0, r0), y, fanZ(z, fz, lz, b0, r0), light);
            put(m, vc, fanX(x, fx, lx, b0, r1), y, fanZ(z, fz, lz, b0, r1), light);
            put(m, vc, fanX(x, fx, lx, b1, r1), y, fanZ(z, fz, lz, b1, r1), light);
            put(m, vc, fanX(x, fx, lx, b1, r0), y, fanZ(z, fz, lz, b1, r0), light);
        }
    }

    /** A line of light along a circle of radius r, from angle a0 to a1. */
    private static void arc(Matrix4f m, VertexConsumer vc, double x, double y, double z, double fx, double fz, double lx,
                            double lz, double a0, double a1, double r, float light) {
        if (light <= 0.004F) return;
        for (int b = 0; b + 1 < ACROSS.length; b++) {
            double r0 = Math.max(0, r + LINE * ACROSS[b]), r1 = Math.max(0, r + LINE * ACROSS[b + 1]);
            float l0 = light * ACROSS_LIGHT[b], l1 = light * ACROSS_LIGHT[b + 1];
            for (int i = 0; i < FAN; i++) {
                double c0 = a0 + (a1 - a0) * i / FAN, c1 = a0 + (a1 - a0) * (i + 1) / FAN;
                put(m, vc, fanX(x, fx, lx, c0, r0), y, fanZ(z, fz, lz, c0, r0), l0);
                put(m, vc, fanX(x, fx, lx, c0, r1), y, fanZ(z, fz, lz, c0, r1), l1);
                put(m, vc, fanX(x, fx, lx, c1, r1), y, fanZ(z, fz, lz, c1, r1), l1);
                put(m, vc, fanX(x, fx, lx, c1, r0), y, fanZ(z, fz, lz, c1, r0), l0);
            }
        }
    }

    /** A line of light out along angle a, from radius r0 to r1. */
    private static void spoke(Matrix4f m, VertexConsumer vc, double x, double y, double z, double fx, double fz, double lx,
                              double lz, double a, double r0, double r1, float light) {
        if (light <= 0.004F) return;
        double dx = fx * Math.cos(a) + lx * Math.sin(a), dz = fz * Math.cos(a) + lz * Math.sin(a);
        line(m, vc, x + dx * r0, y, z + dz * r0, x + dx * r1, y, z + dz * r1, light, light);
    }

    /** A line of light lying flat from one point to another, bright down its middle. */
    private static void line(Matrix4f m, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1,
                             float light0, float light1) {
        double dx = x1 - x0, dz = z1 - z0, len = Math.hypot(dx, dz);
        if (len < 1e-4) return;
        double sx = -dz / len, sz = dx / len;
        for (int b = 0; b + 1 < ACROSS.length; b++) {
            double o0 = LINE * ACROSS[b], o1 = LINE * ACROSS[b + 1];
            float a0 = light0 * ACROSS_LIGHT[b], a1 = light0 * ACROSS_LIGHT[b + 1];
            float c0 = light1 * ACROSS_LIGHT[b], c1 = light1 * ACROSS_LIGHT[b + 1];
            put(m, vc, x0 + sx * o0, y0, z0 + sz * o0, a0);
            put(m, vc, x0 + sx * o1, y0, z0 + sz * o1, a1);
            put(m, vc, x1 + sx * o1, y1, z1 + sz * o1, c1);
            put(m, vc, x1 + sx * o0, y1, z1 + sz * o0, c0);
        }
    }

    /**
     * A lane lying flat from (x, z) along (dx, dz), {@code len} long and {@code half} wide either side: a faint wash
     * with bright edges and a brighter wash filled {@code fill} of the way along, with a bright line at the fill's front.
     */
    private static void lane(Matrix4f m, VertexConsumer vc, double x, double y, double z, double dx, double dz, double len,
                             double half, double fill, float light) {
        if (light <= 0.004F) return;
        double sx = -dz * half, sz = dx * half, ex = x + dx * len, ez = z + dz * len;
        rect(m, vc, x, z, ex, ez, sx, sz, y, 0.1F * light);
        line(m, vc, x + sx, y, z + sz, ex + sx, y, ez + sz, 0.6F * light, 0.6F * light);
        line(m, vc, x - sx, y, z - sz, ex - sx, y, ez - sz, 0.6F * light, 0.6F * light);
        double fl = len * fill, fx = x + dx * fl, fz = z + dz * fl;
        if (fl > 0.05) rect(m, vc, x, z, fx, fz, sx, sz, y + 0.004, 0.18F * light);
        line(m, vc, fx - sx, y + 0.008, fz - sz, fx + sx, y + 0.008, fz + sz, light, light);
        line(m, vc, ex - sx, y + 0.008, ez - sz, ex + sx, y + 0.008, ez + sz, 0.7F * light, 0.7F * light);
    }

    private static void rect(Matrix4f m, VertexConsumer vc, double x0, double z0, double x1, double z1, double sx, double sz,
                             double y, float light) {
        put(m, vc, x0 - sx, y, z0 - sz, light);
        put(m, vc, x0 + sx, y, z0 + sz, light);
        put(m, vc, x1 + sx, y, z1 + sz, light);
        put(m, vc, x1 - sx, y, z1 - sz, light);
    }

    /** A thin streak of light through the air, two strips crossed so it shows from every side. */
    private static void streak(Matrix4f m, VertexConsumer vc, double x0, double y0, double z0, double x1, double y1, double z1,
                               float light0, float light1) {
        put(m, vc, x0 - STREAM_W, y0, z0, light0);
        put(m, vc, x0 + STREAM_W, y0, z0, light0);
        put(m, vc, x1 + STREAM_W, y1, z1, light1);
        put(m, vc, x1 - STREAM_W, y1, z1, light1);
        put(m, vc, x0, y0 - STREAM_W, z0, light0);
        put(m, vc, x0, y0 + STREAM_W, z0, light0);
        put(m, vc, x1, y1 + STREAM_W, z1, light1);
        put(m, vc, x1, y1 - STREAM_W, z1, light1);
        put(m, vc, x0, y0, z0 - STREAM_W, light0);
        put(m, vc, x0, y0, z0 + STREAM_W, light0);
        put(m, vc, x1, y1, z1 + STREAM_W, light1);
        put(m, vc, x1, y1, z1 - STREAM_W, light1);
    }

    /**
     * A ring lying flat: {@code half} wide either side of {@code r}, its bright line on {@code r} itself. With
     * {@code wall}, only the slices it has not been stopped in are drawn.
     */
    private static void ring(Matrix4f m, VertexConsumer vc, double x, double y, double z, double r, double half,
                             float light, @Nullable float[] wall) {
        if (light <= 0.004F || r + half <= 0) return;
        for (int b = 0; b + 1 < ACROSS.length; b++) {
            float r0 = (float) Math.max(0, r + half * ACROSS[b]), r1 = (float) Math.max(0, r + half * ACROSS[b + 1]);
            if (r1 <= 0) continue;
            float l0 = light * ACROSS_LIGHT[b], l1 = light * ACROSS_LIGHT[b + 1];
            for (int s = 0; s < N; s++) {
                if (wall != null && r > wall[s]) continue;
                put(m, vc, x + r0 * COS[s], y, z + r0 * SIN[s], l0);
                put(m, vc, x + r1 * COS[s], y, z + r1 * SIN[s], l1);
                put(m, vc, x + r1 * COS[s + 1], y, z + r1 * SIN[s + 1], l1);
                put(m, vc, x + r0 * COS[s + 1], y, z + r0 * SIN[s + 1], l0);
            }
        }
    }

    /**
     * A wall of light standing on the floor at {@code r}, {@code tall} high and brightest at its foot. With
     * {@code wall}, only the slices it has not been stopped in are drawn.
     */
    private static void wall(Matrix4f m, VertexConsumer vc, double x, double y, double z, double r, double tall,
                             float light, @Nullable float[] wall) {
        if (light <= 0.004F) return;
        float rr = (float) r;
        for (int b = 0; b + 1 < UP.length; b++) {
            double y0 = y + tall * UP[b], y1 = y + tall * UP[b + 1];
            float l0 = light * UP_LIGHT[b], l1 = light * UP_LIGHT[b + 1];
            for (int s = 0; s < N; s++) {
                if (wall != null && r > wall[s]) continue;
                put(m, vc, x + rr * COS[s], y0, z + rr * SIN[s], l0);
                put(m, vc, x + rr * COS[s + 1], y0, z + rr * SIN[s + 1], l0);
                put(m, vc, x + rr * COS[s + 1], y1, z + rr * SIN[s + 1], l1);
                put(m, vc, x + rr * COS[s], y1, z + rr * SIN[s], l1);
            }
        }
    }

    /** A disc lying flat: a faint wash with a bright edge. */
    private static void disc(Matrix4f m, VertexConsumer vc, double x, double y, double z, double r, float light) {
        if (light <= 0.004F || r <= 0.02) return;
        for (int b = 0; b < OUT.length; b++) {
            boolean skirt = b + 1 == OUT.length;
            float r0 = (float) (r * OUT[b]), r1 = skirt ? (float) r + OUT_SKIRT : (float) (r * OUT[b + 1]);
            float l0 = light * OUT_LIGHT[b], l1 = skirt ? 0 : light * OUT_LIGHT[b + 1];
            for (int s = 0; s < N; s += 2) {
                put(m, vc, x + r0 * COS[s], y, z + r0 * SIN[s], l0);
                put(m, vc, x + r1 * COS[s], y, z + r1 * SIN[s], l1);
                put(m, vc, x + r1 * COS[s + 2], y, z + r1 * SIN[s + 2], l1);
                put(m, vc, x + r0 * COS[s + 2], y, z + r0 * SIN[s + 2], l0);
            }
        }
    }

    /** One block's worth of lit sculk: one of the sheet's four squares of veins, turned one of four ways. */
    private static void tile(Matrix4f m, VertexConsumer vc, double x, double y, double z, int which, int turned, float light) {
        float u0 = which * TILE + IN, du = TILE - 2 * IN, v0 = TILE_V0 + IN, dv = TILE - 2 * IN;
        for (int c = 0; c < 4; c++) {
            int k = (c + turned) & 3;
            put(m, vc, x + CORNER_U[c], y, z + CORNER_V[c], u0 + CORNER_U[k] * du, v0 + CORNER_V[k] * dv, light);
        }
    }

    /** One corner of plain light at a strength. */
    private static void put(Matrix4f m, VertexConsumer vc, double x, double y, double z, float light) {
        put(m, vc, x, y, z, WHITE_U, WHITE_V, light);
    }

    /**
     * One corner. The light rides in the colour: this is added onto what is behind it, and an alpha does nothing. It
     * is the Choir's light blue at every strength but the very brightest, where it pales.
     */
    private static void put(Matrix4f m, VertexConsumer vc, double x, double y, double z, float u, float v, float light) {
        float l = Mth.clamp(light, 0, 1);
        float hot = l <= HOT_FROM ? 0 : (l - HOT_FROM) / (1 - HOT_FROM);
        hot *= hot;
        vc.vertex(m, (float) x, (float) y, (float) z)
                .color((RED + (RED_HOT - RED) * hot) * l, (GREEN + (GREEN_HOT - GREEN) * hot) * l, l, 1F).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(0, 1, 0).endVertex();
    }
}
