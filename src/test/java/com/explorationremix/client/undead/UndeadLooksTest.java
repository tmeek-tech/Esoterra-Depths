package com.explorationremix.client.undead;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The zombies' and skeletons' looks: shared out evenly, each one's texture there, and drawn on the shapes their
 * textures were painted for (tools/undead_looks.py's boxes and {@link UndeadModels}' agree).
 */
class UndeadLooksTest {
    private static final Path TEXTURES = Path.of("src/main/resources/assets/explorationremix/textures/entity/undead");
    private static final String[] PARTS = {"head", "hat", "body", "right_arm", "left_arm", "right_leg", "left_leg"};
    private static final Map<String, String> OUTER = Map.of("body", "jacket", "right_arm", "right_sleeve", "left_arm", "left_sleeve",
            "right_leg", "right_pants", "left_leg", "left_pants");

    @Test
    void eachLookIsWornByAboutAsManyAsTheNext() {
        Random r = new Random(7);
        int[] counts = new int[4];
        int mobs = 20000;
        for (int i = 0; i < mobs; i++) counts[UndeadLooks.look(new UUID(r.nextLong(), r.nextLong()), 4)]++;
        for (int c : counts) assertTrue(Math.abs(c - mobs / 4) < mobs / 40, "a look's share is off: " + java.util.Arrays.toString(counts));
        // and a mob keeps its look
        UUID id = new UUID(0x1234_5678_9ABCL, 0xDEF0_1234_5678L);
        assertEquals(UndeadLooks.zombie(id), UndeadLooks.zombie(new UUID(id.getMostSignificantBits(), id.getLeastSignificantBits())));
    }

    @Test
    void everyLookHasItsTexture() throws IOException {
        for (String name : UndeadLooks.ZOMBIES) texture("zombie_" + name);
        for (String name : UndeadLooks.SKELETONS) texture("skeleton_" + name);
    }

    @Test
    void zombiesAreSolidUnderTheirClothes() throws IOException {
        ModelPart root = bake(UndeadModels.zombie());
        Map<String, List<int[]>> faces = faces(root);
        noTwoPiecesShareTexels(faces);
        for (String name : UndeadLooks.ZOMBIES) {
            BufferedImage img = texture("zombie_" + name);
            // the body under the outer layer is painted all over: a zombie has no holes in it
            for (String part : PARTS)
                if (!part.equals("hat"))
                    for (int[] f : faces.get(part)) assertOpaque(img, f, "zombie " + name + "'s " + part);
        }
    }

