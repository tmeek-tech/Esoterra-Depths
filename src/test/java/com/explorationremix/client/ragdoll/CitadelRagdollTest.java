package com.explorationremix.client.ragdoll;

import com.github.alexthe666.citadel.client.model.AdvancedEntityModel;
import com.github.alexthe666.citadel.client.model.AdvancedModelBox;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4d;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ragdolls for Alex's Mobs' creatures (0.39.0): a model drawn by Citadel (here a stand-in with Citadel's names, with a
 * baby's big head that does not pass its size on to its jaw) is read as Citadel draws it, comes apart, and goes back
 * together exactly as it died.
 */
class CitadelRagdollTest {
    /** A four-legged creature as Alex's Mobs builds one: a body, a neck, a big head (a baby's) with a jaw, a tail, legs. */
    static final class Toy extends AdvancedEntityModel<Entity> {
        final AdvancedModelBox body = new AdvancedModelBox("body", 0, 14, 0).cube(-4, -4, -6, 8, 8, 12);
        final AdvancedModelBox neck = new AdvancedModelBox("neck", 0, -2, -6).cube(-2, -2, -4, 4, 4, 4);
        final AdvancedModelBox head = new AdvancedModelBox("head", 0, 0, -4).cube(-3, -3, -6, 6, 6, 6);
        final AdvancedModelBox jaw = new AdvancedModelBox("jaw", 0, 2, -1).cube(-2, 0, -5, 4, 1, 5);
        final AdvancedModelBox tail = new AdvancedModelBox("tail", 0, -1, 6).cube(-1, -1, 0, 2, 2, 8);

        Toy() {
            body.child(neck.child(head.child(jaw))).child(tail);
            for (int i = 0; i < 4; i++) {
                body.child(new AdvancedModelBox("leg", (i & 1) == 0 ? 3 : -3, 4, i < 2 ? -4 : 4).cube(-1, 0, -1, 2, 8, 2));
            }
            body.keepAsRest();
        }

        /** Mid-stride, the head big and its size kept to itself, as a baby of Alex's Mobs is drawn. */
        void animate() {
            body.rotateAngleX = 0.1F;
            neck.rotateAngleX = -0.3F;
            head.rotateAngleY = 0.2F;
            head.setScale(1.5F);
            head.scaleChildren = false;
            jaw.rotateAngleX = 0.4F;
            tail.rotateAngleX = 0.5F;
            tail.rotateAngleY = -0.25F;
            for (int i = 0; i < 4; i++) ((AdvancedModelBox) body.childModels.get(2 + i)).rotateAngleX = (i == 0 || i == 3 ? 0.6F : -0.6F);
        }

        @Override
        public Iterable<Object> parts() {
            return List.of(body);
        }
    }

    /** The model's draw frame for a mob standing at its feet, facing 30 degrees round (as a LivingEntityRenderer sets it). */
    private static Matrix4d frameMatrix() {
        return new Matrix4d().rotateY(Math.toRadians(180.0 - 30.0)).scale(-1.0, -1.0, 1.0).translate(0.0, -1.501, 0.0);
    }

    /** Where Citadel draws each box: its own translate, Z Y X turns and size; its children at its size only if it passes it on. */
    private static void draw(AdvancedModelBox b, Matrix4d up, Map<Object, Matrix4d> out) {
        Matrix4d m = new Matrix4d(up).translate(b.rotationPointX / 16.0, b.rotationPointY / 16.0, b.rotationPointZ / 16.0)
                .rotateZ(b.rotateAngleZ).rotateY(b.rotateAngleY).rotateX(b.rotateAngleX).scale(b.scaleX, b.scaleY, b.scaleZ);
        out.put(b, new Matrix4d(m));
        if (!b.scaleChildren) m.scale(1.0 / b.scaleX, 1.0 / b.scaleY, 1.0 / b.scaleZ);
        for (Object c : b.childModels) draw((AdvancedModelBox) c, m, out);
    }

    /** Every cube corner as the tree places it now (the frame's space), part by part. */
    private static double[][] corners(ModelTree t, Xform frame) {
        float[] f = new float[t.size() * ModelTree.FIELDS];
        boolean[] vis = new boolean[t.size()], draw = new boolean[t.size()], passes = new boolean[t.size()];
        t.read(f, vis, draw, passes);
        Xform[] w = ModelTree.frames(t.size());
        t.world(f, passes, frame, false, w);
        double[][] out = new double[t.size()][];
        Vector3d p = new Vector3d();
        for (int i = 0; i < t.size(); i++) {
            float[] c = t.cubes[i];
            out[i] = new double[c.length / 6 * 24];
            for (int k = 0, o = 0; k < c.length; k += 6)
                for (int corner = 0; corner < 8; corner++) {
                    w[i].apply(((corner & 1) == 0 ? c[k] : c[k + 3]) / 16.0, ((corner & 2) == 0 ? c[k + 1] : c[k + 4]) / 16.0,
                            ((corner & 4) == 0 ? c[k + 2] : c[k + 5]) / 16.0, p);
                    out[i][o++] = p.x;
                    out[i][o++] = p.y;
                    out[i][o++] = p.z;
                }
        }
        return out;
    }

    private static double worst(double[][] a, double[][] b) {
        double worst = 0.0;
        for (int i = 0; i < a.length; i++) for (int c = 0; c < a[i].length; c++) worst = Math.max(worst, Math.abs(a[i][c] - b[i][c]));
        return worst;
    }

    @Test
    void readAsCitadelDrawsIt() {
        Toy m = new Toy();
        m.animate();
        assertTrue(CitadelModels.is(m));
        ModelTree t = ModelTree.of(m);
        assertNotNull(t, "a Citadel model is read");
        assertEquals(ModelTree.Kind.CITADEL, t.kind);
        assertEquals(9, t.size());
        assertNotNull(t.find("body/neck/head/jaw"));
        assertNotNull(t.find("body/leg#4"), "siblings of one name are told apart");
        assertTrue(t.isTop(m.body));
        assertFalse(t.isTop(m.head));
        // every cube where Citadel's own draw puts it (the jaw at the head's place but not its size)
        Map<Object, Matrix4d> drawn = new IdentityHashMap<>();
        draw(m.body, frameMatrix(), drawn);
        Xform frame = new Xform().from(frameMatrix());
        double[][] mine = corners(t, frame);
        double worst = 0.0;
        Vector3d p = new Vector3d();
        for (int i = 0; i < t.size(); i++) {
            Matrix4d at = drawn.get(t.node[i]);
            float[] c = t.cubes[i];
            for (int k = 0, o = 0; k < c.length; k += 6)
                for (int corner = 0; corner < 8; corner++) {
                    at.transformPosition(((corner & 1) == 0 ? c[k] : c[k + 3]) / 16.0, ((corner & 2) == 0 ? c[k + 1] : c[k + 4]) / 16.0,
                            ((corner & 4) == 0 ? c[k + 2] : c[k + 5]) / 16.0, p);
                    worst = Math.max(worst, Math.abs(p.x - mine[i][o++]));
                    worst = Math.max(worst, Math.abs(p.y - mine[i][o++]));
                    worst = Math.max(worst, Math.abs(p.z - mine[i][o++]));
                }
        }
        assertTrue(worst < 1.0E-5, "a cube is " + worst + " blocks from where Citadel draws it");
    }

    @Test
    void takenApartAndPutBackAsItDied() {
        Toy m = new Toy();
        m.animate();
        ModelTree t = ModelTree.of(m);
        assertNotNull(t);
        Xform frame = new Xform().from(frameMatrix());
        double[][] before = corners(t, frame);
        Snap s = new Snap();
        s.take(t, frame, false, 0.5, 0.0, 0.5, 0L);
        RagRig rig = RagRig.build(RagSpec.generic(), t, s);
        assertNotNull(rig, "it comes apart");
        assertTrue(rig.bodies.size() >= 2, "it comes apart into pieces: " + rig.names);
        rig.pose(t, frame, false, 0.0, 0.0, 0.0, 1.0F, (tree, i) -> {});
        double worst = worst(before, corners(t, frame));
        assertTrue(worst < 2.0E-3, "a cube moved " + worst + " blocks putting it back");
    }

    @Test
    void notTakenApartWithPartsItDoesNotKnow() {
        Toy m = new Toy();
        // a child that is not one of Citadel's boxes: its place cannot be read, so the mob dies as vanilla's do
        m.jaw.childModels.add(new Object());
        assertNull(ModelTree.of(m));
    }
}
