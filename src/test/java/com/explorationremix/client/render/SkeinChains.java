package com.explorationremix.client.render;

import com.explorationremix.client.model.Geometry;
import com.explorationremix.creature.GiantSkeinEntity;
import com.explorationremix.creature.SkeinEntity;
import com.explorationremix.creature.body.Limp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3d;

/**
 * Skeins and giant Skeins lying along a curve on a flat floor as they die, their pieces' frames set as their renderers
 * set them (head at the front, each plate its own way back along the curve): for the ragdoll tests and clips
 * (client.ragdoll.LimpTest, LimpClips), which take them apart as the game does ({@link SkeinChain}).
 */
public final class SkeinChains {
    private SkeinChains() {}

    /**
     * A Skein (or a giant) with its head's place at (x, y, z) facing {@code yaw} degrees (the game's: 0 is +z), its body
     * lying back from there along a curve turning {@code bend} degrees a block, each piece {@code lift} blocks over y.
     */
    public static Limp lying(boolean giant, double x, double y, double z, double yaw, double bend, double lift) {
        SkeinChain c = giant ? GiantSkeinRenderer.chain() : SkeinRenderer.chain();
        int plates = giant ? GiantSkeinEntity.PLATES : SkeinEntity.PLATES;
        Vector3d p = new Vector3d(x, y + lift, z), xs = new Vector3d(), up = new Vector3d(0, 1, 0), back = new Vector3d();
        double arc = 0.0, step = 0.05;
        for (int i = 0; i <= plates; i++) {
            // (the entities' plateAt, from their constants: an entity class cannot be loaded here)
            double to = i == 0 ? 0.0 : giant ? GiantSkeinEntity.PLATE_START + GiantSkeinEntity.PLATE_STEP * (i - 1)
                    : SkeinEntity.PLATE_START + SkeinEntity.PLATE_STEP * (i - 1);
            // along the curve from where the last piece was, a little at a time
            while (arc < to - 1.0E-9) {
                double d = Math.min(step, to - arc), a = Math.toRadians(yaw + bend * (arc + d / 2.0));
                p.add(Math.sin(a) * d, 0.0, -Math.cos(a) * d);
                arc += d;
            }
            double a = Math.toRadians(yaw + bend * arc);
            back.set(Math.sin(a), 0.0, -Math.cos(a));
            up.cross(back, xs);
            c.frame[i].set((float) xs.x, (float) xs.y, (float) xs.z, 0.0F, 0.0F, 1.0F, 0.0F, 0.0F,
                    (float) back.x, (float) back.y, (float) back.z, 0.0F, (float) p.x, (float) p.y, (float) p.z, 1.0F);
        }
        c.seed(giant ? 11L : 5L);
        return c;
    }

    /** How many pieces a chain has. */
    public static int pieces(Limp chain) {
        return ((SkeinChain) chain).pieces;
    }

    /** Piece {@code i}'s frame now (as its body last placed it). */
    public static Matrix4f frame(Limp chain, int i) {
        return ((SkeinChain) chain).frame[i];
    }

    private static ModelPart skein, giant;

    /**
     * Draws a chain's pieces, each its model's part as it rests (the head, the plates by size, the tail), at its frame now:
     * into {@code out} in the world's coordinates.
     */
    public static void draw(Limp chain, boolean isGiant, VertexConsumer out) {
        if (isGiant && giant == null) giant = Geometry.load("giant_skein").bakeRoot();
        if (!isGiant && skein == null) skein = Geometry.load("skein").bakeRoot();
        ModelPart root = isGiant ? giant : skein;
        SkeinChain c = (SkeinChain) chain;
        int plates = c.pieces - 1;
        PoseStack ps = new PoseStack();
        for (int i = 0; i < c.pieces; i++) {
            String name;
            if (i == 0) name = "head";
            else if (i == plates) name = "tail";
            else name = new String[]{"plate_large", "plate_mid", "plate_small"}[Math.min(2, (i - 1) * 3 / (plates - 1))];
            ps.pushPose();
            ps.last().pose().mul(c.frame[i]);
            ps.last().normal().mul(c.frame[i].get3x3(new org.joml.Matrix3f()));
            ps.scale(-1.0F, -1.0F, 1.0F);
            ps.translate(0.0F, -1.501F, 0.0F);
            root.getChild(name).render(ps, out, 0xF000F0, 0);
            ps.popPose();
        }
    }

    /** The texture each kind is drawn with. */
    public static String texture(boolean isGiant) {
        return isGiant ? "giant_skein/giant_skein.png" : "skein/skein.png";
    }
}