    @Test
    void skeletonsHaveWholeSkullsAndLimbs() throws IOException {
        ModelPart root = bake(UndeadModels.skeleton());
        Map<String, List<int[]>> faces = faces(root);
        noTwoPiecesShareTexels(faces);
        for (String name : UndeadLooks.SKELETONS) {
            BufferedImage img = texture("skeleton_" + name);
            for (String part : new String[]{"right_arm", "left_arm", "right_leg", "left_leg"})
                for (int[] f : faces.get(part)) assertOpaque(img, f, "skeleton " + name + "'s " + part);
            // the skull's front, crown and back (its sides may be broken, its underside is open as vanilla's)
            for (int[] f : faces.get("head"))
                if (f[4] == Z || (f[4] == Y && f[5] < 0)) assertOpaque(img, f, "skeleton " + name + "'s skull");
            // and the ribcage open between the ribs, as vanilla's
            int clear = 0;
            for (int[] f : faces.get("body")) clear += clear(img, f);
            assertTrue(clear > 100, "skeleton " + name + "'s ribcage is closed");
        }
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private static BufferedImage texture(String name) throws IOException {
        BufferedImage img = ImageIO.read(TEXTURES.resolve(name + ".png").toFile());
        assertEquals(64, img.getWidth(), name);
        assertEquals(64, img.getHeight(), name);
        return img;
    }

    private static ModelPart bake(LayerDefinition layer) {
        ModelPart root = layer.bakeRoot();
        for (String part : PARTS) assertTrue(root.hasChild(part), part);
        // each outer piece hangs on its part, so it is posed with it
        OUTER.forEach((part, piece) -> assertTrue(root.getChild(part).hasChild(piece), piece + " on " + part));
        return root;
    }

    private static final int X = 0, Y = 1, Z = 2;

    /**
     * Each piece's faces as drawn: the texels each covers and which way it faces, {u0, v0, u1, v1, axis, sign} (the
     * model's y points down: its crown faces -Y, its underside +Y).
     */
    private static Map<String, List<int[]>> faces(ModelPart root) {
        Map<String, List<int[]>> out = new HashMap<>();
        for (String part : PARTS) {
            ModelPart p = root.getChild(part);
            String piece = OUTER.get(part);
            if (piece != null) {
                // the piece on its own, then the part without it
                out.put(piece, quads(p.getChild(piece)));
                p.getChild(piece).visible = false;
            }
            out.put(part, quads(p));
            if (piece != null) p.getChild(piece).visible = true;
        }
        return out;
    }

    private static List<int[]> quads(ModelPart p) {
        Quads q = new Quads();
        p.render(new PoseStack(), q, 0xF000F0, 0);
        assertEquals(6, q.faces.size(), "a piece is one box");
        return q.faces;
    }

    private static void noTwoPiecesShareTexels(Map<String, List<int[]>> faces) {
        Map<Long, String> owner = new HashMap<>();
        faces.forEach((piece, list) -> {
            Set<Long> mine = new HashSet<>();
            for (int[] f : list)
                for (int u = f[0]; u < f[2]; u++)
                    for (int v = f[1]; v < f[3]; v++) mine.add(u * 64L + v);
            for (Long t : mine) {
                String was = owner.put(t, piece);
                assertTrue(was == null, piece + " and " + was + " share the texel " + t / 64 + ", " + t % 64);
            }
        });
    }

    private static void assertOpaque(BufferedImage img, int[] f, String what) {
        assertEquals(0, clear(img, f), what + " has clear texels in " + f[0] + ", " + f[1] + " to " + f[2] + ", " + f[3]);
    }

    private static int clear(BufferedImage img, int[] f) {
        int n = 0;
        for (int u = f[0]; u < f[2]; u++)
            for (int v = f[1]; v < f[3]; v++)
                if ((img.getRGB(u, v) >>> 24) == 0) n++;
        return n;
    }

    /** Collects the faces a part draws: the texels each covers, and which way it faces. */
    private static final class Quads implements VertexConsumer {
        final List<int[]> faces = new ArrayList<>();
        private final float[] uv = new float[8];
        private int n;

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            uv[n * 2] = u;
            uv[n * 2 + 1] = v;
            if (++n == 4) {
                n = 0;
                float u0 = Math.min(Math.min(uv[0], uv[2]), Math.min(uv[4], uv[6])), u1 = Math.max(Math.max(uv[0], uv[2]), Math.max(uv[4], uv[6]));
                float v0 = Math.min(Math.min(uv[1], uv[3]), Math.min(uv[5], uv[7])), v1 = Math.max(Math.max(uv[1], uv[3]), Math.max(uv[5], uv[7]));
                int axis = Math.abs(nx) > 0.5F ? X : Math.abs(ny) > 0.5F ? Y : Z;
                int sign = (axis == X ? nx : axis == Y ? ny : nz) > 0.0F ? 1 : -1;
                faces.add(new int[]{Math.round(u0 * 64), Math.round(v0 * 64), Math.round(u1 * 64), Math.round(v1 * 64), axis, sign});
            }
        }

        @Override public VertexConsumer vertex(double x, double y, double z) { return this; }
        @Override public VertexConsumer color(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer uv(float u, float v) { return this; }
        @Override public VertexConsumer overlayCoords(int u, int v) { return this; }
        @Override public VertexConsumer uv2(int u, int v) { return this; }
        @Override public VertexConsumer normal(float x, float y, float z) { return this; }
        @Override public void endVertex() {}
        @Override public void defaultColor(int r, int g, int b, int a) {}
        @Override public void unsetDefaultColor() {}
    }
}
