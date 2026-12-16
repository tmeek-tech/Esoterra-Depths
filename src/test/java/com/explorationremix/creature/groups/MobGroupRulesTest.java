package com.explorationremix.creature.groups;

import com.explorationremix.creature.groups.MobGroupRules.Home;
import com.explorationremix.creature.groups.MobGroupRules.Kind;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static com.explorationremix.creature.groups.MobGroupRules.*;
import static org.junit.jupiter.api.Assertions.*;

/** Vanilla's hostile mobs in groups: where each kind lives, how big a group is, how many round a player, how it holds together. */
class MobGroupRulesTest {

    @Test
    void eachKindLivesInItsOwnHome() {
        // 0.39.1: the undead (Taran's "zombies, skeletons, strays, drowned, and husks") only in ruin sites
        for (Kind k : new Kind[]{Kind.ZOMBIES, Kind.SKELETONS, Kind.HUSKS, Kind.STRAYS, Kind.DROWNED})
            assertEquals(Home.RUINS, k.home, k + " lives in the ruins");
        assertEquals(Home.DARK_OAK, Kind.SPIDERS.home);
        assertEquals(Home.DARK_OAK, Kind.WITCHES.home);
        assertEquals(Home.GREEN_CAVES, Kind.CREEPERS.home);
        assertEquals(Home.GREEN_CAVES, Kind.SLIMES.home);
        // every home has a kind, and every kind it gets is its own
        for (Home h : Home.values())
            for (double roll = 0.0; roll < 1.0; roll += 0.05) assertEquals(h, kindFor(h, roll).home, h + " at " + roll);
    }

    @Test
    void surfaceAndCaveHomes() {
        assertEquals(Home.DARK_OAK, surfaceHome(true));
        assertNull(surfaceHome(false), "woods, deserts, snowy land, plains: no home by their land (the undead are at the ruins)");
        assertEquals(Home.GREEN_CAVES, caveHome(true));
        assertNull(caveHome(false), "ordinary caves, the caves under a forest, the Blue Reaches: nothing");
    }

    @Test
    void ruinsTakeGroupsOnlyAtNight() {
        assertTrue(ruinsOpen(true), "at night (a thunderstorm's dark counts, as the game's own night does)");
        assertFalse(ruinsOpen(false), "by day, even in a ruin's shade (the day card's first option)");
    }

    @Test
    void aRuinsKindGoesByItsSpot() {
        for (double roll = 0.0; roll < 1.0; roll += 0.01) {
            assertEquals(Kind.DROWNED, ruinKind(2, false, false, roll), "water two deep: drowned");
            assertEquals(Kind.DROWNED, ruinKind(9, true, false, roll), "an ocean ruin's, a desert temple's pool");
            Kind desert = ruinKind(0, true, false, roll);
            assertTrue(desert == Kind.HUSKS || desert == Kind.SKELETONS, "a desert: husks or skeletons, not " + desert);
            Kind snow = ruinKind(0, false, true, roll);
            assertTrue(snow == Kind.STRAYS || snow == Kind.ZOMBIES, "snowy land: strays or zombies, not " + snow);
            Kind green = ruinKind(1, false, false, roll);
            assertTrue(green == Kind.ZOMBIES || green == Kind.SKELETONS, "elsewhere zombies or skeletons (a puddle is no water), not " + green);
        }
        int husks = 0, strays = 0, skeletons = 0;
        for (int i = 0; i < 1000; i++) {
            double roll = (i + 0.5) / 1000.0;
            if (ruinKind(0, true, false, roll) == Kind.HUSKS) husks++;
            if (ruinKind(0, false, true, roll) == Kind.STRAYS) strays++;
            if (ruinKind(0, false, false, roll) == Kind.SKELETONS) skeletons++;
        }
        assertEquals(600, husks, "six desert groups in ten are husks");
        assertEquals(500, strays, "half the snowy groups are strays");
        assertEquals(500, skeletons, "half the rest are skeletons (Taran, 1 Dec: about half each)");
    }

