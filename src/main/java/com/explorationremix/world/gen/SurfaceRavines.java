package com.explorationremix.world.gen;

import com.explorationremix.world.terrain.Overhead;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Which of vanilla's ravines would open to the sky (0.48.5; Taran, 29 Dec 2026: "remove vanilla surface ravines"). A ravine is
 * walked before it is cut, step for step as {@code CanyonWorldCarver.doCarve} does with the same random numbers, and its top
 * held against the ground over it. One that comes through the ground anywhere on land is left out whole, in every chunk it
 * would cross, so none ends at a wall or keeps a roof of turf; those that stay under the ground are kept, and so are those that
 * open only in the sea's floor. A pure function of the ravine and the land, worked out once for each.
 */
public final class SurfaceRavines {
    /**
     * How near under the ground a ravine's top counts as open: the ground asked for is an estimate the real one lies 0 to 4 blocks
     * over, and a roof thinner than this would be a skin of soil.
     */
    static final int CRUST = 3;
    private static final int REMEMBERED = 4096;

    private final Overhead land;
    private final ConcurrentHashMap<Ravine, Boolean> known = new ConcurrentHashMap<>();

    public SurfaceRavines(Overhead land) { this.land = land; }

    /** A ravine as its start chunk rolls it: the seed of its walk, where it begins, how wide, which way, how long and how tall. */
    public record Ravine(long seed, double x, double y, double z, float thickness, float yaw, float pitch, int steps, double yScale) {}

    /** Whether the ravine opens to the sky anywhere on land. */
    public boolean opens(CanyonCarverConfiguration config, int genDepth, Ravine r) {
        Boolean b = known.get(r);
        if (b != null) return b;
        if (known.size() >= REMEMBERED) known.clear();
        boolean open = walk(config, genDepth, r);
        known.put(r, open);
        return open;
    }

    private boolean walk(CanyonCarverConfiguration config, int genDepth, Ravine r) {
        RandomSource random = RandomSource.create(r.seed);
        // (its walls' widths by height: how wide they come out does not matter here, the random numbers they take do)
        for (int i = 0; i < genDepth; i++)
            if (i == 0 || random.nextInt(config.shape.widthSmoothness) == 0) {
                random.nextFloat();
                random.nextFloat();
            }
        double x = r.x, y = r.y, z = r.z;
        float yaw = r.yaw, pitch = r.pitch, turn = 0, tilt = 0;
        for (int i = 0; i < r.steps; i++) {
            double wide = 1.5 + Mth.sin(i * Mth.PI / r.steps) * r.thickness, high = wide * r.yScale;
            wide *= config.shape.horizontalRadiusFactor.sample(random);
            float middle = 1 - Mth.abs(0.5F - (float) i / r.steps) * 2;
            high *= (config.shape.verticalRadiusDefaultFactor + config.shape.verticalRadiusCenterFactor * middle) * Mth.randomBetween(random, 0.75F, 1);
            float level = Mth.cos(pitch);
            x += Mth.cos(yaw) * level;
            y += Mth.sin(pitch);
            z += Mth.sin(yaw) * level;
            pitch = pitch * 0.7F + tilt * 0.05F;
            yaw += turn * 0.05F;
            tilt = tilt * 0.8F + (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 2;
            turn = turn * 0.5F + (random.nextFloat() - random.nextFloat()) * random.nextFloat() * 4;
            if (random.nextInt(4) == 0) continue;
            int top = Mth.floor(y + high) + 1 + CRUST;
            if (open(x, z, top) || open(x - wide, z, top) || open(x + wide, z, top) || open(x, z - wide, top) || open(x, z + wide, top)) return true;
        }
        return false;
    }

    /** Whether a cut up to height {@code top} comes through the ground of a column on land. */
    private boolean open(double x, double z, int top) {
        Overhead.Surface s = land.at(Mth.floor(x), Mth.floor(z));
        return s.y() <= top && !(s.sea() && s.y() < land.seaLevel());
    }
}
