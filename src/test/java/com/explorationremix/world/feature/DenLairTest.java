package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Route;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.TerrainSettings;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The den gates' lairs ({@link DenLair}): where the den may go on the landing ring, the scraps round it and, since
 * 0.28.6, the den's look (the nest, its rim and scoops, the bone heap, the moss, spore stalks, claw marks and skins),
 * all from the plan alone, and the den's floor search against a made-up floor. Only the helper: DenLairFeature itself
 * is a Feature, which needs the game's registries.
 */
class DenLairTest {
    private static final long[] SEEDS = {8675309L, 12345L, -42L};

    /** Every den gate of the cells round the origin, for a few seeds, with the seed each belongs to. */
    private static List<Object[]> gates() {
        List<Object[]> out = new ArrayList<>();
        for (long seed : SEEDS) {
            Terrain t = new Terrain(TerrainSettings.defaults(), -64, seed);
            for (int cx = -2; cx <= 2; cx++)
                for (int cz = -2; cz <= 2; cz++)
                    for (Plans.Gate g : t.plans.denGates(cx, cz)) out.add(new Object[]{seed, g, t.plans.ramp(g)});
        }
        return out;
    }

    @Test
    void theDensSpotsKeepToTheRingClearOfTheRampAndTheMouth() {
        int spots = 0, lairs = 0, minSpots = Integer.MAX_VALUE, few = 0;
        for (Object[] e : gates()) {
            long seed = (Long) e[0];
            Plans.Gate g = (Plans.Gate) e[1];
            Route.Link ramp = (Route.Link) e[2];
            DenLair l = DenLair.of(seed, g, ramp);
            lairs++;
            assertFalse(l.spots.isEmpty(), "a den gate with nowhere for its den");
            minSpots = Math.min(minSpots, l.spots.size());
            if (l.spots.size() < 8) few++;
            spots += l.spots.size();
            double rampA = Math.atan2(ramp.z2() - g.uz, ramp.x2() - g.ux);
            assertEquals(rampA, l.rampAngle, 1e-9, "the ramp's direction, from the landing centre to its far end");
            Set<Long> seen = new HashSet<>();
            double prev = -1;
            for (int i = 0; i < l.spots.size(); i++) {
                int[] s = l.spots.get(i);
                assertTrue(seen.add(((long) s[0] << 32) ^ (s[1] & 0xFFFFFFFFL)), "spots are distinct");
                assertEquals(l.chunkX, s[0] >> 4, "every spot in the den's chunk (x)");
                assertEquals(l.chunkZ, s[1] >> 4, "every spot in the den's chunk (z)");
                double dx = s[0] + 0.5 - g.ux, dz = s[1] + 0.5 - g.uz, d = Math.hypot(dx, dz);
                assertTrue(d >= DenLair.RING_MIN - 1e-9 && d <= DenLair.RING_MAX + 1e-9, "on the ring: " + d);
                assertTrue(DenLair.angleOff(Math.atan2(dz, dx), rampA) >= Math.toRadians(60) - 1e-9, "at least 60 degrees off the ramp");
                assertFalse(DenLair.mouth2x2(g, s[0], s[1], l.floorY), "the lizard's 2 x 2 clear of the passage's mouth");
                // the lizard's 2 x 2 never touches the mouth's hole at the landing floor, by the plain passage numbers too
                for (int ox = 0; ox < 2; ox++)
                    for (int oz = 0; oz < 2; oz++)
                        for (int y = l.floorY - 1; y <= l.floorY; y++) {
                            double t = g.tAt(y);
                            double pd = Math.hypot(s[0] + ox + 0.5 - g.px(t), s[1] + oz + 0.5 - g.pz(t));
                            assertTrue(pd > g.radiusAt(t) + 1.1, "clear of the passage's edge and its noise");
                        }
                // the first is the lair's centre, the rest nearest it first
                double fromCentre = Math.hypot(s[0] + 1 - l.centreX, s[1] + 1 - l.centreZ);
                if (i == 0) assertEquals(0, fromCentre, 1e-9);
                assertTrue(fromCentre >= prev - 1e-9, "nearest the centre first");
                prev = fromCentre;
            }
            // what MossbackDen's tile asks of a gate den: near the landing centre and its floor
            assertTrue(Math.hypot(l.centreX - g.ux, l.centreZ - g.uz) < 24 - 2);
            assertTrue(Math.abs(l.floorY - g.uFloor) + DenLair.DEN_UP < 10);
        }
        System.out.printf("den lairs: %d, %.1f den spots each (min %d, %d with fewer than 8)%n", lairs, spots / (double) lairs, minSpots, few);
        assertTrue(minSpots >= 4, "a den has a few spots to try");
    }