    @Test
    void twoGroupsKeptAThirdNowAndThen() {
        assertTrue(wantGroup(0, KEPT, MOST, 0.0));
        assertTrue(wantGroup(1, KEPT, MOST, FILL_CHANCE - 1e-9));
        assertFalse(wantGroup(1, KEPT, MOST, FILL_CHANCE), "only some looks fill");
        assertTrue(wantGroup(KEPT, KEPT, MOST, TOP_UP_CHANCE - 1e-9), "the third comes now and then");
        assertFalse(wantGroup(KEPT, KEPT, MOST, TOP_UP_CHANCE));
        for (double roll = 0.0; roll < 1.0; roll += 0.01) {
            assertFalse(wantGroup(MOST, KEPT, MOST, roll), "never a fourth");
            assertFalse(wantGroup(MOST + 2, KEPT, MOST, roll));
        }
        assertTrue(TOP_UP_CHANCE < FILL_CHANCE, "a look whose roll misses the fill brings nothing (the spawner skips it)");
        assertEquals(2, KEPT);
        assertEquals(3, MOST);
    }

    @Test
    void aStragglerIsNoGroup() {
        assertFalse(stillAGroup(0));
        assertFalse(stillAGroup(1), "the last of a group, left behind, does not hold off a new one");
        assertTrue(stillAGroup(2), "a coven of two is a group");
        assertTrue(stillAGroup(5));
    }

    @Test
    void endermenAloneAndRare() {
        assertTrue(wantEnderman(0, 0.0, ENDERMAN_CHANCE));
        assertFalse(wantEnderman(0, ENDERMAN_CHANCE, ENDERMAN_CHANCE));
        assertFalse(wantEnderman(1, 0.0, ENDERMAN_CHANCE), "at most one round a player");
        assertFalse(wantEnderman(0, 0.0, 0.0), "a chance of 0 brings none");
        assertTrue(ENDERMAN_CHANCE <= 0.05);
    }

    @Test
    void groupsOfThreeToFiveCovensOfTwo() {
        Set<Integer> seen = new java.util.TreeSet<>();
        for (Kind k : EnumSet.complementOf(EnumSet.of(Kind.WITCHES)))
            for (double roll = 0.0; roll < 1.0; roll += 0.001) {
                int n = size(k, SIZE_MIN, SIZE_MAX, roll);
                assertTrue(n >= 3 && n <= 5, k + " " + n);
                seen.add(n);
            }
        assertEquals(Set.of(3, 4, 5), seen, "every size comes up");
        assertEquals(5, size(Kind.ZOMBIES, SIZE_MIN, SIZE_MAX, 0.999999));
        assertEquals(3, size(Kind.SKELETONS, SIZE_MIN, SIZE_MAX, 0.0));
        for (double roll = 0.0; roll < 1.0; roll += 0.1) assertEquals(COVEN, size(Kind.WITCHES, SIZE_MIN, SIZE_MAX, roll));
        // settings out of order or too small still make a group
        assertEquals(4, size(Kind.CREEPERS, 4, 4, 0.7));
        assertEquals(2, size(Kind.CREEPERS, 1, 1, 0.5), "never fewer than two");
        int n = size(Kind.SLIMES, 6, 3, 0.5);
        assertTrue(n >= 3 && n <= 6, "min over max: " + n);
    }

    @Test
    void aGroupComesOutWholeOrNotAtAll() {
        assertEquals(2, fewest(Kind.WITCHES, 2), "a coven is both witches");
        assertEquals(3, fewest(Kind.ZOMBIES, 5));
        assertEquals(3, fewest(Kind.SKELETONS, 4));
        assertEquals(3, fewest(Kind.SPIDERS, 3));
        assertEquals(2, fewest(Kind.CREEPERS, 2), "a group of two (settings) needs both");
    }

    @Test
    void theRuinsHaveZombieGroupsAndSkeletonGroupsAboutHalfEach() {
        int skeletons = 0, zombies = 0;
        for (int i = 0; i < 1000; i++) {
            Kind k = kindFor(Home.RUINS, (i + 0.5) / 1000.0);
            if (k == Kind.SKELETONS) skeletons++;
            else if (k == Kind.ZOMBIES) zombies++;
            else fail("the ruins brought " + k);
        }
        assertEquals(500, skeletons, "Taran's card: about half each");
        assertEquals(500, zombies);
        assertNotEquals(Kind.ZOMBIES.id(), Kind.SKELETONS.id(), "each kind is saved under its own name");
    }

    @Test
    void anOldMixedGroupPartsByKind() {
        assertEquals(Kind.SKELETONS, Kind.saved(LEGACY_UNDEAD, true), "a skeleton of an old mixed group goes with the skeletons");
        assertEquals(Kind.ZOMBIES, Kind.saved(LEGACY_UNDEAD, false), "a zombie (or zombie villager) with the zombies");
        for (Kind k : Kind.values()) {
            assertEquals(k, Kind.saved(k.id(), false), "every kind reads back as itself");
            assertEquals(k, Kind.saved(k.id(), true));
        }
        assertNull(Kind.saved("ghasts", false), "a name no kind has is no group");
        assertNull(Kind.saved("", true));
    }

