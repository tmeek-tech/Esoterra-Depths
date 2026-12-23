package com.explorationremix.world.density;

import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

import java.util.Arrays;

/**
 * Keeps, for one chunk, the values of a density function that answers the same at every height of a column
 * ({@link RouterTemplate}). The game does so by the last column asked ({@code cache_2d}), which never helps while it
 * fills a chunk's cells: it goes through them row by row, so each block's column differs from the last one's.
 */
final class ColumnMemo implements DensityFunction {
    private final DensityFunction inner;
    private final int x0, z0, size;
    private final double min, max;
    /** By column, made when first needed; NaN where nothing has asked yet. */
    private double[] values;
    /** The last column asked beyond the chunk: the game looks for the ground of columns round it from the sky down. */
    private int lastX, lastZ;
    private double last = Double.NaN;

    /** In a template: it keeps nothing until it is made for a chunk. */
    ColumnMemo(DensityFunction inner) { this(inner, 0, 0, 0); }

    private ColumnMemo(DensityFunction inner, int x0, int z0, int size) {
        this.inner = inner;
        this.x0 = x0;
        this.z0 = z0;
        this.size = size;
        this.min = inner.minValue();
        this.max = inner.maxValue();
    }

    @Override
    public double compute(FunctionContext ctx) {
        int x = ctx.blockX(), z = ctx.blockZ(), i = x - x0, k = z - z0;
        if (i < 0 || k < 0 || i >= size || k >= size) {
            if (x != lastX || z != lastZ || Double.isNaN(last)) {
                last = inner.compute(ctx);
                lastX = x;
                lastZ = z;
            }
            return last;
        }
        double[] v = values;
        if (v == null) {
            values = v = new double[size * size];
            Arrays.fill(v, Double.NaN);
        }
        double d = v[i * size + k];
        if (Double.isNaN(d)) v[i * size + k] = d = inner.compute(ctx);
        return d;
    }

    @Override
    public void fillArray(double[] arr, ContextProvider provider) { provider.fillAllDirectly(arr, this); }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        DensityFunction f = inner.mapAll(visitor);
        return visitor.apply(visitor instanceof RouterTemplate.Filler c ? new ColumnMemo(f, c.x(), c.z(), c.size()) : new ColumnMemo(f));
    }

    @Override
    public double minValue() { return min; }

    @Override
    public double maxValue() { return max; }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException("a chunk's noise is never saved"); }
}
