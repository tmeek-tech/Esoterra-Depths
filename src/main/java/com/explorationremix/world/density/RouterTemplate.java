package com.explorationremix.world.density;

import net.minecraft.util.CubicSpline;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.synth.BlendedNoise;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.UnaryOperator;

/**
 * A world's terrain noise, sorted once so that every chunk can set up its own copy cheaply (0.45.3).
 *
 * <p>Each chunk gets its own copy of the world's density functions, in which the parts marked {@code interpolated},
 * {@code flat_cache} and so on are tables of that chunk's. The game makes the copy by walking the whole tree and looking
 * every node up by its contents, which reads everything below that node again. Tectonic's tree is so large that this was
 * a sixth of all the work of a chunk made for Distant Horizons, and it is done again for every single column that
 * something asks the height of. The result only depends on the world, though: which nodes are the same, and which need
 * a chunk's own tables below them. So that is found out once here, and a chunk then makes only the nodes that hold
 * something of its own, each from ones it has already made. What the functions answer is the game's, bit for bit: they
 * are the same functions over the same tables, made in the same order.
 *
 * <p>A part that only depends on the column (its splines and flat noises) is also answered once a column instead of once
 * a block, wherever the pack left it without a cache ({@link ColumnMemo}).
 */
public final class RouterTemplate {
    /** What keeps a world's template: its {@code RandomState}. */
    public interface Owner {
        /** The template of its {@code router}, or null if it can't be sorted. */
        @Nullable RouterTemplate er$template(NoiseRouter router);
    }

    /** Off only while {@code /depths samechunks} makes chunks the game's own way to compare with. */
    public static volatile boolean enabled = true;

    private final NoiseRouter source;
    /** The router in terms of {@link #shells}. */
    private final NoiseRouter roots;
    /** Every node that a chunk needs one of its own of, with {@link Slot}s for what lies below it, lowest first. */
    private final DensityFunction[] shells;
    private final ThreadLocal<NoiseRouter> alone = ThreadLocal.withInitial(() -> fill(RouterTemplate::keepLast, 0, 0, 0));

    public RouterTemplate(NoiseRouter router) {
        Sorter sorter = new Sorter();
        source = router;
        roots = router.mapAll(sorter);
        shells = sorter.shells.toArray(new DensityFunction[0]);
    }

    /** The router this was made from. */
    public NoiseRouter source() { return source; }

    /** How many functions a chunk makes for itself. */
    public int size() { return shells.length; }

    /**
     * The router for one chunk (or for one column that something asks about). Only for chunks that the game does not
     * blend with old ones: those keep the game's own way.
     *
     * @param own what the game turns a rebuilt node into for that chunk ({@code NoiseChunk.wrapNew})
     * @param x   the chunk's lowest block
     * @param z   the chunk's lowest block
     * @param size how many blocks across, with the far edge that its interpolation reads
     */
    public NoiseRouter fill(UnaryOperator<DensityFunction> own, int x, int z, int size) {
        Filler filler = new Filler(new DensityFunction[shells.length], own, x, z, size);
        for (int i = 0; i < shells.length; i++) filler.made[i] = shells[i].mapAll(filler);
        return roots.mapAll(filler);
    }

    /**
     * The router for whoever asks about single places and has no chunk: the biomes where no chunk is made yet, and the
     * first rough far land of Distant Horizons, which looks for the ground of a column from the sky down. In the world's
     * own router the pack's caches keep nothing, so each place costs every spline and flat noise again, some of them many
     * times over. This copy is the calling thread's own: it gives the same answers, but keeps what only depends on the
     * column for the last column asked, and what the pack means to ask for more than once a block for the last block.
     */
    public NoiseRouter alone() { return alone.get(); }

    /** One of the router's functions, which each thread that asks it answers from its own copy ({@link #alone}). */
    public DensityFunction asked(Function<NoiseRouter, DensityFunction> which) { return new Asked(which, which.apply(source)); }

    private final class Asked implements DensityFunction.SimpleFunction {
        private final Function<NoiseRouter, DensityFunction> which;
        private final DensityFunction same;

        Asked(Function<NoiseRouter, DensityFunction> which, DensityFunction same) {
            this.which = which;
            this.same = same;
        }

        @Override
        public double compute(FunctionContext ctx) { return which.apply(alone()).compute(ctx); }

        @Override
        public double minValue() { return same.minValue(); }

        @Override
        public double maxValue() { return same.maxValue(); }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { return same.codec(); }
    }

