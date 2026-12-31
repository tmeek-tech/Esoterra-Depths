package com.explorationremix.world.gen;

import net.minecraft.world.level.ChunkPos;

import java.util.function.BooleanSupplier;

/**
 * Whether a player flies faster than their computer makes land ({@link HighFlight}, 0.50.5), told tick by tick from where
 * they are. Once nothing near them has come for {@link #LATE} ms no more land is begun for them, until they slow down,
 * near land that was made before, or {@link #REST} ms have gone by: then it is tried anew for as long.
 */
final class Outrun {
    /** Blocks a second from which on a player may outrun the land. Nobody walks or runs so fast. */
    static final double FAST = 8;
    static final int LATE = 2000, REST = 60_000;
    /**
     * Over how long their speed is taken, in ms. The faster of the last two counts: a game that stands still for a moment
     * sends no steps, and makes up for them after it.
     */
    private static final int STEP = 500;

    private double x, z, speed, speedBefore, wayX, wayZ;
    /** When their speed was taken last, and since when nothing near them has come, or no land is begun. */
    private long at, since;
    private boolean alone, back;
    /** The chunk ahead that was looked up last. */
    long asked = ChunkPos.INVALID_CHUNK_POS;

    Outrun(long now, double x, double z) {
        at = since = now;
        this.x = x;
        this.z = z;
    }

    /** Whether no land is begun for them now. */
    boolean alone() { return alone; }

    /** Which way they went last, a step one long. */
    double wayX() { return wayX; }
    double wayZ() { return wayZ; }

    /** The land ahead was made before: it can come to them again. */
    void landAhead() { back = true; }

    /**
     * A tick of theirs.
     *
     * @param bare whether they are high over land none of which is made near them; asked only in fast flight
     * @return whether {@link #alone} has changed
     */
    boolean tick(long now, double toX, double toZ, BooleanSupplier bare) {
        if (now - at >= STEP) {
            double dx = toX - x, dz = toZ - z, far = Math.sqrt(dx * dx + dz * dz);
            speedBefore = speed;
            speed = far * 1000 / (now - at);
            if (far > 0) {
                wayX = dx / far;
                wayZ = dz / far;
            }
            x = toX;
            z = toZ;
            at = now;
        }
        boolean was = alone, comes = back || Math.max(speed, speedBefore) < FAST || !bare.getAsBoolean();
        back = false;
        if (comes || now - since >= (alone ? REST : LATE)) {
            alone = !comes && !alone;
            since = now;
        }
        return was != alone;
    }
}
