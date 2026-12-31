package com.explorationremix.world.compat;

import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Which saved chunks Distant Horizons is to make itself: those the game stopped at the bare ground of ({@link HalfMade}, 0.49.8). */
class HalfMadeTest {
    @BeforeAll
    static void vanillasStatuses() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
    }

    private static boolean halfMade(String status) {
        CompoundTag saved = new CompoundTag();
        saved.putString("Status", status);
        return HalfMade.is(saved);
    }

    @Test
    void bareGroundIsHalfMade() {
        for (String s : new String[] {"structure_starts", "biomes", "noise", "surface", "carvers"}) assertTrue(halfMade("minecraft:" + s), s);
    }

    @Test
    void landWithItsPlantsIsNot() {
        for (String s : new String[] {"features", "initialize_light", "light", "spawn", "full"}) assertFalse(halfMade("minecraft:" + s), s);
    }

    /** Distant Horizons decides about them as before. */
    @Test
    void oneThatDoesNotSayOrIsOlderIsLeftAlone() {
        assertFalse(HalfMade.is(new CompoundTag()));
        CompoundTag old = new CompoundTag();
        old.putString("Status", "minecraft:empty");
        old.put("below_zero_retrogen", new CompoundTag());
        assertFalse(HalfMade.is(old));
    }
}