    private static DensityFunction keepLast(DensityFunction f) {
        if (!(f instanceof DensityFunctions.Marker m)) return f;
        if (column(m.wrapped())) return new ColumnMemo(m.wrapped());
        return m.type() == DensityFunctions.Marker.Type.CacheOnce ? new LastPlace(m.wrapped()) : m.wrapped();
    }

    /** Keeps the last value a function gave, for {@link #alone}. */
    private static final class LastPlace implements DensityFunction {
        private final DensityFunction inner;
        private int x, y, z;
        private double last = Double.NaN;

        LastPlace(DensityFunction inner) { this.inner = inner; }

        @Override
        public double compute(FunctionContext ctx) {
            int bx = ctx.blockX(), by = ctx.blockY(), bz = ctx.blockZ();
            if (bx != x || by != y || bz != z || Double.isNaN(last)) {
                last = inner.compute(ctx);
                x = bx;
                y = by;
                z = bz;
            }
            return last;
        }

        @Override
        public void fillArray(double[] arr, ContextProvider provider) { provider.fillAllDirectly(arr, this); }

        @Override
        public DensityFunction mapAll(Visitor visitor) { return visitor.apply(new LastPlace(inner.mapAll(visitor))); }

        @Override
        public double minValue() { return inner.minValue(); }

