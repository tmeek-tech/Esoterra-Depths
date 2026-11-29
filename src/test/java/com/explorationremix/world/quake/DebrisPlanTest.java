package com.explorationremix.world.quake;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * A quake's debris plan (0.25.4): the nonstop quake of the lava's rise forgets where its blocks landed after
 * {@link Debris#LANDED_KEEP} ticks, so a player who stays put keeps getting rock round them for its whole three
 * minutes, while the landings still in mind keep their order.
 */
class DebrisPlanTest {
    @Test
    void theNonstopQuakeForgetsOldLandings() {
        Debris.Plan plan = new Debris.Plan();
        plan.landed(1, 2, 100);
        plan.landed(3, 4, 250);
        plan.landed(5, 6, 180);
        plan.landed(7, 8, 400);
        plan.forget(200);
        assertEquals(2, plan.landed.size());
        assertEquals(2, plan.landedAt.size());
        assertEquals(250, plan.landedAt.getLong(0));
        assertEquals(400, plan.landedAt.getLong(1));
        assertEquals(net.minecraft.world.level.ChunkPos.asLong(3, 4), plan.landed.getLong(0));
        assertEquals(net.minecraft.world.level.ChunkPos.asLong(7, 8), plan.landed.getLong(1));
        plan.forget(1000);
        assertEquals(0, plan.landed.size());
        assertEquals(0, plan.landedAt.size());
        assertTrue(Debris.LANDED_KEEP >= 150 && Debris.LANDED_KEEP <= 250, "about a big quake's length");
    }
}
