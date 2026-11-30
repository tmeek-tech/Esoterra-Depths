package com.explorationremix.combat.guard;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

/**
 * A creature whose blows reach from further off than its body (a boss's blade, its tail, its charge), so a raised
 * sword is asked about the blow itself rather than about the creature (0.26.3, the Hollow Choir's remake). A boss's
 * blows are otherwise never taken on a blade ({@link Guard}): its body is far bigger than a guard's reach.
 */
public interface GuardedBlows {
    /**
     * Where the blow landing on {@code p} now comes from (the blade's edge, the jaw, the tail), or null when it is not a
     * blow a blade can take at all (a ring of song, the floor blooming under them).
     */
    @Nullable
    Vec3 blowFrom(Player p);

    /** True when the blow landing now can be parried, and not only blocked. */
    boolean parryable();

    /** The blow was parried by {@code p}: none of it landed, and the creature is thrown back from it. */
    void parriedBy(ServerPlayer p);
}