        @Override
        public double maxValue() { return inner.maxValue(); }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException("a thread's noise is never saved"); }
    }

    /** Makes a chunk's nodes from the shells. */
    record Filler(DensityFunction[] made, UnaryOperator<DensityFunction> own, int x, int z, int size) implements DensityFunction.Visitor {
        @Override
        public DensityFunction apply(DensityFunction f) { return own.apply(f); }
    }

    /** Stands for a node in the shells above it. */
    private static final class Slot implements DensityFunction {
        /** Where a chunk's own node is, or -1 for one that every chunk shares. */
        final int index;
        /** That shared node. */
        final DensityFunction shared;
        final double min, max;
        /** Whether its value is the same at every height of a column. */
        final boolean column;
        /** ...and whether to keep it by column: if working it out costs more than looking it up. */
        final boolean keep;
        /** Whether a {@code cache_once} may answer for it, below no table of the chunk's. */
        final boolean once;
        /** The node that keeps its values by column, once something above it needs one. */
        Slot memo;

        Slot(int index, DensityFunction f, DensityFunction shared, boolean column, boolean keep, boolean once) {
            this.index = index;
            this.shared = shared;
            this.min = f.minValue();
            this.max = f.maxValue();
            this.column = column;
            this.keep = keep;
            this.once = once;
        }

        @Override
        public DensityFunction mapAll(Visitor visitor) {
            if (visitor instanceof Filler f) return index < 0 ? shared : f.made[index];
            if (visitor instanceof Below b) return b.see(this);
            return this;
        }

        @Override
        public double compute(FunctionContext ctx) { throw new UnsupportedOperationException("a template holds no values"); }

        @Override
        public void fillArray(double[] arr, ContextProvider provider) { throw new UnsupportedOperationException("a template holds no values"); }

        @Override
        public double minValue() { return min; }

        @Override
        public double maxValue() { return max; }

        @Override
        public KeyDispatchDataCodec<? extends DensityFunction> codec() { throw new UnsupportedOperationException("a template is never saved"); }
    }

    /** A look at the slots right below a node. */
    private abstract static class Below implements DensityFunction.Visitor {
        abstract DensityFunction see(Slot slot);

        @Override
        public DensityFunction apply(DensityFunction f) { return f; }
    }

    /** Walks the world's router in the game's order and sorts out its nodes. */
    private static final class Sorter implements DensityFunction.Visitor {
        final List<DensityFunction> shells = new ArrayList<>();
        /** Nodes by contents. What lies below them is slots, each the only one of its kind, so this never reads a tree. */
        private final Map<DensityFunction, Slot> slots = new HashMap<>();

        @Override
        public DensityFunction apply(DensityFunction f) {
            // a holder's value has been through here already, and constants are themselves
            if (f instanceof DensityFunctions.HolderHolder h) return h.function().value();
            if (f instanceof DensityFunctions.Constant || f instanceof Slot) return f;
            Slot s = slots.get(f);
            if (s == null) slots.put(f, s = sort(f));
            return s;
        }

        private Slot sort(DensityFunction f) {
            Look look = new Look();
            f.mapAll(look);
            boolean own = look.own || !stateless(f), column = column(f), costly = look.costly || costs(f), once = look.once;
            if (f instanceof DensityFunctions.Marker m) {
                // what a flat cache holds is a table of the chunk's already
                if (m.type() == DensityFunctions.Marker.Type.FlatCache) costly = once = false;
                once |= m.type() == DensityFunctions.Marker.Type.CacheOnce;
            }
            if (!column) {
                Keep keep = new Keep();
                f = f.mapAll(keep);
                own |= keep.kept;
            }
            // While it fills a cell, the game's cache_once can answer one block with another's value: such a part is left
            // to answer when and where it always did.
            return add(f, own, column, column && costly && !once, once);
        }

        private Slot add(DensityFunction f, boolean own, boolean column, boolean keep, boolean once) {
            if (!own) return new Slot(-1, f, f.mapAll(new Share()), column, keep, once);
            shells.add(f);
            return new Slot(shells.size() - 1, f, null, column, keep, once);
        }

        /** Finds what the slots below a node say about it. */
        private static final class Look extends Below {
            boolean own, costly, once;

            @Override
            DensityFunction see(Slot s) {
                own |= s.index >= 0;
                costly |= s.keep || s.column && s.once;
                once |= s.once;
                return s;
            }
        }

        /** Has the costly slots below a node, if they only depend on the column, answer once a column. */
        private final class Keep extends Below {
            boolean kept;

            @Override
            DensityFunction see(Slot s) {
                if (!s.keep) return s;
                kept = true;
                if (s.memo == null) s.memo = add(new ColumnMemo(s), true, true, false, false);
                return s.memo;
            }
        }

        /** Puts the shared nodes themselves below a node that is shared too. */
        private static final class Share extends Below {
            @Override
            DensityFunction see(Slot s) { return s.shared; }
        }
    }

    /** Whether {@code f} itself remembers nothing between questions, so that chunks and threads can share it. */
    private static boolean stateless(DensityFunction f) {
        if (f instanceof DensityFunctions.Marker || f == DensityFunctions.BeardifierMarker.INSTANCE) return false;
        return f.getClass().getEnclosingClass() == DensityFunctions.class || f instanceof BlendedNoise;
    }

    /** Whether {@code f} itself is worth remembering. */
    private static boolean costs(DensityFunction f) {
        return f instanceof DensityFunctions.Noise || f instanceof DensityFunctions.ShiftedNoise || f instanceof DensityFunctions.Spline
                || f instanceof DensityFunctions.ShiftA || f instanceof DensityFunctions.ShiftB;
    }

    /** Whether {@code f} is known to answer the same at every height of a column. */
    private static boolean column(DensityFunction f) {
        if (f instanceof Slot s) return s.column;
        if (f instanceof ColumnMemo) return true;
        if (f instanceof DensityFunctions.Constant || f instanceof DensityFunctions.ShiftA || f instanceof DensityFunctions.ShiftB) return true;
        // (what the game blends with old chunks: constants in any other)
        if (f == DensityFunctions.BlendAlpha.INSTANCE || f == DensityFunctions.BlendOffset.INSTANCE) return true;
        if (f instanceof DensityFunctions.Noise n) return n.yScale() == 0;
        if (f instanceof DensityFunctions.ShiftedNoise n) return n.yScale() == 0 && column(n.shiftX()) && column(n.shiftY()) && column(n.shiftZ());
        if (f instanceof DensityFunctions.Ap2 a) return column(a.argument1()) && column(a.argument2());
        if (f instanceof DensityFunctions.MulOrAdd m) return column(m.input());
        if (f instanceof DensityFunctions.Mapped m) return column(m.input());
        if (f instanceof DensityFunctions.Clamp c) return column(c.input());
        if (f instanceof DensityFunctions.RangeChoice r) return column(r.input()) && column(r.whenInRange()) && column(r.whenOutOfRange());
        if (f instanceof DensityFunctions.Spline s) return column(s.spline());
        if (f instanceof DensityFunctions.Marker m) return switch (m.type()) {
            case FlatCache, Cache2D, CacheOnce -> column(m.wrapped());
            case Interpolated, CacheAllInCell -> false;
        };
        return false;
    }

    private static boolean column(CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> spline) {
        if (spline instanceof CubicSpline.Constant) return true;
        if (!(spline instanceof CubicSpline.Multipoint<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> m)) return false;
        if (!column(m.coordinate().function().value())) return false;
        for (CubicSpline<DensityFunctions.Spline.Point, DensityFunctions.Spline.Coordinate> v : m.values()) if (!column(v)) return false;
        return true;
    }
}
