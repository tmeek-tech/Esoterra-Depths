package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import javax.annotation.Nullable;
import java.util.function.DoubleBinaryOperator;

/**
 * How the sea's cliffs are weathered (biome overhaul, Phase 6, 0.45.0). The pack gives its stony shores smooth grey faces
 * some forty blocks high, each block of them set a little back from the last. Here a face is moved in and out along the way
 * it looks: hard beds of rock stand out as ledges over the weak ones between them, ribs and clefts run down it, the waves
 * have cut a notch in at its foot, and in places its brow has slumped to a slope that grass can hold. The chalk's cliffs
 * are white and sheer instead, with seams of flint, over a shelf the sea has planed off at their foot.
 *
 * <p>Each answer comes from the seed and a block's own place, so that chunks agree. Heights are in blocks over the sea.
 */
final class CliffShape {
    /** The farthest a face is moved, in blocks. */
    static final double MOST = 7;
    /** How thick a bed and the weak seam under it are together. */
    private static final double BED = 7;

    private final long seed;
    private final Perlin beds, ribs, clefts, brow;

    CliffShape(long seed) {
        this.seed = seed;
        beds = LandBlocks.noise(seed, 48);
        ribs = LandBlocks.noise(seed, 49);
        clefts = LandBlocks.noise(seed, 50);
        brow = LandBlocks.noise(seed, 51);
    }

    private double unit(long k, int salt) { return Hashing.unit(Hashing.mix(seed, 0xC11F, k, salt)); }

    /** Where a block lies in the beds, counted in beds: they dip and swell over the length of a coast. */
    private double bed(double x, double y, double z) {
        return (y + 6 * beds.noise3(x / 74.0, y / 60.0, z / 74.0)) / BED + 40;
    }

    /** How much of a bed's foot is the weak seam. */
    private double weak(long k) { return 0.22 + 0.3 * unit(k, 1); }

    /** How far a face stands out at a block, or in where it is under 0. */
    double shift(double x, double y, double z, double crest) {
        double s = bed(x, y, z), k = Math.floor(s);
        long bed = (long) k;
        double b = s - k < weak(bed) ? -0.8 - 1.5 * unit(bed, 2) : 0.5 + 1.9 * unit(bed, 3);
        b += 3.0 * ribs.noise3(x / 16.0, y / 52.0, z / 16.0) + 1.3 * ribs.noise3(x / 6.5 + 40, y / 15.0, z / 6.5);
        double cleft = Math.abs(clefts.noise3(x / 15.0, y / 80.0, z / 15.0));
        if (cleft < 0.055) b -= 4.5 * (1 - cleft / 0.055);
        if (y >= -2 && y <= 2) b -= 1.8 * DuneField.smooth(0.55 + 1.4 * brow.noise3(x / 12.0 + 70, 0, z / 12.0));
        double over = y - crest + 12;
        if (over > 0) b -= 0.75 * over * slump(x, z);
        return Math.max(-MOST, Math.min(MOST, b));
    }

    /** How far a cliff's brow has slumped here: 0 where it stands sheer to the top. */
    double slump(double x, double z) { return DuneField.smooth((brow.noise3(x / 37.0, 0, z / 37.0) + 0.06) / 0.3); }

    /**
     * Whether a block is rock once its cliff is weathered.
     *
     * @param face  the way the cliff looks, as {@link CoastChunk#faces} has it
     * @param share how much of the weathering it takes: 1 in the land, 0 well outside it
     */
    boolean solid(PackRock rock, int sea, double x, int y, double z, double[] face, double share, double crest) {
        double here = rock.at(x, y, z), w = share * face[2];
        if (w <= 0) return here > 0;
        // far from the face either way nothing moves
        if (here > 0 == rock.at(x - face[0] * MOST, y, z - face[1] * MOST) > 0 && here > 0 == rock.at(x + face[0] * MOST, y, z + face[1] * MOST) > 0) return here > 0;
        // nor does a slope that is no cliff: moved along the way it falls, it would be combed into furrows
        double side = Math.abs(rock.at(x - 2 * face[0], y, z - 2 * face[1]) - rock.at(x + 2 * face[0], y, z + 2 * face[1]));
        double up = Math.abs(rock.at(x, y - 2, z) - rock.at(x, y + 2, z));
        w *= DuneField.smooth((side / (side + up + 1e-6) - 0.32) / 0.3);
        double b = w * shift(x, y - sea, z, crest);
        return rock.at(x - face[0] * b, y, z - face[1] * b) > 0;
    }

