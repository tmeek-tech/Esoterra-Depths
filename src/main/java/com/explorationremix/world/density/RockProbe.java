package com.explorationremix.world.density;

import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

/**
 * A world's final density for whoever only asks whether it is over 0, rock or not, at single places, one column after
 * another (0.45.7): Distant Horizons looks for the ground of its first rough far land so, eight blocks at a time from the
 * top of the world down, over a thousand columns a section. It asks the calling thread's own copy of the world's noise
 * ({@link RouterTemplate#alone}), and only for as much of it as settles the answer.
 */
public final class RockProbe implements DensityFunction.SimpleFunction {
    private final RouterTemplate world;

    public RockProbe(RouterTemplate world) { this.world = world; }

    /** Over 0 exactly where the world's density is; how far over or under is not to be relied on. */
    @Override
    public double compute(FunctionContext at) { return sign(world.alone().finalDensity(), at); }

    private static double sign(DensityFunction f, FunctionContext at) {
        if (f instanceof DensityFunctions.RangeChoice r) {
            double d = r.input().compute(at);
            return sign(d >= r.minInclusive() && d < r.maxExclusive() ? r.whenInRange() : r.whenOutOfRange(), at);
        }
        if (f instanceof DensityFunctions.Ap2 a) {
            switch (a.type()) {
                case MIN: {
                    double d = sign(a.argument1(), at);
                    return d > 0 ? sign(a.argument2(), at) : d;
                }
                case MAX: {
                    double d = sign(a.argument1(), at);
                    return d > 0 ? d : sign(a.argument2(), at);
                }
                default:
            }
        }
        return f.compute(at);
    }

    @Override
    public double minValue() { return world.source().finalDensity().minValue(); }

    @Override
    public double maxValue() { return world.source().finalDensity().maxValue(); }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException("a probe is never saved"); }
}
