package com.explorationremix.client.ragdoll;

import com.explorationremix.mixin.client.ragdoll.AgeableHierarchicalModelAccessor;
import com.explorationremix.mixin.client.ragdoll.AgeableListModelAccessor;
import com.explorationremix.mixin.client.ragdoll.LlamaModelAccessor;
import com.explorationremix.mixin.client.ragdoll.ModelPartAccessor;
import com.explorationremix.mixin.client.ragdoll.RabbitModelAccessor;
import net.minecraft.client.model.AgeableHierarchicalModel;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.CamelModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.model.LlamaModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * One model's parts as a single list, every parent before its children (client.ragdoll, 0.32.x): each part's name
 * (its path from the model's top, the same in a mob's own model and in the armour or layer models drawn over it), its
 * cubes, and how the model places its top parts (a baby's head and body are drawn at their own sizes; a rabbit is drawn
 * smaller than its parts). Reads a part's pose into numbers and works out where every part is in the world from them.
 * <p>
 * 0.39.0: a part is read and set through {@link PartIo}, so a model whose parts are not vanilla's can be taken apart
 * too: Citadel's (Alex's Mobs' creatures), read by {@link CitadelModels}.
 */
final class ModelTree {
    /**
     * A model drawn from one root, from a list of heads and bodies, from a list, one that draws its own parts (llamas,
     * rabbits), or one drawn by Citadel (Alex's Mobs).
     */
    enum Kind { HIERARCHICAL, AGEABLE, LIST, CUSTOM, CITADEL }

    static final int GROUP_NONE = 0, GROUP_HEAD = 1, GROUP_BODY = 2;
    /** Fields kept for each part: x y z, xRot yRot zRot, xScale yScale zScale. */
    static final int FIELDS = 9;

    final Kind kind;
    /** Vanilla's parts (none for a model whose parts are another mod's: {@link #node} holds those). */
    final ModelPart[] parts;
    /** Every part, whatever kind it is, read and set through {@link #io}. */
    final Object[] node;
    final PartIo io;
    /** Each part's parent's index, or -1 for a top part. */
    final int[] parent;
    final String[] path;
    /** For an ageable model's top parts: drawn with the head or the body (a baby's sizes differ). */
    final int[] group;
    /** Each part's cubes: min x y z, max x y z (pixels) for each, one after another. */
    final float[][] cubes;
    final Map<String, Integer> index = new HashMap<>();

    /**
     * How the model's own draw places each group of its top parts (none, the heads, the bodies), grown and young: a
     * scale, then x y z (blocks, moved after the scale). A null group cannot be followed (a young llama is squashed).
     */
    private final double[][] grown, young;

    private ModelTree(Kind kind, List<ModelPart> parts, List<Integer> parent, List<String> path, List<Integer> group, double[][] grown, double[][] young) {
        this(kind, VANILLA, new ArrayList<Object>(parts), parent, path, group, vanillaCubes(parts), grown, young);
    }

    private ModelTree(Kind kind, PartIo io, List<Object> nodes, List<Integer> parent, List<String> path, List<Integer> group, List<float[]> cubes,
                      double[][] grown, double[][] young) {
        this.kind = kind;
        this.io = io;
        int n = nodes.size();
        this.node = nodes.toArray();
        this.parts = new ModelPart[io == VANILLA ? n : 0];
        for (int i = 0; i < this.parts.length; i++) this.parts[i] = (ModelPart) this.node[i];
        this.parent = new int[n];
        this.path = path.toArray(new String[0]);
        this.group = new int[n];
        this.cubes = new float[n][];
        for (int i = 0; i < n; i++) {
            this.parent[i] = parent.get(i);
            this.group[i] = group.get(i);
            index.putIfAbsent(this.path[i], i);
            this.cubes[i] = cubes.get(i);
        }
        this.grown = grown;
        this.young = young;
    }