    /**
     * How high the broken rock heaped at a cliff's foot lies, in blocks over the sea, or far under it where the cliff drops
     * sheer into deep water, as it does along half of a coast. In a cove the heap is a strip of gravel beach.
     *
     * @param out  how far out from the water's edge
     * @param cove how much of what lies round is land ({@link CoastChunk#cove})
     */
    double heap(double x, double z, double out, double cove) {
        double there = heaped(x, z);
        if (there <= 0 || out > 30) return -99;
        double lift = DuneField.smooth((cove - 0.5) / 0.14), d = Math.max(0, out + 2.5 * brow.noise3(x / 14.0 + 33, 0, z / 14.0));
        double top = 1.8 * lift + 0.4 * (1 - lift) - (0.62 - 0.3 * lift) * d - 0.02 * d * d + 1.1 * ribs.noise3(x / 5.0 + 11, 0, z / 5.0);
        return top - 14 * (1 - there);
    }

    /** Whether broken rock lies at the foot of a cliff here: 0 for none, 1 for a whole heap. */
    double heaped(double x, double z) { return DuneField.smooth((brow.noise3(x / 41.0 + 300, 0, z / 41.0) + 0.1) / 0.12); }

    /** One block of rock fallen from a cliff, lying in the heap at its foot, turned by (cos, sin). */
    record Boulder(double x, double y, double z, double r, double flat, double cos, double sin, Block rock) {
        boolean holds(double px, double py, double pz) {
            // the foot stands as wide as the middle, on whatever lies under it
            double dx = px - x, dy = (py < y ? 0.3 : 1) * (py - y) / flat, dz = pz - z;
            // broken off along its beds, so blocky rather than round
            double worn = Math.sqrt(dx * dx + dy * dy + dz * dz), edge = Math.max(Math.abs(dx * cos + dz * sin), Math.max(Math.abs(dz * cos - dx * sin), Math.abs(dy)));
            return 0.55 * worn + 0.6 * edge < r;
        }
    }

    /** The boulder of one square of the heap, or null; the squares are {@link #FALLEN} blocks wide, a boulder never more than one off. */
    @Nullable
    Boulder boulder(int cx, int cz, DoubleBinaryOperator inland, DoubleBinaryOperator cove) {
        long h = Hashing.mix(seed, 0xB0D5, cx, cz);
        double x = (cx + 0.15 + 0.7 * Hashing.unit(h)) * FALLEN, z = (cz + 0.15 + 0.7 * Hashing.unit(h, 0x31)) * FALLEN;
        double there = heaped(x, z), size = Hashing.unit(h, 0x57), out = -inland.applyAsDouble(x, z);
        if (there < 0.45 || out < -3 || out > 17 || Hashing.unit(h, 0x73) > 0.85 - 0.035 * out) return null;
        double r = 1.3 + 3.6 * size * size * size + 0.9 * Hashing.unit(h, 0x8D);
        double lie = Math.max(-19, heap(x, z, out, cove.applyAsDouble(x, z)));
        double u = Hashing.unit(h, 0xA9);
        return new Boulder(x, lie + r * (0.45 + 0.35 * Hashing.unit(h, 0xC5)), z, r, 0.7 + 0.35 * Hashing.unit(h, 0xDB), Math.cos(6.283 * u), Math.sin(6.283 * u),
                u < 0.55 ? Blocks.STONE : u < 0.8 ? Blocks.ANDESITE : Blocks.TUFF);
    }

