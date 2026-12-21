package com.explorationremix.world.surface;

import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.Locale;

/**
 * The Upper Caves' own noise fields, read by the land over them (biome overhaul, Phase 2, 0.39.9; the doc: "the land
 * tells you what lies under it"). The same fields from the same seed as the caves' shapes ({@link UpperShapes#field}),
 * pure noise, so a sub-biome can follow the caves without asking the shapes, which ask the land in their turn. Taran's
 * card: the lands are placed over the caves as they are; nothing here changes a cave.
 */
public final class CaveFields {
    /** A field a tell goes by. */
    public enum Field implements StringRepresentable {
        /**
         * The Root Vaults' mouths: where it passes 0.15 the warrens' top sheet climbs toward the ground, and under a
         * forest opens to the sky as a sunken way in (UpperShapes.mouthRamp).
         */
        MOUTHS,
        /**
         * The sinkholes' slow field: the pits open round its peaks over dry plains, deserts and badlands, where it
         * passes about 0.25 and its fast part carries it over 0.5 (UpperShapes.regionPeaks and pitScore).
         */
        PITS,
        HALLS;

        public static final Codec<Field> CODEC = StringRepresentable.fromEnum(Field::values);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Where the mouths' field opens a mouth (UpperShapes.mouthRamp). */
    public static final double MOUTH_OPEN = 0.15;

    private final Perlin mouths, pits, broad, fine, lean;

    public CaveFields(long seed) {
        this.mouths = UpperShapes.field(seed, 40);
        this.pits = UpperShapes.field(seed, 70);
        this.broad = UpperShapes.field(seed, 60);
        this.fine = UpperShapes.field(seed, 61);
        this.lean = UpperShapes.field(seed, 80);
    }

    public double value(Field f, int x, int z) {
        return switch (f) {
            case MOUTHS -> mouths(x, z);
            case PITS -> pits(x, z);
            case HALLS -> UpperShapes.hallField(broad, fine, x, z, UpperShapes.hallLean(lean, x, z));
        };
    }

    /** The mouths' field at a column, as UpperShapes.mouthRamp reads it. */
    public double mouths(int x, int z) { return UpperShapes.K2 * mouths.noise2(x / 70.0, z / 70.0); }

    /** The sinkholes' slow field at a column, as UpperShapes.regionPeaks reads it. */
    public double pits(int x, int z) { return UpperShapes.K2 * pits.noise2(x / UpperShapes.PIT_SCALE, z / UpperShapes.PIT_SCALE); }

    /**
     * How strongly a field shows round a point: for the mouths, the share of the ground within {@code radius} blocks
     * where a mouth opens; for the pits, the share where the slow field passes 0.25, round which pits open.
     */
    public double share(Field f, double cx, double cz, double radius) {
        int n = 0, hit = 0;
        double step = Math.max(8, radius / 9);
        double limit = switch (f) {
            case MOUTHS -> MOUTH_OPEN;
            case PITS -> 0.25;
            case HALLS -> 0.10; // a hall at its full height, clear of its tapering edges
        };
        for (double dx = -radius; dx <= radius; dx += step) {
            for (double dz = -radius; dz <= radius; dz += step) {
                if (dx * dx + dz * dz > radius * radius) continue;
                n++;
                if (value(f, (int) Math.floor(cx + dx), (int) Math.floor(cz + dz)) > limit) hit++;
            }
        }
        return n == 0 ? 0 : (double) hit / n;
    }
}
