package com.explorationremix.client.ragdoll;

import com.explorationremix.ExplorationRemix;
import net.minecraft.client.model.EntityModel;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Models drawn by Citadel, the library Alex's Mobs draws its creatures with (client.ragdoll, 0.39.0). Their parts are
 * Citadel's model boxes, not vanilla's parts, so a body cannot be taken apart from them the vanilla way: this reads
 * them by name (Citadel's own names, which the game does not rename), so Depths needs nothing of Citadel to run. With
 * Citadel missing, or changed past what this knows, a model is simply not one of these and its mob dies as vanilla's
 * do.
 * <p>
 * A box draws itself where its rotation point is, turned Z, then Y, then X (as vanilla's parts), at its own scale; its
 * children are drawn at that scale only if it is told to pass it on ({@code scaleChildren}).
 */
final class CitadelModels {
    static final String MODEL = "com.github.alexthe666.citadel.client.model.AdvancedEntityModel";
    static final String BOX = "com.github.alexthe666.citadel.client.model.AdvancedModelBox";
    static final String CUBE = "com.github.alexthe666.citadel.client.model.TabulaModelRenderUtils$ModelBox";

    private CitadelModels() {}

    /** Each model class's Citadel model class among its supers (Void: none). */
    private static final ClassValue<Class<?>> MODEL_OF = new ClassValue<>() {
        @Override
        protected Class<?> computeValue(Class<?> c) {
            for (Class<?> k = c; k != null; k = k.getSuperclass()) if (k.getName().equals(MODEL)) return k;
            return Void.class;
        }
    };

    @Nullable private static volatile Io io;
    private static volatile boolean broken;

    /** Whether {@code m} is drawn by Citadel's model (Alex's Mobs' creatures are). */
    static boolean is(@Nullable Object m) {
        return m != null && MODEL_OF.get(m.getClass()) != Void.class;
    }

    /** {@code m}'s parts as a tree, or null if they are not all Citadel's boxes (or Citadel is not as this knows it). */
    @Nullable
    static ModelTree tree(EntityModel<?> m) {
        Class<?> mc = MODEL_OF.get(m.getClass());
        if (mc == Void.class) return null;
        Io x = io(mc);
        if (x == null) return null;
        Object tops;
        try {
            tops = x.parts.invoke(m);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            return null;
        }
        if (!(tops instanceof Iterable<?> it)) return null;
        List<Object> nodes = new ArrayList<>();
        List<Integer> parent = new ArrayList<>();
        List<String> path = new ArrayList<>();
        List<float[]> cubes = new ArrayList<>();
        Set<String> names = new HashSet<>();
        int k = 0;
        for (Object top : it) {
            if (!add(x, top, -1, "", name(x, top, k++, names), nodes, parent, path, cubes, 0)) return null;
        }
        if (nodes.isEmpty()) return null;
        return ModelTree.other(ModelTree.Kind.CITADEL, x, nodes, parent, path, cubes);
    }

    private static boolean add(Io x, Object p, int up, String above, String name, List<Object> nodes, List<Integer> parent, List<String> path,
                               List<float[]> cubes, int depth) {
        // only Citadel's own boxes (a plain part of its kind keeps its children to itself); and no loop
        if (!x.box.isInstance(p) || depth > 64 || nodes.size() > 4096) return false;
        for (Object n : nodes) if (n == p) return false;
        int me = nodes.size();
        String full = above.isEmpty() ? name : above + "/" + name;
        nodes.add(p);
        parent.add(up);
        path.add(full);
        cubes.add(x.cubes(p));
        Iterable<?> children = x.children(p);
        if (children == null) return false;
        Set<String> names = new HashSet<>();
        int k = 0;
        for (Object c : children) {
            if (!add(x, c, me, full, name(x, c, k++, names), nodes, parent, path, cubes, depth + 1)) return false;
        }
        return true;
    }

    /** A box's name for its path (its own, or its place among its siblings), unique among them. */
    private static String name(Io x, Object p, int k, Set<String> taken) {
        String n = x.name(p);
        if (n == null || n.isEmpty()) n = "part" + k;
        n = n.replace('/', '_');
        String u = n;
        for (int i = 2; !taken.add(u); i++) u = n + "#" + i;
        return u;
    }

    @Nullable
    private static Io io(Class<?> modelClass) {
        Io x = io;
        if (x != null || broken) return x;
        synchronized (CitadelModels.class) {
            if (io != null || broken) return io;
            try {
                io = new Io(modelClass);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
                broken = true;
                ExplorationRemix.LOGGER.warn("Ragdolls: Citadel's models are not as expected, so its mobs die as vanilla's do ({})", ex.toString());
            }
            return io;
        }
    }

    /** Citadel's boxes read and set by their fields' names. */
    static final class Io implements ModelTree.PartIo {
        final Method parts;
        final Class<?> box;
        private final Field x, y, z, xRot, yRot, zRot, xScale, yScale, zScale;
        private final Field restX, restY, restZ, restXRot, restYRot, restZRot;
        private final Field show, passes, cubeList, childModels, name;
        private final Field minX, minY, minZ, maxX, maxY, maxZ;

        Io(Class<?> modelClass) throws ReflectiveOperationException {
            ClassLoader cl = modelClass.getClassLoader();
            parts = modelClass.getMethod("parts");
            box = Class.forName(BOX, false, cl);
            Class<?> cube = Class.forName(CUBE, false, cl);
            x = f(box, "rotationPointX");
            y = f(box, "rotationPointY");
            z = f(box, "rotationPointZ");
            xRot = f(box, "rotateAngleX");
            yRot = f(box, "rotateAngleY");
            zRot = f(box, "rotateAngleZ");
            xScale = f(box, "scaleX");
            yScale = f(box, "scaleY");
            zScale = f(box, "scaleZ");
            restX = f(box, "defaultPositionX");
            restY = f(box, "defaultPositionY");
            restZ = f(box, "defaultPositionZ");
            restXRot = f(box, "defaultRotationX");
            restYRot = f(box, "defaultRotationY");
            restZRot = f(box, "defaultRotationZ");
            show = f(box, "showModel");
            passes = f(box, "scaleChildren");
            cubeList = f(box, "cubeList");
            childModels = f(box, "childModels");
            name = f(box, "boxName");
            minX = f(cube, "posX1");
            minY = f(cube, "posY1");
            minZ = f(cube, "posZ1");
            maxX = f(cube, "posX2");
            maxY = f(cube, "posY2");
            maxZ = f(cube, "posZ2");
        }

        /** The field as {@code c} has it (its own first: a box's cube and child lists hide its super's). */
        private static Field f(Class<?> c, String n) throws NoSuchFieldException {
            Field f;
            try {
                f = c.getDeclaredField(n);
            } catch (NoSuchFieldException ex) {
                f = c.getField(n);
            }
            try {
                f.setAccessible(true);
            } catch (RuntimeException ignored) {
                // public anyway
            }
            return f;
        }

        @Nullable
        Iterable<?> children(Object p) {
            try {
                return childModels.get(p) instanceof Iterable<?> it ? it : null;
            } catch (IllegalAccessException ex) {
                return null;
            }
        }

        @Nullable
        String name(Object p) {
            try {
                return name.get(p) instanceof String s ? s : null;
            } catch (IllegalAccessException ex) {
                return null;
            }
        }

        float[] cubes(Object p) {
            try {
                if (!(cubeList.get(p) instanceof Iterable<?> it)) return new float[0];
                List<float[]> l = new ArrayList<>();
                for (Object q : it) {
                    l.add(new float[]{minX.getFloat(q), minY.getFloat(q), minZ.getFloat(q), maxX.getFloat(q), maxY.getFloat(q), maxZ.getFloat(q)});
                }
                float[] c = new float[l.size() * 6];
                for (int k = 0; k < l.size(); k++) System.arraycopy(l.get(k), 0, c, k * 6, 6);
                return c;
            } catch (IllegalAccessException | IllegalArgumentException ex) {
                return new float[0];
            }
        }

        @Override
        public void get(Object p, float[] f, int o) {
            try {
                f[o] = x.getFloat(p);
                f[o + 1] = y.getFloat(p);
                f[o + 2] = z.getFloat(p);
                f[o + 3] = xRot.getFloat(p);
                f[o + 4] = yRot.getFloat(p);
                f[o + 5] = zRot.getFloat(p);
                f[o + 6] = xScale.getFloat(p);
                f[o + 7] = yScale.getFloat(p);
                f[o + 8] = zScale.getFloat(p);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public void set(Object p, float[] f, int o, boolean scale) {
            try {
                x.setFloat(p, f[o]);
                y.setFloat(p, f[o + 1]);
                z.setFloat(p, f[o + 2]);
                xRot.setFloat(p, f[o + 3]);
                yRot.setFloat(p, f[o + 4]);
                zRot.setFloat(p, f[o + 5]);
                if (!scale) return;
                xScale.setFloat(p, f[o + 6]);
                yScale.setFloat(p, f[o + 7]);
                zScale.setFloat(p, f[o + 8]);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }

        /** Only its sizes, from {@code f} from {@code o} (its x y z scales). */
        void setSizes(Object p, float[] f, int o) {
            try {
                xScale.setFloat(p, f[o + 6]);
                yScale.setFloat(p, f[o + 7]);
                zScale.setFloat(p, f[o + 8]);
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public boolean visible(Object p) {
            try {
                return show.getBoolean(p);
            } catch (IllegalAccessException ex) {
                return true;
            }
        }

        @Override
        public boolean drawn(Object p) {
            try {
                return cubeList.get(p) instanceof java.util.Collection<?> c && !c.isEmpty();
            } catch (IllegalAccessException ex) {
                return true;
            }
        }

        @Override
        public boolean passes(Object p) {
            try {
                return passes.getBoolean(p);
            } catch (IllegalAccessException ex) {
                return false;
            }
        }

        @Override
        public void rest(Object p, float[] f, int o) {
            try {
                f[o] = restX.getFloat(p);
                f[o + 1] = restY.getFloat(p);
                f[o + 2] = restZ.getFloat(p);
                f[o + 3] = restXRot.getFloat(p);
                f[o + 4] = restYRot.getFloat(p);
                f[o + 5] = restZRot.getFloat(p);
                f[o + 6] = 1.0F;
                f[o + 7] = 1.0F;
                f[o + 8] = 1.0F;
            } catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        }

        @Override
        public boolean sizesAtEnd() { return false; }
    }
}
