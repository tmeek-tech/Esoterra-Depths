package com.explorationremix.combat.foes;

import net.minecraft.world.Difficulty;

/**
 * How a mob fights with a blade in its hand (0.33.4, Taran 2026-12-02: "For the hostile mobs that spawn with a sword,
 * can you have them do a mix of strong attacks, weak attacks, block, and parry? Mobs with axes should do strong and weak
 * attacks."), with no game in it so it can be tested. The numbers are the cards' recommended answers, built while they
 * are open:
 * <ul>
 * <li>Each turn at its quarry is mostly a chain of two or three quick cuts (an axe's one or two chops), and about one turn
 * in three a single strong attack instead.</li>
 * <li>A cut is told by a quick flick of the blade and a short rush (about a third of a second); a strong attack by a
 * trembling draw, a glint on the blade and the charge a player's own strong attack makes.</li>
 * <li>A cut does about 60% of the mob's blow; a strong attack all of it, and a shove.</li>
 * <li>A strong attack breaks a player's guard: two thirds of it land and the guard is down for half a second, unless it
 * is parried.</li>
 * <li>A mob with a sword blocks about one light swing in four and parries one in six, never two parries running, and
 * never while it is winding up, striking, coming back from a blow or reeling. A strong attack, a jump attack or an
 * axe's slam breaks its guard: the blow lands in full and it reels.</li>
 * <li>Its parry stops the blow outright and throws the player back a step; they can't swing for half a second (their
 * guard still works), and it strikes back at once.</li>
 * <li>On Easy it guards half as often and draws its strong attacks out longer; on Hard a third more often, with a cut
 * more in each chain.</li>
 * </ul>
 * Arrows aren't turned by a mob's guard.
 */
public final class ArmedRules {
    private ArmedRules() {}

    /** The blade in its hand: a sword (cuts, a thrust, a guard), or an axe (chops and a heave, no guard). */
    public enum Style { SWORD, AXE }

    // ------------------------------------------------------------------------------------------------ its moves

    /** A cut from its sword side: a third of a second's flick back, a short rush, a step in. */
    public static final FoeRules.Melee SLASH = new FoeRules.Melee(FoeMove.SLASH, 7, 3, 4, 12, 16, 28, 2.6, 1.2, 3.8);
    /** The next cut of a chain, back the other way. */
    public static final FoeRules.Melee BACKHAND = new FoeRules.Melee(FoeMove.BACKHAND, 7, 3, 4, 12, 16, 28, 2.6, 1.2, 3.8);
    /** A sword's strong attack: a long trembling draw, a lunge of up to two blocks, a long opening after a miss. */
    public static final FoeRules.Melee THRUST = new FoeRules.Melee(FoeMove.THRUST, 16, 4, 12, 22, 22, 34, 3.4, 2.0, 3.8);
    /** An axe's chop: a little slower than a sword's cut. */
    public static final FoeRules.Melee HACK = new FoeRules.Melee(FoeMove.HACK, 9, 3, 5, 16, 18, 30, 2.6, 1.1, 3.8);
    /** An axe's strong attack: heaved overhead in both hands, the slowest to come and the longest to come back from. */
    public static final FoeRules.Melee HEAVE = new FoeRules.Melee(FoeMove.HEAVE, 18, 4, 14, 26, 24, 36, 3.0, 1.5, 3.8);