    private static List<float[]> vanillaCubes(List<ModelPart> parts) {
        List<float[]> out = new ArrayList<>(parts.size());
        for (ModelPart p : parts) {
            List<ModelPart.Cube> cs = cubes(p);
            float[] c = new float[cs.size() * 6];
            for (int k = 0; k < cs.size(); k++) {
                ModelPart.Cube q = cs.get(k);
                c[k * 6] = q.minX;
                c[k * 6 + 1] = q.minY;
                c[k * 6 + 2] = q.minZ;
                c[k * 6 + 3] = q.maxX;
                c[k * 6 + 4] = q.maxY;
                c[k * 6 + 5] = q.maxZ;
            }
            out.add(c);
        }
        return out;
    }

    /**
     * A tree of another mod's parts (0.39.0, Citadel's): every parent before its children, each part's cubes as min x y z,
     * max x y z (pixels). Its model's own draw places its top parts itself, in the pose stack the parts are drawn in, so
     * they are taken as drawn (grown and young alike).
     */
    static ModelTree other(Kind kind, PartIo io, List<Object> nodes, List<Integer> parent, List<String> path, List<float[]> cubes) {
        List<Integer> group = new ArrayList<>(nodes.size());
        for (int i = 0; i < nodes.size(); i++) group.add(GROUP_NONE);
        return new ModelTree(kind, io, nodes, parent, path, group, cubes, groups(SAME, SAME, SAME), groups(SAME, SAME, SAME));
    }

    private static final double[] SAME = {1.0, 0.0, 0.0, 0.0};

    /** The same three groups (none, heads, bodies) all drawn as given. */
    private static double[][] groups(@Nullable double[] none, @Nullable double[] heads, @Nullable double[] bodies) {
        return new double[][]{none, heads, bodies};
    }

    /** Whether this model's parts can be followed when it is drawn grown or young. */
    boolean follows(boolean isYoung) {
        for (int i = 0; i < node.length; i++) if (parent[i] < 0 && (isYoung ? young : grown)[group[i]] == null) return false;
        return true;
    }

    int size() { return node.length; }

    /** Whether {@code p} is one of this model's top parts (the draw of one is the model's draw). */
    boolean isTop(Object p) {
        for (int i = 0; i < node.length; i++) if (parent[i] < 0 && node[i] == p) return true;
        return false;
    }

    @Nullable
    Integer find(String p) { return index.get(p); }

    // ------------------------------------------------------------------------------------------------ building

    private static final Map<EntityModel<?>, ModelTree> CACHE = Collections.synchronizedMap(new WeakHashMap<>());
    /** Models that cannot be taken apart (a kind this does not know), so they are not tried again. */
    private static final Map<EntityModel<?>, Boolean> NONE = Collections.synchronizedMap(new WeakHashMap<>());

    /** The model's parts, or null if it is not a kind of model that draws its parts in a way this can follow. */
    @Nullable
    static ModelTree of(EntityModel<?> m) {
        ModelTree t = CACHE.get(m);
        if (t != null) return t;
        if (NONE.containsKey(m)) return null;
        try {
            t = build(m);
        } catch (RuntimeException ex) {
            t = null;
        }
        if (t == null) NONE.put(m, Boolean.TRUE);
        else CACHE.put(m, t);
        return t;
    }