    @Test
    void scrapsStayNearTheDenOffTheNestAndOutOfTheMouth() {
        int[] looks = new int[4];
        int[] turns = new int[4];
        double inner = 0, outer = 0;
        int lairs = 0;
        for (Object[] e : gates()) {
            long seed = (Long) e[0];
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of(seed, g, (Route.Link) e[2]);
            lairs++;
            assertTrue(l.scraps.size() >= DenLair.SCRAPS_MIN - 2 && l.scraps.size() <= DenLair.SCRAPS_MAX, "scraps: " + l.scraps.size());
            Set<Long> seen = new HashSet<>();
            for (DenLair.Point p : l.scraps) {
                assertTrue(seen.add(((long) p.x() << 32) ^ (p.z() & 0xFFFFFFFFL)), "one scrap to a column");
                double d = Math.hypot(p.x() + 0.5 - l.centreX, p.z() + 0.5 - l.centreZ);
                assertTrue(d <= DenLair.REACH + 1, "within reach of the den: " + d);
                assertTrue(d >= DenLair.RIM_OUT - 0.5, "never on the nest or its rim: " + d);
                assertEquals(0, l.heap(p.x(), p.z()), "never on the bone heap");
                assertTrue(DenLair.mayReach(g, p.x(), p.z(), p.x(), p.z()), "the chunk holding it decorates this lair");
                looks[p.look()]++;
                turns[p.turn()]++;
                if (d < 10) inner++;
                else if (d >= 20) outer++;
            }
            for (int[] s : l.spots) assertTrue(DenLair.mayReach(g, s[0], s[1], s[0], s[1]));
            // the same lair every time it is asked for
            DenLair again = DenLair.of(seed, g, (Route.Link) e[2]);
            assertEquals(l.scraps, again.scraps);
            assertEquals(l.skins, again.skins);
            assertEquals(l.spots.size(), again.spots.size());
            for (int i = 0; i < l.spots.size(); i++) assertArrayEquals(l.spots.get(i), again.spots.get(i));
        }
        for (int k = 0; k < 4; k++) {
            assertTrue(looks[k] > 0, "look " + k + " is used");
            assertTrue(turns[k] > 0, "turn " + k + " is used");
        }
        // denser near the den: per block of floor plan, the ring from the nest to 10 holds more than the ring from 20 to 30
        double innerDensity = inner / (Math.PI * (100 - DenLair.RIM_OUT * DenLair.RIM_OUT)), outerDensity = outer / (Math.PI * (900 - 400));
        System.out.printf("scraps per 100 blocks: %.2f within 10 of the den, %.2f from 20 to 30 (%d lairs)%n",
                innerDensity * 100 / lairs, outerDensity * 100 / lairs, lairs);
        assertTrue(innerDensity > outerDensity * 2, "denser near the den");
    }

    @Test
    void theMouthIsTheHoleThePassageCutsInTheLandingFloor() {
        for (Object[] e : gates()) {
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
            double t = g.tAt(l.floorY - 1);
            int x = (int) Math.floor(g.px(t)), z = (int) Math.floor(g.pz(t));
            assertTrue(l.mouth(x, l.floorY, z), "on the passage's centre line at the floor");
            assertTrue(l.mouth(x, l.floorY - 3, z), "down in it");
            assertFalse(l.mouth(x, l.floorY + 6, z), "the landing's air and the ramp above it are not the mouth");
            int[] s = l.spots.get(0);
            assertFalse(l.mouth(s[0], l.floorY, s[1]), "the den's spot is not the mouth");
        }
    }

