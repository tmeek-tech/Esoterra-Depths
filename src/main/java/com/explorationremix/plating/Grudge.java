package com.explorationremix.plating;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * The players a calmed creature fights all the same (0.29.0, Taran's card pick "It fights back"): one who strikes it,
 * plated or not, until it loses them, out of its sight for {@link #LOSE} ticks, or gone, dead or far off. Each
 * creature keeps its own (Mossbacks, Skeins and the giant Skein); kept only while the creature is loaded.
 */
public final class Grudge {
    /** How long after it last saw its striker a creature forgets them (ticks). */
    public static final int LOSE = 200;
    /** Further off than this a striker is forgotten at once (blocks). */
    public static final double KEPT = 48.0;

    /** Each striker, and when it last saw them (game time). */
    private final Map<UUID, Long> lastSeen = new HashMap<>(2);

    /** {@code by} struck it now. */
    public void struck(UUID by, long now) { lastSeen.put(by, now); }

    /** Whether it still holds a blow against {@code who}. */
    public boolean holds(UUID who) { return lastSeen.containsKey(who); }

    /**
     * A tick's look round: a striker no longer {@code near} is forgotten, one it {@code sees} is kept fresh, and one it
     * has not seen for {@link #LOSE} ticks is forgotten.
     */
    public void update(long now, Predicate<UUID> near, Predicate<UUID> sees) {
        if (lastSeen.isEmpty()) return;
        lastSeen.entrySet().removeIf(e -> {
            if (!near.test(e.getKey())) return true;
            if (sees.test(e.getKey())) {
                e.setValue(now);
                return false;
            }
            return now - e.getValue() > LOSE;
        });
    }

    /** {@link #update} for {@code self}: its strikers among the level's players, in its plain line of sight. */
    public void tick(Mob self) {
        if (lastSeen.isEmpty()) return;
        Level level = self.level();
        update(level.getGameTime(), id -> {
            Player p = level.getPlayerByUUID(id);
            return p != null && p.isAlive() && !p.isSpectator() && p.distanceToSqr(self) < KEPT * KEPT;
        }, id -> {
            Player p = level.getPlayerByUUID(id);
            return p != null && self.hasLineOfSight(p);
        });
    }
}
