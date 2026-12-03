package com.explorationremix.creature;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static com.explorationremix.creature.BatHomes.*;
import static org.junit.jupiter.api.Assertions.*;

/** Where the Cave Bats' colonies live from the start: under high ceilings, likelier the taller the drop, fixed by the seed. */
class BatHomesTest {
    private static final long SEED = 8675309L;

    @Test
    void aTallerDropIsALikelierHome() {
        for (int d = 0; d < DROP_MIN; d++) assertEquals(0.0, chance(d), "a crack or a low tunnel is no home: " + d);
        assertEquals(CHANCE, chance(DROP_MIN), 1e-9);
        assertEquals(CHANCE_TALL, chance(DROP_TALL), 1e-9);
        assertEquals(CHANCE_TALL, chance(DROP_LOOK), 1e-9, "no likelier past a tall hall's");
        for (int d = DROP_MIN; d < DROP_LOOK; d++) {
            assertTrue(chance(d + 1) >= chance(d));
            assertTrue(chance(d) <= maxChance());
        }
        assertTrue(maxChance() < 1.0, "not every chunk under a hall has one: one or two to a big cave");
    }

    @Test
    void aWorldMadeAgainHasItsColoniesInTheSamePlaces() {
        Set<Long> seeds = new HashSet<>();
        for (int x = -15; x < 15; x++)
            for (int z = -15; z < 15; z++) {
                assertEquals(chunkSeed(SEED, x, z), chunkSeed(SEED, x, z));
                seeds.add(chunkSeed(SEED, x, z));
            }
        assertEquals(900, seeds.size(), "each chunk's tries are its own");
        assertNotEquals(chunkSeed(SEED, 3, 4), FireflyHomes.chunkSeed(SEED, 3, 4), "not the fireflies' tries");
        assertNotEquals(chunkSeed(SEED, 3, 4), SkeinHomes.chunkSeed(SEED, 3, 4), "not the Skeins' tries");
        assertNotEquals(chunkSeed(SEED, 3, 4), chunkSeed(SEED + 1, 3, 4), "another seed, other homes");
    }

    @Test
    void onlyACavesCeilingIsSheltered() {
        // a roost's open block at y 60: the land must top out at 66 or higher over it and six blocks off every way
        assertTrue(sheltered((x, z) -> 90, 0, 60, 0), "deep in a hill");
        assertTrue(sheltered((x, z) -> 60 + COVER_ROUND, 0, 60, 0), "just deep enough");
        assertFalse(sheltered((x, z) -> 60 + COVER_ROUND - 1, 0, 60, 0), "a block short of it all round");
        assertFalse(sheltered((x, z) -> x <= 3 ? 90 : 50, 0, 60, 0), "under an overhang: the land falls away east of it");
        assertFalse(sheltered((x, z) -> z >= -3 ? 90 : 55, 0, 60, 0), "a cliff's foot to the north");
        assertFalse(sheltered((x, z) -> x == 0 && z == 0 ? 62 : 90, 0, 60, 0), "a thin roof over it, open sky through it");
        assertFalse(sheltered((x, z) -> Math.abs(x) <= 4 && Math.abs(z) <= 4 ? 64 : 58, 0, 60, 0), "under a house's roof out on the land");
        assertTrue(ROUND >= 4 && COVER_ROUND >= 4, "far enough in that a roost at a cave's mouth is none");
    }

    @Test
    void homesStayInReachOfTheChunksMaking() {
        assertTrue(EDGE >= 2, "what a home reads round it (its 5 by 5 of ceiling) stays in the chunk being made");
        assertTrue(EDGE * 2 < 16);
        assertTrue(COVER > 0 && FLOOR_CLEAR > 0);
        assertTrue(DROP_MIN < DROP_TALL && DROP_TALL <= DROP_LOOK);
        assertTrue(PATCH_MIN > 0 && PATCH_MIN <= 25);
        assertTrue(DEN_CLEAR > com.explorationremix.creature.bat.BatRules.HUNTER_RUN, "the den's lizards out of startling reach");
        assertTrue(DEN_CLEAR > MossbackEntity.GUARD_RANGE + com.explorationremix.creature.bat.BatRules.HUNTER,
                "out of reach of its guard roaming round the den");
    }
}
