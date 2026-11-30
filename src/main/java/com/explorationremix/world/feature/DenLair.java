package com.explorationremix.world.feature;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Route;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Where a den gate's lair lies ({@link DenLairFeature}): the Mossback den on the upper landing's floor ring, the bones
 * and scraps strewn within {@link #REACH} blocks of it, and since 0.28.6 the den's look round it (Taran: "Can you
 * improve the look of Mossback dens?"): the nest, the bone heap, the moss overgrowing the rock, its glowing spore
 * stalks, claw marks and shed skins. Everything here is a pure function of the seed and the gate's plan, so every
 * chunk that decorates part of a lair agrees on it; the only thing left to the world is which heights hold a floor or
 * a wall, and each of those questions is asked by one chunk only.
 * <p>
 * The den: hashed spots on the ring {@link #RING_MIN} to {@link #RING_MAX} blocks from the landing centre, at least
 * {@link #RAMP_CLEAR} away from the ramp's direction and with the lizard's 2 x 2 clear of the passage's mouth. They are
 * kept to the one chunk that holds most of them, so that chunk alone tries them against the floor (a chunk sees only
 * the chunks round it, and a lair's far edge is two or three chunks off). The first spot is the lair's centre, which
 * the scatter is laid round; the others follow nearest first, so the den lands as close to that centre as the floor
 * allows.
 * <p>
 * The look (Taran's card picks, 30 Nov 2026): a nest seven or eight blocks across round that centre, of moss bedding with
 * a scoop for the lizards to sleep in (the den's own two by two and {@link #SCOOPS} more), inside a rim of heaped moss
 * with a gap towards the landing's middle, where they come and go; a heap of picked bones beside it, round the ring
 * from the ramp; the den's moss over the floors, walls and ceilings out to {@link #MOSS_R} blocks, thinning out in
 * patches, with its spore stalks glowing faint green round the nest; claw marks on the rock near it, and a few skins
 * the lizards shed. The bone blocks once set into the landing floor are gone (they read as stray blocks).
 */
public final class DenLair {
    /** The den lies this far from the landing centre (blocks, to the middle of its block): on the floor ring round the mouth. */
    public static final double RING_MIN = 7, RING_MAX = 10;
    /** And at least this far round from the ramp's direction (radians), so it is not in the way up. */
    public static final double RAMP_CLEAR = Math.toRadians(60);
    /** Bones and scraps lie within this of the lair's centre (blocks, across). */
    public static final double REACH = 30;
    public static final int SCRAPS_MIN = 18, SCRAPS_MAX = 26;
    /** The den's floor is looked for this far above and below the landing's planned floor (it is noisy by about a block). */
    public static final int DEN_UP = 3, DEN_DOWN = 3;
    /** A scrap's column is scanned from this far above the den's height down to this far below it. */
    public static final int SCAN_ABOVE = 40, SCAN_BELOW = 4;
    private static final int DEN_TRIES = 96;
    /** Keep the den this much clear of the mouth beyond the passage's radius (its edge wanders about a block). */
    private static final double DEN_MOUTH_PAD = 2.5;
    private static final double MOUTH_PAD = 1.5;
    /** No scrap is strewn on the nest or its rim (blocks from the lair's centre), nor on the bone heap. */
    private static final double SCRAP_NEAR = 5.9;
    /** How often each look turns up: ribs and vertebrae, a skull fragment, feathers and fur, shed scales and hide. */
    private static final double[] LOOK_WEIGHTS = {0.34, 0.16, 0.25, 0.25};
    // fresh salts (Plans uses 101-105, 777, 3001, 4101, 4177, 7101-7103, 7400, 7700, 8800, 8811, 8812, 9311; 4203 was
    // the old bone blocks')
    private static final long SALT_DEN = 4201, SALT_SCRAPS = 4202, SALT_LOOK = 4204, SALT_SKINS = 4205;

    // ------------------------------------------------------------------------------------------------ the look
    /** The nest's bedding covers the floor within this of the lair's centre (blocks, to a block's middle). */
    public static final double NEST_R = 3.8;
    /** Its rim of heaped moss runs from the bedding out to RIM_OUT, piled highest at RIM_PEAK, at most RIM_LAYERS. */
    public static final double RIM_PEAK = 4.6, RIM_OUT = 5.4;
    public static final int RIM_LAYERS = 6;
    /** The rim's gap, where the lizards come and go: this far either side of the way to the landing's middle, and
     *  rising again over this much more (radians). */
    static final double RIM_GAP = Math.toRadians(24), RIM_GAP_FADE = Math.toRadians(26);
    /** The scoops in the bedding, a lizard's hollow each, two by two as a lizard lies: the den's own in the middle and
     *  SCOOPS more round it, their middles about SCOOP_AWAY from the centre (on the corners of blocks). */
    public static final int SCOOPS = 3;
    static final double SCOOP_AWAY = 2.4;
    /** The bone heap beside the nest: its middle HEAP_AWAY round the ring from the nest's (and a block further out),
     *  HEAP_R across, HEAP_LAYERS high in the middle (a full block: a mound, not a mat). */
    public static final double HEAP_AWAY = 6.5, HEAP_R = 2.7;
    public static final int HEAP_LAYERS = 8;
    /** The den's moss covers the rock round it but for patches within MOSS_FULL of the centre, thinning out to none at
     *  MOSS_R; up to MOSS_ABOVE over the landing floor and MOSS_BELOW under it. */
    public static final double MOSS_FULL = 6, MOSS_R = 15;
    public static final int MOSS_ABOVE = 16, MOSS_BELOW = 3;
    /** How big the moss's patches are (blocks): the lattice of the noise that breaks it up. */
    private static final double PATCH = 3.5;
    /** The low walls near the den are rubbed half bare by the lizards (keeping rock for their claw marks): the moss's
     *  cover there is this much of the rest. */
    private static final double RUBBED = 0.55;
    /** Claw marks on the rock within MARKS_R of the centre, from just under the landing floor up MARKS_UP blocks. */
    public static final double MARKS_R = 10;
    public static final int MARKS_UP = 4;
    /** Spore stalks round the nest: this likely just outside the rim, thinning out to STALKS_FAR at MOSS_R. */
    private static final double STALKS_NEAR = 0.085, STALKS_FAR = 0.012;
    /** Shed skins: this many, this far from the centre. */
    public static final int SKINS_MIN = 3, SKINS_MAX = 5;
    public static final double SKIN_NEAR = 1.5, SKIN_FAR = 8.5;
    /** What each of the dressing's draws asks for (the last argument of its hash). */
    private static final int DRAW_BED = 1, DRAW_TURN = 2, DRAW_RIM = 3, DRAW_HEAP = 4, DRAW_MOSS = 5, DRAW_STALK = 6, DRAW_MARK = 7,
            DRAW_CARPET = 8;

    /** A point strewn on the floor: its column, and for a scrap its look (0-3) and turn (0-3, south west north east). */
    public record Point(int x, int z, int look, int turn) {}

    /** Asks the world whether the den fits with its block at (x, y, z). */
    public interface Floor {
        boolean fits(int x, int y, int z);
    }

    public final Plans.Gate gate;
    /** The ramp's direction from the landing centre (radians, atan2 of z and x). */
    public final double rampAngle;
    /** The den's spots in the order they are tried: x and z of the den block, the low corner of the lizard's 2 x 2. */
    public final List<int[]> spots;
    /** The chunk holding every spot (meaningless when there are none). */
    public final int chunkX, chunkZ;
    /** The lair's centre: the middle of the first spot's 2 x 2. */
    public final double centreX, centreZ;
    /** The den's planned height: its block sits on the landing floor, here or a block either way. */
    public final int floorY;
    /** The scraps, and the shed skins (look 0-2). */
    public final List<Point> scraps, skins;
    /** The scoops beyond the den's own, each the corner its two by two lies round (x and z: blocks x - 1 and x, z - 1
     *  and z); and the bone heap's middle. */
    public final List<int[]> scoops;
    public final double heapX, heapZ;
    /** The way out of the nest: the direction from its centre to the landing's middle (radians). */
    public final double gapAngle;
    /** The lair's own hash, for the dressing's draws and the moss's patches. */
    private final long hLook;

    private DenLair(Plans.Gate gate, double rampAngle, List<int[]> spots, int chunkX, int chunkZ, double centreX, double centreZ,
                    int floorY, List<Point> scraps, List<Point> skins, List<int[]> scoops, double heapX, double heapZ, long hLook) {
        this.gate = gate; this.rampAngle = rampAngle; this.spots = spots; this.chunkX = chunkX; this.chunkZ = chunkZ;
        this.centreX = centreX; this.centreZ = centreZ; this.floorY = floorY; this.scraps = scraps; this.skins = skins;
        this.scoops = scoops; this.heapX = heapX; this.heapZ = heapZ; this.hLook = hLook;
        this.gapAngle = Math.atan2(gate.uz - centreZ, gate.ux - centreX);
    }

    /** Whether any part of a gate's lair could fall in the box (block coordinates, inclusive). */
    public static boolean mayReach(Plans.Gate g, int minX, int minZ, int maxX, int maxZ) {
        double r = RING_MAX + 2 + REACH + 1;
        return g.ux + r >= minX && g.ux - r <= maxX + 1 && g.uz + r >= minZ && g.uz - r <= maxZ + 1;
    }

    /** The lair of a den gate, from the world seed, the gate and its ramp ({@code Plans.ramp(g)}). */
    public static DenLair of(long seed, Plans.Gate g, Route.Link ramp) {
        double rampAngle = Math.atan2(ramp.z2() - ramp.z1(), ramp.x2() - ramp.x1());
        int floorY = (int) Math.round(g.uFloor);

        // the den's spots, hashed round the allowed part of the ring
        long hd = Hashing.mix(Hashing.mix(seed, SALT_DEN, g.cellX, g.cellZ), g.den, 0, 0);
        List<int[]> all = new ArrayList<>();
        for (int i = 0; i < DEN_TRIES; i++) {
            double a = rampAngle + RAMP_CLEAR + Hashing.unit(Hashing.mix(hd, i, 1, 0)) * (2 * Math.PI - 2 * RAMP_CLEAR);
            double d = Hashing.range(Hashing.mix(hd, i, 2, 0), RING_MIN, RING_MAX);
            int x = (int) Math.floor(g.ux + Math.cos(a) * d), z = (int) Math.floor(g.uz + Math.sin(a) * d);
            if (!onRing(g, rampAngle, x, z) || contains(all, x, z)) continue;
            if (mouth2x2(g, x, z, floorY)) continue;
            all.add(new int[]{x, z});
        }
        // kept to the chunk that holds most of them (the first such in the order tried)
        Map<Long, Integer> counts = new LinkedHashMap<>();
        for (int[] s : all) counts.merge(chunkKey(s[0] >> 4, s[1] >> 4), 1, Integer::sum);
        long best = 0;
        int bestN = 0;
        for (Map.Entry<Long, Integer> e : counts.entrySet()) if (e.getValue() > bestN) { bestN = e.getValue(); best = e.getKey(); }
        List<int[]> spots = new ArrayList<>();
        for (int[] s : all) if (chunkKey(s[0] >> 4, s[1] >> 4) == best) spots.add(s);
        int chunkX = 0, chunkZ = 0;
        double cx, cz;
        if (spots.isEmpty()) {
            // never seen: the mouth and the ramp leave most of the ring free
            double a = rampAngle + Math.PI;
            cx = g.ux + Math.cos(a) * (RING_MIN + RING_MAX) * 0.5;
            cz = g.uz + Math.sin(a) * (RING_MIN + RING_MAX) * 0.5;
        } else {
            int[] first = spots.get(0);
            chunkX = first[0] >> 4;
            chunkZ = first[1] >> 4;
            cx = first[0] + 1;
            cz = first[1] + 1;
            final double fx = cx, fz = cz;
            // the rest nearest the first, so the den keeps close to the centre the scatter is laid round (a stable sort)
            List<int[]> rest = new ArrayList<>(spots.subList(1, spots.size()));
            rest.sort(Comparator.comparingDouble(s -> (s[0] + 1 - fx) * (s[0] + 1 - fx) + (s[1] + 1 - fz) * (s[1] + 1 - fz)));
            spots = new ArrayList<>(spots.size());
            spots.add(first);
            spots.addAll(rest);
        }

        // the look's own plan: the scoops round the den's, the bone heap round the ring away from the ramp
        long hl = Hashing.mix(Hashing.mix(seed, SALT_LOOK, g.cellX, g.cellZ), g.den, 0, 0);
        List<int[]> scoops = new ArrayList<>();
        int ox = (int) Math.round(cx), oz = (int) Math.round(cz);
        double a0 = Hashing.range(Hashing.mix(hl, 0, 1, 0), 0, 2 * Math.PI);
        for (int i = 0; i < SCOOPS; i++) {
            // evenly round, each turned a little on its own, on the nearest corner whose two by two lies in the bedding
            // and overlaps neither the den's nor another's (a scoop with no such corner is left out)
            double a = a0 + i * 2 * Math.PI / SCOOPS + Hashing.range(Hashing.mix(hl, i, 2, 0), -0.25, 0.25);
            double px = cx + Math.cos(a) * SCOOP_AWAY, pz = cz + Math.sin(a) * SCOOP_AWAY;
            int[] pick = null;
            double bestD = Double.MAX_VALUE;
            for (int qx = (int) Math.floor(px); qx <= (int) Math.floor(px) + 1; qx++)
                for (int qz = (int) Math.floor(pz); qz <= (int) Math.floor(pz) + 1; qz++) {
                    double dq = Math.hypot(qx - px, qz - pz);
                    if (dq >= bestD || Math.hypot(qx - cx, qz - cz) + Math.sqrt(0.5) > NEST_R) continue;
                    boolean clear = Math.max(Math.abs(qx - ox), Math.abs(qz - oz)) >= 2;
                    for (int[] o : scoops) clear &= Math.max(Math.abs(qx - o[0]), Math.abs(qz - o[1])) >= 2;
                    if (clear) { pick = new int[]{qx, qz}; bestD = dq; }
                }
            if (pick != null) scoops.add(pick);
        }
        double out = Math.atan2(cz - g.uz, cx - g.ux);                       // from the landing's middle out to the nest
        double side = angleOff(out + 0.3, rampAngle) >= angleOff(out - 0.3, rampAngle) ? 1 : -1;   // round, away from the ramp
        double heapX = cx + Math.cos(out + side * Math.PI / 2) * HEAP_AWAY + Math.cos(out);
        double heapZ = cz + Math.sin(out + side * Math.PI / 2) * HEAP_AWAY + Math.sin(out);

        // the scraps, thinning out from the nest's rim: the distance is even, so they are packed closest near the den
        long hs = Hashing.mix(Hashing.mix(seed, SALT_SCRAPS, g.cellX, g.cellZ), g.den, 0, 0);
        int n = SCRAPS_MIN + (int) (Hashing.unit(Hashing.mix(hs, 0, 0, 1)) * (SCRAPS_MAX - SCRAPS_MIN + 1));
        List<Point> scraps = new ArrayList<>();
        for (int i = 0; i < 3 * n && scraps.size() < n; i++) {
            double a = Hashing.range(Hashing.mix(hs, i, 1, 0), 0, 2 * Math.PI);
            double d = Hashing.range(Hashing.mix(hs, i, 2, 0), SCRAP_NEAR, REACH);
            int x = (int) Math.floor(cx + Math.cos(a) * d), z = (int) Math.floor(cz + Math.sin(a) * d);
            if (containsPoint(scraps, x, z) || Math.hypot(x + 0.5 - heapX, z + 0.5 - heapZ) <= HEAP_R + 0.5) continue;
            scraps.add(new Point(x, z, look(Hashing.unit(Hashing.mix(hs, i, 3, 0))), (int) (Hashing.unit(Hashing.mix(hs, i, 4, 0)) * 4)));
        }

        // the shed skins, on the nest and round it (never on the heap)
        long hk = Hashing.mix(Hashing.mix(seed, SALT_SKINS, g.cellX, g.cellZ), g.den, 0, 0);
        int k = SKINS_MIN + (int) (Hashing.unit(Hashing.mix(hk, 0, 0, 1)) * (SKINS_MAX - SKINS_MIN + 1));
        List<Point> skins = new ArrayList<>();
        for (int i = 0; i < 4 * k && skins.size() < k; i++) {
            double a = Hashing.range(Hashing.mix(hk, i, 1, 0), 0, 2 * Math.PI);
            double d = Hashing.range(Hashing.mix(hk, i, 2, 0), SKIN_NEAR, SKIN_FAR);
            int x = (int) Math.floor(cx + Math.cos(a) * d), z = (int) Math.floor(cz + Math.sin(a) * d);
            if (Math.hypot(x + 0.5 - heapX, z + 0.5 - heapZ) <= HEAP_R + 0.5) continue;
            boolean near = false;
            for (Point p : skins) if (Math.abs(p.x() - x) < 2 && Math.abs(p.z() - z) < 2) { near = true; break; }
            if (near) continue;
            skins.add(new Point(x, z, (int) (Hashing.unit(Hashing.mix(hk, i, 3, 0)) * 3), (int) (Hashing.unit(Hashing.mix(hk, i, 4, 0)) * 4)));
        }
        return new DenLair(g, rampAngle, List.copyOf(spots), chunkX, chunkZ, cx, cz, floorY, List.copyOf(scraps), List.copyOf(skins),
                List.copyOf(scoops), heapX, heapZ, hl);
    }

    /**
     * The den's block: the first spot, in order, where the floor fits ({@code strict}: room for the lizard), each tried
     * from {@link #DEN_UP} above the planned floor down to {@link #DEN_DOWN} below it; failing that, the first where
     * {@code loose} fits (the den alone), so a gate is never left without its den while there is any floor. Null when
     * neither finds one.
     */
    public int[] den(Floor strict, Floor loose) {
        for (Floor f : new Floor[]{strict, loose}) {
            if (f == null) continue;
            for (int[] s : spots)
                for (int y = floorY + DEN_UP; y >= floorY - DEN_DOWN; y--)
                    if (f.fits(s[0], y, s[1])) return new int[]{s[0], y, s[1]};
        }
        return null;
    }

    /** Whether the den's spots lie in this chunk: only that chunk looks for the den's floor and places it. */
    public boolean denIn(int chunkX, int chunkZ) {
        return !spots.isEmpty() && this.chunkX == chunkX && this.chunkZ == chunkZ;
    }

    /**
     * Whether an open block just over a floor at (x, y, z) is in or beside the passage's mouth, where nothing is
     * strewn: it would only fall down the way. Above the landing floor (the ramp, the pack's caves) it never is.
     */
    public boolean mouth(int x, int y, int z) {
        if (y > floorY + 3) return false;
        return inMouth(gate, x + 0.5, z + 0.5, Math.min(y - 1, floorY - 1), Math.max(y, floorY), MOUTH_PAD);
    }

    // ------------------------------------------------------------------------------------------------ the look
    // Each asks about one column or block and answers from the plan alone; DenLairFeature asks only about its own
    // chunk's blocks, and only where the world has the floor, rock or open air the answer is for.

    /**
     * The nest's bedding on the floor of column (x, z): {@code 0} trampled moss, {@code 1} moss with fronds dragged in
     * (towards the rim), {@code 2} a scoop (the den's own two by two in the middle and the others round it), {@code 3}
     * moss with gnawed bone; {@code -1} off the bedding.
     */
    public int bedding(int x, int z) {
        double px = x + 0.5, pz = z + 0.5;
        double d = Math.hypot(px - centreX, pz - centreZ);
        if (d > NEST_R) return -1;
        int ox = (int) Math.round(centreX), oz = (int) Math.round(centreZ);
        if ((x == ox - 1 || x == ox) && (z == oz - 1 || z == oz)) return 2;     // the den's own (its two by two)
        for (int[] sc : scoops) if ((x == sc[0] - 1 || x == sc[0]) && (z == sc[1] - 1 || z == sc[1])) return 2;
        double u = draw(x, 0, z, DRAW_BED);
        if (u < 0.12) return 3;
        return d > 2.2 && u < 0.75 ? 1 : 0;
    }

    /** How a piece of the den's litter at column (x, z) is turned (0-3, south west north east). */
    public int turn(int x, int z) {
        return (int) (draw(x, 0, z, DRAW_TURN) * 4);
    }

    /** How many layers of moss the nest's rim piles on column (x, z): 0 off the rim, and in its gap. */
    public int rim(int x, int z) {
        double dx = x + 0.5 - centreX, dz = z + 0.5 - centreZ, d = Math.hypot(dx, dz);
        if (d <= NEST_R || d > RIM_OUT) return 0;
        // a ridge: highest at RIM_PEAK, falling to a layer or two at the bedding's edge and the rim's outer foot
        double ridge = 1 - Math.abs(d - RIM_PEAK) / (RIM_OUT - RIM_PEAK + 0.2);
        double off = angleOff(Math.atan2(dz, dx), gapAngle);
        double gap = off <= RIM_GAP ? 0 : off >= RIM_GAP + RIM_GAP_FADE ? 1 : (off - RIM_GAP) / RIM_GAP_FADE;
        // heaped unevenly round the ring: the moss's patches, and a little more on each column
        double lumps = 0.62 + 0.48 * patch(x * 1.7, 0, z * 1.7) + 0.14 * (draw(x, 0, z, DRAW_RIM) - 0.5);
        int n = (int) Math.round(RIM_LAYERS * Math.max(0, ridge) * gap * lumps);
        return Math.max(0, Math.min(8, n));
    }

    /** How many layers the bone heap piles on column (x, z): 0 off the heap, most in its middle. */
    public int heap(int x, int z) {
        double d = Math.hypot(x + 0.5 - heapX, z + 0.5 - heapZ);
        if (d > HEAP_R) return 0;
        double t = d / HEAP_R;
        double h = Math.pow(1 - t * t, 0.75) * (0.85 + 0.3 * draw(x, 0, z, DRAW_HEAP));
        return Math.max(1, Math.min(8, (int) Math.round(1 + (HEAP_LAYERS - 1) * h)));
    }

    /** Whether column (x, z) holds the planned shed skin (its look and turn), or null. */
    public Point skin(int x, int z) {
        for (Point p : skins) if (p.x() == x && p.z() == z) return p;
        return null;
    }

    /**
     * Whether the rock at (x, y, z), where it meets open air, is overgrown with the den's moss: all but patches near
     * the den, thinning out in patches to none at {@link #MOSS_R} (the distance counts heights a little less, as the
     * moss climbs the walls), the low walls near the den rubbed half bare. The landing floor's own moss is its carpets
     * ({@link #carpet}): the bands' stone under it is never replaced.
     */
    public boolean mossy(int x, int y, int z) {
        double dx = x + 0.5 - centreX, dz = z + 0.5 - centreZ, dy = (y - floorY) * 0.75;
        double flat = Math.hypot(dx, dz), d = Math.sqrt(flat * flat + dy * dy);
        if (d >= MOSS_R || y > floorY + MOSS_ABOVE || y < floorY - MOSS_BELOW) return false;
        double cover = d <= MOSS_FULL ? 0.85 : 0.85 * (1 - (d - MOSS_FULL) / (MOSS_R - MOSS_FULL));
        if (flat < MARKS_R && y >= floorY && y <= floorY + MARKS_UP) cover *= RUBBED;
        return patch(x, y, z) + 0.16 * (draw(x, y, z, DRAW_MOSS) - 0.5) < cover;
    }

    /** Whether the open floor block (x, y, z) gets a carpet of the den's moss (a patch of the moss's, over its floor). */
    public boolean carpet(int x, int y, int z) {
        double dx = x + 0.5 - centreX, dz = z + 0.5 - centreZ, dy = (y - 1 - floorY) * 0.75;
        double d = Math.sqrt(dx * dx + dz * dz + dy * dy);
        if (d >= MOSS_R) return false;
        double cover = d <= MOSS_FULL ? 0.88 : 0.88 * (1 - (d - MOSS_FULL) / (MOSS_R - MOSS_FULL));
        return patch(x, y - 1, z) + 0.16 * (draw(x, y, z, DRAW_CARPET) - 0.5) < cover;
    }

    /** Whether a glowing spore stalk stands on the open floor block (x, y, z): round the nest, never on it. */
    public boolean stalk(int x, int y, int z) {
        double d = Math.hypot(x + 0.5 - centreX, z + 0.5 - centreZ);
        if (d <= RIM_OUT || d >= MOSS_R || Math.abs(y - floorY) > MOSS_ABOVE) return false;
        if (Math.hypot(x + 0.5 - heapX, z + 0.5 - heapZ) <= HEAP_R + 0.5) return false;
        double near = RIM_OUT + 3;
        double c = d <= near ? STALKS_NEAR : STALKS_NEAR + (STALKS_FAR - STALKS_NEAR) * (d - near) / (MOSS_R - near);
        // in clumps: where the moss's patches are thickest
        return draw(x, y, z, DRAW_STALK) < c * (0.3 + 1.6 * (1 - patch(x + 0.5 * PATCH, y, z + 0.5 * PATCH)));
    }

    /** Whether the open block (x, y, z) holds claw marks on a wall beside it: near the den, low down. */
    public boolean marks(int x, int y, int z) {
        if (y < floorY - 1 || y > floorY + MARKS_UP) return false;
        double d = Math.hypot(x + 0.5 - centreX, z + 0.5 - centreZ);
        if (d > MARKS_R) return false;
        double c = 0.26 * (1 - d / MARKS_R) + 0.05;
        if (y > floorY + 2) c *= 0.6;                                      // fewer up the wall, out of a lizard's easy reach
        return draw(x, y, z, DRAW_MARK) < c;
    }

    /** A fixed draw from 0 to 1 for block (x, y, z) and one of the dressing's questions. */
    double draw(int x, int y, int z, int what) {
        return Hashing.unit(Hashing.mix(hLook + what * 0x9E3779B97F4A7C15L, x, y, z));
    }

    /** The moss's patches: smooth value noise from 0 to 1 over a lattice {@link #PATCH} blocks apart, the lair's own. */
    double patch(double x, double y, double z) {
        x /= PATCH; y /= PATCH; z /= PATCH;
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double fx = smooth(x - x0), fy = smooth(y - y0), fz = smooth(z - z0);
        double v = 0;
        for (int i = 0; i < 2; i++)
            for (int j = 0; j < 2; j++)
                for (int k = 0; k < 2; k++) {
                    double w = (i == 0 ? 1 - fx : fx) * (j == 0 ? 1 - fy : fy) * (k == 0 ? 1 - fz : fz);
                    v += w * Hashing.unit(Hashing.mix(hLook ^ 0x5A17L, x0 + i, y0 + j, z0 + k));
                }
        return v;
    }

    private static double smooth(double t) { return t * t * (3 - 2 * t); }

    /** Whether the den block at (x, z) is on the ring, clear of the ramp's direction. */
    static boolean onRing(Plans.Gate g, double rampAngle, int x, int z) {
        double dx = x + 0.5 - g.ux, dz = z + 0.5 - g.uz;
        double d = Math.hypot(dx, dz);
        return d >= RING_MIN && d <= RING_MAX && angleOff(Math.atan2(dz, dx), rampAngle) >= RAMP_CLEAR;
    }

    /** Whether the lizard's 2 x 2 with its low corner at (x, z) comes near the passage's mouth in the landing floor. */
    static boolean mouth2x2(Plans.Gate g, int x, int z, int floorY) {
        for (int dx = 0; dx < 2; dx++)
            for (int dz = 0; dz < 2; dz++)
                if (inMouth(g, x + dx + 0.5, z + dz + 0.5, floorY - 1, floorY + 1, DEN_MOUTH_PAD)) return true;
        return false;
    }

    /**
     * Whether (x, z) lies within the passage's radius plus {@code pad} of its centre line at any whole height from
     * {@code yLo} to {@code yHi}: the hole the passage cuts through the floor as it leaves the landing.
     */
    static boolean inMouth(Plans.Gate g, double x, double z, int yLo, int yHi, double pad) {
        for (int y = yLo; y <= yHi; y++) {
            double t = g.tAt(y);
            if (Double.isNaN(t)) continue;
            double dx = x - g.px(t), dz = z - g.pz(t), r = g.radiusAt(t) + pad;
            if (dx * dx + dz * dz < r * r) return true;
        }
        return false;
    }

    /** How far apart two directions are (radians, 0 to pi). */
    static double angleOff(double a, double b) {
        return Math.abs(Math.IEEEremainder(a - b, 2 * Math.PI));
    }

    private static int look(double u) {
        for (int i = 0; i < LOOK_WEIGHTS.length - 1; i++) {
            if (u < LOOK_WEIGHTS[i]) return i;
            u -= LOOK_WEIGHTS[i];
        }
        return LOOK_WEIGHTS.length - 1;
    }

    private static long chunkKey(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL); }

    private static boolean contains(List<int[]> l, int x, int z) {
        for (int[] s : l) if (s[0] == x && s[1] == z) return true;
        return false;
    }

    private static boolean containsPoint(List<Point> l, int x, int z) {
        for (Point p : l) if (p.x() == x && p.z() == z) return true;
        return false;
    }
}
