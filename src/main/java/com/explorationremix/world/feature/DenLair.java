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
 * Where a den gate's lair lies ({@link DenLairFeature}): the Mossback den on the upper landing's floor ring and, since
 * 0.28.6, the den's look round it (Taran: "Can you improve the look of Mossback dens?"): the nest and the moss
 * overgrowing the rock. Since 0.32.4 a few vanilla bone blocks lie round the nest in place of the bone heap, the bone
 * scraps, the shed skins, the spore stalks and the claw marks (Taran: "In Mossback dens can you remove the bone piles,
 * the bone scraps, the shed skin, the spore stalks, and the claw marks? Scatter a few bone blocks instead."). Everything
 * here is a pure function of the seed and the gate's plan, so every chunk that decorates part of a lair agrees on it;
 * the only thing left to the world is which heights hold a floor or a wall, and each of those questions is asked by
 * one chunk only.
 * <p>
 * The den: hashed spots on the ring {@link #RING_MIN} to {@link #RING_MAX} blocks from the landing centre, at least
 * {@link #RAMP_CLEAR} away from the ramp's direction and with the lizard's 2 x 2 clear of the passage's mouth. They are
 * kept to the one chunk that holds most of them, so that chunk alone tries them against the floor (a chunk sees only
 * the chunks round it, and a lair's far edge is a chunk or two off). The first spot is the lair's centre, which the
 * nest and the bones are laid round; the others follow nearest first, so the den lands as close to that centre as the
 * floor allows.
 * <p>
 * The look (Taran's card picks, 30 Nov 2026): a nest seven or eight blocks across round that centre, of moss bedding with
 * a scoop for the lizards to sleep in (the den's own two by two and {@link #SCOOPS} more), inside a rim of heaped moss
 * with a gap towards the landing's middle, where they come and go; the den's moss over the floors, walls and ceilings
 * out to {@link #MOSS_R} blocks, thinning out in patches. And the bones (Taran's card picks, 1 Dec 2026): {@link
 * #BONES_MIN} to {@link #BONES_MAX} single bone blocks on the landing floor round the nest, {@link #BONES_NEAR} to
 * {@link #BONES_FAR} blocks from its middle, each lying its own way. The nest sits on the floor's ring between the mouth
 * and the wall, so the bones keep to that ring ({@link #BONES_RULE}): the ground on the nest's far side is the landing's
 * rock, where a bone would find no floor. They lie at least {@link #BONES_APART} apart, so where that ring is small a den
 * gets fewer of them rather than a little pile (0.32.6).
 */
public final class DenLair {
    /** The den lies this far from the landing centre (blocks, to the middle of its block): on the floor ring round the mouth. */
    public static final double RING_MIN = 7, RING_MAX = 10;
    /** And at least this far round from the ramp's direction (radians), so it is not in the way up. */
    public static final double RAMP_CLEAR = Math.toRadians(60);
    /** Everything of a lair lies within this of its centre (blocks, across): the den's moss, and its bones well inside it. */
    public static final double REACH = DenLair.MOSS_R + 1;
    /** The den's floor is looked for this far above and below the landing's planned floor (it is noisy by about a block). */
    public static final int DEN_UP = 3, DEN_DOWN = 3;
    private static final int DEN_TRIES = 96;
    /** Keep the den this much clear of the mouth beyond the passage's radius (its edge wanders about a block). */
    private static final double DEN_MOUTH_PAD = 2.5;
    private static final double MOUTH_PAD = 1.5;
    // fresh salts (Plans uses 101-105, 777, 3001, 4101, 4177, 7101-7103, 7400, 7700, 8800, 8811, 8812, 9311; 4202, 4203 and
    // 4205 were the bone scraps', the old sunk bone blocks' and the shed skins')
    private static final long SALT_DEN = 4201, SALT_LOOK = 4204, SALT_BONES = 4206;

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
    /** The den's moss covers the rock round it but for patches within MOSS_FULL of the centre, thinning out to none at
     *  MOSS_R; up to MOSS_ABOVE over the landing floor and MOSS_BELOW under it. */
    public static final double MOSS_FULL = 6, MOSS_R = 15;
    public static final int MOSS_ABOVE = 16, MOSS_BELOW = 3;
    /** How big the moss's patches are (blocks): the lattice of the noise that breaks it up. */
    private static final double PATCH = 3.5;
    /** The low walls near the den are rubbed half bare by the lizards' coming and going: within RUB_R of the centre,
     *  from the landing floor up RUB_UP blocks, the moss's cover is RUBBED of the rest. */
    private static final double RUBBED = 0.55, RUB_R = 10;
    private static final int RUB_UP = 4;
    /** The bones: this many vanilla bone blocks a den, on the landing floor from BONES_NEAR to BONES_FAR blocks from the
     *  nest's middle (off its rim), at least BONES_APART from each other (scattered, never a pile: at 3 apart a cramped
     *  den's five sat in a clump, two blocks of floor between them, which read as the bone pile Taran asked to take out). */
    public static final int BONES_MIN = 3, BONES_MAX = 5;
    public static final double BONES_NEAR = 6, BONES_FAR = 12, BONES_APART = 4;
    /** None lies within this of the ramp's direction from the landing centre (radians), so the way up stays clear. */
    static final double BONES_RAMP = Math.toRadians(30);
    /** The share of them set into the floor, their tops level with it; the rest lie on it (Taran's card pick: all on it). */
    static final double BONES_SUNK = 0;
    /** Hashed tries for each round of the bones' places: a landing's floor is a ring round the mouth, a third or less of
     *  the ground round the nest, so most tries miss it. */
    private static final int BONES_TRIES = 256;
    /** Each bone is the farthest from the others of this many spots that fit (Mitchell's best candidate), so they spread
     *  over the floor rather than bunch at the first spots that fit. */
    private static final int BONES_PICK = 3;
    /** A den whose scatter falls short of its count scatters again from other spots, up to this many times, and keeps the
     *  one with the most: over the 352 test lairs that keeps the count at 3.84 a den with the bones 4 apart, as many as
     *  at 3 apart with one try, and the dens whose bones lie under 4 blocks from their nearest on average fell from 49 to 1. */
    private static final int BONES_ATTEMPTS = 8;

    /**
     * Where a bone may lie: on the landing's floor within {@code floor} of its radius (the wall curves up from about 0.83
     * of it, give or take its noise), at least {@code mouthPad} clear of the passage's mouth beyond its radius, at least
     * {@code lane} either way off the lizards' way out through the rim's gap (radians), no more than {@code far} from the
     * nest's middle and at least {@code apart} from the other bones.
     */
    record BoneRule(double floor, double mouthPad, double lane, double far, double apart) {}

    /** The rule for every den's bones. */
    static final BoneRule BONES_RULE = new BoneRule(0.78, 2.5, Math.toRadians(20), BONES_FAR, BONES_APART);
    /** Then, only for a den still short of BONES_MIN on a cramped landing (about one in a hundred), a looser one. */
    static final BoneRule BONES_CRAMPED = new BoneRule(0.82, 2.0, 0, BONES_FAR + 2, 3);
    /** What each of the dressing's draws asks for (the last argument of its hash). 4, 6 and 7 were the bone heap's, the
     *  spore stalks' and the claw marks', left unused so the moss and its carpets keep their patches. */
    private static final int DRAW_BED = 1, DRAW_TURN = 2, DRAW_RIM = 3, DRAW_MOSS = 5, DRAW_CARPET = 8;

    /**
     * A bone block on the landing floor: its column, which way its grain runs ({@code axis}: 0 up, 1 along x, 2 along z)
     * and whether it is set into the floor, its top level with it, rather than lying on it.
     */
    public record Bone(int x, int z, int axis, boolean sunk) {}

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
    /** The bone blocks round the nest. */
    public final List<Bone> bones;
    /** The scoops beyond the den's own, each the corner its two by two lies round (x and z: blocks x - 1 and x, z - 1
     *  and z). */
    public final List<int[]> scoops;
    /** The way out of the nest: the direction from its centre to the landing's middle (radians). */
    public final double gapAngle;
    /** The lair's own hash, for the dressing's draws and the moss's patches. */
    private final long hLook;

    private DenLair(Plans.Gate gate, double rampAngle, List<int[]> spots, int chunkX, int chunkZ, double centreX, double centreZ,
                    int floorY, List<Bone> bones, List<int[]> scoops, long hLook) {
        this.gate = gate; this.rampAngle = rampAngle; this.spots = spots; this.chunkX = chunkX; this.chunkZ = chunkZ;
        this.centreX = centreX; this.centreZ = centreZ; this.floorY = floorY; this.bones = bones; this.scoops = scoops;
        this.hLook = hLook;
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

        // the look's own plan: the scoops round the den's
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

        // the bones: a few single bone blocks on the landing's floor round the nest (never out past the landing's wall,
        // where most of the ground round a nest on the ring is rock), off its rim, apart from each other and out of the
        // ramp's way, the passage's mouth and the lizards' way out. A den that can't fit its count scatters again from other
        // spots and keeps the scatter with the most; one still short of BONES_MIN gets a second, looser round.
        long hb = Hashing.mix(Hashing.mix(seed, SALT_BONES, g.cellX, g.cellZ), g.den, 0, 0);
        int n = BONES_MIN + (int) (Hashing.unit(Hashing.mix(hb, 0, 0, 1)) * (BONES_MAX - BONES_MIN + 1));
        double gap = Math.atan2(g.uz - cz, g.ux - cx);
        List<Bone> bones = new ArrayList<>();
        for (int k = 0; k < BONES_ATTEMPTS && bones.size() < n; k++) {
            List<Bone> laid = new ArrayList<>();
            scatterBones(Hashing.mix(hb, k, 0, 2), laid, n, BONES_RULE, g, rampAngle, floorY, cx, cz, gap);
            if (laid.size() > bones.size()) bones = laid;
        }
        if (bones.size() < BONES_MIN) scatterBones(Hashing.mix(hb, 0, 1, 2), bones, BONES_MIN, BONES_CRAMPED, g, rampAngle, floorY, cx, cz, gap);
        return new DenLair(g, rampAngle, List.copyOf(spots), chunkX, chunkZ, cx, cz, floorY, List.copyOf(bones), List.copyOf(scoops), hl);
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

    /** The bone block planned for column (x, z), or null. */
    public Bone bone(int x, int z) {
        for (Bone b : bones) if (b.x() == x && b.z() == z) return b;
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
        if (flat < RUB_R && y >= floorY && y <= floorY + RUB_UP) cover *= RUBBED;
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

    /** Adds bones to {@code bones} by {@code rule} until it holds {@code want} or the tries run out: each the one farthest
     *  from those before it of the next BONES_PICK spots that fit (best candidate), so they scatter rather than bunch. */
    private static void scatterBones(long h, List<Bone> bones, int want, BoneRule rule, Plans.Gate g, double rampAngle, int floorY,
                                     double cx, double cz, double gap) {
        int i = 0;
        while (bones.size() < want && i < BONES_TRIES) {
            int pick = -1, px = 0, pz = 0, fits = 0;
            double widest = -1;
            for (; i < BONES_TRIES && fits < BONES_PICK; i++) {
                double a = Hashing.range(Hashing.mix(h, i, 1, 0), 0, 2 * Math.PI);
                double d = Hashing.range(Hashing.mix(h, i, 2, 0), BONES_NEAR, rule.far());
                int x = (int) Math.floor(cx + Math.cos(a) * d), z = (int) Math.floor(cz + Math.sin(a) * d);
                if (!boneMayLie(g, rampAngle, floorY, cx, cz, gap, rule, x, z)) continue;
                double nearest = Double.MAX_VALUE;
                for (Bone b : bones) nearest = Math.min(nearest, Math.hypot(b.x() - x, b.z() - z));
                if (nearest < rule.apart()) continue;
                fits++;
                if (nearest > widest) { widest = nearest; pick = i; px = x; pz = z; }
            }
            if (pick < 0) break;
            int axis = Math.min(2, (int) (Hashing.unit(Hashing.mix(h, pick, 3, 0)) * 3));
            bones.add(new Bone(px, pz, axis, Hashing.unit(Hashing.mix(h, pick, 4, 0)) < BONES_SUNK));
        }
    }

    /**
     * Whether a bone may lie in column (x, z) by {@code rule}, for a nest centred on (cx, cz) whose way out runs at
     * {@code gap}: on the landing's floor, round the nest but off its rim, out of the ramp's way up, clear of the
     * passage's mouth and off the lizards' way out. Its spacing from the other bones is the caller's.
     */
    static boolean boneMayLie(Plans.Gate g, double rampAngle, int floorY, double cx, double cz, double gap, BoneRule rule, int x, int z) {
        double px = x + 0.5, pz = z + 0.5;
        double fromNest = Math.hypot(px - cx, pz - cz);
        if (fromNest <= RIM_OUT + 0.5 || fromNest > rule.far() + 1) return false;                       // never on the rim
        if (Math.hypot(px - g.ux, pz - g.uz) > g.landR * rule.floor()) return false;                    // on the floor, not up the wall
        if (angleOff(Math.atan2(pz - g.uz, px - g.ux), rampAngle) < BONES_RAMP) return false;           // nor the way up
        if (rule.lane() > 0 && angleOff(Math.atan2(pz - cz, px - cx), gap) < rule.lane()) return false; // nor the way out
        return !inMouth(g, px, pz, floorY - 1, floorY + 1, rule.mouthPad());                             // nor down the hole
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

    private static long chunkKey(int cx, int cz) { return ((long) cx << 32) ^ (cz & 0xFFFFFFFFL); }

    private static boolean contains(List<int[]> l, int x, int z) {
        for (int[] s : l) if (s[0] == x && s[1] == z) return true;
        return false;
    }
}
