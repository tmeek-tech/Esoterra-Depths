package com.explorationremix.world.surface.land;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Locale;

/**
 * What lies on the seas' beds (biome overhaul, Phase 6, 0.45.1). The pack's are smooth slopes of one gravel or one sand. Here
 * broad fields of sand, shingle and clay run into each other, and in places reefs stand up out of them, cut by gullies: bare
 * rock for the kelp in mild and cold seas, gardens of coral in warm ones.
 *
 * <p>Pure functions of the seed and a column, so that chunks agree.
 */
final class SeaFloor {
    enum Sea implements StringRepresentable {
        MILD, COLD, FROZEN, LUKEWARM, WARM;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }

        boolean coral() { return this == WARM || this == LUKEWARM; }
    }

    /** How high a reef stands over the bed at most, and how many blocks under the surface it stays. */
    static final int HIGHEST = 10, UNDER = 5;

    private final long seed;
    private final Perlin reefs, fields, ragged;

    SeaFloor(long seed) {
        this.seed = seed;
        fields = LandBlocks.noise(seed, 62);
        reefs = LandBlocks.noise(seed, 63);
        ragged = LandBlocks.noise(seed, 61);
    }

    /** How much of a reef is here: 0 on open bed, 1 on its middle. Warm seas have the most of it. */
    double reef(double x, double z, Sea sea) {
        double least = sea == Sea.WARM ? 0.08 : sea == Sea.FROZEN ? 0.3 : 0.17;
        return DuneField.smooth((reefs.noise3(x / 71.0, 0.5, z / 71.0) + 0.38 * reefs.noise3(x / 23.0 + 80, 0.5, z / 23.0) - least) / 0.15);
    }

    /** How far a reef stands up here, in blocks over the bed: ridges and heads with gullies between them, down to the sand. */
    double rise(double x, double z, double reef) {
        if (reef <= 0) return 0;
        double ridge = 1 - 2.3 * Math.abs(reefs.noise3(x / 19.0 + 150, 0.5, z / 19.0)), head = ragged.noise3(x / 6.5 + 220, 0.5, z / 6.5);
        double gully = DuneField.smooth(Math.abs(reefs.noise3(x / 26.0 + 400, 0.5, z / 26.0)) / 0.09);
        return Math.max(0, Math.min(HIGHEST, reef * gully * (2.2 + 5.5 * Math.max(0, ridge) + 3.2 * head)));
    }

    /** The bed's own loose ground. */
    Block loose(double x, double z, Sea sea) {
        double a = fields.noise3(x / 57.0, 0.5, z / 57.0) + 0.3 * fields.noise3(x / 14.0 + 70, 0.5, z / 14.0), clay = fields.noise3(x / 37.0 + 300, 0.5, z / 37.0);
        return switch (sea) {
            case WARM -> Blocks.SAND;
            case LUKEWARM -> a < -0.36 ? ERBlocks.SHINGLE.get() : Blocks.SAND;
            case MILD -> clay > 0.4 ? Blocks.CLAY : a > -0.08 ? Blocks.SAND : ERBlocks.SHINGLE.get();
            case COLD -> clay > 0.46 ? Blocks.CLAY : a > 0.16 ? Blocks.SAND : a < -0.3 ? Blocks.GRAVEL : ERBlocks.SHINGLE.get();
            case FROZEN -> a > 0.1 ? Blocks.SAND : a < -0.25 ? Blocks.CLAY : ERBlocks.SHINGLE.get();
        };
    }

    /** The coral that a warm reef's colonies are of, five kinds in stands of one colour, or none: two thirds of a warm sea's reef is alive. */
    int colony(double x, double z, Sea sea) {
        double alive = ragged.noise3(x / 9.0 + 400, 0.5, z / 9.0) + 0.35 * ragged.noise3(x / 3.3 + 40, 0.5, z / 3.3);
        if (alive < (sea == Sea.WARM ? -0.12 : 0.1)) return -1;
        // each stand a cell of its own, a dozen blocks across, with bent sides
        double wx = x + 5 * ragged.noise3(x / 8.0, 0.5, z / 8.0 + 77), wz = z + 5 * ragged.noise3(x / 8.0 + 77, 0.5, z / 8.0);
        int best = 0;
        double near = 1e9;
        int cx = (int) Math.floor(wx / STAND), cz = (int) Math.floor(wz / STAND);
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                long h = Hashing.mix(seed, 0xC0AA1, i, j);
                double dx = (i + Hashing.unit(h)) * STAND - wx, dz = (j + Hashing.unit(h, 0x31)) * STAND - wz, d = dx * dx + dz * dz;
                if (d < near) {
                    near = d;
                    best = (int) (5 * Hashing.unit(h, 0x57));
                }
            }
        }
        return best;
    }

    private static final int STAND = 11;

    /** The rock a reef is of, where no coral grows on it. */
    Block rock(double x, double y, double z, Sea sea) {
        double patch = ragged.noise3(x / 8.0 + 140, y / 6.0, z / 8.0);
        if (sea.coral()) return patch > 0.24 ? Blocks.CALCITE : patch < -0.3 ? Blocks.SAND : Blocks.SANDSTONE;
        return patch > 0.3 ? Blocks.TUFF : patch < -0.2 ? Blocks.ANDESITE : Blocks.STONE;
    }
}
