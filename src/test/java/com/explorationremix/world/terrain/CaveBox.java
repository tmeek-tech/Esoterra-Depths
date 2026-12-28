package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.ElementDecor.What;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

/**
 * A box of blocks as a chunk has them when the element caves' decor is laid (0.47.0): the open space and rock of {@link
 * NoiseVox}, each block of rock in the stone the palette gives it, and what {@link ElementDecor} or {@link ReefDecor} then
 * puts down. For the tests that look at a cave without the game.
 */
final class CaveBox implements ElementDecor.World {
    /** The rocks that the caves' minerals grow on, as ElementCavesFeature tells them. */
    private static final Set<Rock> ORES = EnumSet.of(Rock.PITCHBLENDE, Rock.GUMMITE, Rock.CHROMITITE, Rock.PLATINUM_REEF, Rock.PENTLANDITE, Rock.MOLTEN_PENTLANDITE, Rock.COBALTITE_ORE);
    private static final Set<What> ORE_BLOCKS = EnumSet.of(What.PITCHBLENDE, What.GUMMITE, What.PENTLANDITE, What.MOLTEN_PENTLANDITE);
    /** What grows on a block rather than filling one. */
    static final Set<What> GROWS = EnumSet.of(What.SMALL_KUNZITE, What.MEDIUM_KUNZITE, What.LARGE_KUNZITE, What.KUNZITE, What.HIDDENITE, What.MICA_BOOKS, What.NEEDLES,
            What.PLATES, What.CRUST, What.RUBY_BUD, What.RUBY, What.UVAROVITE, What.NICKEL_BLOOM, What.COBALT_BLOOM, What.COBALT_CRUST);

    final Terrain t;
    final NoiseVox v;
    private final Rock[] rock;
    private final What[] what;
    /** The ways a block's growth points, one bit for each. */
    private final byte[] ways;

    CaveBox(Terrain t, int x0, int y0, int z0, int nx, int ny, int nz) {
        this.t = t;
        v = NoiseVox.build(t, x0, z0, nx, nz, y0, y0 + ny - 1);
        rock = new Rock[nx * ny * nz];
        what = new What[rock.length];
        ways = new byte[rock.length];
        IntStream.range(0, nx).parallel().forEach(i -> {
            for (int k = 0; k < nz; k++) {
                // as Minecraft's surface pass walks a column: a run of rock counts from the air over it
                int above = 0;
                boolean wet = false;
                for (int j = ny - 1; j >= 0; j--) {
                    int x = x0 + i, y = y0 + j, z = z0 + k, m = v.mat(x, y, z);
                    if (m != NoiseVox.ROCK) {
                        if (m == NoiseVox.AIR) above = 0;
                        wet = m != NoiseVox.AIR;
                        continue;
                    }
                    int below = 1;
                    while (below < 12 && j - below >= 0 && v.mat(x, y - below, z) == NoiseVox.ROCK) below++;
                    rock[slot(i, j, k)] = t.shape.layerAt(y) == Terrain.GARDENS ? gardens(t.gardens.packed(x, y - t.shape.bottom(Terrain.GARDENS), z)) : t.palette.shell(x, y, z, ++above, below, wet);
                }
            }
        });
    }

    /** The Deep Gardens' rock, which its field lays block by block: a hollow's own stones, else what is nearest deepslate. */
    private static Rock gardens(int p) {
        if ((p & 31) != GardensField.C_ROCK) return Rock.BLACKSTONE;
        return switch (p >> 5) {
            case GardensHollow.PITCHBLENDE -> Rock.PITCHBLENDE;
            case GardensHollow.GUMMITE -> Rock.GUMMITE;
            case GardensHollow.TUFF -> Rock.TUFF;
            default -> Rock.DEEPSLATE;
        };
    }

    private int slot(int i, int j, int k) { return (i * v.nz + k) * v.ny + j; }

    boolean in(int x, int y, int z) { return x >= v.x0 && x < v.x0 + v.nx && y >= v.y0 && y < v.y0 + v.ny && z >= v.z0 && z < v.z0 + v.nz; }

    /** The stone of a block of rock, or null. */
    Rock rock(int x, int y, int z) { return in(x, y, z) ? rock[slot(x - v.x0, y - v.y0, z - v.z0)] : null; }

    /** What the decor put at a block, or null. */
    What what(int x, int y, int z) { return in(x, y, z) ? what[slot(x - v.x0, y - v.y0, z - v.z0)] : null; }

    @Override
    public int at(int x, int y, int z) {
        if (!in(x, y, z)) return ROCK;
        What w = what(x, y, z);
        if (w != null) return GROWS.contains(w) ? -1 : ORE_BLOCKS.contains(w) ? ORE : ROCK;
        return switch (v.mat(x, y, z)) {
            case NoiseVox.AIR -> AIR;
            case NoiseVox.WATER -> WATER;
            case NoiseVox.LAVA -> -1;
            default -> ORES.contains(rock(x, y, z)) ? ORE : ROCK;
        };
    }

    @Override
    public void put(int x, int y, int z, What w, int dir) {
        if (!in(x, y, z)) return;
        int q = slot(x - v.x0, y - v.y0, z - v.z0);
        if (what[q] != w) ways[q] = 0;
        what[q] = w;
        ways[q] |= (byte) (1 << dir);
    }

    /** Lays the decor of every chunk that lies wholly in the box. */
    CaveBox decorate(boolean galleries) {
        for (int cx = Math.floorDiv(v.x0 + 15, 16); cx * 16 + 16 <= v.x0 + v.nx; cx++)
            for (int cz = Math.floorDiv(v.z0 + 15, 16); cz * 16 + 16 <= v.z0 + v.nz; cz++) {
                if (galleries) ReefDecor.chunk(t, cx, cz, this);
                else ElementDecor.chunk(t, cx, cz, this);
            }
        return this;
    }

    /** How many blocks of each thing it holds. */
    Map<What, Integer> count() {
        Map<What, Integer> n = new EnumMap<>(What.class);
        for (What w : what) if (w != null) n.merge(w, 1, Integer::sum);
        return n;
    }

    interface Block { void at(int x, int y, int z, What w, int dir); }

    /** Every thing the decor put down, with each way it grows. */
    void each(Block b) {
        for (int i = 0; i < v.nx; i++) for (int k = 0; k < v.nz; k++) for (int j = 0; j < v.ny; j++) {
            int q = slot(i, j, k);
            if (what[q] == null) continue;
            for (int d = 0; d < 6; d++) if ((ways[q] >> d & 1) != 0) b.at(v.x0 + i, v.y0 + j, v.z0 + k, what[q], d);
        }
    }

    /** What is wrong with where things grow: one on nothing, or on something that is no whole block. */
    String footless() {
        StringBuilder bad = new StringBuilder();
        each((x, y, z, w, d) -> {
            if (!GROWS.contains(w) || bad.length() > 300) return;
            int[] g = ElementDecor.DIRS[d];
            if (in(x - g[0], y - g[1], z - g[2]) && at(x - g[0], y - g[1], z - g[2]) < ROCK) bad.append(' ').append(w).append(" at ").append(x).append(' ').append(y).append(' ').append(z);
        });
        return bad.toString();
    }
}
