package com.explorationremix.client.dh;

import com.explorationremix.world.terrain.Shape;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The arithmetic of drawing the deep world's far land with Distant Horizons (client.dh.DhLink): which stretch of the
 * world's height belongs to the layer the camera is in, which points of a far column fall in it, and how the cave fog
 * carries on past the edge of the drawn world. Pure functions over the world's {@link Shape}, with no game or Distant
 * Horizons classes, so the tests run them as they are.
 *
 * <p>Why a stretch of height. Distant Horizons draws a far column of the world as a few slabs stacked top down (four to
 * six at its default quality) and merges the smallest when there are more. The deep world is 1,104 blocks tall with five
 * floors of caves, so a whole column has far more than six, and Distant Horizons' cave culling (on by default) fills
 * every unlit cave below y 60 with the rock above it. Either way a player deep in a layer sees its far caves drawn as
 * solid rock or not at all. Drawing only the stretch of the layer the camera is in, with cave culling off while there,
 * gives that layer's caves every slab.
 */
public final class DeepView {
    /** The zone index for the pack's own world, above the deep layers: Distant Horizons draws it as it always does. */
    public static final int SURFACE = -1;
    /** How far past the fog's end a far section must lie before it is left undrawn, in blocks. */
    public static final double CULL_MARGIN = 16;
    /** The share of fog at the edge of the drawn world above which the far land would show as nothing but fog. */
    public static final float HIDDEN_AT = 0.98F;

    private DeepView() {}

    /**
     * One stretch of the deep world's height drawn on its own: a layer, or two or more layers with no band between them
     * (the Wasteland and the Basalt Galleries), with the bands above and below it. Neighbouring zones share a band.
     *
     * @param lo the lowest block Y drawn
     * @param hi the highest block Y drawn
     */
    public record Zone(int index, int firstLayer, int lastLayer, int lo, int hi) {
        public boolean contains(int y) { return y >= lo && y <= hi; }
    }