    @Test
    void theDenTakesTheFirstSpotWhoseFloorFits() {
        Object[] e = gates().get(3);
        Plans.Gate g = (Plans.Gate) e[1];
        DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
        assertTrue(l.spots.size() >= 3);
        int[] first = l.spots.get(0), second = l.spots.get(1), third = l.spots.get(2);
        int floor = l.floorY;
        // a flat floor everywhere: the first spot, at the highest height that fits
        assertArrayEquals(new int[]{first[0], floor + 1, first[1]}, l.den((x, y, z) -> y <= floor + 1, null));
        // the first spot has no room, the second has it a block lower
        DenLair.Floor strict = (x, y, z) -> (x == second[0] && z == second[1] && y == floor - 1) || (x == third[0] && z == third[1] && y == floor);
        assertArrayEquals(new int[]{second[0], floor - 1, second[1]}, l.den(strict, null));
        // no room for the lizard anywhere: the den alone where it fits, still in order
        DenLair.Floor loose = (x, y, z) -> x == third[0] && z == third[1] && y == floor;
        assertArrayEquals(new int[]{third[0], floor, third[1]}, l.den((x, y, z) -> false, loose));
        // heights outside the scan are never asked about, and no floor at all gives no den
        assertNull(l.den((x, y, z) -> y > floor + DenLair.DEN_UP || y < floor - DenLair.DEN_DOWN, null));
        assertNull(l.den((x, y, z) -> false, (x, y, z) -> false));
    }

    // ------------------------------------------------------------------------------------------------ the look (0.28.6)

