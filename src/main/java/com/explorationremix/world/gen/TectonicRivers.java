package com.explorationremix.world.gen;

import com.explorationremix.world.terrain.RiverField;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.RandomState;

import javax.annotation.Nullable;

/**
 * Tectonic's underground rivers, read from the pack's own density functions (Tectonic 3: {@code
 * tectonic:underground_river/total}, which its final density adds to the terrain under {@code min(0.0002, ...)}): a tall
 * tunnel at sea level under its river lines, carved where the term goes negative, flooded to sea level by its aquifer.
 * Wired to the world's seed the way the world wires them, and read through {@link PackProbe}, so each block reads
 * exactly what the world's noise chunks build there.
 *
 * <p>For a chunk far from every river, {@link #columnFloor} bounds the term from Tectonic's three slow fields alone, so
 * the chunk's noise corners need not be read: the term is {@code d + k * C * E * El * Ri} with {@code d} from 0 to 0.2,
 * {@code k} the config's -1 (0 with the rivers off), C (land), E (erosion) and Ri (the river line's ridge, at most
 * {@code 1 - 11 * ridges_folded} since its roof sharpness never rises over -11) the fields' splines, and El (height)
 * from 0 to 1; so it never reads under {@code k * C * E * clamp(1 - 11 * ridges_folded)}. Without those functions (a
 * Tectonic of another shape) the bound is left out and the corners are read.
 */
public final class TectonicRivers implements RiverField.Source {
    private static final ResourceLocation TOTAL = new ResourceLocation("tectonic", "underground_river/total");
    private static final ResourceLocation ON = new ResourceLocation("tectonic", "__constants/underground_rivers");
    private static final ResourceLocation LAND = new ResourceLocation("tectonic", "underground_river/spline/continents");
    private static final ResourceLocation EROSION = new ResourceLocation("tectonic", "underground_river/spline/erosion");
    private static final ResourceLocation RIDGES = new ResourceLocation("tectonic", "noise/continent/ridges_folded");
    /** The steepest a river's ridge falls off its line: Tectonic's roof sharpness is at most this (see the class notes). */
    private static final double RIDGE_FALL = 11;

    private final PackProbe total;
    @Nullable
    private final PackProbe land, erosion, ridges;
    /** How deep the config sends the term: 1 with the rivers on (its constant is -1), 0 with them off. */
    private final double depth;

    private TectonicRivers(PackProbe total, @Nullable PackProbe land, @Nullable PackProbe erosion, @Nullable PackProbe ridges, double depth) {
        this.total = total;
        this.land = land;
        this.erosion = erosion;
        this.ridges = ridges;
        this.depth = depth;
    }

    /**
     * Tectonic's rivers in the pack whose settings and registries these are, wired to {@code seed}; null where the pack
     * has no Tectonic rivers (no Tectonic, or a version without them).
     */
    @Nullable
    public static TectonicRivers find(RegistryAccess access, NoiseGeneratorSettings settings, long seed) {
        Registry<DensityFunction> reg = access.registryOrThrow(Registries.DENSITY_FUNCTION);
        DensityFunction total = reg.get(TOTAL);
        if (total == null) return null;
        DensityFunction on = reg.get(ON), land = reg.get(LAND), erosion = reg.get(EROSION), ridges = reg.get(RIDGES);
        boolean bound = on != null && land != null && erosion != null && ridges != null;
        DensityFunction zero = DensityFunctions.zero();
        NoiseRouter r = settings.noiseRouter();
        // the world wires its router's functions to the seed (each noise by its key); a router of our own made the same
        // way wires these identically
        NoiseRouter ours = new NoiseRouter(zero, zero, zero, zero, zero, zero,
                bound ? land : zero, bound ? erosion : zero, bound ? on : zero, bound ? ridges : zero,
                zero, total, zero, zero, zero);
        NoiseGeneratorSettings s = new NoiseGeneratorSettings(settings.noiseSettings(), settings.defaultBlock(), settings.defaultFluid(),
                ours, settings.surfaceRule(), settings.spawnTarget(), settings.seaLevel(), settings.disableMobGeneration(),
                settings.aquifersEnabled(), settings.oreVeinsEnabled(), settings.useLegacyRandomSource());
        NoiseRouter wired = RandomState.create(s, access.lookupOrThrow(Registries.NOISE), seed).router();
        int w = settings.noiseSettings().getCellWidth(), h = settings.noiseSettings().getCellHeight();
        PackProbe t = new PackProbe(wired.finalDensity(), w, h);
        if (!bound) return new TectonicRivers(t, null, null, null, 1);
        double k = wired.depth().compute(new DensityFunction.SinglePointContext(0, 0, 0));
        return new TectonicRivers(t, new PackProbe(wired.continents(), w, h), new PackProbe(wired.erosion(), w, h),
                new PackProbe(wired.ridges(), w, h), Math.max(0, -k));
    }

    /** True where the config has the rivers carved at all. */
    public boolean on() { return depth > 0; }

    @Override
    public double river(int x, int y, int z) { return total.density(x, y, z); }

    @Override
    public double columnFloor(int x, int z) {
        if (land == null) return Double.NEGATIVE_INFINITY;
        if (depth <= 0) return 0;
        double c = land.density(x, 0, z);
        if (c <= 0) return 0;
        double e = erosion.density(x, 0, z);
        if (e <= 0) return 0;
        double ri = Math.min(1, Math.max(0, 1 - RIDGE_FALL * ridges.density(x, 0, z)));
        return -depth * c * e * ri;
    }
}