    /** The world's zones, top down. */
    public static List<Zone> zones(Shape s) {
        List<Zone> out = new ArrayList<>();
        int first = 0;
        for (int i = 0; i < s.layerCount; i++) {
            // band i + 2 sits under layer i; with no rows the next layer belongs to the same zone
            boolean last = i == s.layerCount - 1;
            if (!last && s.bandThickness(i + 2) == 0) continue;
            int hi = s.bandTop(first + 1);
            int lo = last ? s.floorY : s.bandBottom(i + 2);
            out.add(new Zone(out.size(), first, i, lo, hi));
            first = i + 1;
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * The height the far chunks of a zone are made from (client.dh.FarCaves): the lowest section boundary in the band under
     * it with a noise cell of rock left above it, so that nothing of the next layer down is worked out; or the one below
     * the band, should there be none in it.
     */
    public static int madeFrom(Shape s, Zone z) {
        if (z.lastLayer == s.layerCount - 1) return s.floorY;
        int up = -Math.floorDiv(-z.lo, 16) * 16;
        return up + 8 <= s.bandTop(z.lastLayer + 2) + 1 ? up : up - 16;
    }

    /**
     * The zone for a camera at height {@code y}. Inside a band, which belongs to the zones above and below it, the
     * camera keeps the zone it had, so walking up and down a band's stairs never redraws the far land.
     *
     * @param previous the camera's zone until now ({@link #SURFACE} at first)
     */
    public static int zoneAt(Shape s, List<Zone> zones, double y, int previous) {
        if (zones.isEmpty() || y >= s.packFloor) return SURFACE;
        int yi = (int) Math.floor(y);
        int layer = s.layerAt(yi);
        if (layer >= 0) return zoneOfLayer(zones, layer);
        int band = s.bandAt(yi);
        if (band == 0) return zones.size() - 1; // under the floor (only ever a bad value)
        if (previous == SURFACE && band == 1) return SURFACE;
        if (previous >= 0 && previous < zones.size() && zones.get(previous).contains(yi)) return previous;
        // band b sits right above layer b - 1
        return zoneOfLayer(zones, band - 1);
    }

    static int zoneOfLayer(List<Zone> zones, int layer) {
        for (Zone z : zones) if (layer >= z.firstLayer && layer <= z.lastLayer) return z.index;
        return zones.size() - 1;
    }

    /**
     * Keeps the points of a far column that reach into a stretch of height. A column is Distant Horizons' list of
     * points, top down, each holding its bottom Y (counted up from the world's floor) and its height in blocks at the
     * given bit positions; a point that runs past either end of the stretch is kept whole.
     *
     * @param in    the column's points
     * @param n     how many of {@code in} are points
     * @param out   where the kept points go (at least {@code n} long)
     * @param relLo the stretch's lowest block, counted up from the world's floor
     * @param relHi the stretch's highest block, counted up from the world's floor
     * @return how many points were kept
     */
    public static int trim(long[] in, int n, long[] out, int relLo, int relHi,
                           int heightShift, int heightMask, int bottomShift, int bottomMask) {
        int kept = 0;
        for (int i = 0; i < n; i++) {
            long p = in[i];
            int bottom = (int) ((p >>> bottomShift) & bottomMask);
            int height = (int) ((p >>> heightShift) & heightMask);
            if (bottom <= relHi && bottom + height > relLo) out[kept++] = p;
        }
        return kept;
    }

    // ============================================================================================== fog

    /** Vanilla's fog: none at {@code start}, all of it at {@code end}, in a smoothstep between (1.18+'s shaders). */
    public static float vanillaFog(float start, float end, float d) {
        if (d <= start) return 0;
        if (d >= end) return 1;
        float t = (d - start) / (end - start);
        return t * t * (3 - 2 * t);
    }

    /**
     * The straight fog on the far land that carries on vanilla's fog from {@code near} to {@code far} past the edge of
     * the drawn world: it meets vanilla's at the edge and ends where it ends. Distant Horizons' own fog shapes are all
     * straight or exponential in distance, so the seam holds the fog's amount, not its slope.
     *
     * @return {start, end} in blocks from the camera, or null when the far land would show only fog (it starts at the
     *         edge already {@link #HIDDEN_AT} or more fogged)
     */
    public static float[] lodFog(float near, float far, float edge) {
        if (!(far > edge) || !(far > near)) return null;
        float s0 = vanillaFog(near, far, edge);
        if (s0 > HIDDEN_AT) return null;
        float start = s0 > 0 ? (edge - s0 * far) / (1 - s0) : near;
        return new float[]{start, far};
    }

    /** The straight fog's amount at {@code d}. */
    public static float linearFog(float start, float end, float d) {
        if (d <= start) return 0;
        if (d >= end) return 1;
        return (d - start) / (end - start);
    }

    /**
     * A fog distance part way into a cave: {@code base} (Distant Horizons' own fog, far out) at weight 0, {@code
     * target} (the cave's) at 1, blended in its reciprocal so the fog closes in steadily instead of racing in the first
     * steps away from the open sky.
     */
    public static float blend(float weight, float base, float target) {
        if (!(weight > 0)) return base;
        if (weight >= 1) return target;
        return 1F / ((1 - weight) / base + weight / target);
    }

    /** The shortest distance across the ground from (x, z) to the square from (minX, minZ) {@code width} on a side. */
    public static double groundDistance(double x, double z, int minX, int minZ, int width) {
        double dx = Math.max(0, Math.max(minX - x, x - (minX + width)));
        double dz = Math.max(0, Math.max(minZ - z, z - (minZ + width)));
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** Whether a far section lies wholly past the fog, so drawing it would only draw fog. */
    public static boolean pastFog(double camX, double camZ, int minX, int minZ, int width, double fogEnd) {
        return groundDistance(camX, camZ, minX, minZ, width) > fogEnd + CULL_MARGIN;
    }
}