    @Test
    void theNestIsBeddingWithAScoopForEachLizardInsideARimWithAGap() {
        int lairs = 0, scoopsAll = 0;
        double rimCells = 0, gapCells = 0, highRim = 0;
        for (Object[] e : gates()) {
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
            lairs++;
            int cx = (int) Math.floor(l.centreX), cz = (int) Math.floor(l.centreZ);
            // the den's own two by two (the first spot's) is a scoop in the middle of the bedding
            int[] first = l.spots.get(0);
            for (int dx = 0; dx < 2; dx++)
                for (int dz = 0; dz < 2; dz++) assertEquals(2, l.bedding(first[0] + dx, first[1] + dz), "the den's own scoop");
            assertTrue(l.scoops.size() >= DenLair.SCOOPS - 1 && l.scoops.size() <= DenLair.SCOOPS, "scoops: " + l.scoops.size());
            scoopsAll += l.scoops.size();
            int scoopCells = 0, bedCells = 0;
            int[] looks = new int[4];
            for (int x = cx - 8; x <= cx + 8; x++)
                for (int z = cz - 8; z <= cz + 8; z++) {
                    double d = Math.hypot(x + 0.5 - l.centreX, z + 0.5 - l.centreZ);
                    int bed = l.bedding(x, z), rim = l.rim(x, z);
                    assertEquals(d <= DenLair.NEST_R, bed >= 0, "bedding just within the nest's radius: " + d);
                    if (bed >= 0) {
                        bedCells++;
                        looks[bed]++;
                        if (bed == 2) scoopCells++;
                        assertEquals(0, rim, "no rim on the bedding");
                    }
                    assertTrue(rim >= 0 && rim <= DenLair.RIM_LAYERS, "rim layers: " + rim);
                    if (d > DenLair.RIM_OUT || d <= DenLair.NEST_R) assertEquals(0, rim, "the rim only round the bedding");
                    if (Math.abs(d - DenLair.RIM_PEAK) < 0.5) {
                        double off = DenLair.angleOff(Math.atan2(z + 0.5 - l.centreZ, x + 0.5 - l.centreX), l.gapAngle);
                        if (off < Math.toRadians(20)) {
                            gapCells++;
                            assertEquals(0, rim, "the gap towards the landing's middle is open");
                        } else if (off > Math.toRadians(60)) {
                            rimCells++;
                            if (rim >= 3) highRim++;
                        }
                    }
                }
            // a two by two scoop for the den and each of the others, never merged into one hollow
            assertEquals(4 * (1 + l.scoops.size()), scoopCells, "scoop cells");
            assertTrue(scoopCells < bedCells / 2, "the scoops are hollows in the bedding, not all of it");
            for (int k = 0; k < 4; k++) assertTrue(looks[k] > 0 || k == 3, "bedding look " + k + " in every nest");
            for (int i = 0; i < l.scoops.size(); i++) {
                int[] a = l.scoops.get(i);
                // its two by two inside the bedding, clear of the den's and of the others'
                assertTrue(Math.hypot(a[0] - l.centreX, a[1] - l.centreZ) + Math.sqrt(0.5) <= DenLair.NEST_R, "each scoop inside the bedding");
                assertTrue(Math.max(Math.abs(a[0] - first[0] - 1), Math.abs(a[1] - first[1] - 1)) >= 2, "clear of the den's scoop");
                for (int j = 0; j < i; j++) {
                    int[] b = l.scoops.get(j);
                    assertTrue(Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1])) >= 2, "scoops apart");
                }
            }
        }
        System.out.printf("nest rims: %.0f%% of the ring at %d+ layers, %d gap cells checked (%d lairs); %.2f scoops besides the den's%n",
                100 * highRim / rimCells, 3, (int) gapCells, lairs, scoopsAll / (double) lairs);
        assertTrue(scoopsAll > lairs * (DenLair.SCOOPS - 0.5), "nearly always all the scoops");
        assertTrue(gapCells > 0 && highRim / rimCells > 0.6, "the rim stands two or more layers high most of the way round");
    }

    @Test
    void theBoneHeapLiesBesideTheNestRoundTheRingFromTheRamp() {
        for (Object[] e : gates()) {
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
            double fromNest = Math.hypot(l.heapX - l.centreX, l.heapZ - l.centreZ);
            assertTrue(fromNest > DenLair.NEST_R + 1.5 && fromNest < DenLair.HEAP_AWAY + 1.5, "beside the nest: " + fromNest);
            // round the ring the way that leads away from the ramp (or less towards it, for a nest across from it)
            double nestA = Math.atan2(l.centreZ - g.uz, l.centreX - g.ux), heapA = Math.atan2(l.heapZ - g.uz, l.heapX - g.ux);
            double otherWay = nestA - Math.IEEEremainder(heapA - nestA, 2 * Math.PI);
            assertTrue(DenLair.angleOff(heapA, l.rampAngle) + 1e-9 >= DenLair.angleOff(otherWay, l.rampAngle), "the side away from the ramp");
            int hx = (int) Math.floor(l.heapX), hz = (int) Math.floor(l.heapZ);
            int top = l.heap(hx, hz), cells = 0;
            for (int x = hx - 4; x <= hx + 4; x++)
                for (int z = hz - 4; z <= hz + 4; z++) {
                    int n = l.heap(x, z);
                    double d = Math.hypot(x + 0.5 - l.heapX, z + 0.5 - l.heapZ);
                    assertEquals(d <= DenLair.HEAP_R, n > 0, "the heap's footprint: " + d);
                    assertTrue(n <= 8);
                    if (n > 0) cells++;
                    if (d > 1.6) assertTrue(n <= top, "highest in the middle");
                }
            assertTrue(top >= 4, "piled high in the middle: " + top);
            assertTrue(cells >= 16, "a heap, not a pile of three: " + cells);
            int[] first = l.spots.get(0);
            for (int dx = 0; dx < 2; dx++)
                for (int dz = 0; dz < 2; dz++) assertEquals(0, l.heap(first[0] + dx, first[1] + dz), "never on the den");
        }
    }

    @Test
    void mossCoversTheRockNearTheDenInPatchesAndThinsOut() {
        double nearCover = 0, nearN = 0, midCover = 0, midN = 0, farCover = 0;
        for (Object[] e : gates()) {
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
            int cx = (int) Math.floor(l.centreX), cz = (int) Math.floor(l.centreZ);
            for (int x = cx - 18; x <= cx + 18; x++)
                for (int z = cz - 18; z <= cz + 18; z++)
                    for (int y = l.floorY + 6; y <= l.floorY + 8; y++) {           // the walls and ceiling, above the rubbed band
                        double d = Math.sqrt(Math.pow(x + 0.5 - l.centreX, 2) + Math.pow(z + 0.5 - l.centreZ, 2) + Math.pow((y - l.floorY) * 0.75, 2));
                        boolean m = l.mossy(x, y, z);
                        assertEquals(m, l.mossy(x, y, z), "the same answer every time");
                        if (d < DenLair.MOSS_FULL) { nearN++; if (m) nearCover++; }
                        else if (d > 9 && d < 11) { midN++; if (m) midCover++; }
                        else if (d >= DenLair.MOSS_R) { if (m) farCover++; }
                    }
            // and the carpets and stalks never lie on the nest
            for (int x = cx - 5; x <= cx + 5; x++)
                for (int z = cz - 5; z <= cz + 5; z++)
                    if (Math.hypot(x + 0.5 - l.centreX, z + 0.5 - l.centreZ) <= DenLair.RIM_OUT) assertFalse(l.stalk(x, l.floorY, z));
        }
        System.out.printf("moss cover: %.0f%% near the den, %.0f%% 9-11 blocks out%n", 100 * nearCover / nearN, 100 * midCover / midN);
        assertTrue(nearCover / nearN > 0.8, "near the den the rock is mossed over but for patches");
        assertTrue(midCover / midN > 0.15 && midCover / midN < 0.7, "thinning out in patches further off");
        assertEquals(0, farCover, "none beyond the moss's reach");
    }

    @Test
    void sporeStalksGlowRoundTheNestInClumpsAndClawMarksStayLowAndNear() {
        int lairs = 0, stalks = 0, marks = 0, fewest = Integer.MAX_VALUE;
        for (Object[] e : gates()) {
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of((Long) e[0], g, (Route.Link) e[2]);
            lairs++;
            int cx = (int) Math.floor(l.centreX), cz = (int) Math.floor(l.centreZ), n = 0;
            for (int x = cx - 16; x <= cx + 16; x++)
                for (int z = cz - 16; z <= cz + 16; z++) {
                    if (l.stalk(x, l.floorY, z)) {
                        n++;
                        double d = Math.hypot(x + 0.5 - l.centreX, z + 0.5 - l.centreZ);
                        assertTrue(d > DenLair.RIM_OUT && d < DenLair.MOSS_R, "round the nest, within the moss: " + d);
                        assertEquals(0, l.heap(x, z), "not on the heap");
                    }
                    for (int y = l.floorY - 3; y <= l.floorY + 8; y++)
                        if (l.marks(x, y, z)) {
                            marks++;
                            assertTrue(y >= l.floorY - 1 && y <= l.floorY + DenLair.MARKS_UP, "low on the wall: " + (y - l.floorY));
                            assertTrue(Math.hypot(x + 0.5 - l.centreX, z + 0.5 - l.centreZ) <= DenLair.MARKS_R, "near the den");
                        }
                }
            stalks += n;
            fewest = Math.min(fewest, n);
            // the skins: a few, near the den, never on the heap, and a block or more apart
            assertTrue(l.skins.size() >= DenLair.SKINS_MIN - 1 && l.skins.size() <= DenLair.SKINS_MAX, "skins: " + l.skins.size());
            for (DenLair.Point p : l.skins) {
                double d = Math.hypot(p.x() + 0.5 - l.centreX, p.z() + 0.5 - l.centreZ);
                assertTrue(d >= DenLair.SKIN_NEAR - 1 && d <= DenLair.SKIN_FAR + 1, "near the den: " + d);
                assertEquals(0, l.heap(p.x(), p.z()));
                assertTrue(p.look() >= 0 && p.look() <= 2 && p.turn() >= 0 && p.turn() <= 3);
                assertSame(p, l.skin(p.x(), p.z()));
            }
        }
        System.out.printf("spore stalks: %.1f a den on a flat floor (fewest %d); claw marks: %.1f a den (of every open block)%n",
                stalks / (double) lairs, fewest, marks / (double) lairs);
        assertTrue(fewest >= 6, "every den shows a few glowing stalks");
        assertTrue(stalks / (double) lairs < 40, "a scatter, not a field");
    }
}