    @Test
    void picksByWeight() {
        double[] w = {95, 5};
        assertEquals(0, pick(w, 0.0));
        assertEquals(0, pick(w, 0.94));
        assertEquals(1, pick(w, 0.96));
        assertEquals(1, pick(w, 1.0));
        assertEquals(-1, pick(new double[]{0, 0}, 0.5), "no weights: nothing picked");
        assertEquals(1, pick(new double[]{0, 3}, 0.0));
        assertEquals(0, pick(new double[]{3, -1}, 0.99), "negative weights count as none");
        // a dark oak forest's spiders: 50 spiders, 50 cave spiders damped to 25, so a third are cave spiders
        int cave = 0;
        for (int i = 0; i < 300; i++) if (pick(new double[]{50, 50 * CAVE_SPIDER_DAMPING}, (i + 0.5) / 300.0) == 1) cave++;
        assertEquals(100, cave);
    }

    @Test
    void spotsKeepVanillasDistances() {
        assertTrue(spotOk(30, 30, 500));
        assertFalse(spotOk(NEAR - 0.1, 60, 500), "too near some player");
        assertFalse(spotOk(30, DESPAWN + 1, 500), "so far from its player that vanilla would remove it at once");
        assertFalse(spotOk(30, 30, NEAR - 1), "too near the world's spawn");
        assertTrue(spotOk(NEAR, DESPAWN, NEAR));
    }

    @Test
    void holdingTogether() {
        assertFalse(strayed(LEASH));
        assertTrue(strayed(LEASH + 0.1));
        assertTrue(caughtUp(CLOSE));
        assertFalse(caughtUp(CLOSE + 0.1));
        assertTrue(CLOSE < LEASH, "a member walking back stops well inside the leash, so it does not start again at once");
        assertTrue(LEASH < ALERT, "the whole group hears a fight");
        assertTrue(SPREAD <= LEASH, "a new group comes out within its leash");
    }

    @Test
    void aGroupNeverFallsOutAmongItself() {
        assertTrue(spared(true, true, false), "a skeleton's arrow does not hurt a zombie of its group, or of the next group");
        assertFalse(spared(true, true, true), "a creeper's blast hurts the groups round it too");
        assertFalse(spared(true, false, false), "a grouped skeleton's arrow hurts a monster in no group as in vanilla");
        assertFalse(spared(false, true, false), "and a monster in no group hurts a grouped one");
    }

    @Test
    void despawningTogether() {
        assertTrue(heldByLeader(false, 10, true), "a member with its group waits for its leader");
        assertTrue(heldByLeader(false, KEEP, true));
        assertFalse(heldByLeader(false, KEEP + 1, true), "a member lost from its group despawns on its own");
        assertFalse(heldByLeader(true, 0, true), "the leader despawns as vanilla has it");
        assertFalse(heldByLeader(false, 5, false), "a leader that never despawns holds nobody back");
    }

    @Test
    void onlyVanillasOwnMonstersFromTheBiomesOwnList() {
        assertTrue(takenOff("minecraft", true, true));
        assertFalse(takenOff("minecraft", true, false), "a witch hut's witches, a monument's guardians, an outpost's pillagers stay");
        assertFalse(takenOff("minecraft", false, true), "the pack's jungles list ocelots among their monsters: they stay");
        assertFalse(takenOff("othermod", true, true), "other mods' monsters stay");
    }

    @Test
    void distancesFitVanillas() {
        assertTrue(NEAR < SURFACE_FAR && SURFACE_FAR + SPREAD < DESPAWN, "a surface group comes out where vanilla would keep it");
        assertTrue(CAVE_NEAR < CAVE_FAR && Math.hypot(CAVE_FAR, CAVE_HEIGHT) + SPREAD < DESPAWN);
        assertTrue(COUNT_RADIUS >= SURFACE_FAR, "a group counts round the player it came out for");
        assertTrue(NEAR < RUINS_FAR && RUINS_FAR + SPREAD < DESPAWN && RUINS_FAR <= COUNT_RADIUS, "a ruin group comes out where vanilla keeps it, and counts");
        assertTrue(ROAD_SHARE > 0 && ROAD_SHARE < 1, "the roads now and then");
        assertTrue(KEEP < DESPAWN);
    }
}