    @Nullable
    private static ModelTree build(EntityModel<?> m) {
        List<ModelPart> parts = new ArrayList<>();
        List<Integer> parent = new ArrayList<>();
        List<String> path = new ArrayList<>();
        List<Integer> group = new ArrayList<>();
        if (m instanceof HierarchicalModel<?> h) {
            ModelPart root = h.root();
            add(root, -1, "", GROUP_NONE, parts, parent, path, group);
            // a sniffer's and a camel's young are drawn smaller and lower by the model itself
            double[] young = SAME;
            if (m instanceof AgeableHierarchicalModel<?> ah) young = new double[]{Babies.youngScale(ah), 0.0, Babies.youngY(ah) / 16.0, 0.0};
            else if (m instanceof CamelModel<?>) young = new double[]{0.45, 0.0, 1.834375, 0.0};
            return new ModelTree(Kind.HIERARCHICAL, parts, parent, path, group, groups(SAME, SAME, SAME), groups(young, young, young));
        }
        if (m instanceof AgeableListModel<?> a) {
            Map<ModelPart, String> names = topNames(m);
            int i = 0;
            for (ModelPart p : Ageable.head(a)) {
                String n = names.getOrDefault(p, "head" + i);
                i++;
                add(p, -1, n, GROUP_HEAD, parts, parent, path, group);
            }
            i = 0;
            for (ModelPart p : Ageable.body(a)) {
                String n = names.getOrDefault(p, "part" + i);
                i++;
                add(p, -1, n, GROUP_BODY, parts, parent, path, group);
            }
            if (parts.isEmpty()) return null;
            double hs = Ageable.scaleHead(a) ? 1.5 / Ageable.f(a, 2) : 1.0, bs = 1.0 / Ageable.f(a, 3);
            double[] heads = {hs, 0.0, Ageable.f(a, 0) / 16.0, Ageable.f(a, 1) / 16.0}, bodies = {bs, 0.0, Ageable.f(a, 4) / 16.0, 0.0};
            return new ModelTree(Kind.AGEABLE, parts, parent, path, group, groups(SAME, SAME, SAME), groups(SAME, heads, bodies));
        }
        if (m instanceof ListModel<?> l) {
            int i = 0;
            for (ModelPart p : l.parts()) add(p, -1, "part" + i++, GROUP_NONE, parts, parent, path, group);
            return parts.isEmpty() ? null : new ModelTree(Kind.LIST, parts, parent, path, group, groups(SAME, SAME, SAME), groups(SAME, SAME, SAME));
        }
        if (m instanceof RabbitModel<?> r) {
            // a rabbit's parts by their layer's names: its head (with its ears and nose) and the rest, drawn at 0.6
            ModelPart[] top = Custom.rabbit(r);
            String[] names = {"left_hind_foot", "right_hind_foot", "left_haunch", "right_haunch", "body", "left_front_leg", "right_front_leg",
                    "head", "right_ear", "left_ear", "tail", "nose"};
            for (int i = 0; i < top.length; i++) {
                boolean head = i >= 7 && i != 10;
                add(top[i], -1, names[i], head ? GROUP_HEAD : GROUP_BODY, parts, parent, path, group);
            }
            double[] grownAll = {0.6, 0.0, 1.0, 0.0};
            return new ModelTree(Kind.CUSTOM, parts, parent, path, group, groups(SAME, grownAll, grownAll),
                    groups(SAME, new double[]{0.56666666, 0.0, 1.375, 0.125}, new double[]{0.4, 0.0, 2.25, 0.0}));
        }
        if (m instanceof LlamaModel<?> l) {
            // a young llama is drawn squashed (its sizes differ by axis), which a body cannot follow
            ModelPart[] top = Custom.llama(l);
            String[] names = {"head", "body", "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg", "right_chest", "left_chest"};
            for (int i = 0; i < top.length; i++) add(top[i], -1, names[i], GROUP_NONE, parts, parent, path, group);
            return new ModelTree(Kind.CUSTOM, parts, parent, path, group, groups(SAME, SAME, SAME), groups(null, null, null));
        }
        // 0.39.0: Alex's Mobs' creatures (Citadel's models)
        if (CitadelModels.is(m)) return CitadelModels.tree(m);
        return null;
    }

    private static void add(ModelPart p, int up, String name, int grp, List<ModelPart> parts, List<Integer> parent, List<String> path, List<Integer> group) {
        int me = parts.size();
        parts.add(p);
        parent.add(up);
        path.add(name);
        group.add(grp);
        for (Map.Entry<String, ModelPart> c : children(p).entrySet()) {
            String child = name.isEmpty() ? c.getKey() : name + "/" + c.getKey();
            add(c.getValue(), me, child, grp, parts, parent, path, group);
        }
    }