    /** The cuts after a chain's first come quicker, the blade already moving: this much of a cut's wind-up. */
    public static final double FOLLOW = 0.8;
    /** Its cut back after a parry comes at once: this long a wind-up (ticks). */
    public static final int RIPOSTE_WINDUP = 4;
    /**
     * That cut back: it steps after the player its parry threw back as it draws ({@link #RIPOSTE_STEP}) and lunges further
     * than a cut, so it reaches them from where a sword's swing at it comes (their guard can still take it). One that
     * finds nothing leaves it open only a little: it was a quick one, not a turn.
     */
    public static final FoeRules.Melee RIPOSTE = new FoeRules.Melee(FoeMove.SLASH, RIPOSTE_WINDUP, 3, 4, 8, 16, 28, 2.6, 1.6, 3.8);
    /**
     * While it draws its cut back it steps after its quarry this fast (blocks a tick), until within reach; and its lunge
     * aims this far past where they are (blocks), as they are still flying back.
     */
    public static final double RIPOSTE_STEP = 0.3, RIPOSTE_LEAD = 0.6;
    /** The last blow of a chain leaves it open this much longer than a cut between two (ticks). A miss ends the chain. */
    public static final int CHAIN_END = 6;
    /** A chain's next cut follows a quarry that stepped back no further than this past the cut's own start (blocks). */
    public static final double CHAIN_REACH = 0.6;

    /** A light move (a cut or a chop), or a strong one. */
    public static boolean light(FoeMove m) { return m == FoeMove.SLASH || m == FoeMove.BACKHAND || m == FoeMove.HACK; }

    public static boolean strong(FoeMove m) { return m == FoeMove.THRUST || m == FoeMove.HEAVE; }

    /** One of the armed moves. */
    public static boolean armed(FoeMove m) { return light(m) || strong(m); }

    /** The move for {@code m}, or null. */
    public static FoeRules.Melee spec(FoeMove m) {
        return switch (m) {
            case SLASH -> SLASH;
            case BACKHAND -> BACKHAND;
            case THRUST -> THRUST;
            case HACK -> HACK;
            case HEAVE -> HEAVE;
            default -> null;
        };
    }

    /** Its light move with {@code s}; the sword's cuts alternate sides along a chain ({@code back}: the second, the fourth). */
    public static FoeRules.Melee light(Style s, boolean back) { return s == Style.AXE ? HACK : back ? BACKHAND : SLASH; }

    public static FoeRules.Melee strong(Style s) { return s == Style.AXE ? HEAVE : THRUST; }

    /** How long it comes back from {@code spec}'s blow (ticks): a miss's opening, or the end of its chain's. */
    public static int recover(FoeRules.Melee spec, boolean hit, boolean chainEnds) {
        if (!hit) return spec.whiff();
        return spec.recover() + (light(spec.move()) && chainEnds ? CHAIN_END : 0);
    }

    /**
     * A recovery longer than this (ticks) follows a miss (each game round poses a miss's stumble from how long it is told
     * the recovery lasts): between the longest after a hit (a chain's last cut) and the one after a miss.
     */
    public static int whiffAbove(FoeMove m) {
        FoeRules.Melee spec = spec(m);
        if (spec == null) return Integer.MAX_VALUE;
        return (recover(spec, true, true) + spec.whiff()) / 2;
    }

    // ------------------------------------------------------------------------------------------------ its turns

    /** A turn opens with a strong attack this often (never two running, always after {@link #STRONG_AFTER} of cuts): about one in three. */
    public static final double STRONG_CHANCE = 0.4;
    public static final int STRONG_AFTER = 3;

    /** Whether its next turn is a strong attack, after {@code lightTurns} turns of cuts in a row ({@code 0}: the last was strong). */
    public static boolean strongTurn(int lightTurns, double roll) {
        if (lightTurns <= 0) return false;
        if (lightTurns >= STRONG_AFTER) return true;
        return roll < STRONG_CHANCE;
    }

    /** How many light blows a turn of them holds: a sword's two or three cuts, an axe's one or two chops; one more on Hard. */
    public static int chain(Style s, Difficulty d, double roll) {
        int n = (s == Style.AXE ? 1 : 2) + (roll < 0.5 ? 0 : 1);
        return d == Difficulty.HARD ? n + 1 : n;
    }

    /** A strong attack's wind-up is drawn out this much on Easy, as the card asked; as it is elsewhere. */
    public static double strongWindup(Difficulty d) { return d == Difficulty.EASY ? 1.25 : 1.0; }