    static final int FALLEN = 5;

    /** What a coast's cliffs are made of: each of the land behind it (0.46.0; before, every one of them was grey). */
    enum Rock {
        GREY,
        /** Grey under plastered snow, with ice in its seams. */
        SNOWY,
        /** The badlands' banded clay. */
        RED,
        /** Sandstone, along deserts and savannas. */
        SUN,
        /** Grey under moss, along jungles. */
        MOSSY;

        /** The block of rock that has fallen from it, by the one that would have from a grey cliff. */
        Block fallen(Block grey) {
            return switch (this) {
                case GREY, SNOWY -> grey;
                case RED -> grey == Blocks.STONE ? Blocks.RED_SANDSTONE : grey == Blocks.ANDESITE ? Blocks.TERRACOTTA : Blocks.ORANGE_TERRACOTTA;
                case SUN -> grey == Blocks.STONE ? Blocks.SANDSTONE : Blocks.SMOOTH_SANDSTONE;
                case MOSSY -> grey == Blocks.STONE ? Blocks.MOSSY_COBBLESTONE : grey;
            };
        }

        /** The loose ground at its foot. */
        Block loose() {
            return switch (this) {
                case GREY, SNOWY, MOSSY -> ERBlocks.SHINGLE.get();
                case RED -> Blocks.RED_SAND;
                case SUN -> Blocks.SAND;
            };
        }
    }

    /** The rock a stony shore's block is. */
    Block stone(int x, int y, int z) { return stone(Rock.GREY, x, y, z); }

    /** The same on a coast of another rock. */
    Block stone(Rock rock, int x, int y, int z) {
        double s = bed(x, y, z), k = Math.floor(s), u = unit((long) k, 4);
        boolean weak = s - k < weak((long) k);
        double patch = ribs.noise3(x / 11.0 + 90, y / 11.0, z / 11.0);
        if (rock == Rock.RED) {
            // thin bands of the badlands' colours, most of them the plain clay between two bright ones
            if (y < -1) return patch > 0.1 ? Blocks.RED_SANDSTONE : Blocks.ORANGE_TERRACOTTA;
            long band = (long) Math.floor(y + 2.4 * beds.noise3(x / 88.0 + 140, 0, z / 88.0));
            double c = unit(band, 8);
            return c < 0.52 ? Blocks.TERRACOTTA : c < 0.76 ? Blocks.ORANGE_TERRACOTTA : c < 0.86 ? Blocks.RED_TERRACOTTA : c < 0.94 ? Blocks.YELLOW_TERRACOTTA : Blocks.WHITE_TERRACOTTA;
        }
        if (rock == Rock.SUN) return weak ? Blocks.SANDSTONE : u < 0.42 || patch > 0.3 ? Blocks.SMOOTH_SANDSTONE : Blocks.SANDSTONE;
        // the tide keeps the foot dark
        if (y <= 1 + 1.6 * brow.noise3(x / 9.0 + 20, 0, z / 9.0) && y > -7) return patch > 0.2 ? Blocks.TUFF : Blocks.DEEPSLATE;
        if (rock == Rock.SNOWY) {
            // the wind packs snow against the rock in patches, and the seams that water ran from are ice
            double drift = patch + 0.5 * ribs.noise3(x / 4.0 + 60, y / 3.0, z / 4.0);
            if (weak && u < 0.5) return Blocks.PACKED_ICE;
            if (drift > 0.3) return Blocks.SNOW_BLOCK;
        } else if (rock == Rock.MOSSY) {
            double damp = ribs.noise3(x / 8.0 + 130, y / 13.0, z / 8.0) + 0.4 * ribs.noise3(x / 3.5 + 130, y / 4.0, z / 3.5);
            if (damp > 0.24) return Blocks.MOSS_BLOCK;
            if (damp > 0.08) return Blocks.MOSSY_COBBLESTONE;
        }
        if (weak) return u < 0.45 ? Blocks.TUFF : Blocks.ANDESITE;
        return patch > 0.33 ? Blocks.ANDESITE : Blocks.STONE;
    }

