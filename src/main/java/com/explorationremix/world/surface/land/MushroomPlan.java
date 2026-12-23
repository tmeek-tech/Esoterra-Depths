package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The shape of a giant mushroom (biome overhaul, Phase 5, 0.44.1), worked out block by block round the foot of its stem
 * before anything is placed: a stem that leans a little as it climbs and a cap that is hollow under its skin, tilted, and
 * never quite round. Vanilla's two huge mushrooms are one plate and one box; these come in five shapes, each at any size.
 */
public final class MushroomPlan {
    public enum Shape {
        /** Wide and shallow, a roof on a slim stem. */
        PARASOL,
        /** Half a ball, like a toadstool's. */
        DOME,
        /** Taller than it is wide, its rim turned out a little. */
        BELL,
        /** Turned up like a chanterelle, a bowl to stand in. */
        FUNNEL,
        /** Young: a ball on a short stem. */
        BUTTON;

        static Shape of(String name) { return valueOf(name.toUpperCase(Locale.ROOT)); }
    }

    /** What a block of it is: the stem, the cap's skin (whole, or the lower half of a block), the gills under it. */
    public enum Part { STEM, SKIN, HALF, GILLS }

    /** How far from its foot any block of one may lie, which keeps it inside the chunks a feature may write to. */
    public static final int REACH = 14;

    /** Every block, the stem's first and from the foot up. */
    public final Map<BlockPos, Part> blocks = new LinkedHashMap<>();
    /** The middle of the cap over the foot's block, and the height of its rim. */
    public final double capX, capZ;
    public final int rim;

    private final double radius, high, tiltX, tiltZ, wave, waveA, waveB;
    private final Shape shape;
    /** The cap's columns, each by its lowest block and by twice the height of its top (so in half blocks). */
    private final Map<Long, int[]> columns = new LinkedHashMap<>();

    private MushroomPlan(Shape shape, int height, int radius, double lean, boolean halves, RandomSource r) {
        this.shape = shape;
        this.radius = radius + 0.35;
        rim = height;
        high = switch (shape) {
            case PARASOL -> 1.1 + 0.36 * radius;
            case DOME -> 0.6 + 0.92 * radius;
            case BELL -> 1.55 * radius + 1;
            case FUNNEL -> 0.6 + 0.42 * radius;
            case BUTTON -> 0.4 + 0.95 * radius;
        };
        // a flat cap shows its tilt, and a deep one only looks uneven for it
        double way = r.nextDouble() * Math.PI * 2, tip = (shape == Shape.PARASOL || shape == Shape.FUNNEL ? 0.10 : 0.05) * (r.nextDouble() + lean);
        tiltX = tip * Math.cos(way);
        tiltZ = tip * Math.sin(way);
        wave = Math.min(1, radius / 6.0);
        waveA = r.nextDouble() * Math.PI * 2;
        waveB = r.nextDouble() * Math.PI * 2;
        // a thick stem stands on four blocks, the widest cap's on a cross of nine: its middle is a corner or a block's middle
        double thick = radius >= 8 ? 1.3 : radius >= 5 ? 0.8 : 0.4, mid = thick == 0.8 ? 0.5 : 0;
        double lx = lean * height * Math.cos(way), lz = lean * height * Math.sin(way);
        capX = mid + lx;
        capZ = mid + lz;
        Map<BlockPos, Part> cap = cap(halves);
        int[] middle = columns.get(BlockPos.asLong((int) Math.round(capX), 0, (int) Math.round(capZ)));
        int top = middle == null ? height : middle[0];
        int lastX = 0, lastZ = 0;
        for (int y = 0; y <= top + 3; y++) {
            double bow = Math.pow(Math.min(1, y / (double) height), 1.6), cx = mid + lx * bow, cz = mid + lz * bow;
            // swollen at the foot, and under the cap of a funnel
            double w = Math.max(thick + (thick > 0.5 && y == 0 ? 0.65 : 0) + (shape == Shape.FUNNEL && radius >= 4 && y >= top - 1 ? 0.7 : 0), 0.72);
            for (int x = (int) Math.floor(cx - w); x <= Math.ceil(cx + w); x++)
                for (int z = (int) Math.floor(cz - w); z <= Math.ceil(cz + w); z++) if (Math.hypot(x - cx, z - cz) <= w) stem(x, y, z, top, cap);
            // a thin stem that leans steps over a block at a time, never by a corner alone
            int nowX = (int) Math.floor(cx + 0.5), nowZ = (int) Math.floor(cz + 0.5);
            stem(nowX, y, nowZ, top, cap);
            if (y > 0 && (nowX != lastX || nowZ != lastZ)) {
                stem(lastX, y, lastZ, top, cap);
                if (nowX != lastX && nowZ != lastZ) stem(nowX, y, lastZ, top, cap);
            }
            lastX = nowX;
            lastZ = nowZ;
        }
        blocks.putAll(cap);
    }

    /** One block of the stem, up to the flesh, which a tilted cap holds higher on one side of the stem than on the other. */
    private void stem(int x, int y, int z, int top, Map<BlockPos, Part> cap) {
        int[] over = columns.get(BlockPos.asLong(x, 0, z));
        BlockPos at = new BlockPos(x, y, z);
        if ((y <= top || over != null && y < over[0]) && !cap.containsKey(at)) blocks.put(at, Part.STEM);
    }

    /**
     * @param height how high the cap's rim lies over the foot
     * @param radius the cap's, 1 to 9
     * @param lean   how far the stem leans, in blocks along per block up
     * @param halves whether the cap's top may end in half blocks, which rounds a shallow one off
     */
    public static MushroomPlan build(Shape shape, int height, int radius, double lean, boolean halves, RandomSource r) {
        return new MushroomPlan(shape, height, radius, Math.max(0, Math.min(lean, (REACH - 1.5 - 1.12 * (radius + 0.35)) / Math.max(1, height))), halves, r);
    }