    // ------------------------------------------------------------------------------------------------ its blows

    /** A light blow does this much of the mob's blow; a strong one all of it, and shoves its quarry this much harder. */
    public static final double LIGHT_DAMAGE = 0.6, STRONG_DAMAGE = 1.0;
    public static final double STRONG_PUSH = 0.5;

    public static double damage(FoeMove m) { return light(m) ? LIGHT_DAMAGE : STRONG_DAMAGE; }

    /** A strong blow through a player's raised guard: this much of it lands, and their guard is down this long (ticks). */
    public static final float BROKEN_KEEPS = 2.0F / 3.0F;
    public static final int GUARD_LOCK = 10;

    // ------------------------------------------------------------------------------------------------ its guard

    /** Of a player's light swings at it, it blocks this many and parries this many (as the difficulty scales them). */
    public static final double BLOCK_CHANCE = 0.25, PARRY_CHANCE = 1.0 / 6.0;

    /** How often it guards on {@code d}: half as often on Easy, a third more on Hard. */
    public static double guardScale(Difficulty d) {
        return switch (d) {
            case EASY -> 0.5;
            case HARD -> 4.0 / 3.0;
            default -> 1.0;
        };
    }

    /** What it does as a light swing at it starts. */
    public enum Answer { NONE, BLOCK, PARRY }

    /** Its answer to a light swing ({@code roll} 0 to 1); after a parry the next guard only blocks. */
    public static Answer answer(double roll, double scale, boolean lastParried) {
        double parry = PARRY_CHANCE * scale, block = BLOCK_CHANCE * scale;
        if (roll < parry) return lastParried ? Answer.BLOCK : Answer.PARRY;
        return roll < parry + block ? Answer.BLOCK : Answer.NONE;
    }

    /** It reads a swing started this near (blocks, to its middle) and this far off the swinger's look (degrees). */
    public static final double NOTICE = 4.5, AIMED_DEGREES = 40.0;
    /** Its guard is up this long after the swing starts (ticks): before even a sword's light swing lands. */
    public static final int REACT = 2;
    /** Up to parry, it catches a blow landing this long after its guard is up (an axe's light swing too, and a late message). */
    public static final int PARRY_WINDOW = 12;
    /** A guard with no blow on it comes down this long after it went up, and stays up this long after each blow on it (ticks). */
    public static final int GUARD_HOLD = 16, HOLD_AFTER = 10;
    /** Blows from within this angle of where it faces, and this near, are taken on its blade (as a player's guard takes them). */
    public static final double FRONT_DEGREES = 75.0, GUARD_REACH = 4.0;
    /** A blocked blow does a third of its damage, and pushes half as hard. */
    public static final float BLOCK_KEEPS = 1.0F / 3.0F, BLOCK_PUSH = 0.5F;
    /** A guard broken by a heavy blow can't go up again for this long (ticks). */
    public static final int BROKEN_TICKS = 40;
    /** Once its guard comes down after it took blows on it, it strikes back this soon (ticks), its turn allowing. */
    public static final int COUNTER = 4;
    /**
     * A player whose blow it parried is thrown back a step (about two blocks with the slide; a player's own parry throws a
     * mob further, but nothing of the player's cuts back at once), and can't swing for half a second (ticks).
     */
    public static final double PARRIED_PUSH = 0.3;
    public static final int SWING_LOCK = 10;

    /** Whether the way {@code (dx, dz)} along the floor (any length) is in front of a facing {@code (fx, fz)}. */
    public static boolean inFront(double fx, double fz, double dx, double dz) {
        double n = Math.sqrt(dx * dx + dz * dz), m = Math.sqrt(fx * fx + fz * fz);
        if (n < 1.0E-6) return true;
        if (m < 1.0E-6) return false;
        return (fx * dx + fz * dz) / (n * m) >= Math.cos(Math.toRadians(FRONT_DEGREES));
    }
}
