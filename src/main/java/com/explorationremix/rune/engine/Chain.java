package com.explorationremix.rune.engine;

/**
 * The rules of a chain (0.27.0; Taran: "make cleave a fast chain of attacks that goes until you run out of energy"), for
 * an active rune that {@link RuneId#chains}. Taran's cards, the recommended picks unless Taran chose otherwise:
 * <ul>
 *   <li>It slashes while the cast key is held (Taran's pick, 30 Nov: "Hold R to keep slashing"; 0.27.0 ran it from one
 *   press), a slash every {@link #EVERY} ticks (five a second), each paid like a cast ({@link CastMachine#slash}), until
 *   the energy can't pay another. Letting go stops it, so a tap is one slash; so does a swing of the sword or raising
 *   its guard, and it ends at {@link #MOST} slashes whatever (Siphon's refunds could otherwise keep one going).</li>
 *   <li>The slash that spends the last of the energy is the finisher, twice as wide and twice as hard ({@link #finale});
 *   a chain stopped early has none, and neither has a chain of one slash.</li>
 *   <li>In its second phase every third slash flies on as the wave, and so does the finisher ({@link #wave}).</li>
 *   <li>The player moves freely while it runs.</li>
 * </ul>
 * After the chain the weapon waits its recovery from the last slash, as after any cast.
 */
public final class Chain {
    /** Ticks from one slash to the next: five a second. */
    public static final int EVERY = 4;
    /** The most slashes one chain makes (eight seconds of them). */
    public static final int MOST = 40;
    /** The finisher: how much harder, how much wider its arc, and how much further it reaches (blocks). */
    public static final float FINALE_DAMAGE = 2.0F, FINALE_ARC = 2.0F;
    public static final double FINALE_REACH = 1.5;

    private Chain() {}

    /**
     * Whether slash {@code slash} (0 the first) is the chain's last: after paying for it the weapon holds
     * {@code left}, short of another slash's {@code cost}, or it is the {@link #MOST}th.
     */
    public static boolean last(int slash, float left, int cost) { return left + 1.0E-4F < cost || slash + 1 >= MOST; }

    /** Whether the slash is the finisher: the chain's last, the energy spent, and not its only slash. */
    public static boolean finale(int slash, boolean last) { return last && slash >= 1; }

    /** Whether, in the second phase, the slash flies on as the wave: every third, and the finisher. */
    public static boolean wave(int slash, boolean finale) { return finale || slash % 3 == 2; }

    /** Slashes a second, in words for the table: "five". */
    public static String rate() { return Explain.number(20 / EVERY); }
}
