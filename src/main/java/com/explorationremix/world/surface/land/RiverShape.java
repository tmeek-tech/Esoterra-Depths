package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import javax.annotation.Nullable;
import java.util.function.DoubleBinaryOperator;

/**
 * How a river's edges lie (biome overhaul, Phase 6, 0.45.1). The pack cuts its rivers as one trough, seven to ten blocks deep
 * from bank to bank, with grass down to the water all along. Here the stream has laid down bars of shingle and sand along a
 * third of it, sloping out under the water with boulders stranded on them, and on the Reed Banks the shallows have silted up
 * one block deep, in shelves that swell and narrow and slope away into the stream, for reeds to stand in.
 *
 * <p>Heights are the ground's top block over the sea's level: -1 lies level with the water, -2 is one block deep. {@code out}
 * is how far out in the water a column lies, under 0 on the bank.
 */
final class RiverShape {
    private final long seed;
    private final Perlin wide, ragged;

    RiverShape(long seed) {
        this.seed = seed;
        wide = LandBlocks.noise(seed, 60);
        ragged = LandBlocks.noise(seed, 61);
    }

    /** How much of a bar the stream has laid here: 0 along most of a river, 1 in the middle of one. */
    double bar(double x, double z) {
        return DuneField.smooth((wide.noise3(x / 47.0, 0.5, z / 47.0) + 0.3 * wide.noise3(x / 15.0 + 40, 0.5, z / 15.0) - 0.03) / 0.2);
    }

    /** A bar's top: awash at the water's edge, shelving away from it, with swells and dips a stride across. */
    double barTop(double x, double z, double out, double bar) {
        double d = Math.max(0, out + 2.2 * ragged.noise3(x / 11.0, 0.5, z / 11.0));
        return -0.35 - 0.27 * d - 0.012 * d * d + 0.8 * ragged.noise3(x / 7.0 + 60, 0.5, z / 7.0) - 9 * (1 - bar);
    }

    /** How far out the reeds' shelf reaches: broad in some bends, broken off in others. */
    double shelf(double x, double z) {
        double w = wide.noise3(x / 33.0 + 200, 0.5, z / 33.0) + 0.35 * ragged.noise3(x / 8.0 + 90, 0.5, z / 8.0);
        return w < -0.3 ? 0 : 3 + 17 * DuneField.smooth((w + 0.3) / 0.75);
    }

    /**
     * The top of the reeds' silt: one block under the water along the bank and on islets of it farther out, falling away to
     * the bed in a soft slope from the shelf's edge.
     */
    double silt(double x, double z, double out) {
        double past = out - shelf(x, z) - 2.4 * ragged.noise3(x / 4.5 + 120, 0.5, z / 4.5);
        double islet = out > 21 ? -9 : 24 * (ragged.noise3(x / 8.5 + 300, 0.5, z / 8.5) - 0.33) - Math.max(0, out - 16);
        return -2 + Math.min(0, Math.max(-1.25 * past - 0.05 * past * Math.max(0, past), islet));
    }

    /** The loose ground of a bar or of the bed between them: what the stream has washed down from the land it runs through. */
    Block bed(double x, double z, WaterGroundFeature.Stream kind) {
        double patch = ragged.noise3(x / 12.0 + 170, 0.5, z / 12.0) + 0.3 * ragged.noise3(x / 4.0 + 170, 0.5, z / 4.0);
        return switch (kind) {
            case SAND -> Blocks.SAND;
            case RED -> Blocks.RED_SAND;
            case SAVANNA -> patch > -0.3 ? Blocks.SAND : ERBlocks.SHINGLE.get();
            case JUNGLE -> patch > 0.12 ? Blocks.SAND : patch < -0.08 ? Blocks.MUD : ERBlocks.SHINGLE.get();
            case RIVER, ICY, REEDS -> patch > 0.2 ? Blocks.SAND : patch < -0.42 ? Blocks.CLAY : ERBlocks.SHINGLE.get();
        };
    }

    /** The rock of a boulder stranded in it, by the one that would lie in a river of the green lands. */
    Block stranded(Block grey, WaterGroundFeature.Stream kind) {
        return switch (kind) {
            case SAND -> CliffShape.Rock.SUN.fallen(grey);
            case RED -> CliffShape.Rock.RED.fallen(grey);
            case JUNGLE -> CliffShape.Rock.MOSSY.fallen(grey);
            case RIVER, ICY, REEDS, SAVANNA -> grey;
        };
    }

    /** The squares that boulders are drawn in, in blocks across. */
    static final int STRANDED = 8;

    /** The boulder of one square, or null: they lie on the bars, in groups, half of them out of the water. */
    @Nullable
    CliffShape.Boulder boulder(int cx, int cz, DoubleBinaryOperator out) {
        long h = Hashing.mix(seed, 0x51E9, cx, cz);
        double x = (cx + 0.2 + 0.6 * Hashing.unit(h)) * STRANDED, z = (cz + 0.2 + 0.6 * Hashing.unit(h, 0x31)) * STRANDED, bar = bar(x, z), d = out.applyAsDouble(x, z);
        if (bar < 0.6 || d < -1 || d > 11 || wide.noise3(x / 21.0 + 500, 0.5, z / 21.0) < 0.02 || Hashing.unit(h, 0x73) > 0.75) return null;
        double size = Hashing.unit(h, 0x57), r = 0.9 + 1.9 * size * size, u = Hashing.unit(h, 0xA9);
        return new CliffShape.Boulder(x, barTop(x, z, d, bar) + r * (0.5 + 0.35 * Hashing.unit(h, 0xC5)), z, r, 0.7 + 0.3 * Hashing.unit(h, 0xDB), Math.cos(6.283 * u),
                Math.sin(6.283 * u), u < 0.6 ? Blocks.STONE : u < 0.85 ? Blocks.ANDESITE : Blocks.MOSSY_COBBLESTONE);
    }
}