    /** A humanoid's top parts by what they are (the same names its armour's model gives them). */
    private static Map<ModelPart, String> topNames(EntityModel<?> m) {
        Map<ModelPart, String> n = new IdentityHashMap<>();
        if (m instanceof HumanoidModel<?> h) {
            n.put(h.head, "head");
            n.put(h.hat, "hat");
            n.put(h.body, "body");
            n.put(h.rightArm, "right_arm");
            n.put(h.leftArm, "left_arm");
            n.put(h.rightLeg, "right_leg");
            n.put(h.leftLeg, "left_leg");
        }
        if (m instanceof PlayerModel<?> p) {
            n.put(p.leftSleeve, "left_sleeve");
            n.put(p.rightSleeve, "right_sleeve");
            n.put(p.leftPants, "left_pants");
            n.put(p.rightPants, "right_pants");
            n.put(p.jacket, "jacket");
        }
        return n;
    }

    // ------------------------------------------------------------------------------------------------ the game's internals

    private static Field childrenField, cubesField;

    /** A part's children by name (the mixin's accessor in the game; by reflection in the tests, which run without it). */
    @SuppressWarnings("unchecked")
    static Map<String, ModelPart> children(ModelPart p) {
        if ((Object) p instanceof ModelPartAccessor a) return a.er$children();
        try {
            if (childrenField == null) {
                childrenField = ModelPart.class.getDeclaredField("children");
                childrenField.setAccessible(true);
            }
            return (Map<String, ModelPart>) childrenField.get(p);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @SuppressWarnings("unchecked")
    static List<ModelPart.Cube> cubes(ModelPart p) {
        if ((Object) p instanceof ModelPartAccessor a) return a.er$cubes();
        try {
            if (cubesField == null) {
                cubesField = ModelPart.class.getDeclaredField("cubes");
                cubesField.setAccessible(true);
            }
            return (List<ModelPart.Cube>) cubesField.get(p);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** An ageable model's head and body lists and its baby sizes (accessor in the game, reflection in the tests). */
    private static final class Ageable {
        private static Method head, body;
        private static Field[] fields;

        @SuppressWarnings("unchecked")
        static Iterable<ModelPart> head(AgeableListModel<?> a) {
            if ((Object) a instanceof AgeableListModelAccessor x) return x.er$headParts();
            return (Iterable<ModelPart>) call(a, "headParts");
        }

        @SuppressWarnings("unchecked")
        static Iterable<ModelPart> body(AgeableListModel<?> a) {
            if ((Object) a instanceof AgeableListModelAccessor x) return x.er$bodyParts();
            return (Iterable<ModelPart>) call(a, "bodyParts");
        }

        static boolean scaleHead(AgeableListModel<?> a) {
            if ((Object) a instanceof AgeableListModelAccessor x) return x.er$scaleHead();
            return (Boolean) get(a, "scaleHead");
        }

        static float f(AgeableListModel<?> a, int which) {
            if ((Object) a instanceof AgeableListModelAccessor x) {
                return switch (which) {
                    case 0 -> x.er$babyYHeadOffset();
                    case 1 -> x.er$babyZHeadOffset();
                    case 2 -> x.er$babyHeadScale();
                    case 3 -> x.er$babyBodyScale();
                    default -> x.er$bodyYOffset();
                };
            }
            String[] names = {"babyYHeadOffset", "babyZHeadOffset", "babyHeadScale", "babyBodyScale", "bodyYOffset"};
            return (Float) get(a, names[which]);
        }

        private static Object call(AgeableListModel<?> a, String name) {
            try {
                Method m = AgeableListModel.class.getDeclaredMethod(name);
                m.setAccessible(true);
                return m.invoke(a);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }

        private static Object get(AgeableListModel<?> a, String name) {
            try {
                Field f = AgeableListModel.class.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(a);
            } catch (ReflectiveOperationException ex) {
                throw new IllegalStateException(ex);
            }
        }
    }

    /** A sniffer model's baby sizes (accessor in the game, reflection in the tests). */
    private static final class Babies {
        static double youngScale(AgeableHierarchicalModel<?> m) {
            if ((Object) m instanceof AgeableHierarchicalModelAccessor x) return x.er$youngScaleFactor();
            return (Float) field(AgeableHierarchicalModel.class, m, "youngScaleFactor");
        }

        static double youngY(AgeableHierarchicalModel<?> m) {
            if ((Object) m instanceof AgeableHierarchicalModelAccessor x) return x.er$bodyYOffset();
            return (Float) field(AgeableHierarchicalModel.class, m, "bodyYOffset");
        }
    }

    /** The parts of the models that keep them to themselves (accessors in the game, reflection in the tests), in the order they are named. */
    private static final class Custom {
        static ModelPart[] rabbit(RabbitModel<?> r) {
            if ((Object) r instanceof RabbitModelAccessor x)
                return new ModelPart[]{x.er$leftRearFoot(), x.er$rightRearFoot(), x.er$leftHaunch(), x.er$rightHaunch(), x.er$body(),
                        x.er$leftFrontLeg(), x.er$rightFrontLeg(), x.er$head(), x.er$rightEar(), x.er$leftEar(), x.er$tail(), x.er$nose()};
            String[] f = {"leftRearFoot", "rightRearFoot", "leftHaunch", "rightHaunch", "body", "leftFrontLeg", "rightFrontLeg", "head",
                    "rightEar", "leftEar", "tail", "nose"};
            ModelPart[] out = new ModelPart[f.length];
            for (int i = 0; i < f.length; i++) out[i] = (ModelPart) field(RabbitModel.class, r, f[i]);
            return out;
        }

        static ModelPart[] llama(LlamaModel<?> l) {
            if ((Object) l instanceof LlamaModelAccessor x)
                return new ModelPart[]{x.er$head(), x.er$body(), x.er$rightHindLeg(), x.er$leftHindLeg(), x.er$rightFrontLeg(),
                        x.er$leftFrontLeg(), x.er$rightChest(), x.er$leftChest()};
            String[] f = {"head", "body", "rightHindLeg", "leftHindLeg", "rightFrontLeg", "leftFrontLeg", "rightChest", "leftChest"};
            ModelPart[] out = new ModelPart[f.length];
            for (int i = 0; i < f.length; i++) out[i] = (ModelPart) field(LlamaModel.class, l, f[i]);
            return out;
        }
    }

    private static Object field(Class<?> owner, Object o, String name) {
        try {
            Field f = owner.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    // ------------------------------------------------------------------------------------------------ poses

    /** Every part's fields now into {@code f} (9 each), whether it is shown ({@code vis}) and whether its own cubes are drawn. */
    void read(float[] f, boolean[] vis, boolean[] draw) {
        read(f, vis, draw, null);
    }

    /** As {@link #read(float[], boolean[], boolean[])}, and whether each part's children are drawn at its size ({@code passes}, if given). */
    void read(float[] f, boolean[] vis, boolean[] draw, @Nullable boolean[] passes) {
        for (int i = 0; i < node.length; i++) {
            Object p = node[i];
            io.get(p, f, i * FIELDS);
            vis[i] = io.visible(p);
            draw[i] = io.drawn(p);
            if (passes != null) passes[i] = io.passes(p);
        }
    }

    /** Every part's own rest pose (the model's layer as made, before any animation) into {@code f}. */
    void readRest(float[] f) {
        for (int i = 0; i < node.length; i++) io.rest(node[i], f, i * FIELDS);
    }

    /**
     * Where a top part's parent frame is: the draw frame, or the frame the model's own draw puts it in (a baby's head and
     * body at their own sizes, a rabbit smaller than its parts).
     */
    Xform top(int i, Xform frame, boolean isYoung, Xform out) {
        out.set(frame);
        double[] g = (isYoung ? young : grown)[group[i]];
        if (g == null || g == SAME) return out;
        Xform x = new Xform();
        x.s = g[0];
        x.t.set(g[0] * g[1], g[0] * g[2], g[0] * g[3]);
        return out.mul(frame, x);
    }

    /** Every part's place in the world (in the frame {@code frame} is given in) from the fields {@code f}, into {@code out}. */
    void world(float[] f, Xform frame, boolean young, Xform[] out) {
        world(f, null, frame, young, out);
    }

    /**
     * As {@link #world(float[], Xform, boolean, Xform[])}, a part whose {@code passes} is false drawing its children at the
     * size it was drawn in rather than its own (Citadel's parts; null: every part passes its size on, as vanilla's do).
     */
    void world(float[] f, @Nullable boolean[] passes, Xform frame, boolean young, Xform[] out) {
        Xform local = new Xform(), up = new Xform();
        for (int i = 0; i < node.length; i++) {
            int o = i * FIELDS;
            local.part(f[o], f[o + 1], f[o + 2], f[o + 3], f[o + 4], f[o + 5], f[o + 6], f[o + 7], f[o + 8]);
            if (parent[i] < 0) top(i, frame, young, up);
            else {
                int q = parent[i];
                up.set(out[q]);
                if (passes != null && !passes[q]) up.s /= ownScale(f, q);
            }
            out[i].mul(up, local);
        }
    }

    /** Part {@code i}'s own size in the fields {@code f}, as a uniform one (as {@link Xform#part} takes it). */
    static double ownScale(float[] f, int i) {
        int o = i * FIELDS;
        double s = (f[o + 6] + f[o + 7] + f[o + 8]) / 3.0;
        return Math.abs(s) > 1.0E-4 ? s : 1.0E-4;
    }

    // ------------------------------------------------------------------------------------------------ reading and setting parts

    /** How a kind of part is read and set: vanilla's, or another mod's that draws its parts its own way (Citadel's). */
    interface PartIo {
        /** The part's fields (x y z in pixels, xRot yRot zRot, xScale yScale zScale) into {@code f} from {@code o}. */
        void get(Object p, float[] f, int o);

        /** The part's fields from {@code f} from {@code o}: its sizes too only if {@code scale}. */
        void set(Object p, float[] f, int o, boolean scale);

        boolean visible(Object p);

        /** Whether its own cubes are drawn. */
        boolean drawn(Object p);

        /** Whether its children are drawn at its size too (vanilla's always are). */
        boolean passes(Object p);

        /** Its rest pose as made (sizes 1) into {@code f} from {@code o}. */
        void rest(Object p, float[] f, int o);

        /**
         * Whether its sizes go back with the rest of its fields once its mob is drawn. Citadel's models set a baby's sizes
         * just for their own draw and put them back after it, so those go back as soon as the part has been drawn instead
         * (else the model's own putting back is undone).
         */
        boolean sizesAtEnd();
    }

    static final PartIo VANILLA = new PartIo() {
        @Override
        public void get(Object o, float[] f, int i) {
            ModelPart p = (ModelPart) o;
            f[i] = p.x;
            f[i + 1] = p.y;
            f[i + 2] = p.z;
            f[i + 3] = p.xRot;
            f[i + 4] = p.yRot;
            f[i + 5] = p.zRot;
            f[i + 6] = p.xScale;
            f[i + 7] = p.yScale;
            f[i + 8] = p.zScale;
        }

        @Override
        public void set(Object o, float[] f, int i, boolean scale) {
            ModelPart p = (ModelPart) o;
            p.x = f[i];
            p.y = f[i + 1];
            p.z = f[i + 2];
            p.xRot = f[i + 3];
            p.yRot = f[i + 4];
            p.zRot = f[i + 5];
            if (!scale) return;
            p.xScale = f[i + 6];
            p.yScale = f[i + 7];
            p.zScale = f[i + 8];
        }

        @Override
        public boolean visible(Object o) { return ((ModelPart) o).visible; }

        @Override
        public boolean drawn(Object o) { return !((ModelPart) o).skipDraw; }

        @Override
        public boolean passes(Object o) { return true; }

        @Override
        public void rest(Object o, float[] f, int i) {
            PartPose p = ((ModelPart) o).getInitialPose();
            f[i] = p.x;
            f[i + 1] = p.y;
            f[i + 2] = p.z;
            f[i + 3] = p.xRot;
            f[i + 4] = p.yRot;
            f[i + 5] = p.zRot;
            f[i + 6] = 1.0F;
            f[i + 7] = 1.0F;
            f[i + 8] = 1.0F;
        }

        @Override
        public boolean sizesAtEnd() { return true; }
    };

    static Xform[] frames(int n) {
        Xform[] x = new Xform[n];
        for (int i = 0; i < n; i++) x[i] = new Xform();
        return x;
    }
}