    /** How far out from the cap's middle a column lies, 1 at its rim, which waves a little. */
    private double out(double dx, double dz) {
        double a = Math.atan2(dz, dx);
        return Math.hypot(dx, dz) / (radius * (1 + wave * (0.07 * Math.sin(3 * a + waveA) + 0.045 * Math.sin(5 * a + waveB))));
    }

    /** The cap's skin over its rim's level, {@code o} of the way out. */
    private double over(double o) {
        double left = Math.max(0, 1 - o * o);
        return switch (shape) {
            case PARASOL -> 0.5 + high * Math.pow(left, 0.85);
            case DOME -> 0.5 + high * Math.sqrt(left);
            case BELL -> 0.6 + high * (1 - Math.pow(Math.min(1, o), 2.3));
            case FUNNEL -> 1 + high * Math.pow(o, 1.7);
            case BUTTON -> 0.4 + high * Math.sqrt(left);
        };
    }

    /** Its underside there: a hollow under a dome or a bell, a little way under the skin of the others. */
    private double under(double o) {
        double skin = over(o);
        return switch (shape) {
            case PARASOL -> Math.max(0, skin - 1.7);
            case DOME -> Math.max(0, Math.min(skin - 1.8, 0.45 * high * (1 - o * o)));
            case BELL -> Math.max(0, Math.min(skin - 1.8, 0.6 * high * (1 - o * o)));
            case FUNNEL -> Math.max(0, skin - 1.5);
            case BUTTON -> -0.5 * high * Math.sqrt(Math.max(0, 1 - o * o));
        };
    }

    private Map<BlockPos, Part> cap(boolean halves) {
        int r = (int) Math.ceil(radius * 1.12), mx = (int) Math.round(capX), mz = (int) Math.round(capZ);
        for (int x = mx - r; x <= mx + r; x++) {
            for (int z = mz - r; z <= mz + r; z++) {
                double dx = x - capX, dz = z - capZ, o = out(dx, dz), tilt = tiltX * dx + tiltZ * dz;
                if (o > 1) continue;
                int low = rim + (int) Math.round(under(o) + tilt), twice = 2 * rim + (int) Math.round(2 * (over(o) + tilt));
                if (!halves) twice += twice & 1;
                columns.put(BlockPos.asLong(x, 0, z), new int[]{low, Math.max(twice, 2 * low + (halves ? 1 : 2))});
            }
        }
        // no lone block hangs out of the rim, or lower than two of its neighbours
        columns.keySet().removeIf(k -> {
            int n = 0;
            for (Direction d : Direction.Plane.HORIZONTAL) if (columns.containsKey(BlockPos.offset(k, d))) n++;
            return n < 2;
        });
        for (Map.Entry<Long, int[]> e : columns.entrySet()) {
            BlockPos at = BlockPos.of(e.getKey());
            int least = Integer.MAX_VALUE, next = Integer.MAX_VALUE;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int[] n = dx == 0 && dz == 0 ? null : columns.get(BlockPos.asLong(at.getX() + dx, 0, at.getZ() + dz));
                    if (n == null) continue;
                    if (n[0] < least) { next = least; least = n[0]; } else next = Math.min(next, n[0]);
                }
            }
            int[] c = e.getValue();
            if (next != Integer.MAX_VALUE && 2 * next < c[1]) c[0] = Math.max(c[0], next);
        }
        Map<BlockPos, Part> cap = new LinkedHashMap<>();
        for (Map.Entry<Long, int[]> e : columns.entrySet()) {
            BlockPos at = BlockPos.of(e.getKey());
            int[] c = e.getValue();
            int from = c[0];
            // where the cap falls away steeply its skin hangs down to the next column's, so no hole shows
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int[] n = columns.get(BlockPos.asLong(at.getX() + d.getStepX(), 0, at.getZ() + d.getStepZ()));
                if (n != null) from = Math.min(from, n[1] / 2);
            }
            for (int y = from; 2 * y < c[1]; y++) {
                boolean half = c[1] - 2 * y == 1;
                cap.put(new BlockPos(at.getX(), y, at.getZ()), half ? Part.HALF : y == from && 2 * y + 2 < c[1] ? Part.GILLS : Part.SKIN);
            }
        }
        // a lower ring's blocks that look out from under the skin above them belong to the skin
        for (Map.Entry<BlockPos, Part> e : cap.entrySet()) {
            if (e.getValue() != Part.GILLS) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                Part next = cap.get(e.getKey().relative(d));
                if (skinned(e.getKey(), d) && (next == null || next == Part.HALF)) e.setValue(Part.SKIN);
            }
        }
        return cap;
    }

    /**
     * Whether a cap block's side shows the skin: its top, and the sides that look out of the cap or over it. The sides that
     * look in at the stem from under the cap show its flesh, and so do all of a funnel's, whose flesh lies outside.
     */
    public boolean skinned(BlockPos p, Direction d) {
        if (d.getAxis().isVertical()) return d == Direction.UP;
        int[] n = columns.get(BlockPos.asLong(p.getX() + d.getStepX(), 0, p.getZ() + d.getStepZ()));
        if (n == null || p.getY() >= n[0]) return true;
        double dx = p.getX() - capX, dz = p.getZ() - capZ;
        return shape != Shape.FUNNEL && d.getStepX() * dx + d.getStepZ() * dz > -0.35 * Math.hypot(dx, dz);
    }
}
