package com.explorationremix.client.player;

import net.minecraft.util.Mth;

/**
 * The numbers of players' third-person moves (2026-12-03, {@link PlayerMotion}): how deep a landing's crouch is, which
 * leg a player stands on while idle, how a climb's hands and feet go. Pure: tested in PlayerMovesTest.
 */
public final class PlayerMoves {
    private PlayerMoves() {}

    /** Drops shorter than this (blocks) are steps and hops: no crouch. */
    public static final double LAND_MIN = 1.25;
    /** A crouch's depth (0 to 1 of vanilla's sneak) from a drop of this many blocks on, the deepest. */
    public static final double LAND_DEEP = 9.0;
    /** How deep the same small dip is from any drop, for {@code landing = DIP}. */
    public static final float DIP = 0.3F;
    /** Blocks climbed for one whole round of hand over hand (each hand reaching up once). */
    public static final float CLIMB_ROUND = 1.6F;

    /** How deep a landing's crouch is (0 to 1 of vanilla's sneak): none from a step, deeper the longer the drop. */
    public static float landing(double drop, boolean scaled) {
        if (drop < LAND_MIN) return 0.0F;
        if (!scaled) return DIP;
        double t = Mth.clamp((drop - LAND_MIN) / (LAND_DEEP - LAND_MIN), 0.0, 1.0);
        // most of the depth comes in the first few blocks: a five-block drop already bends the knees well
        return (float) (0.22 + 0.63 * Math.sqrt(t));
    }

    /** The share of a landing's crouch spent going down: quickly down onto bent knees, slowly back up. */
    static final float LAND_DOWN = 0.18F;

    /** How long (ticks) a landing's crouch of {@code depth} takes, down and back up: a deeper one longer. */
    public static float landTime(float depth) {
        return 6.0F + 10.0F * depth;
    }

    /**
     * How deep into its crouch a landing is (0 to 1), {@code u} of the way through it: it drops fast as it hits (the
     * body still moving down) and eases to the bottom, then rises slowly back to standing.
     */
    public static float landEnv(float u) {
        if (u <= 0.0F || u >= 1.0F) return 0.0F;
        if (u < LAND_DOWN) {
            float x = 1.0F - u / LAND_DOWN;
            return 1.0F - x * x;
        }
        return 1.0F - ease((u - LAND_DOWN) / (1.0F - LAND_DOWN));
    }

    /** How far out a fall holds a player's arms (0 to 1), {@code fallen} blocks below its top: a jump's barely, a drop's from two blocks. */
    public static float arms(double fallen) {
        return (float) Mth.clamp((fallen - 1.0) / 2.5, 0.0, 1.0);
    }

    /** How hard a long fall has them waving their arms and legs (0 to 1): from four blocks down, in full by ten. */
    public static float flail(double fallen) {
        return (float) Mth.clamp((fallen - 4.0) / 6.0, 0.0, 1.0);
    }

    /** A smooth step from 0 to 1 as {@code x} goes from 0 to 1. */
    public static float ease(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    /**
     * Which leg a player standing idle has their weight on at {@code now} (ticks): -1 their right, 1 their left, 0 both;
     * held a few seconds, then shifted over the last fifth of the spell. {@code seed} makes each player's own.
     */
    public static float shift(float now, long seed) {
        float spell = 90.0F + (float) ((seed >>> 8) & 63);
        float u = (now + (seed & 255)) / spell;
        int k = Mth.floor(u);
        float f = u - k;
        return Mth.lerp(ease((f - 0.8F) / 0.2F), side(seed, k), side(seed, k + 1));
    }

    private static float side(long seed, int k) {
        long h = seed * 0x9E3779B97F4A7C15L + k * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        float r = (h >>> 40) / (float) (1L << 24);
        return r < 0.35F ? -1.0F : r < 0.7F ? 1.0F : r < 0.85F ? 0.0F : r < 0.93F ? -0.5F : 0.5F;
    }

    /** A slow breath at {@code now} (-1 to 1), one about every three and a half seconds. */
    public static float breath(float now, long seed) {
        return Mth.sin(Mth.TWO_PI * now / 70.0F + (seed & 1023) / 163.0F);
    }

    /** Where a climb's hands are at height {@code y} (blocks): -1 to 1, the right hand highest at 1. */
    public static float climb(double y) {
        return Mth.sin((float) (y * Mth.TWO_PI / CLIMB_ROUND));
    }

    /** How far through a bite an eater is ({@code ticks} using the item): 0 at the mouth, 1 drawn back; a bite each four ticks, as vanilla's. */
    public static float bite(float ticks) {
        return 0.5F - 0.5F * Mth.cos(ticks * Mth.PI / 2.0F);
    }

    /**
     * Which way a blow came from, seen from a body facing {@code yawDeg}: {front, side}, front 1 from straight ahead,
     * side 1 from its right. {@code dx dz} is from the body to where the blow came from.
     */
    public static float[] from(double dx, double dz, float yawDeg) {
        double len = Math.sqrt(dx * dx + dz * dz);
        if (len < 1.0E-4) return new float[]{1.0F, 0.0F};
        double yaw = Math.toRadians(yawDeg);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        return new float[]{(float) ((dx * fx + dz * fz) / len), (float) ((dx * rx + dz * rz) / len)};
    }
}