    // ------------------------------------------------------------------------------------------ chalk

    /** Which of the chalk's courses a block lies in, each six blocks from one seam of flint to the next: they rise and dip a little. */
    private double course(double x, double y, double z) { return (y + 3.2 * beds.noise3(x / 95.0 + 30, 0, z / 95.0)) / 6.0; }

    /** The rock a chalk cliff's block is: white, with thin seams of flint. */
    Block chalk(int x, int y, int z) {
        double s = course(x, y, z);
        int k = (int) Math.floor(s);
        // a seam is one block thick, and breaks off here and there
        if (s - k < 1 / 6.0 && clefts.noise3(x / 13.0, k * 5.3, z / 13.0) > -0.12) return ERBlocks.FLINTY_CHALK.get();
        return ERBlocks.CHALK.get();
    }

    /** How far a chalk cliff's face stands out at a block, or in where it is under 0: bays between broad buttresses, leaning back a little. */
    double bow(double x, double y, double z) { return 4.2 * ribs.noise3(x / 27.0 + 15, 0, z / 27.0) - 0.09 * y + hollow(x, y, z); }

    /** Chalk comes away in slabs, along its cracks, so the hollows that they leave have an edge. */
    double hollow(double x, double y, double z) {
        double b = 1.3 * ribs.noise3(x / 7.0 + 200, y / 10.0, z / 7.0) + 0.9 * (unit((long) Math.floor(course(x, y, z)), 6) - 0.5);
        if (clefts.noise3(x / 19.0 + 90, y / 24.0, z / 19.0) > 0.12) b -= 2;
        if (clefts.noise3(x / 12.0 + 190, y / 13.0, z / 12.0) > 0.2) b -= 1.4;
        return b;
    }

    /**
     * How high the chalk that has come down lies against a white cliff's foot, in blocks over the sea: here and there a
     * long slope of it, along half of the rest a strand of shingle, or far under the sea where there is nothing.
     *
     * @param out how far out from the cliff's face
     */
    double slide(double x, double z, double out, double crest) {
        double d = Math.max(0, out), past = Math.max(0, d - 9);
        double slope = DuneField.smooth((brow.noise3(x / 31.0 + 500, 0, z / 31.0) - 0.1) / 0.28) * 0.52 * crest - 1.1 * d;
        double strand = 1.5 - 0.17 * d - 0.045 * past * past - 14 * (1 - heaped(x, z));
        return Math.max(slope, strand) + 0.9 * ribs.noise3(x / 4.5 + 11, 0, z / 4.5);
    }

    /** How deep the shelf that the sea has planed off before a white cliff lies, in blocks over the sea, out to where it drops away. */
    double planed(double x, double z, double out) {
        double d = Math.max(0, out), past = Math.max(0, d - 8 - 7 * brow.noise3(x / 19.0 + 700, 0, z / 19.0));
        return -1.4 - 0.1 * d - 0.05 * past * past + 0.8 * ribs.noise3(x / 9.0 + 77, 0, z / 9.0);
    }

    /** How much higher or lower the chalk's downs lie than the pack's ground at the cliff: they roll along the edge. */
    double roll(double x, double z) { return 15 * beds.noise3(x / 56.0 + 500, 0, z / 56.0) - 2; }

    /** Whether a block of the chalk's landscape is chalk or still the shore's grey rock, by how far inside it lies (0 to 1). */
    boolean white(int x, int y, int z, double in) { return in + 0.5 * clefts.noise3(x / 14.0 + 60, y / 14.0, z / 14.0) > 0.3; }
}
