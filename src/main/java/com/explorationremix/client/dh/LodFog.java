package com.explorationremix.client.dh;

/**
 * What the cave fog (client.CaveAtmosphere) and Distant Horizons (client.dh.DhLink) tell each other every frame. Plain
 * fields with no Distant Horizons classes, so CaveAtmosphere reads and writes them whether or not the mod is installed.
 * Written on the render thread and read there, and by Distant Horizons' own render calls on the same thread.
 */
public final class LodFog {
    /**
     * Distant Horizons is installed, drawing, and asked to keep vanilla's fog on (DhLink, while the camera is in cave
     * fog): the cave fog then reaches past the edge of the drawn world into the far land instead of handing over to
     * vanilla's edge fog, and closes in from Distant Horizons' own fog distance.
     */
    public static volatile boolean carryOn;
    /** Where Distant Horizons' own fog starts and ends with no cave around, in blocks from the camera (its last frame's). */
    public static volatile float baseNear = 4096 * 0.4F, baseFar = 4096;
    /** This frame's cave fog on the vanilla world: its start and end, in blocks, and where the drawn world ends. */
    public static volatile float near, far, edge;
    /** How much of the camera's air is cave fog this frame, 0 to 1 (0: none, or Depths' cave fog is off). */
    public static volatile float weight;
    /** The fog's colour this frame, 0 to 1 a channel. */
    public static volatile float red, green, blue;
    /**
     * A {@link #weight} from which the camera counts as wholly in cave fog: the far land past the fog's end is then left
     * undrawn ({@link #hidden()}, {@link #reach()}), and so is the sky (client.CaveAtmosphere#hidesSky).
     */
    public static final float WHOLLY = 0.99F;

    private LodFog() {}

    /** The cave fog is on the vanilla world this frame, carried on into the far land. */
    public static boolean active() {
        return carryOn && weight > 0 && far > 0;
    }

    /** The camera is wholly in cave fog and the far land, past the edge, would show as fog alone. */
    public static boolean hidden() {
        return active() && weight >= WHOLLY && DeepView.lodFog(near, far, edge) == null;
    }

    /** How far out the far land is drawn while the camera is wholly in cave fog, or a negative number for all of it. */
    public static double reach() {
        return active() && weight >= WHOLLY ? far : -1;
    }
}
