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
 * The den gates' lairs ({@link DenLair}): where the den may go on the landing ring, the den's look since 0.28.6 (the
 * nest, its rim and scoops, and the moss) and since 0.32.4 the few bone blocks round it, all from the plan alone, and
 * the den's floor search against a made-up floor. Only the helper: DenLairFeature itself is a Feature, which needs the
 * game's registries.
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
    void aFewBonesLieOnTheLandingFloorRoundTheNestApartAndOutOfTheWay() {
        int[] axes = new int[3];
        int lairs = 0, bones = 0, fewest = Integer.MAX_VALUE, loose = 0, gaps = 0;
        double gapSum = 0;
        java.util.List<Double> denGaps = new java.util.ArrayList<>();
        int[] counts = new int[DenLair.BONES_MAX + 1];
        for (Object[] e : gates()) {
            long seed = (Long) e[0];
            Plans.Gate g = (Plans.Gate) e[1];
            DenLair l = DenLair.of(seed, g, (Route.Link) e[2]);
            lairs++;
            assertTrue(l.bones.size() <= DenLair.BONES_MAX, "bones: " + l.bones.size());
            fewest = Math.min(fewest, l.bones.size());
            bones += l.bones.size();
            double gap = Math.atan2(g.uz - l.centreZ, g.ux - l.centreX);
            assertEquals(l.gapAngle, gap, 1e-9);
            counts[l.bones.size()]++;
            double denGap = 0;
            for (DenLair.Bone b : l.bones) {
                double nb = Double.MAX_VALUE;
                for (DenLair.Bone o : l.bones) if (o != b) nb = Math.min(nb, Math.hypot(b.x() - o.x(), b.z() - o.z()));
                denGap += nb;
            }
            denGaps.add(denGap / l.bones.size());
            for (int i = 0; i < l.bones.size(); i++) {
                DenLair.Bone b = l.bones.get(i);
                double d = Math.hypot(b.x() + 0.5 - l.centreX, b.z() + 0.5 - l.centreZ);
                assertTrue(d > DenLair.RIM_OUT + 0.5 && d <= DenLair.BONES_CRAMPED.far() + 1, "round the nest, off its rim: " + d);
                assertTrue(d < DenLair.REACH, "inside the lair's reach");
                assertEquals(-1, l.bedding(b.x(), b.z()), "never on the bedding");
                assertEquals(0, l.rim(b.x(), b.z()), "never on the rim");
                // on the landing's floor, never out past its wall, where the ground is rock
                double fromLanding = Math.hypot(b.x() + 0.5 - g.ux, b.z() + 0.5 - g.uz);
                assertTrue(fromLanding <= g.landR * DenLair.BONES_CRAMPED.floor(), "on the landing floor: " + fromLanding);
                double way = Math.atan2(b.z() + 0.5 - g.uz, b.x() + 0.5 - g.ux);
                assertTrue(DenLair.angleOff(way, l.rampAngle) >= DenLair.BONES_RAMP, "out of the ramp's way up");
                // clear of the hole the passage cuts, by the plain passage numbers too
                for (int y = l.floorY - 1; y <= l.floorY + 1; y++) {
                    double t = g.tAt(y);
                    if (Double.isNaN(t)) continue;
                    assertTrue(Math.hypot(b.x() + 0.5 - g.px(t), b.z() + 0.5 - g.pz(t)) > g.radiusAt(t) + 1.9, "clear of the mouth");
                }
                assertFalse(l.mouth(b.x(), l.floorY, b.z()), "the feature never finds it in the mouth");
                boolean strict = DenLair.boneMayLie(g, l.rampAngle, l.floorY, l.centreX, l.centreZ, gap, DenLair.BONES_RULE, b.x(), b.z());
                assertTrue(strict || DenLair.boneMayLie(g, l.rampAngle, l.floorY, l.centreX, l.centreZ, gap, DenLair.BONES_CRAMPED, b.x(), b.z()));
                if (!strict) loose++;
                double nearest = Double.MAX_VALUE;
                for (int j = 0; j < l.bones.size(); j++) {
                    if (j == i) continue;
                    DenLair.Bone o = l.bones.get(j);
                    double apart = Math.hypot(b.x() - o.x(), b.z() - o.z());
                    nearest = Math.min(nearest, apart);
                    assertTrue(apart >= DenLair.BONES_CRAMPED.apart(), "scattered, not a pile");
                    if (j < i && apart < DenLair.BONES_APART) loose++;
                }
                if (nearest < Double.MAX_VALUE) { gapSum += nearest; gaps++; }
                assertTrue(b.axis() >= 0 && b.axis() <= 2);
                axes[b.axis()]++;
                assertFalse(b.sunk(), "Taran's card pick: every bone lies on the floor");
                assertSame(b, l.bone(b.x(), b.z()));
                assertTrue(DenLair.mayReach(g, b.x(), b.z(), b.x(), b.z()), "the chunk holding it decorates this lair");
                // never on the den's own two by two
                int[] first = l.spots.get(0);
                assertFalse(b.x() - first[0] >= 0 && b.x() - first[0] <= 1 && b.z() - first[1] >= 0 && b.z() - first[1] <= 1);
            }
            assertNull(l.bone((int) Math.floor(l.centreX), (int) Math.floor(l.centreZ)), "none in the nest's middle");
            for (int[] s : l.spots) assertTrue(DenLair.mayReach(g, s[0], s[1], s[0], s[1]));
            // the same lair every time it is asked for
            DenLair again = DenLair.of(seed, g, (Route.Link) e[2]);
            assertEquals(l.bones, again.bones);
            assertEquals(l.spots.size(), again.spots.size());
            for (int i = 0; i < l.spots.size(); i++) assertArrayEquals(l.spots.get(i), again.spots.get(i));
        }
        for (int k = 0; k < 3; k++) assertTrue(axes[k] > bones / 6, "each way of lying turns up: " + java.util.Arrays.toString(axes));
        System.out.printf("bones: %.2f a den (fewest %d, %d lairs, %d by the looser rule), %.2f to the nearest, lying up/x/z %s%n",
                bones / (double) lairs, fewest, lairs, loose, gapSum / gaps, java.util.Arrays.toString(axes));
        java.util.Collections.sort(denGaps);
        long bunched = denGaps.stream().filter(v -> v < 4).count();
        System.out.printf("bones a den 3/4/5: %s; a den's mean gap to the nearest bone: 5th percentile %.2f, median %.2f, under 4 in %d%n",
                java.util.Arrays.toString(java.util.Arrays.copyOfRange(counts, DenLair.BONES_MIN, DenLair.BONES_MAX + 1)),
                denGaps.get(denGaps.size() / 20), denGaps.get(denGaps.size() / 2), bunched);
        assertTrue(bunched * 100 <= lairs, "no den's bones bunch into a little pile, bar the odd cramped one: " + bunched);
        for (int k = DenLair.BONES_MIN; k <= DenLair.BONES_MAX; k++) assertTrue(counts[k] * 10 > lairs, "each count turns up: " + java.util.Arrays.toString(counts));
        assertTrue(fewest >= DenLair.BONES_MIN, "every den gets its few bones");
        assertTrue(bones / (double) lairs > DenLair.BONES_MIN + 0.6, "about as many as asked for: " + bones / (double) lairs);
        assertTrue(gapSum / gaps > 6, "scattered over the floor, not bunched at its first spots: " + gapSum / gaps);
        assertTrue(loose * 30 < bones, "the looser rule only for the odd cramped landing: " + loose);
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
        }
        System.out.printf("moss cover: %.0f%% near the den, %.0f%% 9-11 blocks out%n", 100 * nearCover / nearN, 100 * midCover / midN);
        assertTrue(nearCover / nearN > 0.8, "near the den the rock is mossed over but for patches");
        assertTrue(midCover / midN > 0.15 && midCover / midN < 0.7, "thinning out in patches further off");
        assertEquals(0, farCover, "none beyond the moss's reach");
    }
}
