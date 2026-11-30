package com.explorationremix.creature.bat;

/**
 * The Cave Bats' numbers that decide when a colony goes up (0.25.3, Taran's favourite idea from the first brief: prey
 * as an alarm, "bat flocks fleeing predators"), as plain numbers so they can be tested without a world.
 *
 * <p>A colony hangs high on a cave ceiling, packed close. A Mossback on the move sends it off the rock from
 * {@link #HUNTER} blocks (from {@link #HUNTER_RUN} while it runs), measured across the floor to the nearest of its bats
 * (so a roost fourteen blocks up goes as soon as a low one; {@link #inBand}), and the colony pours away while the
 * lizard is still crossing the cave toward it, often before a player sees the lizard; one lying still in the plants
 * (moving less than {@link #STILL} blocks a tick) goes unseen. A player only startles it up close,
 * as vanilla's bats wake: within {@link #PLAYER} blocks, {@link #PLAYER_SNEAK} sneaking and {@link #PLAYER_RUN}
 * running, so a colony bursting further off than that from you means something else is coming. Nearer than
 * {@link #HEARD} (a player) or {@link #HUNTER_HEARD} (a Mossback's claws on the rock) they go whether they see it or not;
 * further off, only with a clear line between them.
 */
public final class BatRules {
    private BatRules() {}

    /** How many bats hang in one colony: {@link #MIN} to {@link #MAX} (Taran's card pick: 20 to 40). */
    public static final int MIN = 20, MAX = 40;
    /** The most a colony can hold (a command may make one this big). */
    public static final int MOST = 64;

    /** A player's reach on a roost: walking, sneaking, running (vanilla's bats wake at 4). */
    public static final double PLAYER = 4.0, PLAYER_SNEAK = 2.0, PLAYER_RUN = 6.0, HEARD = 2.0;
    /**
     * A Mossback's reach on a roost: on the move, running (a chase), and heard whatever lies between. Taran's card
     * picked 12 and 16 when a Mossback roamed at 2 blocks a second and chased at 4.8; since 0.26.8 it roams at 2.6 and
     * chases at 5.4 (6.4 in its rush), so the reach grew with it (the bats card's pick: further, the same warning
     * time): a colony still goes up about six seconds before a roaming Mossback reaches it, three before a running one.
     */
    public static final double HUNTER = 16.0, HUNTER_RUN = 20.0, HUNTER_HEARD = 5.0;
    /**
     * How fast a Mossback is moving (blocks a tick, how far it went in the last tick): under {@link #STILL} it lies
     * still and goes unseen; from {@link #RUNNING} it runs. Its roam is 0.13, its search 0.19, its chase 0.27 and its
     * rush 0.32 (0.26.8; 85% of those on a wall).
     */
    public static final double STILL = 0.03, RUNNING = 0.2;
    /** The furthest any of them startles a roost: how far round it a colony looks. */
    public static final double REACH = Math.max(HUNTER_RUN, PLAYER_RUN);
    /**
     * A Mossback's ranges are measured flat, as a player judges "twelve blocks off" across a cave, from this far under
     * the colony's centre (the tallest caves' roosts) to this far over it; out of that band it counts for nothing.
     */
    public static final double BELOW = 24.0, ABOVE = 4.0;

    /**
     * Out at night (0.25.7, Taran's card: "roosts near a mouth stream out into the evening sky and come home by
     * morning"): a colony with a way to the sky leaves its roost at {@link #leaveAt} of the day's time (sunset is 12000)
     * and comes home from {@link #backAt} (sunrise is 24000), each colony its own time in the spread so they do not all
     * go at once. Times in ticks of the day's 24000.
     */
    public static final int DAY = 24000, DUSK = 12300, DUSK_SPREAD = 900, DAWN = 22300, DAWN_SPREAD = 700;
    /**
     * A colony goes or comes home where a player may see it (on its way, flying) only this long after its time; later
     * (the world was away from players then, say) it is simply out, or home.
     */
    public static final int SEEN_WINDOW = 3000;

    /** The day's time a colony of {@code seed} leaves for the night. */
    public static int leaveAt(int seed) {
        return DUSK + (int) Math.floor(Roosts.unit(seed, 0, 50) * DUSK_SPREAD);
    }

    /** The day's time a colony of {@code seed} comes home from the night. */
    public static int backAt(int seed) {
        return DAWN + (int) Math.floor(Roosts.unit(seed, 0, 51) * DAWN_SPREAD);
    }

    /** Whether a colony of {@code seed} would be out at the day's time {@code dayTime} (the level's, any day). */
    public static boolean nightOut(long dayTime, int seed) {
        int t = (int) Math.floorMod(dayTime, (long) DAY);
        return t >= leaveAt(seed) && t < backAt(seed);
    }

    /** Ticks since the day's time {@code at} came round last, at the level's {@code dayTime}. */
    public static int since(long dayTime, int at) {
        return Math.floorMod((int) Math.floorMod(dayTime, (long) DAY) - at, DAY);
    }

    /** The colony's size for a roll in [0, 1): even from {@link #MIN} to {@link #MAX}. */
    public static int colonySize(double roll) {
        int n = MIN + (int) Math.floor(Math.max(0.0, Math.min(0.999999, roll)) * (MAX - MIN + 1));
        return Math.max(MIN, Math.min(MAX, n));
    }

    /** How near a player may come to a roost's bats before it goes up: sneaking, walking or running. */
    public static double playerRange(boolean sneaking, boolean sprinting) {
        return sneaking ? PLAYER_SNEAK : sprinting ? PLAYER_RUN : PLAYER;
    }

    /** How near a Mossback moving {@code moved} blocks a tick may come before a roost goes up: none lying still. */
    public static double hunterRange(double moved) {
        return moved < STILL ? 0.0 : moved < RUNNING ? HUNTER : HUNTER_RUN;
    }

    /**
     * Whether something {@code rise} blocks over the colony's centre (negative under it; 0 when its height spans the
     * centre's) lies in the band a Mossback's flat ranges hold for.
     */
    public static boolean inBand(double rise) {
        return rise >= -BELOW && rise <= ABOVE;
    }

    /**
     * How far a landed colony of {@code n} reaches from its anchor's middle to its outermost bats, about: they hang
     * about {@link Roosts#SPACING} apart in a patch round the anchor.
     */
    public static double patchExtent(int n) {
        return 0.4 + Math.sqrt(Math.max(0, n) * Roosts.SPACING * Roosts.SPACING / Math.PI);
    }
}
